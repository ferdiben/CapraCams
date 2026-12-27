package it.capracotta.cams

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max

class TimelapseService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mainJob: Job? = null
    private var captureJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var cancelRequested = false

    @Volatile
    private var finishNowRequested = false

    @Volatile
    private var activeSessionMeta: TimelapseSessionMeta? = null

    @Volatile
    private var sessionCompletedCleanly = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TimelapseNotifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelRequested = true
                activeSessionMeta?.let { meta ->
                    TimelapseStorage.saveSessionMeta(
                        applicationContext,
                        meta.copy(status = TimelapseSessionMeta.STATUS_CANCELLED),
                    )
                    TimelapseStorage.deleteSession(applicationContext, meta.sessionId)
                }
                activeSessionMeta = null
                sessionCompletedCleanly = true
                captureJob?.cancel()
                mainJob?.cancel()
                TimelapseStateHolder.updateProgress(null)
                TimelapseStateHolder.setStatusMessage("Timelapse annullato")
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_FINISH_NOW -> {
                finishNowRequested = true
                captureJob?.cancel()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                if (mainJob?.isActive == true) {
                    return START_NOT_STICKY
                }
                val webcamId = intent.getStringExtra(EXTRA_WEBCAM_ID) ?: return START_NOT_STICKY
                val durationMinutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 30).coerceAtLeast(1)
                val intervalSeconds = intent.getIntExtra(EXTRA_INTERVAL_SECONDS, 60).coerceAtLeast(10)
                val fps = intent.getIntExtra(EXTRA_FPS, 10).coerceIn(2, 30)
                val startAt = intent.getLongExtra(EXTRA_START_AT, System.currentTimeMillis())
                    .coerceAtLeast(System.currentTimeMillis())

                val webcam = WebcamSources.all.firstOrNull { it.id == webcamId }
                if (webcam == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                cancelRequested = false
                finishNowRequested = false
                sessionCompletedCleanly = false

                val now = System.currentTimeMillis()
                val sessionId = "tl_$now"
                val durationMs = durationMinutes * 60_000L
                val intervalMs = intervalSeconds * 1_000L
                val expectedFrames = ((durationMs / intervalMs).toInt() + 1).coerceAtLeast(2)
                val waitMs = (startAt - now).coerceAtLeast(0)

                val meta = TimelapseSessionMeta(
                    sessionId = sessionId,
                    webcamId = webcam.id,
                    webcamName = webcam.name,
                    startedAt = startAt,
                    endsAt = startAt + durationMs,
                    intervalSeconds = intervalSeconds,
                    fps = fps,
                    expectedFrames = expectedFrames,
                    capturedFrames = 0,
                    lastUpdatedAt = now,
                    status = TimelapseSessionMeta.STATUS_CAPTURING,
                )
                activeSessionMeta = meta
                TimelapseStorage.saveSessionMeta(applicationContext, meta)

                val initialProgress = TimelapseProgress(
                    sessionId = sessionId,
                    phase = TimelapsePhase.CAPTURING,
                    webcamId = webcam.id,
                    webcamName = webcam.name,
                    capturedFrames = 0,
                    expectedFrames = expectedFrames,
                    startedAt = startAt,
                    endsAt = startAt + durationMs,
                    nextCaptureAt = startAt,
                )
                TimelapseStateHolder.updateProgress(initialProgress)
                TimelapseStateHolder.setStatusMessage(null)

                startAsForeground(
                    TimelapseNotifications.buildProgressNotification(this, initialProgress)
                )

                // Il wake lock deve coprire anche l'attesa fino all'orario programmato
                acquireWakeLock(waitMs + durationMs + 10 * 60_000L)

                mainJob = serviceScope.launch {
                    runTimelapseSession(
                        initialMeta = meta,
                        webcam = webcam,
                    )
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+: se si raggiunge il limite di 6 ore per dataSync, finalizziamo subito
        val meta = activeSessionMeta
        if (meta != null && !sessionCompletedCleanly && !cancelRequested) {
            TimelapseStorage.saveSessionMeta(
                applicationContext,
                meta.copy(
                    status = TimelapseSessionMeta.STATUS_NEEDS_RECOVERY,
                    lastUpdatedAt = System.currentTimeMillis(),
                ),
            )
            TimelapseRecoveryWorker.enqueueIfNeeded(applicationContext)
        }
        finishNowRequested = true
        captureJob?.cancel()
        mainJob?.cancel()
        stopForegroundCompat()
        stopSelf()
    }

    private suspend fun runTimelapseSession(
        initialMeta: TimelapseSessionMeta,
        webcam: Webcam,
    ) {
        val sessionId = initialMeta.sessionId
        val sessionDir = TimelapseStorage.sessionDir(applicationContext, sessionId)
        val frameFiles = mutableListOf<File>()
        val startedAt = initialMeta.startedAt
        val endsAt = initialMeta.endsAt
        val intervalMs = initialMeta.intervalSeconds * 1_000L
        var meta = initialMeta

        // Se la sessione è programmata per un orario futuro, attende prima di iniziare a catturare
        val now = System.currentTimeMillis()
        if (startedAt > now) {
            waitUntilStart(startedAt, initialMeta, webcam)
            if (cancelRequested || finishNowRequested) return
        }

        try {
            captureJob = serviceScope.launch {
                var index = 0
                while (isActive && !cancelRequested && !finishNowRequested) {
                    val now = System.currentTimeMillis()
                    if (index > 0 && now >= endsAt) break

                    val file = File(sessionDir, String.format(Locale.US, "frame_%04d.jpg", index + 1))
                    val captured = runCatching { downloadWebcamFrameAtomically(webcam, file) }.getOrDefault(false)
                    if (captured && file.exists()) {
                        frameFiles.add(file)
                        meta = meta.copy(
                            capturedFrames = frameFiles.size,
                            lastUpdatedAt = System.currentTimeMillis(),
                        )
                        TimelapseStorage.saveSessionMeta(applicationContext, meta)
                    } else {
                        runCatching { file.delete() }
                    }

                    index++
                    val afterCapture = System.currentTimeMillis()
                    val nextCapture = (startedAt + index * intervalMs).coerceAtMost(endsAt)
                    val progress = TimelapseProgress(
                        sessionId = sessionId,
                        phase = TimelapsePhase.CAPTURING,
                        webcamId = webcam.id,
                        webcamName = webcam.name,
                        capturedFrames = frameFiles.size,
                        expectedFrames = meta.expectedFrames,
                        startedAt = startedAt,
                        endsAt = endsAt,
                        nextCaptureAt = nextCapture,
                        lastThumbnailPath = frameFiles.lastOrNull()?.absolutePath,
                    )
                    TimelapseStateHolder.updateProgress(progress)
                    TimelapseNotifications.notifyProgress(this@TimelapseService, progress)

                    if (afterCapture >= endsAt || index >= meta.expectedFrames) {
                        break
                    }
                    val sleepMs = max(500L, nextCapture - afterCapture)
                    delay(sleepMs)
                }
            }

            try {
                captureJob?.join()
            } catch (_: CancellationException) {
                if (cancelRequested) throw CancellationException()
            }

            if (cancelRequested) return

            val validFrames = TimelapseStorage.listValidFrames(sessionDir)
            if (validFrames.size < 2) {
                sessionCompletedCleanly = true
                TimelapseStorage.deleteSession(applicationContext, sessionId)
                TimelapseStateHolder.setStatusMessage(
                    "Servono almeno 2 scatti validi per generare il timelapse (raccolti: ${validFrames.size})"
                )
                return
            }

            meta = meta.copy(
                capturedFrames = validFrames.size,
                status = TimelapseSessionMeta.STATUS_ENCODING,
                lastUpdatedAt = System.currentTimeMillis(),
            )
            TimelapseStorage.saveSessionMeta(applicationContext, meta)

            val encodingStart = TimelapseProgress(
                sessionId = sessionId,
                phase = TimelapsePhase.ENCODING,
                webcamId = webcam.id,
                webcamName = webcam.name,
                capturedFrames = validFrames.size,
                expectedFrames = validFrames.size,
                startedAt = startedAt,
                endsAt = System.currentTimeMillis(),
                nextCaptureAt = 0L,
                encodingPercent = 0,
                lastThumbnailPath = validFrames.lastOrNull()?.absolutePath,
            )
            TimelapseStateHolder.updateProgress(encodingStart)
            TimelapseNotifications.notifyProgress(this, encodingStart)

            val record = TimelapseStorage.finalizeSessionToRecord(
                context = applicationContext,
                meta = meta,
                rawFrames = validFrames,
                isPartial = finishNowRequested,
            ) { percent ->
                val encProgress = encodingStart.copy(encodingPercent = percent)
                TimelapseStateHolder.updateProgress(encProgress)
                TimelapseNotifications.notifyProgress(this, encProgress)
            }

            sessionCompletedCleanly = true
            if (record != null) {
                TimelapseStateHolder.setStatusMessage("Timelapse pronto: ${webcam.name}")
                TimelapseNotifications.sendCompletionNotification(
                    context = applicationContext,
                    record = record,
                    wasRecovered = false,
                )
            }
        } catch (_: CancellationException) {
            if (!cancelRequested && !sessionCompletedCleanly) {
                TimelapseStorage.saveSessionMeta(
                    applicationContext,
                    meta.copy(
                        status = TimelapseSessionMeta.STATUS_NEEDS_RECOVERY,
                        lastUpdatedAt = System.currentTimeMillis(),
                    ),
                )
                TimelapseRecoveryWorker.enqueueIfNeeded(applicationContext)
                TimelapseStateHolder.setStatusMessage("Timelapse interrotto: recupero in corso...")
            }
        } catch (e: Exception) {
            TimelapseStorage.saveSessionMeta(
                applicationContext,
                meta.copy(
                    status = TimelapseSessionMeta.STATUS_NEEDS_RECOVERY,
                    lastUpdatedAt = System.currentTimeMillis(),
                ),
            )
            TimelapseStateHolder.setStatusMessage(
                "Errore creazione timelapse: ${e.localizedMessage ?: "errore sconosciuto"}"
            )
        } finally {
            if (cancelRequested || sessionCompletedCleanly) {
                TimelapseStorage.deleteSession(applicationContext, sessionId)
            }
            activeSessionMeta = null
            TimelapseStateHolder.updateProgress(null)
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
        }
    }

    /**
     * Tiene il servizio in primo piano fino all'orario di inizio programmato,
     * aggiornando la notifica e lo stato. È cancellabile tramite ACTION_CANCEL / ACTION_FINISH_NOW.
     */
    private suspend fun waitUntilStart(
        startAt: Long,
        meta: TimelapseSessionMeta,
        webcam: Webcam,
    ) {
        while (true) {
            val now = System.currentTimeMillis()
            if (now >= startAt || cancelRequested || finishNowRequested) return

            val progress = TimelapseProgress(
                sessionId = meta.sessionId,
                phase = TimelapsePhase.CAPTURING,
                webcamId = webcam.id,
                webcamName = webcam.name,
                capturedFrames = 0,
                expectedFrames = meta.expectedFrames,
                startedAt = meta.startedAt,
                endsAt = meta.endsAt,
                nextCaptureAt = startAt,
            )
            TimelapseStateHolder.updateProgress(progress)
            TimelapseNotifications.notifyProgress(this@TimelapseService, progress)

            val remainingMin = ((startAt - now) / 60_000L).coerceAtLeast(1L)
            TimelapseStateHolder.setStatusMessage(
                "Avvio programmato tra $remainingMin min: ${webcam.name}"
            )

            delay(1000L)
        }
    }

    private suspend fun downloadWebcamFrameAtomically(webcam: Webcam, targetFile: File): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = if (webcam.liveStreamUrl != null) {
                runCatching { LiveFrameGrabber.grabJpeg(webcam) }.getOrNull()
                    ?: return@withContext false
            } else {
                val resolved = WebcamScraper.resolveImageUrl(webcam)
                val url = WebcamScraper.bust(resolved, System.currentTimeMillis())
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    setRequestProperty("User-Agent", WebcamScraper.USER_AGENT)
                    setRequestProperty("Referer", webcam.pageUrl)
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext false
                    conn.inputStream.use { it.readBytes() }
                } finally {
                    conn.disconnect()
                }
            }
            if (bytes.isEmpty()) return@withContext false

            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext false

            val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tmpFile.writeBytes(bytes)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeBytes(bytes)
                tmpFile.delete()
            }
            true
        }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                TimelapseNotifications.NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(TimelapseNotifications.NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CapracottaCams:Timelapse").apply {
            acquire(timeoutMs)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        val meta = activeSessionMeta
        if (meta != null && !sessionCompletedCleanly && !cancelRequested) {
            TimelapseStorage.saveSessionMeta(
                applicationContext,
                meta.copy(
                    status = TimelapseSessionMeta.STATUS_NEEDS_RECOVERY,
                    lastUpdatedAt = System.currentTimeMillis(),
                ),
            )
            TimelapseRecoveryWorker.enqueueIfNeeded(applicationContext)
        }
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "it.capracotta.cams.action.TIMELAPSE_START"
        const val ACTION_FINISH_NOW = "it.capracotta.cams.action.TIMELAPSE_FINISH_NOW"
        const val ACTION_CANCEL = "it.capracotta.cams.action.TIMELAPSE_CANCEL"

        const val EXTRA_WEBCAM_ID = "extra_webcam_id"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_INTERVAL_SECONDS = "extra_interval_seconds"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_START_AT = "extra_start_at"

        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_RECORD_ID = "extra_record_id"
        const val TAB_TIMELAPSE = "timelapse"

        fun start(
            context: Context,
            webcamId: String,
            durationMinutes: Int,
            intervalSeconds: Int,
            fps: Int,
            startAtMillis: Long = System.currentTimeMillis(),
        ) {
            val intent = Intent(context, TimelapseService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_WEBCAM_ID, webcamId)
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
                putExtra(EXTRA_INTERVAL_SECONDS, intervalSeconds)
                putExtra(EXTRA_FPS, fps)
                putExtra(EXTRA_START_AT, startAtMillis.coerceAtLeast(System.currentTimeMillis()))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun finishNow(context: Context) {
            context.startService(
                Intent(context, TimelapseService::class.java).apply {
                    action = ACTION_FINISH_NOW
                }
            )
        }

        fun cancel(context: Context) {
            context.startService(
                Intent(context, TimelapseService::class.java).apply {
                    action = ACTION_CANCEL
                }
            )
        }
    }
}

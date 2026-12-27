package it.capracotta.cams

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TimelapseRecoveryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val pending = TimelapseStorage.listPendingSessions(applicationContext)
        if (pending.isEmpty()) {
            return@withContext Result.success()
        }

        // Non toccare la sessione attiva se il servizio sta ancora registrando in memoria
        val activeSessionId = TimelapseStateHolder.progress.value?.sessionId

        val now = System.currentTimeMillis()

        pending.forEach { (sessionDir, meta) ->
            if (meta.sessionId == activeSessionId) {
                return@forEach
            }

            // Sessione programmata ma non ancora avviata al momento del riavvio:
            // riprogramma l'avvio all'orario originario.
            if (meta.startedAt > now) {
                val durationMinutes = ((meta.endsAt - meta.startedAt) / 60_000L).toInt()
                    .coerceAtLeast(1)
                TimelapseService.start(
                    context = applicationContext,
                    webcamId = meta.webcamId,
                    durationMinutes = durationMinutes,
                    intervalSeconds = meta.intervalSeconds,
                    fps = meta.fps,
                    startAtMillis = meta.startedAt,
                )
                return@forEach
            }

            val validFrames = TimelapseStorage.listValidFrames(sessionDir)
            if (validFrames.size >= 2) {
                runCatching {
                    val record = TimelapseStorage.finalizeSessionToRecord(
                        context = applicationContext,
                        meta = meta,
                        rawFrames = validFrames,
                        isPartial = true,
                        onProgress = {},
                    )
                    if (record != null) {
                        TimelapseStateHolder.setStatusMessage(
                            "Timelapse recuperato (${record.frameCount} scatti): ${record.webcamName}"
                        )
                        TimelapseNotifications.sendCompletionNotification(
                            context = applicationContext,
                            record = record,
                            wasRecovered = true,
                        )
                    }
                }.onFailure {
                    // Se il recupero fallisce per errore I/O temporaneo, riproviamo al prossimo avvio
                    return@withContext Result.retry()
                }
            } else {
                if (meta.capturedFrames > 0 || validFrames.isNotEmpty()) {
                    TimelapseNotifications.sendInterruptedTooShortNotification(
                        context = applicationContext,
                        webcamName = meta.webcamName,
                        frameCount = validFrames.size,
                    )
                }
                TimelapseStorage.deleteSession(applicationContext, meta.sessionId)
            }
        }

        Result.success()
    }

    companion object {
        private const val WORK_NAME = "timelapse_recovery"

        fun enqueueIfNeeded(context: Context) {
            if (!TimelapseStorage.hasPendingSessions(context)) return
            val request = OneTimeWorkRequestBuilder<TimelapseRecoveryWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}

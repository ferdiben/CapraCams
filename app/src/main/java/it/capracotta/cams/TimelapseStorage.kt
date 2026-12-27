package it.capracotta.cams

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimelapseStorage {
    private const val DIR_TIMELAPSES = "timelapses"
    private const val DIR_SESSIONS = "timelapse_sessions"
    private const val INDEX_FILE = "index.json"
    private const val SESSION_META_FILE = "session.json"

    private val recordLock = Any()

    fun timelapsesDir(context: Context): File =
        File(context.filesDir, DIR_TIMELAPSES).apply { mkdirs() }

    private fun sessionsRoot(context: Context): File =
        File(context.filesDir, DIR_SESSIONS).apply { mkdirs() }

    fun sessionDir(context: Context, sessionId: String): File =
        File(sessionsRoot(context), sessionId).apply { mkdirs() }

    fun saveSessionMeta(context: Context, meta: TimelapseSessionMeta) {
        val dir = sessionDir(context, meta.sessionId)
        val json = JSONObject().apply {
            put("sessionId", meta.sessionId)
            put("webcamId", meta.webcamId)
            put("webcamName", meta.webcamName)
            put("startedAt", meta.startedAt)
            put("endsAt", meta.endsAt)
            put("intervalSeconds", meta.intervalSeconds)
            put("fps", meta.fps)
            put("expectedFrames", meta.expectedFrames)
            put("capturedFrames", meta.capturedFrames)
            put("lastUpdatedAt", meta.lastUpdatedAt)
            put("status", meta.status)
        }
        writeTextAtomically(File(dir, SESSION_META_FILE), json.toString())
    }

    fun loadSessionMeta(sessionDir: File): TimelapseSessionMeta? {
        val metaFile = File(sessionDir, SESSION_META_FILE)
        if (!metaFile.exists()) return null
        return runCatching {
            val obj = JSONObject(metaFile.readText())
            TimelapseSessionMeta(
                sessionId = obj.getString("sessionId"),
                webcamId = obj.getString("webcamId"),
                webcamName = obj.getString("webcamName"),
                startedAt = obj.getLong("startedAt"),
                endsAt = obj.getLong("endsAt"),
                intervalSeconds = obj.getInt("intervalSeconds"),
                fps = obj.getInt("fps"),
                expectedFrames = obj.getInt("expectedFrames"),
                capturedFrames = obj.optInt("capturedFrames", 0),
                lastUpdatedAt = obj.optLong("lastUpdatedAt", obj.getLong("startedAt")),
                status = obj.optString("status", TimelapseSessionMeta.STATUS_CAPTURING),
            )
        }.getOrNull()
    }

    fun listPendingSessions(context: Context): List<Pair<File, TimelapseSessionMeta>> {
        val dirs = sessionsRoot(context).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val meta = loadSessionMeta(dir)
            if (meta == null) {
                null
            } else if (meta.status == TimelapseSessionMeta.STATUS_CANCELLED) {
                runCatching { dir.deleteRecursively() }
                null
            } else {
                dir to meta
            }
        }.sortedBy { it.second.startedAt }
    }

    fun hasPendingSessions(context: Context): Boolean = listPendingSessions(context).isNotEmpty()

    fun listValidFrames(sessionDir: File): List<File> {
        val files = sessionDir.listFiles { f ->
            f.isFile && f.name.startsWith("frame_") && f.name.endsWith(".jpg")
        } ?: return emptyList()

        return files
            .sortedBy { it.name }
            .filter { isValidJpeg(it) }
    }

    fun isValidJpeg(file: File): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth > 0 && opts.outHeight > 0
    }

    fun deleteSession(context: Context, sessionId: String) {
        runCatching {
            File(sessionsRoot(context), sessionId).deleteRecursively()
        }
    }

    fun finalizeSessionToRecord(
        context: Context,
        meta: TimelapseSessionMeta,
        rawFrames: List<File>,
        isPartial: Boolean,
        onProgress: (percent: Int) -> Unit,
    ): TimelapseRecord? {
        val validFrames = rawFrames.filter { isValidJpeg(it) }
        if (validFrames.size < 2) {
            return null
        }

        val safeId = meta.webcamId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputName = "capracotta_${safeId}_$stamp.mp4"
        val outputFile = File(timelapsesDir(context), outputName)

        VideoTimelapseEncoder.encode(
            frameFiles = validFrames,
            outputFile = outputFile,
            fps = meta.fps,
            onProgress = onProgress,
        )

        val thumbFile = File(timelapsesDir(context), "thumb_${safeId}_$stamp.jpg")
        val sourceThumb = validFrames.lastOrNull() ?: validFrames.firstOrNull()
        val savedThumbPath = if (sourceThumb != null && sourceThumb.exists()) {
            runCatching {
                sourceThumb.copyTo(thumbFile, overwrite = true)
                thumbFile.absolutePath
            }.getOrNull()
        } else {
            null
        }

        val galleryUri = exportToGallery(
            context = context,
            videoFile = outputFile,
            displayName = outputName,
        )

        val record = TimelapseRecord(
            id = meta.sessionId,
            webcamId = meta.webcamId,
            webcamName = meta.webcamName,
            createdAt = System.currentTimeMillis(),
            frameCount = validFrames.size,
            intervalSeconds = meta.intervalSeconds,
            fps = meta.fps,
            videoDurationSec = validFrames.size.toDouble() / meta.fps.coerceAtLeast(1),
            localFilePath = outputFile.absolutePath,
            thumbnailPath = savedThumbPath,
            galleryUri = galleryUri?.toString(),
            fileSizeBytes = outputFile.length(),
            isPartial = isPartial,
        )
        val updatedList = addRecord(context, record)
        TimelapseStateHolder.updateRecords(updatedList)
        deleteSession(context, meta.sessionId)
        return record
    }

    fun loadRecords(context: Context): List<TimelapseRecord> = synchronized(recordLock) {
        val dir = timelapsesDir(context)
        // Pulizia di eventuali .tmp interrotti da uno spegnimento improvviso
        dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4.tmp") }?.forEach {
            runCatching { it.delete() }
        }

        val file = File(dir, INDEX_FILE)
        if (!file.exists()) return@synchronized emptyList()
        return@synchronized runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val videoPath = obj.getString("localFilePath")
                    if (File(videoPath).exists()) {
                        add(
                            TimelapseRecord(
                                id = obj.getString("id"),
                                webcamId = obj.getString("webcamId"),
                                webcamName = obj.getString("webcamName"),
                                createdAt = obj.getLong("createdAt"),
                                frameCount = obj.getInt("frameCount"),
                                intervalSeconds = obj.getInt("intervalSeconds"),
                                fps = obj.getInt("fps"),
                                videoDurationSec = obj.getDouble("videoDurationSec"),
                                localFilePath = videoPath,
                                thumbnailPath = obj.optString("thumbnailPath")
                                    .takeIf { it.isNotBlank() && File(it).exists() },
                                galleryUri = obj.optString("galleryUri").takeIf { it.isNotBlank() },
                                fileSizeBytes = obj.optLong("fileSizeBytes", File(videoPath).length()),
                                isPartial = obj.optBoolean("isPartial", false),
                            )
                        )
                    }
                }
            }.sortedByDescending { it.createdAt }
        }.getOrElse { emptyList() }
    }

    fun addRecord(context: Context, record: TimelapseRecord): List<TimelapseRecord> =
        synchronized(recordLock) {
            val updated = (listOf(record) + loadRecords(context).filterNot { it.id == record.id })
                .sortedByDescending { it.createdAt }
            saveRecords(context, updated)
            updated
        }

    fun deleteRecord(context: Context, recordId: String): List<TimelapseRecord> =
        synchronized(recordLock) {
            val current = loadRecords(context)
            val target = current.firstOrNull { it.id == recordId }
            if (target != null) {
                runCatching { File(target.localFilePath).delete() }
                target.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
            }
            val updated = current.filterNot { it.id == recordId }
            saveRecords(context, updated)
            updated
        }

    private fun saveRecords(context: Context, records: List<TimelapseRecord>) {
        val array = JSONArray()
        records.forEach { r ->
            array.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("webcamId", r.webcamId)
                    put("webcamName", r.webcamName)
                    put("createdAt", r.createdAt)
                    put("frameCount", r.frameCount)
                    put("intervalSeconds", r.intervalSeconds)
                    put("fps", r.fps)
                    put("videoDurationSec", r.videoDurationSec)
                    put("localFilePath", r.localFilePath)
                    put("thumbnailPath", r.thumbnailPath.orEmpty())
                    put("galleryUri", r.galleryUri.orEmpty())
                    put("fileSizeBytes", r.fileSizeBytes)
                    put("isPartial", r.isPartial)
                }
            )
        }
        writeTextAtomically(File(timelapsesDir(context), INDEX_FILE), array.toString())
    }

    private fun writeTextAtomically(targetFile: File, text: String) {
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        tmpFile.writeText(text)
        if (!tmpFile.renameTo(targetFile)) {
            targetFile.writeText(text)
            tmpFile.delete()
        }
    }

    fun exportToGallery(context: Context, videoFile: File, displayName: String): Uri? {
        if (!videoFile.exists()) return null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/CapracottaCams",
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(videoFile).use { input ->
                    input.copyTo(out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrNull()
    }
}

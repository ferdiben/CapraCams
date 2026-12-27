package it.capracotta.cams

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TimelapsePhase {
    CAPTURING,
    ENCODING,
}

data class TimelapseProgress(
    val sessionId: String,
    val phase: TimelapsePhase,
    val webcamId: String,
    val webcamName: String,
    val capturedFrames: Int,
    val expectedFrames: Int,
    val startedAt: Long,
    val endsAt: Long,
    val nextCaptureAt: Long,
    val encodingPercent: Int = 0,
    val lastThumbnailPath: String? = null,
)

data class TimelapseRecord(
    val id: String,
    val webcamId: String,
    val webcamName: String,
    val createdAt: Long,
    val frameCount: Int,
    val intervalSeconds: Int,
    val fps: Int,
    val videoDurationSec: Double,
    val localFilePath: String,
    val thumbnailPath: String?,
    val galleryUri: String?,
    val fileSizeBytes: Long,
    val isPartial: Boolean = false,
)

data class TimelapseSessionMeta(
    val sessionId: String,
    val webcamId: String,
    val webcamName: String,
    val startedAt: Long,
    val endsAt: Long,
    val intervalSeconds: Int,
    val fps: Int,
    val expectedFrames: Int,
    val capturedFrames: Int = 0,
    val lastUpdatedAt: Long = startedAt,
    val status: String = STATUS_CAPTURING,
) {
    companion object {
        const val STATUS_CAPTURING = "CAPTURING"
        const val STATUS_ENCODING = "ENCODING"
        const val STATUS_NEEDS_RECOVERY = "NEEDS_RECOVERY"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}

object TimelapseStateHolder {
    private val _progress = MutableStateFlow<TimelapseProgress?>(null)
    val progress: StateFlow<TimelapseProgress?> = _progress.asStateFlow()

    private val _records = MutableStateFlow<List<TimelapseRecord>>(emptyList())
    val records: StateFlow<List<TimelapseRecord>> = _records.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun updateProgress(value: TimelapseProgress?) {
        _progress.value = value
    }

    fun updateRecords(list: List<TimelapseRecord>) {
        _records.value = list
    }

    fun setStatusMessage(message: String?) {
        _statusMessage.value = message
    }
}

package it.capracotta.cams

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.StateFlow

class TimelapseViewModel(application: Application) : AndroidViewModel(application) {

    val progress: StateFlow<TimelapseProgress?> = TimelapseStateHolder.progress
    val records: StateFlow<List<TimelapseRecord>> = TimelapseStateHolder.records
    val statusMessage: StateFlow<String?> = TimelapseStateHolder.statusMessage

    init {
        TimelapseStateHolder.updateRecords(TimelapseStorage.loadRecords(application))
        TimelapseRecoveryWorker.enqueueIfNeeded(application)
    }

    fun startTimelapse(
        webcamId: String,
        durationMinutes: Int,
        intervalSeconds: Int,
        fps: Int,
        startAtMillis: Long = System.currentTimeMillis(),
    ) {
        TimelapseService.start(
            context = getApplication(),
            webcamId = webcamId,
            durationMinutes = durationMinutes,
            intervalSeconds = intervalSeconds,
            fps = fps,
            startAtMillis = startAtMillis,
        )
    }

    fun finishNow() {
        TimelapseService.finishNow(getApplication())
    }

    fun cancelTimelapse() {
        TimelapseService.cancel(getApplication())
    }

    fun deleteRecord(recordId: String) {
        val updated = TimelapseStorage.deleteRecord(getApplication(), recordId)
        TimelapseStateHolder.updateRecords(updated)
    }

    fun clearStatusMessage() {
        TimelapseStateHolder.setStatusMessage(null)
    }
}

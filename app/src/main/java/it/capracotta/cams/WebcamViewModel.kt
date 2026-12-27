package it.capracotta.cams

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WebcamViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.also { CamLayout.init(it) }

    private val _state = MutableStateFlow(
        CamLayout.visible(CamLayout.Kind.WEBCAMS, WebcamSources.all) { it.id }.map { WebcamState(it) }
    )
    val state: StateFlow<List<WebcamState>> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                refresh()
                delay(5 * 60 * 1000L) // le immagini si aggiornano ogni ~5 minuti
            }
        }
        viewModelScope.launch {
            CamLayout.flow(CamLayout.Kind.WEBCAMS).drop(1).collect {
                applyLayout()
                refresh()
            }
        }
    }

    private fun applyLayout() {
        _state.update { current ->
            val byId = current.associateBy { it.webcam.id }
            CamLayout.visible(CamLayout.Kind.WEBCAMS, WebcamSources.all) { it.id }
                .map { byId[it.id] ?: WebcamState(it) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                _state.value.map { it.webcam }.map { cam ->
                    async { load(cam) }
                }.awaitAll()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshSingle(webcamId: String) {
        val cam = WebcamSources.all.firstOrNull { it.id == webcamId } ?: return
        viewModelScope.launch {
            load(cam)
        }
    }

    private suspend fun load(cam: Webcam) {
        _state.update { list ->
            list.map { if (it.webcam.id == cam.id) it.copy(loading = true, error = null) else it }
        }
        val now = System.currentTimeMillis()
        val result = runCatching { resolveImage(cam, now) }
        _state.update { list ->
            list.map {
                if (it.webcam.id != cam.id) it
                else result.fold(
                    onSuccess = { url -> it.copy(imageUrl = url, loading = false, error = null, updatedAt = now) },
                    onFailure = { e -> it.copy(loading = false, error = e.message ?: "Errore") },
                )
            }
        }
    }

    private suspend fun resolveImage(cam: Webcam, now: Long): String {
        if (cam.liveStreamUrl == null) {
            return WebcamScraper.bust(WebcamScraper.resolveImageUrl(cam), now)
        }
        return withContext(Dispatchers.IO) {
            val bytes = LiveFrameGrabber.grabJpeg(cam)
            val dir = File(getApplication<Application>().cacheDir, "webcam_frames").apply { mkdirs() }
            val file = File(dir, "${cam.id}_$now.jpg")
            file.writeBytes(bytes)
            dir.listFiles { f -> f.name.startsWith("${cam.id}_") && f != file }?.forEach { it.delete() }
            Uri.fromFile(file).toString()
        }
    }
}
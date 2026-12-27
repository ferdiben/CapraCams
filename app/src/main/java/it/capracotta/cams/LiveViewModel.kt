package it.capracotta.cams

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LiveViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.also { CamLayout.init(it) }

    private val _state = MutableStateFlow(
        CamLayout.visible(CamLayout.Kind.LIVE, LiveStreamRepository.catalog) { it.id }
            .map { LiveWebcamState(webcam = it) }
    )
    val state: StateFlow<List<LiveWebcamState>> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        refreshAll()
        viewModelScope.launch {
            CamLayout.flow(CamLayout.Kind.LIVE).drop(1).collect {
                applyLayout()
                refreshAll()
            }
        }
    }

    private fun applyLayout() {
        _state.update { current ->
            val byId = current.associateBy { it.webcam.id }
            CamLayout.visible(CamLayout.Kind.LIVE, LiveStreamRepository.catalog) { it.id }
                .map { byId[it.id] ?: LiveWebcamState(webcam = it) }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                _state.value.map { item ->
                    async { loadCam(item.webcam.id, item.selectedViewIndex) }
                }.awaitAll()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshCam(webcamId: String) {
        val current = _state.value.firstOrNull { it.webcam.id == webcamId } ?: return
        viewModelScope.launch {
            loadCam(webcamId, current.selectedViewIndex)
        }
    }

    private suspend fun loadCam(webcamId: String, viewIndex: Int) {
        val cam = LiveStreamRepository.all.firstOrNull { it.id == webcamId } ?: return
        val view = cam.views[viewIndex.coerceIn(0, cam.views.lastIndex)]

        _state.update { list ->
            list.map {
                if (it.webcam.id == webcamId) it.copy(loading = true, error = null) else it
            }
        }

        val now = System.currentTimeMillis()
        val result = runCatching { LiveStreamRepository.resolveStreamUrl(view) }

        _state.update { list ->
            list.map {
                if (it.webcam.id != webcamId) {
                    it
                } else if (it.selectedViewIndex != viewIndex) {
                    it
                } else {
                    result.fold(
                        onSuccess = { url ->
                            it.copy(
                                streamUrl = url,
                                loading = false,
                                error = null,
                                updatedAt = now,
                            )
                        },
                        onFailure = { e ->
                            it.copy(
                                loading = false,
                                error = e.localizedMessage ?: "Errore caricamento diretta",
                            )
                        },
                    )
                }
            }
        }
    }
}

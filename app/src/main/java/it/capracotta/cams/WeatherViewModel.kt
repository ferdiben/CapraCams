package it.capracotta.cams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WeatherViewModel : ViewModel() {

    private val _state = MutableStateFlow(WeatherUiState())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                loadWeather(isManualRefresh = false)
                delay(15 * 60 * 1000L) // aggiorna ogni 15 minuti
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            loadWeather(isManualRefresh = true)
        }
    }

    private suspend fun loadWeather(isManualRefresh: Boolean) {
        _state.update {
            it.copy(
                loading = it.data == null,
                isRefreshing = isManualRefresh && it.data != null,
                error = if (it.data == null) null else it.error,
            )
        }

        val result = runCatching { WeatherRepository.fetchCapracottaWeather() }
        _state.update { prev ->
            result.fold(
                onSuccess = { weather ->
                    WeatherUiState(
                        data = weather,
                        loading = false,
                        isRefreshing = false,
                        error = null,
                    )
                },
                onFailure = { e ->
                    prev.copy(
                        loading = false,
                        isRefreshing = false,
                        error = e.localizedMessage ?: "Impossibile caricare il meteo",
                    )
                },
            )
        }
    }
}

package it.capracotta.cams

data class CurrentWeather(
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    val weatherCode: Int,
    val isDay: Boolean,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val windGustsKmh: Double,
    val precipitationMm: Double,
    val snowfallCm: Double,
    val cloudCoverPercent: Int,
    val pressureHpa: Double,
    val freezingLevelM: Int?,
)

data class HourlyForecast(
    val timeIso: String,
    val dateIso: String,
    val hourLabel: String,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val snowfallCm: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val freezingLevelM: Int?,
)

data class DailyForecast(
    val dateIso: String,
    val dayLabel: String,
    val fullDateLabel: String,
    val weatherCode: Int,
    val tempMinC: Double,
    val tempMaxC: Double,
    val precipitationProbMax: Int,
    val precipitationSumMm: Double,
    val snowfallSumCm: Double,
    val windSpeedMaxKmh: Double,
    val sunrise: String,
    val sunset: String,
)

data class WeatherData(
    val current: CurrentWeather,
    val next24Hours: List<HourlyForecast>,
    val hourlyByDate: Map<String, List<HourlyForecast>>,
    val daily: List<DailyForecast>,
    val updatedAt: Long,
)

data class WeatherUiState(
    val data: WeatherData? = null,
    val loading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

package it.capracotta.cams

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

object WeatherRepository {
    // Coordinate di Capracotta (IS), quota 1.421 m s.l.m.
    private const val FORECAST_URL =
        "https://api.open-meteo.com/v1/forecast" +
            "?latitude=41.8325&longitude=14.2647&elevation=1421" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day," +
            "precipitation,snowfall,weather_code,cloud_cover,surface_pressure," +
            "wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
            "&hourly=temperature_2m,precipitation_probability,snowfall,weather_code,freezing_level_height" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
            "precipitation_sum,snowfall_sum,precipitation_probability_max,wind_speed_10m_max" +
            "&timezone=Europe%2FRome&forecast_days=7"

    suspend fun fetchCapracottaWeather(): WeatherData = withContext(Dispatchers.IO) {
        val conn = (URL(FORECAST_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", WebcamScraper.USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }

        val body = try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Errore server meteo (HTTP $code)")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }

        parseResponse(body, System.currentTimeMillis())
    }

    private fun parseResponse(jsonString: String, updatedAt: Long): WeatherData {
        val root = JSONObject(jsonString)
        val currentJson = root.getJSONObject("current")
        val hourlyJson = root.getJSONObject("hourly")
        val dailyJson = root.getJSONObject("daily")

        val dailyList = parseDaily(dailyJson)
        val sunBoundsByDate = dailyList.associateBy({ it.dateIso }, { it.sunrise to it.sunset })

        val currentTimeIso = currentJson.getString("time") // es. "2026-12-02T16:30"
        val currentHourPrefix = currentTimeIso.take(13) + ":00"

        val hourlyTimes = hourlyJson.getJSONArray("time")
        val hourlyTemps = hourlyJson.getJSONArray("temperature_2m")
        val hourlyPrecipProb = hourlyJson.getJSONArray("precipitation_probability")
        val hourlySnowfall = hourlyJson.getJSONArray("snowfall")
        val hourlyCodes = hourlyJson.getJSONArray("weather_code")
        val hourlyFreezing = hourlyJson.optJSONArray("freezing_level_height")

        var currentHourIndex = 0
        for (i in 0 until hourlyTimes.length()) {
            if (hourlyTimes.getString(i) >= currentHourPrefix) {
                currentHourIndex = i
                break
            }
        }

        val currentFreezingLevel = hourlyFreezing?.optIntOrNull(currentHourIndex)

        val allHourly = buildList {
            for (i in 0 until hourlyTimes.length()) {
                val timeIso = hourlyTimes.getString(i)
                val datePart = timeIso.substringBefore('T')
                val hourLabel = timeIso.substringAfter('T', timeIso).take(5)
                val bounds = sunBoundsByDate[datePart]
                val isDay = if (bounds != null && bounds.first.isNotBlank() && bounds.second.isNotBlank()) {
                    timeIso >= bounds.first && timeIso < bounds.second
                } else {
                    val hour = hourLabel.take(2).toIntOrNull() ?: 12
                    hour in 7..18
                }
                add(
                    HourlyForecast(
                        timeIso = timeIso,
                        dateIso = datePart,
                        hourLabel = hourLabel,
                        temperatureC = hourlyTemps.getDouble(i),
                        precipitationProbability = hourlyPrecipProb.optIntOrZero(i),
                        snowfallCm = hourlySnowfall.optDoubleOrZero(i),
                        weatherCode = hourlyCodes.optIntOrZero(i),
                        isDay = isDay,
                        freezingLevelM = hourlyFreezing?.optIntOrNull(i),
                    )
                )
            }
        }

        val next24Hours = allHourly
            .drop(currentHourIndex)
            .take(24)
            .mapIndexed { index, item ->
                if (index == 0) item.copy(hourLabel = "Ora") else item
            }

        val hourlyByDate = allHourly.groupBy { it.dateIso }

        val current = CurrentWeather(
            temperatureC = currentJson.getDouble("temperature_2m"),
            apparentTemperatureC = currentJson.getDouble("apparent_temperature"),
            humidityPercent = currentJson.getInt("relative_humidity_2m"),
            weatherCode = currentJson.getInt("weather_code"),
            isDay = currentJson.optInt("is_day", 1) == 1,
            windSpeedKmh = currentJson.getDouble("wind_speed_10m"),
            windDirectionDeg = currentJson.optInt("wind_direction_10m", 0),
            windGustsKmh = currentJson.optDouble("wind_gusts_10m", 0.0),
            precipitationMm = currentJson.optDouble("precipitation", 0.0),
            snowfallCm = currentJson.optDouble("snowfall", 0.0),
            cloudCoverPercent = currentJson.optInt("cloud_cover", 0),
            pressureHpa = currentJson.optDouble("surface_pressure", 0.0),
            freezingLevelM = currentFreezingLevel,
        )

        return WeatherData(
            current = current,
            next24Hours = next24Hours,
            hourlyByDate = hourlyByDate,
            daily = dailyList,
            updatedAt = updatedAt,
        )
    }

    private fun parseDaily(dailyJson: JSONObject): List<DailyForecast> {
        val dates = dailyJson.getJSONArray("time")
        val codes = dailyJson.getJSONArray("weather_code")
        val maxTemps = dailyJson.getJSONArray("temperature_2m_max")
        val minTemps = dailyJson.getJSONArray("temperature_2m_min")
        val sunrises = dailyJson.optJSONArray("sunrise")
        val sunsets = dailyJson.optJSONArray("sunset")
        val precipSums = dailyJson.optJSONArray("precipitation_sum")
        val snowSums = dailyJson.optJSONArray("snowfall_sum")
        val precipProbs = dailyJson.optJSONArray("precipitation_probability_max")
        val windMax = dailyJson.optJSONArray("wind_speed_10m_max")

        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortFormatter = SimpleDateFormat("EEE dd", Locale.ITALY)
        val fullFormatter = SimpleDateFormat("EEEE d MMMM", Locale.ITALY)

        return buildList {
            for (i in 0 until dates.length()) {
                val dateIso = dates.getString(i)
                val parsed = runCatching { parser.parse(dateIso) }.getOrNull()
                val shortLabel = when (i) {
                    0 -> "Oggi"
                    1 -> "Domani"
                    else -> if (parsed != null) {
                        shortFormatter.format(parsed).replaceFirstChar { it.uppercase(Locale.ITALY) }
                    } else {
                        dateIso
                    }
                }
                val fullDate = if (parsed != null) {
                    fullFormatter.format(parsed).replaceFirstChar { it.uppercase(Locale.ITALY) }
                } else {
                    dateIso
                }
                val fullLabel = when (i) {
                    0 -> "Oggi · $fullDate"
                    1 -> "Domani · $fullDate"
                    else -> fullDate
                }
                add(
                    DailyForecast(
                        dateIso = dateIso,
                        dayLabel = shortLabel,
                        fullDateLabel = fullLabel,
                        weatherCode = codes.optIntOrZero(i),
                        tempMinC = minTemps.getDouble(i),
                        tempMaxC = maxTemps.getDouble(i),
                        precipitationProbMax = precipProbs?.optIntOrZero(i) ?: 0,
                        precipitationSumMm = precipSums?.optDoubleOrZero(i) ?: 0.0,
                        snowfallSumCm = snowSums?.optDoubleOrZero(i) ?: 0.0,
                        windSpeedMaxKmh = windMax?.optDoubleOrZero(i) ?: 0.0,
                        sunrise = sunrises?.optString(i).orEmpty(),
                        sunset = sunsets?.optString(i).orEmpty(),
                    )
                )
            }
        }
    }

    private fun JSONArray.optIntOrZero(index: Int): Int =
        if (isNull(index)) 0 else optInt(index, 0)

    private fun JSONArray.optDoubleOrZero(index: Int): Double {
        if (isNull(index)) return 0.0
        val v = optDouble(index, 0.0)
        return if (v.isNaN()) 0.0 else v
    }

    private fun JSONArray.optIntOrNull(index: Int): Int? {
        if (isNull(index)) return null
        val v = optDouble(index)
        return if (v.isNaN()) null else v.toInt()
    }
}

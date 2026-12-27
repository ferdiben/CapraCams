import Foundation

enum WeatherError: LocalizedError {
    case server(Int)

    var errorDescription: String? {
        switch self {
        case .server(let code): return "Errore server meteo (HTTP \(code))"
        }
    }
}

enum WeatherRepository {
    // Coordinate di Capracotta (IS), quota 1.421 m s.l.m.
    private static let forecastURL = URL(string:
        "https://api.open-meteo.com/v1/forecast" +
        "?latitude=41.8325&longitude=14.2647&elevation=1421" +
        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day," +
        "precipitation,snowfall,weather_code,cloud_cover,surface_pressure," +
        "wind_speed_10m,wind_direction_10m,wind_gusts_10m" +
        "&hourly=temperature_2m,precipitation_probability,snowfall,weather_code,freezing_level_height" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset," +
        "precipitation_sum,snowfall_sum,precipitation_probability_max,wind_speed_10m_max" +
        "&timezone=Europe%2FRome&forecast_days=7")!

    private static let userAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/124.0 Mobile Safari/537.36"

    static func fetchCapracottaWeather() async throws -> WeatherData {
        var request = URLRequest(url: forecastURL, timeoutInterval: 12)
        request.httpMethod = "GET"
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        let (body, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw WeatherError.server(http.statusCode)
        }
        return try parseResponse(body, updatedAt: Date())
    }

    private static func parseResponse(_ data: Data, updatedAt: Date) throws -> WeatherData {
        let decoder = JSONDecoder()
        decoder.keyDecodingStrategy = .convertFromSnakeCase
        let root = try decoder.decode(ForecastResponse.self, from: data)

        let dailyList = parseDaily(root.daily)
        var sunBoundsByDate: [String: (sunrise: String, sunset: String)] = [:]
        for day in dailyList {
            sunBoundsByDate[day.dateIso] = (day.sunrise, day.sunset)
        }

        let currentHourPrefix = String(root.current.time.prefix(13)) + ":00"
        let hourlyTimes = root.hourly.time
        let currentHourIndex = hourlyTimes.firstIndex { $0 >= currentHourPrefix } ?? 0

        let allHourly: [HourlyForecast] = hourlyTimes.indices.map { i in
            let timeIso = hourlyTimes[i]
            let datePart = timeIso.weatherSubstringBefore("T")
            let hourLabel = String(timeIso.weatherSubstringAfter("T").prefix(5))
            let isDay: Bool
            if let bounds = sunBoundsByDate[datePart], !bounds.sunrise.isEmpty, !bounds.sunset.isEmpty {
                isDay = timeIso >= bounds.sunrise && timeIso < bounds.sunset
            } else {
                let hour = Int(String(hourLabel.prefix(2))) ?? 12
                isDay = (7...18).contains(hour)
            }
            return HourlyForecast(
                timeIso: timeIso,
                dateIso: datePart,
                hourLabel: hourLabel,
                temperatureC: at(root.hourly.temperature2m, i) ?? 0,
                precipitationProbability: Int(at(root.hourly.precipitationProbability, i) ?? 0),
                snowfallCm: at(root.hourly.snowfall, i) ?? 0,
                weatherCode: Int(at(root.hourly.weatherCode, i) ?? 0),
                isDay: isDay,
                freezingLevelM: at(root.hourly.freezingLevelHeight, i).map { Int($0) }
            )
        }

        let next24Hours = Array(allHourly.dropFirst(currentHourIndex).prefix(24)).enumerated().map { index, item in
            index == 0 ? item.withHourLabel("Ora") : item
        }

        let c = root.current
        let current = CurrentWeather(
            temperatureC: c.temperature2m,
            apparentTemperatureC: c.apparentTemperature,
            humidityPercent: Int(c.relativeHumidity2m),
            weatherCode: Int(c.weatherCode),
            isDay: (c.isDay ?? 1) == 1,
            windSpeedKmh: c.windSpeed10m,
            windDirectionDeg: Int(c.windDirection10m ?? 0),
            windGustsKmh: c.windGusts10m ?? 0,
            precipitationMm: c.precipitation ?? 0,
            snowfallCm: c.snowfall ?? 0,
            cloudCoverPercent: Int(c.cloudCover ?? 0),
            pressureHpa: c.surfacePressure ?? 0,
            freezingLevelM: at(root.hourly.freezingLevelHeight, currentHourIndex).map { Int($0) }
        )

        return WeatherData(
            current: current,
            next24Hours: next24Hours,
            hourlyByDate: Dictionary(grouping: allHourly, by: \.dateIso),
            daily: dailyList,
            updatedAt: updatedAt
        )
    }

    private static func parseDaily(_ daily: ForecastResponse.Daily) -> [DailyForecast] {
        let parser = DateFormatter()
        parser.locale = Locale(identifier: "en_US_POSIX")
        parser.dateFormat = "yyyy-MM-dd"
        let shortFormatter = DateFormatter()
        shortFormatter.locale = Locale(identifier: "it_IT")
        shortFormatter.dateFormat = "EEE dd"
        let fullFormatter = DateFormatter()
        fullFormatter.locale = Locale(identifier: "it_IT")
        fullFormatter.dateFormat = "EEEE d MMMM"

        return daily.time.indices.map { i in
            let dateIso = daily.time[i]
            let parsed = parser.date(from: dateIso)
            let shortLabel: String
            switch i {
            case 0: shortLabel = "Oggi"
            case 1: shortLabel = "Domani"
            default: shortLabel = parsed.map { capitalized(shortFormatter.string(from: $0)) } ?? dateIso
            }
            let fullDate = parsed.map { capitalized(fullFormatter.string(from: $0)) } ?? dateIso
            let fullLabel: String
            switch i {
            case 0: fullLabel = "Oggi · \(fullDate)"
            case 1: fullLabel = "Domani · \(fullDate)"
            default: fullLabel = fullDate
            }
            return DailyForecast(
                dateIso: dateIso,
                dayLabel: shortLabel,
                fullDateLabel: fullLabel,
                weatherCode: Int(at(daily.weatherCode, i) ?? 0),
                tempMinC: at(daily.temperature2mMin, i) ?? 0,
                tempMaxC: at(daily.temperature2mMax, i) ?? 0,
                precipitationProbMax: Int(at(daily.precipitationProbabilityMax, i) ?? 0),
                precipitationSumMm: at(daily.precipitationSum, i) ?? 0,
                snowfallSumCm: at(daily.snowfallSum, i) ?? 0,
                windSpeedMaxKmh: at(daily.windSpeed10mMax, i) ?? 0,
                sunrise: at(daily.sunrise, i) ?? "",
                sunset: at(daily.sunset, i) ?? ""
            )
        }
    }

    private static func at<T>(_ values: [T?]?, _ index: Int) -> T? {
        guard let values, values.indices.contains(index) else { return nil }
        return values[index]
    }

    private static func capitalized(_ text: String) -> String {
        text.prefix(1).uppercased() + text.dropFirst()
    }
}

private struct ForecastResponse: Decodable {
    let current: Current
    let hourly: Hourly
    let daily: Daily

    struct Current: Decodable {
        let time: String
        let temperature2m: Double
        let apparentTemperature: Double
        let relativeHumidity2m: Double
        let isDay: Double?
        let weatherCode: Double
        let windSpeed10m: Double
        let windDirection10m: Double?
        let windGusts10m: Double?
        let precipitation: Double?
        let snowfall: Double?
        let cloudCover: Double?
        let surfacePressure: Double?
    }

    struct Hourly: Decodable {
        let time: [String]
        let temperature2m: [Double?]
        let precipitationProbability: [Double?]?
        let snowfall: [Double?]?
        let weatherCode: [Double?]
        let freezingLevelHeight: [Double?]?
    }

    struct Daily: Decodable {
        let time: [String]
        let weatherCode: [Double?]?
        let temperature2mMax: [Double?]
        let temperature2mMin: [Double?]
        let sunrise: [String?]?
        let sunset: [String?]?
        let precipitationSum: [Double?]?
        let snowfallSum: [Double?]?
        let precipitationProbabilityMax: [Double?]?
        let windSpeed10mMax: [Double?]?
    }
}

private extension HourlyForecast {
    func withHourLabel(_ label: String) -> HourlyForecast {
        HourlyForecast(
            timeIso: timeIso,
            dateIso: dateIso,
            hourLabel: label,
            temperatureC: temperatureC,
            precipitationProbability: precipitationProbability,
            snowfallCm: snowfallCm,
            weatherCode: weatherCode,
            isDay: isDay,
            freezingLevelM: freezingLevelM
        )
    }
}

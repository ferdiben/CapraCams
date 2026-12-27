import SwiftUI

struct CurrentWeather {
    let temperatureC: Double
    let apparentTemperatureC: Double
    let humidityPercent: Int
    let weatherCode: Int
    let isDay: Bool
    let windSpeedKmh: Double
    let windDirectionDeg: Int
    let windGustsKmh: Double
    let precipitationMm: Double
    let snowfallCm: Double
    let cloudCoverPercent: Int
    let pressureHpa: Double
    let freezingLevelM: Int?
}

struct HourlyForecast {
    let timeIso: String
    let dateIso: String
    let hourLabel: String
    let temperatureC: Double
    let precipitationProbability: Int
    let snowfallCm: Double
    let weatherCode: Int
    let isDay: Bool
    let freezingLevelM: Int?
}

struct DailyForecast {
    let dateIso: String
    let dayLabel: String
    let fullDateLabel: String
    let weatherCode: Int
    let tempMinC: Double
    let tempMaxC: Double
    let precipitationProbMax: Int
    let precipitationSumMm: Double
    let snowfallSumCm: Double
    let windSpeedMaxKmh: Double
    let sunrise: String
    let sunset: String
}

struct WeatherData {
    let current: CurrentWeather
    let next24Hours: [HourlyForecast]
    let hourlyByDate: [String: [HourlyForecast]]
    let daily: [DailyForecast]
    let updatedAt: Date
}

struct WeatherUiState {
    var data: WeatherData? = nil
    var loading: Bool = true
    var isRefreshing: Bool = false
    var error: String? = nil
}

enum WeatherStyle {
    static func description(_ code: Int) -> String {
        switch code {
        case 0: return "Cielo sereno"
        case 1: return "Prevalentemente sereno"
        case 2: return "Parzialmente nuvoloso"
        case 3: return "Nuvoloso"
        case 45, 48: return "Nebbia"
        case 51, 53, 55: return "Pioviggine"
        case 56, 57: return "Pioviggine gelata"
        case 61: return "Pioggia debole"
        case 63: return "Pioggia moderata"
        case 65: return "Pioggia forte"
        case 66, 67: return "Pioggia gelata"
        case 71: return "Neve debole"
        case 73: return "Neve moderata"
        case 75: return "Neve forte"
        case 77: return "Nevischio"
        case 80, 81, 82: return "Rovesci"
        case 85, 86: return "Rovesci di neve"
        case 95: return "Temporale"
        case 96, 99: return "Temporale con grandine"
        default: return "Variabile"
        }
    }

    static func symbol(_ code: Int, isDay: Bool) -> String {
        switch code {
        case 0, 1: return isDay ? "sun.max.fill" : "moon.stars.fill"
        case 2: return "cloud.sun.fill"
        case 3, 45, 48: return "cloud.fill"
        case 51, 53, 55: return "cloud.drizzle.fill"
        case 56, 57, 66, 67, 71, 73, 75, 77, 85, 86: return "snowflake"
        case 61, 63, 65, 80, 81, 82: return "cloud.rain.fill"
        case 95, 96, 99: return "cloud.bolt.rain.fill"
        default: return "cloud.fill"
        }
    }

    static func tint(_ code: Int, isDay: Bool, onHero: Bool) -> Color {
        switch code {
        case 0, 1:
            if isDay { return Color(weatherHex: 0xE09F3E) }
            return onHero ? Color(weatherHex: 0x475C8C) : Color(weatherHex: 0x5D729E)
        case 2: return Color(weatherHex: 0x6B849E)
        case 56, 57, 66, 67, 71, 73, 75, 77, 85, 86: return Color(weatherHex: 0x3E8EC7)
        case 61, 63, 65, 80, 81, 82, 51, 53, 55: return Color(weatherHex: 0x4478AB)
        case 95, 96, 99: return Color(weatherHex: 0xD9863B)
        default: return Color(weatherHex: 0x6F859B)
        }
    }

    static func heroGradient(_ code: Int, isDay: Bool) -> [Color] {
        if !isDay {
            return colors([0xB5C4E8, 0xC9D5F0, 0xDADFF2])
        }
        switch code {
        case 0, 1:
            return colors([0xA7D3F5, 0xCBE6F7, 0xFFE5B8])
        case 56, 57, 66, 67, 71, 73, 75, 77, 85, 86:
            return colors([0xB3DBF2, 0xCFEBF9, 0xE6F4FA])
        case 61, 63, 65, 80, 81, 82, 95, 96, 99:
            return colors([0xA8C6E4, 0xC3DAEE, 0xD6E6EB])
        default:
            return colors([0xAECFE9, 0xC6DFEF, 0xD4ECE2])
        }
    }

    private static func colors(_ hexes: [UInt32]) -> [Color] {
        hexes.map { Color(weatherHex: $0) }
    }

    static func windDirectionLabel(_ deg: Int) -> String {
        let dirs = ["N", "NE", "E", "SE", "S", "SO", "O", "NO"]
        let index = ((((deg % 360) + 360) % 360) + 22) / 45 % 8
        return dirs[index]
    }

    static func roundInt(_ value: Double) -> Int {
        Int((value + 0.5).rounded(.down))
    }
}

extension Color {
    init(weatherHex hex: UInt32) {
        self.init(
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255
        )
    }
}

extension String {
    func weatherSubstringBefore(_ separator: Character) -> String {
        guard let index = firstIndex(of: separator) else { return self }
        return String(self[..<index])
    }

    func weatherSubstringAfter(_ separator: Character) -> String {
        guard let index = firstIndex(of: separator) else { return self }
        return String(self[self.index(after: index)...])
    }
}

import SwiftUI

private let weatherInk = Color(weatherHex: 0x17314A)
private let weatherSubtleInk = Color(weatherHex: 0x2F4E6B)
private let weatherCardFill = Color(weatherHex: 0xF6F9FE)
private let weatherCardStroke = Color(weatherHex: 0xDCE7F5)
private let weatherSecondary = Color(weatherHex: 0x5D7388)

struct WeatherScreen: View {
    var refreshToken: Int = 0

    @StateObject private var viewModel = WeatherViewModel()
    @State private var selectedDayIndex = 0

    var body: some View {
        GeometryReader { geo in
            ScrollViewReader { proxy in
                ScrollView {
                    content(proxy: proxy, height: geo.size.height)
                }
                .refreshable { await viewModel.refresh() }
            }
        }
        .background(Color(weatherHex: 0xF5F8FC))
        .task { await viewModel.run() }
        .onChange(of: refreshToken) { _ in
            Task { await viewModel.refresh() }
        }
    }

    @ViewBuilder
    private func content(proxy: ScrollViewProxy, height: CGFloat) -> some View {
        let state = viewModel.state
        if let data = state.data {
            loadedContent(data: data, error: state.error, proxy: proxy)
        } else if state.loading {
            loadingView
                .frame(maxWidth: .infinity, minHeight: height)
        } else if let error = state.error {
            errorView(error)
                .frame(maxWidth: .infinity, minHeight: height)
        }
    }

    private func loadedContent(data: WeatherData, error: String?, proxy: ScrollViewProxy) -> some View {
        let daily = data.daily
        let safeIndex = min(max(selectedDayIndex, 0), max(daily.count - 1, 0))
        let day: DailyForecast? = daily.indices.contains(safeIndex) ? daily[safeIndex] : nil
        let weekMin = daily.map(\.tempMinC).min() ?? data.current.temperatureC
        let weekMax = daily.map(\.tempMaxC).max() ?? data.current.temperatureC
        let hourlyTitle = safeIndex == 0
            ? "Prossime ore"
            : "Previsioni · \(day?.dayLabel ?? "")"

        return VStack(alignment: .leading, spacing: 14) {
            if let error {
                Text("Aggiornamento non riuscito: \(error)")
                    .font(.system(size: 12))
                    .foregroundStyle(Color(weatherHex: 0x8C3636))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 14).fill(Color(weatherHex: 0xFCE4E4)))
            }

            CurrentBlock(current: data.current, day: day)

            if !daily.isEmpty {
                DaySelectorBar(daily: daily, selectedIndex: safeIndex) { index in
                    selectedDayIndex = index
                }
            }

            HourlyTable(title: hourlyTitle, hours: hourlyHours(data: data, index: safeIndex))
                .id(safeIndex)
                .transition(.opacity)

            if !daily.isEmpty {
                DailyForecastCard(
                    daily: daily,
                    selectedIndex: safeIndex,
                    weekMin: weekMin,
                    weekMax: weekMax
                ) { index in
                    selectedDayIndex = index
                    withAnimation { proxy.scrollTo("weatherTop", anchor: .top) }
                }
            }

            Text("Dati meteo Open-Meteo · Quota 1.421 m s.l.m. · Trascina per aggiornare")
                .font(.system(size: 11))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 4)
        }
        .id("weatherTop")
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .animation(.easeInOut(duration: 0.3), value: safeIndex)
    }

    private func hourlyHours(data: WeatherData, index: Int) -> [HourlyForecast] {
        let hours: [HourlyForecast]
        if index == 0 {
            hours = data.next24Hours
        } else if data.daily.indices.contains(index) {
            hours = data.hourlyByDate[data.daily[index].dateIso] ?? []
        } else {
            hours = []
        }
        return hours.enumerated().filter { $0.offset % 3 == 0 }.map(\.element)
    }

    private var loadingView: some View {
        VStack(spacing: 12) {
            ProgressView()
            Text("Caricamento meteo Capracotta...")
                .font(.system(size: 14))
                .foregroundStyle(.secondary)
        }
    }

    private func errorView(_ message: String) -> some View {
        VStack(spacing: 12) {
            Image(systemName: "cloud.fill")
                .font(.system(size: 44))
                .foregroundStyle(Color(weatherHex: 0xD4726A))
            Text("Impossibile recuperare i dati meteo")
                .font(.system(size: 16, weight: .bold))
                .multilineTextAlignment(.center)
            Text(message)
                .font(.system(size: 12))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            Button {
                Task { await viewModel.refresh() }
            } label: {
                Label("Riprova", systemImage: "arrow.clockwise")
            }
            .buttonStyle(.borderedProminent)
        }
        .padding(24)
        .frame(maxWidth: .infinity)
        .background(RoundedRectangle(cornerRadius: 20).fill(Color(weatherHex: 0xFDFEFE)))
        .shadow(color: .black.opacity(0.1), radius: 3, y: 1)
        .padding(24)
    }
}

private struct CurrentBlock: View {
    let current: CurrentWeather
    let day: DailyForecast?

    var body: some View {
        let description = WeatherStyle.description(current.weatherCode)

        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("\(WeatherStyle.roundInt(current.temperatureC))°")
                        .font(.system(size: 56, weight: .bold))
                        .foregroundStyle(weatherInk)
                    Text(description)
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(weatherSubtleInk)
                }
                Spacer(minLength: 8)
                ZStack {
                    Circle()
                        .fill(Color.white.opacity(0.45))
                        .frame(width: 82, height: 82)
                    Image(systemName: WeatherStyle.symbol(current.weatherCode, isDay: current.isDay))
                        .font(.system(size: 48))
                        .foregroundStyle(WeatherStyle.tint(current.weatherCode, isDay: current.isDay, onHero: true))
                }
                .accessibilityLabel(description)
            }

            if let day {
                HStack {
                    Text("Min \(WeatherStyle.roundInt(day.tempMinC))° · Max \(WeatherStyle.roundInt(day.tempMaxC))°")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(weatherInk)
                    Spacer()
                    Text("Percepita \(WeatherStyle.roundInt(current.apparentTemperatureC))°")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(weatherSubtleInk)
                }
            }

            Rectangle()
                .fill(Color.white.opacity(0.5))
                .frame(height: 1)

            GeometryReader { geo in
                let unit = geo.size.width / 3.4
                HStack(spacing: 0) {
                    heroStat(
                        "Vento",
                        "\(WeatherStyle.roundInt(current.windSpeedKmh)) km/h \(WeatherStyle.windDirectionLabel(current.windDirectionDeg))"
                    )
                    .frame(width: unit * 1.4)
                    heroStat("Raffiche", "\(WeatherStyle.roundInt(current.windGustsKmh)) km/h")
                        .frame(width: unit)
                    heroStat("Umidità", "\(current.humidityPercent)%")
                        .frame(width: unit)
                }
            }
            .frame(height: 40)

            if let day {
                let alba = String(day.sunrise.weatherSubstringAfter("T").prefix(5))
                let tramonto = String(day.sunset.weatherSubstringAfter("T").prefix(5))
                Text("Alba \(alba) · Tramonto \(tramonto)")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(weatherSubtleInk)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            LinearGradient(
                colors: WeatherStyle.heroGradient(current.weatherCode, isDay: current.isDay),
                startPoint: .top,
                endPoint: .bottom
            )
        )
        .clipShape(RoundedRectangle(cornerRadius: 24))
        .shadow(color: .black.opacity(0.12), radius: 3, y: 1)
    }

    private func heroStat(_ label: String, _ value: String) -> some View {
        VStack(spacing: 0) {
            Text(label)
                .font(.system(size: 11))
                .foregroundStyle(weatherSubtleInk)
            Text(value)
                .font(.system(size: 12, weight: .bold))
                .foregroundStyle(weatherInk)
                .multilineTextAlignment(.center)
        }
    }
}

private struct DaySelectorBar: View {
    let daily: [DailyForecast]
    let selectedIndex: Int
    let onSelect: (Int) -> Void

    var body: some View {
        let canGoPrev = selectedIndex > 0
        let canGoNext = selectedIndex < daily.count - 1

        HStack(spacing: 0) {
            Button {
                onSelect(selectedIndex - 1)
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(canGoPrev ? Color(weatherHex: 0x4573A3) : Color(weatherHex: 0xA0B4C8))
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)
            .disabled(!canGoPrev)
            .accessibilityLabel("Giorno precedente")

            ScrollViewReader { proxy in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(Array(daily.enumerated()), id: \.element.dateIso) { index, day in
                            pill(day: day, index: index)
                                .id(index)
                        }
                    }
                    .padding(.horizontal, 4)
                }
                .onAppear { proxy.scrollTo(selectedIndex, anchor: .center) }
                .onChange(of: selectedIndex) { newValue in
                    withAnimation { proxy.scrollTo(newValue, anchor: .center) }
                }
            }
            .frame(maxWidth: .infinity)

            Button {
                onSelect(selectedIndex + 1)
            } label: {
                Image(systemName: "chevron.right")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(canGoNext ? Color(weatherHex: 0x4573A3) : Color(weatherHex: 0xA0B4C8))
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)
            .disabled(!canGoNext)
            .accessibilityLabel("Giorno successivo")
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 6)
        .background(RoundedRectangle(cornerRadius: 18).fill(Color(weatherHex: 0xEAF1FA)))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color(weatherHex: 0xD5E3F4), lineWidth: 1))
    }

    private func pill(day: DailyForecast, index: Int) -> some View {
        let isSelected = index == selectedIndex
        return Button {
            onSelect(index)
        } label: {
            HStack(spacing: 6) {
                Text(day.dayLabel)
                    .font(.system(size: 12, weight: isSelected ? .bold : .medium))
                    .foregroundStyle(isSelected ? Color.white : Color(weatherHex: 0x28415B))
                Image(systemName: WeatherStyle.symbol(day.weatherCode, isDay: true))
                    .font(.system(size: 16))
                    .foregroundStyle(
                        isSelected
                            ? Color.white
                            : WeatherStyle.tint(day.weatherCode, isDay: true, onHero: false)
                    )
                Text("\(WeatherStyle.roundInt(day.tempMaxC))°")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(isSelected ? Color.white : Color(weatherHex: 0x5C728A))
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .background(Capsule().fill(isSelected ? Color(weatherHex: 0x5D8EC1) : Color(weatherHex: 0xF8FBFF)))
            .overlay {
                if !isSelected {
                    Capsule().stroke(Color(weatherHex: 0xD4E1F0), lineWidth: 1)
                }
            }
        }
        .buttonStyle(.plain)
    }
}

private struct HourlyTable: View {
    let title: String
    let hours: [HourlyForecast]

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.system(size: 14, weight: .bold))
                .foregroundStyle(Color(weatherHex: 0x1D3853))
                .padding(.horizontal, 16)

            if hours.isEmpty {
                Text("Nessun dato orario disponibile")
                    .font(.system(size: 12))
                    .foregroundStyle(weatherSecondary)
                    .padding(.horizontal, 16)
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 0) {
                        row("Ora", hours: hours, shaded: true) { hour in
                            let isNow = hour.hourLabel == "Ora"
                            Text(isNow ? "Adesso" : hour.hourLabel)
                                .font(.system(size: 12, weight: .bold))
                                .foregroundStyle(isNow ? Color(weatherHex: 0x1B4570) : Color(weatherHex: 0x4B6278))
                        }
                        row("Cielo", hours: hours, shaded: false) { hour in
                            Image(systemName: WeatherStyle.symbol(hour.weatherCode, isDay: hour.isDay))
                                .font(.system(size: 24))
                                .foregroundStyle(WeatherStyle.tint(hour.weatherCode, isDay: hour.isDay, onHero: false))
                        }
                        row("Temp.", hours: hours, shaded: true) { hour in
                            Text("\(WeatherStyle.roundInt(hour.temperatureC))°")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(Color(weatherHex: 0x19324A))
                        }
                        row("Pioggia", hours: hours, shaded: false) { hour in
                            let prob = hour.precipitationProbability
                            Text(prob > 0 ? "\(prob)%" : "–")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(Color(weatherHex: 0x4B77A6))
                        }
                        row("Neve", hours: hours, shaded: true) { hour in
                            let snow = hour.snowfallCm
                            Text(snow >= 0.1 ? String(format: "%.1f", snow).replacingOccurrences(of: ".", with: ",") + "cm" : "–")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(snow >= 0.1 ? Color(weatherHex: 0x348AC7) : Color(weatherHex: 0x4B77A6))
                        }
                    }
                }
            }
        }
        .padding(.vertical, 14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 20).fill(weatherCardFill))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(weatherCardStroke, lineWidth: 1))
        .shadow(color: .black.opacity(0.08), radius: 2, y: 1)
    }

    private func row<Cell: View>(
        _ label: String,
        hours: [HourlyForecast],
        shaded: Bool,
        @ViewBuilder cell: @escaping (HourlyForecast) -> Cell
    ) -> some View {
        HStack(spacing: 0) {
            Text(label)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(Color(weatherHex: 0x4B6278))
                .padding(.leading, 14)
                .frame(width: 84, height: 40, alignment: .leading)
            ForEach(Array(hours.enumerated()), id: \.offset) { _, hour in
                cell(hour)
                    .frame(width: 60, height: 40)
            }
        }
        .background(shaded ? Color(weatherHex: 0xEDF3FA) : Color.clear)
    }
}

private struct DailyForecastCard: View {
    let daily: [DailyForecast]
    let selectedIndex: Int
    let weekMin: Double
    let weekMax: Double
    let onSelect: (Int) -> Void

    var body: some View {
        let span = max(weekMax - weekMin, 1.0)

        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center) {
                Text("Prossimi \(daily.count) giorni")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(Color(weatherHex: 0x1D3853))
                Spacer()
                Text("Tocca un giorno")
                    .font(.system(size: 11))
                    .foregroundStyle(weatherSecondary)
            }

            Color.clear.frame(height: 2)

            ForEach(Array(daily.enumerated()), id: \.element.dateIso) { index, day in
                if index > 0 {
                    Rectangle()
                        .fill(Color(weatherHex: 0xDCE6F2))
                        .frame(height: 1)
                }
                DailyRow(
                    day: day,
                    isSelected: index == selectedIndex,
                    isFirst: index == 0,
                    weekMin: weekMin,
                    span: span
                ) {
                    onSelect(index)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 20).fill(weatherCardFill))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(weatherCardStroke, lineWidth: 1))
        .shadow(color: .black.opacity(0.08), radius: 2, y: 1)
    }
}

private struct DailyRow: View {
    let day: DailyForecast
    let isSelected: Bool
    let isFirst: Bool
    let weekMin: Double
    let span: Double
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 0) {
                Text(day.dayLabel)
                    .font(.system(size: 14, weight: isSelected || isFirst ? .bold : .medium))
                    .foregroundStyle(isSelected ? Color(weatherHex: 0x285582) : Color(weatherHex: 0x1F3851))
                    .frame(width: 72, alignment: .leading)

                HStack(spacing: 6) {
                    Image(systemName: WeatherStyle.symbol(day.weatherCode, isDay: true))
                        .font(.system(size: 22))
                        .foregroundStyle(WeatherStyle.tint(day.weatherCode, isDay: true, onHero: false))
                    if let info = infoText {
                        Text(info.text)
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundStyle(info.color)
                    }
                }
                .frame(width: 70, alignment: .leading)

                Text("\(WeatherStyle.roundInt(day.tempMinC))°")
                    .font(.system(size: 14))
                    .foregroundStyle(weatherSecondary)
                    .frame(width: 34, alignment: .trailing)

                bar
                    .padding(.horizontal, 8)

                Text("\(WeatherStyle.roundInt(day.tempMaxC))°")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(Color(weatherHex: 0x1A3147))
                    .frame(width: 34, alignment: .trailing)
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 9)
            .background(
                RoundedRectangle(cornerRadius: 12)
                    .fill(isSelected ? Color(weatherHex: 0xDFEEFC) : Color.clear)
            )
            .contentShape(RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
    }

    private var infoText: (text: String, color: Color)? {
        if day.snowfallSumCm >= 0.5 {
            return ("\(WeatherStyle.roundInt(day.snowfallSumCm))cm", Color(weatherHex: 0x348AC7))
        }
        if day.precipitationProbMax >= 15 {
            return ("\(day.precipitationProbMax)%", Color(weatherHex: 0x4B77A6))
        }
        return nil
    }

    private var bar: some View {
        let startFraction = min(max((day.tempMinC - weekMin) / span, 0), 1)
        let endFraction = min(max((day.tempMaxC - weekMin) / span, startFraction), 1)
        let barFraction = min(max(endFraction - startFraction, 0.08), 1 - startFraction)

        return GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(Color(weatherHex: 0xE2ECF7))
                Capsule()
                    .fill(
                        LinearGradient(
                            colors: [Color(weatherHex: 0x7EC8F2), Color(weatherHex: 0xF4A982)],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    .frame(width: geo.size.width * barFraction)
                    .offset(x: geo.size.width * startFraction)
            }
        }
        .frame(height: 6)
        .frame(maxWidth: .infinity)
    }
}

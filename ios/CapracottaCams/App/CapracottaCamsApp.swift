import SwiftUI
import UIKit

@main
struct CapracottaCamsApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}

enum AppTab: String, CaseIterable {
    case webcams
    case live
    case weather
    case timelapse

    var title: String {
        switch self {
        case .webcams: return "Capracotta Webcam"
        case .live: return "Capracotta Live"
        case .weather: return "Meteo Capracotta"
        case .timelapse: return "Timelapse Capracotta"
        }
    }

    var icon: String {
        switch self {
        case .webcams: return "camera.fill"
        case .live: return "video.fill"
        case .weather: return "sun.max.fill"
        case .timelapse: return "timelapse"
        }
    }

    var badgeColor: Color {
        switch self {
        case .webcams: return Color.cam(0x1F4B7A)
        case .live: return Color.cam(0x7D2828)
        case .weather: return Color.cam(0x7D4E15)
        case .timelapse: return Color.cam(0x4A3480)
        }
    }
}

struct ScheduleRequest: Identifiable {
    let id = UUID()
    let webcamId: String
    let webcamName: String
}

@MainActor
final class RootModel: ObservableObject {
    @Published var tab: AppTab = .webcams
    let webcamModel = WebcamViewModel()
    @Published var scheduleRequest: ScheduleRequest?
    @Published var showSettings = false
    let timelapse = TimelapseEngine.shared
}

private struct SettingsRequest: Identifiable {
    let id = UUID()
}

struct RootView: View {
    @StateObject private var model = RootModel()
    @State private var settingsRequest: SettingsRequest?
    @State private var refreshWebcamsToken = 0
    @State private var refreshLiveToken = 0
    @State private var refreshWeatherToken = 0

    var body: some View {
        VStack(spacing: 0) {
            topBar
            content
            bottomBar
        }
        .background(Color.cam(0xE3EBF6).ignoresSafeArea())
        .sheet(item: $settingsRequest) { _ in
            CamSettingsView()
        }
        .sheet(item: $model.scheduleRequest) { request in
            ScheduleTimelapseDialog(
                webcamId: request.webcamId,
                webcamName: request.webcamName,
                onConfirm: { id, duration, interval, fps, startAt in
                    model.timelapse.start(
                        webcamId: id,
                        durationMinutes: duration,
                        intervalSeconds: interval,
                        fps: fps,
                        startAt: startAt
                    )
                    model.tab = .timelapse
                    model.scheduleRequest = nil
                },
                onDismiss: { model.scheduleRequest = nil }
            )
        }
    }

    private var subtitle: String {
        switch model.tab {
        case .webcams:
            return "Appennino Molisano · \(model.webcamModel.states.count) punti attivi"
        case .live:
            return "Dirette streaming"
        case .weather:
            return "1.421 m s.l.m. · Appennino Molisano"
        case .timelapse:
            if let p = model.timelapse.progress {
                return "In corso: \(p.webcamName) (\(p.capturedFrames)/\(p.expectedFrames))"
            }
            return "Registrazione MP4"
        }
    }

    private var topBar: some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(model.tab.title)
                    .font(.title3.weight(.bold))
                    .foregroundColor(Color.cam(0x1A344D))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(subtitle)
                    .font(.caption)
                    .foregroundColor(Color.cam(0x5A748F))
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            if model.tab == .webcams || model.tab == .live {
                Button {
                    settingsRequest = SettingsRequest()
                } label: {
                    Image(systemName: "gearshape.fill")
                        .font(.system(size: 19))
                        .foregroundColor(Color.cam(0x3E6894))
                        .frame(width: 40, height: 40)
                }
                .accessibilityLabel("Impostazioni")
            }
            if model.tab != .timelapse {
                Button {
                    switch model.tab {
                    case .webcams:
                        model.webcamModel.refresh()
                        refreshWebcamsToken += 1
                    case .live:
                        refreshLiveToken += 1
                    case .weather:
                        refreshWeatherToken += 1
                    case .timelapse:
                        break
                    }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundColor(Color.cam(0x3E6894))
                        .frame(width: 40, height: 40)
                }
                .accessibilityLabel("Aggiorna")
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 8)
        .background(Color.cam(0xEDF3FA).ignoresSafeArea(edges: .top))
    }

    @ViewBuilder
    private var content: some View {
        switch model.tab {
        case .webcams:
            WebcamScreen(model: model.webcamModel, refreshToken: refreshWebcamsToken)
        case .live:
            LiveScreen(
                refreshToken: refreshLiveToken,
                onScheduleTimelapse: { webcamId, label in
                    let name = WebcamSources.all.first(where: { $0.id == webcamId })?.name ?? label
                    model.scheduleRequest = ScheduleRequest(webcamId: webcamId, webcamName: name)
                }
            )
        case .weather:
            WeatherScreen()
        case .timelapse:
            TimelapseScreen()
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 0) {
            Divider().background(Color.cam(0xC9D8E8))
            HStack(spacing: 4) {
                ForEach(AppTab.allCases, id: \.self) { tab in
                    bottomItem(tab)
                }
            }
            .padding(.horizontal, 8)
            .frame(height: 50)
        }
        .background(Color.cam(0xEDF3FA).ignoresSafeArea(edges: .bottom))
    }

    private func bottomItem(_ tab: AppTab) -> some View {
        let selected = model.tab == tab
        let color = selected ? tab.badgeColor : Color.cam(0x5D7288)
        return Button {
            model.tab = tab
        } label: {
            HStack(spacing: 4) {
                ZStack(alignment: .topTrailing) {
                    Image(systemName: tab.icon)
                        .font(.system(size: 14, weight: .semibold))
                    if tab == .timelapse && model.timelapse.progress != nil {
                        Circle()
                            .fill(Color.cam(0x7C5CD6))
                            .frame(width: 6, height: 6)
                            .offset(x: 3, y: -2)
                    }
                }
                Text(tab.rawValue == "webcams" ? "Webcam" : tab == .live ? "Live" : tab == .weather ? "Meteo" : "Timelapse")
                    .font(.caption2.weight(selected ? .bold : .medium))
                    .lineLimit(1)
            }
            .foregroundColor(color)
            .frame(maxWidth: .infinity)
            .frame(height: 36)
            .background(
                Capsule().fill(selected ? tab.badgeColor.opacity(0.13) : Color.clear)
            )
        }
        .buttonStyle(.plain)
    }
}

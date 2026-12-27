import AVKit
import SwiftUI
import UIKit

private struct DurationOption: Identifiable {
    let minutes: Int
    let label: String
    var id: Int { minutes }
}

private struct IntervalOption: Identifiable {
    let seconds: Int
    let label: String
    var id: Int { seconds }
}

private struct FpsOption: Identifiable {
    let fps: Int
    let label: String
    var id: Int { fps }
}

private let durationOptions = [
    DurationOption(minutes: 5, label: "5 min"),
    DurationOption(minutes: 15, label: "15 min"),
    DurationOption(minutes: 30, label: "30 min"),
    DurationOption(minutes: 60, label: "1 ora"),
    DurationOption(minutes: 120, label: "2 ore"),
    DurationOption(minutes: 240, label: "4 ore"),
    DurationOption(minutes: 360, label: "6 ore"),
    DurationOption(minutes: 720, label: "12 ore"),
    DurationOption(minutes: 1440, label: "24 ore"),
]

private let intervalOptions = [
    IntervalOption(seconds: 15, label: "15 sec"),
    IntervalOption(seconds: 30, label: "30 sec"),
    IntervalOption(seconds: 60, label: "1 min"),
    IntervalOption(seconds: 120, label: "2 min"),
    IntervalOption(seconds: 300, label: "5 min"),
    IntervalOption(seconds: 600, label: "10 min"),
    IntervalOption(seconds: 900, label: "15 min"),
]

private let fpsOptions = [
    FpsOption(fps: 6, label: "6 fps · Lento"),
    FpsOption(fps: 10, label: "10 fps · Normale"),
    FpsOption(fps: 15, label: "15 fps · Fluido"),
]

private func formatDurationMinutes(_ minutes: Int) -> String {
    if minutes < 60 { return "\(minutes) min" }
    if minutes % 60 == 0 {
        let h = minutes / 60
        return h == 1 ? "1 ora" : "\(h) ore"
    }
    return "\(minutes / 60)h \(minutes % 60)m"
}

private func formatIntervalSeconds(_ seconds: Int) -> String {
    if seconds < 60 { return "\(seconds) sec" }
    if seconds % 60 == 0 { return "\(seconds / 60) min" }
    return "\(seconds / 60)m \(seconds % 60)s"
}

private func stepForDuration(_ minutes: Int) -> Int {
    if minutes < 30 { return 5 }
    if minutes < 120 { return 15 }
    return 60
}

private func stepForInterval(_ seconds: Int) -> Int {
    if seconds < 60 { return 15 }
    if seconds < 300 { return 30 }
    return 60
}

struct TimelapseScreen: View {
    @ObservedObject private var engine = TimelapseEngine.shared

    @State private var webcamId = WebcamSources.all.first?.id ?? ""
    @State private var durationMinutes = 30
    @State private var intervalSeconds = 60
    @State private var fps = 10
    @State private var playingRecord: TimelapseRecord?

    private var expectedShots: Int {
        max(1, (durationMinutes * 60) / max(1, intervalSeconds) + 1)
    }

    private var estimatedVideoSec: Double {
        Double(expectedShots) / Double(max(1, fps))
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if let status = engine.statusMessage {
                    statusBanner(status)
                }
                if let progress = engine.progress {
                    ActiveTimelapseCard(progress: progress)
                }
                configCard

                HStack {
                    Text("I miei Timelapse")
                        .font(.headline)
                        .foregroundColor(Color.cam(0x1A3147))
                    Spacer()
                    Text("\(engine.records.count) video")
                        .font(.caption)
                        .foregroundColor(Color.cam(0x5D7388))
                }
                .padding(.horizontal, 4)
                .padding(.top, 4)

                if engine.records.isEmpty {
                    emptyRecords
                } else {
                    ForEach(engine.records) { record in
                        TimelapseRecordCard(
                            record: record,
                            onPlay: { playingRecord = record },
                            onShare: { shareRecord(record) },
                            onDelete: { engine.deleteRecord(record.id) }
                        )
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(Color.cam(0xF5F8FC).ignoresSafeArea())
        .fullScreenCover(item: $playingRecord) { record in
            TimelapsePlayerView(record: record, onShare: { shareRecord(record) })
        }
    }

    private func statusBanner(_ message: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "bell.badge.fill")
                .foregroundColor(Color.cam(0x2D7654))
            Text(message)
                .font(.footnote.weight(.medium))
                .foregroundColor(Color.cam(0x1F543B))
                .frame(maxWidth: .infinity, alignment: .leading)
            Button {
                engine.clearStatusMessage()
            } label: {
                Image(systemName: "xmark")
                    .font(.caption.weight(.bold))
                    .foregroundColor(Color.cam(0x2D7654))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Chiudi")
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(Color.cam(0xE7F5EE))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color.cam(0xC3E6D3), lineWidth: 1))
        )
    }

    private var emptyRecords: some View {
        VStack(spacing: 6) {
            Image(systemName: "film")
                .font(.system(size: 30))
                .foregroundColor(Color.cam(0x8AA4BE))
            Text("Nessun timelapse creato")
                .font(.subheadline.weight(.semibold))
                .foregroundColor(Color.cam(0x334E68))
            Text("Configura webcam, durata e intervallo qui sopra. Riceverai una notifica appena il video è pronto.")
                .font(.footnote)
                .foregroundColor(Color.cam(0x5D7388))
                .multilineTextAlignment(.center)
        }
        .padding(22)
        .frame(maxWidth: .infinity)
        .background(
            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(Color.cam(0xF6F9FE))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(Color.cam(0xDCE7F5), lineWidth: 1))
        )
    }

    private var configCard: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 10) {
                Circle()
                    .fill(Color.cam(0xE6DDFB))
                    .frame(width: 36, height: 36)
                    .overlay(Image(systemName: "timelapse").font(.system(size: 16, weight: .semibold)).foregroundColor(Color.cam(0x5A4396)))
                VStack(alignment: .leading, spacing: 2) {
                    Text("Crea nuovo Timelapse")
                        .font(.headline)
                        .foregroundColor(Color.cam(0x1A3147))
                    Text("Scatta in background e avvisa a fine creazione")
                        .font(.caption2)
                        .foregroundColor(Color.cam(0x5D7388))
                }
            }

            sectionHeader("camera.fill", "1. Quale webcam", Color.cam(0x3B76A8), Color.cam(0xD6EAFB))
            VStack(spacing: 8) {
                ForEach(WebcamSources.all) { cam in
                    let isSelected = cam.id == webcamId
                    Button {
                        webcamId = cam.id
                    } label: {
                        HStack(spacing: 8) {
                            VStack(alignment: .leading, spacing: 1) {
                                Text(cam.name)
                                    .font(.subheadline.weight(isSelected ? .bold : .medium))
                                    .foregroundColor(Color.cam(0x1A3147))
                                    .lineLimit(1)
                                Text(cam.source)
                                    .font(.caption2)
                                    .foregroundColor(Color.cam(0x5D7388))
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            if isSelected {
                                Circle()
                                    .fill(Color.cam(0x4A78A8))
                                    .frame(width: 22, height: 22)
                                    .overlay(Image(systemName: "checkmark").font(.system(size: 11, weight: .bold)).foregroundColor(.white))
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .fill(isSelected ? Color.cam(0xDFEEFC) : Color.white)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                                        .stroke(isSelected ? Color.cam(0x6B9FD1) : Color.cam(0xDDE7F3), lineWidth: isSelected ? 1.5 : 1)
                                )
                        )
                    }
                    .buttonStyle(.plain)
                }
            }

            Divider().background(Color.cam(0xE1EAF5))

            HStack {
                sectionHeader("clock", "2. Per quanto tempo", Color.cam(0x2D7D8C), Color.cam(0xCEEBF0))
                Spacer()
                StepperBadge(
                    value: formatDurationMinutes(durationMinutes),
                    onDecrease: { durationMinutes = max(2, durationMinutes - stepForDuration(durationMinutes)) },
                    onIncrease: { durationMinutes = min(1440, durationMinutes + stepForDuration(durationMinutes)) }
                )
            }
            FlowLayout(spacing: 8) {
                ForEach(durationOptions) { option in
                    PastelChip(
                        label: option.label,
                        selected: durationMinutes == option.minutes,
                        selectedBg: Color.cam(0xD2EEF2),
                        selectedBorder: Color.cam(0x63B3C1),
                        selectedText: Color.cam(0x1C5B66)
                    ) { durationMinutes = option.minutes }
                }
            }

            Divider().background(Color.cam(0xE1EAF5))

            HStack {
                sectionHeader("timelapse", "3. Ogni quanto scattare", Color.cam(0x6B58A6), Color.cam(0xE4DCF8))
                Spacer()
                StepperBadge(
                    value: formatIntervalSeconds(intervalSeconds),
                    onDecrease: { intervalSeconds = max(10, intervalSeconds - stepForInterval(intervalSeconds)) },
                    onIncrease: { intervalSeconds = min(3600, intervalSeconds + stepForInterval(intervalSeconds)) }
                )
            }
            FlowLayout(spacing: 8) {
                ForEach(intervalOptions) { option in
                    PastelChip(
                        label: option.label,
                        selected: intervalSeconds == option.seconds,
                        selectedBg: Color.cam(0xE6DDFB),
                        selectedBorder: Color.cam(0x9E8BD6),
                        selectedText: Color.cam(0x45327A)
                    ) { intervalSeconds = option.seconds }
                }
            }
            if intervalSeconds < 60 {
                Text("Nota: molte webcam aggiornano l'immagine ogni 1–5 minuti.")
                    .font(.caption2)
                    .foregroundColor(Color.cam(0x6A5D8F))
            }

            Divider().background(Color.cam(0xE1EAF5))

            sectionHeader("speedometer", "4. Velocità video finale", Color.cam(0xC4752B), Color.cam(0xFFE5C4))
            FlowLayout(spacing: 8) {
                ForEach(fpsOptions) { option in
                    PastelChip(
                        label: option.label,
                        selected: fps == option.fps,
                        selectedBg: Color.cam(0xFFE9CC),
                        selectedBorder: Color.cam(0xE0A75E),
                        selectedText: Color.cam(0x7D4914)
                    ) { fps = option.fps }
                }
            }

            summaryBox(
                title: "Scatti previsti: \(expectedShots)",
                subtitle: "Ogni \(formatIntervalSeconds(intervalSeconds)) per \(formatDurationMinutes(durationMinutes))",
                videoText: String(format: "Video ~%.1fs", estimatedVideoSec)
            )

            Button {
                launch()
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "film")
                    Text(startButtonTitle)
                        .fontWeight(.bold)
                }
                .font(.subheadline)
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 48)
                .background(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .fill(Color.cam(0x5E8EC2).opacity(canStart ? 1 : 0.45))
                )
            }
            .disabled(!canStart)
            .buttonStyle(.plain)
        }
        .padding(18)
        .background(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(Color.cam(0xF6F9FE))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(Color.cam(0xDCE7F5), lineWidth: 1))
        )
    }

    private var canStart: Bool {
        engine.progress == nil && expectedShots >= 2
    }

    private var startButtonTitle: String {
        if engine.progress != nil { return "Timelapse già in esecuzione" }
        if expectedShots < 2 { return "Aumenta durata o riduci intervallo" }
        return "Avvia Timelapse in background"
    }

    private func launch() {
        if durationMinutes * 60 < intervalSeconds {
            engine.setStatus("La durata deve essere maggiore o uguale all'intervallo")
            return
        }
        guard expectedShots >= 2 else { return }
        engine.start(webcamId: webcamId, durationMinutes: durationMinutes, intervalSeconds: intervalSeconds, fps: fps)
        Task {
            _ = await TimelapseNotifications.requestAuthorizationIfNeeded()
        }
    }

    private func shareRecord(_ record: TimelapseRecord) {
        let url = URL(fileURLWithPath: record.localFilePath)
        let sheet = UIActivityViewController(activityItems: [url, "Timelapse \(record.webcamName) – Capracotta"], applicationActivities: nil)
        if let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
           let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController {
            var top = root
            while let presented = top.presentedViewController { top = presented }
            sheet.popoverPresentationController?.sourceView = top.view
            top.present(sheet, animated: true)
        }
    }
}

// MARK: - Componenti

private func sectionHeader(_ icon: String, _ title: String, _ tint: Color, _ bg: Color) -> some View {
    HStack(spacing: 8) {
        Circle()
            .fill(bg)
            .frame(width: 26, height: 26)
            .overlay(Image(systemName: icon).font(.system(size: 12, weight: .semibold)).foregroundColor(tint))
        Text(title)
            .font(.subheadline.weight(.bold))
            .foregroundColor(Color.cam(0x1D3853))
    }
}

private struct StepperBadge: View {
    let value: String
    let onDecrease: () -> Void
    let onIncrease: () -> Void

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onDecrease) {
                Image(systemName: "minus")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color.cam(0x3E6894))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Riduci")
            Text(value)
                .font(.caption.weight(.bold))
                .foregroundColor(Color.cam(0x1A3147))
                .padding(.horizontal, 4)
            Button(action: onIncrease) {
                Image(systemName: "plus")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color.cam(0x3E6894))
                    .frame(width: 28, height: 28)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Aumenta")
        }
        .padding(.horizontal, 2)
        .padding(.vertical, 1)
        .background(
            Capsule()
                .fill(Color.cam(0xEDF3FA))
                .overlay(Capsule().stroke(Color.cam(0xD0DFEF), lineWidth: 1))
        )
    }
}

private struct PastelChip: View {
    let label: String
    let selected: Bool
    let selectedBg: Color
    let selectedBorder: Color
    let selectedText: Color
    let onClick: () -> Void

    var body: some View {
        Button(action: onClick) {
            Text(label)
                .font(.caption.weight(selected ? .bold : .medium))
                .foregroundColor(selected ? selectedText : Color.cam(0x425970))
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    Capsule()
                        .fill(selected ? selectedBg : Color.white)
                        .overlay(Capsule().stroke(selected ? selectedBorder : Color.cam(0xD7E3F0), lineWidth: selected ? 1.5 : 1))
                )
        }
        .buttonStyle(.plain)
    }
}

private func summaryBox(title: String, subtitle: String, videoText: String) -> some View {
    HStack {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.subheadline.weight(.bold))
                .foregroundColor(Color.cam(0x1D3B59))
            Text(subtitle)
                .font(.caption2)
                .foregroundColor(Color.cam(0x56708A))
                .multilineTextAlignment(.leading)
        }
        Spacer(minLength: 8)
        Text(videoText)
            .font(.caption.weight(.bold))
            .foregroundColor(Color.cam(0x1E4A75))
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Capsule().fill(Color.cam(0xD6E8FA)))
    }
    .padding(.horizontal, 14)
    .padding(.vertical, 12)
    .background(
        RoundedRectangle(cornerRadius: 16, style: .continuous)
            .fill(Color.cam(0xEEF5FD))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(Color.cam(0xD2E4F8), lineWidth: 1))
    )
}

private struct ActiveTimelapseCard: View {
    let progress: TimelapseProgress
    @ObservedObject private var engine = TimelapseEngine.shared
    @State private var now = Date()
    @State private var thumbnail: UIImage?

    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Group {
                    if let thumbnail {
                        Image(uiImage: thumbnail)
                            .resizable()
                            .aspectRatio(contentMode: .fill)
                    } else {
                        Color.white.opacity(0.6)
                            .overlay(Image(systemName: "timelapse").font(.system(size: 24)).foregroundColor(Color.cam(0x5A4396)))
                    }
                }
                .frame(width: 62, height: 62)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                VStack(alignment: .leading, spacing: 2) {
                    Text(progress.phase == .capturing ? "Cattura in corso" : "Creazione video MP4...")
                        .font(.caption.weight(.bold))
                        .foregroundColor(Color.cam(0x4A3480))
                    Text(progress.webcamName)
                        .font(.subheadline.weight(.bold))
                        .foregroundColor(Color.cam(0x1A3147))
                        .lineLimit(1)
                    Text(detailText)
                        .font(.caption2)
                        .foregroundColor(Color.cam(0x394F66))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            ProgressView(value: fraction)
                .tint(Color.cam(0x5A4396))

            HStack(spacing: 10) {
                if progress.phase == .capturing {
                    Button {
                        engine.finishNow()
                    } label: {
                        Label("Genera ora", systemImage: "film")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 40)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.cam(0x5A4396).opacity(progress.capturedFrames >= 2 ? 1 : 0.45)))
                    }
                    .disabled(progress.capturedFrames < 2)
                    .buttonStyle(.plain)
                }
                Button {
                    engine.cancel()
                } label: {
                    Label("Annulla", systemImage: "stop.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundColor(Color.cam(0x8C3636))
                        .frame(maxWidth: .infinity)
                        .frame(height: 40)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(Color.white.opacity(0.5))
                                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(Color.cam(0xB85C5C), lineWidth: 1))
                        )
                }
                .buttonStyle(.plain)
            }
        }
        .padding(18)
        .background(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [Color.cam(0xE7DFFA), Color.cam(0xDCEAFB)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(Color.cam(0xC5B8EB), lineWidth: 1))
        )
        .onReceive(timer) { now = $0 }
        .task(id: progress.lastThumbnailPath) {
            if let path = progress.lastThumbnailPath {
                thumbnail = UIImage(contentsOfFile: path)
            }
        }
    }

    private var detailText: String {
        if progress.phase == .capturing {
            let nextSec = max(0, Int(progress.nextCaptureAt.timeIntervalSince(now)))
            let remMin = Int(max(0, progress.endsAt.timeIntervalSince(now)) / 60) + 1
            return "Scatti: \(progress.capturedFrames)/\(progress.expectedFrames) · Prossimo: \(nextSec)s · ~\(remMin) min"
        }
        return "Codifica fotogrammi: \(progress.encodingPercent)%"
    }

    private var fraction: Double {
        if progress.phase == .capturing {
            return min(1, max(0, Double(progress.capturedFrames) / Double(max(1, progress.expectedFrames))))
        }
        return min(1, max(0, Double(progress.encodingPercent) / 100))
    }
}

private struct TimelapseRecordCard: View {
    let record: TimelapseRecord
    let onPlay: () -> Void
    let onShare: () -> Void
    let onDelete: () -> Void

    @State private var thumb: UIImage?

    var body: some View {
        Button(action: onPlay) {
            HStack(spacing: 12) {
                ZStack {
                    if let thumb {
                        Image(uiImage: thumb)
                            .resizable()
                            .aspectRatio(contentMode: .fill)
                    } else {
                        Color.cam(0xDDE9F7)
                    }
                    Circle()
                        .fill(Color.black.opacity(0.55))
                        .frame(width: 32, height: 32)
                        .overlay(Image(systemName: "play.fill").font(.system(size: 13)).foregroundColor(.white))
                }
                .frame(width: 88, height: 64)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(record.webcamName)
                            .font(.subheadline.weight(.bold))
                            .foregroundColor(Color.cam(0x1A3147))
                            .lineLimit(1)
                        if record.isPartial {
                            Text("Parziale")
                                .font(.caption2.weight(.semibold))
                                .foregroundColor(Color.cam(0x7D4914))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(Color.cam(0xFFE5C4)))
                        }
                    }
                    Text("\(dateLabel) · \(record.frameCount) scatti")
                        .font(.caption2)
                        .foregroundColor(Color.cam(0x5D7388))
                    Text(String(format: "%.1fs (%d fps) · %.1f MB", record.videoDurationSec, record.fps, Double(record.fileSizeBytes) / (1024 * 1024)))
                        .font(.caption2.weight(.semibold))
                        .foregroundColor(Color.cam(0x3E6C9B))
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Button(action: onShare) {
                    Image(systemName: "square.and.arrow.up")
                        .font(.system(size: 17))
                        .foregroundColor(Color.cam(0x4A78A8))
                        .frame(width: 34, height: 40)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Condividi video")
                Button(action: onDelete) {
                    Image(systemName: "trash")
                        .font(.system(size: 17))
                        .foregroundColor(Color.cam(0xB55D5D))
                        .frame(width: 34, height: 40)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Elimina video")
            }
            .padding(12)
            .background(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .fill(Color.cam(0xF6F9FE))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(Color.cam(0xDCE7F5), lineWidth: 1))
            )
        }
        .buttonStyle(.plain)
        .task(id: record.thumbnailPath) {
            if let path = record.thumbnailPath {
                thumb = UIImage(contentsOfFile: path)
            }
        }
    }

    private var dateLabel: String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "it_IT")
        formatter.dateFormat = "dd MMM · HH:mm"
        return formatter.string(from: record.createdAt)
    }
}

private struct TimelapsePlayerView: View {
    let record: TimelapseRecord
    let onShare: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            LoopingPlayer(url: URL(fileURLWithPath: record.localFilePath))
                .aspectRatio(16 / 10, contentMode: .fit)
            VStack {
                HStack(spacing: 4) {
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 44, height: 44)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Chiudi")
                    VStack(alignment: .leading, spacing: 1) {
                        Text(record.webcamName)
                            .font(.headline)
                            .foregroundColor(.white)
                            .lineLimit(1)
                        Text(String(format: "%d scatti · %.1fs · %d fps", record.frameCount, record.videoDurationSec, record.fps))
                            .font(.caption2)
                            .foregroundColor(.white.opacity(0.78))
                    }
                    Spacer()
                    Button(action: onShare) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 18))
                            .foregroundColor(.white)
                            .frame(width: 44, height: 44)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Condividi")
                }
                .padding(.horizontal, 6)
                .padding(.vertical, 8)
                .background(Color.black.opacity(0.65).ignoresSafeArea(edges: .top))
                Spacer()
            }
        }
    }
}

private struct LoopingPlayer: UIViewControllerRepresentable {
    let url: URL

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        let item = AVPlayerItem(url: url)
        let player = AVPlayer(playerItem: item)
        player.actionAtItemEnd = .none
        controller.player = player
        controller.showsPlaybackControls = true
        player.play()
        context.coordinator.player = player
        context.coordinator.observer = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak player] _ in
            player?.seek(to: .zero)
            player?.play()
        }
        return controller
    }

    func updateUIViewController(_ controller: AVPlayerViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator {
        var player: AVPlayer?
        var observer: NSObjectProtocol?
        deinit {
            if let observer { NotificationCenter.default.removeObserver(observer) }
        }
    }
}

// MARK: - Programma Timelapse (dalla sezione Live)

struct ScheduleTimelapseDialog: View {
    let webcamId: String
    let webcamName: String
    let onConfirm: (String, Int, Int, Int, Date) -> Void
    let onDismiss: () -> Void

    @State private var startAt = Date().addingTimeInterval(3600)
    @State private var durationMinutes = 60
    @State private var intervalSeconds = 60
    @State private var fps = 10

    private var expectedShots: Int {
        max(1, (durationMinutes * 60) / max(1, intervalSeconds) + 1)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 10) {
                        Circle()
                            .fill(Color.cam(0xE4DCF8))
                            .frame(width: 36, height: 36)
                            .overlay(Image(systemName: "video.fill").font(.system(size: 15)).foregroundColor(Color.cam(0x4A3480)))
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Programma Timelapse")
                                .font(.headline)
                                .foregroundColor(Color.cam(0x1A3147))
                            Text(webcamName)
                                .font(.subheadline)
                                .foregroundColor(Color.cam(0x5D7388))
                                .lineLimit(2)
                        }
                    }

                    sectionHeader("clock", "Inizio", Color.cam(0x2D7D8C), Color.cam(0xCEEBF0))
                    DatePicker("Data e ora di inizio", selection: $startAt, displayedComponents: [.date, .hourAndMinute])
                        .labelsHidden()
                        .datePickerStyle(.compact)
                        .environment(\.locale, Locale(identifier: "it_IT"))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.cam(0xEAF3F8)))

                    Divider().background(Color.cam(0xE1EAF5))

                    sectionHeader("alarm", "Durata", Color.cam(0x2D7D8C), Color.cam(0xCEEBF0))
                    FlowLayout(spacing: 8) {
                        ForEach([30, 60, 120, 180, 240, 360, 720].map { DurationOption(minutes: $0, label: formatDurationMinutes($0)) }) { option in
                            PastelChip(
                                label: option.label,
                                selected: durationMinutes == option.minutes,
                                selectedBg: Color.cam(0xD2EEF2),
                                selectedBorder: Color.cam(0x63B3C1),
                                selectedText: Color.cam(0x1C5B66)
                            ) { durationMinutes = option.minutes }
                        }
                    }

                    Divider().background(Color.cam(0xE1EAF5))

                    sectionHeader("timer", "Ogni quanto scattare", Color.cam(0x6B58A6), Color.cam(0xE4DCF8))
                    FlowLayout(spacing: 8) {
                        ForEach(intervalOptions) { option in
                            PastelChip(
                                label: option.label,
                                selected: intervalSeconds == option.seconds,
                                selectedBg: Color.cam(0xE6DDFB),
                                selectedBorder: Color.cam(0x9E8BD6),
                                selectedText: Color.cam(0x45327A)
                            ) { intervalSeconds = option.seconds }
                        }
                    }
                    if intervalSeconds < 60 {
                        Text("Nota: molte webcam aggiornano l'immagine ogni 1–5 minuti.")
                            .font(.caption2)
                            .foregroundColor(Color.cam(0x6A5D8F))
                    }

                    Divider().background(Color.cam(0xE1EAF5))

                    sectionHeader("speedometer", "Velocità video finale", Color.cam(0xC4752B), Color.cam(0xFFE5C4))
                    FlowLayout(spacing: 8) {
                        ForEach(fpsOptions) { option in
                            PastelChip(
                                label: option.label,
                                selected: fps == option.fps,
                                selectedBg: Color.cam(0xFFE9CC),
                                selectedBorder: Color.cam(0xE0A75E),
                                selectedText: Color.cam(0x7D4914)
                            ) { fps = option.fps }
                        }
                    }

                    summaryBox(
                        title: "Scatti previsti: \(expectedShots)",
                        subtitle: "Ogni \(formatIntervalSeconds(intervalSeconds)) per \(formatDurationMinutes(durationMinutes)), dalle \(formatStart(startAt))",
                        videoText: String(format: "Video ~%.1fs", Double(expectedShots) / Double(max(1, fps)))
                    )
                }
                .padding(20)
            }
            .background(Color.cam(0xF6F9FE))
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Annulla") { onDismiss() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Conferma") {
                        if expectedShots >= 2 {
                            onConfirm(webcamId, durationMinutes, intervalSeconds, fps, startAt)
                        }
                    }
                    .font(.body.weight(.bold))
                    .disabled(expectedShots < 2)
                }
            }
        }
    }

    private func formatStart(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "it_IT")
        formatter.dateFormat = "dd/MM/yyyy · HH:mm"
        return formatter.string(from: date)
    }
}

// MARK: - Flow layout per le chips

private struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0
        var y: CGFloat = 0
        var rowHeight: CGFloat = 0
        var maxX: CGFloat = 0
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > 0 && x + size.width > width {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
            maxX = max(maxX, x - spacing)
        }
        return CGSize(width: proposal.width ?? maxX, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX
        var y = bounds.minY
        var rowHeight: CGFloat = 0
        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > bounds.minX && x + size.width > bounds.maxX {
                x = bounds.minX
                y += rowHeight + spacing
                rowHeight = 0
            }
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}

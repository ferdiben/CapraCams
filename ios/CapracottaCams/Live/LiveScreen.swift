import AVKit
import SwiftUI
import UIKit

struct LiveScreen: View {
    var refreshToken: Int
    var onScheduleTimelapse: ((String, String) -> Void)?

    @ObservedObject private var layout = CamLayout.shared
    @State private var fullscreenID: String?
    @State private var localRefreshToken = 0

    init(refreshToken: Int = 0, onScheduleTimelapse: ((String, String) -> Void)? = nil) {
        self.refreshToken = refreshToken
        self.onScheduleTimelapse = onScheduleTimelapse
    }

    private var streams: [LiveStream] {
        CamLayout.shared.ordered(.live, LiveStreamRepository.catalog) { $0.id }
            .filter { CamLayout.shared.isEnabled(.live, id: $0.id) }
    }

    private var fullscreenPresented: Binding<Bool> {
        Binding(
            get: { fullscreenID != nil },
            set: { if !$0 { fullscreenID = nil } }
        )
    }

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 16) {
                ForEach(streams) { stream in
                    LiveStreamCard(
                        stream: stream,
                        pauseForFullscreen: fullscreenID != nil,
                        refreshToken: refreshToken + localRefreshToken,
                        onFullscreen: { fullscreenID = stream.id },
                        onSchedule: onScheduleTimelapse
                    )
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .refreshable { localRefreshToken += 1 }
        .background(liveColor(0xE3EBF6).ignoresSafeArea())
        .fullScreenCover(isPresented: fullscreenPresented) {
            LiveFullscreenView(streams: streams, selectedID: $fullscreenID, onSchedule: onScheduleTimelapse)
        }
    }
}

private struct LiveStreamCard: View {
    let stream: LiveStream
    let pauseForFullscreen: Bool
    let refreshToken: Int
    let onFullscreen: () -> Void
    let onSchedule: ((String, String) -> Void)?

    @StateObject private var model: LiveViewModel
    @State private var isPlaying = true
    @State private var showUnavailable = false

    init(
        stream: LiveStream,
        pauseForFullscreen: Bool,
        refreshToken: Int,
        onFullscreen: @escaping () -> Void,
        onSchedule: ((String, String) -> Void)?
    ) {
        self.stream = stream
        self.pauseForFullscreen = pauseForFullscreen
        self.refreshToken = refreshToken
        self.onFullscreen = onFullscreen
        self.onSchedule = onSchedule
        _model = StateObject(wrappedValue: LiveViewModel(stream: stream))
    }

    private var playbackAllowed: Bool {
        isPlaying && !pauseForFullscreen
    }

    var body: some View {
        VStack(spacing: 0) {
            videoArea
            footer
        }
        .background(liveColor(0xE8F0F8))
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .stroke(liveColor(0xDCE7F5), lineWidth: 1)
        )
        .shadow(color: .black.opacity(0.15), radius: 3, y: 2)
        .onAppear { model.setPlaying(playbackAllowed) }
        .onChange(of: playbackAllowed) { model.setPlaying($0) }
        .onChange(of: refreshToken) { _ in model.load() }
        .alert("Timelapse non disponibile per questa inquadratura", isPresented: $showUnavailable) {
            Button("OK", role: .cancel) {}
        }
    }

    private var videoArea: some View {
        ZStack {
            LiveVideoSurface(model: model, contentMode: .fill)

            LinearGradient(
                colors: [.black.opacity(0.42), .clear, .black.opacity(0.55)],
                startPoint: .top,
                endPoint: .bottom
            )
            .allowsHitTesting(false)

            VStack(spacing: 0) {
                HStack(alignment: .top) {
                    liveBadge
                        .padding(.leading, 12)
                        .padding(.top, 12)
                    Spacer()
                    HStack(spacing: 4) {
                        liveControlButton(
                            model.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill",
                            label: model.isMuted ? "Attiva audio" : "Muto"
                        ) {
                            model.isMuted.toggle()
                        }
                        liveControlButton("arrow.clockwise", label: "Ricarica diretta") {
                            model.load()
                        }
                        liveControlButton("arrow.up.left.and.arrow.down.right", label: "Schermo intero", action: onFullscreen)
                        liveControlButton("clock", label: "Programma timelapse", action: scheduleTimelapse)
                    }
                    .padding(.top, 8)
                    .padding(.trailing, 8)
                }
                Spacer()
                HStack {
                    if model.errorMessage == nil {
                        playPauseButton
                    }
                    Spacer()
                }
                .padding(10)
            }

            if let message = model.errorMessage {
                VStack(spacing: 10) {
                    Text(message)
                        .font(.footnote)
                        .foregroundColor(.white)
                        .multilineTextAlignment(.center)
                    Button {
                        model.load()
                    } label: {
                        Label("Riprova", systemImage: "arrow.clockwise")
                            .font(.subheadline.weight(.bold))
                            .foregroundColor(liveColor(0x1A3A5C))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(Capsule().fill(liveColor(0xD6E8FA)))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 24)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .frame(maxWidth: .infinity)
        .aspectRatio(16 / 9, contentMode: .fit)
        .clipped()
    }

    private var liveBadge: some View {
        HStack(spacing: 6) {
            Circle()
                .fill(Color.white)
                .frame(width: 7, height: 7)
            Text(model.errorMessage == nil ? "LIVE · \(stream.label)" : "OFFLINE")
                .font(.caption2.weight(.bold))
                .foregroundColor(.white)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 4)
        .background(
            Capsule().fill(
                model.errorMessage == nil ? liveColor(0xC93A3A, alpha: 0.85) : liveColor(0x6B7280, alpha: 0.8)
            )
        )
    }

    private var playPauseButton: some View {
        Button {
            isPlaying.toggle()
        } label: {
            HStack(spacing: 4) {
                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                    .font(.system(size: 13, weight: .semibold))
                Text(isPlaying ? "In diretta" : "In pausa")
                    .font(.caption2.weight(.semibold))
            }
            .foregroundColor(.white)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Capsule().fill(Color.black.opacity(0.52)))
        }
        .buttonStyle(.plain)
    }

    private var footer: some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text(stream.title)
                    .font(.subheadline.weight(.bold))
                    .foregroundColor(liveColor(0x1A3147))
                    .lineLimit(1)
                Text(stream.subtitle)
                    .font(.footnote)
                    .foregroundColor(liveColor(0x49454F))
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            Text(stream.source)
                .font(.caption2.weight(.semibold))
                .foregroundColor(liveColor(0x285582))
                .padding(.horizontal, 9)
                .padding(.vertical, 4)
                .background(Capsule().fill(liveColor(0xDCEBFB)))
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 11)
        .background(liveColor(0xE3EBF4))
    }

    private func scheduleTimelapse() {
        guard let webcamId = stream.timelapseWebcamId else {
            showUnavailable = true
            return
        }
        onSchedule?(webcamId, stream.label)
    }
}

private struct LiveFullscreenView: View {
    let streams: [LiveStream]
    @Binding var selectedID: String?
    let onSchedule: ((String, String) -> Void)?

    var body: some View {
        if let index = streams.firstIndex(where: { $0.id == selectedID }) {
            LiveFullscreenPage(
                stream: streams[index],
                hasPrevious: index > 0,
                hasNext: index < streams.count - 1,
                onPrevious: { selectedID = streams[index - 1].id },
                onNext: { selectedID = streams[index + 1].id },
                onDismiss: { selectedID = nil },
                onSchedule: onSchedule
            )
            .id(streams[index].id)
        } else {
            Color.black.ignoresSafeArea()
        }
    }
}

private struct LiveFullscreenPage: View {
    let stream: LiveStream
    let hasPrevious: Bool
    let hasNext: Bool
    let onPrevious: () -> Void
    let onNext: () -> Void
    let onDismiss: () -> Void
    let onSchedule: ((String, String) -> Void)?

    @StateObject private var model: LiveViewModel
    @State private var showUnavailable = false

    init(
        stream: LiveStream,
        hasPrevious: Bool,
        hasNext: Bool,
        onPrevious: @escaping () -> Void,
        onNext: @escaping () -> Void,
        onDismiss: @escaping () -> Void,
        onSchedule: ((String, String) -> Void)?
    ) {
        self.stream = stream
        self.hasPrevious = hasPrevious
        self.hasNext = hasNext
        self.onPrevious = onPrevious
        self.onNext = onNext
        self.onDismiss = onDismiss
        self.onSchedule = onSchedule
        _model = StateObject(wrappedValue: LiveViewModel(stream: stream))
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            LiveVideoSurface(model: model, contentMode: .fit)
                .ignoresSafeArea()

            VStack(spacing: 0) {
                topBar
                Spacer()
                HStack(spacing: 32) {
                    if hasPrevious {
                        LiveSwitchButton(label: "Live precedente", mirrored: false, action: onPrevious)
                    }
                    if hasNext {
                        LiveSwitchButton(label: "Live successiva", mirrored: true, action: onNext)
                    }
                }
                .padding(.bottom, 40)
            }
        }
        .alert("Timelapse non disponibile per questa inquadratura", isPresented: $showUnavailable) {
            Button("OK", role: .cancel) {}
        }
    }

    private var topBar: some View {
        HStack(spacing: 4) {
            liveBarButton("arrow.left", label: "Chiudi", action: onDismiss)
            VStack(alignment: .leading, spacing: 0) {
                Text(stream.title)
                    .font(.headline.weight(.semibold))
                    .lineLimit(1)
                Text(stream.source)
                    .font(.caption2)
                    .foregroundColor(Color.white.opacity(0.78))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            liveBarButton(model.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill", label: "Audio") {
                model.isMuted.toggle()
            }
            liveBarButton("arrow.clockwise", label: "Ricarica") {
                model.load()
            }
            liveBarButton("clock", label: "Programma timelapse", action: scheduleTimelapse)
        }
        .foregroundColor(.white)
        .padding(.horizontal, 6)
        .padding(.vertical, 8)
        .background(Color.black.opacity(0.62).ignoresSafeArea(edges: .top))
    }

    private func scheduleTimelapse() {
        guard let webcamId = stream.timelapseWebcamId else {
            showUnavailable = true
            return
        }
        onSchedule?(webcamId, stream.label)
    }
}

private struct LiveSwitchButton: View {
    let label: String
    let mirrored: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "arrow.left")
                .font(.system(size: 22, weight: .semibold))
                .foregroundColor(.white)
                .scaleEffect(x: mirrored ? -1 : 1, y: 1)
                .frame(width: 44, height: 44)
                .background(Circle().fill(Color.black.opacity(0.55)))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

private struct LiveVideoSurface: View {
    @ObservedObject var model: LiveViewModel
    let contentMode: ContentMode
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ZStack {
            LiveZoomContainer {
                ZStack {
                    if model.errorMessage == nil {
                        LivePlayerView(player: model.player)
                            .allowsHitTesting(false)
                    }
                    if model.errorMessage != nil || (!model.isFirstFrameReady && !model.isRetrying) {
                        LivePosterView(url: model.stream.posterURL, contentMode: contentMode)
                    }
                }
            }

            if model.isRetrying {
                ZStack {
                    Color.black.opacity(0.35)
                    VStack(spacing: 8) {
                        ProgressView()
                            .tint(.white)
                        Text("Riconnessione al flusso... (\(model.retryCount)/\(LiveViewModel.maxRetryAttempts))")
                            .font(.caption2.weight(.medium))
                            .foregroundColor(.white)
                    }
                }
            }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                model.resume()
            } else {
                model.suspend()
            }
        }
    }
}

private struct LivePlayerView: UIViewControllerRepresentable {
    let player: AVPlayer

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.showsPlaybackControls = false
        controller.videoGravity = .resizeAspect
        controller.allowsPictureInPicturePlayback = false
        controller.view.backgroundColor = .black
        return controller
    }

    func updateUIViewController(_ controller: AVPlayerViewController, context: Context) {
        if controller.player !== player {
            controller.player = player
        }
    }
}

private struct LivePosterView: View {
    let url: URL
    let contentMode: ContentMode
    @State private var image: UIImage?

    var body: some View {
        ZStack {
            liveColor(0x102235)
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .aspectRatio(contentMode: contentMode)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .task(id: url) {
            image = await loadPoster()
        }
    }

    private func loadPoster() async -> UIImage? {
        guard let result = try? await URLSession.shared.data(for: LiveHTTP.request(url, referer: LiveHTTP.defaultReferer)) else {
            return nil
        }
        return UIImage(data: result.0)
    }
}

private struct LiveZoomContainer<Content: View>: View {
    private let maxZoom: CGFloat = 10
    private let doubleTapZoom: CGFloat = 3.5
    let content: Content

    @State private var zoom: CGFloat = 1
    @State private var offset: CGSize = .zero
    @GestureState private var pinch: CGFloat = 1
    @GestureState private var drag: CGSize = .zero

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        GeometryReader { proxy in
            let scale = clampZoom(zoom * pinch)
            let pan = scale > 1.02
                ? clampOffset(
                    CGSize(width: offset.width + drag.width, height: offset.height + drag.height),
                    scale: scale,
                    size: proxy.size
                )
                : CGSize.zero
            content
                .frame(width: proxy.size.width, height: proxy.size.height)
                .scaleEffect(scale)
                .offset(pan)
                .frame(width: proxy.size.width, height: proxy.size.height)
                .clipped()
                .contentShape(Rectangle())
                .gesture(
                    MagnificationGesture()
                        .updating($pinch) { value, state, _ in
                            state = value
                        }
                        .onEnded { value in
                            zoom = clampZoom(zoom * value)
                            offset = clampOffset(offset, scale: zoom, size: proxy.size)
                        }
                )
                .simultaneousGesture(
                    DragGesture()
                        .updating($drag) { value, state, _ in
                            state = value.translation
                        }
                        .onEnded { value in
                            offset = clampOffset(
                                CGSize(
                                    width: offset.width + value.translation.width,
                                    height: offset.height + value.translation.height
                                ),
                                scale: zoom,
                                size: proxy.size
                            )
                        },
                    including: zoom > 1.02 ? .all : .subviews
                )
                .onTapGesture(count: 2) {
                    zoom = zoom > 1.05 ? 1 : doubleTapZoom
                    offset = .zero
                }
        }
        .clipped()
    }

    private func clampZoom(_ value: CGFloat) -> CGFloat {
        min(max(value, 1), maxZoom)
    }

    private func clampOffset(_ value: CGSize, scale: CGFloat, size: CGSize) -> CGSize {
        guard scale > 1.02 else { return .zero }
        let maxX = size.width * (scale - 1) / 2
        let maxY = size.height * (scale - 1) / 2
        return CGSize(
            width: min(max(value.width, -maxX), maxX),
            height: min(max(value.height, -maxY), maxY)
        )
    }
}

private func liveControlButton(_ systemName: String, label: String, action: @escaping () -> Void) -> some View {
    Button(action: action) {
        Image(systemName: systemName)
            .font(.system(size: 17, weight: .medium))
            .foregroundColor(.white)
            .frame(width: 34, height: 34)
            .background(Circle().fill(Color.black.opacity(0.48)))
    }
    .buttonStyle(.plain)
    .accessibilityLabel(label)
}

private func liveBarButton(_ systemName: String, label: String, action: @escaping () -> Void) -> some View {
    Button(action: action) {
        Image(systemName: systemName)
            .font(.system(size: 20))
            .foregroundColor(.white)
            .frame(width: 44, height: 44)
    }
    .buttonStyle(.plain)
    .accessibilityLabel(label)
}

private func liveColor(_ hex: UInt32, alpha: Double = 1) -> Color {
    Color(
        .sRGB,
        red: Double((hex >> 16) & 0xFF) / 255,
        green: Double((hex >> 8) & 0xFF) / 255,
        blue: Double(hex & 0xFF) / 255,
        opacity: alpha
    )
}

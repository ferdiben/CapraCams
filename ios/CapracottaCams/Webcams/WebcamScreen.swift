import Photos
import SwiftUI
import UIKit

struct WebcamScreen: View {
    @ObservedObject var model: WebcamViewModel
    var refreshToken: Int

    @State private var fullscreenID: String?

    private var fullscreenPresented: Binding<Bool> {
        Binding(
            get: { fullscreenID != nil },
            set: { if !$0 { fullscreenID = nil } }
        )
    }

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 16) {
                ForEach(model.states) { cam in
                    WebcamCard(cam: cam) {
                        fullscreenID = cam.webcam.id
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .refreshable { await model.refreshAll() }
        .background(Color.cam(0xE3EBF6).ignoresSafeArea())
        .onAppear { model.refresh() }
        .onChange(of: refreshToken) { _ in model.refresh() }
        .fullScreenCover(isPresented: fullscreenPresented) {
            WebcamFullscreenView(
                cams: model.states,
                initialID: fullscreenID,
                onReload: { id in model.refreshSingle(id) },
                onDismiss: { fullscreenID = nil }
            )
        }
    }
}

private struct WebcamCard: View {
    let cam: WebcamState
    let onClick: () -> Void

    var body: some View {
        Button(action: onClick) {
            VStack(spacing: 0) {
                ZStack(alignment: .bottomLeading) {
                    CamImage(cam: cam)
                        .frame(maxWidth: .infinity)
                        .aspectRatio(16 / 10, contentMode: .fit)
                        .clipped()

                    LinearGradient(
                        colors: [.clear, .black.opacity(0.25), .black.opacity(0.78)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                    .allowsHitTesting(false)

                    HStack(spacing: 6) {
                        Circle()
                            .fill(cam.error == nil ? Color.cam(0x86EFAC) : Color.cam(0xFECACA))
                            .frame(width: 7, height: 7)
                        Text(cam.error == nil ? "Online" : "Offline")
                            .font(.caption2.weight(.bold))
                            .foregroundColor(.white)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Capsule().fill(cam.error == nil ? Color.cam(0x2E7D5B, opacity: 0.8) : Color.cam(0xB94A48, opacity: 0.8)))
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .padding(12)

                    Text(cam.webcam.name)
                        .font(.subheadline.weight(.bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 12)
                }

                HStack(spacing: 8) {
                    Text(cam.webcam.source)
                        .font(.footnote)
                        .foregroundColor(Color.cam(0x5D7388))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Text("Agg. \(CamTimeFormat.string(cam.updatedAt, "HH:mm", empty: "--:--"))")
                        .font(.caption2.weight(.semibold))
                        .foregroundColor(Color.cam(0x285582))
                        .padding(.horizontal, 9)
                        .padding(.vertical, 3)
                        .background(Capsule().fill(Color.cam(0xDCEBFB)))
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(Color.cam(0xF3F7FD))
            }
            .background(Color.cam(0xF6F9FE))
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .shadow(color: .black.opacity(0.12), radius: 4, y: 2)
        }
        .buttonStyle(.plain)
    }
}

struct CamImage: View {
    let cam: WebcamState

    @State private var image: UIImage?
    @State private var failed = false
    @State private var loadToken = UUID()

    var body: some View {
        ZStack {
            Color.cam(0xDDE7F3)
            if cam.loading && cam.imageURL == nil {
                ProgressView()
            } else if let image {
                Image(uiImage: image)
                    .resizable()
                    .aspectRatio(contentMode: .fill)
            } else if failed || cam.imageURL == nil {
                Text(cam.error ?? "Immagine non disponibile")
                    .font(.caption)
                    .foregroundColor(cam.error == nil ? Color.cam(0x5D7388) : Color.cam(0xB55D5D))
                    .multilineTextAlignment(.center)
                    .padding(12)
            } else {
                ProgressView()
            }
        }
        .clipped()
        .task(id: cam.imageURL) {
            await load()
        }
    }

    private func load() async {
        guard let url = cam.imageURL else {
            image = nil
            return
        }
        let token = UUID()
        loadToken = token
        failed = false
        do {
            let loaded = try await WebcamImageLoader.image(for: cam)
            guard loadToken == token else { return }
            image = loaded
        } catch {
            guard loadToken == token else { return }
            failed = true
        }
    }
}

private struct WebcamFullscreenView: View {
    let cams: [WebcamState]
    let onReload: (String) -> Void
    let onDismiss: () -> Void

    @State private var currentID: String?
    @State private var showControls = true
    @State private var currentScale: CGFloat = 1
    @State private var resetSignal = 0
    @State private var busy = false
    @State private var message: String?
    @State private var shareItem: URL?

    init(cams: [WebcamState], initialID: String?, onReload: @escaping (String) -> Void, onDismiss: @escaping () -> Void) {
        self.cams = cams
        self.onReload = onReload
        self.onDismiss = onDismiss
        _currentID = State(initialValue: initialID ?? cams.first?.webcam.id)
    }

    private var currentIndex: Int {
        cams.firstIndex(where: { $0.webcam.id == currentID }) ?? 0
    }

    private var currentCam: WebcamState? {
        let idx = currentIndex
        return idx >= 0 && idx < cams.count ? cams[idx] : nil
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            TabView(selection: $currentID) {
                ForEach(cams) { cam in
                    ZoomableWebcamPage(
                        cam: cam,
                        resetSignal: resetSignal,
                        onScaleChange: { scale in
                            if cam.id == currentID { currentScale = scale }
                        },
                        onTap: { showControls.toggle() }
                    )
                    .tag(Optional(cam.id) as String?)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .ignoresSafeArea()
            .allowsHitTesting(currentScale <= 1.02)

            if showControls {
                VStack {
                    topBar
                    Spacer()
                    bottomBar
                }
                .transition(.opacity)
            }
        }
        .onChange(of: currentID) { _ in currentScale = 1 }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .sheet(item: Binding(get: { shareItem.map { ShareURL(url: $0) } }, set: { if $0 == nil { shareItem = nil } })) { item in
            ActivityView(items: [item.url])
                .presentationDetents([.medium, .large])
        }
    }

    private var topBar: some View {
        HStack(spacing: 2) {
            barButton("chevron.left", label: "Chiudi", action: onDismiss)
            if let cam = currentCam {
                VStack(alignment: .leading, spacing: 1) {
                    Text(cam.webcam.name)
                        .font(.subheadline.weight(.semibold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text("\(currentIndex + 1)/\(cams.count) · \(cam.webcam.source) · \(CamTimeFormat.string(cam.updatedAt, "HH:mm:ss", empty: "--:--:--"))")
                        .font(.caption2)
                        .foregroundColor(.white.opacity(0.75))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 4)

                barButton("arrow.clockwise", label: "Aggiorna scatto") {
                    onReload(cam.webcam.id)
                }
                barButton("square.and.arrow.up", label: "Condividi", enabled: cam.imageURL != nil && !busy) {
                    Task { await share(cam) }
                }
                if busy {
                    ProgressView()
                        .tint(.white)
                        .frame(width: 44, height: 44)
                } else {
                    barButton("arrow.down.to.line", label: "Scarica in galleria", enabled: cam.imageURL != nil) {
                        Task { await save(cam) }
                    }
                }
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 6)
        .background(Color.black.opacity(0.65).ignoresSafeArea(edges: .top))
    }

    private var bottomBar: some View {
        VStack(spacing: 10) {
            if currentScale > 1.05 {
                Button {
                    resetSignal += 1
                } label: {
                    Text(String(format: "%.1fx · Tocca per reset", Double(currentScale)))
                        .font(.caption.weight(.semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(Color.black.opacity(0.75)))
                }
                .buttonStyle(.plain)
            }

            if cams.count > 1 {
                HStack(spacing: 6) {
                    Button {
                        go(currentIndex - 1)
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(.white.opacity(currentIndex > 0 ? 1 : 0.3))
                            .frame(width: 34, height: 34)
                    }
                    .disabled(currentIndex <= 0)
                    .buttonStyle(.plain)

                    HStack(spacing: 6) {
                        ForEach(Array(cams.enumerated()), id: \.element.id) { index, cam in
                            Capsule()
                                .fill(index == currentIndex ? Color.white : Color.white.opacity(0.4))
                                .frame(width: index == currentIndex ? 20 : 7, height: 7)
                                .contentShape(Rectangle().inset(by: -6))
                                .onTapGesture { currentID = cam.id }
                        }
                    }
                    .padding(.horizontal, 4)

                    Button {
                        go(currentIndex + 1)
                    } label: {
                        Image(systemName: "chevron.right")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(.white.opacity(currentIndex < cams.count - 1 ? 1 : 0.3))
                            .frame(width: 34, height: 34)
                    }
                    .disabled(currentIndex >= cams.count - 1)
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 6)
                .padding(.vertical, 3)
                .background(Capsule().fill(Color.black.opacity(0.65)))
            }
        }
        .padding(.bottom, 20)
        .padding(.horizontal, 16)
    }

    private func go(_ index: Int) {
        guard index >= 0, index < cams.count else { return }
        withAnimation { currentID = cams[index].id }
    }

    private func barButton(_ systemName: String, label: String, enabled: Bool = true, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 18, weight: .semibold))
                .foregroundColor(.white.opacity(enabled ? 1 : 0.4))
                .frame(width: 40, height: 44)
        }
        .disabled(!enabled)
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private func share(_ cam: WebcamState) async {
        busy = true
        defer { busy = false }
        do {
            let data = try await WebcamImageLoader.data(for: cam)
            let dir = FileManager.default.temporaryDirectory.appendingPathComponent("shared_cams", isDirectory: true)
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let file = dir.appendingPathComponent("\(cam.webcam.id)_\(Int(Date().timeIntervalSince1970 * 1000)).jpg")
            try data.write(to: file)
            showControls = true
            shareItem = file
        } catch {
            message = "Errore condivisione: \(error.localizedDescription)"
        }
    }

    private func save(_ cam: WebcamState) async {
        busy = true
        defer { busy = false }
        do {
            let status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
            guard status == .authorized || status == .limited else {
                message = "Accesso alla galleria negato"
                return
            }
            let data = try await WebcamImageLoader.data(for: cam)
            let safeName = cam.webcam.id.replacingOccurrences(of: "[^a-zA-Z0-9_-]", with: "_", options: .regularExpression)
            let file = FileManager.default.temporaryDirectory.appendingPathComponent("capracotta_\(safeName)_\(Int(Date().timeIntervalSince1970 * 1000)).jpg")
            try data.write(to: file)
            try await PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.forAsset().addResource(with: .photo, fileURL: file, options: nil)
            }
            try? FileManager.default.removeItem(at: file)
            message = "Salvata in Galleria (CapracottaCams)"
        } catch {
            message = "Errore salvataggio: \(error.localizedDescription)"
        }
    }
}

private struct ShareURL: Identifiable {
    let url: URL
    var id: String { url.absoluteString }
}

struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

private struct ZoomableWebcamPage: View {
    let cam: WebcamState
    let resetSignal: Int
    let onScaleChange: (CGFloat) -> Void
    let onTap: () -> Void

    @State private var scale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @GestureState private var pinch: CGFloat = 1
    @GestureState private var drag: CGSize = .zero

    private let maxZoom: CGFloat = 10
    private let doubleTapZoom: CGFloat = 3.5

    var body: some View {
        GeometryReader { proxy in
            let effective = clamp(scale * pinch)
            let pan = effective > 1.02
                ? clampOffset(CGSize(width: offset.width + drag.width, height: offset.height + drag.height), scale: effective, size: proxy.size)
                : .zero

            ZStack {
                Color.black
                CamImage(cam: cam)
                    .frame(width: proxy.size.width, height: proxy.size.height)
                    .scaleEffect(effective)
                    .offset(pan)
            }
            .frame(width: proxy.size.width, height: proxy.size.height)
            .clipped()
            .contentShape(Rectangle())
            .gesture(
                SimultaneousGesture(magnifyGesture(proxy.size), panGesture(proxy.size))
            )
            .onTapGesture(count: 2) {
                let next: CGFloat = scale > 1.05 ? 1 : doubleTapZoom
                withAnimation(.easeInOut(duration: 0.2)) {
                    scale = next
                    offset = next > 1.05 ? clampOffset(offset, scale: next, size: proxy.size) : .zero
                }
                onScaleChange(next)
            }
            .onTapGesture(count: 1) {
                onTap()
            }
        }
        .ignoresSafeArea()
        .onChange(of: resetSignal) { _ in
            scale = 1
            offset = .zero
            onScaleChange(1)
        }
        .onChange(of: scale) { _ in
            onScaleChange(scale)
        }
    }

    private func magnifyGesture(_ size: CGSize) -> some Gesture {
        MagnificationGesture()
            .updating($pinch) { value, state, _ in
                state = value
            }
            .onEnded { value in
                let next = clamp(scale * value)
                scale = next
                offset = next > 1.02 ? clampOffset(offset, scale: next, size: size) : .zero
            }
    }

    private func panGesture(_ size: CGSize) -> some Gesture {
        DragGesture()
            .updating($drag) { value, state, _ in
                state = value.translation
            }
            .onEnded { value in
                guard scale > 1.02 else { return }
                offset = clampOffset(
                    CGSize(width: offset.width + value.translation.width, height: offset.height + value.translation.height),
                    scale: scale,
                    size: size
                )
            }
    }

    private func clamp(_ value: CGFloat) -> CGFloat {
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

import Combine
import Foundation

@MainActor
final class WebcamViewModel: ObservableObject {
    @Published private(set) var states: [WebcamState] = []
    @Published private(set) var isRefreshing = false

    private var layoutCancellable: AnyCancellable?
    private var loopTask: Task<Void, Never>?

    init() {
        states = Self.visibleWebcams().map { WebcamState(webcam: $0) }

        layoutCancellable = CamLayout.shared.$layouts
            .map { $0[.webcams] }
            .removeDuplicates()
            .dropFirst()
            .sink { [weak self] _ in
                Task { @MainActor [weak self] in
                    self?.applyLayout()
                    self?.refresh()
                }
            }

        loopTask = Task { [weak self] in
            while !Task.isCancelled {
                guard let self else { return }
                self.refresh()
                try? await Task.sleep(nanoseconds: 5 * 60 * 1_000_000_000)
            }
        }
    }

    func refresh() {
        Task { await refreshAll() }
    }

    func refreshAll() async {
        isRefreshing = true
        defer { isRefreshing = false }
        let cams = states.map(\.webcam)
        await withTaskGroup(of: Void.self) { group in
            for cam in cams {
                group.addTask { await self.load(cam) }
            }
        }
    }

    func refreshSingle(_ webcamId: String) {
        guard let cam = WebcamSources.all.first(where: { $0.id == webcamId }) else { return }
        Task { await load(cam) }
    }

    private static func visibleWebcams() -> [Webcam] {
        CamLayout.shared.visible(.webcams, WebcamSources.all, id: \.id)
    }

    private func applyLayout() {
        let byId = Dictionary(states.map { ($0.webcam.id, $0) }, uniquingKeysWith: { first, _ in first })
        states = Self.visibleWebcams().map { byId[$0.id] ?? WebcamState(webcam: $0) }
    }

    private func load(_ cam: Webcam) async {
        update(cam.id) { $0.loading = true; $0.error = nil }
        let now = Date()
        do {
            let url = try await Self.resolveImage(cam, now: now)
            update(cam.id) {
                $0.imageURL = url
                $0.loading = false
                $0.error = nil
                $0.updatedAt = now
            }
        } catch {
            let message = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
            update(cam.id) { $0.loading = false; $0.error = message }
        }
    }

    private func update(_ id: String, _ transform: (inout WebcamState) -> Void) {
        guard let index = states.firstIndex(where: { $0.webcam.id == id }) else { return }
        transform(&states[index])
    }

    nonisolated private static func resolveImage(_ cam: Webcam, now: Date) async throws -> URL {
        let stamp = Int64(now.timeIntervalSince1970 * 1000)
        guard let streamURL = cam.liveStreamUrl else {
            let imageURL = try await WebcamScraper.resolveImageURL(cam)
            guard let url = URL(string: WebcamScraper.bust(imageURL, stamp: stamp)) else {
                throw WebcamError.imageNotFound
            }
            return url
        }
        guard let playlist = URL(string: streamURL) else { throw WebcamError.fetchFailed }
        let jpeg = try await LiveFrameGrabber.grabFrame(playlistURL: playlist, referer: cam.liveReferrer)
        return try saveFrame(jpeg, camId: cam.id, stamp: stamp)
    }

    nonisolated private static func saveFrame(_ data: Data, camId: String, stamp: Int64) throws -> URL {
        let fileManager = FileManager.default
        let caches = fileManager.urls(for: .cachesDirectory, in: .userDomainMask)[0]
        let dir = caches.appendingPathComponent("webcam_frames", isDirectory: true)
        try fileManager.createDirectory(at: dir, withIntermediateDirectories: true)
        let file = dir.appendingPathComponent("\(camId)_\(stamp).jpg")
        try data.write(to: file)
        let items = (try? fileManager.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        for item in items where item.lastPathComponent.hasPrefix("\(camId)_") && item != file {
            try? fileManager.removeItem(at: item)
        }
        return file
    }
}

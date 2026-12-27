import AVFoundation
import Foundation

@MainActor
final class LiveViewModel: ObservableObject {
    static let maxRetryAttempts = 5
    private static let baseRetryDelay: TimeInterval = 3
    private static let stuckBufferInterval: TimeInterval = 15

    let stream: LiveStream
    let player = AVPlayer()

    @Published var isMuted = true {
        didSet { player.isMuted = isMuted }
    }
    @Published private(set) var isFirstFrameReady = false
    @Published private(set) var isRetrying = false
    @Published private(set) var retryCount = 0
    @Published private(set) var errorMessage: String?

    private var wantsPlayback = true
    private var itemObservation: NSKeyValueObservation?
    private var controlObservation: NSKeyValueObservation?
    private var retryTask: Task<Void, Never>?
    private var lastStateChange = Date()

    init(stream: LiveStream) {
        self.stream = stream
        player.isMuted = isMuted
        controlObservation = player.observe(\.timeControlStatus, options: [.new]) { [weak self] _, _ in
            Task { @MainActor in self?.timeControlChanged() }
        }
        load()
        startWatchdog()
    }

    func load() {
        retryTask?.cancel()
        retryTask = nil
        retryCount = 0
        isRetrying = false
        errorMessage = nil
        isFirstFrameReady = false
        attach(makeItem())
    }

    func setPlaying(_ playing: Bool) {
        guard wantsPlayback != playing else { return }
        wantsPlayback = playing
        if playing {
            player.play()
        } else {
            player.pause()
        }
    }

    func suspend() {
        player.pause()
    }

    func resume() {
        if wantsPlayback {
            player.play()
        }
    }

    private func makeItem() -> AVPlayerItem {
        let referer = stream.referer ?? LiveHTTP.defaultReferer
        let asset = AVURLAsset(url: stream.playlistURL, options: LiveHTTP.assetOptions(referer: referer))
        return AVPlayerItem(asset: asset)
    }

    private func attach(_ item: AVPlayerItem) {
        itemObservation = item.observe(\.status, options: [.new]) { [weak self] _, _ in
            Task { @MainActor in self?.itemStatusChanged() }
        }
        lastStateChange = Date()
        player.replaceCurrentItem(with: item)
        if wantsPlayback {
            player.play()
        }
    }

    private func itemStatusChanged() {
        switch player.currentItem?.status {
        case .readyToPlay:
            markReady()
        case .failed:
            scheduleRetry()
        default:
            break
        }
    }

    private func timeControlChanged() {
        lastStateChange = Date()
        if player.timeControlStatus == .playing {
            markReady()
        }
    }

    private func markReady() {
        retryTask?.cancel()
        retryTask = nil
        isFirstFrameReady = true
        isRetrying = false
        retryCount = 0
        lastStateChange = Date()
    }

    private func scheduleRetry() {
        guard retryTask == nil else { return }
        guard retryCount < Self.maxRetryAttempts else {
            isRetrying = false
            errorMessage = "Impossibile riprodurre il flusso dopo \(Self.maxRetryAttempts) tentativi"
            player.pause()
            return
        }
        retryCount += 1
        isRetrying = true
        isFirstFrameReady = false
        let delay = Self.baseRetryDelay * Double(retryCount)
        retryTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
            guard let self, !Task.isCancelled else { return }
            self.retryTask = nil
            self.attach(self.makeItem())
        }
    }

    private func startWatchdog() {
        Task { [weak self] in
            while true {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                guard let self else { return }
                self.checkStalled()
            }
        }
    }

    private func checkStalled() {
        guard wantsPlayback,
              !isRetrying,
              errorMessage == nil,
              retryCount < Self.maxRetryAttempts,
              player.timeControlStatus == .waitingToPlayAtSpecifiedRate,
              Date().timeIntervalSince(lastStateChange) > Self.stuckBufferInterval else {
            return
        }
        scheduleRetry()
    }
}

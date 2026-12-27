import AVFoundation
import Foundation
import UIKit

@MainActor
final class TimelapseEngine: ObservableObject {
    static let shared = TimelapseEngine()

    @Published private(set) var progress: TimelapseProgress?
    @Published private(set) var records: [TimelapseRecord] = []
    @Published private(set) var statusMessage: String?

    private var runTask: Task<Void, Never>?
    private var cancelled = false
    private var finishNowRequested = false
    private var backgroundTask: UIBackgroundTaskIdentifier = .invalid

    private init() {
        records = TimelapseStorage.loadRecords()
        TimelapseStorage.clearAllSessions()
    }

    func start(
        webcamId: String,
        durationMinutes: Int,
        intervalSeconds: Int,
        fps: Int,
        startAt: Date = Date()
    ) {
        guard runTask == nil else { return }
        guard let webcam = WebcamSources.all.first(where: { $0.id == webcamId }) else { return }

        let duration = max(1, durationMinutes)
        let interval = max(10, intervalSeconds)
        let safeFps = min(30, max(2, fps))
        let start = max(startAt, Date())
        let now = Date()
        let sessionId = "tl_\(Int(Date().timeIntervalSince1970 * 1000))"
        let endsAt = start.addingTimeInterval(Double(duration) * 60)
        let expected = max(2, Int((Double(duration) * 60 / Double(interval))) + 1)

        cancelled = false
        finishNowRequested = false
        statusMessage = nil
        progress = TimelapseProgress(
            sessionId: sessionId,
            phase: .capturing,
            webcamId: webcam.id,
            webcamName: webcam.name,
            capturedFrames: 0,
            expectedFrames: expected,
            startedAt: start,
            endsAt: endsAt,
            nextCaptureAt: start
        )
        beginBackgroundTime()
        runTask = Task { [weak self] in
            await self?.run(
                sessionId: sessionId,
                webcam: webcam,
                start: start,
                endsAt: endsAt,
                intervalSeconds: interval,
                fps: safeFps,
                expectedFrames: expected,
                createdAt: now
            )
        }
    }

    func finishNow() {
        guard progress?.phase == .capturing else { return }
        finishNowRequested = true
    }

    func cancel() {
        guard runTask != nil else { return }
        cancelled = true
        runTask?.cancel()
        runTask = nil
        progress = nil
        statusMessage = "Timelapse annullato"
        endBackgroundTime()
    }

    func deleteRecord(_ id: String) {
        records = TimelapseStorage.deleteRecord(id)
    }

    func clearStatusMessage() {
        statusMessage = nil
    }

    func setStatus(_ message: String) {
        statusMessage = message
    }

    private func beginBackgroundTime() {
        endBackgroundTime()
        backgroundTask = UIApplication.shared.beginBackgroundTask(withName: "Timelapse") { [weak self] in
            Task { @MainActor in self?.endBackgroundTime() }
        }
    }

    private func endBackgroundTime() {
        if backgroundTask != .invalid {
            UIApplication.shared.endBackgroundTask(backgroundTask)
            backgroundTask = .invalid
        }
    }

    private func run(
        sessionId: String,
        webcam: Webcam,
        start: Date,
        endsAt: Date,
        intervalSeconds: Int,
        fps: Int,
        expectedFrames: Int,
        createdAt: Date
    ) async {
        let sessionDir = TimelapseStorage.sessionDir(sessionId)
        let interval = Double(intervalSeconds)

        // Attesa fino all'orario programmato
        while Date() < start && !cancelled && !finishNowRequested {
            let remainingMin = max(1, Int(ceil(start.timeIntervalSince(Date()) / 60)))
            statusMessage = "Avvio programmato tra \(remainingMin) min: \(webcam.name)"
            try? await Task.sleep(nanoseconds: 500_000_000)
        }
        statusMessage = nil

        var captured = 0
        var index = 0
        var frameFiles: [URL] = []

        while !cancelled, !Task.isCancelled {
            let now = Date()
            if index > 0 && (now >= endsAt || finishNowRequested) { break }

            let file = sessionDir.appendingPathComponent(String(format: "frame_%04d.jpg", index + 1))
            let ok = await Self.downloadFrame(webcam: webcam, to: file)
            if ok, FileManager.default.fileExists(atPath: file.path) {
                captured += 1
                frameFiles.append(file)
            } else {
                try? FileManager.default.removeItem(at: file)
            }

            index += 1
            let afterCapture = Date()
            let nextCapture = min(start.addingTimeInterval(Double(index) * interval), endsAt)
            progress = TimelapseProgress(
                sessionId: sessionId,
                phase: .capturing,
                webcamId: webcam.id,
                webcamName: webcam.name,
                capturedFrames: captured,
                expectedFrames: expectedFrames,
                startedAt: start,
                endsAt: endsAt,
                nextCaptureAt: nextCapture,
                lastThumbnailPath: frameFiles.last?.path
            )

            if afterCapture >= endsAt || index >= expectedFrames || finishNowRequested { break }
            let sleepSec = max(0.5, nextCapture.timeIntervalSince(afterCapture))
            let sleepNs = UInt64(sleepSec * 1_000_000_000)
            let deadline = Date().addingTimeInterval(sleepSec)
            while Date() < deadline && !cancelled && !finishNowRequested && !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 250_000_000)
            }
        }

        if cancelled || Task.isCancelled {
            TimelapseStorage.deleteSession(sessionId)
            cleanupAfterRun()
            return
        }

        let validFrames = frameFiles.filter { TimelapseStorage.isValidImage($0) }
        guard validFrames.count >= 2 else {
            TimelapseStorage.deleteSession(sessionId)
            statusMessage = "Servono almeno 2 scatti validi per generare il timelapse (raccolti: \(validFrames.count))"
            cleanupAfterRun()
            return
        }

        let wasPartial = finishNowRequested
        progress = TimelapseProgress(
            sessionId: sessionId,
            phase: .encoding,
            webcamId: webcam.id,
            webcamName: webcam.name,
            capturedFrames: validFrames.count,
            expectedFrames: validFrames.count,
            startedAt: start,
            endsAt: Date(),
            nextCaptureAt: Date(),
            encodingPercent: 0,
            lastThumbnailPath: validFrames.last?.path
        )

        let safeId = webcam.id.replacingOccurrences(of: "[^a-zA-Z0-9_-]", with: "_", options: .regularExpression)
        let stamp = TimelapseStorage.stamp()
        let outputName = "capracotta_\(safeId)_\(stamp).mp4"
        let outputFile = TimelapseStorage.timelapsesDir().appendingPathComponent(outputName)
        let thumbFile = TimelapseStorage.timelapsesDir().appendingPathComponent("thumb_\(safeId)_\(stamp).jpg")

        do {
            try await TimelapseEncoder.encode(frameFiles: validFrames, outputFile: outputFile, fps: fps) { [weak self] percent in
                Task { @MainActor [weak self] in
                    guard let self, var current = self.progress, current.phase == .encoding else { return }
                    current.encodingPercent = percent
                    self.progress = current
                }
            }

            if let lastFrame = validFrames.last {
                try? FileManager.default.copyItem(at: lastFrame, to: thumbFile)
            }
            let size = (try? FileManager.default.attributesOfItem(atPath: outputFile.path)[.size] as? Int64) ?? 0
            let record = TimelapseRecord(
                id: sessionId,
                webcamId: webcam.id,
                webcamName: webcam.name,
                createdAt: Date(),
                frameCount: validFrames.count,
                intervalSeconds: intervalSeconds,
                fps: fps,
                videoDurationSec: Double(validFrames.count) / Double(max(1, fps)),
                localFilePath: outputFile.path,
                thumbnailPath: FileManager.default.fileExists(atPath: thumbFile.path) ? thumbFile.path : nil,
                fileSizeBytes: size,
                isPartial: wasPartial
            )
            records = TimelapseStorage.addRecord(record)
            statusMessage = "Timelapse pronto: \(webcam.name)"
            TimelapseNotifications.notifyCompletion(record: record)
        } catch {
            statusMessage = "Errore creazione timelapse: \(error.localizedDescription)"
        }

        TimelapseStorage.deleteSession(sessionId)
        cleanupAfterRun()
    }

    private func cleanupAfterRun() {
        runTask = nil
        progress = nil
        endBackgroundTime()
    }

    /// Scarica lo scatto della webcam (frame dal live HLS oppure immagine diretta/scraping).
    nonisolated private static func downloadFrame(webcam: Webcam, to file: URL) async -> Bool {
        do {
            let bytes: Data
            if let live = webcam.liveStreamUrl, let playlist = URL(string: live) {
                bytes = try await LiveFrameGrabber.grabFrame(playlistURL: playlist, referer: webcam.liveReferrer)
            } else {
                let resolved = try await WebcamScraper.resolveImageURL(webcam)
                let urlString = WebcamScraper.bust(resolved, stamp: Int64(Date().timeIntervalSince1970 * 1000))
                guard let url = URL(string: urlString) else { return false }
                var request = URLRequest(url: url)
                request.timeoutInterval = 15
                request.cachePolicy = .reloadIgnoringLocalCacheData
                request.setValue(WebcamScraper.userAgent, forHTTPHeaderField: "User-Agent")
                request.setValue(webcam.pageUrl, forHTTPHeaderField: "Referer")
                let (data, response) = try await URLSession.shared.data(for: request)
                if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) { return false }
                bytes = data
            }
            guard !bytes.isEmpty, let image = UIImage(data: bytes), image.size.width > 0 else { return false }
            let jpeg = image.jpegData(compressionQuality: 0.9) ?? bytes
            let tmp = file.appendingPathExtension("tmp")
            try jpeg.write(to: tmp, options: .atomic)
            try? FileManager.default.removeItem(at: file)
            try FileManager.default.moveItem(at: tmp, to: file)
            return true
        } catch {
            return false
        }
    }
}

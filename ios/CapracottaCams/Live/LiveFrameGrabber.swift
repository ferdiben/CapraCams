import AVFoundation
import Foundation
import UIKit

enum LiveFrameGrabber {
    static func grabFrame(playlistURL: URL, referer: String?) async throws -> Data {
        do {
            return try await grabFromLastSegment(playlistURL: playlistURL, referer: referer)
        } catch {
            return try await grabFromPlaylist(playlistURL: playlistURL, referer: referer)
        }
    }

    private static func grabFromLastSegment(playlistURL: URL, referer: String?) async throws -> Data {
        let segment = try await latestSegment(playlistURL: playlistURL, referer: referer)
        let fileURL = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString)
            .appendingPathExtension(segment.fileExtension)
        try segment.data.write(to: fileURL)
        defer { try? FileManager.default.removeItem(at: fileURL) }
        return try await jpegFrame(from: AVURLAsset(url: fileURL))
    }

    private static func grabFromPlaylist(playlistURL: URL, referer: String?) async throws -> Data {
        let asset = AVURLAsset(url: playlistURL, options: LiveHTTP.assetOptions(referer: referer))
        return try await jpegFrame(from: asset)
    }

    private static func jpegFrame(from asset: AVAsset) async throws -> Data {
        let generator = AVAssetImageGenerator(asset: asset)
        generator.appliesPreferredTrackTransform = true
        generator.requestedTimeToleranceBefore = .positiveInfinity
        generator.requestedTimeToleranceAfter = .positiveInfinity
        let (cgImage, _) = try await generator.image(at: .zero)
        guard let data = UIImage(cgImage: cgImage).jpegData(compressionQuality: 0.85) else {
            throw LiveFrameError.noFrame
        }
        return data
    }

    private static func latestSegment(playlistURL: URL, referer: String?) async throws -> (data: Data, fileExtension: String) {
        var url = playlistURL
        var text = try await fetchText(url, referer: referer)
        if text.contains("#EXT-X-STREAM-INF") {
            guard let variant = mediaLines(text).first,
                  let variantURL = resolve(variant, against: url) else {
                throw LiveFrameError.noSegments
            }
            url = variantURL
            text = try await fetchText(url, referer: referer)
        }

        guard let segmentLine = mediaLines(text).last,
              let segmentURL = resolve(segmentLine, against: url) else {
            throw LiveFrameError.noSegments
        }

        var data = Data()
        var fileExtension = "ts"
        if let initLine = mapURI(in: text), let initURL = resolve(initLine, against: url) {
            data = try await fetchData(initURL, referer: referer)
            fileExtension = "mp4"
        }
        data.append(try await fetchData(segmentURL, referer: referer))
        return (data, fileExtension)
    }

    private static func mediaLines(_ text: String) -> [String] {
        text.split(whereSeparator: \.isNewline)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty && !$0.hasPrefix("#") }
    }

    private static func mapURI(in text: String) -> String? {
        guard let line = text.split(whereSeparator: \.isNewline).first(where: { $0.hasPrefix("#EXT-X-MAP") }),
              let start = line.range(of: "URI=\"") else {
            return nil
        }
        let rest = line[start.upperBound...]
        guard let end = rest.firstIndex(of: "\"") else { return nil }
        return String(rest[..<end])
    }

    private static func resolve(_ path: String, against base: URL) -> URL? {
        URL(string: path, relativeTo: base)?.absoluteURL
    }

    private static func fetchText(_ url: URL, referer: String?) async throws -> String {
        String(decoding: try await fetchData(url, referer: referer), as: UTF8.self)
    }

    private static func fetchData(_ url: URL, referer: String?) async throws -> Data {
        let (data, response) = try await URLSession.shared.data(for: LiveHTTP.request(url, referer: referer))
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw LiveFrameError.http(http.statusCode)
        }
        return data
    }
}

enum LiveFrameError: LocalizedError {
    case http(Int)
    case noSegments
    case noFrame

    var errorDescription: String? {
        switch self {
        case .http(let code): return "HTTP \(code)"
        case .noSegments: return "Playlist senza segmenti"
        case .noFrame: return "Nessun fotogramma nel segmento live"
        }
    }
}

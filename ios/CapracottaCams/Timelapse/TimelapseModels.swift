import Foundation

enum TimelapsePhase {
    case capturing
    case encoding
}

struct TimelapseProgress {
    let sessionId: String
    let phase: TimelapsePhase
    let webcamId: String
    let webcamName: String
    var capturedFrames: Int
    var expectedFrames: Int
    let startedAt: Date
    let endsAt: Date
    var nextCaptureAt: Date
    var encodingPercent: Int = 0
    var lastThumbnailPath: String? = nil
}

struct TimelapseRecord: Identifiable, Codable, Equatable {
    let id: String
    let webcamId: String
    let webcamName: String
    let createdAt: Date
    let frameCount: Int
    let intervalSeconds: Int
    let fps: Int
    let videoDurationSec: Double
    let localFilePath: String
    let thumbnailPath: String?
    let fileSizeBytes: Int64
    let isPartial: Bool
}

struct TimelapseSessionMeta: Codable {
    let sessionId: String
    let webcamId: String
    let webcamName: String
    let startedAt: Date
    let endsAt: Date
    let intervalSeconds: Int
    let fps: Int
    let expectedFrames: Int
    var capturedFrames: Int = 0
    var lastUpdatedAt: Date
    var status: String = "CAPTURING"

    static let statusCapturing = "CAPTURING"
    static let statusEncoding = "ENCODING"
    static let statusCancelled = "CANCELLED"
}

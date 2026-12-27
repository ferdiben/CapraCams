import Foundation

struct Webcam: Identifiable, Hashable {
    let id: String
    let name: String
    let source: String
    let pageUrl: String
    var directImageUrl: String? = nil
    var imageSelector: String? = nil
    var liveStreamUrl: String? = nil
    var liveStreamReferrer: String? = nil

    var liveReferrer: String { liveStreamReferrer ?? pageUrl }
}

struct WebcamState: Identifiable, Equatable {
    let webcam: Webcam
    var imageURL: URL? = nil
    var loading = true
    var error: String? = nil
    var updatedAt: Date? = nil

    var id: String { webcam.id }
}

enum CamTimeFormat {
    static func string(_ date: Date?, _ format: String, empty: String) -> String {
        guard let date else { return empty }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "it_IT")
        formatter.dateFormat = format
        return formatter.string(from: date)
    }
}

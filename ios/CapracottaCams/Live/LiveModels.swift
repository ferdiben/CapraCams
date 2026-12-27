import Foundation

struct LiveStream: Identifiable {
    let id: String
    let title: String
    let subtitle: String
    let source: String
    let label: String
    let posterURL: URL
    let playlistURL: URL
    let referer: String?
    let timelapseWebcamId: String?
}

enum LiveHTTP {
    static let userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
    static let defaultReferer = "https://www.meteo2.it/"

    static func request(_ url: URL, referer: String?) -> URLRequest {
        var request = URLRequest(url: url, timeoutInterval: 15)
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        if let referer {
            request.setValue(referer, forHTTPHeaderField: "Referer")
        }
        return request
    }

    static func assetOptions(referer: String?) -> [String: Any] {
        var headers = ["User-Agent": userAgent]
        if let referer {
            headers["Referer"] = referer
        }
        return ["AVURLAssetHTTPHeaderFieldsKey": headers]
    }
}

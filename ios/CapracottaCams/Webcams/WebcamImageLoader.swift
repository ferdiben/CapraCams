import UIKit

enum WebcamImageLoader {
    static func data(for cam: WebcamState) async throws -> Data {
        guard let url = cam.imageURL else { throw WebcamError.fetchFailed }
        if url.isFileURL {
            return try Data(contentsOf: url)
        }
        var request = URLRequest(url: url)
        request.timeoutInterval = 30
        request.cachePolicy = .reloadIgnoringLocalCacheData
        request.setValue(WebcamScraper.userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue(cam.webcam.pageUrl, forHTTPHeaderField: "Referer")
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw WebcamError.http(http.statusCode)
        }
        return data
    }

    static func image(for cam: WebcamState) async throws -> UIImage {
        let data = try await data(for: cam)
        guard let image = UIImage(data: data) else { throw WebcamError.fetchFailed }
        return image
    }
}

import Foundation

enum WebcamError: LocalizedError {
    case http(Int)
    case imageNotFound
    case fetchFailed
    case photosDenied

    var errorDescription: String? {
        switch self {
        case .http(let code): return "HTTP \(code)"
        case .imageNotFound: return "Immagine non trovata nella pagina"
        case .fetchFailed: return "Impossibile scaricare l'immagine"
        case .photosDenied: return "Accesso alla galleria negato"
        }
    }
}

enum WebcamScraper {
    static let userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) "
        + "Chrome/124.0 Mobile Safari/537.36"

    /// Restituisce l'URL assoluto dell'immagine della webcam.
    static func resolveImageURL(_ webcam: Webcam) async throws -> String {
        if let direct = webcam.directImageUrl { return direct }
        guard let pageURL = URL(string: webcam.pageUrl) else { throw WebcamError.fetchFailed }

        var request = URLRequest(url: pageURL)
        request.timeoutInterval = 15
        request.cachePolicy = .reloadIgnoringLocalCacheData
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, http.statusCode >= 400 {
            throw WebcamError.http(http.statusCode)
        }
        let html = decodeHTML(data)

        if let selector = webcam.imageSelector,
           let url = firstImage(matching: selector, in: html, base: pageURL) {
            return url
        }
        if let meta = elements("meta", in: html).first(where: { $0["property"]?.lowercased() == "og:image" }),
           let url = absoluteURL(meta["content"], base: pageURL) {
            return url
        }
        throw WebcamError.imageNotFound
    }

    /// Aggiunge un parametro per evitare che la cache restituisca un'immagine vecchia.
    static func bust(_ url: String, stamp: Int64) -> String {
        url + (url.contains("?") ? "&" : "?") + "t=\(stamp)"
    }

    private static func decodeHTML(_ data: Data) -> String {
        String(data: data, encoding: .utf8) ?? String(data: data, encoding: .isoLatin1) ?? ""
    }

    /// Primo elemento `img[attr*=valore]` (confronto senza distinzione di maiuscole, come Jsoup).
    private static func firstImage(matching selector: String, in html: String, base: URL) -> String? {
        guard let rx = try? NSRegularExpression(
            pattern: "^([a-z]+)\\[([a-z-]+)\\*=[\"']?([^\"'\\]]+)[\"']?\\]$",
            options: .caseInsensitive
        ), let m = rx.firstMatch(in: selector, range: NSRange(selector.startIndex..., in: selector)),
           let tagRange = Range(m.range(at: 1), in: selector),
           let attrRange = Range(m.range(at: 2), in: selector),
           let valueRange = Range(m.range(at: 3), in: selector)
        else { return nil }

        let tag = String(selector[tagRange]).lowercased()
        let attr = String(selector[attrRange]).lowercased()
        let needle = String(selector[valueRange]).lowercased()
        guard let element = elements(tag, in: html).first(where: {
            ($0[attr] ?? "").lowercased().contains(needle)
        }) else { return nil }
        return absoluteURL(element[attr], base: base)
    }

    private static func elements(_ tag: String, in html: String) -> [[String: String]] {
        guard let tagRegex = try? NSRegularExpression(pattern: "<\\s*\(tag)\\b([^>]*)>", options: .caseInsensitive),
              let attrRegex = try? NSRegularExpression(
                pattern: "([^\\s=/>\"']+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))"
              )
        else { return [] }

        return tagRegex.matches(in: html, range: NSRange(html.startIndex..., in: html)).compactMap { match in
            guard let attrsRange = Range(match.range(at: 1), in: html) else { return nil }
            let attrs = String(html[attrsRange])
            var result: [String: String] = [:]
            for a in attrRegex.matches(in: attrs, range: NSRange(attrs.startIndex..., in: attrs)) {
                guard let nameRange = Range(a.range(at: 1), in: attrs) else { continue }
                let name = attrs[nameRange].lowercased()
                guard result[name] == nil else { continue }
                for group in 2...4 {
                    if let valueRange = Range(a.range(at: group), in: attrs) {
                        result[name] = decodeEntities(String(attrs[valueRange]))
                        break
                    }
                }
            }
            return result
        }
    }

    private static func absoluteURL(_ value: String?, base: URL) -> String? {
        guard let trimmed = value?.trimmingCharacters(in: .whitespacesAndNewlines), !trimmed.isEmpty else {
            return nil
        }
        return URL(string: trimmed, relativeTo: base)?.absoluteURL.absoluteString
    }

    private static func decodeEntities(_ s: String) -> String {
        s.replacingOccurrences(of: "&quot;", with: "\"")
            .replacingOccurrences(of: "&#39;", with: "'")
            .replacingOccurrences(of: "&#x27;", with: "'")
            .replacingOccurrences(of: "&lt;", with: "<")
            .replacingOccurrences(of: "&gt;", with: ">")
            .replacingOccurrences(of: "&amp;", with: "&")
    }
}

import Foundation
import UIKit

enum TimelapseStorage {
    private static let timelapsesFolder = "timelapses"
    private static let sessionsFolder = "timelapse_sessions"
    private static let indexFile = "index.json"
    private static let sessionMetaFile = "session.json"

    private static let lock = NSLock()

    static var documentsDir: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }

    static func timelapsesDir() -> URL {
        let dir = documentsDir.appendingPathComponent(timelapsesFolder, isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func sessionsRoot() -> URL {
        let dir = documentsDir.appendingPathComponent(sessionsFolder, isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func sessionDir(_ sessionId: String) -> URL {
        let dir = sessionsRoot().appendingPathComponent(sessionId, isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func deleteSession(_ sessionId: String) {
        let dir = sessionsRoot().appendingPathComponent(sessionId, isDirectory: true)
        try? FileManager.default.removeItem(at: dir)
    }

    static func loadRecords() -> [TimelapseRecord] {
        lock.lock()
        defer { lock.unlock() }
        let dir = timelapsesDir()
        let url = dir.appendingPathComponent(indexFile)
        guard let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([TimelapseRecord].self, from: data) else {
            return []
        }
        return decoded
            .filter { FileManager.default.fileExists(atPath: $0.localFilePath) }
            .sorted { $0.createdAt > $1.createdAt }
    }

    private static func writeRecords(_ records: [TimelapseRecord]) {
        let list = records.sorted { $0.createdAt > $1.createdAt }
        let url = timelapsesDir().appendingPathComponent(indexFile)
        if let data = try? JSONEncoder().encode(list) {
            try? data.write(to: url, options: .atomic)
        }
    }

    static func addRecord(_ record: TimelapseRecord) -> [TimelapseRecord] {
        lock.lock()
        defer { lock.unlock() }
        let existing = loadRecordsLocked().filter { $0.id != record.id }
        let updated = ([record] + existing).sorted { $0.createdAt > $1.createdAt }
        writeRecords(updated)
        return updated
    }

    private static func loadRecordsLocked() -> [TimelapseRecord] {
        let url = timelapsesDir().appendingPathComponent(indexFile)
        guard let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([TimelapseRecord].self, from: data) else {
            return []
        }
        return decoded
    }

    static func deleteRecord(_ recordId: String) -> [TimelapseRecord] {
        lock.lock()
        defer { lock.unlock() }
        let current = loadRecordsLocked()
        if let target = current.first(where: { $0.id == recordId }) {
            try? FileManager.default.removeItem(atPath: target.localFilePath)
            if let thumb = target.thumbnailPath {
                try? FileManager.default.removeItem(atPath: thumb)
            }
        }
        let updated = current.filter { $0.id != recordId }
        writeRecords(updated)
        return updated.sorted { $0.createdAt > $1.createdAt }
    }

    static func isValidImage(_ url: URL) -> Bool {
        guard let data = try? Data(contentsOf: url), !data.isEmpty else { return false }
        guard let image = UIImage(data: data) else { return false }
        return image.size.width > 0 && image.size.height > 0
    }

    static func listFrameFiles(_ sessionDir: URL) -> [URL] {
        let files = (try? FileManager.default.contentsOfDirectory(at: sessionDir, includingPropertiesForKeys: nil)) ?? []
        return files
            .filter { $0.lastPathComponent.hasPrefix("frame_") && $0.pathExtension.lowercased() == "jpg" }
            .sorted { $0.lastPathComponent < $1.lastPathComponent }
    }

    static func clearAllSessions() {
        let root = sessionsRoot()
        try? FileManager.default.removeItem(at: root)
    }

    static func stamp() -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyyMMdd_HHmmss"
        return formatter.string(from: Date())
    }
}

import Foundation
import UserNotifications

enum TimelapseNotifications {
    static func requestAuthorizationIfNeeded() async -> Bool {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        if settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional {
            return true
        }
        if settings.authorizationStatus == .denied { return false }
        return (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    static func notifyCompletion(record: TimelapseRecord) {
        Task {
            guard await requestAuthorizationIfNeeded() else { return }
            let content = UNMutableNotificationContent()
            content.title = "Timelapse pronto"
            content.body = "\(record.webcamName) · \(record.frameCount) scatti · \(String(format: "%.1f", record.videoDurationSec))s"
            content.sound = .default
            let request = UNNotificationRequest(identifier: record.id, content: content, trigger: nil)
            try? await UNUserNotificationCenter.current().add(request)
        }
    }
}

import Foundation
import UserNotifications
import UIKit
import NeerMinderShared

@MainActor
final class ReminderManager: NSObject, UNUserNotificationCenterDelegate {
    static let shared = ReminderManager()

    nonisolated static let categoryID = "NEERMINDER_HYDRATION_REMINDER"
    nonisolated static let cupActionPrefix = "LOG_CUP_"
    nonisolated static let actionSnooze = "SNOOZE_30M"

    private let center = UNUserNotificationCenter.current()

    func configure() {
        center.delegate = self
        registerQuickCupCategory(using: NeerMinderAppState.shared)
    }

    /// Registers the user's actual 4 quick cups (e.g. "10oz Water", "6oz Tea", "10oz Smoothie", "16.9oz Water")
    /// as rich Lock Screen / Long-Hold notification actions just like `reminder long holded.JPG`!
    func registerQuickCupCategory(using appState: NeerMinderAppState) {
        let cups = Array(appState.snapshot.cups.prefix(4))
        var actions: [UNNotificationAction] = cups.map { cup in
            let drink = model.DefaultCatalog.shared.findDrink(
                id: cup.defaultDrinkTypeId,
                customDrinks: appState.snapshot.allDrinks
            )
            let vol = appState.formatVolume(cup.volumeMl)
            return UNNotificationAction(
                identifier: "\(Self.cupActionPrefix)\(cup.id)",
                title: "\(vol) \(drink.name)",
                options: []
            )
        }
        actions.append(UNNotificationAction(identifier: Self.actionSnooze, title: "Snooze 30m"))

        let category = UNNotificationCategory(
            identifier: Self.categoryID,
            actions: actions,
            intentIdentifiers: [],
            options: []
        )
        center.setNotificationCategories([category])
    }

    func requestPermission() async -> Bool {
        (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    func rescheduleReminders(using appState: NeerMinderAppState) async {
        registerQuickCupCategory(using: appState)
        center.removePendingNotificationRequests(withIdentifiers: (0..<24).map { "neerminder_rem_\($0)" })

        let now = Date()
        let comps = Calendar.current.dateComponents([.hour, .minute], from: now)
        let planned = appState.kmpStore.planRemindersForToday(
            currentHour: Int32(comps.hour ?? 8),
            currentMinute: Int32(comps.minute ?? 0)
        )

        let summary = appState.snapshot.todaySummary
        let profile = appState.snapshot.profile
        let settings = appState.snapshot.reminderSettings
        let availableStickers = NeerAssetCatalog.stickerNames

        let activeSound = NotificationSoundStore.shared.activeUNNotificationSound()
        let allowStickers = NotificationSoundStore.shared.stickersInNotifications

        for (index, item) in planned.prefix(24).enumerated() {
            let content = UNMutableNotificationContent()
            content.title = item.title
            content.body = item.body
            content.sound = activeSound
            content.categoryIdentifier = Self.categoryID
            if settings.timeSensitiveNotifications {
                content.interruptionLevel = .timeSensitive
            }

            // Pick a valid sticker from our original comic NeerMoji pack
            let stickerName = availableStickers.contains(item.stickerAssetName)
                ? item.stickerAssetName
                : availableStickers[index % availableStickers.count]

            content.userInfo = [
                "stickerAssetName": stickerName,
                "showLiveCharacter": allowStickers ? item.showLiveCharacter : true,
                "characterId": profile.selectedCharacterId,
                "progressRatio": summary.progressRatio,
                "progressPercent": Int(summary.progressPercent),
                "totalFormatted": appState.formatVolume(summary.totalEffectiveHydrationMl),
                "remainingFormatted": appState.formatVolume(summary.remainingMl),
                "goalMet": summary.goalMet,
                "accentHex": NeerMinderAppState.argbHex(for: profile.accentPalette)
            ]

            // Attach crisp circular progress ring thumbnail on the notification banner (matching `reminder example.JPG`!)
            if settings.showProgressInNotification,
               let badgeURL = renderProgressBadgePNG(
                progress: summary.progressRatio,
                accentColor: UIColor(appState.accentColor),
                index: index
               ),
               let attachment = try? UNNotificationAttachment(
                identifier: "progress_ring_\(index)",
                url: badgeURL,
                options: [UNNotificationAttachmentOptionsThumbnailHiddenKey: false]
               ) {
                content.attachments = [attachment]
            }

            var triggerComps = DateComponents()
            triggerComps.hour = Int(item.hour)
            triggerComps.minute = Int(item.minute)
            let trigger = UNCalendarNotificationTrigger(dateMatching: triggerComps, repeats: false)
            let req = UNNotificationRequest(identifier: "neerminder_rem_\(index)", content: content, trigger: trigger)
            try? await center.add(req)
        }

        await updateAppIconBadge(using: appState)
    }

    /// Fires a sample varied reminder in 3 seconds so users can preview the banner & long-hold NeerMoji/character!
    func sendTestReminder(using appState: NeerMinderAppState) async {
        _ = await requestPermission()
        registerQuickCupCategory(using: appState)

        let summary = appState.snapshot.todaySummary
        let profile = appState.snapshot.profile
        let stickers = NeerAssetCatalog.stickerNames
        let pickedSticker = stickers.randomElement() ?? "neermoji_01_chug"
        let allowStickers = NotificationSoundStore.shared.stickersInNotifications
        let showChar = allowStickers ? Bool.random() : true
        let name = profile.displayName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Friend" : profile.displayName
        let sampleBodies = [
            "\(name), time for a break with a cup of water!",
            "Hey \(name), quick hydration check — grab a refreshing sip!",
            "\(name), your hydration meter is calling — top it off!",
            "Pause and pour, \(name)! A crisp glass of water keeps you sharp."
        ]

        let content = UNMutableNotificationContent()
        content.title = "NeerMinder"
        content.body = sampleBodies.randomElement()!
        content.sound = NotificationSoundStore.shared.activeUNNotificationSound()
        content.categoryIdentifier = Self.categoryID
        content.userInfo = [
            "stickerAssetName": pickedSticker,
            "showLiveCharacter": showChar,
            "characterId": profile.selectedCharacterId,
            "progressRatio": summary.progressRatio,
            "progressPercent": Int(summary.progressPercent),
            "totalFormatted": appState.formatVolume(summary.totalEffectiveHydrationMl),
            "remainingFormatted": appState.formatVolume(summary.remainingMl),
            "goalMet": summary.goalMet,
            "accentHex": NeerMinderAppState.argbHex(for: profile.accentPalette)
        ]

        if let badgeURL = renderProgressBadgePNG(
            progress: summary.progressRatio,
            accentColor: UIColor(appState.accentColor),
            index: 99
        ),
           let attachment = try? UNNotificationAttachment(
            identifier: "test_progress_ring",
            url: badgeURL,
            options: [UNNotificationAttachmentOptionsThumbnailHiddenKey: false]
           ) {
            content.attachments = [attachment]
        }

        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 3, repeats: false)
        let req = UNNotificationRequest(identifier: "neerminder_test_\(Int(Date().timeIntervalSince1970))", content: content, trigger: trigger)
        try? await center.add(req)
    }

    func updateAppIconBadge(using appState: NeerMinderAppState) async {
        let mode = appState.snapshot.profile.appIconBadgeMode
        let summary = appState.snapshot.todaySummary
        let badgeCount: Int = switch mode {
        case .NONE: 0
        case .PERCENTAGE: Int(summary.progressPercent)
        case .REMAINING:
            Int(engine.HydrationCalculator.shared.toDisplayVolume(
                volumeMl: summary.remainingMl,
                unitSystem: appState.snapshot.profile.unitSystem
            ).rounded())
        @unknown default: 0
        }
        try? await center.setBadgeCount(max(0, badgeCount))
    }

    /// Renders a clean circular hydration progress ring + white water drop badge for notification banners.
    private func renderProgressBadgePNG(progress: Double, accentColor: UIColor, index: Int) -> URL? {
        let size = CGSize(width: 120, height: 120)
        let renderer = UIGraphicsImageRenderer(size: size)
        let img = renderer.image { ctx in
            let rect = CGRect(origin: .zero, size: size)
            // Soft outer tinted circle
            accentColor.withAlphaComponent(0.18).setFill()
            UIBezierPath(ovalIn: rect.insetBy(dx: 4, dy: 4)).fill()

            // Background ring track
            let center = CGPoint(x: 60, y: 60)
            let track = UIBezierPath(arcCenter: center, radius: 48, startAngle: 0, endAngle: .pi * 2, clockwise: true)
            track.lineWidth = 10
            accentColor.withAlphaComponent(0.28).setStroke()
            track.stroke()

            // Active progress arc
            let endAngle = -.pi / 2.0 + (.pi * 2.0 * min(1.0, max(0.04, progress)))
            let arc = UIBezierPath(arcCenter: center, radius: 48, startAngle: -.pi / 2.0, endAngle: endAngle, clockwise: true)
            arc.lineWidth = 10
            arc.lineCapStyle = .round
            accentColor.setStroke()
            arc.stroke()

            // Solid blue inner circle + crisp white water droplet
            accentColor.setFill()
            UIBezierPath(ovalIn: rect.insetBy(dx: 22, dy: 22)).fill()

            let drop = UIBezierPath()
            drop.move(to: CGPoint(x: 60, y: 34))
            drop.addCurve(to: CGPoint(x: 78, y: 66), controlPoint1: CGPoint(x: 68, y: 46), controlPoint2: CGPoint(x: 79, y: 56))
            drop.addCurve(to: CGPoint(x: 60, y: 84), controlPoint1: CGPoint(x: 77, y: 78), controlPoint2: CGPoint(x: 69, y: 84))
            drop.addCurve(to: CGPoint(x: 42, y: 66), controlPoint1: CGPoint(x: 51, y: 84), controlPoint2: CGPoint(x: 43, y: 78))
            drop.addCurve(to: CGPoint(x: 60, y: 34), controlPoint1: CGPoint(x: 41, y: 56), controlPoint2: CGPoint(x: 52, y: 46))
            drop.close()
            UIColor.white.setFill()
            drop.fill()
        }
        guard let data = img.pngData() else { return nil }
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("neer_badge_\(index)_\(Int(Date().timeIntervalSince1970)).png")
        try? data.write(to: url)
        return url
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse
    ) async {
        let actionId = response.actionIdentifier
        await MainActor.run {
            let appState = NeerMinderAppState.shared
            if actionId.hasPrefix(Self.cupActionPrefix) {
                let cupId = String(actionId.dropFirst(Self.cupActionPrefix.count))
                if let entry = appState.logCup(cupId: cupId, source: .SHORTCUT) {
                    Task {
                        if appState.snapshot.profile.healthSyncEnabled {
                            await HealthKitManager.shared.writeDrinkEntry(entry)
                        }
                        await ReminderManager.shared.rescheduleReminders(using: appState)
                    }
                }
            }
        }
        if actionId == Self.actionSnooze {
            await scheduleSnoozeReminder()
        }
    }

    private func scheduleSnoozeReminder() async {
        let appState = NeerMinderAppState.shared
        let s = appState.snapshot.todaySummary
        let p = appState.snapshot.profile
        let sticker = NeerAssetCatalog.stickerNames.randomElement() ?? "neermoji_01_chug"
        let content = UNMutableNotificationContent()
        content.title = "NeerMinder"
        content.body = "Your 30-minute break is up — time for a refreshing sip!"
        content.sound = .default
        content.categoryIdentifier = Self.categoryID
        content.userInfo = [
            "stickerAssetName": sticker,
            "showLiveCharacter": Bool.random(),
            "characterId": p.selectedCharacterId,
            "progressRatio": s.progressRatio,
            "progressPercent": Int(s.progressPercent),
            "totalFormatted": appState.formatVolume(s.totalEffectiveHydrationMl),
            "remainingFormatted": appState.formatVolume(s.remainingMl),
            "goalMet": s.goalMet,
            "accentHex": NeerMinderAppState.argbHex(for: p.accentPalette)
        ]
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1800, repeats: false)
        let req = UNNotificationRequest(identifier: "neerminder_snooze", content: content, trigger: trigger)
        try? await UNUserNotificationCenter.current().add(req)
    }
}

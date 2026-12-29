import Foundation
import UIKit
import NeerMinderShared

/// Syncs iOS Home Screen App Icon long-press Quick Actions (`UIApplication.shared.shortcutItems`)
/// to mirror the user's `+` button orbital shortcuts (top 3 Quick Cups + Voice Log) and handles
/// both cold-launch and warm-launch activations.
@MainActor
final class HomeQuickActionsManager {
    static let shared = HomeQuickActionsManager()

    static let quickCupPrefix = "llc.vibin.neerminder.quickcup."
    static let voiceLogType = "llc.vibin.neerminder.voicelog"

    /// Updates the Home Screen app icon long-press menu to match the `+` button shortcuts.
    /// iOS displays up to 4 dynamic shortcut items (top 3 Quick Cups + Voice Log).
    func syncShortcuts(from appState: NeerMinderAppState) {
        let cups = Array(appState.snapshot.cups.prefix(3))
        var items: [UIApplicationShortcutItem] = cups.map { cup in
            let drink = model.DefaultCatalog.shared.findDrink(
                id: cup.defaultDrinkTypeId,
                customDrinks: appState.snapshot.allDrinks
            )
            let formattedVol = appState.formatVolume(cup.volumeMl)
            let title = "\(formattedVol) \(drink.name)"
            let subtitle: String? = cup.name.caseInsensitiveCompare(drink.name) == .orderedSame
                ? "Quick log"
                : cup.name

            return UIApplicationShortcutItem(
                type: "\(Self.quickCupPrefix)\(cup.id)",
                localizedTitle: title,
                localizedSubtitle: subtitle,
                icon: UIApplicationShortcutIcon(systemImageName: sfSymbol(forIconKey: cup.iconKey)),
                userInfo: ["cupId": cup.id as NSSecureCoding]
            )
        }

        items.append(
            UIApplicationShortcutItem(
                type: Self.voiceLogType,
                localizedTitle: "Voice Log",
                localizedSubtitle: "Speak or type drinks",
                icon: UIApplicationShortcutIcon(systemImageName: "mic.fill"),
                userInfo: nil
            )
        )

        UIApplication.shared.shortcutItems = items
    }

    /// Executes a Home Screen Quick Action (both cold launch and warm launch).
    @discardableResult
    func handle(_ shortcutItem: UIApplicationShortcutItem) -> Bool {
        let appState = NeerMinderAppState.shared

        if shortcutItem.type == Self.voiceLogType {
            NeerMinderDeepLinkRouter.shared.pendingScreen = .voiceLog
            return true
        }

        if shortcutItem.type.hasPrefix(Self.quickCupPrefix) {
            let cupId = (shortcutItem.userInfo?["cupId"] as? String)
                ?? String(shortcutItem.type.dropFirst(Self.quickCupPrefix.count))
            guard !cupId.isEmpty else { return false }

            NeerMinderDeepLinkRouter.shared.pendingScreen = .today
            if let entry = appState.logCup(cupId: cupId, source: .SHORTCUT) {
                let profile = appState.snapshot.profile
                HapticsManager.shared.playPourSplash(enabled: profile.hapticsEnabled && profile.waterHapticsEnabled)
                Task {
                    if profile.healthSyncEnabled {
                        await HealthKitManager.shared.writeDrinkEntry(entry)
                    }
                    await ReminderManager.shared.rescheduleReminders(using: appState)
                    await CloudKitSharingManager.shared.publishMyProgress(from: appState.snapshot)
                }
            }
            return true
        }

        return false
    }

    private func sfSymbol(forIconKey key: String) -> String {
        switch key {
        case "water_drop", "drop": return "drop.fill"
        case "cup_tumbler", "glass", "glass_small", "cup": return "cup.and.saucer.fill"
        case "sparkling_bottle", "bottle", "milk_bottle", "skim_milk_bottle", "soda_bottle", "kombucha_bottle", "shaker_bottle":
            return "waterbottle.fill"
        case "tea_cup", "herbal_mug", "hot_cocoa_mug", "coffee_beans", "espresso_cup", "mug":
            return "mug.fill"
        case "blender_jar", "tall_latte", "iced_glass", "coconut_straw", "lemonade_glass":
            return "takeoutbag.and.cup.and.straw.fill"
        case "wine_glass", "cocktail_glass", "beer_stein", "liquor_bottle":
            return "wineglass.fill"
        case "citrus_slice", "sports_runner":
            return "bolt.fill"
        default:
            return NeerMinderIconMapper.sfSymbol(for: key)
        }
    }
}

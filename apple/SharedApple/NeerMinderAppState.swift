import Foundation
import SwiftUI
import Observation
import WidgetKit
import NeerMinderShared

public enum NeerMinderAppGroup {
    public static let suiteName = "group.llc.vibin.neerminder"
    public static let stateKey = "neerminder_store_state_v1"
    public static let stateUpdatedAtKey = "neerminder_store_updated_at_ms_v1"
    public static let deletedIdsKey = "neerminder_deleted_entry_ids_v1"
    public static let notifSummaryKey = "neerminder_notif_summary_v1"
    public static let friendsCacheKey = "neerminder_cached_friends_v1"
    public static let pendingReactionsKey = "neerminder_pending_widget_reactions_v1"

    public static var defaults: UserDefaults {
        UserDefaults(suiteName: suiteName) ?? .standard
    }
}

public struct NeerNotificationLiveSummary: Codable, Sendable {
    public let progressRatio: Double
    public let progressPercent: Int
    public let totalFormatted: String
    public let remainingFormatted: String
    public let goalMet: Bool
    public let characterId: String
    public let accentHex: Int64
    public let updatedAtEpochMs: Int64
}

public struct PendingWidgetReaction: Codable, Hashable, Sendable {
    public let friendId: String
    public let kind: String
    public let createdAtEpochMs: Int64

    public init(friendId: String, kind: String, createdAtEpochMs: Int64) {
        self.friendId = friendId
        self.kind = kind
        self.createdAtEpochMs = createdAtEpochMs
    }
}

public struct CachedWidgetFriend: Codable, Identifiable, Hashable, Sendable {
    public let id: String
    public let recordName: String
    public let zoneName: String
    public let zoneOwnerName: String
    public let displayName: String
    public let intakeMl: Double
    public let goalMl: Double
    public let progressRatio: Double
    public let characterId: String
    public var pokesSentToday: Int
    public var lastPokeDayKey: String
    public var reactionKeyBase64: String?

    public init(
        id: String,
        recordName: String,
        zoneName: String,
        zoneOwnerName: String,
        displayName: String,
        intakeMl: Double,
        goalMl: Double,
        progressRatio: Double,
        characterId: String,
        pokesSentToday: Int = 0,
        lastPokeDayKey: String = "",
        reactionKeyBase64: String? = nil
    ) {
        self.id = id
        self.recordName = recordName
        self.zoneName = zoneName
        self.zoneOwnerName = zoneOwnerName
        self.displayName = displayName
        self.intakeMl = intakeMl
        self.goalMl = goalMl
        self.progressRatio = progressRatio
        self.characterId = characterId
        self.pokesSentToday = pokesSentToday
        self.lastPokeDayKey = lastPokeDayKey
        self.reactionKeyBase64 = reactionKeyBase64
    }
}

public enum NeerWidgetFriendsCache {
    public static func load() -> [CachedWidgetFriend] {
        guard let data = NeerMinderAppGroup.defaults.data(forKey: NeerMinderAppGroup.friendsCacheKey),
              let decoded = try? JSONDecoder().decode([CachedWidgetFriend].self, from: data) else {
            return []
        }
        return decoded
    }

    public static func save(_ friends: [CachedWidgetFriend]) {
        if let data = try? JSONEncoder().encode(friends) {
            NeerMinderAppGroup.defaults.set(data, forKey: NeerMinderAppGroup.friendsCacheKey)
        }
    }
}

/// Shared Observable state container wrapping the Kotlin Multiplatform `NeerMinderStore`
/// exported directly via Kotlin 2.5 Swift Export + SwiftPM.
@MainActor
@Observable
public final class NeerMinderAppState {
    public static let shared = NeerMinderAppState()

    public let kmpStore: store.NeerMinderStore
    public private(set) var snapshot: store.NeerMinderSnapshot
    public var splashTrigger: Int = 0
    public var lastLoggedDrinkColorHex: Int64 = 0xFF2B8CEE
    public var lastToastMessage: String?

    private init() {
        let created = NeerMinderFileStore.shared.createStore()
        self.kmpStore = created
        self.snapshot = created.currentSnapshot()
        persistNotificationLiveSummary()
    }

    public func refresh() {
        kmpStore.reloadFromPersistence()
        snapshot = kmpStore.currentSnapshot()
    }

    @discardableResult
    public func logDrink(
        volumeMl: Double,
        drinkTypeId: String = "water",
        note: String? = nil,
        source: model.LogSource = .MANUAL,
        timestampEpochMs: Int64? = nil,
        externalHealthId: String? = nil
    ) -> model.DrinkEntry {
        let entry = kmpStore.logDrink(
            volumeMl: volumeMl,
            drinkTypeId: drinkTypeId,
            note: note,
            source: source,
            timestampEpochMs: timestampEpochMs,
            externalHealthId: externalHealthId
        )
        lastLoggedDrinkColorHex = entry.colorHex
        syncSnapshot(triggerSplash: true)
        let formatted = formatVolume(volumeMl)
        lastToastMessage = "Logged \(formatted) \(entry.drinkName)"
        return entry
    }

    @discardableResult
    public func logCup(cupId: String, overrideDrinkTypeId: String? = nil, source: model.LogSource = .QUICK_CUP) -> model.DrinkEntry? {
        let entry = kmpStore.logCup(cupId: cupId, overrideDrinkTypeId: overrideDrinkTypeId, source: source)
        if let entry {
            lastLoggedDrinkColorHex = entry.colorHex
            syncSnapshot(triggerSplash: true)
            lastToastMessage = "Logged \(formatVolume(entry.volumeMl)) \(entry.drinkName)"
        }
        return entry
    }

    public func parseNaturalLanguage(_ text: String, nowEpochMs: Int64? = nil) -> [nlp.ParsedDrinkItem] {
        kmpStore.parseNaturalLanguage(input: text, nowEpochMs: nowEpochMs)
    }

    @discardableResult
    public func logParsedDrinks(_ items: [nlp.ParsedDrinkItem], timestampEpochMs: Int64? = nil) -> [model.DrinkEntry] {
        let logged = kmpStore.logParsedDrinks(items: items, timestampEpochMs: timestampEpochMs)
        if !logged.isEmpty {
            if let last = logged.last {
                lastLoggedDrinkColorHex = last.colorHex
            }
            syncSnapshot(triggerSplash: true)
            lastToastMessage = "Logged \(logged.count) drink\(logged.count == 1 ? "" : "s")"
        }
        return logged
    }

    public var stateUpdatedAtMs: Int64 {
        Int64(NeerMinderAppGroup.defaults.double(forKey: NeerMinderAppGroup.stateUpdatedAtKey))
    }

    public var deletedEntryIds: [String] {
        NeerMinderAppGroup.defaults.stringArray(forKey: NeerMinderAppGroup.deletedIdsKey) ?? []
    }

    private func recordDeletedEntryId(_ id: String) {
        var list = deletedEntryIds
        if !list.contains(id) {
            list.append(id)
            if list.count > 200 { list.removeFirst(list.count - 200) }
            NeerMinderAppGroup.defaults.set(list, forKey: NeerMinderAppGroup.deletedIdsKey)
        }
    }

    /// Merges remote state arriving over WatchConnectivity without triggering a bounce push.
    public func applyRemoteSyncedState(
        rawJson: String,
        preferRemoteSettings: Bool,
        remoteDeletedIds: [String],
        remoteUpdatedAtMs: Int64
    ) {
        let mergedDeleted = Array(Set(deletedEntryIds + remoteDeletedIds).prefix(200))
        NeerMinderAppGroup.defaults.set(mergedDeleted, forKey: NeerMinderAppGroup.deletedIdsKey)

        let ok = kmpStore.mergeRemoteState(
            remoteRawJson: rawJson,
            preferRemoteSettings: preferRemoteSettings,
            remoteDeletedEntryIds: mergedDeleted
        )
        guard ok else { return }

        if remoteUpdatedAtMs > stateUpdatedAtMs {
            NeerMinderAppGroup.defaults.set(Double(remoteUpdatedAtMs), forKey: NeerMinderAppGroup.stateUpdatedAtKey)
        }
        snapshot = kmpStore.currentSnapshot()
        persistNotificationLiveSummary()
        WidgetCenter.shared.reloadAllTimelines()
    }

    public func undoLastLog() {
        if let undone = kmpStore.undoLastLog() {
            recordDeletedEntryId(undone.id)
            syncSnapshot(triggerSplash: false)
            lastToastMessage = "Undid \(undone.drinkName)"
        }
    }

    public func deleteEntry(id: String) {
        if kmpStore.deleteEntry(entryId: id) {
            recordDeletedEntryId(id)
            syncSnapshot(triggerSplash: false)
        }
    }

    @discardableResult
    public func updateEntry(
        id: String,
        volumeMl: Double,
        drinkTypeId: String,
        timestampEpochMs: Int64,
        note: String?
    ) -> Bool {
        let updated = kmpStore.updateEntry(
            entryId: id,
            newVolumeMl: volumeMl,
            newDrinkTypeId: drinkTypeId,
            newTimestampEpochMs: timestampEpochMs,
            newNote: note
        )
        if updated {
            syncSnapshot(triggerSplash: false)
            let drink = model.DefaultCatalog.shared.findDrink(id: drinkTypeId, customDrinks: snapshot.allDrinks)
            lastToastMessage = "Updated \(formatVolume(volumeMl)) \(drink.name)"
        }
        return updated
    }

    public func eraseAllHistory() {
        kmpStore.eraseAllHistory()
        syncSnapshot(triggerSplash: false)
    }

    public func updateProfile(_ transform: (model.UserProfile) -> model.UserProfile) {
        let updated = transform(snapshot.profile)
        kmpStore.updateProfile(profile: updated)
        syncSnapshot(triggerSplash: false)
    }

    public func updateReminderSettings(_ settings: model.ReminderSettings) {
        kmpStore.updateReminderSettings(settings: settings)
        syncSnapshot(triggerSplash: false)
    }

    public func saveCustomDrink(_ drink: model.DrinkType) {
        kmpStore.saveCustomDrink(drink: drink)
        syncSnapshot(triggerSplash: false)
    }

    public func deleteCustomDrink(id: String) {
        kmpStore.deleteCustomDrink(drinkId: id)
        syncSnapshot(triggerSplash: false)
    }

    public func setDrinkArchived(id: String, archived: Bool) {
        kmpStore.setDrinkArchived(drinkId: id, archived: archived)
        syncSnapshot(triggerSplash: false)
    }

    public func saveCupPreset(_ cup: model.CupPreset) {
        kmpStore.saveCupPreset(cup: cup)
        syncSnapshot(triggerSplash: false)
    }

    public func deleteCupPreset(id: String) {
        kmpStore.deleteCupPreset(cupId: id)
        syncSnapshot(triggerSplash: false)
    }

    public func updateDynamicGoalContext(_ context: model.DynamicGoalContext) {
        kmpStore.updateDynamicGoalContext(context: context)
        syncSnapshot(triggerSplash: false)
    }

    public func mergeExternalHealthEntries(_ entries: [model.DrinkEntry]) -> Int32 {
        let added = kmpStore.mergeExternalHealthEntries(externalEntries: entries)
        if added > 0 {
            syncSnapshot(triggerSplash: false)
        }
        return added
    }

    public func buildHistoryReport(
        range: analytics.HistoryRange,
        anchorDayKey: String,
        filterDrinkTypeId: String? = nil
    ) -> analytics.HistoryReport {
        kmpStore.buildHistoryReport(range: range, anchorDayKey: anchorDayKey, filterDrinkTypeId: filterDrinkTypeId)
    }

    public func importWaterMinderCsv(_ csv: String) -> Int32 {
        let count = kmpStore.importWaterMinderCsv(csvText: csv)
        if count > 0 {
            syncSnapshot(triggerSplash: false)
        }
        return count
    }

    public func formatVolume(_ volumeMl: Double, includeUnit: Bool = true) -> String {
        engine.HydrationCalculator.shared.formatVolume(
            volumeMl: volumeMl,
            unitSystem: snapshot.profile.unitSystem,
            includeUnit: includeUnit,
            twoDecimals: snapshot.profile.showTwoDecimals
        )
    }

    public nonisolated static func color(for palette: model.AccentPalette) -> Color {
        switch palette {
        case .OCEAN: Color(red: 0.08, green: 0.49, blue: 0.94)
        case .LAGOON: Color(red: 0.04, green: 0.68, blue: 0.78)
        case .PINK: Color(red: 0.93, green: 0.28, blue: 0.60)
        case .CORAL: Color(red: 0.95, green: 0.42, blue: 0.36)
        case .INDIGO: Color(red: 0.38, green: 0.40, blue: 0.95)
        case .EMERALD: Color(red: 0.10, green: 0.72, blue: 0.52)
        case .SUNSET: Color(red: 0.96, green: 0.56, blue: 0.16)
        @unknown default: Color(red: 0.08, green: 0.49, blue: 0.94)
        }
    }

    public nonisolated static func argbHex(for palette: model.AccentPalette) -> Int64 {
        switch palette {
        case .OCEAN: 0xFF147DF0
        case .LAGOON: 0xFF0AADC7
        case .PINK: 0xFFED4799
        case .CORAL: 0xFFF26B5C
        case .INDIGO: 0xFF6166F2
        case .EMERALD: 0xFF1AB885
        case .SUNSET: 0xFFF58F29
        @unknown default: 0xFF147DF0
        }
    }

    public static func displayName(for palette: model.AccentPalette) -> String {
        switch palette {
        case .OCEAN: "Ocean Blue"
        case .LAGOON: "Lagoon Teal"
        case .PINK: "Blossom Pink"
        case .CORAL: "Coral"
        case .INDIGO: "Indigo"
        case .EMERALD: "Emerald"
        case .SUNSET: "Sunset"
        @unknown default: "Ocean Blue"
        }
    }

    public static func defaultAccent(
        for sex: model.BiologicalProfile,
        lifeStage: model.LifeStageAdjustment = .NONE
    ) -> model.AccentPalette {
        if lifeStage == .PREGNANT || lifeStage == .BREASTFEEDING {
            return .INDIGO
        }
        switch sex {
        case .FEMALE: return .PINK
        case .MALE: return .OCEAN
        case .OTHER: return .OCEAN
        @unknown default: return .OCEAN
        }
    }

    public static let allAccentPalettes: [model.AccentPalette] = [
        .OCEAN, .PINK, .LAGOON, .INDIGO, .EMERALD, .CORAL, .SUNSET
    ]

    public var accentColor: Color {
        Self.color(for: snapshot.profile.accentPalette)
    }

    public var preferredColorScheme: ColorScheme? {
        switch snapshot.profile.themeMode {
        case .LIGHT: .light
        case .DARK: .dark
        case .SYSTEM: nil
        @unknown default: nil
        }
    }

    private func syncSnapshot(triggerSplash: Bool) {
        snapshot = kmpStore.currentSnapshot()
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000.0)
        NeerMinderAppGroup.defaults.set(Double(nowMs), forKey: NeerMinderAppGroup.stateUpdatedAtKey)
        persistNotificationLiveSummary()
        if triggerSplash {
            splashTrigger += 1
        }
        WidgetCenter.shared.reloadAllTimelines()
        #if canImport(WatchConnectivity)
        WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: false)
        #endif
    }

    private func persistNotificationLiveSummary() {
        let s = snapshot.todaySummary
        let p = snapshot.profile
        let summary = NeerNotificationLiveSummary(
            progressRatio: min(1.0, max(0.0, s.progressRatio)),
            progressPercent: Int(s.progressPercent),
            totalFormatted: formatVolume(s.totalEffectiveHydrationMl),
            remainingFormatted: formatVolume(s.remainingMl),
            goalMet: s.goalMet,
            characterId: p.selectedCharacterId,
            accentHex: Self.argbHex(for: p.accentPalette),
            updatedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000.0)
        )
        if let data = try? JSONEncoder().encode(summary) {
            NeerMinderAppGroup.defaults.set(data, forKey: NeerMinderAppGroup.notifSummaryKey)
        }
    }
}

// MARK: - Swift Ergonomics & Dual-Tone Icon Helpers

public extension Color {
    init(argbHex: Int64) {
        let u = UInt64(bitPattern: argbHex)
        let a = Double((u >> 24) & 0xFF) / 255.0
        let r = Double((u >> 16) & 0xFF) / 255.0
        let g = Double((u >> 8) & 0xFF) / 255.0
        let b = Double(u & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }

    /// Subtle ice-blue tinted light-mode canvas inspired by clean Liquid Glass surfaces.
    static var neerCanvasBackground: Color {
        #if os(iOS)
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark
                ? UIColor(red: 0.05, green: 0.07, blue: 0.10, alpha: 1.0)
                : UIColor(red: 0.955, green: 0.975, blue: 0.996, alpha: 1.0)
        })
        #else
        Color.black
        #endif
    }

    /// Soft cool blue-tinted Liquid Glass card tint for stat tiles and callouts.
    static var neerBlueGlassCard: Color {
        #if os(iOS)
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark
                ? UIColor(red: 0.10, green: 0.15, blue: 0.23, alpha: 0.90)
                : UIColor(red: 0.91, green: 0.96, blue: 1.00, alpha: 0.92)
        })
        #else
        Color.blue.opacity(0.18)
        #endif
    }
}

public enum NeerMinderIconMapper {
    public static func sfSymbol(for key: String) -> String {
        switch key {
        case "drop": return "drop.fill"
        case "sparkles": return "waterbottle.fill"
        case "bolt": return "bolt.fill"
        case "leaf": return "leaf.circle.fill"
        case "milk": return "waterbottle.fill"
        case "kombucha": return "wineglass.fill"
        case "cup", "glass", "glass_small": return "cup.and.saucer.fill"
        case "mug": return "mug.fill"
        case "bottle", "tumbler", "flask": return "waterbottle.fill"
        case "tea": return "cup.and.heat.waves.fill"
        case "coffee": return "cup.and.saucer.fill"
        case "citrus": return "sun.max.circle.fill"
        case "blender": return "takeoutbag.and.cup.and.straw.fill"
        case "can": return "waterbottle"
        case "bowl": return "flame.circle.fill"
        case "beer": return "mug.fill"
        case "wine": return "wineglass.fill"
        case "cocktail": return "wineglass"
        case "flame": return "flame.fill"
        case "sunrise": return "sunrise.fill"
        case "crown": return "crown.fill"
        case "trophy": return "trophy.fill"
        case "checkmark_seal": return "checkmark.seal.fill"
        case "water_waves": return "water.waves"
        default: return "drop.fill"
        }
    }
}

public struct NeerCharacterOption: Identifiable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let category: String
    public let assetPrefix: String?
    public let fallbackStyle: Int32 // matches model.HomeDisplayStyle rawValue

    public init(id: String, name: String, category: String, assetPrefix: String?, fallbackStyle: Int32 = 0) {
        self.id = id
        self.name = name
        self.category = category
        self.assetPrefix = assetPrefix
        self.fallbackStyle = fallbackStyle
    }
}

public enum NeerAssetCatalog {
    public static let categories: [String] = ["Classic", "Active", "Pets", "Summer", "Winter", "Robots", "Memes", "Vessels"]

    public static let characters: [NeerCharacterOption] = [
        NeerCharacterOption(id: "classic_casual", name: "Casual", category: "Classic", assetPrefix: "char_classic_casual"),
        NeerCharacterOption(id: "classic_woman", name: "Breezy", category: "Classic", assetPrefix: "char_classic_woman"),
        NeerCharacterOption(id: "fit_girl", name: "Athletic", category: "Active", assetPrefix: "char_fit_girl"),
        NeerCharacterOption(id: "active_man", name: "Lean", category: "Active", assetPrefix: "char_active_man"),
        NeerCharacterOption(id: "flex_man", name: "Flex", category: "Active", assetPrefix: "char_flex_man"),
        NeerCharacterOption(id: "active_pose", name: "Stride", category: "Active", assetPrefix: "char_active_pose"),
        NeerCharacterOption(id: "cute_puppy", name: "Puppy", category: "Pets", assetPrefix: "char_cute_puppy"),
        NeerCharacterOption(id: "summer_surfer", name: "Surfer", category: "Summer", assetPrefix: "char_summer_surfer"),
        NeerCharacterOption(id: "winter_hoodie", name: "Cozy Parka", category: "Winter", assetPrefix: "char_winter_hoodie"),
        NeerCharacterOption(id: "robot_retro", name: "Retro Mecha", category: "Robots", assetPrefix: "char_robot_retro"),
        NeerCharacterOption(id: "robot_cyber", name: "Cyber Bot", category: "Robots", assetPrefix: "char_robot_cyber"),
        NeerCharacterOption(id: "meme_sahur", name: "Tung Tung Sahur", category: "Memes", assetPrefix: "char_meme_sahur"),
        NeerCharacterOption(id: "vessel_drop", name: "Neer Drop", category: "Vessels", assetPrefix: nil, fallbackStyle: 1),
        NeerCharacterOption(id: "vessel_bottle", name: "Hydro Bottle", category: "Vessels", assetPrefix: nil, fallbackStyle: 2),
        NeerCharacterOption(id: "vessel_lotus", name: "Lotus", category: "Vessels", assetPrefix: nil, fallbackStyle: 3)
    ]

    public static let stickerNames: [String] = [
        "neermoji_01_chug",
        "neermoji_02_think",
        "neermoji_03_desert",
        "neermoji_04_gym",
        "neermoji_05_coffee",
        "neermoji_06_victory",
        "neermoji_08_sparkle",
        "neermoji_10_sahur",
        "neermoji_11_fit_hydrate",
        "neermoji_12_fit_victory"
    ]

    public static func character(for id: String) -> NeerCharacterOption {
        characters.first { $0.id == id } ?? characters[0]
    }

    public static let autoDefaultCharacterIds: Set<String> = [
        "classic_casual",
        "classic_woman",
        "fit_girl",
        "active_man"
    ]

    /// Picks the smart default character based on biological sex and activity level:
    /// - Female + Very Active/Athlete -> `fit_girl` ("Athletic")
    /// - Female (other activity levels) -> `classic_woman` ("Breezy")
    /// - Male/Other + Very Active/Athlete -> `active_man` ("Lean")
    /// - Male/Other (other activity levels) -> `classic_casual` ("Casual")
    public static func defaultCharacterId(
        for biologicalProfile: model.BiologicalProfile,
        activityLevel: model.ActivityLevel
    ) -> String {
        let isVeryActive = (activityLevel == .ACTIVE || activityLevel == .ATHLETE)
        switch biologicalProfile {
        case .FEMALE:
            return isVeryActive ? "fit_girl" : "classic_woman"
        default:
            return isVeryActive ? "active_man" : "classic_casual"
        }
    }

    /// Updates `selectedCharacterId` when the user is still using one of the standard default avatars,
    /// preserving custom picks (e.g. Puppy, Surfer, Cyber Bot, Tung Tung Sahur).
    public static func resolvedCharacterId(
        currentCharacterId: String,
        biologicalProfile: model.BiologicalProfile,
        activityLevel: model.ActivityLevel
    ) -> String {
        guard autoDefaultCharacterIds.contains(currentCharacterId) else {
            return currentCharacterId
        }
        return defaultCharacterId(for: biologicalProfile, activityLevel: activityLevel)
    }
}

public extension model.UserProfile {
    func updating(
        displayName: String? = nil,
        weightKg: Double? = nil,
        biologicalProfile: model.BiologicalProfile? = nil,
        activityLevel: model.ActivityLevel? = nil,
        lifeStage: model.LifeStageAdjustment? = nil,
        climateCondition: model.ClimateCondition? = nil,
        manualGoalMl: Double?? = nil,
        useDynamicWeatherGoal: Bool? = nil,
        useWorkoutGoalBoost: Bool? = nil,
        unitSystem: model.UnitSystem? = nil,
        weekStartDayOfWeek: Int32? = nil,
        dayResetHour: Int32? = nil,
        overhydrationHourlyLimitMl: Double? = nil,
        overhydrationDailyMultiplier: Double? = nil,
        homeDisplayStyle: model.HomeDisplayStyle? = nil,
        silhouetteVariant: model.SilhouetteVariant? = nil,
        selectedCharacterId: String? = nil,
        themeMode: model.AppThemeMode? = nil,
        accentPalette: model.AccentPalette? = nil,
        hapticsEnabled: Bool? = nil,
        waterHapticsEnabled: Bool? = nil,
        overhydrationAlertEnabled: Bool? = nil,
        showTwoDecimals: Bool? = nil,
        useMetricWeightKg: Bool? = nil,
        tiltPhysicsEnabled: Bool? = nil,
        appIconBadgeMode: model.AppIconBadgeMode? = nil,
        healthSyncEnabled: Bool? = nil,
        iCloudSyncEnabled: Bool? = nil
    ) -> model.UserProfile {
        model.UserProfile(
            displayName: displayName ?? self.displayName,
            weightKg: weightKg ?? self.weightKg,
            biologicalProfile: biologicalProfile ?? self.biologicalProfile,
            activityLevel: activityLevel ?? self.activityLevel,
            lifeStage: lifeStage ?? self.lifeStage,
            climateCondition: climateCondition ?? self.climateCondition,
            manualGoalMl: manualGoalMl ?? self.manualGoalMl,
            useDynamicWeatherGoal: useDynamicWeatherGoal ?? self.useDynamicWeatherGoal,
            useWorkoutGoalBoost: useWorkoutGoalBoost ?? self.useWorkoutGoalBoost,
            unitSystem: unitSystem ?? self.unitSystem,
            weekStartDayOfWeek: weekStartDayOfWeek ?? self.weekStartDayOfWeek,
            dayResetHour: dayResetHour ?? self.dayResetHour,
            overhydrationHourlyLimitMl: overhydrationHourlyLimitMl ?? self.overhydrationHourlyLimitMl,
            overhydrationDailyMultiplier: overhydrationDailyMultiplier ?? self.overhydrationDailyMultiplier,
            homeDisplayStyle: homeDisplayStyle ?? self.homeDisplayStyle,
            silhouetteVariant: silhouetteVariant ?? self.silhouetteVariant,
            selectedCharacterId: selectedCharacterId ?? self.selectedCharacterId,
            themeMode: themeMode ?? self.themeMode,
            accentPalette: accentPalette ?? self.accentPalette,
            hapticsEnabled: hapticsEnabled ?? self.hapticsEnabled,
            waterHapticsEnabled: waterHapticsEnabled ?? self.waterHapticsEnabled,
            overhydrationAlertEnabled: overhydrationAlertEnabled ?? self.overhydrationAlertEnabled,
            showTwoDecimals: showTwoDecimals ?? self.showTwoDecimals,
            useMetricWeightKg: useMetricWeightKg ?? self.useMetricWeightKg,
            tiltPhysicsEnabled: tiltPhysicsEnabled ?? self.tiltPhysicsEnabled,
            appIconBadgeMode: appIconBadgeMode ?? self.appIconBadgeMode,
            healthSyncEnabled: healthSyncEnabled ?? self.healthSyncEnabled,
            iCloudSyncEnabled: iCloudSyncEnabled ?? self.iCloudSyncEnabled
        )
    }
}

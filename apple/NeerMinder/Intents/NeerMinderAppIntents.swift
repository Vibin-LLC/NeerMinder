import Foundation
import AppIntents
import UIKit
import UniformTypeIdentifiers
import NeerMinderShared

// MARK: - Deep Link Screen Router (Powers `Open Screen` App Intent)

public enum NeerMinderScreenDestination: String, AppEnum, Sendable {
    case today
    case history
    case sharing
    case settings
    case otherDrinks
    case voiceLog

    public static var typeDisplayRepresentation: TypeDisplayRepresentation { "Screen" }

    public static var caseDisplayRepresentations: [NeerMinderScreenDestination: DisplayRepresentation] {
        [
            .today: "Today",
            .history: "History",
            .sharing: "Sharing",
            .settings: "Settings",
            .otherDrinks: "Other Drinks",
            .voiceLog: "Voice Log"
        ]
    }
}

@MainActor
@Observable
final class NeerMinderDeepLinkRouter {
    static let shared = NeerMinderDeepLinkRouter()
    var pendingScreen: NeerMinderScreenDestination?
}

// MARK: - Dynamic Entities (User's Real Cups & All 41+ Drink Types)

struct CupPresetEntity: AppEntity, Identifiable {
    let id: String
    let name: String
    let volumeMl: Double
    let drinkTypeId: String
    let subtitle: String

    static var typeDisplayRepresentation: TypeDisplayRepresentation { "Cup" }
    static let defaultQuery = CupPresetEntityQuery()

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(
            title: "\(name)",
            subtitle: "\(subtitle)",
            image: .init(systemName: "drop.fill")
        )
    }
}

struct CupPresetEntityQuery: EntityQuery {
    @MainActor
    func entities(for identifiers: [String]) async throws -> [CupPresetEntity] {
        let all = loadAll()
        return all.filter { identifiers.contains($0.id) }
    }

    @MainActor
    func suggestedEntities() async throws -> [CupPresetEntity] {
        loadAll()
    }

    @MainActor
    private func loadAll() -> [CupPresetEntity] {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        return appState.snapshot.cups.map { cup in
            let drink = model.DefaultCatalog.shared.findDrink(id: cup.defaultDrinkTypeId, customDrinks: appState.snapshot.allDrinks)
            let vol = appState.formatVolume(cup.volumeMl)
            return CupPresetEntity(
                id: cup.id,
                name: "\(vol) \(drink.name)",
                volumeMl: cup.volumeMl,
                drinkTypeId: drink.id,
                subtitle: cup.name
            )
        }
    }
}

struct DrinkTypeEntity: AppEntity, Identifiable {
    let id: String
    let name: String

    static var typeDisplayRepresentation: TypeDisplayRepresentation { "Drink Type" }
    static let defaultQuery = DrinkTypeEntityQuery()

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(name)", image: .init(systemName: "drop.fill"))
    }
}

struct DrinkTypeEntityQuery: EntityStringQuery {
    @MainActor
    func entities(for identifiers: [String]) async throws -> [DrinkTypeEntity] {
        loadAll().filter { identifiers.contains($0.id) }
    }

    @MainActor
    func entities(matching string: String) async throws -> [DrinkTypeEntity] {
        let q = string.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return loadAll() }
        return loadAll().filter { $0.name.lowercased().contains(q) }
    }

    @MainActor
    func suggestedEntities() async throws -> [DrinkTypeEntity] {
        loadAll()
    }

    @MainActor
    private func loadAll() -> [DrinkTypeEntity] {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        return appState.snapshot.allDrinks
            .filter { !$0.isArchived }
            .map { DrinkTypeEntity(id: $0.id, name: $0.name) }
    }
}

enum ShortcutVolumeUnit: String, AppEnum {
    case oz
    case ml
    case cups
    case liters

    static var typeDisplayRepresentation: TypeDisplayRepresentation { "Unit" }
    static var caseDisplayRepresentations: [ShortcutVolumeUnit: DisplayRepresentation] {
        [
            .oz: "oz",
            .ml: "ml",
            .cups: "cups",
            .liters: "L"
        ]
    }

    func toMilliliters(_ amount: Double) -> Double {
        switch self {
        case .oz: amount * engine.HydrationCalculator.shared.ML_PER_US_OZ
        case .ml: amount
        case .cups: amount * 236.59
        case .liters: amount * 1000.0
        }
    }
}

enum ExportDataFormat: String, AppEnum {
    case csv
    case json

    static var typeDisplayRepresentation: TypeDisplayRepresentation { "Format" }
    static var caseDisplayRepresentations: [ExportDataFormat: DisplayRepresentation] {
        [
            .csv: "CSV",
            .json: "JSON Backup"
        ]
    }
}

// MARK: - 1. Log Cup

struct LogCupIntent: AppIntent {
    static let title: LocalizedStringResource = "Log Cup"
    static let description = IntentDescription("Logs one of your configured NeerMinder cups in a single tap.")
    static let openAppWhenRun: Bool = false

    @Parameter(title: "Cup")
    var cup: CupPresetEntity

    static var parameterSummary: some ParameterSummary {
        Summary("Log \(\.$cup)")
    }

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let entry = appState.logCup(cupId: cup.id, source: .SHORTCUT)
            ?? appState.logDrink(volumeMl: cup.volumeMl, drinkTypeId: cup.drinkTypeId, source: .SHORTCUT)
        let pct = appState.snapshot.todaySummary.progressPercent
        let formatted = appState.formatVolume(entry.volumeMl)
        return .result(dialog: "Logged \(formatted) of \(entry.drinkName). You're now at \(pct)% of today's goal.")
    }
}

// MARK: - 2. Log Drink

struct LogDrinkIntent: AppIntent {
    static let title: LocalizedStringResource = "Log Drink"
    static let description = IntentDescription("Logs any drink type and amount into NeerMinder.")
    static let openAppWhenRun: Bool = false

    @Parameter(title: "Drink Type")
    var drinkType: DrinkTypeEntity?

    @Parameter(title: "Amount", default: 8.0)
    var amount: Double

    @Parameter(title: "Unit", default: .oz)
    var unit: ShortcutVolumeUnit

    static var parameterSummary: some ParameterSummary {
        Summary("Log \(\.$amount) \(\.$unit) of \(\.$drinkType)")
    }

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let drinkId = drinkType?.id ?? "water"
        let ml = unit.toMilliliters(max(0.1, amount))
        let entry = appState.logDrink(volumeMl: ml, drinkTypeId: drinkId, source: .SHORTCUT)
        let pct = appState.snapshot.todaySummary.progressPercent
        let formatted = appState.formatVolume(entry.volumeMl)
        return .result(dialog: "Logged \(formatted) of \(entry.drinkName). You're now at \(pct)% of today's goal.")
    }
}

// MARK: - 3. Log Drink with Natural Language

struct LogNaturalLanguageDrinkIntent: AppIntent {
    static let title: LocalizedStringResource = "Log Drink with Natural Language"
    static let description = IntentDescription("Speak or type any drink phrase with optional times like '2oz water at 3pm 5oz milk 2pm' or '16oz water rn'.")
    static let openAppWhenRun: Bool = false

    @Parameter(title: "What did you drink?")
    var phrase: String

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let parsed = appState.parseNaturalLanguage(phrase)
        guard !parsed.isEmpty else {
            return .result(dialog: "I couldn't recognize a drink in '\(phrase)'. Try something like '16oz water rn' or '12oz coffee at 9am'.")
        }
        let logged = appState.logParsedDrinks(parsed)
        let summary = logged.map { "\(appState.formatVolume($0.volumeMl)) \($0.drinkName)" }.joined(separator: ", ")
        let pct = appState.snapshot.todaySummary.progressPercent
        return .result(dialog: "Logged \(summary). You're at \(pct)% of your daily goal.")
    }
}

// MARK: - 4. Current Hydration

struct CurrentHydrationIntent: AppIntent {
    static let title: LocalizedStringResource = "Current Hydration"
    static let description = IntentDescription("Gets your current hydration intake and percentage for today.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let s = appState.snapshot.todaySummary
        let current = appState.formatVolume(s.totalEffectiveHydrationMl)
        let value = "\(current) (\(s.progressPercent)%)"
        return .result(value: value, dialog: "Your current hydration is \(current), which is \(s.progressPercent)% of your daily goal.")
    }
}

// MARK: - 5. Get Hydration Goal

struct GetHydrationGoalIntent: AppIntent {
    static let title: LocalizedStringResource = "Get Hydration Goal"
    static let description = IntentDescription("Returns today's daily hydration goal.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let goal = appState.formatVolume(appState.snapshot.todaySummary.goalMl)
        return .result(value: goal, dialog: "Your daily hydration goal is \(goal).")
    }
}

// MARK: - 6. Get Hydration Summary

struct GetHydrationSummaryIntent: AppIntent {
    static let title: LocalizedStringResource = "Get Hydration Summary"
    static let description = IntentDescription("Returns a complete summary of today's hydration intake, goal, remaining amount, and streak.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let s = appState.snapshot.todaySummary
        let current = appState.formatVolume(s.totalEffectiveHydrationMl)
        let goal = appState.formatVolume(s.goalMl)
        let remaining = appState.formatVolume(s.remainingMl)
        let streak = appState.snapshot.handbook.currentStreakDays
        let summary = "Today: \(current) / \(goal) (\(s.progressPercent)%) • Remaining: \(remaining) • Drinks: \(s.entryCount) • Streak: \(streak)d"
        return .result(value: summary, dialog: "\(summary)")
    }
}

// MARK: - 7. Show Remaining Hydration Goal

struct ShowRemainingHydrationGoalIntent: AppIntent {
    static let title: LocalizedStringResource = "Show remaining hydration goal"
    static let description = IntentDescription("Shows how much more water you need to reach today's hydration goal.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let s = appState.snapshot.todaySummary
        if s.goalMet {
            return .result(value: "0", dialog: "You've already reached 100% of your daily hydration goal!")
        }
        let remaining = appState.formatVolume(s.remainingMl)
        return .result(value: remaining, dialog: "You have \(remaining) remaining to reach today's goal.")
    }
}

// MARK: - 8. Last Logged Drink

struct LastLoggedDrinkIntent: AppIntent {
    static let title: LocalizedStringResource = "Last logged drink"
    static let description = IntentDescription("Shows your most recently logged drink and when you had it.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        guard let last = appState.kmpStore.lastLoggedEntry() else {
            return .result(value: "None", dialog: "You haven't logged any drinks yet.")
        }
        let vol = appState.formatVolume(last.volumeMl)
        let date = Date(timeIntervalSince1970: TimeInterval(last.timestampEpochMs) / 1000.0)
        let fmt = DateFormatter()
        fmt.timeStyle = .short
        let timeStr = fmt.string(from: date)
        let text = "\(vol) \(last.drinkName) at \(timeStr)"
        return .result(value: text, dialog: "Your last logged drink was \(vol) of \(last.drinkName) at \(timeStr).")
    }
}

// MARK: - 9. Today's Drink Breakdown

struct TodaysDrinkBreakdownIntent: AppIntent {
    static let title: LocalizedStringResource = "Today's Drink Breakdown"
    static let description = IntentDescription("Lists every drink type and total volume you've logged today.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<String> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let entries = appState.snapshot.todayEntries
        guard !entries.isEmpty else {
            return .result(value: "No drinks logged today", dialog: "You haven't logged any drinks today yet.")
        }
        var totalsByName: [String: Double] = [:]
        for entry in entries {
            totalsByName[entry.drinkName, default: 0.0] += entry.volumeMl
        }
        let sorted = totalsByName.sorted { $0.value > $1.value }
        let lines = sorted.map { "\($0.key): \(appState.formatVolume($0.value))" }
        let joined = lines.joined(separator: ", ")
        return .result(value: lines.joined(separator: "\n"), dialog: "Today's drink breakdown: \(joined).")
    }
}

// MARK: - 10. Open Screen

struct OpenScreenIntent: AppIntent {
    static let title: LocalizedStringResource = "Open Screen"
    static let description = IntentDescription("Opens a specific screen in NeerMinder.")
    static let openAppWhenRun: Bool = true

    @Parameter(title: "Screen", default: .today)
    var screen: NeerMinderScreenDestination

    static var parameterSummary: some ParameterSummary {
        Summary("Open \(\.$screen)")
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        NeerMinderDeepLinkRouter.shared.pendingScreen = screen
        return .result()
    }
}

// MARK: - 11. Export Data (CSV / JSON)

struct ExportDataIntent: AppIntent {
    static let title: LocalizedStringResource = "Export Data"
    static let description = IntentDescription("Exports your NeerMinder hydration history as CSV or JSON.")
    static let openAppWhenRun: Bool = false

    @Parameter(title: "Format", default: .csv)
    var format: ExportDataFormat

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<IntentFile> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let content: String
        let ext: String
        let utType: UTType
        switch format {
        case .csv:
            content = appState.kmpStore.exportCsv()
            ext = "csv"
            utType = .commaSeparatedText
        case .json:
            content = appState.kmpStore.exportBackupJson()
            ext = "json"
            utType = .json
        }
        let data = Data(content.utf8)
        let file = IntentFile(data: data, filename: "NeerMinder_Export.\(ext)", type: utType)
        return .result(value: file, dialog: "Exported your NeerMinder hydration data as \(ext.uppercased()).")
    }
}

// MARK: - 12. Export PDF Report

struct ExportPDFIntent: AppIntent {
    static let title: LocalizedStringResource = "Export PDF"
    static let description = IntentDescription("Generates a clean PDF hydration report of your recent intake and drink logs.")
    static let openAppWhenRun: Bool = false

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<IntentFile> & ProvidesDialog {
        let appState = NeerMinderAppState.shared
        appState.refresh()
        let snap = appState.snapshot
        let summary = snap.todaySummary

        let pageRect = CGRect(x: 0, y: 0, width: 612, height: 792)
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)
        let pdfData = renderer.pdfData { ctx in
            ctx.beginPage()
            let titleAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 24, weight: .bold),
                .foregroundColor: UIColor.systemBlue
            ]
            let subAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 13, weight: .medium),
                .foregroundColor: UIColor.secondaryLabel
            ]
            let sectionAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 16, weight: .semibold),
                .foregroundColor: UIColor.label
            ]
            let bodyAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 12, weight: .regular),
                .foregroundColor: UIColor.label
            ]

            var y: CGFloat = 44
            "NeerMinder Hydration Report".draw(at: CGPoint(x: 44, y: y), withAttributes: titleAttrs)
            y += 34

            let df = DateFormatter()
            df.dateStyle = .medium
            df.timeStyle = .short
            "Generated for \(snap.profile.displayName) • \(df.string(from: Date()))".draw(at: CGPoint(x: 44, y: y), withAttributes: subAttrs)
            y += 32

            "Today's Summary".draw(at: CGPoint(x: 44, y: y), withAttributes: sectionAttrs)
            y += 24

            let summaryLines = [
                "Total Effective Hydration: \(appState.formatVolume(summary.totalEffectiveHydrationMl)) (\(summary.progressPercent)%)",
                "Daily Goal: \(appState.formatVolume(summary.goalMl))",
                "Remaining: \(appState.formatVolume(summary.remainingMl))",
                "Current Streak: \(snap.handbook.currentStreakDays) days",
                "Drinks Logged Today: \(summary.entryCount)"
            ]
            for line in summaryLines {
                line.draw(at: CGPoint(x: 52, y: y), withAttributes: bodyAttrs)
                y += 18
            }

            y += 16
            "Recent Drink Logs".draw(at: CGPoint(x: 44, y: y), withAttributes: sectionAttrs)
            y += 24

            let tf = DateFormatter()
            tf.dateStyle = .short
            tf.timeStyle = .short
            for entry in appState.kmpStore.recentEntries(limit: 28) {
                if y > 740 { break }
                let date = Date(timeIntervalSince1970: TimeInterval(entry.timestampEpochMs) / 1000.0)
                let line = "\(tf.string(from: date))  —  \(entry.drinkName): \(appState.formatVolume(entry.volumeMl)) (eq \(appState.formatVolume(entry.effectiveHydrationMl)))"
                line.draw(at: CGPoint(x: 52, y: y), withAttributes: bodyAttrs)
                y += 18
            }
        }

        let file = IntentFile(data: pdfData, filename: "NeerMinder_Report.pdf", type: .pdf)
        return .result(value: file, dialog: "Created your NeerMinder PDF hydration report.")
    }
}

// MARK: - Featured Siri & Shortcuts Provider (Up to 10 Voice-Ready Shortcuts)

struct NeerMinderAppShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: LogCupIntent(),
            phrases: [
                "Log \(\.$cup) in \(.applicationName)",
                "Drink \(\.$cup) in \(.applicationName)"
            ],
            shortTitle: "Log Cup",
            systemImageName: "drop.fill"
        )
        AppShortcut(
            intent: LogDrinkIntent(),
            phrases: [
                "Log drink in \(.applicationName)",
                "Add water in \(.applicationName)"
            ],
            shortTitle: "Log Drink",
            systemImageName: "plus.circle.fill"
        )
        AppShortcut(
            intent: LogNaturalLanguageDrinkIntent(),
            phrases: [
                "Speak drinks in \(.applicationName)",
                "Voice log in \(.applicationName)"
            ],
            shortTitle: "Voice Log Drinks",
            systemImageName: "mic.fill"
        )
        AppShortcut(
            intent: CurrentHydrationIntent(),
            phrases: [
                "Current hydration in \(.applicationName)",
                "How hydrated am I in \(.applicationName)"
            ],
            shortTitle: "Current Hydration",
            systemImageName: "gauge.with.dots.needle.67percent"
        )
        AppShortcut(
            intent: ShowRemainingHydrationGoalIntent(),
            phrases: [
                "How much water do I have left in \(.applicationName)",
                "Remaining hydration goal in \(.applicationName)"
            ],
            shortTitle: "Remaining Goal",
            systemImageName: "chart.bar.fill"
        )
        AppShortcut(
            intent: LastLoggedDrinkIntent(),
            phrases: [
                "What was my last drink in \(.applicationName)",
                "Last logged drink in \(.applicationName)"
            ],
            shortTitle: "Last Logged Drink",
            systemImageName: "clock.arrow.circlepath"
        )
        AppShortcut(
            intent: TodaysDrinkBreakdownIntent(),
            phrases: [
                "Today's drink breakdown in \(.applicationName)",
                "What did I drink today in \(.applicationName)"
            ],
            shortTitle: "Today's Breakdown",
            systemImageName: "list.bullet.rectangle"
        )
        AppShortcut(
            intent: OpenScreenIntent(),
            phrases: [
                "Open \(\.$screen) in \(.applicationName)"
            ],
            shortTitle: "Open Screen",
            systemImageName: "arrow.up.forward.app"
        )
    }
}

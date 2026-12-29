import SwiftUI
import WidgetKit
import AppIntents
import ActivityKit
import NeerMinderShared

// MARK: - Interactive Widget Quick-Add Intent

struct WidgetQuickLogIntent: AppIntent {
    static let title: LocalizedStringResource = "Quick Log Drink"
    static let openAppWhenRun: Bool = false

    @Parameter(title: "Volume (ml)")
    var volumeMl: Double

    @Parameter(title: "Drink Type", default: "water")
    var drinkTypeId: String

    init() {
        self.volumeMl = 236.59
        self.drinkTypeId = "water"
    }

    init(volumeMl: Double, drinkTypeId: String = "water") {
        self.volumeMl = volumeMl
        self.drinkTypeId = drinkTypeId
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        let state = NeerMinderAppState.shared
        state.refresh()
        _ = state.logDrink(volumeMl: volumeMl, drinkTypeId: drinkTypeId, source: .WIDGET)
        return .result()
    }
}

// MARK: - Shared Timeline Entry & Provider

struct WidgetCupItem: Identifiable, Hashable {
    let id: String
    let label: String
    let volumeMl: Double
    let drinkTypeId: String
    let iconKey: String
    let colorHex: Int64
}

struct WidgetLogRow: Identifiable, Hashable {
    let id: String
    let drinkName: String
    let volumeFormatted: String
    let timeFormatted: String
    let iconKey: String
    let colorHex: Int64
    let percentOfGoal: Int
    let fractionOfGoal: Double
}

struct WidgetCaffeineLog: Identifiable, Hashable {
    let id: String
    let timeShort: String
    let drinkName: String
    let caffeineMg: Int
    let hourFraction: Double
}

struct HydrationWidgetEntry: TimelineEntry {
    let date: Date
    let progressRatio: Double
    let progressPercent: Int
    let intakeFormatted: String
    let remainingFormatted: String
    let goalFormatted: String
    let averageFormatted: String
    let weekTotalFormatted: String
    let averageDrinkSizeFormatted: String
    let mostLoggedDrinkName: String
    let goalsMetDaysCount: Int
    let goalAxisTop: String
    let goalAxisMid: String
    let streakDays: Int
    let entryCount: Int
    let weeklyBars: [(String, Double)]
    let hourlyBars: [Double]
    let cups: [WidgetCupItem]
    let todayLogs: [WidgetLogRow]
    let friends: [CachedWidgetFriend]
    let isSampleFriends: Bool
    let caffeineLimitMg: Int
    let caffeineConsumedMg: Int
    let caffeineLogs: [WidgetCaffeineLog]
    let characterId: String
    let homeDisplayStyle: model.HomeDisplayStyle
    let silhouetteVariant: model.SilhouetteVariant
    let accentColor: Color

    var caffeineRemainingMg: Int {
        max(0, caffeineLimitMg - caffeineConsumedMg)
    }

    var caffeinePercent: Int {
        guard caffeineLimitMg > 0 else { return 0 }
        return Int((Double(caffeineConsumedMg) / Double(caffeineLimitMg) * 100.0).rounded())
    }

    /// Clean numeric intake string without unit suffix (e.g. "44.9" or "250") for compact circular gauges.
    var intakeNumberOnly: String {
        let trimmed = intakeFormatted
            .replacingOccurrences(of: "uk oz", with: "", options: .caseInsensitive)
            .replacingOccurrences(of: "oz", with: "", options: .caseInsensitive)
            .replacingOccurrences(of: "ml", with: "", options: .caseInsensitive)
            .replacingOccurrences(of: "pt", with: "", options: .caseInsensitive)
            .replacingOccurrences(of: "l", with: "", options: .caseInsensitive)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "0" : trimmed
    }
}

struct HydrationTimelineProvider: TimelineProvider {
    private static let sampleCups: [WidgetCupItem] = [
        WidgetCupItem(id: "c1", label: "10oz", volumeMl: 295.74, drinkTypeId: "water", iconKey: "water_drop", colorHex: 0xFF2B8CEE),
        WidgetCupItem(id: "c2", label: "6oz", volumeMl: 177.44, drinkTypeId: "tea", iconKey: "tea_cup", colorHex: 0xFFE09F24),
        WidgetCupItem(id: "c3", label: "10oz", volumeMl: 295.74, drinkTypeId: "smoothie", iconKey: "blender_jar", colorHex: 0xFF52B755),
        WidgetCupItem(id: "c4", label: "16.9oz", volumeMl: 500.0, drinkTypeId: "water", iconKey: "sparkling_bottle", colorHex: 0xFF2B8CEE)
    ]

    private static let sampleLogs: [WidgetLogRow] = [
        WidgetLogRow(
            id: "l1",
            drinkName: "Water",
            volumeFormatted: "5.4oz",
            timeFormatted: "10:50 AM",
            iconKey: "water_drop",
            colorHex: 0xFF2B8CEE,
            percentOfGoal: 8,
            fractionOfGoal: 0.08
        )
    ]

    private static let sampleCaffeineLogs: [WidgetCaffeineLog] = [
        WidgetCaffeineLog(id: "cf1", timeShort: "8:47", drinkName: "Cold Brew", caffeineMg: 155, hourFraction: 0.36),
        WidgetCaffeineLog(id: "cf2", timeShort: "11:59", drinkName: "Green Tea", caffeineMg: 30, hourFraction: 0.50),
        WidgetCaffeineLog(id: "cf3", timeShort: "2:29", drinkName: "Coffee", caffeineMg: 95, hourFraction: 0.62)
    ]

    static let sampleFriends: [CachedWidgetFriend] = [
        CachedWidgetFriend(
            id: "sample_jordan", recordName: "", zoneName: "", zoneOwnerName: "",
            displayName: "Jordan", intakeMl: 709.76, goalMl: 2011.0, progressRatio: 0.35,
            characterId: "classic_woman", pokesSentToday: 1, lastPokeDayKey: "sample"
        ),
        CachedWidgetFriend(
            id: "sample_alex", recordName: "", zoneName: "", zoneOwnerName: "",
            displayName: "Alex", intakeMl: 1182.94, goalMl: 1892.0, progressRatio: 0.63,
            characterId: "classic_casual", pokesSentToday: 0, lastPokeDayKey: "sample"
        ),
        CachedWidgetFriend(
            id: "sample_sam", recordName: "", zoneName: "", zoneOwnerName: "",
            displayName: "Sam", intakeMl: 2129.29, goalMl: 2070.0, progressRatio: 1.03,
            characterId: "fit_girl", pokesSentToday: 0, lastPokeDayKey: "sample"
        )
    ]

    func placeholder(in context: Context) -> HydrationWidgetEntry {
        HydrationWidgetEntry(
            date: .now,
            progressRatio: 0.08,
            progressPercent: 8,
            intakeFormatted: "5.4oz",
            remainingFormatted: "59.6oz",
            goalFormatted: "65oz",
            averageFormatted: "32.1oz",
            weekTotalFormatted: "160.7oz",
            averageDrinkSizeFormatted: "9.3 oz",
            mostLoggedDrinkName: "Water",
            goalsMetDaysCount: 0,
            goalAxisTop: "65",
            goalAxisMid: "32",
            streakDays: 0,
            entryCount: 1,
            weeklyBars: [("S", 0.02), ("M", 0.65), ("T", 0.42), ("W", 0.04), ("T", 0.60), ("F", 0.70), ("S", 0.04)],
            hourlyBars: [0.0, 0.0, 0.0, 0.08],
            cups: Self.sampleCups,
            todayLogs: Self.sampleLogs,
            friends: Self.sampleFriends,
            isSampleFriends: true,
            caffeineLimitMg: 400,
            caffeineConsumedMg: 280,
            caffeineLogs: Self.sampleCaffeineLogs,
            characterId: "classic_casual",
            homeDisplayStyle: .SILHOUETTE,
            silhouetteVariant: .CLASSIC,
            accentColor: Color(red: 0.21, green: 0.54, blue: 0.96)
        )
    }

    func getSnapshot(in context: Context, completion: @escaping (HydrationWidgetEntry) -> Void) {
        completion(loadCurrentEntry())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<HydrationWidgetEntry>) -> Void) {
        let entry = loadCurrentEntry()
        let nextUpdate = Calendar.current.date(byAdding: .minute, value: 30, to: .now) ?? .now.addingTimeInterval(1800)
        completion(Timeline(entries: [entry], policy: .after(nextUpdate)))
    }

    private func loadCurrentEntry() -> HydrationWidgetEntry {
        // Load only profile + current/previous year shard to keep WidgetKit memory tiny even after 10+ years of logs.
        let kmp = NeerMinderFileStore.shared.createStore(onlyRecentYears: 2)
        let snap = kmp.currentSnapshot()
        let s = snap.todaySummary
        let calc = engine.HydrationCalculator.shared
        let units = snap.profile.unitSystem
        let twoDec = snap.profile.showTwoDecimals

        func compactVol(_ ml: Double) -> String {
            calc.formatVolume(volumeMl: ml, unitSystem: units, includeUnit: true, twoDecimals: twoDec)
                .replacingOccurrences(of: " oz", with: "oz")
                .replacingOccurrences(of: " ml", with: "ml")
        }

        let weekReport = kmp.buildHistoryReport(range: .WEEK, anchorDayKey: s.dayKey, filterDrinkTypeId: nil)
        let wBars: [(String, Double)] = weekReport.buckets.map { b in
            (String(b.label.prefix(1)), min(1.0, b.totalEffectiveMl / max(1.0, weekReport.goalMl)))
        }
        let dayReport = kmp.buildHistoryReport(range: .DAY, anchorDayKey: s.dayKey, filterDrinkTypeId: nil)
        var running = 0.0
        let hBars: [Double] = dayReport.buckets.map { b in
            running += b.totalEffectiveMl
            return min(1.0, running / max(1.0, dayReport.goalMl))
        }

        let cupsList: [WidgetCupItem] = snap.cups.prefix(4).map { cup in
            let drink = model.DefaultCatalog.shared.findDrink(id: cup.defaultDrinkTypeId, customDrinks: snap.allDrinks)
            return WidgetCupItem(
                id: cup.id,
                label: compactVol(cup.volumeMl),
                volumeMl: cup.volumeMl,
                drinkTypeId: drink.id,
                iconKey: drink.iconKey,
                colorHex: drink.colorHex
            )
        }

        let accent: Color = switch snap.profile.accentPalette {
        case .OCEAN: Color(red: 0.21, green: 0.54, blue: 0.96)
        case .LAGOON: Color(red: 0.04, green: 0.68, blue: 0.78)
        case .CORAL: Color(red: 0.95, green: 0.42, blue: 0.36)
        case .INDIGO: Color(red: 0.38, green: 0.40, blue: 0.95)
        case .EMERALD: Color(red: 0.10, green: 0.72, blue: 0.52)
        case .SUNSET: Color(red: 0.96, green: 0.56, blue: 0.16)
        @unknown default: Color(red: 0.21, green: 0.54, blue: 0.96)
        }

        let goalDisplayNum = calc.toDisplayVolume(volumeMl: s.goalMl, unitSystem: units)
        let axisTop = "\(Int(goalDisplayNum.rounded()))"
        let axisMid = "\(Int((goalDisplayNum * 0.5).rounded()))"

        let timeFmt = DateFormatter()
        timeFmt.dateFormat = "h:mm a"
        let shortTimeFmt = DateFormatter()
        shortTimeFmt.dateFormat = "h:mm"

        let todayRows: [WidgetLogRow] = snap.todayEntries
            .sorted { $0.timestampEpochMs > $1.timestampEpochMs }
            .prefix(5)
            .map { entry in
                let drink = model.DefaultCatalog.shared.findDrink(id: entry.drinkTypeId, customDrinks: snap.allDrinks)
                let date = Date(timeIntervalSince1970: TimeInterval(entry.timestampEpochMs) / 1000.0)
                let frac = min(1.0, max(0.0, entry.effectiveHydrationMl / max(1.0, s.goalMl)))
                return WidgetLogRow(
                    id: entry.id,
                    drinkName: entry.drinkName,
                    volumeFormatted: compactVol(entry.volumeMl),
                    timeFormatted: timeFmt.string(from: date),
                    iconKey: drink.iconKey,
                    colorHex: drink.colorHex,
                    percentOfGoal: Int((frac * 100.0).rounded()),
                    fractionOfGoal: frac
                )
            }

        let cal = Calendar.current
        var totalCaffeine = 0
        let cafLogs: [WidgetCaffeineLog] = snap.todayEntries
            .sorted { $0.timestampEpochMs < $1.timestampEpochMs }
            .compactMap { entry in
                let drink = model.DefaultCatalog.shared.findDrink(id: entry.drinkTypeId, customDrinks: snap.allDrinks)
                let mg = Int(((entry.volumeMl / 100.0) * drink.caffeineMgPer100Ml).rounded())
                guard mg > 0 else { return nil }
                totalCaffeine += mg
                let date = Date(timeIntervalSince1970: TimeInterval(entry.timestampEpochMs) / 1000.0)
                let comps = cal.dateComponents([.hour, .minute], from: date)
                let hrFrac = min(1.0, max(0.0, (Double(comps.hour ?? 9) + Double(comps.minute ?? 0) / 60.0) / 24.0))
                return WidgetCaffeineLog(
                    id: entry.id,
                    timeShort: shortTimeFmt.string(from: date),
                    drinkName: entry.drinkName,
                    caffeineMg: mg,
                    hourFraction: hrFrac
                )
            }

        let cachedFriends = NeerWidgetFriendsCache.load()
        let useSampleFriends = cachedFriends.isEmpty

        return HydrationWidgetEntry(
            date: .now,
            progressRatio: min(max(s.progressRatio, 0.0), 1.0),
            progressPercent: Int(s.progressPercent),
            intakeFormatted: compactVol(s.totalEffectiveHydrationMl),
            remainingFormatted: compactVol(s.remainingMl),
            goalFormatted: compactVol(s.goalMl),
            averageFormatted: compactVol(weekReport.dailyAverageMl),
            weekTotalFormatted: compactVol(weekReport.totalEffectiveMl),
            averageDrinkSizeFormatted: calc.formatVolume(volumeMl: weekReport.averageDrinkSizeMl, unitSystem: units, includeUnit: true, twoDecimals: twoDec),
            mostLoggedDrinkName: weekReport.mostLoggedDrinkName ?? "Water",
            goalsMetDaysCount: Int(weekReport.goalsMetCount),
            goalAxisTop: axisTop,
            goalAxisMid: axisMid,
            streakDays: Int(snap.handbook.currentStreakDays),
            entryCount: Int(s.entryCount),
            weeklyBars: wBars,
            hourlyBars: hBars,
            cups: cupsList.isEmpty ? Self.sampleCups : cupsList,
            todayLogs: todayRows,
            friends: useSampleFriends ? Self.sampleFriends : cachedFriends,
            isSampleFriends: useSampleFriends,
            caffeineLimitMg: 400,
            caffeineConsumedMg: totalCaffeine,
            caffeineLogs: cafLogs,
            characterId: snap.profile.selectedCharacterId,
            homeDisplayStyle: snap.profile.homeDisplayStyle,
            silhouetteVariant: snap.profile.silhouetteVariant,
            accentColor: accent
        )
    }
}

// MARK: - Shared Widget UI Pieces

struct WidgetQuickGridBadge: View {
    let color: Color

    var body: some View {
        ZStack {
            Circle()
                .fill(color.opacity(0.18))
                .frame(width: 26, height: 26)
            Image(systemName: "circle.grid.2x2")
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(color)
        }
    }
}

struct WidgetInteractiveCupTile: View {
    let cup: WidgetCupItem
    let size: CGFloat

    var body: some View {
        let tint = Color(argbHex: cup.colorHex)
        Button(intent: WidgetQuickLogIntent(volumeMl: cup.volumeMl, drinkTypeId: cup.drinkTypeId)) {
            VStack(spacing: 3) {
                OriginalDrinkIcon(iconKey: cup.iconKey, color: tint, size: size * 0.36)
                Text(cup.label)
                    .font(.system(size: size * 0.20, weight: .semibold, design: .rounded))
                    .foregroundStyle(tint)
                    .lineLimit(1)
                    .minimumScaleFactor(0.75)
            }
            .frame(width: size, height: size)
            .background(tint.opacity(0.13), in: RoundedRectangle(cornerRadius: size * 0.36, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: size * 0.36, style: .continuous)
                    .stroke(tint.opacity(0.75), lineWidth: 1.4)
            )
        }
        .buttonStyle(.plain)
    }
}

struct WidgetLinearProgressBar: View {
    let progress: Double
    let accentColor: Color
    var height: CGFloat = 8

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(accentColor.opacity(0.24))
                Capsule()
                    .fill(accentColor)
                    .frame(width: max(height, geo.size.width * min(1.0, max(0.0, progress))))
            }
        }
        .frame(height: height)
    }
}

// MARK: - 1. Hydration Progress (Ring + Drop Small, Big Ring + 4 Cups Large, Lock Screen) — Screenshots 4 & 10

struct HydrationProgressRingWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .accessoryCircular:
            // Clean full 360° circular ring + centered solid water droplet
            ZStack {
                Circle()
                    .stroke(.primary.opacity(0.28), lineWidth: 5.5)
                Circle()
                    .trim(from: 0, to: max(0.02, min(1.0, entry.progressRatio)))
                    .stroke(.primary, style: StrokeStyle(lineWidth: 5.5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .widgetAccentable()
                Image(systemName: "drop.fill")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(.primary)
                    .widgetAccentable()
            }
            .padding(3)
            .containerBackground(.clear, for: .widget)

        case .accessoryRectangular:
            // Clean Lock Screen rectangular progress bar
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 5) {
                    Image(systemName: "drop.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .widgetAccentable()
                    Text("\(entry.progressPercent)% • \(entry.intakeFormatted)")
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                Text("Remaining: \(entry.remainingFormatted)")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(.primary.opacity(0.22))
                        Capsule()
                            .fill(.primary)
                            .frame(width: max(7, geo.size.width * min(1.0, max(0.0, entry.progressRatio))))
                            .widgetAccentable()
                    }
                }
                .frame(height: 7)
                .padding(.top, 1)
            }
            .containerBackground(.clear, for: .widget)

        case .accessoryInline:
            Label("\(entry.intakeFormatted) • \(entry.progressPercent)%", systemImage: "drop.fill")
                .containerBackground(.clear, for: .widget)

        case .systemSmall:
            // Matches Screenshot 4: Ring + center drop + top-right 4-dot badge + bottom stats
            ZStack(alignment: .topTrailing) {
                VStack(spacing: 8) {
                    ZStack {
                        Circle()
                            .stroke(entry.accentColor.opacity(0.26), lineWidth: 11)
                        Circle()
                            .trim(from: 0, to: max(0.02, entry.progressRatio))
                            .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 11, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                        Image(systemName: "drop.fill")
                            .font(.system(size: 24, weight: .semibold))
                            .foregroundStyle(entry.accentColor)
                    }
                    .frame(width: 72, height: 72)
                    .padding(.top, 6)

                    Spacer(minLength: 2)

                    VStack(spacing: 2) {
                        Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                        Text("Remaining: \(entry.remainingFormatted)")
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                WidgetQuickGridBadge(color: entry.accentColor)
            }
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemLarge:
            // Matches Screenshot 10: Large centered progress ring (8% / 5.4oz / -59.6oz) + 4 interactive cups
            VStack(spacing: 18) {
                Spacer(minLength: 4)

                ZStack {
                    Circle()
                        .stroke(entry.accentColor.opacity(0.24), lineWidth: 18)
                    Circle()
                        .trim(from: 0, to: max(0.02, entry.progressRatio))
                        .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 18, lineCap: .round))
                        .rotationEffect(.degrees(-90))

                    VStack(spacing: 4) {
                        Text("\(entry.progressPercent)%")
                            .font(.system(size: 34, weight: .bold))
                            .foregroundStyle(.primary)
                        Text(entry.intakeFormatted)
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundStyle(.primary)
                        Text("-\(entry.remainingFormatted)")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(.secondary)
                    }
                }
                .frame(width: 196, height: 196)

                Spacer(minLength: 4)

                HStack(spacing: 10) {
                    ForEach(entry.cups.prefix(4)) { cup in
                        WidgetInteractiveCupTile(cup: cup, size: 60)
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            // Medium fallback: Ring + stats + quick cups
            HStack(spacing: 16) {
                ZStack {
                    Circle()
                        .stroke(entry.accentColor.opacity(0.24), lineWidth: 12)
                    Circle()
                        .trim(from: 0, to: max(0.02, entry.progressRatio))
                        .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                    VStack(spacing: 1) {
                        Image(systemName: "drop.fill")
                            .font(.caption)
                            .foregroundStyle(entry.accentColor)
                        Text("\(entry.progressPercent)%")
                            .font(.title3.weight(.bold))
                    }
                }
                .frame(width: 96, height: 96)

                VStack(alignment: .leading, spacing: 8) {
                    Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                        .font(.headline.weight(.bold))
                    Text("Remaining: \(entry.remainingFormatted)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    HStack(spacing: 8) {
                        ForEach(entry.cups.prefix(3)) { cup in
                            WidgetInteractiveCupTile(cup: cup, size: 50)
                        }
                    }
                }
                Spacer(minLength: 0)
            }
            .containerBackground(.fill.tertiary, for: .widget)
        }
    }
}

struct NeerMinderHydrationWidget: Widget {
    let kind: String = "NeerMinderHydrationWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            HydrationProgressRingWidgetView(entry: entry)
        }
        .configurationDisplayName("Hydration Progress")
        .description("View current hydration progress")
        .supportedFamilies([
            .systemSmall,
            .systemMedium,
            .systemLarge,
            .accessoryCircular,
            .accessoryRectangular,
            .accessoryInline
        ])
    }
}

// MARK: - 2. Current Hydration (Character Small, Weekly Chart Medium, Character + 2x2 Cups Large) — Screenshots 5, 6, 7

struct CurrentHydrationWidgetView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    let entry: HydrationWidgetEntry

    private var characterOutline: Color {
        colorScheme == .dark ? Color.white.opacity(0.75) : Color(red: 0.22, green: 0.29, blue: 0.38).opacity(0.85)
    }

    private var characterBacking: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.05)
    }

    var body: some View {
        switch family {
        case .systemSmall:
            // Matches Screenshot 5: Full-height Character filled cleanly from the shoes up + top-right 4-dot badge
            ZStack(alignment: .topTrailing) {
                StaticCharacterFillView(
                    progress: entry.progressRatio,
                    characterId: entry.characterId,
                    style: entry.homeDisplayStyle,
                    silhouette: entry.silhouetteVariant,
                    fillColor: entry.accentColor,
                    outlineColor: characterOutline,
                    backingColor: characterBacking
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(.vertical, 2)

                WidgetQuickGridBadge(color: entry.accentColor)
            }
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemMedium:
            // Matches Screenshot 6: Left (Drop + Today + Average) | Right (Goal line + 7-day S M T W T F S bars + badge)
            ZStack(alignment: .topTrailing) {
                HStack(spacing: 14) {
                    VStack(alignment: .leading, spacing: 2) {
                        Image(systemName: "drop.fill")
                            .font(.system(size: 24))
                            .foregroundStyle(entry.accentColor)
                            .padding(.bottom, 6)

                        Text("Today")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(.secondary)
                        Text(entry.intakeFormatted)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)

                        Spacer(minLength: 4)

                        Text("Average")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(.secondary)
                        Text(entry.averageFormatted)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)
                    }
                    .frame(width: 92, alignment: .leading)

                    VStack(spacing: 6) {
                        // Blue goal line across top of weekly chart
                        Capsule()
                            .fill(entry.accentColor)
                            .frame(height: 2.5)
                            .padding(.trailing, 32)
                            .padding(.top, 10)

                        GeometryReader { geo in
                            HStack(alignment: .bottom, spacing: 8) {
                                ForEach(Array(entry.weeklyBars.prefix(7).enumerated()), id: \.offset) { _, bar in
                                    let barH = max(7, geo.size.height * min(1.0, max(0.0, bar.1)))
                                    Capsule()
                                        .fill(bar.1 >= 0.99 ? entry.accentColor : Color.primary.opacity(0.22))
                                        .frame(maxWidth: .infinity)
                                        .frame(height: barH)
                                }
                            }
                            .frame(maxHeight: .infinity, alignment: .bottom)
                        }

                        HStack(spacing: 8) {
                            ForEach(Array(entry.weeklyBars.prefix(7).enumerated()), id: \.offset) { _, bar in
                                Text(bar.0)
                                    .font(.system(size: 9, weight: .semibold))
                                    .foregroundStyle(.secondary)
                                    .frame(maxWidth: .infinity)
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                WidgetQuickGridBadge(color: entry.accentColor)
            }
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemLarge:
            // Matches Screenshot 7: Left tall character + Right stats & 2x2 interactive cups!
            HStack(spacing: 14) {
                StaticCharacterFillView(
                    progress: entry.progressRatio,
                    characterId: entry.characterId,
                    style: entry.homeDisplayStyle,
                    silhouette: entry.silhouetteVariant,
                    fillColor: entry.accentColor,
                    outlineColor: characterOutline,
                    backingColor: characterBacking
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(.vertical, 6)

                VStack(spacing: 12) {
                    Spacer(minLength: 4)

                    Text("Current Hydration")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.center)

                    VStack(spacing: 3) {
                        Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                            .font(.system(size: 17, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                        Text("Remaining: \(entry.remainingFormatted)")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                    }

                    Spacer(minLength: 4)

                    let cups = entry.cups
                    VStack(spacing: 10) {
                        HStack(spacing: 10) {
                            if cups.indices.contains(0) { WidgetInteractiveCupTile(cup: cups[0], size: 64) }
                            if cups.indices.contains(1) { WidgetInteractiveCupTile(cup: cups[1], size: 64) }
                        }
                        HStack(spacing: 10) {
                            if cups.indices.contains(2) { WidgetInteractiveCupTile(cup: cups[2], size: 64) }
                            if cups.indices.contains(3) { WidgetInteractiveCupTile(cup: cups[3], size: 64) }
                        }
                    }

                    Spacer(minLength: 4)
                }
                .frame(maxWidth: .infinity)
            }
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            EmptyView()
        }
    }
}

struct NeerMinderCurrentHydrationWidget: Widget {
    let kind: String = "NeerMinderCurrentHydrationWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            CurrentHydrationWidgetView(entry: entry)
        }
        .configurationDisplayName("Current Hydration")
        .description("View your hydration progress")
        .supportedFamilies([
            .systemSmall,
            .systemMedium,
            .systemLarge
        ])
    }
}

// MARK: - 3. Current Hydration Tall Character + Progress Bar + 4 Cups (Large) — Screenshot 8

struct CurrentHydrationTallCharacterWidgetView: View {
    @Environment(\.colorScheme) private var colorScheme
    let entry: HydrationWidgetEntry

    private var characterOutline: Color {
        colorScheme == .dark ? Color.white.opacity(0.75) : Color(red: 0.22, green: 0.29, blue: 0.38).opacity(0.85)
    }

    private var characterBacking: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.05)
    }

    var body: some View {
        VStack(spacing: 10) {
            StaticCharacterFillView(
                progress: entry.progressRatio,
                characterId: entry.characterId,
                style: entry.homeDisplayStyle,
                silhouette: entry.silhouetteVariant,
                fillColor: entry.accentColor,
                outlineColor: characterOutline,
                backingColor: characterBacking
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            HStack(alignment: .firstTextBaseline) {
                Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundStyle(.primary)
                Spacer()
                Text("Remaining: \(entry.remainingFormatted)")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(.secondary)
            }

            WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 7)

            HStack(spacing: 10) {
                ForEach(entry.cups.prefix(4)) { cup in
                    WidgetInteractiveCupTile(cup: cup, size: 54)
                }
                Spacer(minLength: 0)
            }
            .padding(.top, 2)
        }
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct NeerMinderTallCharacterWidget: Widget {
    let kind: String = "NeerMinderTallCharacterWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            CurrentHydrationTallCharacterWidgetView(entry: entry)
        }
        .configurationDisplayName("Current Hydration (Full)")
        .description("View your hydration progress with quick-log cups")
        .supportedFamilies([.systemLarge])
    }
}

// MARK: - 4. Hydration Progress Bar Card (Small) — Screenshot 9

struct HydrationProgressBarWidgetView: View {
    let entry: HydrationWidgetEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top) {
                Image(systemName: "drop.fill")
                    .font(.system(size: 28))
                    .foregroundStyle(entry.accentColor)
                Spacer()
                WidgetQuickGridBadge(color: entry.accentColor)
            }

            Spacer(minLength: 8)

            Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(.primary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)

            Text("Remaining: \(entry.remainingFormatted)")
                .font(.system(size: 12, weight: .medium))
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
                .padding(.top, 2)

            Spacer(minLength: 10)

            WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct NeerMinderProgressBarWidget: Widget {
    let kind: String = "NeerMinderProgressBarWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            HydrationProgressBarWidgetView(entry: entry)
        }
        .configurationDisplayName("Hydration Progress Bar")
        .description("View current hydration progress")
        .supportedFamilies([.systemSmall])
    }
}

// MARK: - 5. Lock Screen Character / Water Level Widget

struct WaterLevelLockWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                GeometryReader { geo in
                    ZStack(alignment: .bottom) {
                        NeerDropMascotShape()
                            .stroke(.primary.opacity(0.55), lineWidth: 1.5)
                        Rectangle()
                            .fill(.primary.opacity(0.85))
                            .frame(height: geo.size.height * entry.progressRatio)
                            .clipShape(NeerDropMascotShape())
                    }
                }
                .padding(11)
                Text("\(entry.progressPercent)")
                    .font(.system(size: 11, weight: .heavy, design: .rounded))
            }
            .containerBackground(.clear, for: .widget)

        default:
            HStack(spacing: 10) {
                StaticCharacterFillView(
                    progress: entry.progressRatio,
                    characterId: entry.characterId,
                    style: entry.homeDisplayStyle,
                    silhouette: entry.silhouetteVariant,
                    fillColor: .primary,
                    outlineColor: .primary.opacity(0.65),
                    backingColor: .clear
                )
                .frame(width: 28, height: 48)

                VStack(alignment: .leading, spacing: 2) {
                    Text("\(entry.progressPercent)% Hydrated")
                        .font(.caption.weight(.bold))
                    Text("\(entry.intakeFormatted) of \(entry.goalFormatted)")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    Text("\(entry.remainingFormatted) left")
                        .font(.caption2.weight(.semibold))
                }
                Spacer(minLength: 0)
            }
            .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWaterLevelWidget: Widget {
    let kind: String = "NeerMinderWaterLevelWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            WaterLevelLockWidgetView(entry: entry)
        }
        .configurationDisplayName("Character Lock Screen")
        .description("See your character fill up live on your Lock Screen.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular])
    }
}

// MARK: - 6. Log Cup Widget (Small 2x2, Medium Character + 4 Cups, Large Bar + Cups, Lock Circular) — Screenshots 4, 5, 6

struct QuickAddCupsWidgetView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    let entry: HydrationWidgetEntry

    private var characterOutline: Color {
        colorScheme == .dark ? Color.white.opacity(0.75) : Color(red: 0.22, green: 0.29, blue: 0.38).opacity(0.85)
    }

    private var characterBacking: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.05)
    }

    var body: some View {
        switch family {
        case .accessoryCircular:
            let firstCup = entry.cups.first
            Button(intent: WidgetQuickLogIntent(volumeMl: firstCup?.volumeMl ?? 236.59, drinkTypeId: firstCup?.drinkTypeId ?? "water")) {
                ZStack {
                    AccessoryWidgetBackground()
                    VStack(spacing: 1) {
                        Image(systemName: "drop.fill")
                            .font(.caption)
                        Text("+\(firstCup?.label ?? "8oz")")
                            .font(.system(size: 10, weight: .bold, design: .rounded))
                    }
                }
            }
            .buttonStyle(.plain)
            .containerBackground(.clear, for: .widget)

        case .systemSmall:
            // Matches Screenshot 6: Pure 2x2 grid of 4 interactive cup buttons!
            let cups = entry.cups
            VStack(spacing: 8) {
                HStack(spacing: 8) {
                    if cups.indices.contains(0) { WidgetInteractiveCupTile(cup: cups[0], size: 62) }
                    if cups.indices.contains(1) { WidgetInteractiveCupTile(cup: cups[1], size: 62) }
                }
                HStack(spacing: 8) {
                    if cups.indices.contains(2) { WidgetInteractiveCupTile(cup: cups[2], size: 62) }
                    if cups.indices.contains(3) { WidgetInteractiveCupTile(cup: cups[3], size: 62) }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemMedium:
            // Matches Screenshot 5: Left mini filled character + stats below | Right row of 4 interactive cups!
            HStack(spacing: 12) {
                VStack(spacing: 6) {
                    StaticCharacterFillView(
                        progress: entry.progressRatio,
                        characterId: entry.characterId,
                        style: entry.homeDisplayStyle,
                        silhouette: entry.silhouetteVariant,
                        fillColor: entry.accentColor,
                        outlineColor: characterOutline,
                        backingColor: characterBacking
                    )
                    .frame(width: 44, height: 92)

                    Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                }
                .frame(width: 64)

                HStack(spacing: 8) {
                    ForEach(entry.cups.prefix(4)) { cup in
                        WidgetInteractiveCupTile(cup: cup, size: 54)
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            // Matches Screenshot 4: Large stats header + progress bar + large interactive cups!
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .firstTextBaseline) {
                    Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(.primary)
                    Spacer()
                    Text("Remaining: \(entry.remainingFormatted)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.secondary)
                }

                WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 8)

                HStack(spacing: 10) {
                    ForEach(entry.cups.prefix(4)) { cup in
                        WidgetInteractiveCupTile(cup: cup, size: 68)
                    }
                }
                .padding(.top, 4)

                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .containerBackground(.fill.tertiary, for: .widget)
        }
    }
}

struct NeerMinderQuickAddWidget: Widget {
    let kind: String = "NeerMinderQuickAddWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            QuickAddCupsWidgetView(entry: entry)
        }
        .configurationDisplayName("Log Cup")
        .description("Log your cups")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryCircular])
    }
}

// MARK: - 7. Remaining & Streak + Weekly/Hourly Lock Screen Widgets

struct RemainingStreakWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                VStack(spacing: 1) {
                    Text(entry.remainingFormatted)
                        .font(.system(size: 13, weight: .bold, design: .rounded))
                        .minimumScaleFactor(0.7)
                    Text("left")
                        .font(.system(size: 9, weight: .medium))
                        .foregroundStyle(.secondary)
                }
            }
            .containerBackground(.clear, for: .widget)

        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Label("\(entry.streakDays)d Streak", systemImage: "flame.fill")
                        .font(.caption.weight(.bold))
                    Spacer()
                    Text("\(entry.entryCount) drinks")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                ProgressView(value: entry.progressRatio)
                Text("Remaining: \(entry.remainingFormatted)")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .containerBackground(.clear, for: .widget)

        default:
            Label("\(entry.remainingFormatted) left • \(entry.streakDays)d", systemImage: "drop.fill")
                .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderRemainingStreakWidget: Widget {
    let kind: String = "NeerMinderRemainingStreakWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            RemainingStreakWidgetView(entry: entry)
        }
        .configurationDisplayName("Remaining & Streak")
        .description("Glance at how much water is left today and your current hydration streak.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

struct WeeklyGraphLockWidgetView: View {
    let entry: HydrationWidgetEntry

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: "drop.fill")
                .font(.caption)
                .padding(.top, 2)

            VStack(spacing: 3) {
                GeometryReader { geo in
                    ZStack(alignment: .top) {
                        Path { p in
                            p.move(to: CGPoint(x: 0, y: 2))
                            p.addLine(to: CGPoint(x: geo.size.width, y: 2))
                        }
                        .stroke(style: StrokeStyle(lineWidth: 1, dash: [2, 2]))
                        .opacity(0.6)

                        HStack(alignment: .bottom, spacing: 5) {
                            ForEach(Array(entry.weeklyBars.enumerated()), id: \.offset) { _, bar in
                                Capsule()
                                    .fill(.primary.opacity(bar.1 > 0.05 ? 0.9 : 0.22))
                                    .frame(maxWidth: .infinity)
                                    .frame(height: max(3, (geo.size.height - 6) * bar.1))
                            }
                        }
                        .frame(maxHeight: .infinity, alignment: .bottom)
                    }
                }
                HStack(spacing: 5) {
                    ForEach(Array(entry.weeklyBars.enumerated()), id: \.offset) { _, bar in
                        Text(bar.0)
                            .font(.system(size: 8, weight: .semibold))
                            .frame(maxWidth: .infinity)
                    }
                }
            }
        }
        .containerBackground(.clear, for: .widget)
    }
}

struct NeerMinderWeeklyGraphWidget: Widget {
    let kind: String = "NeerMinderWeeklyGraphWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            WeeklyGraphLockWidgetView(entry: entry)
        }
        .configurationDisplayName("Weekly Hydration Graph")
        .description("View your 7-day hydration bars against your goal line on your Lock Screen.")
        .supportedFamilies([.accessoryRectangular])
    }
}

struct TodayGraphLockWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Label("Today • \(entry.progressPercent)%", systemImage: "drop.fill")
                        .font(.caption2.weight(.bold))
                    Spacer()
                    Text(entry.intakeFormatted)
                        .font(.caption2.weight(.semibold))
                }

                GeometryReader { geo in
                    ZStack(alignment: .bottomLeading) {
                        Path { p in
                            p.move(to: CGPoint(x: 0, y: 2))
                            p.addLine(to: CGPoint(x: geo.size.width, y: 2))
                        }
                        .stroke(style: StrokeStyle(lineWidth: 1, dash: [2, 2]))
                        .opacity(0.5)

                        let pts = entry.hourlyBars.isEmpty ? [0.0, entry.progressRatio] : entry.hourlyBars
                        Path { p in
                            for (idx, val) in pts.enumerated() {
                                let x = pts.count > 1 ? geo.size.width * (Double(idx) / Double(pts.count - 1)) : 0
                                let y = geo.size.height * (1.0 - min(1.0, max(0.0, val)))
                                if idx == 0 { p.move(to: CGPoint(x: x, y: y)) } else { p.addLine(to: CGPoint(x: x, y: y)) }
                            }
                        }
                        .stroke(.primary, style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                    }
                }

                HStack {
                    Text("8 AM")
                    Spacer()
                    Text("2 PM")
                    Spacer()
                    Text("7 PM")
                }
                .font(.system(size: 8))
                .foregroundStyle(.secondary)
            }
            .containerBackground(.clear, for: .widget)

        default:
            // Matches Screenshots 7 & 8: Centered bold "5.4oz • 8%" + dotted blue goal line + 8 AM / 7 PM vertical markers + blue curve!
            VStack(spacing: 8) {
                Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                    .font(.system(size: family == .systemSmall ? 16 : 18, weight: .bold))
                    .foregroundStyle(.primary)

                GeometryReader { geo in
                    let w = geo.size.width
                    let h = geo.size.height
                    let xStart = w * 0.30
                    let xEnd = w * 0.78

                    ZStack(alignment: .topLeading) {
                        // Dotted blue horizontal goal line
                        Path { p in
                            p.move(to: CGPoint(x: 0, y: 2))
                            p.addLine(to: CGPoint(x: w, y: 2))
                        }
                        .stroke(entry.accentColor.opacity(0.75), style: StrokeStyle(lineWidth: 1.5, dash: [2.2, 3.2]))

                        // Vertical subtle dashed markers at 8 AM & 7 PM
                        Path { p in
                            p.move(to: CGPoint(x: xStart, y: 4))
                            p.addLine(to: CGPoint(x: xStart, y: h))
                            p.move(to: CGPoint(x: xEnd, y: 4))
                            p.addLine(to: CGPoint(x: xEnd, y: h))
                        }
                        .stroke(Color.primary.opacity(0.18), style: StrokeStyle(lineWidth: 1, dash: [2, 2.5]))

                        // Cumulative progress curve up to current time of day
                        let pts = entry.hourlyBars.isEmpty ? [0.0, 0.0, entry.progressRatio] : entry.hourlyBars
                        let nowFrac: CGFloat = {
                            let hr = Calendar.current.component(.hour, from: entry.date)
                            return min(0.95, max(0.36, CGFloat(hr) / 24.0))
                        }()
                        Path { p in
                            for (idx, val) in pts.enumerated() {
                                let frac = pts.count > 1 ? CGFloat(idx) / CGFloat(pts.count - 1) : 1.0
                                let x = frac * w * nowFrac
                                let y = max(4, h - 3 - (h - 8) * CGFloat(min(1.0, max(0.0, val))))
                                if idx == 0 { p.move(to: CGPoint(x: x, y: y)) }
                                else { p.addLine(to: CGPoint(x: x, y: y)) }
                            }
                        }
                        .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
                    }
                }

                HStack {
                    Spacer().frame(width: family == .systemSmall ? 26 : 64)
                    Text("8 AM")
                    Spacer()
                    Text("7 PM")
                    Spacer().frame(width: family == .systemSmall ? 12 : 44)
                }
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(.primary.opacity(0.85))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)
        }
    }
}

struct NeerMinderTodayGraphWidget: Widget {
    let kind: String = "NeerMinderTodayGraphWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            TodayGraphLockWidgetView(entry: entry)
        }
        .configurationDisplayName("Today's graph progress")
        .description("View your progress against goal in graph")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular])
    }
}

// MARK: - 7B. Open-Arc Lock Screen Gauges (Percent & Intake)

private struct LockOpenDropGauge: View {
    let progress: Double
    let centerText: String

    var body: some View {
        let arcSpan: Double = 260.0 / 360.0
        ZStack {
            Circle()
                .trim(from: 0, to: arcSpan)
                .stroke(.primary.opacity(0.28), style: StrokeStyle(lineWidth: 4.5, lineCap: .round))
                .rotationEffect(.degrees(140))

            Circle()
                .trim(from: 0, to: max(0.02, arcSpan * min(1.0, max(0.0, progress))))
                .stroke(.primary, style: StrokeStyle(lineWidth: 4.5, lineCap: .round))
                .rotationEffect(.degrees(140))
                .widgetAccentable()

            Text(centerText)
                .font(.system(size: 14, weight: .bold, design: .rounded))
                .minimumScaleFactor(0.65)
                .lineLimit(1)
                .offset(y: -1)

            VStack {
                Spacer()
                Image(systemName: "drop.fill")
                    .font(.system(size: 9))
                    .foregroundStyle(.primary)
                    .widgetAccentable()
            }
        }
        .padding(3)
    }
}

struct NeerMinderLockPercentGaugeWidget: Widget {
    let kind: String = "NeerMinderLockPercentGaugeWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            LockOpenDropGauge(
                progress: entry.progressRatio,
                centerText: "\(entry.progressPercent)%"
            )
            .containerBackground(.clear, for: .widget)
        }
        .configurationDisplayName("Percent Gauge")
        .description("Clean open-arc hydration percentage gauge for your Lock Screen.")
        .supportedFamilies([.accessoryCircular])
    }
}

struct NeerMinderLockIntakeGaugeWidget: Widget {
    let kind: String = "NeerMinderLockIntakeGaugeWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            LockOpenDropGauge(
                progress: entry.progressRatio,
                centerText: entry.intakeNumberOnly
            )
            .containerBackground(.clear, for: .widget)
        }
        .configurationDisplayName("Intake Gauge")
        .description("Clean open-arc intake volume gauge for your Lock Screen.")
        .supportedFamilies([.accessoryCircular])
    }
}

// MARK: - 8. Control Center Quick-Log Control Widget (iOS 26+)

struct QuickAddWaterControlWidget: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "llc.vibin.neerminder.control.quickadd") {
            ControlWidgetButton(action: WidgetQuickLogIntent(volumeMl: 236.59)) {
                Label("Log 8oz Water", systemImage: "drop.fill")
            }
        }
        .displayName("Quick Log Water")
        .description("Instantly log a glass of water in NeerMinder from Control Center.")
    }
}

// MARK: - 9. Live Activity & Dynamic Island

struct HydrationActivityAttributes: ActivityAttributes {
    public struct ContentState: Codable, Hashable {
        var progressPercent: Int
        var intakeFormatted: String
        var remainingFormatted: String
    }

    var goalFormatted: String
}

struct NeerMinderLiveActivityWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: HydrationActivityAttributes.self) { context in
            HStack {
                Image(systemName: "drop.fill")
                    .font(.title2)
                    .foregroundStyle(.blue)
                VStack(alignment: .leading) {
                    Text("NeerMinder • \(context.state.progressPercent)%")
                        .font(.headline)
                    Text("\(context.state.intakeFormatted) / \(context.attributes.goalFormatted)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Text("\(context.state.remainingFormatted) left")
                    .font(.subheadline.weight(.semibold))
            }
            .padding()
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Label("\(context.state.progressPercent)%", systemImage: "drop.fill")
                        .foregroundStyle(.blue)
                        .font(.headline)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(context.state.intakeFormatted)
                        .font(.headline)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Text("Remaining: \(context.state.remainingFormatted) of \(context.attributes.goalFormatted)")
                        .font(.caption)
                }
            } compactLeading: {
                Image(systemName: "drop.fill")
                    .foregroundStyle(.blue)
            } compactTrailing: {
                Text("\(context.state.progressPercent)%")
                    .font(.caption2.weight(.bold))
            } minimal: {
                Image(systemName: "drop.fill")
                    .foregroundStyle(.blue)
            }
        }
    }
}

// MARK: - Widget Bundle (Groups 10+ Widgets Cleanly)

struct NeerMinderLockWidgetsBundle: WidgetBundle {
    var body: some Widget {
        NeerMinderLockPercentGaugeWidget()
        NeerMinderLockIntakeGaugeWidget()
        NeerMinderWaterLevelWidget()
        NeerMinderRemainingStreakWidget()
        NeerMinderWeeklyGraphWidget()
        NeerMinderTodayGraphWidget()
        QuickAddWaterControlWidget()
        NeerMinderLiveActivityWidget()
    }
}

struct NeerMinderCoreWidgetsBundle: WidgetBundle {
    var body: some Widget {
        NeerMinderHydrationWidget()
        NeerMinderCurrentHydrationWidget()
        NeerMinderTallCharacterWidget()
        NeerMinderProgressBarWidget()
        NeerMinderHydrationStatusWidget()
        NeerMinderFriendsWidget()
    }
}

struct NeerMinderLogsAndCaffeineBundle: WidgetBundle {
    var body: some Widget {
        NeerMinderStreakCountWidget()
        NeerMinderTodaysLogsWidget()
        NeerMinderCaffeineRemainingWidget()
        NeerMinderCaffeineConsumedWidget()
        NeerMinderQuickAddWidget()
    }
}

@main
struct NeerMinderWidgetsBundle: WidgetBundle {
    var body: some Widget {
        NeerMinderCoreWidgetsBundle().body
        NeerMinderLogsAndCaffeineBundle().body
        NeerMinderLockWidgetsBundle().body
    }
}

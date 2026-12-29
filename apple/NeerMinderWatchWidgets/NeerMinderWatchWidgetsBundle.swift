import SwiftUI
import WidgetKit
import NeerMinderShared

struct WatchHydrationEntry: TimelineEntry {
    let date: Date
    let progressRatio: Double
    let progressPercent: Int
    let intakeFormatted: String
    let intakeNumberOnly: String
    let intakeUpperUnit: String
    let remainingFormatted: String
    let goalFormatted: String
    let streakDays: Int
    let entryCount: Int
    let characterId: String
    let accentColor: Color
}

struct WatchHydrationProvider: TimelineProvider {
    func placeholder(in context: Context) -> WatchHydrationEntry {
        WatchHydrationEntry(
            date: .now,
            progressRatio: 0.70,
            progressPercent: 70,
            intakeFormatted: "44.9oz",
            intakeNumberOnly: "44.9",
            intakeUpperUnit: "44.9 OZ",
            remainingFormatted: "19.1oz",
            goalFormatted: "64oz",
            streakDays: 4,
            entryCount: 5,
            characterId: "classic_casual",
            accentColor: Color(red: 0.24, green: 0.58, blue: 0.98)
        )
    }

    func getSnapshot(in context: Context, completion: @escaping (WatchHydrationEntry) -> Void) {
        completion(loadEntry())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<WatchHydrationEntry>) -> Void) {
        let entry = loadEntry()
        let next = Calendar.current.date(byAdding: .minute, value: 30, to: .now) ?? .now.addingTimeInterval(1800)
        completion(Timeline(entries: [entry], policy: .after(next)))
    }

    private func loadEntry() -> WatchHydrationEntry {
        // Load only profile + current/previous year shard to keep watchOS complication RAM tiny.
        let kmp = NeerMinderFileStore.shared.createStore(onlyRecentYears: 2)
        let snap = kmp.currentSnapshot()
        let s = snap.todaySummary
        let calc = engine.HydrationCalculator.shared
        let units = snap.profile.unitSystem
        let twoDec = snap.profile.showTwoDecimals

        let intakeRaw = calc.formatVolume(volumeMl: s.totalEffectiveHydrationMl, unitSystem: units, includeUnit: true, twoDecimals: twoDec)
        let intakeCompact = intakeRaw.replacingOccurrences(of: " oz", with: "oz").replacingOccurrences(of: " ml", with: "ml")
        let intakeNum = calc.formatVolume(volumeMl: s.totalEffectiveHydrationMl, unitSystem: units, includeUnit: false, twoDecimals: twoDec)
        let remCompact = calc.formatVolume(volumeMl: s.remainingMl, unitSystem: units, includeUnit: true, twoDecimals: twoDec)
            .replacingOccurrences(of: " oz", with: "oz").replacingOccurrences(of: " ml", with: "ml")
        let goalCompact = calc.formatVolume(volumeMl: s.goalMl, unitSystem: units, includeUnit: true, twoDecimals: twoDec)
            .replacingOccurrences(of: " oz", with: "oz").replacingOccurrences(of: " ml", with: "ml")

        return WatchHydrationEntry(
            date: .now,
            progressRatio: min(max(s.progressRatio, 0.0), 1.0),
            progressPercent: Int(s.progressPercent),
            intakeFormatted: intakeCompact,
            intakeNumberOnly: intakeNum,
            intakeUpperUnit: intakeRaw.uppercased(),
            remainingFormatted: remCompact,
            goalFormatted: goalCompact,
            streakDays: Int(snap.handbook.currentStreakDays),
            entryCount: Int(s.entryCount),
            characterId: snap.profile.selectedCharacterId,
            accentColor: NeerMinderAppState.color(for: snap.profile.accentPalette)
        )
    }
}

// MARK: - Shared Open-Arc Gauge View (Matches Screenshots 9 & 10!)

private struct WatchOpenDropGauge: View {
    let progress: Double
    let centerText: String
    let accentColor: Color

    var body: some View {
        let arcSpan: Double = 260.0 / 360.0
        ZStack {
            Circle()
                .trim(from: 0, to: arcSpan)
                .stroke(accentColor.opacity(0.28), style: StrokeStyle(lineWidth: 4.5, lineCap: .round))
                .rotationEffect(.degrees(140))

            Circle()
                .trim(from: 0, to: max(0.02, arcSpan * min(1.0, max(0.0, progress))))
                .stroke(accentColor, style: StrokeStyle(lineWidth: 4.5, lineCap: .round))
                .rotationEffect(.degrees(140))
                .widgetAccentable()

            Text(centerText)
                .font(.system(size: 13, weight: .bold, design: .rounded))
                .minimumScaleFactor(0.65)
                .lineLimit(1)
                .offset(y: -1)

            VStack {
                Spacer()
                Image(systemName: "drop.fill")
                    .font(.system(size: 9))
                    .foregroundStyle(accentColor)
                    .widgetAccentable()
            }
        }
        .padding(2)
    }
}

// MARK: - 1. Hydration Progress Complication (Modular Large Bar + Circular Drop Ring + Corner %) — Screenshots 9 & 10

struct WatchComplicationView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WatchHydrationEntry

    var body: some View {
        switch family {
        case .accessoryCircular:
            // Clean full 360° circular ring + bold centered water droplet
            ZStack {
                Circle()
                    .stroke(entry.accentColor.opacity(0.28), lineWidth: 5.5)
                Circle()
                    .trim(from: 0, to: max(0.02, min(1.0, entry.progressRatio)))
                    .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 5.5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .widgetAccentable()
                Image(systemName: "drop.fill")
                    .font(.system(size: 19, weight: .semibold))
                    .foregroundStyle(entry.accentColor)
                    .widgetAccentable()
            }
            .padding(3)
            .containerBackground(.clear, for: .widget)

        case .accessoryCorner:
            // Matches Screenshot 10 top-right: Bold "70%" with curved blue gauge!
            Text("\(entry.progressPercent)%")
                .font(.system(.headline, design: .rounded).bold())
                .widgetLabel {
                    Gauge(value: entry.progressRatio) {
                        Text("Neer")
                    }
                    .tint(entry.accentColor)
                }
                .containerBackground(.clear, for: .widget)

        case .accessoryRectangular:
            // Matches Screenshot 9 middle: Drop + "70% • 44.9oz" + "Remaining: 19.1oz" + thick blue bar!
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 5) {
                    Image(systemName: "drop.fill")
                        .font(.system(size: 14))
                        .foregroundStyle(entry.accentColor)
                    Text("\(entry.progressPercent)% • \(entry.intakeFormatted)")
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                }
                Text("Remaining: \(entry.remainingFormatted)")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(entry.accentColor.opacity(0.26))
                        Capsule()
                            .fill(entry.accentColor)
                            .frame(width: max(8, geo.size.width * min(1.0, max(0.0, entry.progressRatio))))
                    }
                }
                .frame(height: 8)
                .padding(.top, 2)
            }
            .containerBackground(.clear, for: .widget)

        default:
            Label("\(entry.intakeFormatted) • \(entry.progressPercent)%", systemImage: "drop.fill")
                .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWatchComplication: Widget {
    let kind: String = "NeerMinderWatchComplication"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: WatchHydrationProvider()) { entry in
            WatchComplicationView(entry: entry)
        }
        .configurationDisplayName("Hydration Progress")
        .description("Ring, Modular bar, and Corner percentage complications.")
        .supportedFamilies([
            .accessoryCircular,
            .accessoryCorner,
            .accessoryRectangular,
            .accessoryInline
        ])
    }
}

// MARK: - 2. Intake Gauge Complication (Open Gauge "44.9" + Drop & Corner "44.9 OZ") — Screenshots 9 & 10

struct WatchIntakeGaugeComplicationView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WatchHydrationEntry

    var body: some View {
        switch family {
        case .accessoryCorner:
            // Matches Screenshot 10 bottom-right: Blue water drop + curved "44.9 OZ"
            Image(systemName: "drop.fill")
                .font(.title3)
                .foregroundStyle(entry.accentColor)
                .widgetLabel {
                    Text(entry.intakeUpperUnit)
                }
                .containerBackground(.clear, for: .widget)

        default:
            // Matches Screenshot 9 bottom-left & Screenshot 10 left: Open gauge arc with "44.9" + drop
            WatchOpenDropGauge(
                progress: entry.progressRatio,
                centerText: entry.intakeNumberOnly,
                accentColor: entry.accentColor
            )
            .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWatchIntakeGaugeComplication: Widget {
    let kind: String = "NeerMinderWatchIntakeGaugeComplication"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: WatchHydrationProvider()) { entry in
            WatchIntakeGaugeComplicationView(entry: entry)
        }
        .configurationDisplayName("Intake Gauge")
        .description("Open arc gauge showing today's intake volume and water drop.")
        .supportedFamilies([.accessoryCircular, .accessoryCorner])
    }
}

// MARK: - 3. Percent Gauge Complication (Open Gauge "70" + Drop & Corner Drop + 70% Gauge) — Screenshots 9 & 10

struct WatchPercentGaugeComplicationView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WatchHydrationEntry

    var body: some View {
        switch family {
        case .accessoryCorner:
            // Matches Screenshot 10 bottom-left: Blue water drop + curved 70% gauge!
            Image(systemName: "drop.fill")
                .font(.title3)
                .foregroundStyle(entry.accentColor)
                .widgetLabel {
                    Gauge(value: entry.progressRatio) {
                        Text("\(entry.progressPercent)%")
                    }
                    .tint(entry.accentColor)
                }
                .containerBackground(.clear, for: .widget)

        default:
            // Matches Screenshot 9 bottom-middle: Open gauge arc with "70" + drop
            WatchOpenDropGauge(
                progress: entry.progressRatio,
                centerText: "\(entry.progressPercent)",
                accentColor: entry.accentColor
            )
            .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWatchPercentGaugeComplication: Widget {
    let kind: String = "NeerMinderWatchPercentGaugeComplication"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: WatchHydrationProvider()) { entry in
            WatchPercentGaugeComplicationView(entry: entry)
        }
        .configurationDisplayName("Percent Gauge")
        .description("Open arc gauge showing today's hydration percentage.")
        .supportedFamilies([.accessoryCircular, .accessoryCorner])
    }
}

// MARK: - 4. Drop + Volume Badge Complication (Circular Disc & Corner "44.9 OZ / NEERMINDER") — Screenshots 9 & 10

struct WatchDropBadgeComplicationView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WatchHydrationEntry

    var body: some View {
        switch family {
        case .accessoryCorner:
            // Matches Screenshot 10 top-left: Curved "44.9 OZ" / "NEERMINDER"
            Text(entry.intakeNumberOnly)
                .font(.system(.headline, design: .rounded).bold())
                .widgetLabel {
                    Text("NEERMINDER • \(entry.intakeUpperUnit)")
                }
                .containerBackground(.clear, for: .widget)

        default:
            // Matches Screenshot 9 bottom-right & Screenshot 10 bottom: Dark circular badge with drop + "44.9"!
            ZStack {
                AccessoryWidgetBackground()
                VStack(spacing: 1) {
                    Image(systemName: "drop.fill")
                        .font(.system(size: 13))
                        .foregroundStyle(entry.accentColor)
                    Text(entry.intakeNumberOnly)
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .minimumScaleFactor(0.7)
                        .lineLimit(1)
                }
            }
            .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWatchDropBadgeComplication: Widget {
    let kind: String = "NeerMinderWatchDropBadgeComplication"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: WatchHydrationProvider()) { entry in
            WatchDropBadgeComplicationView(entry: entry)
        }
        .configurationDisplayName("Hydration Badge")
        .description("Compact water drop and intake badge for any watch face.")
        .supportedFamilies([.accessoryCircular, .accessoryCorner])
    }
}

// MARK: - 5. Character & Water Level Complication

struct WatchVesselComplicationView: View {
    @Environment(\.widgetFamily) private var family
    let entry: WatchHydrationEntry

    var body: some View {
        switch family {
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                GeometryReader { geo in
                    ZStack(alignment: .bottom) {
                        NeerDropMascotShape()
                            .stroke(entry.accentColor.opacity(0.6), lineWidth: 1.4)
                        Rectangle()
                            .fill(entry.accentColor.gradient)
                            .frame(height: geo.size.height * entry.progressRatio)
                            .clipShape(NeerDropMascotShape())
                    }
                }
                .padding(8)
                Text("\(entry.progressPercent)")
                    .font(.system(size: 10, weight: .heavy, design: .rounded))
            }
            .containerBackground(.clear, for: .widget)

        default:
            HStack(spacing: 8) {
                StaticCharacterFillView(
                    progress: entry.progressRatio,
                    characterId: entry.characterId,
                    style: .SILHOUETTE,
                    silhouette: .CLASSIC,
                    fillColor: entry.accentColor,
                    outlineColor: .white.opacity(0.82),
                    backingColor: .white.opacity(0.08)
                )
                .frame(width: 24, height: 46)

                VStack(alignment: .leading, spacing: 2) {
                    Text("\(entry.progressPercent)% • \(entry.intakeFormatted)")
                        .font(.caption.bold())
                    Text("Remaining: \(entry.remainingFormatted)")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
            }
            .containerBackground(.clear, for: .widget)
        }
    }
}

struct NeerMinderWatchVesselComplication: Widget {
    let kind: String = "NeerMinderWatchVesselComplication"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: WatchHydrationProvider()) { entry in
            WatchVesselComplicationView(entry: entry)
        }
        .configurationDisplayName("Water Level & Character")
        .description("Watch your droplet or character fill up on your watch face.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular])
    }
}

@main
struct NeerMinderWatchWidgetsBundle: WidgetBundle {
    var body: some Widget {
        NeerMinderWatchComplication()
        NeerMinderWatchIntakeGaugeComplication()
        NeerMinderWatchPercentGaugeComplication()
        NeerMinderWatchDropBadgeComplication()
        NeerMinderWatchVesselComplication()
    }
}

import SwiftUI
import WidgetKit
import AppIntents
import NeerMinderShared

// MARK: - 1. Hydration Status (Small Water Fill, Medium Bar + 4 Cups, Large Weekly Analytics) — Screenshots 1, 2, 3

struct HydrationStatusWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .systemSmall:
            // Matches Screenshot 1: Full-card rising blue water fill with pill label riding on top of water line
            GeometryReader { geo in
                let clamped = min(max(entry.progressRatio, 0.0), 1.0)
                let fillH = max(14.0, geo.size.height * clamped)
                ZStack(alignment: .bottom) {
                    Color.clear

                    VStack(spacing: 0) {
                        Spacer(minLength: 0)

                        Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(entry.accentColor, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                            .padding(.bottom, -4)

                        Rectangle()
                            .fill(entry.accentColor)
                            .frame(height: fillH)
                    }
                }
            }
            .containerBackground(for: .widget) {
                LinearGradient(
                    colors: [Color(.systemBackground).opacity(0.08), Color.black.opacity(0.28)],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }

        case .systemMedium:
            // Matches Screenshot 2: Stats header + horizontal blue progress bar + 4 interactive cups
            VStack(spacing: 12) {
                HStack(alignment: .firstTextBaseline) {
                    Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(.primary)
                    Spacer()
                    Text("Remaining: \(entry.remainingFormatted)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.secondary)
                }

                WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 8)

                HStack(spacing: 10) {
                    ForEach(entry.cups.prefix(4)) { cup in
                        WidgetInteractiveCupTile(cup: cup, size: 58)
                    }
                    Spacer(minLength: 0)
                }
                .padding(.top, 2)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemLarge:
            // Matches Screenshot 3: Today header + Y-axis Weekly Bar Chart + 2x2 Analytics Stat Tiles
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text("Today")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(.secondary)
                    Text(entry.intakeFormatted)
                        .font(.system(size: 19, weight: .bold))
                        .foregroundStyle(.primary)
                    Spacer()
                }

                // Weekly Bar Chart with Y-axis (65 / 32 / 0) and blue goal line
                HStack(alignment: .top, spacing: 10) {
                    VStack(alignment: .leading) {
                        Text(entry.goalAxisTop)
                        Spacer()
                        Text(entry.goalAxisMid)
                        Spacer()
                        Text("0")
                    }
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(.secondary)
                    .padding(.bottom, 16)

                    VStack(spacing: 6) {
                        Capsule()
                            .fill(entry.accentColor)
                            .frame(height: 2.5)
                            .padding(.top, 6)

                        GeometryReader { geo in
                            HStack(alignment: .bottom, spacing: 12) {
                                ForEach(Array(entry.weeklyBars.prefix(7).enumerated()), id: \.offset) { _, bar in
                                    let h = max(5, geo.size.height * min(1.0, max(0.0, bar.1)))
                                    Capsule()
                                        .fill(bar.1 >= 0.99 ? entry.accentColor : Color.primary.opacity(0.20))
                                        .frame(maxWidth: .infinity)
                                        .frame(height: h)
                                }
                            }
                            .frame(maxHeight: .infinity, alignment: .bottom)
                        }

                        HStack(spacing: 12) {
                            ForEach(Array(entry.weeklyBars.prefix(7).enumerated()), id: \.offset) { _, bar in
                                Text(bar.0)
                                    .font(.system(size: 10, weight: .semibold))
                                    .foregroundStyle(.secondary)
                                    .frame(maxWidth: .infinity)
                            }
                        }
                    }
                }
                .frame(maxHeight: .infinity)

                // 2x2 Analytics Cards
                VStack(spacing: 10) {
                    HStack(spacing: 10) {
                        analyticsStatTile(title: "Total", value: entry.weekTotalFormatted, icon: "chart.pie.fill")
                        analyticsStatTile(title: "Average Size", value: entry.averageDrinkSizeFormatted, icon: "waterbottle.fill")
                    }
                    HStack(spacing: 10) {
                        analyticsStatTile(title: "Most Logged", value: entry.mostLoggedDrinkName, icon: "calendar")
                        analyticsStatTile(
                            title: "Goal Achieved",
                            value: "\(entry.goalsMetDaysCount) \(entry.goalsMetDaysCount == 1 ? "Day" : "Days")",
                            icon: "rosette"
                        )
                    }
                }
            }
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            EmptyView()
        }
    }

    private func analyticsStatTile(title: String, value: String, icon: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(title)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(1)
                Spacer(minLength: 4)
                Image(systemName: icon)
                    .font(.system(size: 13))
                    .foregroundStyle(entry.accentColor.opacity(0.85))
            }
            Text(value)
                .font(.system(size: 17, weight: .bold))
                .foregroundStyle(entry.accentColor)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(entry.accentColor.opacity(0.08), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .stroke(entry.accentColor.opacity(0.24), lineWidth: 1)
        )
    }
}

struct NeerMinderHydrationStatusWidget: Widget {
    let kind: String = "NeerMinderHydrationStatusWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            HydrationStatusWidgetView(entry: entry)
        }
        .configurationDisplayName("Hydration Status")
        .description("Current Hydration Progress/Warning")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

// MARK: - 2. Streak Count (Small — Big Streak Number + Dual-Blue Ocean Wave) — Screenshot 4

private struct StreakWaveShape: Shape {
    let phase: Double
    let amplitude: CGFloat

    func path(in rect: CGRect) -> Path {
        var path = Path()
        let baseY = rect.height * 0.36
        path.move(to: CGPoint(x: 0, y: rect.height))
        let steps = 40
        for i in 0...steps {
            let frac = Double(i) / Double(steps)
            let x = frac * rect.width
            let y = baseY + sin(frac * .pi * 2.2 + phase) * amplitude
            path.addLine(to: CGPoint(x: x, y: y))
        }
        path.addLine(to: CGPoint(x: rect.width, y: rect.height))
        path.closeSubpath()
        return path
    }
}

struct StreakCountWidgetView: View {
    let entry: HydrationWidgetEntry

    var body: some View {
        ZStack(alignment: .bottom) {
            // Layered dual-blue wave across bottom
            ZStack(alignment: .bottom) {
                StreakWaveShape(phase: 1.9, amplitude: 6)
                    .fill(entry.accentColor.opacity(0.50))
                    .frame(height: 44)
                StreakWaveShape(phase: 0.4, amplitude: 5)
                    .fill(entry.accentColor)
                    .frame(height: 36)
            }

            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .top) {
                    Text("\(entry.streakDays)")
                        .font(.system(size: 40, weight: .bold, design: .rounded))
                        .foregroundStyle(entry.accentColor)
                    Spacer()
                    Image(systemName: "drop.fill")
                        .font(.system(size: 20))
                        .foregroundStyle(entry.accentColor)
                        .padding(.top, 4)
                }

                Spacer(minLength: 4)

                Text("Current Streak")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(.secondary)
                    .padding(.bottom, 34)
            }
            .padding(16)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct NeerMinderStreakCountWidget: Widget {
    let kind: String = "NeerMinderStreakCountWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            StreakCountWidgetView(entry: entry)
        }
        .configurationDisplayName("Streak Count")
        .description("View your hydration streak count")
        .supportedFamilies([.systemSmall])
        .contentMarginsDisabled()
    }
}

// MARK: - 3. Today's Logs (Large — Progress + 4 Cups + Live Drink Log Rows) — Screenshots 5 & 6

struct TodaysLogsWidgetView: View {
    let entry: HydrationWidgetEntry

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // Top progress header + horizontal bar
            VStack(spacing: 8) {
                HStack(alignment: .firstTextBaseline) {
                    Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                        .font(.system(size: 19, weight: .bold))
                        .foregroundStyle(.primary)
                    Spacer()
                    Text("Remaining: \(entry.remainingFormatted)")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.secondary)
                }
                WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 8)
            }

            // 4 Interactive Cups
            HStack(spacing: 10) {
                ForEach(entry.cups.prefix(4)) { cup in
                    WidgetInteractiveCupTile(cup: cup, size: 58)
                }
                Spacer(minLength: 0)
            }

            // Today's Logs List
            Text("Today's Logs")
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(.secondary)
                .padding(.top, 2)

            if entry.todayLogs.isEmpty {
                VStack(spacing: 4) {
                    Spacer(minLength: 10)
                    Text("No drinks logged yet today")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)
                    Text("Tap any cup above to log instantly")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                    Spacer(minLength: 10)
                }
                .frame(maxWidth: .infinity)
            } else {
                VStack(spacing: 10) {
                    ForEach(entry.todayLogs.prefix(3)) { log in
                        let tint = Color(argbHex: log.colorHex)
                        HStack(spacing: 10) {
                            ZStack {
                                Circle()
                                    .fill(tint.opacity(0.18))
                                    .frame(width: 34, height: 34)
                                OriginalDrinkIcon(iconKey: log.iconKey, color: tint, size: 17)
                            }

                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(log.drinkName) - \(log.volumeFormatted)")
                                    .font(.system(size: 14, weight: .semibold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                Text("\(log.timeFormatted) NeerMinder")
                                    .font(.system(size: 11, weight: .medium))
                                    .foregroundStyle(.secondary)
                                    .lineLimit(1)
                            }

                            Spacer(minLength: 4)

                            HStack(spacing: 6) {
                                Text("\(log.percentOfGoal)%")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundStyle(.secondary)
                                ZStack {
                                    Circle()
                                        .stroke(tint.opacity(0.24), lineWidth: 2.5)
                                    Circle()
                                        .trim(from: 0, to: max(0.05, log.fractionOfGoal))
                                        .stroke(tint, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                                        .rotationEffect(.degrees(-90))
                                }
                                .frame(width: 18, height: 18)
                            }
                        }
                    }
                }
            }

            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(.fill.tertiary, for: .widget)
    }
}

struct NeerMinderTodaysLogsWidget: Widget {
    let kind: String = "NeerMinderTodaysLogsWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            TodaysLogsWidgetView(entry: entry)
        }
        .configurationDisplayName("Today's Logs")
        .description("Progress, cups and today's drink logs")
        .supportedFamilies([.systemLarge])
    }
}

// MARK: - 4. Caffeine Remaining (Small Segmented Bar, Medium Curve Graph) — Screenshots 7 & 8

private let caffeineAmber = Color(red: 0.88, green: 0.65, blue: 0.42)
private let caffeineAmberDeep = Color(red: 0.72, green: 0.48, blue: 0.28)

struct CaffeineRemainingWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .systemSmall:
            // Matches Screenshot 7: CAFFEINE 70% / 120 mg left today / segmented amber bar / 280 of 400 mg
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 5) {
                    Image(systemName: "cup.and.saucer.fill")
                        .font(.system(size: 12))
                        .foregroundStyle(caffeineAmber)
                    Text("CAFFEINE")
                        .font(.system(size: 11, weight: .semibold))
                        .tracking(0.8)
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text("\(min(100, entry.caffeinePercent))%")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.secondary)
                }

                Spacer(minLength: 2)

                Text("\(entry.caffeineRemainingMg)")
                    .font(.system(size: 38, weight: .bold, design: .rounded))
                    .foregroundStyle(.primary)
                    .minimumScaleFactor(0.75)

                Text("mg left today")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(.secondary)

                // Segmented caffeine capsule bar
                GeometryReader { geo in
                    let limit = Double(max(1, entry.caffeineLimitMg))
                    let usedRatio = min(1.0, Double(entry.caffeineConsumedMg) / limit)
                    let segs = entry.caffeineLogs
                    HStack(spacing: 3) {
                        if !segs.isEmpty {
                            ForEach(segs.prefix(4)) { log in
                                let w = max(6, (geo.size.width - CGFloat(segs.prefix(4).count) * 3) * min(1.0, Double(log.caffeineMg) / limit))
                                Capsule()
                                    .fill(caffeineAmber)
                                    .frame(width: w, height: 7)
                            }
                        } else if usedRatio > 0 {
                            Capsule()
                                .fill(caffeineAmber)
                                .frame(width: max(8, geo.size.width * usedRatio), height: 7)
                        }
                        Capsule()
                            .fill(Color.primary.opacity(0.16))
                            .frame(maxWidth: .infinity)
                            .frame(height: 7)
                    }
                }
                .frame(height: 7)
                .padding(.top, 2)

                Text("\(entry.caffeineConsumedMg) of \(entry.caffeineLimitMg) mg")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemMedium:
            // Matches Screenshot 8: Left Remaining stats + Right 400mg dashed limit + amber cumulative curve!
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 5) {
                        Image(systemName: "cup.and.saucer.fill")
                            .font(.system(size: 12))
                            .foregroundStyle(caffeineAmber)
                        Text("CAFFEINE")
                            .font(.system(size: 11, weight: .semibold))
                            .tracking(0.8)
                            .foregroundStyle(.secondary)
                    }

                    Spacer(minLength: 4)

                    Text("\(entry.caffeineRemainingMg)")
                        .font(.system(size: 38, weight: .bold, design: .rounded))
                        .foregroundStyle(.primary)
                        .minimumScaleFactor(0.75)

                    Text("mg left today")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(.secondary)

                    Spacer(minLength: 4)

                    Text("\(entry.caffeineConsumedMg) of \(entry.caffeineLimitMg) mg")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(.secondary)
                }
                .frame(width: 112, alignment: .leading)

                VStack(alignment: .leading, spacing: 4) {
                    Text("\(entry.caffeineLimitMg) mg limit")
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(.secondary)

                    GeometryReader { geo in
                        let w = geo.size.width
                        let h = geo.size.height
                        let limit = Double(max(1, entry.caffeineLimitMg))

                        // Build cumulative points
                        let pts: [(CGFloat, CGFloat)] = {
                            var out: [(CGFloat, CGFloat)] = [(0, h)]
                            var running = 0.0
                            for log in entry.caffeineLogs {
                                running += Double(log.caffeineMg)
                                let x = CGFloat(min(0.92, max(0.08, log.hourFraction))) * w
                                let y = h * CGFloat(1.0 - min(1.0, running / limit))
                                out.append((x, y))
                            }
                            if out.count == 1 {
                                out.append((w * 0.85, h))
                            } else if let last = out.last {
                                out.append((min(w, last.0 + w * 0.14), last.1))
                            }
                            return out
                        }()

                        ZStack(alignment: .topLeading) {
                            // Dashed limit line across top
                            Path { p in
                                p.move(to: CGPoint(x: 0, y: 2))
                                p.addLine(to: CGPoint(x: w, y: 2))
                            }
                            .stroke(Color.primary.opacity(0.28), style: StrokeStyle(lineWidth: 1, dash: [2.5, 2.5]))

                            // Shaded amber area under curve
                            Path { p in
                                p.move(to: CGPoint(x: pts[0].0, y: h))
                                for pt in pts {
                                    p.addLine(to: CGPoint(x: pt.0, y: pt.1))
                                }
                                if let last = pts.last {
                                    p.addLine(to: CGPoint(x: last.0, y: h))
                                }
                                p.closeSubpath()
                            }
                            .fill(
                                LinearGradient(
                                    colors: [caffeineAmber.opacity(0.32), caffeineAmber.opacity(0.02)],
                                    startPoint: .top,
                                    endPoint: .bottom
                                )
                            )

                            // Amber line
                            Path { p in
                                for (idx, pt) in pts.enumerated() {
                                    if idx == 0 { p.move(to: CGPoint(x: pt.0, y: pt.1)) }
                                    else { p.addLine(to: CGPoint(x: pt.0, y: pt.1)) }
                                }
                            }
                            .stroke(caffeineAmber, style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))

                            // Dot markers at drink timestamps
                            ForEach(Array(pts.dropFirst().enumerated()), id: \.offset) { _, pt in
                                Circle()
                                    .fill(caffeineAmber)
                                    .frame(width: 5.5, height: 5.5)
                                    .position(x: pt.0, y: pt.1)
                            }
                        }
                    }

                    HStack {
                        Text("1 AM")
                        Spacer()
                        Text("7 AM")
                        Spacer()
                        Text("1 PM")
                    }
                    .font(.system(size: 10, weight: .medium))
                    .foregroundStyle(.secondary)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            EmptyView()
        }
    }
}

struct NeerMinderCaffeineRemainingWidget: Widget {
    let kind: String = "NeerMinderCaffeineRemainingWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            CaffeineRemainingWidgetView(entry: entry)
        }
        .configurationDisplayName("Caffeine Remaining")
        .description("How much caffeine you have left today")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

// MARK: - 5. Caffeine Consumed (Small Open Gauge Arc, Medium Gauge + Today List) — Screenshots 9 & 10

private struct CaffeineOpenGaugeView: View {
    let consumedMg: Int
    let limitMg: Int
    let size: CGFloat

    var body: some View {
        let ratio = min(1.0, max(0.0, Double(consumedMg) / Double(max(1, limitMg))))
        // Open 260-degree arc (from 140° to 400°, leaving a crisp opening at bottom for coffee icon!)
        let arcSpan: Double = 260.0 / 360.0

        ZStack {
            Circle()
                .trim(from: 0, to: arcSpan)
                .stroke(Color.primary.opacity(0.18), style: StrokeStyle(lineWidth: size * 0.085, lineCap: .round))
                .rotationEffect(.degrees(140))

            Circle()
                .trim(from: 0, to: max(0.015, arcSpan * ratio))
                .stroke(
                    LinearGradient(colors: [caffeineAmber, caffeineAmberDeep], startPoint: .leading, endPoint: .trailing),
                    style: StrokeStyle(lineWidth: size * 0.085, lineCap: .round)
                )
                .rotationEffect(.degrees(140))

            VStack(spacing: 1) {
                Text("\(consumedMg)")
                    .font(.system(size: size * 0.28, weight: .bold, design: .rounded))
                    .foregroundStyle(.primary)
                Text("of \(limitMg) mg")
                    .font(.system(size: size * 0.11, weight: .medium))
                    .foregroundStyle(.secondary)
            }
            .offset(y: -size * 0.03)

            VStack {
                Spacer()
                Image(systemName: "cup.and.saucer.fill")
                    .font(.system(size: size * 0.13))
                    .foregroundStyle(caffeineAmber)
            }
            .padding(.bottom, size * 0.01)
        }
        .frame(width: size, height: size)
    }
}

struct CaffeineConsumedWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: HydrationWidgetEntry

    var body: some View {
        switch family {
        case .systemSmall:
            // Matches Screenshot 9: Centered 260° amber gauge arc with 280 / of 400 mg + coffee icon
            CaffeineOpenGaugeView(consumedMg: entry.caffeineConsumedMg, limitMg: entry.caffeineLimitMg, size: 122)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .containerBackground(.fill.tertiary, for: .widget)

        case .systemMedium:
            // Matches Screenshot 10: Left 260° amber gauge + Right TODAY caffeinated drinks breakdown!
            HStack(spacing: 16) {
                CaffeineOpenGaugeView(consumedMg: entry.caffeineConsumedMg, limitMg: entry.caffeineLimitMg, size: 118)

                VStack(alignment: .leading, spacing: 8) {
                    HStack(spacing: 5) {
                        Image(systemName: "cup.and.saucer.fill")
                            .font(.system(size: 11))
                            .foregroundStyle(caffeineAmber)
                        Text("TODAY")
                            .font(.system(size: 11, weight: .semibold))
                            .tracking(0.8)
                            .foregroundStyle(.secondary)
                    }

                    if entry.caffeineLogs.isEmpty {
                        Text("No caffeine logged yet")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .padding(.top, 6)
                    } else {
                        VStack(spacing: 7) {
                            ForEach(entry.caffeineLogs.prefix(4)) { item in
                                HStack(spacing: 8) {
                                    Text(item.timeShort)
                                        .font(.system(size: 12, weight: .medium))
                                        .monospacedDigit()
                                        .foregroundStyle(.secondary)
                                        .frame(width: 34, alignment: .leading)
                                    Text(item.drinkName)
                                        .font(.system(size: 13, weight: .semibold))
                                        .foregroundStyle(.primary)
                                        .lineLimit(1)
                                    Spacer(minLength: 4)
                                    Text("\(item.caffeineMg)")
                                        .font(.system(size: 13, weight: .semibold))
                                        .monospacedDigit()
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                    }

                    Spacer(minLength: 0)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 6)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            EmptyView()
        }
    }
}

struct NeerMinderCaffeineConsumedWidget: Widget {
    let kind: String = "NeerMinderCaffeineConsumedWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            CaffeineConsumedWidgetView(entry: entry)
        }
        .configurationDisplayName("Caffeine Consumed")
        .description("Today's caffeine against your daily limit")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

// MARK: - 6. Friends CloudKit Widget (iOS-Only — Small, Medium, Large with Live Poke & Cheer!) — Screenshots 1, 2, 3

struct WidgetFriendReactionIntent: AppIntent {
    static let title: LocalizedStringResource = "Poke or Cheer Friend"
    static let openAppWhenRun: Bool = false

    @Parameter(title: "Friend ID")
    var friendId: String

    @Parameter(title: "Reaction Kind", default: "nudge")
    var kind: String

    init() {
        self.friendId = ""
        self.kind = "nudge"
    }

    init(friendId: String, kind: String) {
        self.friendId = friendId
        self.kind = kind
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        var cached = NeerWidgetFriendsCache.load()
        guard let idx = cached.firstIndex(where: { $0.id == friendId }) else {
            return .result()
        }

        // Record daily poke counter immediately for instant visual widget feedback
        if kind == "nudge" {
            let fmt = DateFormatter()
            fmt.dateFormat = "yyyy-MM-dd"
            let todayKey = fmt.string(from: Date())
            let prev = cached[idx].lastPokeDayKey == todayKey ? cached[idx].pokesSentToday : 0
            cached[idx].pokesSentToday = min(3, prev + 1)
            cached[idx].lastPokeDayKey = todayKey
            NeerWidgetFriendsCache.save(cached)
        }

        // Queue reaction in App Group so the main app's entitled CloudKit container delivers it cleanly
        var pending: [PendingWidgetReaction] = {
            guard let data = NeerMinderAppGroup.defaults.data(forKey: NeerMinderAppGroup.pendingReactionsKey),
                  let decoded = try? JSONDecoder().decode([PendingWidgetReaction].self, from: data) else {
                return []
            }
            return decoded
        }()
        pending.append(
            PendingWidgetReaction(
                friendId: friendId,
                kind: kind,
                createdAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000.0)
            )
        )
        if let data = try? JSONEncoder().encode(pending) {
            NeerMinderAppGroup.defaults.set(data, forKey: NeerMinderAppGroup.pendingReactionsKey)
        }

        WidgetCenter.shared.reloadAllTimelines()
        return .result()
    }
}

struct FriendsWidgetView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    let entry: HydrationWidgetEntry

    private var characterOutline: Color {
        colorScheme == .dark ? Color.white.opacity(0.75) : Color(red: 0.22, green: 0.29, blue: 0.38).opacity(0.85)
    }

    private var characterBacking: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.05)
    }

    private var goalGreen: Color { Color(red: 0.28, green: 0.80, blue: 0.44) }

    private func compactOz(_ ml: Double) -> String {
        let oz = ml / engine.HydrationCalculator.shared.ML_PER_US_OZ
        if oz >= 10 || abs(oz.rounded() - oz) < 0.08 {
            return "\(Int(oz.rounded()))oz"
        }
        return String(format: "%.1foz", oz)
    }

    private func friendsAtGoalCount() -> Int {
        entry.friends.filter { $0.progressRatio >= 1.0 }.count
    }

    var body: some View {
        switch family {
        case .systemSmall:
            // Matches Screenshot 3: Featured friend silhouette + Name + 35% + 24oz of 68oz + bar + bottom Poked/Poke/Cheer pill!
            let friend = entry.friends.first ?? HydrationTimelineProvider.sampleFriends[0]
            let pct = Int((friend.progressRatio * 100.0).rounded())
            let atGoal = friend.progressRatio >= 1.0
            let barTint = atGoal ? goalGreen : entry.accentColor

            VStack(spacing: 10) {
                HStack(spacing: 10) {
                    StaticCharacterFillView(
                        progress: min(1.0, friend.progressRatio),
                        characterId: friend.characterId,
                        style: .SILHOUETTE,
                        silhouette: .CLASSIC,
                        fillColor: barTint,
                        outlineColor: characterOutline,
                        backingColor: characterBacking
                    )
                    .frame(width: 34, height: 74)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(friend.displayName)
                            .font(.system(size: 14, weight: .bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text("\(pct)%")
                            .font(.system(size: 26, weight: .bold, design: .rounded))
                            .foregroundStyle(barTint)
                            .lineLimit(1)
                            .minimumScaleFactor(0.75)
                        Text("\(compactOz(friend.intakeMl)) of \(compactOz(friend.goalMl))")
                            .font(.system(size: 10, weight: .medium))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                        WidgetLinearProgressBar(progress: friend.progressRatio, accentColor: barTint, height: 6)
                            .padding(.top, 2)
                    }
                }

                friendActionButton(friend: friend, fullWidth: true)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemMedium:
            // Matches Screenshot 2: "Friends" / "1 of 3 at goal" + 3 friend rows with character, bar, % & Poke/Cheer pill!
            let atGoal = friendsAtGoalCount()
            let total = entry.friends.count
            VStack(spacing: 8) {
                HStack {
                    Text("Friends")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text("\(atGoal) of \(total) at goal")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.primary.opacity(0.85))
                }

                VStack(spacing: 8) {
                    ForEach(entry.friends.prefix(3)) { friend in
                        mediumFriendRow(friend)
                    }
                }
                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .containerBackground(.fill.tertiary, for: .widget)

        case .systemLarge:
            // Matches Screenshot 1: "Today with Friends" + "1/3" ring + highlighted You card + 3 friends + "Invite a friend"!
            let atGoal = friendsAtGoalCount()
            let total = max(1, entry.friends.count)
            VStack(alignment: .leading, spacing: 11) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Today with Friends")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(.primary)
                        Text("\(atGoal) of \(entry.friends.count) friends at goal")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    ZStack {
                        Circle()
                            .stroke(Color.primary.opacity(0.16), lineWidth: 3.5)
                        Circle()
                            .trim(from: 0, to: min(1.0, Double(atGoal) / Double(total)))
                            .stroke(entry.accentColor, style: StrokeStyle(lineWidth: 3.5, lineCap: .round))
                            .rotationEffect(.degrees(-90))
                        Text("\(atGoal)/\(entry.friends.count)")
                            .font(.system(size: 12, weight: .bold, design: .rounded))
                            .foregroundStyle(.primary)
                    }
                    .frame(width: 40, height: 40)
                }

                // Highlighted "You" card
                HStack(spacing: 10) {
                    StaticCharacterFillView(
                        progress: entry.progressRatio,
                        characterId: entry.characterId,
                        style: entry.homeDisplayStyle,
                        silhouette: entry.silhouetteVariant,
                        fillColor: entry.accentColor,
                        outlineColor: characterOutline,
                        backingColor: characterBacking
                    )
                    .frame(width: 22, height: 42)

                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text("You")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundStyle(.primary)
                            Spacer()
                            Text("\(entry.intakeFormatted) • \(entry.progressPercent)%")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundStyle(.secondary)
                        }
                        WidgetLinearProgressBar(progress: entry.progressRatio, accentColor: entry.accentColor, height: 6)
                    }

                    Text("\(entry.remainingFormatted) left")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .frame(width: 72, alignment: .trailing)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(entry.accentColor.opacity(0.10), in: RoundedRectangle(cornerRadius: 16, style: .continuous))

                // Up to 3 Friend Rows
                VStack(spacing: 10) {
                    ForEach(entry.friends.prefix(3)) { friend in
                        largeFriendRow(friend)
                    }
                }

                Spacer(minLength: 0)

                HStack(spacing: 6) {
                    Image(systemName: "person.badge.plus")
                        .font(.system(size: 13, weight: .semibold))
                    Text("Invite a friend")
                        .font(.system(size: 13, weight: .semibold))
                }
                .foregroundStyle(entry.accentColor)
                .padding(.top, 2)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .containerBackground(.fill.tertiary, for: .widget)

        default:
            EmptyView()
        }
    }

    private func mediumFriendRow(_ friend: CachedWidgetFriend) -> some View {
        let pct = Int((friend.progressRatio * 100.0).rounded())
        let atGoal = friend.progressRatio >= 1.0
        let barTint = atGoal ? goalGreen : entry.accentColor

        return HStack(spacing: 10) {
            StaticCharacterFillView(
                progress: min(1.0, friend.progressRatio),
                characterId: friend.characterId,
                style: .SILHOUETTE,
                silhouette: .CLASSIC,
                fillColor: barTint,
                outlineColor: characterOutline,
                backingColor: characterBacking
            )
            .frame(width: 18, height: 32)

            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(friend.displayName)
                        .font(.system(size: 13, weight: .bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Spacer()
                    Text("\(pct)%")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(barTint)
                }
                WidgetLinearProgressBar(progress: friend.progressRatio, accentColor: barTint, height: 5)
            }

            friendActionButton(friend: friend, fullWidth: false)
                .frame(width: 96)
        }
    }

    private func largeFriendRow(_ friend: CachedWidgetFriend) -> some View {
        let pct = Int((friend.progressRatio * 100.0).rounded())
        let atGoal = friend.progressRatio >= 1.0
        let barTint = atGoal ? goalGreen : entry.accentColor

        return HStack(spacing: 10) {
            StaticCharacterFillView(
                progress: min(1.0, friend.progressRatio),
                characterId: friend.characterId,
                style: .SILHOUETTE,
                silhouette: .CLASSIC,
                fillColor: barTint,
                outlineColor: characterOutline,
                backingColor: characterBacking
            )
            .frame(width: 20, height: 36)

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(friend.displayName)
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Spacer()
                    Text("\(compactOz(friend.intakeMl)) • \(pct)%")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundStyle(atGoal ? goalGreen : .secondary)
                        .lineLimit(1)
                }
                WidgetLinearProgressBar(progress: friend.progressRatio, accentColor: barTint, height: 6)
            }

            friendActionButton(friend: friend, fullWidth: false)
                .frame(width: 98)
        }
    }

    @ViewBuilder
    private func friendActionButton(friend: CachedWidgetFriend, fullWidth: Bool) -> some View {
        let atGoal = friend.progressRatio >= 1.0
        let isPoked = friend.pokesSentToday > 0

        Button(intent: WidgetFriendReactionIntent(friendId: friend.id, kind: atGoal ? "cheer" : "nudge")) {
            HStack(spacing: 4) {
                if atGoal {
                    Image(systemName: "hands.clap.fill")
                        .font(.system(size: 11, weight: .semibold))
                    Text("Cheer")
                        .font(.system(size: 12, weight: .bold))
                } else if isPoked {
                    Image(systemName: "checkmark")
                        .font(.system(size: 10, weight: .bold))
                    Text("Poked")
                        .font(.system(size: 12, weight: .semibold))
                    Text("\(friend.pokesSentToday)/3")
                        .font(.system(size: 11, weight: .medium))
                        .opacity(0.8)
                } else {
                    Image(systemName: "hand.point.up.left.fill")
                        .font(.system(size: 11, weight: .semibold))
                    Text("Poke")
                        .font(.system(size: 12, weight: .bold))
                    Text("0/3")
                        .font(.system(size: 11, weight: .medium))
                        .opacity(0.85)
                }
            }
            .foregroundStyle(atGoal ? Color.black.opacity(0.85) : (isPoked ? entry.accentColor : .white))
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .padding(.horizontal, fullWidth ? 12 : 10)
            .padding(.vertical, fullWidth ? 7 : 6)
            .background(
                atGoal ? goalGreen : (isPoked ? entry.accentColor.opacity(0.18) : entry.accentColor),
                in: Capsule()
            )
        }
        .buttonStyle(.plain)
    }
}

struct NeerMinderFriendsWidget: Widget {
    let kind: String = "NeerMinderFriendsWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: HydrationTimelineProvider()) { entry in
            FriendsWidgetView(entry: entry)
        }
        .configurationDisplayName("Friends")
        .description("See how your friends are doing today and cheer them on.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

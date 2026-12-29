import SwiftUI
import WatchKit
import NeerMinderShared

@main
struct NeerMinderWatchApp: App {
    @State private var appState = NeerMinderAppState.shared
    @Environment(\.scenePhase) private var scenePhase

    init() {
        WatchSyncManager.shared.activate()
    }

    var body: some Scene {
        WindowGroup {
            WatchRootView()
                .environment(appState)
                .tint(appState.accentColor)
                .onAppear {
                    WatchSyncManager.shared.activate()
                    WatchSyncManager.shared.requestFreshSyncFromCounterpart()
                }
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active {
                        appState.refresh()
                        WatchSyncManager.shared.requestFreshSyncFromCounterpart()
                    }
                }
        }
    }
}

struct WatchRootView: View {
    @Environment(NeerMinderAppState.self) private var appState

    @AppStorage("neer_watch_layout", store: NeerMinderAppGroup.defaults) private var watchLayout = "character"
    @AppStorage("neer_watch_fill", store: NeerMinderAppGroup.defaults) private var waterFillMode = "by_type"
    @AppStorage("neer_watch_cup_style", store: NeerMinderAppGroup.defaults) private var cupStyle = "gradient"
    @AppStorage("neer_watch_cup_icons", store: NeerMinderAppGroup.defaults) private var showCupIcons = true
    @AppStorage("neer_watch_cup_names", store: NeerMinderAppGroup.defaults) private var showCupNames = true
    @AppStorage("neer_watch_confirm_anim", store: NeerMinderAppGroup.defaults) private var confirmAnimation = true
    @AppStorage("neer_watch_page_history", store: NeerMinderAppGroup.defaults) private var showHistoryPage = true
    @AppStorage("neer_watch_page_streaks", store: NeerMinderAppGroup.defaults) private var showStreaksPage = true

    @State private var selectedPage: Int = 0
    @State private var showOtherDrinkSheet = false
    @State private var showSettingsSheet = false
    @State private var confirmBadgeText: String? = nil

    private var summary: model.DailyHydrationSummary { appState.snapshot.todaySummary }
    private var profile: model.UserProfile { appState.snapshot.profile }
    private var accent: Color { appState.accentColor }

    private func compactVol(_ ml: Double) -> String {
        appState.formatVolume(ml)
            .replacingOccurrences(of: " oz", with: "oz")
            .replacingOccurrences(of: " ml", with: "ml")
    }

    private func handleCupTap(_ cup: model.CupPreset) {
        if let entry = appState.logCup(cupId: cup.id, source: .WATCH) {
            WKInterfaceDevice.current().play(.success)
            if confirmAnimation {
                triggerConfirmation("+\(compactVol(entry.volumeMl))")
            }
        }
    }

    private func triggerConfirmation(_ label: String) {
        withAnimation(.spring(response: 0.28, dampingFraction: 0.78)) {
            confirmBadgeText = label
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.1) {
            withAnimation(.easeOut(duration: 0.25)) {
                confirmBadgeText = nil
            }
        }
    }

    /// Resolves character fill tint honoring the iPhone's "Water Fill" Watch setting.
    private var activeFillColor: Color {
        if waterFillMode == "by_type", let lastHex = summary.segments.last?.colorHex {
            return Color(argbHex: lastHex)
        }
        return accent
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [accent.opacity(0.32), Color(red: 0.02, green: 0.05, blue: 0.11)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            TabView(selection: $selectedPage) {
                // Page 0: Main Dashboard (honors iPhone Apple Watch Layout + all settings)
                Group {
                    switch watchLayout {
                    case "ring":
                        watchRingDashboard
                    case "buttons":
                        watchButtonsDashboard
                    default:
                        watchCharacterDashboard
                    }
                }
                .tag(0)

                // Page 1: 7-Day History Chart (toggled by Watch App Pages -> History)
                if showHistoryPage {
                    WatchHistoryChartPage(compactVol: compactVol, accent: accent)
                        .tag(1)
                }

                // Page 2: Streaks Page (toggled by Watch App Pages -> Streaks)
                if showStreaksPage {
                    WatchStreaksPage(compactVol: compactVol, accent: accent)
                        .tag(2)
                }

                // Page 3: Today's Logs List
                WatchTodaysLogsPage(compactVol: compactVol, accent: accent)
                    .tag(3)
            }
            .tabViewStyle(.page(indexDisplayMode: .automatic))
            .ignoresSafeArea(edges: .bottom)

            // Optional Confirmation Animation Flash
            if let badge = confirmBadgeText {
                VStack(spacing: 4) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 32, weight: .bold))
                        .foregroundStyle(.white)
                    Text(badge)
                        .font(.system(size: 14, weight: .heavy, design: .rounded))
                        .foregroundStyle(.white)
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 12)
                .background(accent.opacity(0.92), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                .transition(.scale.combined(with: .opacity))
                .allowsHitTesting(false)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .sheet(isPresented: $showOtherDrinkSheet) {
            WatchOtherDrinkSheet(compactVol: compactVol, accent: accent) { loggedLabel in
                if confirmAnimation {
                    triggerConfirmation(loggedLabel)
                }
            }
        }
        .sheet(isPresented: $showSettingsSheet) {
            WatchSettingsSheet(watchLayout: $watchLayout, compactVol: compactVol, accent: accent)
        }
    }

    // MARK: - Layout 1: Character Silhouette + Quick Cups (Tight Edge-to-Edge Margins)

    private var watchCharacterDashboard: some View {
        VStack(spacing: 2) {
            HStack(spacing: 6) {
                // Tapping the water drop opens the Drink Entry UI!
                Button {
                    WKInterfaceDevice.current().play(.click)
                    showOtherDrinkSheet = true
                } label: {
                    Image(systemName: "drop.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 28, height: 28)
                        .background(accent.opacity(0.45), in: Circle())
                }
                .buttonStyle(.plain)

                Spacer(minLength: 2)

                Text("\(summary.progressPercent)% • \(compactVol(summary.totalEffectiveHydrationMl))")
                    .font(.system(size: 14, weight: .bold, design: .rounded))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.72)

                Button {
                    WKInterfaceDevice.current().play(.click)
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape.fill")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundStyle(.white.opacity(0.8))
                        .frame(width: 24, height: 24)
                        .background(Color.white.opacity(0.14), in: Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 4)

            HStack(spacing: 6) {
                Button {
                    WKInterfaceDevice.current().play(.click)
                    showOtherDrinkSheet = true
                } label: {
                    StaticCharacterFillView(
                        progress: summary.progressRatio,
                        characterId: profile.selectedCharacterId,
                        style: profile.homeDisplayStyle == .RINGS || profile.homeDisplayStyle == .WAVE ? .SILHOUETTE : profile.homeDisplayStyle,
                        silhouette: profile.silhouetteVariant,
                        fillColor: activeFillColor,
                        outlineColor: .white.opacity(0.90),
                        backingColor: Color.white.opacity(0.08)
                    )
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .buttonStyle(.plain)

                ScrollView(showsIndicators: false) {
                    VStack(spacing: 6) {
                        ForEach(Array(appState.snapshot.cups.prefix(5)), id: \.id) { cup in
                            watchCupTile(cup: cup, compact: true)
                        }

                        Button {
                            WKInterfaceDevice.current().play(.click)
                            showOtherDrinkSheet = true
                        } label: {
                            VStack(spacing: 1) {
                                Image(systemName: "plus")
                                    .font(.system(size: 13, weight: .bold))
                                Text("Other")
                                    .font(.system(size: 10, weight: .semibold))
                            }
                            .foregroundStyle(.white)
                            .frame(width: 60, height: 42)
                            .background(Color.white.opacity(0.16), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.bottom, 16)
                }
                .frame(width: 64)
            }
            .padding(.horizontal, 2)
        }
        .padding(.top, 2)
    }

    // MARK: - Layout 2: Large Ring Dashboard (Tap Drop or Ring to Enter Drink!)

    private var watchRingDashboard: some View {
        VStack(spacing: 2) {
            HStack {
                Button {
                    WKInterfaceDevice.current().play(.click)
                    showOtherDrinkSheet = true
                } label: {
                    Image(systemName: "drop.fill")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 28, height: 28)
                        .background(accent.opacity(0.45), in: Circle())
                }
                .buttonStyle(.plain)

                Spacer()

                Button {
                    WKInterfaceDevice.current().play(.click)
                    showSettingsSheet = true
                } label: {
                    Image(systemName: "gearshape.fill")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(width: 28, height: 28)
                        .background(Color.white.opacity(0.16), in: Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 4)

            Spacer(minLength: 0)

            Button {
                WKInterfaceDevice.current().play(.click)
                showOtherDrinkSheet = true
            } label: {
                ZStack {
                    Circle()
                        .stroke(Color.white.opacity(0.16), lineWidth: 14)
                    Circle()
                        .trim(from: 0, to: min(1.0, max(0.02, summary.progressRatio)))
                        .stroke(accent.gradient, style: StrokeStyle(lineWidth: 14, lineCap: .round))
                        .rotationEffect(.degrees(-90))

                    VStack(spacing: 1) {
                        HStack(alignment: .firstTextBaseline, spacing: 1) {
                            Text("\(summary.progressPercent)")
                                .font(.system(size: 30, weight: .bold, design: .rounded))
                            Text("%")
                                .font(.system(size: 14, weight: .semibold))
                        }
                        .foregroundStyle(.white)

                        Text(compactVol(summary.totalEffectiveHydrationMl))
                            .font(.system(size: 14, weight: .semibold, design: .rounded))
                            .foregroundStyle(.white.opacity(0.88))

                        Text("-\(compactVol(summary.remainingMl))")
                            .font(.system(size: 10, weight: .medium))
                            .foregroundStyle(.white.opacity(0.64))
                    }
                }
                .frame(width: 126, height: 126)
            }
            .buttonStyle(.plain)

            Spacer(minLength: 8)
        }
        .padding(.top, 2)
    }

    // MARK: - Layout 3: Quick Cup Grid + Linear Bar (Honors Cup Style, Icons, & Names!)

    private var watchButtonsDashboard: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 5) {
                HStack(alignment: .center, spacing: 4) {
                    Text("\(compactVol(summary.totalEffectiveHydrationMl)) • \(summary.progressPercent)%")
                        .font(.system(size: 16, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.78)
                    Spacer(minLength: 2)
                    Button {
                        WKInterfaceDevice.current().play(.click)
                        showOtherDrinkSheet = true
                    } label: {
                        Image(systemName: "drop.fill")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 24, height: 24)
                            .background(accent.opacity(0.45), in: Circle())
                    }
                    .buttonStyle(.plain)
                }

                Text("Remaining: \(compactVol(summary.remainingMl))")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(.white.opacity(0.72))

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(Color.white.opacity(0.18))
                        Capsule()
                            .fill(accent.gradient)
                            .frame(width: max(8, geo.size.width * min(1.0, max(0.0, summary.progressRatio))))
                    }
                }
                .frame(height: 7)
                .padding(.vertical, 1)

                LazyVGrid(columns: [GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6)], spacing: 6) {
                    ForEach(Array(appState.snapshot.cups.prefix(5)), id: \.id) { cup in
                        watchCupTile(cup: cup, compact: false)
                    }

                    Button {
                        WKInterfaceDevice.current().play(.click)
                        showOtherDrinkSheet = true
                    } label: {
                        Text("Other")
                            .font(.system(size: 13, weight: .bold, design: .rounded))
                            .foregroundStyle(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: showCupNames ? 44 : 36)
                            .background(accent.gradient, in: RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 4)
            .padding(.top, 2)
            .padding(.bottom, 18)
        }
    }

    @ViewBuilder
    private func watchCupTile(cup: model.CupPreset, compact: Bool) -> some View {
        let drink = model.DefaultCatalog.shared.findDrink(
            id: cup.defaultDrinkTypeId,
            customDrinks: appState.snapshot.allDrinks
        )
        let tint = Color(argbHex: drink.colorHex)
        let fg: Color = switch cupStyle {
        case "dark_color": tint
        default: .white
        }
        let iconMonochrome = (cupStyle != "dark_color")

        Button {
            handleCupTap(cup)
        } label: {
            Group {
                if compact {
                    VStack(spacing: 2) {
                        if showCupIcons {
                            OriginalDrinkIcon(iconKey: drink.iconKey, color: iconMonochrome ? .white : tint, size: 15, monochromeWhite: iconMonochrome)
                        }
                        Text(compactVol(cup.volumeMl))
                            .font(.system(size: 11, weight: .bold, design: .rounded))
                            .foregroundStyle(fg)
                            .lineLimit(1)
                            .minimumScaleFactor(0.72)
                        if showCupNames {
                            Text(drink.name)
                                .font(.system(size: 8, weight: .medium))
                                .foregroundStyle(fg.opacity(0.8))
                                .lineLimit(1)
                        }
                    }
                    .frame(width: 60, height: showCupNames ? 52 : 44)
                } else {
                    VStack(spacing: 1) {
                        HStack(spacing: 4) {
                            if showCupIcons {
                                OriginalDrinkIcon(iconKey: drink.iconKey, color: iconMonochrome ? .white : tint, size: 14, monochromeWhite: iconMonochrome)
                            }
                            Text(compactVol(cup.volumeMl))
                                .font(.system(size: 13, weight: .bold, design: .rounded))
                                .foregroundStyle(fg)
                                .lineLimit(1)
                                .minimumScaleFactor(0.72)
                        }
                        if showCupNames {
                            Text(drink.name)
                                .font(.system(size: 9, weight: .medium))
                                .foregroundStyle(fg.opacity(0.82))
                                .lineLimit(1)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: showCupNames ? 44 : 36)
                }
            }
            .background(cupBackgroundShapeStyle(tint: tint), in: RoundedRectangle(cornerRadius: compact ? 15 : 11, style: .continuous))
        }
        .buttonStyle(.plain)
    }

    private func cupBackgroundShapeStyle(tint: Color) -> AnyShapeStyle {
        switch cupStyle {
        case "flat":
            return AnyShapeStyle(tint)
        case "dark_white", "dark_color":
            return AnyShapeStyle(Color.white.opacity(0.14))
        default:
            return AnyShapeStyle(tint.gradient)
        }
    }
}

// MARK: - Page 1: 7-Day Stacked History Chart

private struct WatchHistoryChartPage: View {
    @Environment(NeerMinderAppState.self) private var appState
    let compactVol: (Double) -> String
    let accent: Color

    @State private var selectedIndex: Int = 6

    private var report: analytics.HistoryReport {
        appState.buildHistoryReport(range: .WEEK, anchorDayKey: appState.snapshot.todaySummary.dayKey)
    }

    private func displayVal(_ ml: Double) -> Double {
        engine.HydrationCalculator.shared.toDisplayVolume(
            volumeMl: ml,
            unitSystem: appState.snapshot.profile.unitSystem
        )
    }

    var body: some View {
        let buckets = report.buckets
        let maxMl = max(report.goalMl * 1.25, buckets.map(\.totalEffectiveMl).max() ?? report.goalMl)
        let activeIdx = min(max(0, selectedIndex), max(0, buckets.count - 1))
        let activeBucket = buckets.indices.contains(activeIdx) ? buckets[activeIdx] : nil

        VStack(alignment: .trailing, spacing: 3) {
            HStack {
                Text("History")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(.white)
                Spacer()
                if let bucket = activeBucket {
                    Text("\(bucket.label): \(compactVol(bucket.totalEffectiveMl))")
                        .font(.system(size: 11, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(accent, in: Capsule())
                }
            }
            .padding(.horizontal, 6)

            HStack(alignment: .bottom, spacing: 4) {
                VStack(alignment: .trailing) {
                    Text(String(format: "%.0f", displayVal(maxMl)))
                    Spacer()
                    Text(String(format: "%.0f", displayVal(maxMl * 0.5)))
                    Spacer()
                    Text("0")
                }
                .font(.system(size: 8, weight: .medium))
                .foregroundStyle(.white.opacity(0.65))
                .frame(width: 22)

                GeometryReader { geo in
                    let h = geo.size.height
                    let goalY = h * CGFloat(1.0 - min(1.0, report.goalMl / max(1.0, maxMl)))

                    ZStack(alignment: .bottom) {
                        Path { p in
                            p.move(to: CGPoint(x: 0, y: goalY))
                            p.addLine(to: CGPoint(x: geo.size.width, y: goalY))
                        }
                        .stroke(accent, lineWidth: 1.5)

                        HStack(alignment: .bottom, spacing: 5) {
                            ForEach(Array(buckets.enumerated()), id: \.offset) { idx, bucket in
                                let totalH = max(3.0, h * CGFloat(min(1.0, bucket.totalEffectiveMl / max(1.0, maxMl))))
                                Button {
                                    WKInterfaceDevice.current().play(.click)
                                    selectedIndex = idx
                                } label: {
                                    VStack(spacing: 0) {
                                        Spacer(minLength: 0)
                                        if bucket.segments.isEmpty {
                                            RoundedRectangle(cornerRadius: 2.5)
                                                .fill(Color.white.opacity(0.18))
                                                .frame(height: 3)
                                        } else {
                                            VStack(spacing: 0) {
                                                ForEach(Array(bucket.segments.reversed().enumerated()), id: \.offset) { _, seg in
                                                    let segFrac = seg.effectiveHydrationMl / max(1.0, bucket.totalEffectiveMl)
                                                    Rectangle()
                                                        .fill(Color(argbHex: seg.colorHex))
                                                        .frame(height: max(2, totalH * CGFloat(segFrac)))
                                                }
                                            }
                                            .clipShape(RoundedRectangle(cornerRadius: 3, style: .continuous))
                                        }
                                    }
                                    .overlay(
                                        idx == activeIdx
                                            ? Rectangle().fill(Color.white.opacity(0.4)).frame(width: 1.5)
                                            : nil
                                    )
                                }
                                .buttonStyle(.plain)
                                .frame(maxWidth: .infinity)
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 4)

            if let first = buckets.first, let last = buckets.last {
                HStack {
                    Spacer().frame(width: 26)
                    Text(first.label)
                    Spacer()
                    Text(last.label)
                }
                .font(.system(size: 9, weight: .medium))
                .foregroundStyle(.white.opacity(0.68))
                .padding(.horizontal, 4)
            }
        }
        .padding(.top, 2)
        .padding(.bottom, 14)
    }
}

// MARK: - Page 2: Streaks Page

private struct WatchStreaksPage: View {
    @Environment(NeerMinderAppState.self) private var appState
    let compactVol: (Double) -> String
    let accent: Color

    var body: some View {
        let hb = appState.snapshot.handbook
        let s = appState.snapshot.todaySummary

        VStack(spacing: 8) {
            HStack {
                Text("Streaks")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundStyle(.white)
                Spacer()
                Image(systemName: "flame.fill")
                    .font(.system(size: 14))
                    .foregroundStyle(.orange)
            }
            .padding(.horizontal, 6)

            Spacer(minLength: 0)

            VStack(spacing: 2) {
                Text("\(hb.currentStreakDays)")
                    .font(.system(size: 38, weight: .heavy, design: .rounded))
                    .foregroundStyle(.orange)
                Text(hb.currentStreakDays == 1 ? "Day Streak" : "Days Streak")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.82))
            }

            HStack(spacing: 8) {
                VStack(spacing: 2) {
                    Text("\(hb.bestStreakDays)d")
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                    Text("Best")
                        .font(.system(size: 10))
                        .foregroundStyle(.white.opacity(0.65))
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .background(Color.white.opacity(0.10), in: RoundedRectangle(cornerRadius: 10, style: .continuous))

                VStack(spacing: 2) {
                    Text("\(s.entryCount)")
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .foregroundStyle(accent)
                    Text("Today")
                        .font(.system(size: 10))
                        .foregroundStyle(.white.opacity(0.65))
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .background(Color.white.opacity(0.10), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            .padding(.horizontal, 4)

            Spacer(minLength: 10)
        }
        .padding(.top, 2)
    }
}

// MARK: - Page 3: Today's Logs List

private struct WatchTodaysLogsPage: View {
    @Environment(NeerMinderAppState.self) private var appState
    let compactVol: (Double) -> String
    let accent: Color

    private var entries: [model.DrinkEntry] {
        appState.snapshot.todayEntries.sorted { $0.timestampEpochMs > $1.timestampEpochMs }
    }

    private func timeString(_ epochMs: Int64) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "h:mm a"
        return fmt.string(from: Date(timeIntervalSince1970: TimeInterval(epochMs) / 1000.0))
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("Today's Logs")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                    Spacer()
                    if appState.snapshot.canUndo {
                        Button {
                            appState.undoLastLog()
                            WKInterfaceDevice.current().play(.click)
                        } label: {
                            Image(systemName: "arrow.uturn.backward")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(.white)
                                .frame(width: 24, height: 24)
                                .background(Color.white.opacity(0.18), in: Circle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 4)

                if entries.isEmpty {
                    Text("No drinks logged yet today.")
                        .font(.caption)
                        .foregroundStyle(.white.opacity(0.65))
                        .frame(maxWidth: .infinity, alignment: .center)
                        .padding(.top, 20)
                } else {
                    ForEach(entries, id: \.id) { entry in
                        let drink = model.DefaultCatalog.shared.findDrink(
                            id: entry.drinkTypeId,
                            customDrinks: appState.snapshot.allDrinks
                        )
                        let tint = Color(argbHex: drink.colorHex)
                        HStack(spacing: 8) {
                            ZStack {
                                Circle()
                                    .fill(tint)
                                    .frame(width: 28, height: 28)
                                OriginalDrinkIcon(iconKey: drink.iconKey, color: .white, size: 14, monochromeWhite: true)
                            }

                            VStack(alignment: .leading, spacing: 1) {
                                Text(entry.drinkName)
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundStyle(.white)
                                    .lineLimit(1)
                                HStack(spacing: 4) {
                                    Text(compactVol(entry.volumeMl))
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundStyle(.white.opacity(0.9))
                                    Text("• \(timeString(entry.timestampEpochMs))")
                                        .font(.system(size: 10, weight: .medium))
                                        .foregroundStyle(.white.opacity(0.64))
                                }
                            }
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, 8)
                        .padding(.vertical, 7)
                        .background(Color.white.opacity(0.11), in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                    }
                }
            }
            .padding(.horizontal, 4)
            .padding(.top, 2)
            .padding(.bottom, 18)
        }
    }
}

// MARK: - Drink Entry Sheet (Swipe Number Range + -/+ Buttons + Digital Crown!)

private struct WatchOtherDrinkSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    let compactVol: (Double) -> String
    let accent: Color
    var onLogged: ((String) -> Void)? = nil

    @State private var displayAmount: Double = 8.0
    @State private var dragStartAmount: Double? = nil
    @State private var lastSteppedValue: Double = 8.0
    @State private var selectedDrinkId: String = "water"
    @State private var didInit = false

    private var unitSystem: model.UnitSystem { appState.snapshot.profile.unitSystem }
    private var unitLabel: String {
        engine.HydrationCalculator.shared.unitLabel(unitSystem: unitSystem)
    }

    private var stepSize: Double {
        switch unitSystem {
        case .METRIC_ML: 15.0
        case .METRIC_L: 0.05
        case .US_PT: 0.25
        default: 0.5
        }
    }

    private var minVal: Double { stepSize }
    private var maxVal: Double {
        switch unitSystem {
        case .METRIC_ML: 2000.0
        case .METRIC_L: 2.0
        case .US_PT: 4.0
        default: 64.0
        }
    }

    private var formattedAmountNumber: String {
        if unitSystem == .METRIC_ML {
            return "\(Int(displayAmount.rounded()))"
        } else if unitSystem == .METRIC_L || unitSystem == .US_PT {
            return String(format: "%.2f", displayAmount)
                .replacingOccurrences(of: #"\.?0+$"#, with: "", options: .regularExpression)
        } else {
            let rounded = (displayAmount * 10.0).rounded() / 10.0
            return rounded.truncatingRemainder(dividingBy: 1.0) == 0
                ? "\(Int(rounded))"
                : String(format: "%.1f", rounded)
        }
    }

    private var volumeMl: Double {
        engine.HydrationCalculator.shared.fromDisplayVolume(displayValue: displayAmount, unitSystem: unitSystem)
    }

    private var selectedDrink: model.DrinkType {
        appState.snapshot.allDrinks.first { $0.id == selectedDrinkId } ?? appState.snapshot.allDrinks.first!
    }

    private func clampAndSnap(_ raw: Double) -> Double {
        let snapped = (raw / stepSize).rounded() * stepSize
        return min(maxVal, max(minVal, snapped))
    }

    private func stepBy(_ delta: Double) {
        let next = clampAndSnap(displayAmount + delta)
        if next != displayAmount {
            displayAmount = next
            WKInterfaceDevice.current().play(.click)
        }
    }

    var body: some View {
        VStack(spacing: 6) {
            // Horizontal Drink Type Picker Pills
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(appState.snapshot.allDrinks.filter { !$0.isArchived }, id: \.id) { drink in
                        let isSel = drink.id == selectedDrinkId
                        let tint = Color(argbHex: drink.colorHex)
                        Button {
                            selectedDrinkId = drink.id
                            WKInterfaceDevice.current().play(.click)
                        } label: {
                            HStack(spacing: 4) {
                                OriginalDrinkIcon(iconKey: drink.iconKey, color: isSel ? .white : tint, size: 13, monochromeWhite: isSel)
                                Text(drink.name)
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundStyle(isSel ? .white : .primary)
                                    .lineLimit(1)
                            }
                            .padding(.horizontal, 9)
                            .padding(.vertical, 5)
                            .background(
                                isSel ? tint : Color.white.opacity(0.12),
                                in: Capsule()
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 4)
            }
            .frame(height: 30)

            // Interactive Swipeable Number Range + -/+ Buttons + Digital Crown!
            HStack(spacing: 6) {
                Button {
                    stepBy(-stepSize)
                } label: {
                    Image(systemName: "minus")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 32, height: 32)
                        .background(Color.white.opacity(0.16), in: Circle())
                }
                .buttonStyle(.plain)

                VStack(spacing: 0) {
                    Text(formattedAmountNumber)
                        .font(.system(size: 28, weight: .heavy, design: .rounded).monospacedDigit())
                        .foregroundStyle(Color(argbHex: selectedDrink.colorHex))
                        .lineLimit(1)
                        .minimumScaleFactor(0.75)
                    Text(unitLabel)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .background(Color.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 3)
                        .onChanged { value in
                            if dragStartAmount == nil {
                                dragStartAmount = displayAmount
                                lastSteppedValue = displayAmount
                            }
                            // Horizontal swipe (right = +, left = -) OR vertical drag (up = +, down = -)
                            let primaryDelta = abs(value.translation.width) >= abs(value.translation.height)
                                ? value.translation.width
                                : -value.translation.height
                            let steps = (primaryDelta / 14.0).rounded()
                            let next = clampAndSnap((dragStartAmount ?? displayAmount) + steps * stepSize)
                            if next != lastSteppedValue {
                                displayAmount = next
                                lastSteppedValue = next
                                WKInterfaceDevice.current().play(.click)
                            }
                        }
                        .onEnded { _ in
                            dragStartAmount = nil
                        }
                )
                .focusable()
                .digitalCrownRotation(
                    $displayAmount,
                    from: minVal,
                    through: maxVal,
                    by: stepSize,
                    sensitivity: .medium,
                    isContinuous: false,
                    isHapticFeedbackEnabled: true
                )

                Button {
                    stepBy(stepSize)
                } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 32, height: 32)
                        .background(Color.white.opacity(0.16), in: Circle())
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 2)

            Text("Swipe number, tap ±, or turn Crown")
                .font(.system(size: 9, weight: .medium))
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)

            Button {
                let entry = appState.logDrink(volumeMl: volumeMl, drinkTypeId: selectedDrinkId, source: .WATCH)
                WKInterfaceDevice.current().play(.success)
                onLogged?("+\(compactVol(entry.volumeMl))")
                dismiss()
            } label: {
                Text("Add \(formattedAmountNumber) \(unitLabel)")
                    .font(.system(size: 14, weight: .bold, design: .rounded))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background(accent.gradient, in: Capsule())
            }
            .buttonStyle(.plain)
            .padding(.horizontal, 4)
        }
        .onAppear {
            if !didInit {
                didInit = true
                displayAmount = switch unitSystem {
                case .METRIC_ML: 240.0
                case .METRIC_L: 0.25
                case .US_PT: 0.5
                default: 8.0
                }
            }
        }
    }
}

// MARK: - Watch Settings Sheet

private struct WatchSettingsSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    @Binding var watchLayout: String
    let compactVol: (Double) -> String
    let accent: Color

    var body: some View {
        List {
            Section("Watch Layout") {
                layoutButton("Character & Cups", tag: "character")
                layoutButton("Progress Ring", tag: "ring")
                layoutButton("Quick Buttons", tag: "buttons")
            }
            Section("Sync") {
                Button {
                    WKInterfaceDevice.current().play(.click)
                    WatchSyncManager.shared.requestFreshSyncFromCounterpart()
                    WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
                    dismiss()
                } label: {
                    Label("Sync with iPhone", systemImage: "arrow.triangle.2.circlepath")
                }
            }
            Section("Daily Goal") {
                Text(compactVol(appState.snapshot.todaySummary.goalMl))
                    .font(.headline)
            }
        }
        .navigationTitle("Settings")
    }

    private func layoutButton(_ title: String, tag: String) -> some View {
        Button {
            watchLayout = tag
            let nowMs = Int64(Date().timeIntervalSince1970 * 1000.0)
            NeerMinderAppGroup.defaults.set(Double(nowMs), forKey: NeerMinderAppGroup.stateUpdatedAtKey)
            WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
            WKInterfaceDevice.current().play(.click)
            dismiss()
        } label: {
            HStack {
                Text(title)
                Spacer()
                if watchLayout == tag {
                    Image(systemName: "checkmark")
                        .foregroundStyle(accent)
                }
            }
        }
    }
}

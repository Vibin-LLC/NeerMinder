import SwiftUI
import Charts
import NeerMinderShared

struct HistoryView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var isPadLayout: Bool { horizontalSizeClass == .regular }

    @AppStorage("neerminder_history_selected_range_v1") private var savedRangeRaw: String = "WEEK"
    @State private var selectedRange: analytics.HistoryRange = .WEEK
    @State private var didRestoreRange = false
    @State private var anchorDayKey: String = ""
    @State private var selectedDrinkFilterId: String? = nil
    @State private var showAddSheet = false
    @State private var showLoggedSheet = false
    @State private var editingEntry: model.DrinkEntry? = nil
    @State private var customCriticalThresholdRatio: Double = 0.50
    @State private var chartReveal: Double = {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("--screenshot-screen=") }) ? 1.0 : 0.0
        #else
        0.0
        #endif
    }()
    @State private var statsRevealed: Bool = {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("--screenshot-screen=") })
        #else
        false
        #endif
    }()

    private func triggerEntranceAnimation() {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("--screenshot-screen=") }) {
            chartReveal = 1.0
            statsRevealed = true
            return
        }
        #endif
        chartReveal = 0.0
        statsRevealed = false
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(80))
            withAnimation(.spring(response: 0.72, dampingFraction: 0.84)) {
                chartReveal = 1.0
            }
            withAnimation(.easeOut(duration: 0.48)) {
                statsRevealed = true
            }
        }
    }

    private var activeAnchor: String {
        anchorDayKey.isEmpty ? appState.snapshot.todaySummary.dayKey : anchorDayKey
    }

    private var report: analytics.HistoryReport {
        appState.buildHistoryReport(
            range: selectedRange,
            anchorDayKey: activeAnchor,
            filterDrinkTypeId: selectedDrinkFilterId
        )
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    // D | W | M | Y Segmented Picker
                    Picker("Range", selection: $selectedRange) {
                        Text("D").tag(analytics.HistoryRange.DAY)
                        Text("W").tag(analytics.HistoryRange.WEEK)
                        Text("M").tag(analytics.HistoryRange.MONTH)
                        Text("Y").tag(analytics.HistoryRange.YEAR)
                    }
                    .pickerStyle(.segmented)

                    // Dedicated Daily Cumulative Curve + Today's Logs UI when D is selected
                    if selectedRange == .DAY {
                        if isPadLayout {
                            HStack(alignment: .top, spacing: 18) {
                                dailyChartCard
                                    .frame(maxWidth: .infinity)
                                dailyLogsListSection
                                    .frame(maxWidth: .infinity)
                            }
                        } else {
                            dailyChartCard
                            dailyLogsListSection
                        }
                    } else if isPadLayout {
                        // iPadOS 2-Column Dashboard layout
                        HStack(alignment: .top, spacing: 18) {
                            chartCard
                                .frame(maxWidth: .infinity)
                            statsTilesGrid
                                .frame(maxWidth: .infinity)
                        }

                        drinkTypeSection

                        HStack(alignment: .top, spacing: 18) {
                            goalBreakdownCard
                                .frame(maxWidth: .infinity)
                            VStack(spacing: 18) {
                                criticalHydrationCard
                                goalCompletionCard
                            }
                            .frame(maxWidth: .infinity)
                        }
                    } else {
                        // iPhone vertical stack
                        chartCard
                        statsTilesGrid
                        drinkTypeSection
                        goalBreakdownCard
                        criticalHydrationCard
                        goalCompletionCard
                    }
                }
                .padding(.horizontal, 18)
                .padding(.top, 6)
                .padding(.bottom, 28)
            }
            .background(Color.neerCanvasBackground)
            .navigationTitle("History")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Button("All Drinks") { selectedDrinkFilterId = nil }
                        ForEach(appState.snapshot.allDrinks, id: \.id) { drink in
                            Button(drink.name) { selectedDrinkFilterId = drink.id }
                        }
                    } label: {
                        HStack(spacing: 4) {
                            Text(selectedDrinkFilterName)
                                .font(.subheadline.weight(.semibold))
                            Image(systemName: "chevron.down")
                                .font(.caption2.weight(.bold))
                        }
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showAddSheet = true
                    } label: {
                        Image(systemName: "plus")
                            .fontWeight(.bold)
                    }
                }
            }
            .fullScreenCover(isPresented: $showAddSheet) {
                LogDrinkSheet()
            }
            .sheet(isPresented: $showLoggedSheet) {
                LoggedEntriesModal(entries: report.entries)
                    .presentationDetents([.medium, .large])
            }
            .sheet(item: Binding<IdentifiableDrinkEntry?>(
                get: { editingEntry.map(IdentifiableDrinkEntry.init) },
                set: { editingEntry = $0?.entry }
            )) { wrapper in
                EditDrinkEntrySheet(entry: wrapper.entry)
            }
            .onAppear {
                if !didRestoreRange {
                    didRestoreRange = true
                    selectedRange = Self.rangeFromRaw(savedRangeRaw)
                }
                triggerEntranceAnimation()
            }
            .task {
                try? await Task.sleep(for: .milliseconds(350))
                if chartReveal < 0.99 {
                    withAnimation(.spring(response: 0.65, dampingFraction: 0.85)) {
                        chartReveal = 1.0
                        statsRevealed = true
                    }
                }
            }
            .onChange(of: selectedRange) { _, newRange in
                savedRangeRaw = Self.rawFromRange(newRange)
                triggerEntranceAnimation()
            }
            .onChange(of: anchorDayKey) { _, _ in
                triggerEntranceAnimation()
            }
            .onChange(of: selectedDrinkFilterId) { _, _ in
                triggerEntranceAnimation()
            }
        }
    }

    // MARK: - Daily Cumulative Chart + Today's Logs (Matching history daily.JPG!)

    private struct DailyCurvePoint: Identifiable {
        let id: String
        let hourFloat: Double
        let cumulativeDisplay: Double
    }

    private struct DailyLogRowItem: Identifiable {
        let id: String
        let entry: model.DrinkEntry
        let cumulativePercent: Int
        let cumulativeRatio: Double
    }

    private var chronologicalDayEntries: [model.DrinkEntry] {
        report.entries.sorted { $0.timestampEpochMs < $1.timestampEpochMs }
    }

    private var dailyCurvePoints: [DailyCurvePoint] {
        let cal = Calendar.current
        var runningMl = 0.0
        var pts: [DailyCurvePoint] = []
        for entry in chronologicalDayEntries {
            runningMl = max(0.0, runningMl + entry.effectiveHydrationMl)
            let dt = Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0)
            let comps = cal.dateComponents([.hour, .minute], from: dt)
            let hr = Double(comps.hour ?? 0) + Double(comps.minute ?? 0) / 60.0
            pts.append(DailyCurvePoint(id: entry.id, hourFloat: hr, cumulativeDisplay: toDisplay(runningMl)))
        }
        return pts
    }

    private var dailyLogRows: [DailyLogRowItem] {
        var runningMl = 0.0
        let goalMl = max(1.0, report.goalMl)
        var items: [DailyLogRowItem] = []
        for entry in chronologicalDayEntries {
            runningMl = max(0.0, runningMl + entry.effectiveHydrationMl)
            let ratio = runningMl / goalMl
            let pct = Int((ratio * 100.0).rounded())
            items.append(DailyLogRowItem(id: entry.id, entry: entry, cumulativePercent: pct, cumulativeRatio: ratio))
        }
        return items.reversed() // Most recent at top!
    }

    private var dailyHeaderLabel: String {
        activeAnchor == appState.snapshot.todaySummary.dayKey ? "Today" : report.periodLabel
    }

    private var dailyChartCard: some View {
        let goalDisplay = toDisplay(report.goalMl)
        let maxY = max(goalDisplay * 1.08, (dailyCurvePoints.map(\.cumulativeDisplay).max() ?? 0.0) * 1.12)

        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Button {
                    anchorDayKey = analytics.HistoryAnalyticsEngine.shared.shiftAnchorDayKey(
                        anchorDayKey: activeAnchor,
                        range: .DAY,
                        delta: -1
                    )
                } label: {
                    Image(systemName: "arrow.left")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 32, height: 32)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()
                Text(dailyHeaderLabel)
                    .font(.headline.weight(.bold))
                Spacer()

                Button {
                    anchorDayKey = analytics.HistoryAnalyticsEngine.shared.shiftAnchorDayKey(
                        anchorDayKey: activeAnchor,
                        range: .DAY,
                        delta: 1
                    )
                } label: {
                    Image(systemName: "arrow.right")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 32, height: 32)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)
            }

            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Total")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Text(appState.formatVolume(report.totalEffectiveMl * chartReveal))
                        .font(.system(size: 30, weight: .bold, design: .rounded).monospacedDigit())
                        .foregroundStyle(appState.accentColor)
                        .contentTransition(.numericText(value: report.totalEffectiveMl * chartReveal))
                }
                Spacer()
                ShareLink(
                    item: "NeerMinder (\(dailyHeaderLabel)): \(appState.formatVolume(report.totalEffectiveMl)) / \(appState.formatVolume(report.goalMl)) 💧"
                ) {
                    Image(systemName: "square.and.arrow.up")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
            }

            Chart {
                RuleMark(y: .value("Goal", goalDisplay))
                    .lineStyle(StrokeStyle(lineWidth: 2.2, lineCap: .round))
                    .foregroundStyle(appState.accentColor)

                ForEach(dailyCurvePoints) { pt in
                    let animatedY = pt.cumulativeDisplay * chartReveal
                    AreaMark(
                        x: .value("Hour", pt.hourFloat),
                        yStart: .value("Zero", 0.0),
                        yEnd: .value("Intake", animatedY)
                    )
                    .interpolationMethod(.catmullRom)
                    .foregroundStyle(
                        LinearGradient(
                            colors: [appState.accentColor.opacity(0.32), appState.accentColor.opacity(0.02)],
                            startPoint: .top,
                            endPoint: .bottom
                        )
                    )

                    LineMark(
                        x: .value("Hour", pt.hourFloat),
                        y: .value("Intake", animatedY)
                    )
                    .interpolationMethod(.catmullRom)
                    .lineStyle(StrokeStyle(lineWidth: 2.8, lineCap: .round))
                    .foregroundStyle(appState.accentColor)

                    PointMark(
                        x: .value("Hour", pt.hourFloat),
                        y: .value("Intake", animatedY)
                    )
                    .symbolSize(38)
                    .foregroundStyle(appState.accentColor)
                }
            }
            .chartXScale(domain: 0.0...24.0)
            .chartYScale(domain: 0.0...max(1.0, maxY))
            .chartXAxis {
                AxisMarks(values: [0.0, 12.0, 24.0]) { value in
                    AxisValueLabel {
                        if let hr = value.as(Double.self) {
                            Text(hr == 12.0 ? "12 PM" : "12 AM")
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .chartYAxis {
                AxisMarks(position: .leading, values: [goalDisplay * 0.5, goalDisplay]) { value in
                    AxisValueLabel {
                        if let v = value.as(Double.self) {
                            Text("\(Int(v.rounded()))")
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .frame(height: 215)
        }
        .padding(18)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .stroke(appState.accentColor.opacity(0.12), lineWidth: 1)
        )
    }

    private var dailyLogsListSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                HStack(spacing: 6) {
                    Text(activeAnchor == appState.snapshot.todaySummary.dayKey ? "Today's Logs" : "Day's Logs")
                        .font(.title3.weight(.bold))
                    Image(systemName: "list.clipboard")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button {
                    showAddSheet = true
                } label: {
                    Image(systemName: "plus.circle.fill")
                        .font(.title3)
                        .foregroundStyle(appState.accentColor)
                }
                .buttonStyle(.plain)
            }

            if dailyLogRows.isEmpty {
                VStack(spacing: 8) {
                    OriginalDrinkIcon(iconKey: "water_drop", color: appState.accentColor, size: 34)
                    Text("No drinks logged for this day yet")
                        .font(.subheadline.weight(.semibold))
                    Text("Tap + to log a drink and watch your daily curve grow.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 28)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            } else {
                VStack(spacing: 10) {
                    ForEach(Array(dailyLogRows.enumerated()), id: \.element.id) { index, row in
                        let entry = row.entry
                        let drink = model.DefaultCatalog.shared.findDrink(
                            id: entry.drinkTypeId,
                            customDrinks: appState.snapshot.allDrinks
                        )
                        let dColor = Color(argbHex: entry.colorHex)
                        let timeStr = Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0)
                            .formatted(date: .omitted, time: .shortened)
                        let animatedRatio = min(1.0, max(0.0, row.cumulativeRatio * chartReveal))

                        Button {
                            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                            editingEntry = entry
                        } label: {
                            HStack(spacing: 14) {
                                ZStack {
                                    Circle()
                                        .fill(dColor.opacity(0.14))
                                        .frame(width: 44, height: 44)
                                    OriginalDrinkIcon(iconKey: drink.iconKey, color: dColor, size: 22)
                                }

                                VStack(alignment: .leading, spacing: 3) {
                                    Text("\(entry.drinkName) - \(appState.formatVolume(entry.volumeMl))")
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.primary)
                                    Text("\(timeStr) NeerMinder")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }

                                Spacer()

                                VStack(alignment: .trailing, spacing: 1) {
                                    Text("daily goal")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                    Text("\(Int((Double(row.cumulativePercent) * chartReveal).rounded()))%")
                                        .font(.subheadline.weight(.bold).monospacedDigit())
                                        .foregroundStyle(.primary)
                                        .contentTransition(.numericText())
                                }

                                ZStack {
                                    Circle()
                                        .stroke(Color.primary.opacity(0.08), lineWidth: 4)
                                    Circle()
                                        .trim(from: 0, to: max(chartReveal > 0.01 ? 0.02 : 0.0, animatedRatio))
                                        .stroke(appState.accentColor, style: StrokeStyle(lineWidth: 4, lineCap: .round))
                                        .rotationEffect(.degrees(-90))
                                }
                                .frame(width: 30, height: 30)

                                Image(systemName: "chevron.right")
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(.tertiary)
                            }
                            .padding(.horizontal, 14)
                            .padding(.vertical, 13)
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                            .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                        }
                        .buttonStyle(.plain)
                        .opacity(statsRevealed ? 1.0 : 0.0)
                        .offset(y: statsRevealed ? 0 : 8)
                        .animation(
                            .spring(response: 0.55, dampingFraction: 0.85).delay(Double(min(index, 8)) * 0.035),
                            value: statsRevealed
                        )
                        .contextMenu {
                            Button {
                                editingEntry = entry
                            } label: {
                                Label("Edit Entry", systemImage: "pencil")
                            }
                            Button(role: .destructive) {
                                appState.deleteEntry(id: entry.id)
                            } label: {
                                Label("Delete Entry", systemImage: "trash")
                            }
                        }
                    }
                }
            }
        }
    }

    private var chartCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Button {
                    anchorDayKey = analytics.HistoryAnalyticsEngine.shared.shiftAnchorDayKey(
                        anchorDayKey: activeAnchor,
                        range: selectedRange,
                        delta: -1
                    )
                } label: {
                    Image(systemName: "arrow.left")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 32, height: 32)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()
                Text(report.periodLabel)
                    .font(.subheadline.weight(.semibold))
                Spacer()

                Button {
                    anchorDayKey = analytics.HistoryAnalyticsEngine.shared.shiftAnchorDayKey(
                        anchorDayKey: activeAnchor,
                        range: selectedRange,
                        delta: 1
                    )
                } label: {
                    Image(systemName: "arrow.right")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 32, height: 32)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)
            }

            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Average")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                    Text(appState.formatVolume(report.dailyAverageMl * chartReveal))
                        .font(.title.weight(.bold).monospacedDigit())
                        .foregroundStyle(appState.accentColor)
                        .contentTransition(.numericText(value: report.dailyAverageMl * chartReveal))
                }
                Spacer()
                ShareLink(
                    item: "NeerMinder (\(report.periodLabel)): Daily avg \(appState.formatVolume(report.dailyAverageMl)), total \(appState.formatVolume(report.totalEffectiveMl)), streak \(report.currentStreakDays)d 💧"
                ) {
                    Image(systemName: "square.and.arrow.up")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                }
            }

            Chart {
                RuleMark(y: .value("Goal", toDisplay(report.goalMl)))
                    .lineStyle(StrokeStyle(lineWidth: 1.5))
                    .foregroundStyle(appState.accentColor.opacity(0.65))

                ForEach(report.buckets, id: \.key) { bucket in
                    if bucket.segments.isEmpty {
                        BarMark(
                            x: .value("Period", bucket.label.isEmpty ? bucket.key : bucket.label),
                            y: .value("Intake", 0)
                        )
                    } else {
                        ForEach(bucket.segments, id: \.drinkTypeId) { seg in
                            BarMark(
                                x: .value("Period", bucket.label.isEmpty ? bucket.key : bucket.label),
                                y: .value("Intake", toDisplay(seg.effectiveHydrationMl) * chartReveal)
                            )
                            .foregroundStyle(Color(argbHex: seg.colorHex).gradient)
                            .cornerRadius(4)
                        }
                    }
                }
            }
            .frame(height: 205)
            .chartYAxis {
                AxisMarks(position: .leading)
            }
        }
        .padding(18)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .stroke(appState.accentColor.opacity(0.10), lineWidth: 1)
        )
    }

    private var statsTilesGrid: some View {
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
            blueGlassStatTile(
                title: "Total",
                value: appState.formatVolume(report.totalEffectiveMl * chartReveal),
                icon: "chart.pie.fill",
                index: 0
            )
            blueGlassStatTile(
                title: "Avg. Size",
                value: appState.formatVolume(report.averageDrinkSizeMl * chartReveal),
                icon: "cup.and.saucer.fill",
                index: 1
            )
            blueGlassStatTile(
                title: "Most Logged",
                value: report.mostLoggedDrinkName ?? "—",
                icon: "drop.fill",
                index: 2
            )
            blueGlassStatTile(
                title: "Goal Achieved",
                value: "\(Int((Double(report.goalsMetCount) * chartReveal).rounded()))/\(report.totalDaysInRange)d",
                icon: "checkmark.seal.fill",
                index: 3
            )
            blueGlassStatTile(
                title: "Streak",
                value: "\(Int((Double(report.currentStreakDays) * chartReveal).rounded()))d · Best \(report.bestStreakDays)d",
                icon: "flame.fill",
                index: 4
            )
            blueGlassStatTile(
                title: "Caffeine / Alc",
                value: "\(Int((report.totalCaffeineMg * chartReveal).rounded()))mg · \(String(format: "%.1fu", report.totalAlcoholUnits * chartReveal))",
                icon: "wineglass.fill",
                index: 5
            )
        }
    }

    private func blueGlassStatTile(title: String, value: String, icon: String, index: Int = 0) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(title)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.secondary)
                Spacer()
                Image(systemName: icon)
                    .font(.caption.weight(.semibold))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(appState.accentColor)
            }
            Text(value)
                .font(.title3.weight(.bold).monospacedDigit())
                .foregroundStyle(appState.accentColor)
                .lineLimit(1)
                .minimumScaleFactor(0.72)
                .contentTransition(.numericText())
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(appState.accentColor.opacity(0.18), lineWidth: 1)
        )
        .opacity(statsRevealed ? 1.0 : 0.0)
        .offset(y: statsRevealed ? 0 : 10)
        .animation(
            .spring(response: 0.56, dampingFraction: 0.84).delay(Double(index) * 0.04),
            value: statsRevealed
        )
    }

    private var drinkTypeSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Drink Type")
                    .font(.headline.weight(.bold))
                Spacer()
                Button("View logged") {
                    showLoggedSheet = true
                }
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(appState.accentColor)
            }

            if report.drinkBreakdown.isEmpty {
                Text("Log drinks to see your beverage breakdown.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.vertical, 24)
            } else if isPadLayout {
                // iPad 2-Column Drink Type Section: Large Donut Ring left + 2-column Breakdown Grid right!
                HStack(alignment: .center, spacing: 24) {
                    ZStack {
                        Chart(report.drinkBreakdown, id: \.drinkTypeId) { seg in
                            SectorMark(
                                angle: .value("Intake", max(1.0, seg.rawVolumeMl)),
                                innerRadius: .ratio(0.62),
                                angularInset: 2
                            )
                            .foregroundStyle(Color(argbHex: seg.colorHex).gradient)
                            .cornerRadius(6)
                        }
                        .frame(height: 230)
                        .mask {
                            Circle()
                                .trim(from: 0, to: max(0.001, chartReveal))
                                .stroke(style: StrokeStyle(lineWidth: 260))
                                .rotationEffect(.degrees(-90))
                        }
                        .scaleEffect(0.92 + 0.08 * chartReveal)

                        if let top = report.drinkBreakdown.first {
                            VStack(spacing: 2) {
                                Text(top.drinkName)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.secondary)
                                Text(appState.formatVolume(top.rawVolumeMl * chartReveal))
                                    .font(.title.weight(.bold).monospacedDigit())
                                    .foregroundStyle(Color(argbHex: top.colorHex))
                                    .contentTransition(.numericText())
                                Text("\(Int((top.shareOfIntake * 100 * chartReveal).rounded()))%")
                                    .font(.subheadline.weight(.bold).monospacedDigit())
                                    .foregroundStyle(.secondary)
                                    .contentTransition(.numericText())
                            }
                        }
                    }
                    .frame(maxWidth: .infinity)

                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                        ForEach(report.drinkBreakdown, id: \.drinkTypeId) { seg in
                            let drink = model.DefaultCatalog.shared.findDrink(
                                id: seg.drinkTypeId,
                                customDrinks: appState.snapshot.allDrinks
                            )
                            let dColor = Color(argbHex: seg.colorHex)
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(seg.drinkName)
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(.secondary)
                                    Spacer()
                                    OriginalDrinkIcon(iconKey: drink.iconKey, color: dColor, size: 16)
                                }
                                let eqSuffix = abs(seg.effectiveHydrationMl - seg.rawVolumeMl) > 2
                                    ? " (\(appState.formatVolume(seg.effectiveHydrationMl)))"
                                    : ""
                                Text("\(appState.formatVolume(seg.rawVolumeMl))\(eqSuffix)")
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(dColor)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.75)
                            }
                            .padding(14)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(dColor.opacity(0.10), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 18, style: .continuous)
                                    .stroke(dColor.opacity(0.22), lineWidth: 1)
                            )
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            } else {
                // Donut Ring Chart
                ZStack {
                    Chart(report.drinkBreakdown, id: \.drinkTypeId) { seg in
                        SectorMark(
                            angle: .value("Intake", max(1.0, seg.rawVolumeMl)),
                            innerRadius: .ratio(0.62),
                            angularInset: 2
                        )
                        .foregroundStyle(Color(argbHex: seg.colorHex).gradient)
                        .cornerRadius(6)
                    }
                    .frame(height: 190)
                    .mask {
                        Circle()
                            .trim(from: 0, to: max(0.001, chartReveal))
                            .stroke(style: StrokeStyle(lineWidth: 220))
                            .rotationEffect(.degrees(-90))
                    }
                    .scaleEffect(0.92 + 0.08 * chartReveal)

                    if let top = report.drinkBreakdown.first {
                        VStack(spacing: 2) {
                            Text(top.drinkName)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                            Text(appState.formatVolume(top.rawVolumeMl * chartReveal))
                                .font(.title2.weight(.bold).monospacedDigit())
                                .foregroundStyle(Color(argbHex: top.colorHex))
                                .contentTransition(.numericText())
                            Text("\(Int((top.shareOfIntake * 100 * chartReveal).rounded()))%")
                                .font(.caption.weight(.bold).monospacedDigit())
                                .foregroundStyle(.secondary)
                                .contentTransition(.numericText())
                        }
                    }
                }

                // Horizontal Breakdown Glass Pills
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(report.drinkBreakdown, id: \.drinkTypeId) { seg in
                            let drink = model.DefaultCatalog.shared.findDrink(
                                id: seg.drinkTypeId,
                                customDrinks: appState.snapshot.allDrinks
                            )
                            let dColor = Color(argbHex: seg.colorHex)
                            VStack(alignment: .leading, spacing: 6) {
                                HStack(spacing: 6) {
                                    OriginalDrinkIcon(iconKey: drink.iconKey, color: dColor, size: 16)
                                    Text(seg.drinkName)
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(.secondary)
                                }
                                Text(appState.formatVolume(seg.rawVolumeMl))
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(dColor)
                                if abs(seg.effectiveHydrationMl - seg.rawVolumeMl) > 2 {
                                    Text("Eq: \(appState.formatVolume(seg.effectiveHydrationMl))")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                            }
                            .padding(12)
                            .frame(minWidth: 136, alignment: .leading)
                            .background(dColor.opacity(0.10), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .stroke(dColor.opacity(0.22), lineWidth: 1)
                            )
                        }
                    }
                }
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private var goalBreakdownCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Goal Breakdown")
                .font(.headline.weight(.bold))

            ForEach(report.goalBreakdownBrackets, id: \.label) { bracket in
                HStack(spacing: 10) {
                    Text(bracket.label)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 52, alignment: .leading)

                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.primary.opacity(0.06))
                            Capsule()
                                .fill(Color(argbHex: bracket.colorHex).gradient)
                                .frame(width: max(bracket.dayCount > 0 && chartReveal > 0.05 ? 12 : 0, geo.size.width * bracket.share * chartReveal))
                        }
                    }
                    .frame(height: 10)

                    Text("\(bracket.dayCount)d")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(Color(argbHex: bracket.colorHex))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(Color(argbHex: bracket.colorHex).opacity(0.14), in: Capsule())
                        .frame(width: 48, alignment: .trailing)
                }
            }

            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Most Common")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    Text(report.mostCommonBracketLabel)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 14, style: .continuous))

                VStack(alignment: .leading, spacing: 2) {
                    Text("Goal Achieved")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    Text("\(report.goalsMetCount) days (\(report.goalAchievedPercent)%)")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.green)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private var criticalHydrationCard: some View {
        let thresholdMl = report.goalMl * customCriticalThresholdRatio
        let dayTotals = report.buckets.map(\.totalEffectiveMl)
        let zeroCount = dayTotals.filter { $0 <= 0.1 }.count
        let belowCount = dayTotals.filter { $0 > 0.1 && $0 < thresholdMl }.count
        let healthyCount = dayTotals.filter { $0 >= thresholdMl }.count

        return VStack(alignment: .leading, spacing: 12) {
            Text("Critical Hydration Days")
                .font(.headline.weight(.bold))

            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("Low hydration below")
                        .font(.caption.weight(.medium))
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text(appState.formatVolume(thresholdMl))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                }
                Slider(value: $customCriticalThresholdRatio, in: 0.20...0.90, step: 0.05)
                    .tint(appState.accentColor)
            }

            criticalRow(color: .red, icon: "0.circle.fill", title: "Zero Intake", subtitle: "Days with nothing logged", count: zeroCount)
            criticalRow(color: .orange, icon: "exclamationmark.triangle.fill", title: "Below \(appState.formatVolume(thresholdMl))", subtitle: "Critically low hydration", count: belowCount)
            criticalRow(color: .green, icon: "checkmark.circle.fill", title: "\(appState.formatVolume(thresholdMl)) and above", subtitle: "Healthy hydration days", count: healthyCount)
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private func criticalRow(color: Color, icon: String, title: String, subtitle: String, count: Int) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: color, size: 32, iconSize: 15)
            VStack(alignment: .leading, spacing: 1) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(subtitle).font(.caption2).foregroundStyle(.secondary)
            }
            Spacer()
            Text("\(Int((Double(count) * chartReveal).rounded()))")
                .font(.headline.weight(.bold).monospacedDigit())
                .foregroundStyle(color)
                .contentTransition(.numericText())
        }
        .padding(.vertical, 2)
    }

    private var goalCompletionCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Goal Completion")
                .font(.headline.weight(.bold))

            HStack {
                Text("Total drunk").foregroundStyle(.secondary)
                Spacer()
                Text(appState.formatVolume(report.totalEffectiveMl)).fontWeight(.bold)
            }
            .font(.subheadline)

            HStack {
                Text("Total goal").foregroundStyle(.secondary)
                Spacer()
                Text(appState.formatVolume(report.periodTotalGoalMl)).fontWeight(.semibold)
            }
            .font(.subheadline)

            Divider()

            HStack {
                Text("Completion so far").fontWeight(.semibold)
                Spacer()
                Text("\(Int((Double(report.periodCompletionPercent) * chartReveal).rounded()))%")
                    .fontWeight(.bold)
                    .monospacedDigit()
                    .foregroundStyle(appState.accentColor)
                    .contentTransition(.numericText())
            }
            .font(.subheadline)

            GeometryReader { geo in
                let ratio = min(1.0, max(0.0, (Double(report.periodCompletionPercent) / 100.0) * chartReveal))
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.primary.opacity(0.08))
                    Capsule()
                        .fill(appState.accentColor.gradient)
                        .frame(width: ratio > 0.005 ? max(10, geo.size.width * ratio) : 0)
                }
            }
            .frame(height: 10)
        }
        .padding(16)
        .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .stroke(appState.accentColor.opacity(0.16), lineWidth: 1)
        )
    }

    private var selectedDrinkFilterName: String {
        guard let id = selectedDrinkFilterId else { return "All Drinks" }
        return appState.snapshot.allDrinks.first { $0.id == id }?.name ?? "All Drinks"
    }

    private func toDisplay(_ ml: Double) -> Double {
        engine.HydrationCalculator.shared.toDisplayVolume(
            volumeMl: ml,
            unitSystem: appState.snapshot.profile.unitSystem
        )
    }

    private static func rawFromRange(_ range: analytics.HistoryRange) -> String {
        switch range {
        case .DAY: "DAY"
        case .WEEK: "WEEK"
        case .MONTH: "MONTH"
        case .YEAR: "YEAR"
        @unknown default: "WEEK"
        }
    }

    private static func rangeFromRaw(_ raw: String) -> analytics.HistoryRange {
        switch raw {
        case "DAY": .DAY
        case "WEEK": .WEEK
        case "MONTH": .MONTH
        case "YEAR": .YEAR
        default: .WEEK
        }
    }
}

struct IdentifiableDrinkEntry: Identifiable {
    let entry: model.DrinkEntry
    var id: String { entry.id }
}

struct LoggedEntriesModal: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    let entries: [model.DrinkEntry]
    @State private var editingEntry: model.DrinkEntry? = nil

    private var liveEntries: [model.DrinkEntry] {
        // Observe snapshot revision so SwiftUI refreshes when an entry is edited or deleted
        _ = appState.snapshot.totalEntryCount
        return appState.kmpStore.entriesByIds(ids: entries.map(\.id))
    }

    var body: some View {
        NavigationStack {
            Group {
                if liveEntries.isEmpty {
                    ContentUnavailableView("No Logged Drinks", systemImage: "drop")
                } else {
                    List {
                        ForEach(liveEntries, id: \.id) { entry in
                            let drink = model.DefaultCatalog.shared.findDrink(
                                id: entry.drinkTypeId,
                                customDrinks: appState.snapshot.allDrinks
                            )
                            Button {
                                editingEntry = entry
                            } label: {
                                HStack(spacing: 12) {
                                    DrinkIconBadge(
                                        iconKey: drink.iconKey,
                                        color: Color(argbHex: entry.colorHex)
                                    )
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(entry.drinkName)
                                            .font(.subheadline.weight(.semibold))
                                            .foregroundStyle(.primary)
                                        Text(Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0).formatted(date: .abbreviated, time: .shortened))
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Text(appState.formatVolume(entry.volumeMl))
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.primary)
                                    Image(systemName: "chevron.right")
                                        .font(.caption2.weight(.semibold))
                                        .foregroundStyle(.tertiary)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                        .onDelete { offsets in
                            let current = liveEntries
                            let idsToDelete = offsets.compactMap { idx in
                                current.indices.contains(idx) ? current[idx].id : nil
                            }
                            for id in idsToDelete {
                                appState.deleteEntry(id: id)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Logged Drinks")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } }
            }
            .sheet(item: Binding<IdentifiableDrinkEntry?>(
                get: { editingEntry.map(IdentifiableDrinkEntry.init) },
                set: { editingEntry = $0?.entry }
            )) { wrapper in
                EditDrinkEntrySheet(entry: wrapper.entry)
            }
        }
    }
}

/// Interactive editor sheet triggered when tapping a logged drink entry on Daily History or Today's Log.
struct EditDrinkEntrySheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    let entry: model.DrinkEntry

    @State private var selectedDrinkId: String
    @State private var volumeMl: Double
    @State private var loggedDate: Date
    @State private var note: String
    @State private var showDeleteConfirm = false

    init(entry: model.DrinkEntry) {
        self.entry = entry
        _selectedDrinkId = State(initialValue: entry.drinkTypeId)
        _volumeMl = State(initialValue: max(15.0, entry.volumeMl))
        _loggedDate = State(initialValue: Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0))
        _note = State(initialValue: entry.note ?? "")
    }

    private var selectedDrink: model.DrinkType {
        model.DefaultCatalog.shared.findDrink(
            id: selectedDrinkId,
            customDrinks: appState.snapshot.allDrinks
        )
    }

    private var drinkColor: Color {
        Color(argbHex: selectedDrink.colorHex)
    }

    private var isMetric: Bool {
        appState.snapshot.profile.unitSystem == .METRIC_ML || appState.snapshot.profile.unitSystem == .METRIC_L
    }

    private var stepMl: Double {
        isMetric ? 25.0 : engine.HydrationCalculator.shared.ML_PER_US_OZ
    }

    private var quickPresetMlValues: [Double] {
        if isMetric {
            return [150, 250, 350, 500, 750, 1000]
        } else {
            let oz = engine.HydrationCalculator.shared.ML_PER_US_OZ
            return [4 * oz, 8 * oz, 12 * oz, 16 * oz, 20 * oz, 24 * oz]
        }
    }

    private var effectiveHydrationMl: Double {
        volumeMl * selectedDrink.hydrationFactor
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    // Hero summary card
                    VStack(spacing: 10) {
                        ZStack {
                            Circle()
                                .fill(drinkColor.opacity(0.16))
                                .frame(width: 72, height: 72)
                            OriginalDrinkIcon(iconKey: selectedDrink.iconKey, color: drinkColor, size: 36)
                        }

                        Text(selectedDrink.name)
                            .font(.title3.weight(.bold))

                        Text(appState.formatVolume(volumeMl))
                            .font(.system(size: 38, weight: .bold, design: .rounded).monospacedDigit())
                            .foregroundStyle(drinkColor)
                            .contentTransition(.numericText(value: volumeMl))

                        HStack(spacing: 8) {
                            Label(
                                "Hydration: \(appState.formatVolume(effectiveHydrationMl))",
                                systemImage: "drop.fill"
                            )
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(drinkColor)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(drinkColor.opacity(0.12), in: Capsule())

                            Text("\(Int((selectedDrink.hydrationFactor * 100).rounded()))% factor")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(Color.primary.opacity(0.06), in: Capsule())
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(20)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))

                    // Amount controls
                    VStack(alignment: .leading, spacing: 14) {
                        HStack {
                            Text("Amount")
                                .font(.headline.weight(.bold))
                            Spacer()
                            HStack(spacing: 10) {
                                Button {
                                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                    withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                        volumeMl = max(15.0, volumeMl - stepMl)
                                    }
                                } label: {
                                    Image(systemName: "minus")
                                        .font(.subheadline.weight(.bold))
                                        .frame(width: 34, height: 34)
                                        .background(Color.primary.opacity(0.08), in: Circle())
                                }
                                .buttonStyle(.plain)

                                Button {
                                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                    withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                        volumeMl = min(2000.0, volumeMl + stepMl)
                                    }
                                } label: {
                                    Image(systemName: "plus")
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.white)
                                        .frame(width: 34, height: 34)
                                        .background(drinkColor, in: Circle())
                                }
                                .buttonStyle(.plain)
                            }
                        }

                        Slider(value: $volumeMl, in: 30...1500, step: isMetric ? 10 : (engine.HydrationCalculator.shared.ML_PER_US_OZ * 0.5))
                            .tint(drinkColor)

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(quickPresetMlValues, id: \.self) { preset in
                                    let isSelected = abs(volumeMl - preset) < 8
                                    Button {
                                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                        withAnimation(.spring(response: 0.28, dampingFraction: 0.8)) {
                                            volumeMl = preset
                                        }
                                    } label: {
                                        Text(appState.formatVolume(preset))
                                            .font(.caption.weight(.bold))
                                            .foregroundStyle(isSelected ? .white : .primary)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 8)
                                            .background(
                                                isSelected ? AnyShapeStyle(drinkColor) : AnyShapeStyle(Color.primary.opacity(0.07)),
                                                in: Capsule()
                                            )
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    // Drink type picker
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Drink Type")
                            .font(.headline.weight(.bold))

                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 4), spacing: 12) {
                            ForEach(appState.snapshot.allDrinks, id: \.id) { drink in
                                let isChosen = drink.id == selectedDrinkId
                                let c = Color(argbHex: drink.colorHex)
                                Button {
                                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                    withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                                        selectedDrinkId = drink.id
                                    }
                                } label: {
                                    VStack(spacing: 6) {
                                        ZStack {
                                            Circle()
                                                .fill(isChosen ? c : c.opacity(0.14))
                                                .frame(width: 46, height: 46)
                                            OriginalDrinkIcon(
                                                iconKey: drink.iconKey,
                                                color: isChosen ? .white : c,
                                                size: 22,
                                                monochromeWhite: isChosen
                                            )
                                        }
                                        .overlay(
                                            Circle()
                                                .stroke(isChosen ? c.opacity(0.45) : .clear, lineWidth: 3)
                                                .padding(-3)
                                        )
                                        Text(drink.name)
                                            .font(.caption2.weight(isChosen ? .bold : .medium))
                                            .foregroundStyle(isChosen ? c : .primary)
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.75)
                                    }
                                    .frame(maxWidth: .infinity)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    // Time & Note
                    VStack(spacing: 12) {
                        DatePicker(
                            "Time Logged",
                            selection: $loggedDate,
                            displayedComponents: [.date, .hourAndMinute]
                        )
                        .font(.subheadline.weight(.semibold))

                        Divider()

                        HStack(spacing: 10) {
                            Image(systemName: "note.text")
                                .foregroundStyle(.secondary)
                            TextField("Note (optional)", text: $note)
                                .font(.subheadline)
                        }
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    // Delete Entry Button
                    Button(role: .destructive) {
                        showDeleteConfirm = true
                    } label: {
                        Label("Delete Drink Entry", systemImage: "trash")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color.red.opacity(0.12), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .foregroundStyle(.red)
                }
                .padding(18)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Edit Drink")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let trimmed = note.trimmingCharacters(in: .whitespacesAndNewlines)
                        appState.updateEntry(
                            id: entry.id,
                            volumeMl: volumeMl,
                            drinkTypeId: selectedDrinkId,
                            timestampEpochMs: Int64((loggedDate.timeIntervalSince1970 * 1000.0).rounded()),
                            note: trimmed.isEmpty ? nil : trimmed
                        )
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        dismiss()
                    }
                    .fontWeight(.bold)
                }
            }
            .confirmationDialog("Delete this drink entry?", isPresented: $showDeleteConfirm, titleVisibility: .visible) {
                Button("Delete", role: .destructive) {
                    appState.deleteEntry(id: entry.id)
                    dismiss()
                }
                Button("Cancel", role: .cancel) {}
            }
        }
    }
}

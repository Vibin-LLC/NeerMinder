import SwiftUI
import UniformTypeIdentifiers
import NeerMinderShared

// MARK: - 1. Reminders Screen (Sticky Top Timeline + Preview Card, Scrollable "Remind Me" & Below)

struct RemindersSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showAddTimePicker = false
    @State private var newTimeDate = Date()
    @State private var editingWindowKind: WindowPickerKind? = nil
    @State private var windowDraftDate = Date()

    private enum WindowPickerKind: Identifiable {
        case dayStart
        case dayEnd
        var id: String { self == .dayStart ? "start" : "end" }
        var title: String { self == .dayStart ? "Day Start" : "Day End" }
    }

    private var r: model.ReminderSettings { appState.snapshot.reminderSettings }
    private var profile: model.UserProfile { appState.snapshot.profile }
    private var goalMl: Double { appState.snapshot.goalBreakdown.totalGoalMl }

    private let presetTimes: [Int] = [
        30, 120, 210,
        300, 390, 480,
        570, 660, 750,
        840, 930, 1020,
        1110, 1200, 1290,
        1380
    ]

    private let intervalOptions: [Int32] = [15, 30, 45, 60, 90, 120]

    private var checkpoints: [reminders.WaterLevelCheckpoint] {
        reminders.ReminderPlanner.shared.computeWaterLevelCheckpoints(settings: r, goalMl: goalMl)
    }

    private var scheduledMinutes: [Int] {
        switch r.mode {
        case .FIXED_TIMES:
            return r.fixedTimesMinutesFromMidnight.map { Int($0) }.sorted()
        case .INTERVAL:
            let start = Int(r.startHour) * 60 + Int(r.startMinute)
            let end = Int(r.endHour) * 60 + Int(r.endMinute)
            let step = max(15, Int(r.intervalMinutes))
            var list: [Int] = []
            var t = start
            while t <= end {
                list.append(t)
                t += step
            }
            return list
        case .SMART_ADAPTIVE:
            return checkpoints.map { Int($0.minutesFromMidnight) }
        @unknown default:
            return []
        }
    }

    private var nextReminderLabel: String {
        let nowComps = Calendar.current.dateComponents([.hour, .minute], from: .now)
        let nowMin = (nowComps.hour ?? 8) * 60 + (nowComps.minute ?? 0)
        if let nextToday = scheduledMinutes.first(where: { $0 > nowMin }) {
            return formatMinutes(nextToday)
        }
        let firstTomorrow = scheduledMinutes.first ?? (Int(r.startHour) * 60 + Int(r.startMinute))
        return "Tomorrow \(formatMinutes(firstTomorrow))"
    }

    private var activeSubtitle: String {
        switch r.mode {
        case .FIXED_TIMES:
            return "\(scheduledMinutes.count) reminders a day · Next: \(nextReminderLabel)"
        case .INTERVAL:
            return "\(scheduledMinutes.count) reminders a day · Every \(r.intervalMinutes) min"
        case .SMART_ADAPTIVE:
            return "\(checkpoints.count) checkpoints · Next: \(nextReminderLabel)"
        @unknown default:
            return "\(scheduledMinutes.count) reminders a day"
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            // STICKY UPPER SECTION (Stays pinned while "Remind Me" & below scroll underneath!)
            stickyRemindersHeaderCard
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 12)
                .background(Color.neerCanvasBackground)
                .zIndex(2)

            Divider().opacity(0.4)

            // SCROLLABLE LOWER SECTION ("Remind Me" and everything below)
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    // Remind Me (3 visual mode selector cards with custom timeline illustrations!)
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Remind Me")
                            .font(.headline.weight(.bold))

                        HStack(spacing: 10) {
                            modeCard(mode: .FIXED_TIMES, title: "Set Times")
                            modeCard(mode: .INTERVAL, title: "Interval")
                            modeCard(mode: .SMART_ADAPTIVE, title: "Water Level")
                        }

                        Text(modeCaption)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }

                    // Mode-Specific Section (Set Times Grid | Interval Every + Day Start/End | Water Level Checkpoints Grid!)
                    switch r.mode {
                    case .FIXED_TIMES:
                        timesGridSection
                    case .INTERVAL:
                        intervalModeSection
                    case .SMART_ADAPTIVE:
                        waterLevelCheckpointsSection
                    @unknown default:
                        timesGridSection
                    }

                    // Days of Week Selector (S M T W T F S)
                    daysOfWeekSection

                    // Skip Reminders (Adapts "On Track" for Water Level vs "Goal Reached" for Set Times / Interval!)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Skip Reminders")
                            .font(.headline.weight(.bold))

                        VStack(spacing: 0) {
                            toggleRow(
                                icon: "checkmark.circle.fill",
                                color: appState.accentColor,
                                title: r.mode == .SMART_ADAPTIVE ? "On Track" : "Goal Reached",
                                subtitle: r.mode == .SMART_ADAPTIVE
                                    ? "Skip a checkpoint you've already reached."
                                    : "No more reminders today once you reach your goal.",
                                isOn: Binding(get: { r.pauseWhenGoalReached }, set: { save(pauseWhenGoalReached: $0) })
                            )
                            Divider().padding(.leading, 52)
                            toggleRow(
                                icon: "drop.fill",
                                color: appState.accentColor,
                                title: "Just Logged (snooze)",
                                subtitle: "No reminder for 30 min after you log a drink.",
                                isOn: Binding(get: { r.snoozeAfterLogEnabled }, set: { save(snoozeAfterLogEnabled: $0) })
                            )
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                    }

                    // Notifications (Messages Hub + Show Progress + Time Sensitive + Daily Summary)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Notifications")
                            .font(.headline.weight(.bold))

                        VStack(spacing: 0) {
                            NavigationLink {
                                NotificationMessagesHubView()
                            } label: {
                                HStack(spacing: 12) {
                                    DualToneIconBadge(systemName: "bubble.left.fill", primaryColor: appState.accentColor)
                                    Text("Messages")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if r.mode == .INTERVAL {
                                        Text("Advanced")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    Image(systemName: "chevron.right")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(.tertiary)
                                }
                                .padding(.vertical, 12)
                            }
                            .buttonStyle(.plain)

                            Divider().padding(.leading, 52)

                            NavigationLink {
                                NotificationSoundsSettingsView()
                            } label: {
                                HStack(spacing: 12) {
                                    DualToneIconBadge(systemName: "speaker.wave.2.fill", primaryColor: appState.accentColor)
                                    Text("Sounds")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    Text(NotificationSoundStore.shared.selectedOption.title)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    Image(systemName: "chevron.right")
                                        .font(.caption.weight(.semibold))
                                        .foregroundStyle(.tertiary)
                                }
                                .padding(.vertical, 12)
                            }
                            .buttonStyle(.plain)

                            Divider().padding(.leading, 52)

                            toggleRow(
                                icon: "chart.pie.fill",
                                color: appState.accentColor,
                                title: "Show Progress",
                                subtitle: "Each reminder shows how far along you are today.",
                                isOn: Binding(get: { r.showProgressInNotification }, set: { save(showProgressInNotification: $0) })
                            )
                            Divider().padding(.leading, 52)
                            toggleRow(
                                icon: "clock.badge.exclamationmark.fill",
                                color: appState.accentColor,
                                title: "Time Sensitive",
                                subtitle: "Reminders still show while a Focus is on.",
                                isOn: Binding(get: { r.timeSensitiveNotifications }, set: { save(timeSensitiveNotifications: $0) })
                            )
                            Divider().padding(.leading, 52)
                            toggleRow(
                                icon: "list.bullet.rectangle.portrait.fill",
                                color: appState.accentColor,
                                title: "Daily Summary",
                                subtitle: "Your last reminder of the day becomes a recap of how you did.",
                                isOn: Binding(get: { r.dailySummaryNotification }, set: { save(dailySummaryNotification: $0) })
                            )
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                    }

                    // Instant 3-Second Test Notification Button (Long-hold to preview NeerMojis & live character!)
                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        Task { await ReminderManager.shared.sendTestReminder(using: appState) }
                    } label: {
                        HStack {
                            Image(systemName: "bell.badge.waveform.fill")
                            Text("Send Test Reminder (3s)")
                        }
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(Color.neerBlueGlassCard, in: Capsule())
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.top, 16)
                .padding(.bottom, 32)
            }
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Reminders")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showAddTimePicker) {
            NavigationStack {
                DatePicker("Reminder Time", selection: $newTimeDate, displayedComponents: .hourAndMinute)
                    .datePickerStyle(.wheel)
                    .labelsHidden()
                    .navigationTitle("Add Reminder Time")
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAddTimePicker = false } }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Add") {
                                let comps = Calendar.current.dateComponents([.hour, .minute], from: newTimeDate)
                                let mins = (comps.hour ?? 8) * 60 + (comps.minute ?? 0)
                                var current = r.fixedTimesMinutesFromMidnight.map { Int($0) }
                                if !current.contains(mins) { current.append(mins) }
                                save(fixedTimes: current.sorted().map { Int32($0) })
                                showAddTimePicker = false
                            }
                        }
                    }
            }
            .presentationDetents([.fraction(0.35)])
        }
        .sheet(item: $editingWindowKind) { kind in
            NavigationStack {
                DatePicker(kind.title, selection: $windowDraftDate, displayedComponents: .hourAndMinute)
                    .datePickerStyle(.wheel)
                    .labelsHidden()
                    .navigationTitle(kind.title)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Cancel") { editingWindowKind = nil }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") {
                                let comps = Calendar.current.dateComponents([.hour, .minute], from: windowDraftDate)
                                let hr = Int32(comps.hour ?? 8)
                                let min = Int32(comps.minute ?? 0)
                                if kind == .dayStart {
                                    save(startHour: hr, startMinute: min)
                                } else {
                                    save(endHour: hr, endMinute: min)
                                }
                                editingWindowKind = nil
                            }
                            .fontWeight(.bold)
                        }
                    }
            }
            .presentationDetents([.fraction(0.36)])
        }
    }

    private var stickyRemindersHeaderCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 12) {
                DualToneIconBadge(systemName: "bell.fill", primaryColor: appState.accentColor, size: 36, iconSize: 17)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Reminders")
                        .font(.headline.weight(.bold))
                    Text(activeSubtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                Spacer()
                Toggle("", isOn: Binding(
                    get: { r.enabled },
                    set: { enabled in
                        save(enabled: enabled)
                        Task { if enabled { _ = await ReminderManager.shared.requestPermission() } }
                    }
                ))
                .labelsHidden()
                .tint(appState.accentColor)
            }

            // Adaptive 24-Hour Timeline Visualization (Set Times Dots | Interval Band | Water Level Stepped Curve!)
            VStack(spacing: 6) {
                Canvas { ctx, size in
                    let nowComps = Calendar.current.dateComponents([.hour, .minute], from: .now)
                    let nowFrac = CGFloat((nowComps.hour ?? 0) * 60 + (nowComps.minute ?? 0)) / 1440.0
                    let baselineY = size.height - 7

                    // Horizontal baseline
                    var base = Path()
                    base.move(to: CGPoint(x: 0, y: baselineY))
                    base.addLine(to: CGPoint(x: size.width, y: baselineY))
                    ctx.stroke(base, with: .color(.primary.opacity(0.10)), style: StrokeStyle(lineWidth: 2, lineCap: .round))

                    let startFrac = CGFloat(Int(r.startHour) * 60 + Int(r.startMinute)) / 1440.0
                    let endFrac = CGFloat(Int(r.endHour) * 60 + Int(r.endMinute)) / 1440.0

                    if r.mode == .INTERVAL {
                        // Soft blue shaded window band from Day Start to Day End (matching Interval screenshot!)
                        let x1 = startFrac * size.width
                        let x2 = max(x1 + 8, endFrac * size.width)
                        let band = RoundedRectangle(cornerRadius: 6).path(in: CGRect(x: x1, y: 4, width: x2 - x1, height: baselineY - 4))
                        ctx.fill(band, with: .color(appState.accentColor.opacity(0.14)))

                        for slot in scheduledMinutes {
                            let x = (CGFloat(slot) / 1440.0) * size.width
                            ctx.fill(Path(ellipseIn: CGRect(x: x - 3.5, y: baselineY - 3.5, width: 7, height: 7)), with: .color(appState.accentColor))
                        }
                    } else if r.mode == .SMART_ADAPTIVE {
                        // Blue Stepped Staircase Water-Level Curve (matching Water Level screenshot!)
                        let x1 = startFrac * size.width
                        let x2 = max(x1 + 8, endFrac * size.width)
                        let windowBg = RoundedRectangle(cornerRadius: 6).path(in: CGRect(x: x1, y: 4, width: x2 - x1, height: baselineY - 4))
                        ctx.fill(windowBg, with: .color(appState.accentColor.opacity(0.10)))

                        let cps = checkpoints
                        if !cps.isEmpty {
                            let topY: CGFloat = 8
                            let usableH = baselineY - topY
                            var stepPath = Path()
                            var areaPath = Path()
                            stepPath.move(to: CGPoint(x: 0, y: baselineY))
                            areaPath.move(to: CGPoint(x: 0, y: baselineY))

                            var prevY = baselineY
                            for cp in cps {
                                let x = (CGFloat(cp.minutesFromMidnight) / 1440.0) * size.width
                                let y = baselineY - usableH * (CGFloat(cp.targetPercent) / 100.0)
                                stepPath.addLine(to: CGPoint(x: x, y: prevY))
                                stepPath.addLine(to: CGPoint(x: x, y: y))
                                areaPath.addLine(to: CGPoint(x: x, y: prevY))
                                areaPath.addLine(to: CGPoint(x: x, y: y))
                                prevY = y
                            }
                            stepPath.addLine(to: CGPoint(x: size.width, y: prevY))
                            areaPath.addLine(to: CGPoint(x: size.width, y: prevY))
                            areaPath.addLine(to: CGPoint(x: size.width, y: baselineY))
                            areaPath.closeSubpath()

                            ctx.fill(areaPath, with: .color(appState.accentColor.opacity(0.18)))
                            ctx.stroke(stepPath, with: .color(appState.accentColor), style: StrokeStyle(lineWidth: 2.2, lineCap: .round, lineJoin: .round))

                            for cp in cps {
                                let x = (CGFloat(cp.minutesFromMidnight) / 1440.0) * size.width
                                let y = baselineY - usableH * (CGFloat(cp.targetPercent) / 100.0)
                                ctx.fill(Path(ellipseIn: CGRect(x: x - 3.5, y: y - 3.5, width: 7, height: 7)), with: .color(appState.accentColor))
                            }
                        }
                    } else {
                        // Set Times discrete scheduled dots
                        for slot in scheduledMinutes {
                            let x = (CGFloat(slot) / 1440.0) * size.width
                            let isFirst = formatMinutes(slot) == nextReminderLabel
                            let rDot: CGFloat = isFirst ? 5.0 : 3.5
                            if isFirst {
                                ctx.fill(Path(ellipseIn: CGRect(x: x - 8, y: baselineY - 8, width: 16, height: 16)), with: .color(appState.accentColor.opacity(0.24)))
                            }
                            ctx.fill(Path(ellipseIn: CGRect(x: x - rDot, y: baselineY - rDot, width: rDot * 2, height: rDot * 2)), with: .color(appState.accentColor))
                        }
                    }

                    // Orange current-time needle + cap dot
                    let nowX = max(2, min(size.width - 2, nowFrac * size.width))
                    var needle = Path()
                    needle.move(to: CGPoint(x: nowX, y: 12))
                    needle.addLine(to: CGPoint(x: nowX, y: baselineY + 3))
                    ctx.stroke(needle, with: .color(.orange), style: StrokeStyle(lineWidth: 2, lineCap: .round))
                    ctx.fill(Path(ellipseIn: CGRect(x: nowX - 3.5, y: 8.5, width: 7, height: 7)), with: .color(.orange))
                }
                .frame(height: 44)

                HStack {
                    Text("12 AM")
                    Spacer()
                    Text("6 AM")
                    Spacer()
                    Text("12 PM")
                    Spacer()
                    Text("6 PM")
                    Spacer()
                    Text("12 AM")
                }
                .font(.system(size: 10, weight: .medium))
                .foregroundStyle(.secondary)
            }

            // Next Reminder Preview Banner
            VStack(alignment: .leading, spacing: 6) {
                Text("Next reminder")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.secondary)

                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 9, style: .continuous)
                        .fill(appState.accentColor.gradient)
                        .frame(width: 34, height: 34)
                        .overlay {
                            Image(systemName: "drop.fill")
                                .font(.body)
                                .foregroundStyle(.white)
                        }

                    VStack(alignment: .leading, spacing: 2) {
                        HStack {
                            Text("NeerMinder").font(.caption.weight(.bold))
                            Spacer()
                            Text(nextReminderLabel).font(.caption2).foregroundStyle(.secondary)
                        }
                        Text("\(profile.displayName), time to drink more water!")
                            .font(.caption)
                            .foregroundStyle(.primary)
                            .lineLimit(2)
                    }

                    Circle()
                        .fill(appState.accentColor)
                        .frame(width: 28, height: 28)
                        .overlay {
                            Image(systemName: "drop.fill")
                                .font(.caption2)
                                .foregroundStyle(.white)
                        }
                        .overlay {
                            Circle().stroke(appState.accentColor.opacity(0.28), lineWidth: 3)
                        }
                }
                .padding(11)
                .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .shadow(color: appState.accentColor.opacity(0.08), radius: 10, y: 4)
    }

    private func modeCard(mode: model.ReminderMode, title: String) -> some View {
        let selected = r.mode == mode
        return Button {
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            withAnimation(.spring(response: 0.34, dampingFraction: 0.80)) {
                save(mode: mode)
            }
        } label: {
            VStack(spacing: 7) {
                modeMiniGraphic(mode: mode, selected: selected)
                    .frame(height: 44)
                    .frame(maxWidth: .infinity)
                    .background(
                        selected ? appState.accentColor.opacity(0.12) : Color.primary.opacity(0.04),
                        in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                    )

                Text(title)
                    .font(.caption.weight(selected ? .bold : .medium))
                    .foregroundStyle(selected ? appState.accentColor : .secondary)
            }
            .padding(8)
            .frame(maxWidth: .infinity)
            .background(
                selected ? Color.neerBlueGlassCard : Color(.secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 18, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(selected ? appState.accentColor : Color.primary.opacity(0.06), lineWidth: selected ? 2 : 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func modeMiniGraphic(mode: model.ReminderMode, selected: Bool) -> some View {
        let tint = selected ? appState.accentColor : appState.accentColor.opacity(0.75)
        return Canvas { ctx, size in
            let w = size.width
            let h = size.height
            switch mode {
            case .FIXED_TIMES:
                let y = h * 0.68
                var line = Path()
                line.move(to: CGPoint(x: w * 0.10, y: y))
                line.addLine(to: CGPoint(x: w * 0.90, y: y))
                ctx.stroke(line, with: .color(tint.opacity(0.25)), lineWidth: 1.5)
                for frac in [0.18, 0.36, 0.62, 0.82] as [CGFloat] {
                    ctx.fill(Path(ellipseIn: CGRect(x: w * frac - 3.5, y: y - 3.5, width: 7, height: 7)), with: .color(tint))
                }
                // Little stem + bell dot above 3rd point
                var stem = Path()
                stem.move(to: CGPoint(x: w * 0.62, y: y - 5))
                stem.addLine(to: CGPoint(x: w * 0.62, y: h * 0.28))
                ctx.stroke(stem, with: .color(tint), style: StrokeStyle(lineWidth: 1.4, dash: [2, 2]))
                ctx.fill(Path(ellipseIn: CGRect(x: w * 0.62 - 4, y: h * 0.16, width: 8, height: 8)), with: .color(tint))

            case .INTERVAL:
                let y = h * 0.72
                let xs: [CGFloat] = [0.18, 0.34, 0.50, 0.66, 0.82]
                for x in xs {
                    ctx.fill(Path(ellipseIn: CGRect(x: w * x - 3.5, y: y - 3.5, width: 7, height: 7)), with: .color(tint))
                }
                for i in 0..<(xs.count - 1) {
                    var bracket = Path()
                    bracket.move(to: CGPoint(x: w * xs[i], y: h * 0.50))
                    bracket.addLine(to: CGPoint(x: w * xs[i], y: h * 0.36))
                    bracket.addLine(to: CGPoint(x: w * xs[i + 1], y: h * 0.36))
                    bracket.addLine(to: CGPoint(x: w * xs[i + 1], y: h * 0.50))
                    ctx.stroke(bracket, with: .color(tint.opacity(0.65)), lineWidth: 1.3)
                }

            case .SMART_ADAPTIVE:
                let pts: [(CGFloat, CGFloat)] = [(0.14, 0.76), (0.34, 0.60), (0.56, 0.44), (0.76, 0.26)]
                var step = Path()
                var fill = Path()
                step.move(to: CGPoint(x: w * 0.08, y: h * 0.76))
                fill.move(to: CGPoint(x: w * 0.08, y: h * 0.86))
                fill.addLine(to: CGPoint(x: w * 0.08, y: h * 0.76))
                var py = h * 0.76
                for (fx, fy) in pts {
                    let x = w * fx
                    let y = h * fy
                    step.addLine(to: CGPoint(x: x, y: py))
                    step.addLine(to: CGPoint(x: x, y: y))
                    fill.addLine(to: CGPoint(x: x, y: py))
                    fill.addLine(to: CGPoint(x: x, y: y))
                    py = y
                }
                step.addLine(to: CGPoint(x: w * 0.92, y: py))
                fill.addLine(to: CGPoint(x: w * 0.92, y: py))
                fill.addLine(to: CGPoint(x: w * 0.92, y: h * 0.86))
                fill.closeSubpath()
                ctx.fill(fill, with: .color(tint.opacity(0.20)))
                ctx.stroke(step, with: .color(tint), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
                for (fx, fy) in pts {
                    ctx.fill(Path(ellipseIn: CGRect(x: w * fx - 3, y: h * fy - 3, width: 6, height: 6)), with: .color(tint))
                }
            @unknown default:
                break
            }
        }
    }

    private var modeCaption: String {
        switch r.mode {
        case .FIXED_TIMES: "Reminders at the times you choose."
        case .INTERVAL: "A reminder every so often between Day Start and Day End."
        case .SMART_ADAPTIVE: "Your goal is split into checkpoints through the day. At each one, you hear whether you're on track or behind."
        @unknown default: ""
        }
    }

    private var intervalModeSection: some View {
        let startMins = Int(r.startHour) * 60 + Int(r.startMinute)
        let endMins = Int(r.endHour) * 60 + Int(r.endMinute)

        return VStack(alignment: .leading, spacing: 12) {
            Text("Every")
                .font(.headline.weight(.bold))

            // Horizontal Interval Pill Selector (15 min | 30 min | 45 min | 60 min | 90 min | 120 min)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 4) {
                    ForEach(intervalOptions, id: \.self) { mins in
                        let selected = r.intervalMinutes == mins
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            save(intervalMinutes: mins)
                        } label: {
                            Text("\(mins) min")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(selected ? .white : .primary)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 9)
                                .background(selected ? appState.accentColor : Color.clear, in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(4)
                .background(Color(.secondarySystemGroupedBackground), in: Capsule())
                .overlay(Capsule().stroke(Color.primary.opacity(0.06), lineWidth: 1))
            }

            // Day Start & Day End Tappable Card
            VStack(spacing: 0) {
                windowTimeRow(icon: "sunrise.fill", title: "Day Start", minutes: startMins) {
                    openWindowPicker(.dayStart)
                }
                Divider().padding(.leading, 48)
                windowTimeRow(icon: "moon.stars.fill", title: "Day End", minutes: endMins) {
                    openWindowPicker(.dayEnd)
                }
            }
            .padding(.horizontal, 16)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

            Text("\(scheduledMinutes.count) reminders a day, every \(r.intervalMinutes) min from \(formatMinutes(startMins)) to \(formatMinutes(endMins)).")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }

    private var waterLevelCheckpointsSection: some View {
        let startMins = Int(r.startHour) * 60 + Int(r.startMinute)
        let endMins = Int(r.endHour) * 60 + Int(r.endMinute)
        let cps = checkpoints

        return VStack(alignment: .leading, spacing: 10) {
            Text("Checkpoints")
                .font(.headline.weight(.bold))

            VStack(spacing: 0) {
                windowTimeRow(icon: "sunrise.fill", title: "Day Start", minutes: startMins) {
                    openWindowPicker(.dayStart)
                }
                Divider().padding(.leading, 48)
                windowTimeRow(icon: "moon.stars.fill", title: "Day End", minutes: endMins) {
                    openWindowPicker(.dayEnd)
                }
                Divider().padding(.leading, 48)

                // Checkpoints Count Row with − | + Stepper
                HStack(spacing: 12) {
                    Image(systemName: "flag.2.crossed.fill")
                        .font(.subheadline)
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 24)
                    Text("Checkpoints")
                        .font(.subheadline.weight(.medium))
                    Spacer()
                    Text("\(r.waterLevelCheckpointCount)")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .padding(.trailing, 4)

                    HStack(spacing: 0) {
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            let next = max(2, Int(r.waterLevelCheckpointCount) - 1)
                            save(waterLevelCheckpointCount: Int32(next))
                        } label: {
                            Image(systemName: "minus")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(.primary)
                                .frame(width: 38, height: 30)
                        }
                        .buttonStyle(.plain)

                        Divider().frame(height: 16)

                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            let next = min(16, Int(r.waterLevelCheckpointCount) + 1)
                            save(waterLevelCheckpointCount: Int32(next))
                        } label: {
                            Image(systemName: "plus")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(.primary)
                                .frame(width: 38, height: 30)
                        }
                        .buttonStyle(.plain)
                    }
                    .background(Color.primary.opacity(0.07), in: Capsule())
                }
                .padding(.vertical, 12)

                // Live 4-Column Checkpoint Breakdown Grid (Time + % · oz)
                LazyVGrid(
                    columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 4),
                    spacing: 6
                ) {
                    ForEach(cps, id: \.index) { cp in
                        VStack(spacing: 2) {
                            Text(formatMinutes(Int(cp.minutesFromMidnight)))
                                .font(.system(size: 11, weight: .bold))
                                .foregroundStyle(.primary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.75)
                            Text("\(cp.targetPercent)% · \(appState.formatVolume(cp.targetMl))")
                                .font(.system(size: 9.5, weight: .medium))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.72)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .padding(.horizontal, 3)
                        .background(Color.primary.opacity(0.045), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                }
                .padding(.top, 4)
                .padding(.bottom, 14)
            }
            .padding(.horizontal, 16)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

            Text("Your \(appState.formatVolume(goalMl)) goal is split into \(cps.count) checkpoints from \(formatMinutes(startMins)) to \(formatMinutes(endMins)).")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }

    private func windowTimeRow(icon: String, title: String, minutes: Int, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon)
                    .font(.subheadline)
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(appState.accentColor)
                    .frame(width: 24)
                Text(title)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.primary)
                Spacer()
                Text(formatMinutes(minutes))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                Image(systemName: "chevron.right")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .padding(.vertical, 14)
        }
        .buttonStyle(.plain)
    }

    private func openWindowPicker(_ kind: WindowPickerKind) {
        var comps = Calendar.current.dateComponents([.year, .month, .day], from: .now)
        if kind == .dayStart {
            comps.hour = Int(r.startHour)
            comps.minute = Int(r.startMinute)
        } else {
            comps.hour = Int(r.endHour)
            comps.minute = Int(r.endMinute)
        }
        windowDraftDate = Calendar.current.date(from: comps) ?? .now
        editingWindowKind = kind
    }

    private var timesGridSection: some View {
        let selectedSet = Set(r.fixedTimesMinutesFromMidnight.map { Int($0) })
        let allDisplayed = Array(Set(presetTimes + Array(selectedSet))).sorted()

        return VStack(alignment: .leading, spacing: 10) {
            Text("Times")
                .font(.headline.weight(.bold))

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)], spacing: 9) {
                ForEach(allDisplayed, id: \.self) { mins in
                    let isOn = selectedSet.contains(mins)
                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        var updated = selectedSet
                        if isOn { updated.remove(mins) } else { updated.insert(mins) }
                        save(fixedTimes: updated.sorted().map { Int32($0) })
                    } label: {
                        Text(formatMinutes(mins))
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(isOn ? .white : .primary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(
                                isOn ? appState.accentColor : Color.primary.opacity(0.06),
                                in: Capsule()
                            )
                    }
                    .buttonStyle(.plain)
                }

                Button {
                    showAddTimePicker = true
                } label: {
                    Label("Add", systemImage: "plus")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(appState.accentColor)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .overlay(
                            Capsule().stroke(appState.accentColor.opacity(0.55), style: StrokeStyle(lineWidth: 1.2, dash: [4, 3]))
                        )
                }
                .buttonStyle(.plain)
            }
            .padding(14)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

            Text("Tap a time to turn it on or off.")
                .font(.caption)
                .foregroundStyle(.secondary)

            Button("Reset to Default Times", role: .destructive) {
                save(fixedTimes: [480, 570, 660, 750, 840, 930, 1020])
            }
            .font(.subheadline.weight(.semibold))
        }
    }

    private var daysOfWeekSection: some View {
        // Displayed Sun..Sat matching ISO 7, 1, 2, 3, 4, 5, 6
        let orderedDays: [(iso: Int, letter: String)] = [
            (7, "S"), (1, "M"), (2, "T"), (3, "W"), (4, "T"), (5, "F"), (6, "S")
        ]
        let activeSet = Set(r.activeDaysOfWeek.map { Int($0) })

        return VStack(alignment: .leading, spacing: 10) {
            Text("Days")
                .font(.headline.weight(.bold))

            HStack(spacing: 8) {
                ForEach(orderedDays, id: \.iso) { item in
                    let isOn = activeSet.contains(item.iso)
                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        var updated = activeSet
                        if isOn && updated.count > 1 { updated.remove(item.iso) } else { updated.insert(item.iso) }
                        save(activeDays: updated.sorted().map { Int32($0) })
                    } label: {
                        Text(item.letter)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(isOn ? .white : .primary)
                            .frame(maxWidth: .infinity)
                            .frame(height: 40)
                            .background(isOn ? appState.accentColor : Color.primary.opacity(0.08), in: Circle())
                    }
                    .buttonStyle(.plain)
                }
            }

            Text(activeSet.count == 7 ? "Reminders every day. Tap a day to give it a break." : "Active on \(activeSet.count) days a week.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
    }

    private func toggleRow(icon: String, color: Color, title: String, subtitle: String, isOn: Binding<Bool>) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: color)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(subtitle).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Toggle("", isOn: isOn)
                .labelsHidden()
                .tint(appState.accentColor)
        }
        .padding(.vertical, 8)
    }

    private func formatMinutes(_ total: Int) -> String {
        let h = (total / 60) % 24
        let m = total % 60
        let period = h >= 12 ? "PM" : "AM"
        let h12 = h % 12 == 0 ? 12 : h % 12
        return String(format: "%d:%02d %@", h12, m, period)
    }

    private func save(
        enabled: Bool? = nil,
        mode: model.ReminderMode? = nil,
        startHour: Int32? = nil,
        startMinute: Int32? = nil,
        endHour: Int32? = nil,
        endMinute: Int32? = nil,
        intervalMinutes: Int32? = nil,
        waterLevelCheckpointCount: Int32? = nil,
        fixedTimes: [Int32]? = nil,
        activeDays: [Int32]? = nil,
        pauseWhenGoalReached: Bool? = nil,
        snoozeAfterLogEnabled: Bool? = nil,
        showProgressInNotification: Bool? = nil,
        timeSensitiveNotifications: Bool? = nil,
        dailySummaryNotification: Bool? = nil
    ) {
        let updated = model.ReminderSettings(
            enabled: enabled ?? r.enabled,
            mode: mode ?? r.mode,
            startHour: startHour ?? r.startHour,
            startMinute: startMinute ?? r.startMinute,
            endHour: endHour ?? r.endHour,
            endMinute: endMinute ?? r.endMinute,
            intervalMinutes: intervalMinutes ?? r.intervalMinutes,
            waterLevelCheckpointCount: waterLevelCheckpointCount ?? r.waterLevelCheckpointCount,
            fixedTimesMinutesFromMidnight: fixedTimes ?? r.fixedTimesMinutesFromMidnight,
            activeDaysOfWeek: activeDays ?? r.activeDaysOfWeek,
            pauseWhenGoalReached: pauseWhenGoalReached ?? r.pauseWhenGoalReached,
            snoozeAfterLogMinutes: r.snoozeAfterLogMinutes,
            snoozeAfterLogEnabled: snoozeAfterLogEnabled ?? r.snoozeAfterLogEnabled,
            showProgressInNotification: showProgressInNotification ?? r.showProgressInNotification,
            timeSensitiveNotifications: timeSensitiveNotifications ?? r.timeSensitiveNotifications,
            dailySummaryNotification: dailySummaryNotification ?? r.dailySummaryNotification,
            soundKey: r.soundKey,
            disabledMessageIds: r.disabledMessageIds,
            customFirstMessages: r.customFirstMessages,
            customBelowMessages: r.customBelowMessages,
            customAboveMessages: r.customAboveMessages
        )
        appState.updateReminderSettings(updated)
        Task { await ReminderManager.shared.rescheduleReminders(using: appState) }
    }
}

// MARK: - 2. Profile Settings (Matching Profile settings.jpg + Activity Level Modal!)

struct ProfileGoalSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showActivityModal = false
    @State private var showWeightEditor = false
    @State private var showGenderPicker = false
    @State private var showWeatherPicker = false
    @State private var showCharactersSheet = false
    @State private var showNameAlert = false
    @State private var draftName = ""
    @State private var goalBarReveal: Double = 0.0

    private var profile: model.UserProfile { appState.snapshot.profile }
    private var goal: model.GoalBreakdown { appState.snapshot.goalBreakdown }

    private var weightDisplay: String {
        if profile.useMetricWeightKg {
            return "\(Int(profile.weightKg.rounded())) kg"
        } else {
            let lbs = Int((profile.weightKg / engine.HydrationCalculator.shared.KG_PER_LB).rounded())
            return "\(lbs) lbs"
        }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                // Character Hero + Name + Characters Pill
                VStack(spacing: 10) {
                    TiltLiquidVesselView(
                        progress: max(0.18, appState.snapshot.todaySummary.progressRatio),
                        style: profile.homeDisplayStyle,
                        silhouette: profile.silhouetteVariant,
                        characterId: profile.selectedCharacterId,
                        segments: appState.snapshot.todaySummary.segments,
                        accentColor: appState.accentColor
                    )
                    .frame(width: 96, height: 158)

                    Button {
                        draftName = profile.displayName
                        showNameAlert = true
                    } label: {
                        HStack(spacing: 6) {
                            Text(profile.displayName)
                                .font(.title2.weight(.bold))
                                .foregroundStyle(.primary)
                            Image(systemName: "pencil")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(appState.accentColor)
                        }
                    }
                    .buttonStyle(.plain)

                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        showCharactersSheet = true
                    } label: {
                        Label("Characters", systemImage: "person.crop.square.fill")
                            .font(.subheadline.weight(.semibold))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                            .background(Color(.secondarySystemGroupedBackground), in: Capsule())
                            .overlay(Capsule().stroke(Color.primary.opacity(0.08), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                // Recommended Goal | Manual Goal Segmented Picker
                Picker("Goal Mode", selection: Binding(
                    get: { profile.manualGoalMl != nil },
                    set: { isManual in
                        appState.updateProfile {
                            $0.updating(manualGoalMl: isManual ? Optional(goal.totalGoalMl) : Optional<Double>.none)
                        }
                    }
                )) {
                    Text("Recommended Goal").tag(false)
                    Text("Manual Goal").tag(true)
                }
                .pickerStyle(.segmented)

                // Your Daily Goal + Breakdown Card
                VStack(alignment: .leading, spacing: 14) {
                    Text("Your Daily Goal")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)

                    Text(appState.formatVolume(goal.totalGoalMl))
                        .font(.system(size: 42, weight: .bold, design: .rounded))
                        .foregroundStyle(appState.accentColor)

                    if let manual = profile.manualGoalMl {
                        Slider(
                            value: Binding(
                                get: { manual },
                                set: { v in appState.updateProfile { $0.updating(manualGoalMl: Optional(v)) } }
                            ),
                            in: 1000...5000,
                            step: 50
                        )
                        .tint(appState.accentColor)
                    } else {
                        Divider()
                        Text("Goal Breakdown")
                            .font(.subheadline.weight(.semibold))

                        GeometryReader { geo in
                            let total = max(1.0, goal.totalGoalMl)
                            let usableWidth = geo.size.width * goalBarReveal
                            HStack(spacing: 3) {
                                Capsule().fill(appState.accentColor)
                                    .frame(width: usableWidth * (goal.baseGoalMl / total))
                                if goal.activityBoostMl > 0 {
                                    Capsule().fill(Color.teal)
                                        .frame(width: usableWidth * (goal.activityBoostMl / total))
                                }
                                if goal.climateBoostMl > 0 {
                                    Capsule().fill(Color.orange)
                                        .frame(width: usableWidth * (goal.climateBoostMl / total))
                                }
                                if goal.lifeStageBoostMl > 0 {
                                    Capsule().fill(Color.pink)
                                        .frame(width: usableWidth * (goal.lifeStageBoostMl / total))
                                }
                            }
                        }
                        .frame(height: 10)
                        .onAppear {
                            goalBarReveal = 0.0
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
                                withAnimation(.spring(response: 0.72, dampingFraction: 0.84)) {
                                    goalBarReveal = 1.0
                                }
                            }
                        }

                        breakdownLine(color: appState.accentColor, label: "Baseline (\(weightDisplay))", value: appState.formatVolume(goal.baseGoalMl))
                        if goal.activityBoostMl > 0 {
                            breakdownLine(color: .teal, label: activityTitle(profile.activityLevel), value: "+\(appState.formatVolume(goal.activityBoostMl))")
                        }
                        if goal.climateBoostMl > 0 {
                            breakdownLine(color: .orange, label: climateTitle(profile.climateCondition), value: "+\(appState.formatVolume(goal.climateBoostMl))")
                        }
                        if goal.lifeStageBoostMl > 0 {
                            breakdownLine(color: .pink, label: "Life Stage Boost", value: "+\(appState.formatVolume(goal.lifeStageBoostMl))")
                        }
                    }
                }
                .padding(18)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                // About You 2x2 Card Grid
                VStack(alignment: .leading, spacing: 10) {
                    Text("About You")
                        .font(.headline.weight(.bold))

                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)], spacing: 12) {
                        aboutTile(icon: "person.fill", title: "Gender", value: genderTitle(profile.biologicalProfile)) {
                            showGenderPicker = true
                        }
                        aboutTile(icon: "scalemass.fill", title: "Weight", value: weightDisplay) {
                            showWeightEditor = true
                        }
                        aboutTile(icon: "figure.walk", title: "Activity Level", value: activityTitle(profile.activityLevel)) {
                            showActivityModal = true
                        }
                        aboutTile(icon: "cloud.sun.fill", title: "Weather", value: climateTitle(profile.climateCondition)) {
                            showWeatherPicker = true
                        }
                    }
                }

                // Use Local Weather + Health Sync Cards
                Toggle(isOn: Binding(
                    get: { profile.useDynamicWeatherGoal },
                    set: { v in appState.updateProfile { $0.updating(useDynamicWeatherGoal: v) } }
                )) {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "location.fill", primaryColor: appState.accentColor)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Use Local Weather").font(.subheadline.weight(.semibold))
                            Text("Adjusts your goal automatically when it's hot outside.")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                VStack(alignment: .leading, spacing: 8) {
                    Text("Apple Health Sync")
                        .font(.headline.weight(.bold))
                    Toggle(isOn: Binding(
                        get: { profile.useWorkoutGoalBoost },
                        set: { v in appState.updateProfile { $0.updating(useWorkoutGoalBoost: v) } }
                    )) {
                        HStack(spacing: 12) {
                            DualToneIconBadge(systemName: "flame.fill", primaryColor: appState.accentColor)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Adjust goal with burned calories").font(.subheadline.weight(.semibold))
                                Text("When burning calories, your body needs more fluids to stay hydrated.")
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                Text("Suggested water intake goal is an estimate based on your weight, activity and climate. Please consult your health provider for specific medical hydration needs.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, 4)
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Profile")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showNameAlert) {
            YourNameModalSheet(currentName: profile.displayName)
                .presentationDetents([.height(210)])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $showActivityModal) {
            ActivityLevelModalSheet()
                .presentationDetents([.fraction(0.72), .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $showWeightEditor) {
            NavigationStack {
                Form {
                    Stepper("Weight: \(weightDisplay)", value: Binding(
                        get: { profile.weightKg },
                        set: { v in appState.updateProfile { $0.updating(weightKg: v) } }
                    ), in: 30...220, step: 0.5)
                    Picker("Unit", selection: Binding(
                        get: { profile.useMetricWeightKg },
                        set: { v in appState.updateProfile { $0.updating(useMetricWeightKg: v) } }
                    )) {
                        Text("lbs").tag(false)
                        Text("kg").tag(true)
                    }
                    .pickerStyle(.segmented)
                }
                .navigationTitle("Weight")
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { showWeightEditor = false } } }
            }
            .presentationDetents([.fraction(0.35)])
        }
        .sheet(isPresented: $showGenderPicker) {
            GenderModalSheet()
                .presentationDetents([.medium, .large])
        }
        .sheet(isPresented: $showWeatherPicker) {
            WeatherModalSheet()
                .presentationDetents([.medium])
        }
        .sheet(isPresented: $showCharactersSheet) {
            CharacterSelectionSheet()
                .presentationDetents([.large])
        }
    }

    private func breakdownLine(color: Color, label: String, value: String) -> some View {
        HStack {
            Circle().fill(color).frame(width: 8, height: 8)
            Text(label).font(.subheadline)
            Spacer()
            Text(value).font(.subheadline.weight(.bold))
        }
    }

    private func aboutTile(icon: String, title: String, value: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Image(systemName: icon)
                        .font(.title3)
                        .symbolRenderingMode(.hierarchical)
                        .foregroundStyle(appState.accentColor)
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
                Spacer(minLength: 0)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                    Text(value)
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.78)
                }
            }
            .padding(14)
            .frame(maxWidth: .infinity, minHeight: 104, maxHeight: 104, alignment: .topLeading)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
        }
        .buttonStyle(.plain)
    }

    private func genderTitle(_ g: model.BiologicalProfile) -> String {
        switch g {
        case .MALE: return "Male"
        case .FEMALE:
            switch profile.lifeStage {
            case .PREGNANT: return "Pregnant"
            case .BREASTFEEDING: return "Breastfeeding"
            default: return "Female"
            }
        default: return "Other"
        }
    }

    private func activityTitle(_ a: model.ActivityLevel) -> String {
        switch a {
        case .SEDENTARY: "Sedentary"
        case .LIGHT: "Light Activity"
        case .MODERATE: "Moderately Active"
        case .ACTIVE: "Very Active"
        case .ATHLETE: "Athlete"
        @unknown default: "Moderately Active"
        }
    }

    private func climateTitle(_ c: model.ClimateCondition) -> String {
        switch c {
        case .COOL: "Cool"
        case .TEMPERATE: "Temperate"
        case .WARM: "Warm"
        case .HOT: "Hot"
        case .HUMID_HOT: "Humid & Hot"
        @unknown default: "Temperate"
        }
    }
}

/// Exact modal sheet matching `activity level setting.heic`!
struct ActivityLevelModalSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    private let options: [(model.ActivityLevel, String, String, String)] = [
        (.SEDENTARY, "figure.mind.and.body", "Sedentary", "Less than 30 minutes a day of intentional exercise"),
        (.LIGHT, "figure.stand", "Light Activity", "You do intentional exercise every day for at least 30 minutes"),
        (.MODERATE, "figure.walk", "Moderately Active", "Exercise every day equivalent to walking for at least 1 hour 45 minutes"),
        (.ACTIVE, "figure.run", "Very Active", "Exercise every day equivalent to briskly walking for at least 4 hours")
    ]

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Spacer()
                Text("Activity Level")
                    .font(.headline.weight(.bold))
                Spacer()
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 36, height: 36)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)
            }
            .padding(.top, 8)

            ScrollView(showsIndicators: false) {
                VStack(spacing: 12) {
                    ForEach(options, id: \.1) { level, icon, title, desc in
                        let selected = appState.snapshot.profile.activityLevel == level
                        Button {
                            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                            appState.updateProfile { current in
                                let resolvedChar = NeerAssetCatalog.resolvedCharacterId(
                                    currentCharacterId: current.selectedCharacterId,
                                    biologicalProfile: current.biologicalProfile,
                                    activityLevel: level
                                )
                                return current.updating(
                                    activityLevel: level,
                                    selectedCharacterId: resolvedChar
                                )
                            }
                            dismiss()
                        } label: {
                            HStack(spacing: 14) {
                                Image(systemName: icon)
                                    .font(.title)
                                    .symbolRenderingMode(.hierarchical)
                                    .foregroundStyle(selected ? appState.accentColor : .secondary)
                                    .frame(width: 40)

                                VStack(alignment: .leading, spacing: 4) {
                                    Text(title)
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(selected ? appState.accentColor : .primary)
                                        .fixedSize(horizontal: false, vertical: true)
                                    Text(desc)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .multilineTextAlignment(.leading)
                                        .lineLimit(nil)
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                                Spacer(minLength: 4)
                                if selected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(appState.accentColor)
                                }
                            }
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                selected ? Color.neerBlueGlassCard : Color(.secondarySystemGroupedBackground),
                                in: RoundedRectangle(cornerRadius: 22, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 22, style: .continuous)
                                    .stroke(selected ? appState.accentColor : Color.primary.opacity(0.06), lineWidth: selected ? 2 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.bottom, 12)
            }
        }
        .padding(18)
        .background(Color.neerCanvasBackground)
    }
}

// MARK: - 3. Units Screen (Matching unit setting screen.jpg!)

struct UnitsSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    private var profile: model.UserProfile { appState.snapshot.profile }
    private var summary: model.DailyHydrationSummary { appState.snapshot.todaySummary }

    private let unitChoices: [(model.UnitSystem, String)] = [
        (.US_OZ, "US Oz"),
        (.UK_OZ, "UK Oz"),
        (.METRIC_ML, "ml"),
        (.METRIC_L, "L"),
        (.US_PT, "US pt")
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Live Preview Card
                VStack(spacing: 16) {
                    HStack(spacing: 16) {
                        TiltLiquidVesselView(
                            progress: max(0.14, summary.progressRatio),
                            style: .SILHOUETTE,
                            silhouette: profile.silhouetteVariant,
                            characterId: profile.selectedCharacterId,
                            segments: summary.segments,
                            accentColor: appState.accentColor
                        )
                        .frame(width: 58, height: 110)

                        VStack(alignment: .leading, spacing: 6) {
                            Text("Today").font(.caption.weight(.bold)).foregroundStyle(appState.accentColor)
                            Text(appState.formatVolume(summary.totalEffectiveHydrationMl))
                                .font(.system(size: 32, weight: .bold, design: .rounded))
                            Text("of \(appState.formatVolume(summary.goalMl)) goal")
                                .font(.subheadline).foregroundStyle(.secondary)
                            ProgressView(value: min(1.0, max(0.14, summary.progressRatio)))
                                .tint(appState.accentColor)
                            Text("\(summary.progressPercent)% · \(appState.formatVolume(summary.remainingMl)) to go")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }

                    HStack(spacing: 16) {
                        sampleCupBubble(color: appState.accentColor, icon: "drop.fill", ml: 295.7)
                        sampleCupBubble(color: .orange, icon: "cup.and.saucer.fill", ml: 177.4)
                        sampleCupBubble(color: .green, icon: "takeoutbag.and.cup.and.straw.fill", ml: 295.7)
                    }
                }
                .padding(18)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))

                // Water Units Selector
                VStack(alignment: .leading, spacing: 8) {
                    Text("Water").font(.headline.weight(.bold))
                    Text("how amounts are shown in the app").font(.caption).foregroundStyle(.secondary)

                    VStack(spacing: 10) {
                        HStack(spacing: 6) {
                            ForEach(unitChoices, id: \.1) { unit, label in
                                let selected = profile.unitSystem == unit
                                let exStr = engine.HydrationCalculator.shared.formatVolume(
                                    volumeMl: 295.735,
                                    unitSystem: unit,
                                    includeUnit: true,
                                    twoDecimals: profile.showTwoDecimals
                                )
                                Button {
                                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                                    appState.updateProfile { $0.updating(unitSystem: unit) }
                                } label: {
                                    VStack(spacing: 4) {
                                        Text(label).font(.caption.weight(.bold))
                                        Text(exStr).font(.caption2).opacity(0.85)
                                    }
                                    .foregroundStyle(selected ? .white : .primary)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(
                                        selected ? appState.accentColor : Color.primary.opacity(0.06),
                                        in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    )
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        Text("Examples show a standard Water cup")
                            .font(.caption2).foregroundStyle(.secondary)
                    }
                    .padding(12)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                    Text("Switching never changes your goal or logs, only how they read on Home, History, widgets and reminders.")
                        .font(.caption).foregroundStyle(.secondary)
                }

                // Decimals
                VStack(alignment: .leading, spacing: 8) {
                    Text("Decimals").font(.headline.weight(.bold))
                    Text("how precisely you can type an amount").font(.caption).foregroundStyle(.secondary)

                    Toggle(isOn: Binding(
                        get: { profile.showTwoDecimals },
                        set: { v in appState.updateProfile { $0.updating(showTwoDecimals: v) } }
                    )) {
                        HStack(spacing: 12) {
                            Circle()
                                .fill(appState.accentColor.opacity(0.14))
                                .frame(width: 38, height: 38)
                                .overlay {
                                    Text(".00").font(.caption.weight(.bold)).foregroundStyle(appState.accentColor)
                                }
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Two Decimal Places").font(.subheadline.weight(.semibold))
                                Text("Log and show amounts like 0.85 oz").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Weight
                VStack(alignment: .leading, spacing: 8) {
                    Text("Weight").font(.headline.weight(.bold))
                    Text("how your weight is shown on your profile").font(.caption).foregroundStyle(.secondary)

                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "scalemass.fill", primaryColor: appState.accentColor, size: 38, iconSize: 18)
                        VStack(alignment: .leading, spacing: 2) {
                            let val = profile.useMetricWeightKg
                                ? "\(Int(profile.weightKg.rounded())) kg"
                                : "\(Int((profile.weightKg / engine.HydrationCalculator.shared.KG_PER_LB).rounded())) lbs"
                            Text(val).font(.headline.weight(.bold))
                            Text("From your profile").font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Picker("Weight Unit", selection: Binding(
                            get: { profile.useMetricWeightKg },
                            set: { v in appState.updateProfile { $0.updating(useMetricWeightKg: v) } }
                        )) {
                            Text("kg").tag(true)
                            Text("lbs").tag(false)
                        }
                        .pickerStyle(.segmented)
                        .frame(width: 112)
                    }
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Units")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func sampleCupBubble(color: Color, icon: String, ml: Double) -> some View {
        VStack(spacing: 3) {
            Image(systemName: icon).font(.callout).foregroundStyle(.white)
            Text(appState.formatVolume(ml))
                .font(.caption2.weight(.bold))
                .foregroundStyle(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
        .frame(width: 58, height: 58)
        .background(color.gradient, in: Circle())
    }
}

// MARK: - 4. Week Start Screen (Matching Week Start Setting.heic!)

struct WeekStartSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    private var profile: model.UserProfile { appState.snapshot.profile }

    private let days: [(iso: Int32, short: String, full: String)] = [
        (7, "Sun", "Sunday"), (1, "Mon", "Monday"), (2, "Tue", "Tuesday"),
        (3, "Wed", "Wednesday"), (4, "Thu", "Thursday"), (5, "Fri", "Friday"), (6, "Sat", "Saturday")
    ]

    private var startIdx: Int {
        days.firstIndex { $0.iso == profile.weekStartDayOfWeek } ?? 0
    }

    private var endDayName: String {
        days[(startIdx + 6) % 7].full
    }

    private var rotatedDays: [(iso: Int32, short: String, full: String)] {
        (0..<7).map { days[(startIdx + $0) % 7] }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 16) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Weeks run")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                        HStack(spacing: 8) {
                            Text(days[startIdx].full)
                                .font(.title2.weight(.bold))
                            Image(systemName: "arrow.right")
                                .foregroundStyle(.secondary)
                            Text(endDayName)
                                .font(.title2.weight(.bold))
                        }
                    }

                    // 7 Circular Day Picker Buttons
                    HStack(spacing: 6) {
                        ForEach(days, id: \.iso) { d in
                            let selected = profile.weekStartDayOfWeek == d.iso
                            Button {
                                HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                                appState.updateProfile { $0.updating(weekStartDayOfWeek: d.iso) }
                            } label: {
                                Text(d.short)
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(selected ? .white : .primary)
                                    .frame(maxWidth: .infinity)
                                    .frame(height: 40)
                                    .background(selected ? appState.accentColor : Color.primary.opacity(0.06), in: Circle())
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Divider()

                    // Live This Week in History Preview Bars
                    let report = appState.buildHistoryReport(
                        range: .WEEK,
                        anchorDayKey: appState.snapshot.todaySummary.dayKey
                    )
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("This week in History").font(.subheadline.weight(.bold))
                            Spacer()
                            Text(report.periodLabel).font(.caption).foregroundStyle(.secondary)
                        }

                        HStack(alignment: .bottom, spacing: 10) {
                            ForEach(Array(report.buckets.enumerated()), id: \.element.key) { idx, bucket in
                                let ratio = min(1.0, bucket.totalEffectiveMl / max(1.0, report.goalMl))
                                VStack(spacing: 6) {
                                    ZStack(alignment: .bottom) {
                                        Capsule()
                                            .fill(idx == 0 ? appState.accentColor.opacity(0.14) : Color.primary.opacity(0.06))
                                            .frame(width: 24, height: 74)
                                        Capsule()
                                            .fill(appState.accentColor.gradient)
                                            .frame(width: 16, height: max(ratio > 0 ? 12 : 0, 68 * ratio))
                                            .padding(.bottom, 3)
                                    }
                                    Text(rotatedDays[idx % 7].short)
                                        .font(.caption2.weight(idx == 0 ? .bold : .medium))
                                        .foregroundStyle(idx == 0 ? .primary : .secondary)
                                }
                                .frame(maxWidth: .infinity)
                            }
                        }
                    }
                }
                .padding(18)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))

                Text("History's week view, weekly summaries, and reminder day buttons all start on **\(days[startIdx].full)**.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .padding(.horizontal, 4)
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Week Start")
        .navigationBarTitleDisplayMode(.inline)
    }
}

// MARK: - 5. Day Reset Time Screen (Matching day reset setting.jpg — 100% Unlocked!)

struct DayResetSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    private var profile: model.UserProfile { appState.snapshot.profile }

    private let resetOptions: [(Int32, String)] = [
        (0, "Midnight"), (1, "1 AM"), (2, "2 AM"),
        (3, "3 AM"), (4, "4 AM"), (5, "5 AM")
    ]

    private var resetLabel: String {
        profile.dayResetHour == 0 ? "12:00 AM" : "\(profile.dayResetHour):00 AM"
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Live Visual Split Timeline Card
                VStack(alignment: .leading, spacing: 14) {
                    Text("Your day starts at").font(.caption).foregroundStyle(.secondary)
                    Text(resetLabel).font(.system(size: 32, weight: .bold, design: .rounded))

                    VStack(spacing: 8) {
                        Text(resetLabel)
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 4)
                            .background(appState.accentColor, in: Capsule())

                        HStack(spacing: 4) {
                            Text("Monday")
                                .font(.caption.weight(.semibold))
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 10)
                                .background(appState.accentColor.opacity(0.28), in: RoundedRectangle(cornerRadius: 12, style: .continuous))

                            HStack {
                                Image(systemName: "drop.fill").font(.caption2).foregroundStyle(appState.accentColor)
                                    .padding(5).background(.white, in: Circle())
                                Spacer()
                                Text("Tuesday").font(.caption.weight(.bold)).foregroundStyle(.white)
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .frame(maxWidth: .infinity)
                            .background(appState.accentColor, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }

                        HStack {
                            Text("12 PM"); Spacer(); Text("6 PM"); Spacer(); Text("Midnight"); Spacer(); Text("6 AM"); Spacer(); Text("12 PM")
                        }
                        .font(.system(size: 10)).foregroundStyle(.secondary)
                    }

                    let exampleDay = profile.dayResetHour >= 2 ? "Monday" : "Tuesday"
                    Text("A drink at 1:30 AM on Tuesday counts toward **\(exampleDay)**")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .center)
                }
                .padding(18)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))

                // Reset At Picker Grid
                VStack(alignment: .leading, spacing: 8) {
                    Text("Reset at").font(.headline.weight(.bold))
                    Text("when today's total starts again").font(.caption).foregroundStyle(.secondary)

                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                        ForEach(resetOptions, id: \.0) { hr, label in
                            let selected = profile.dayResetHour == hr
                            Button {
                                HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                                appState.updateProfile { $0.updating(dayResetHour: hr) }
                            } label: {
                                Text(label)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(selected ? .white : .primary)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 11)
                                    .background(selected ? appState.accentColor : Color.primary.opacity(0.06), in: Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // What It Changes
                VStack(alignment: .leading, spacing: 8) {
                    Text("What it changes").font(.headline.weight(.bold))
                    Text("earlier days keep the reset they had").font(.caption).foregroundStyle(.secondary)

                    VStack(spacing: 12) {
                        infoRow(icon: "iphone", title: "Home, widgets and watch", subtitle: "Today's total starts again at \(resetLabel.lowercased())")
                        Divider()
                        infoRow(icon: "calendar", title: "History and streaks", subtitle: "Days split at \(resetLabel.lowercased()) from today on")
                        Divider()
                        infoRow(icon: "bell.fill", title: "Reminders", subtitle: "Your reminder times don't change")
                        Divider()
                        infoRow(icon: "heart.text.square.fill", title: "Apple Health", subtitle: "Still counts days from midnight")
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Day Reset Time")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func infoRow(icon: String, title: String, subtitle: String) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: appState.accentColor)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(subtitle).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
        }
    }
}

// MARK: - 6. Backup & Export Screen (Matching backup-export-setting.jpg!)

struct BackupExportSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showRestoreImporter = false
    @State private var showWhatsInBackup = false
    @State private var statusBanner: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Backup Card
                VStack(alignment: .leading, spacing: 8) {
                    Text("Backup").font(.headline.weight(.bold))
                    Text("all your data in one file you keep").font(.caption).foregroundStyle(.secondary)

                    VStack(spacing: 12) {
                        ShareLink(item: appState.kmpStore.exportBackupJson()) {
                            Text("Back Up Now")
                                .font(.headline.weight(.bold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 14)
                                .background(appState.accentColor.gradient, in: Capsule())
                        }

                        Text("Makes one file you can save to Files or AirDrop")
                            .font(.caption)
                            .foregroundStyle(.secondary)

                        Divider()

                        DisclosureGroup("What's in a Backup", isExpanded: $showWhatsInBackup) {
                            Text("Includes your profile, daily goal, custom cups, drink types, reminders, and every logged drink.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.top, 4)
                        }
                        .font(.subheadline.weight(.medium))
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }

                // Export Card
                VStack(alignment: .leading, spacing: 8) {
                    Text("Export").font(.headline.weight(.bold))
                    Text("your history as a file to open or share").font(.caption).foregroundStyle(.secondary)

                    VStack(spacing: 0) {
                        ShareLink(item: appState.kmpStore.exportCsv()) {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "tablecells.fill", primaryColor: appState.accentColor)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Export to CSV").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                                    Text("A spreadsheet, one row per drink").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                            }
                            .padding(.vertical, 10)
                        }
                        Divider().padding(.leading, 44)
                        ShareLink(item: appState.kmpStore.exportBackupJson()) {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "doc.text.fill", primaryColor: appState.accentColor)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Export to JSON").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                                    Text("Complete structured hydration archive").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                            }
                            .padding(.vertical, 10)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 6)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Restore / Import WaterMinder CSV Dashed Box
                VStack(alignment: .leading, spacing: 8) {
                    Text("Restore or Import").font(.headline.weight(.bold))
                    Text("bring back a backup or import WaterMinder CSV").font(.caption).foregroundStyle(.secondary)

                    Button {
                        showRestoreImporter = true
                    } label: {
                        HStack(spacing: 14) {
                            DualToneIconBadge(systemName: "doc.badge.plus", primaryColor: appState.accentColor, size: 42, iconSize: 19)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Choose Backup or CSV File")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(.primary)
                                Text("Browse Files, iCloud Drive or AirDrop")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                        }
                        .padding(16)
                        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .stroke(Color.primary.opacity(0.18), style: StrokeStyle(lineWidth: 1.2, dash: [6, 4]))
                        )
                    }
                    .buttonStyle(.plain)

                    if let statusBanner {
                        Text(statusBanner)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.green)
                            .padding(.top, 4)
                    }
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Backup & Export")
        .navigationBarTitleDisplayMode(.inline)
        .fileImporter(
            isPresented: $showRestoreImporter,
            allowedContentTypes: [.json, .commaSeparatedText, .plainText]
        ) { result in
            if case .success(let url) = result, url.startAccessingSecurityScopedResource() {
                defer { url.stopAccessingSecurityScopedResource() }
                if let raw = try? String(contentsOf: url, encoding: .utf8) {
                    if raw.trimmingCharacters(in: .whitespacesAndNewlines).hasPrefix("{") {
                        let ok = appState.kmpStore.importBackupJson(rawJson: raw)
                        appState.refresh()
                        statusBanner = ok ? "Backup restored successfully!" : "Could not read backup file."
                    } else {
                        let count = appState.importWaterMinderCsv(raw)
                        statusBanner = "Imported \(count) drink entries from CSV!"
                    }
                }
            }
        }
    }
}

// MARK: - 7. Advanced Screen (Matching Advanced Setting.jpg!)

struct AdvancedSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showEraseConfirm = false

    private var profile: model.UserProfile { appState.snapshot.profile }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                // Safety: Overhydration Alert + Live Preview
                VStack(alignment: .leading, spacing: 8) {
                    Text("Safety").font(.headline.weight(.bold))
                    Text("a heads-up when you drink a lot in a short time").font(.caption).foregroundStyle(.secondary)

                    VStack(alignment: .leading, spacing: 12) {
                        Toggle(isOn: Binding(
                            get: { profile.overhydrationAlertEnabled },
                            set: { v in appState.updateProfile { $0.updating(overhydrationAlertEnabled: v) } }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Overhydration Alert").font(.subheadline.weight(.semibold))
                                Text("Warns you on Home if you drink over \(appState.formatVolume(profile.overhydrationHourlyLimitMl)) in an hour")
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(appState.accentColor)

                        Text("Preview").font(.caption2.weight(.semibold)).foregroundStyle(.secondary)

                        HStack(spacing: 10) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .foregroundStyle(.orange)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Overhydration Warning").font(.caption.weight(.bold))
                                Text("You've consumed \(appState.formatVolume(profile.overhydrationHourlyLimitMl + 60)) in the last hour.")
                                    .font(.caption2).foregroundStyle(.secondary)
                            }
                            Spacer()
                        }
                        .padding(12)
                        .background(Color.primary.opacity(0.05), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    Text("Drinking a lot very fast can lower the salt in your blood (hyponatremia).")
                        .font(.caption).foregroundStyle(.secondary)
                }

                // Feel: Haptics & Water Haptics
                VStack(alignment: .leading, spacing: 8) {
                    Text("Feel").font(.headline.weight(.bold))
                    Text("vibrations as you tap and log drinks").font(.caption).foregroundStyle(.secondary)

                    VStack(spacing: 0) {
                        Toggle(isOn: Binding(
                            get: { profile.hapticsEnabled },
                            set: { v in appState.updateProfile { $0.updating(hapticsEnabled: v) } }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Haptics").font(.subheadline.weight(.semibold))
                                Text("Taps, pouring water, bubbles, and reminders").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)

                        Divider()

                        Toggle(isOn: Binding(
                            get: { profile.waterHapticsEnabled },
                            set: { v in appState.updateProfile { $0.updating(waterHapticsEnabled: v) } }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Water Haptics").font(.subheadline.weight(.semibold))
                                Text("Feel the water pour in and the bubbles pop.").font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)
                    }
                    .padding(.horizontal, 16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }

                // Privacy (Zero Telemetry Forever)
                VStack(alignment: .leading, spacing: 8) {
                    Text("Privacy").font(.headline.weight(.bold))
                    Text("NeerMinder collects zero analytics or tracking data").font(.caption).foregroundStyle(.secondary)

                    VStack(alignment: .leading, spacing: 8) {
                        privacyOffRow("Analytics & Telemetry")
                        privacyOffRow("Ad Trackers")
                        privacyOffRow("Third-Party Data Sharing")
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }

                // Your History: Erase History Comparison Card
                VStack(alignment: .leading, spacing: 8) {
                    Text("Your History").font(.headline.weight(.bold))
                    Text("every drink you've logged so far").font(.caption).foregroundStyle(.secondary)

                    VStack(alignment: .leading, spacing: 14) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Erase History").font(.subheadline.weight(.bold))
                            Text("Removes drink logs from this device").font(.caption).foregroundStyle(.secondary)
                        }

                        HStack(alignment: .top, spacing: 10) {
                            VStack(alignment: .leading, spacing: 5) {
                                Text("Erased").font(.caption.weight(.bold))
                                eraseBullet("Drink logs", isErased: true)
                                eraseBullet("Goal history", isErased: true)
                                eraseBullet("Daily notes", isErased: true)
                                eraseBullet("Streaks", isErased: true)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.primary.opacity(0.04), in: RoundedRectangle(cornerRadius: 14, style: .continuous))

                            VStack(alignment: .leading, spacing: 5) {
                                Text("Kept").font(.caption.weight(.bold))
                                eraseBullet("Profile and goal", isErased: false)
                                eraseBullet("Cups and drinks", isErased: false)
                                eraseBullet("Reminders", isErased: false)
                                eraseBullet("All settings", isErased: false)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color.primary.opacity(0.04), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        }

                        Divider()

                        NavigationLink {
                            BackupExportSettingsView()
                        } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Back Up First").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                                    Text("Save a copy in Backup & Export").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                            }
                        }

                        Divider()

                        Button("Erase History...", role: .destructive) {
                            showEraseConfirm = true
                        }
                        .font(.subheadline.weight(.semibold))
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    Text("This can't be undone")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Advanced")
        .navigationBarTitleDisplayMode(.inline)
        .alert("Erase All Hydration History?", isPresented: $showEraseConfirm) {
            Button("Erase History", role: .destructive) {
                appState.eraseAllHistory()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("All drink logs and streaks will be permanently removed. Your profile, goal, cups, and reminders will be kept.")
        }
    }

    private func privacyOffRow(_ title: String) -> some View {
        HStack {
            Text(title).font(.subheadline)
            Spacer()
            Text("Off Forever").font(.caption.weight(.semibold)).foregroundStyle(.green)
        }
    }

    private func eraseBullet(_ text: String, isErased: Bool) -> some View {
        HStack(spacing: 6) {
            Image(systemName: isErased ? "xmark" : "checkmark")
                .font(.caption2.weight(.bold))
                .foregroundStyle(isErased ? .red : appState.accentColor)
            Text(text).font(.caption).foregroundStyle(.secondary)
        }
    }
}

// MARK: - 8. My Cups, Drink Types, Home Look, Theme Look & Custom Drink Creator

struct MyCupsSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showAddCup = false
    @State private var cupName = ""
    @State private var cupVolumeMl: Double = 355.0

    var body: some View {
        List {
            Section("Quick Cups (Shown in the + wheel)") {
                ForEach(appState.snapshot.cups, id: \.id) { cup in
                    HStack(spacing: 12) {
                        DrinkIconBadge(
                            iconKey: cup.iconKey,
                            color: appState.accentColor
                        )
                        VStack(alignment: .leading) {
                            Text(cup.name).font(.body.weight(.medium))
                            Text(appState.formatVolume(cup.volumeMl))
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                    .deleteDisabled(appState.snapshot.cups.count <= 1)
                }
                .onDelete { offsets in
                    let cups = appState.snapshot.cups
                    guard cups.count > 1 else { return }
                    let maxRemovable = cups.count - 1
                    let ids = offsets
                        .compactMap { cups.indices.contains($0) ? cups[$0].id : nil }
                        .prefix(maxRemovable)
                    for id in ids {
                        appState.deleteCupPreset(id: id)
                    }
                }
            }
        }
        .navigationTitle("My Cups")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { showAddCup = true } label: { Image(systemName: "plus") }
            }
        }
        .sheet(isPresented: $showAddCup) {
            NavigationStack {
                Form {
                    TextField("Cup Name (e.g. Yeti Tumbler)", text: $cupName)
                    VStack(alignment: .leading) {
                        Text("Size: \(appState.formatVolume(cupVolumeMl))")
                        Slider(value: $cupVolumeMl, in: 60...1500, step: 15)
                    }
                }
                .navigationTitle("Add Cup")
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showAddCup = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            let cup = model.CupPreset(
                                id: "cup_\(UUID().uuidString.prefix(8))",
                                name: cupName.trimmingCharacters(in: .whitespacesAndNewlines),
                                volumeMl: cupVolumeMl,
                                iconKey: "tumbler",
                                defaultDrinkTypeId: "water",
                                sortOrder: Int32(appState.snapshot.cups.count)
                            )
                            appState.saveCupPreset(cup)
                            cupName = ""
                            showAddCup = false
                        }
                        .disabled(cupName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }
}

// HomeLookSettingsView now lives in HomeScreenSettingsView.swift with full layout, fill, and motion controls.

struct ThemeLookSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var currentIconName: String? = UIApplication.shared.alternateIconName
    private var profile: model.UserProfile { appState.snapshot.profile }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Appearance")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    Picker("Theme", selection: Binding(
                        get: { profile.themeMode },
                        set: { v in appState.updateProfile { $0.updating(themeMode: v) } }
                    )) {
                        Text("System").tag(model.AppThemeMode.SYSTEM)
                        Text("Light").tag(model.AppThemeMode.LIGHT)
                        Text("Dark").tag(model.AppThemeMode.DARK)
                    }
                    .pickerStyle(.segmented)
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // App Icon Switcher (Classic Clean Drop + Original Realistic Crystal Glass)
                VStack(alignment: .leading, spacing: 10) {
                    Text("App Icon")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    HStack(spacing: 12) {
                        appIconOptionCard(
                            iconName: nil,
                            previewAsset: "neerminder_app_icon",
                            title: "Classic Drop",
                            subtitle: "Clean & modern"
                        )
                        appIconOptionCard(
                            iconName: "AppIconGlass",
                            previewAsset: "neerminder_app_icon_glass",
                            title: "Crystal Glass",
                            subtitle: "Realistic glass"
                        )
                    }
                }

                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Accent Color")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.secondary)
                        Spacer()
                        Text(NeerMinderAppState.displayName(for: profile.accentPalette))
                            .font(.caption.weight(.bold))
                            .foregroundStyle(appState.accentColor)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(appState.accentColor.opacity(0.14), in: Capsule())
                    }
                    .padding(.horizontal, 4)

                    AccentColorPaletteGrid(selected: profile.accentPalette) { palette in
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) {
                            appState.updateProfile { $0.updating(accentPalette: palette) }
                        }
                    }
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Theme")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            currentIconName = UIApplication.shared.alternateIconName
        }
    }

    private func appIconOptionCard(
        iconName: String?,
        previewAsset: String,
        title: String,
        subtitle: String
    ) -> some View {
        let isSelected = currentIconName == iconName
        return Button {
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            guard UIApplication.shared.supportsAlternateIcons else { return }
            UIApplication.shared.setAlternateIconName(iconName) { error in
                if error == nil {
                    DispatchQueue.main.async {
                        currentIconName = iconName
                    }
                }
            }
        } label: {
            VStack(spacing: 8) {
                Image(previewAsset)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 60, height: 60)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .shadow(color: .black.opacity(0.16), radius: 5, y: 2)

                VStack(spacing: 2) {
                    HStack(spacing: 4) {
                        if isSelected {
                            Image(systemName: "checkmark.circle.fill")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(appState.accentColor)
                        }
                        Text(title)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.primary)
                    }
                    Text(subtitle)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 14)
            .frame(maxWidth: .infinity)
            .background(
                isSelected ? appState.accentColor.opacity(0.10) : Color(.secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(isSelected ? appState.accentColor : Color.primary.opacity(0.08), lineWidth: isSelected ? 2 : 1)
            )
        }
        .buttonStyle(.plain)
    }
}

struct CustomDrinkCreatorSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    @State private var name: String = ""
    @State private var hydrationFactor: Double = 0.90
    @State private var caffeinePer100Ml: Double = 0.0
    @State private var alcoholAbv: Double = 0.0

    var body: some View {
        NavigationStack {
            Form {
                TextField("Drink Name (e.g. Matcha Latte)", text: $name)
                VStack(alignment: .leading) {
                    Text("Water Equivalency: \(Int((hydrationFactor * 100).rounded()))%")
                    Slider(value: $hydrationFactor, in: -1.0...1.25, step: 0.05)
                }
                Stepper("Caffeine: \(Int(caffeinePer100Ml)) mg / 100ml", value: $caffeinePer100Ml, in: 0...300, step: 10)
                Stepper("Alcohol ABV: \(String(format: "%.1f%%", alcoholAbv))", value: $alcoholAbv, in: 0...60, step: 0.5)
            }
            .navigationTitle("New Custom Drink")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let id = "custom_\(UUID().uuidString.prefix(8))"
                        let drink = model.DrinkType(
                            id: id,
                            name: name.trimmingCharacters(in: .whitespacesAndNewlines),
                            category: .CUSTOM,
                            hydrationFactor: hydrationFactor,
                            colorHex: 0xFF14B8A6,
                            iconKey: "cup",
                            caffeineMgPer100Ml: caffeinePer100Ml,
                            alcoholAbvPercent: alcoholAbv,
                            isCustom: true,
                            isArchived: false
                        )
                        appState.saveCustomDrink(drink)
                        dismiss()
                    }
                    .disabled(name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
    }
}

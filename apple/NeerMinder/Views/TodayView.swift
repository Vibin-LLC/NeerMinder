import SwiftUI
import NeerMinderShared

struct TodayView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var motion = MotionTiltManager()

    private var isPadLayout: Bool { horizontalSizeClass == .regular }

    var onOpenHistory: () -> Void = {}

    @State private var showQuickCupsMenu = false
    @State private var isPressingPlus = false
    @State private var isDragSelecting = false
    @State private var hoveredBubbleId: String? = nil
    @State private var holdOpenTask: Task<Void, Never>? = nil
    @State private var showOtherDrinks = false
    @State private var showNLSheet = false
    @State private var showTodayLogsSheet = false
    @State private var showCharacterSheet = false
    @State private var showTipJarSheet = false
    @State private var progressAppeared: Bool = {
        #if DEBUG
        ProcessInfo.processInfo.arguments.contains(where: { $0.hasPrefix("--screenshot-screen=") })
        #else
        false
        #endif
    }()

    @AppStorage("neer_home_layout", store: NeerMinderAppGroup.defaults) private var homeLayout = "default"
    @AppStorage("neer_home_water_fill", store: NeerMinderAppGroup.defaults) private var waterFillMode = "one_color"
    @AppStorage("neer_home_water_level_indicator", store: NeerMinderAppGroup.defaults) private var waterLevelIndicator = false
    @AppStorage("neer_home_show_calendar", store: NeerMinderAppGroup.defaults) private var showCalendar = true
    @AppStorage("neer_home_show_share", store: NeerMinderAppGroup.defaults) private var showShareButton = true
    @AppStorage("neer_home_voice_in_menu", store: NeerMinderAppGroup.defaults) private var voiceInMenu = true
    @AppStorage("neer_home_shake_undo", store: NeerMinderAppGroup.defaults) private var shakeToUndo = false
    @AppStorage("neer_home_fill_from_bottom", store: NeerMinderAppGroup.defaults) private var fillFromBottom = false

    /// Expected hydration fraction right now based on Day Start -> Day End reminder window.
    private var expectedTimeOfDayProgress: Double {
        let r = appState.snapshot.reminderSettings
        let comps = Calendar.current.dateComponents([.hour, .minute], from: .now)
        let nowMin = Double((comps.hour ?? 12) * 60 + (comps.minute ?? 0))
        let startMin = Double(Int(r.startHour) * 60 + Int(r.startMinute))
        let endMin = max(startMin + 60.0, Double(Int(r.endHour) * 60 + Int(r.endMinute)))
        return min(1.0, max(0.0, (nowMin - startMin) / (endMin - startMin)))
    }

    private var activeFillSegments: [model.DrinkColorSegment] {
        switch waterFillMode {
        case "by_type":
            return summary.segments
        case "by_time":
            let hour = Calendar.current.component(.hour, from: .now)
            let hex: Int64 = hour < 12 ? 0xFF38BDF8 : (hour < 17 ? 0xFF2563EB : 0xFF6366F1)
            return [model.DrinkColorSegment(
                drinkTypeId: "time",
                drinkName: "Hydration",
                colorHex: hex,
                effectiveHydrationMl: summary.totalEffectiveHydrationMl,
                rawVolumeMl: summary.totalEffectiveHydrationMl,
                shareOfIntake: 1.0
            )]
        default:
            return []
        }
    }

    private static let voiceBubbleId = "__voice_log__"
    private static let cupOrbitAngles: [Double] = [-150, -90, -30, 30]
    private static let voiceOrbitAngle: Double = 150
    private static let orbitRadius: CGFloat = 92

    private var summary: model.DailyHydrationSummary { appState.snapshot.todaySummary }
    private var profile: model.UserProfile { appState.snapshot.profile }
    private var overhydration: model.OverhydrationStatus { appState.snapshot.overhydrationStatus }

    var body: some View {
        ZStack {
            // Subtle ice-blue tinted Liquid Glass backdrop
            LinearGradient(
                colors: [
                    Color.neerCanvasBackground,
                    Color(.systemBackground)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            ZStack(alignment: .top) {
                VStack(spacing: 14) {
                    if overhydration.severity != .NONE, let msg = overhydration.message {
                        overhydrationBanner(message: msg)
                            .frame(maxWidth: isPadLayout ? 620 : .infinity)
                            .padding(.horizontal, 18)
                            .padding(.top, isPadLayout ? 80 : 76)
                            .transition(.move(edge: .top).combined(with: .opacity))
                    }

                    Spacer(minLength: isPadLayout ? 20 : 12)

                    // Properly proportioned original character / vessel with true 360° gravity tilt, pour physics & optional Water Level Indicator!
                    ZStack {
                        TiltLiquidVesselView(
                            progress: summary.progressRatio,
                            style: homeLayout == "ring" ? .RINGS : (profile.homeDisplayStyle == .RINGS ? .SILHOUETTE : profile.homeDisplayStyle),
                            silhouette: profile.silhouetteVariant,
                            characterId: profile.selectedCharacterId,
                            segments: activeFillSegments,
                            accentColor: appState.accentColor,
                            tiltAngle: profile.tiltPhysicsEnabled ? motion.tiltAngle : 0.0,
                            splashEnergy: motion.splashEnergy,
                            enable360Physics: profile.tiltPhysicsEnabled,
                            gravityX: motion.gravityX,
                            gravityY: motion.gravityY,
                            userAccelX: motion.userAccelX,
                            userAccelY: motion.userAccelY,
                            pourTrigger: fillFromBottom ? 0 : appState.splashTrigger,
                            pourColor: Color(argbHex: appState.lastLoggedDrinkColorHex)
                        )

                        if waterLevelIndicator && homeLayout != "ring" {
                            GeometryReader { geo in
                                let y = geo.size.height * (1.0 - expectedTimeOfDayProgress)
                                HStack(spacing: 4) {
                                    Path { p in
                                        p.move(to: CGPoint(x: 0, y: 0))
                                        p.addLine(to: CGPoint(x: geo.size.width - 42, y: 0))
                                    }
                                    .stroke(appState.accentColor.opacity(0.75), style: StrokeStyle(lineWidth: 1.8, dash: [4, 4]))
                                    .frame(height: 2)

                                    Text("\(Int((expectedTimeOfDayProgress * 100).rounded()))%")
                                        .font(.system(size: 10, weight: .bold, design: .rounded))
                                        .foregroundStyle(appState.accentColor)
                                        .padding(.horizontal, 5)
                                        .padding(.vertical, 2)
                                        .background(.ultraThinMaterial, in: Capsule())
                                }
                                .position(x: geo.size.width / 2, y: min(geo.size.height - 14, max(14, y)))
                            }
                            .allowsHitTesting(false)
                        }
                    }
                    .frame(maxWidth: isPadLayout ? 360 : 250, maxHeight: isPadLayout ? 560 : 440)
                    .contentShape(Rectangle())
                    .onTapGesture {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        withAnimation(.spring(response: 0.38, dampingFraction: 0.76)) {
                            showQuickCupsMenu.toggle()
                        }
                    }
                    .contextMenu {
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            showCharacterSheet = true
                        } label: {
                            Label("Change Character", systemImage: "person.crop.square.fill")
                        }
                    }

                    Spacer(minLength: 8)

                    // Exact height reservation for the floating actionControlsRow above the blur veil
                    Color.clear
                        .frame(height: 66)
                        .padding(.bottom, 8)

                    // Progress Footer (tap to inspect today's log)
                    progressFooter
                        .frame(maxWidth: isPadLayout ? 640 : .infinity)
                        .padding(.horizontal, 20)
                        .padding(.bottom, isPadLayout ? 22 : 14)
                        .contentShape(Rectangle())
                        .onTapGesture {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            showTodayLogsSheet = true
                        }
                }

                // Floating top controls (date badge top-left, action stack top-right) so adding side buttons never shrinks the center character
                topBar
                    .padding(.horizontal, isPadLayout ? 28 : 18)
                    .padding(.top, isPadLayout ? 14 : 6)
            }
            .blur(radius: showQuickCupsMenu ? 8 : 0)
            .animation(.easeOut(duration: 0.22), value: showQuickCupsMenu)

            // Clean light tap-to-dismiss veil ONLY behind the buttons (never covers the + button or orbital cups!)
            if showQuickCupsMenu {
                Color(.systemBackground)
                    .opacity(0.42)
                    .ignoresSafeArea()
                    .transition(.opacity)
                    .onTapGesture {
                        withAnimation(.spring(response: 0.32, dampingFraction: 0.82)) {
                            showQuickCupsMenu = false
                        }
                    }
                    .zIndex(5)
            }

            // Razor-sharp unblurred + / × button, ≡ button & orbital quick-cup bubbles layered ABOVE the veil!
            VStack(spacing: 14) {
                Spacer(minLength: 0)

                actionControlsRow
                    .padding(.bottom, 8)

                // Invisible mirror of progressFooter so actionControlsRow aligns pixel-identically
                progressFooter
                    .padding(.horizontal, 20)
                    .padding(.bottom, 14)
                    .opacity(0)
                    .allowsHitTesting(false)
            }
            .zIndex(10)
        }
        .onAppear {
            motion.start(enabled: profile.tiltPhysicsEnabled)
            if !progressAppeared {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.05) {
                    withAnimation(.spring(response: 0.80, dampingFraction: 0.82)) {
                        progressAppeared = true
                    }
                }
            }
        }
        .onDisappear {
            motion.stop()
        }
        .onChange(of: profile.tiltPhysicsEnabled) { _, enabled in
            if enabled { motion.start(enabled: true) } else { motion.stop() }
        }
        .onChange(of: appState.splashTrigger) { _, _ in
            motion.triggerSplash()
            if summary.goalMet {
                HapticsManager.shared.playGoalCelebration(enabled: profile.hapticsEnabled)
            } else {
                HapticsManager.shared.playPourSplash(enabled: profile.hapticsEnabled && profile.waterHapticsEnabled)
            }
            if overhydration.severity != .NONE {
                HapticsManager.shared.playOverhydrationWarning(enabled: profile.hapticsEnabled)
            }
            Task {
                await ReminderManager.shared.rescheduleReminders(using: appState)
                await CloudKitSharingManager.shared.publishMyProgress(from: appState.snapshot)
            }
        }
        .fullScreenCover(isPresented: $showOtherDrinks) {
            LogDrinkSheet(onOpenSmartVoice: {
                showOtherDrinks = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                    showNLSheet = true
                }
            })
        }
        .fullScreenCover(isPresented: $showNLSheet) {
            NaturalLanguageSheet()
        }
        .sheet(isPresented: $showTodayLogsSheet) {
            TodayEntriesDrawer()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
        .sheet(isPresented: $showCharacterSheet) {
            CharacterSelectionSheet()
                .presentationDetents([.large])
        }
        .sheet(isPresented: $showTipJarSheet) {
            NavigationStack {
                TipJarView()
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) {
                            Button("Done") { showTipJarSheet = false }
                                .fontWeight(.semibold)
                        }
                    }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: .neerminderDeviceDidShake)) { _ in
            guard shakeToUndo, appState.snapshot.canUndo else { return }
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            appState.undoLastLog()
        }
    }

    private var actionControlsRow: some View {
        HStack(spacing: 20) {
            // Balanced leading spacer so the central + button stays centered opposite the ≡ button
            Color.clear
                .frame(width: 44, height: 44)
                .allowsHitTesting(false)

            // Central + <-> × button with Press-Hold-Drag-Release radial selection AND classic tap toggle!
            ZStack {
                Circle()
                    .fill(appState.accentColor.gradient)
                    .frame(width: 66, height: 66)
                    .glassEffect(.regular.interactive(), in: .circle)
                    .shadow(color: appState.accentColor.opacity(0.34), radius: 12, y: 5)

                Image(systemName: "plus")
                    .font(.system(size: 28, weight: .bold))
                    .foregroundStyle(.white)
                    .rotationEffect(.degrees(showQuickCupsMenu ? 45 : 0))
            }
            .scaleEffect(isPressingPlus && !showQuickCupsMenu ? 0.92 : 1.0)
            .animation(.spring(response: 0.24, dampingFraction: 0.72), value: isPressingPlus)
            .contentShape(Circle())
            .accessibilityLabel(showQuickCupsMenu ? "Close quick add menu" : "Quick add cups — tap or hold and slide to log")
            .accessibilityAddTraits(.isButton)
            .gesture(
                DragGesture(minimumDistance: 0, coordinateSpace: .local)
                    .onChanged { value in
                        handlePlusDragChanged(value)
                    }
                    .onEnded { value in
                        handlePlusDragEnded(value)
                    }
            )
            .overlay(alignment: .center) {
                radialOrbitBubbles
            }

            // Hamburger button -> Other Drinks (fades away cleanly when radial wheel is open so zero overlap!)
            Button {
                HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                showOtherDrinks = true
            } label: {
                Image(systemName: "line.3.horizontal")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(.primary)
                    .frame(width: 44, height: 44)
                    .glassEffect(.regular.interactive(), in: .circle)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Other drinks")
            .opacity(showQuickCupsMenu ? 0 : 1)
            .scaleEffect(showQuickCupsMenu ? 0.7 : 1.0)
            .allowsHitTesting(!showQuickCupsMenu)
        }
    }

    /// 5 symmetric orbital bubbles anchored directly on the center of the `+` button:
    /// Supports both classic tap-to-open AND one-fluid-gesture long-press -> drag -> release!
    private var radialOrbitBubbles: some View {
        let cups = Array(appState.snapshot.cups.prefix(4))
        let cupAngles = Self.cupOrbitAngles
        let voiceAngle = Self.voiceOrbitAngle
        let radius = Self.orbitRadius

        return ZStack {
            // Live floating selection preview pill above the wheel while dragging (stays readable even when thumb covers the bubble!)
            if isDragSelecting, let labelText = hoveredSelectionLabel(cups: cups) {
                Text(labelText)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.primary)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .glassEffect(.regular, in: .capsule)
                    .shadow(color: .black.opacity(0.12), radius: 8, y: 3)
                    .offset(y: -158)
                    .allowsHitTesting(false)
                    .transition(.scale(scale: 0.85).combined(with: .opacity))
            }

            ForEach(Array(cups.enumerated()), id: \.element.id) { idx, cup in
                let rad = cupAngles[idx % cupAngles.count] * .pi / 180.0
                let dx = showQuickCupsMenu ? CGFloat(cos(rad)) * radius : 0
                let dy = showQuickCupsMenu ? CGFloat(sin(rad)) * radius : 0
                let drink = model.DefaultCatalog.shared.findDrink(
                    id: cup.defaultDrinkTypeId,
                    customDrinks: appState.snapshot.allDrinks
                )
                let bubbleColor = Color(argbHex: drink.colorHex)
                let isHovered = hoveredBubbleId == cup.id
                let someoneElseHovered = hoveredBubbleId != nil && !isHovered

                Button {
                    logQuickCup(cup)
                    withAnimation(.spring(response: 0.32, dampingFraction: 0.80)) {
                        showQuickCupsMenu = false
                    }
                } label: {
                    VStack(spacing: 3) {
                        OriginalDrinkIcon(
                            iconKey: cup.iconKey,
                            color: .white,
                            size: 24,
                            monochromeWhite: true
                        )
                        Text(appState.formatVolume(cup.volumeMl))
                            .font(.system(size: 11.5, weight: .bold, design: .rounded))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.72)
                    }
                    .frame(width: 66, height: 66)
                    .background(bubbleColor.gradient, in: Circle())
                    .glassEffect(.regular.interactive(), in: .circle)
                    .overlay {
                        if isHovered {
                            Circle()
                                .stroke(Color.white, lineWidth: 3.5)
                        }
                    }
                    .shadow(
                        color: bubbleColor.opacity(isHovered ? 0.58 : 0.32),
                        radius: isHovered ? 16 : 10,
                        y: isHovered ? 6 : 4
                    )
                }
                .buttonStyle(.plain)
                .offset(x: dx, y: dy)
                .scaleEffect(showQuickCupsMenu ? (isHovered ? 1.26 : (someoneElseHovered ? 0.90 : 1.0)) : 0.25)
                .opacity(showQuickCupsMenu ? (someoneElseHovered ? 0.68 : 1.0) : 0.0)
                .zIndex(isHovered ? 5 : 1)
                .allowsHitTesting(showQuickCupsMenu && !isDragSelecting)
                .animation(
                    .spring(response: 0.32, dampingFraction: 0.72).delay(showQuickCupsMenu && !isDragSelecting ? Double(idx) * 0.025 : 0),
                    value: showQuickCupsMenu
                )
                .animation(.spring(response: 0.22, dampingFraction: 0.68), value: hoveredBubbleId)
            }

            // Voice Log orbital bubble at lower-left (150°) — controlled by Home Screen → Voice Log in Menu
            if voiceInMenu {
                let voiceRad = voiceAngle * .pi / 180.0
                let voiceHovered = hoveredBubbleId == Self.voiceBubbleId
                let otherThanVoiceHovered = hoveredBubbleId != nil && !voiceHovered

                Button {
                    withAnimation(.spring(response: 0.30, dampingFraction: 0.80)) {
                        showQuickCupsMenu = false
                    }
                    showNLSheet = true
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: "mic.fill")
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundStyle(.white)
                        Text("Voice Log")
                            .font(.system(size: 9.5, weight: .bold))
                            .foregroundStyle(.white)
                    }
                    .frame(width: 66, height: 66)
                    .background(appState.accentColor.gradient, in: Circle())
                    .glassEffect(.regular.interactive(), in: .circle)
                    .overlay {
                        if voiceHovered {
                            Circle()
                                .stroke(Color.white, lineWidth: 3.5)
                        }
                    }
                    .shadow(
                        color: appState.accentColor.opacity(voiceHovered ? 0.58 : 0.32),
                        radius: voiceHovered ? 16 : 10,
                        y: voiceHovered ? 6 : 4
                    )
                }
                .buttonStyle(.plain)
                .offset(
                    x: showQuickCupsMenu ? CGFloat(cos(voiceRad)) * radius : 0,
                    y: showQuickCupsMenu ? CGFloat(sin(voiceRad)) * radius : 0
                )
                .scaleEffect(showQuickCupsMenu ? (voiceHovered ? 1.26 : (otherThanVoiceHovered ? 0.90 : 1.0)) : 0.25)
                .opacity(showQuickCupsMenu ? (otherThanVoiceHovered ? 0.68 : 1.0) : 0.0)
                .zIndex(voiceHovered ? 5 : 1)
                .allowsHitTesting(showQuickCupsMenu && !isDragSelecting)
                .animation(
                    .spring(response: 0.32, dampingFraction: 0.72).delay(showQuickCupsMenu && !isDragSelecting ? 0.10 : 0),
                    value: showQuickCupsMenu
                )
                .animation(.spring(response: 0.22, dampingFraction: 0.68), value: hoveredBubbleId)
            }
        }
    }

    // MARK: - Press-Hold-Drag-Release Radial Pie Gesture Engine

    private func handlePlusDragChanged(_ value: DragGesture.Value) {
        let dx = value.location.x - 33.0
        let dy = value.location.y - 33.0
        let distFromCenter = hypot(dx, dy)

        if !isPressingPlus {
            isPressingPlus = true
            // If wheel isn't open yet, holding for 190ms automatically fans it open in drag-select mode!
            if !showQuickCupsMenu {
                holdOpenTask?.cancel()
                holdOpenTask = Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(190))
                    guard !Task.isCancelled, isPressingPlus, !showQuickCupsMenu else { return }
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    isDragSelecting = true
                    withAnimation(.spring(response: 0.34, dampingFraction: 0.74)) {
                        showQuickCupsMenu = true
                    }
                }
            }
        }

        // Fast swipe-out (> 20pt from center) also fans open immediately without waiting for the 190ms hold!
        if !showQuickCupsMenu && distFromCenter > 20.0 {
            holdOpenTask?.cancel()
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            isDragSelecting = true
            withAnimation(.spring(response: 0.34, dampingFraction: 0.74)) {
                showQuickCupsMenu = true
            }
        }

        // If user dragged while menu is already open, enter drag-select mode so sliding still works!
        if showQuickCupsMenu && !isDragSelecting && distFromCenter > 28.0 {
            isDragSelecting = true
        }

        if showQuickCupsMenu && isDragSelecting {
            let nextHover = hitTestRadialBubble(dx: dx, dy: dy)
            if nextHover != hoveredBubbleId {
                if nextHover != nil {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                }
                withAnimation(.spring(response: 0.22, dampingFraction: 0.70)) {
                    hoveredBubbleId = nextHover
                }
            }
        }
    }

    private func handlePlusDragEnded(_ value: DragGesture.Value) {
        holdOpenTask?.cancel()
        holdOpenTask = nil
        isPressingPlus = false

        if isDragSelecting {
            let chosen = hoveredBubbleId
            isDragSelecting = false
            hoveredBubbleId = nil

            withAnimation(.spring(response: 0.30, dampingFraction: 0.80)) {
                showQuickCupsMenu = false
            }

            if let chosen {
                if chosen == Self.voiceBubbleId {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    showNLSheet = true
                } else if let cup = appState.snapshot.cups.prefix(4).first(where: { $0.id == chosen }) {
                    logQuickCup(cup)
                }
            }
        } else {
            // Classic quick tap behavior on + / ×
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            withAnimation(.spring(response: 0.38, dampingFraction: 0.74)) {
                showQuickCupsMenu.toggle()
            }
        }
    }

    private func hitTestRadialBubble(dx: CGFloat, dy: CGFloat) -> String? {
        let distFromCenter = hypot(dx, dy)
        // Center dead-zone (over ×) or dragged way off screen -> cancel selection
        guard distFromCenter >= 38.0, distFromCenter <= 185.0 else { return nil }

        let cups = Array(appState.snapshot.cups.prefix(4))
        var bestId: String? = nil
        var bestDist: CGFloat = 64.0 // Generous thumb-friendly capture radius

        for (idx, cup) in cups.enumerated() {
            let rad = Self.cupOrbitAngles[idx % Self.cupOrbitAngles.count] * .pi / 180.0
            let bx = CGFloat(cos(rad)) * Self.orbitRadius
            let by = CGFloat(sin(rad)) * Self.orbitRadius
            let d = hypot(dx - bx, dy - by)
            if d < bestDist {
                bestDist = d
                bestId = cup.id
            }
        }

        if voiceInMenu {
            let vRad = Self.voiceOrbitAngle * .pi / 180.0
            let vDist = hypot(dx - CGFloat(cos(vRad)) * Self.orbitRadius, dy - CGFloat(sin(vRad)) * Self.orbitRadius)
            if vDist < bestDist {
                bestId = Self.voiceBubbleId
            }
        }
        return bestId
    }

    private func hoveredSelectionLabel(cups: [model.CupPreset]) -> String? {
        guard let hoveredBubbleId else { return nil }
        if hoveredBubbleId == Self.voiceBubbleId {
            return "Voice Log"
        }
        guard let cup = cups.first(where: { $0.id == hoveredBubbleId }) else { return nil }
        let drink = model.DefaultCatalog.shared.findDrink(
            id: cup.defaultDrinkTypeId,
            customDrinks: appState.snapshot.allDrinks
        )
        return "\(drink.name) · \(appState.formatVolume(cup.volumeMl))"
    }

    private var topBar: some View {
        HStack(alignment: .top) {
            if showCalendar {
                // Liquid Glass Date Badge — tapping opens History screen!
                VStack(alignment: .center, spacing: 5) {
                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        onOpenHistory()
                    } label: {
                        VStack(spacing: 0) {
                            Text(Date.now.formatted(.dateTime.day()))
                                .font(.title2.weight(.bold))
                                .foregroundStyle(.primary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)

                            Text(Date.now.formatted(.dateTime.weekday(.wide)))
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 3.5)
                                .background(appState.accentColor.gradient)
                        }
                        .frame(width: 60)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .glassEffect(.regular.interactive(), in: .rect(cornerRadius: 14))
                        .shadow(color: appState.accentColor.opacity(0.10), radius: 8, y: 3)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Open hydration history")

                    TimelineView(.periodic(from: .now, by: 30)) { ctx in
                        Text(ctx.date.formatted(date: .omitted, time: .shortened))
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(width: 60)
                            .minimumScaleFactor(0.8)
                            .lineLimit(1)
                    }
                }
            }

            Spacer()

            // Crisp, properly sized top-right glass buttons (Smart Log + optional Share)
            VStack(spacing: 10) {
                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    showNLSheet = true
                } label: {
                    Image(systemName: "sparkles")
                        .font(.system(size: 17, weight: .semibold))
                        .symbolRenderingMode(.hierarchical)
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 42, height: 42)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Smart voice and text log")

                if showShareButton {
                    ShareLink(
                        item: "I'm at \(summary.progressPercent)% (\(appState.formatVolume(summary.totalEffectiveHydrationMl)) / \(appState.formatVolume(summary.goalMl))) of my daily hydration goal in NeerMinder! 💧"
                    ) {
                        Image(systemName: "square.and.arrow.up")
                            .font(.system(size: 16, weight: .semibold))
                            .symbolRenderingMode(.hierarchical)
                            .foregroundStyle(.primary)
                            .frame(width: 42, height: 42)
                            .glassEffect(.regular.interactive(), in: .circle)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Share today's progress")
                }

                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    showTipJarSheet = true
                } label: {
                    Image(systemName: "heart.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(.pink)
                        .frame(width: 42, height: 42)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Open Tip Jar")
            }
        }
    }

    private func overhydrationBanner(message: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .symbolRenderingMode(.multicolor)
            Text(message)
                .font(.caption.weight(.medium))
                .foregroundStyle(.primary)
                .multilineTextAlignment(.leading)
            Spacer(minLength: 0)
        }
        .padding(11)
        .background(.orange.opacity(0.14), in: RoundedRectangle(cornerRadius: 15, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 15, style: .continuous)
                .stroke(.orange.opacity(0.32), lineWidth: 1)
        )
    }

    private var progressFooter: some View {
        let displayProgress = progressAppeared ? summary.progressRatio : 0.0
        let displayVolume = progressAppeared ? summary.totalEffectiveHydrationMl : 0.0
        let displayPercent = progressAppeared ? summary.progressPercent : 0

        return VStack(spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                Text("\(appState.formatVolume(displayVolume)) • \(displayPercent)%")
                    .font(.title3.weight(.bold).monospacedDigit())
                    .contentTransition(.numericText())
                Spacer()
                Text(summary.goalMet ? "Goal Reached!" : "Remaining: \(appState.formatVolume(summary.remainingMl))")
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(summary.goalMet ? .green : .secondary)
            }

            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(Color.neerBlueGlassCard)
                    Capsule()
                        .fill(
                            LinearGradient(
                                colors: [appState.accentColor.opacity(0.82), appState.accentColor],
                                startPoint: .leading,
                                endPoint: .trailing
                            )
                        )
                        .frame(width: displayProgress > 0.002 ? max(8, geo.size.width * min(1.0, displayProgress)) : 0)
                        .animation(.spring(response: 0.72, dampingFraction: 0.82), value: displayProgress)
                }
            }
            .frame(height: 11)
        }
    }

    private func logQuickCup(_ cup: model.CupPreset) {
        if let entry = appState.logCup(cupId: cup.id) {
            Task {
                if profile.healthSyncEnabled {
                    await HealthKitManager.shared.writeDrinkEntry(entry)
                }
            }
        }
    }
}

struct TodayEntriesDrawer: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    @State private var editingEntry: model.DrinkEntry? = nil

    var body: some View {
        NavigationStack {
            Group {
                if appState.snapshot.todayEntries.isEmpty {
                    ContentUnavailableView(
                        "No Drinks Logged Yet",
                        systemImage: "drop.fill",
                        description: Text("Tap + for quick cups or ≡ for Other Drinks.")
                    )
                } else {
                    List {
                        Section("Today's Drinks") {
                            ForEach(appState.snapshot.todayEntries, id: \.id) { entry in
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
                                            color: Color(argbHex: entry.colorHex),
                                            size: 36,
                                            iconSize: 21
                                        )
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(entry.drinkName)
                                                .font(.subheadline.weight(.semibold))
                                                .foregroundStyle(.primary)
                                            HStack(spacing: 6) {
                                                Text(Date(timeIntervalSince1970: Double(entry.timestampEpochMs) / 1000.0), style: .time)
                                                if abs(entry.effectiveHydrationMl - entry.volumeMl) > 2 {
                                                    Text("• \(entry.effectiveHydrationMl >= 0 ? "+" : "")\(appState.formatVolume(entry.effectiveHydrationMl)) eq")
                                                        .foregroundStyle(entry.effectiveHydrationMl < 0 ? .red : .secondary)
                                                }
                                            }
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
                                let idsToDelete = offsets.compactMap { idx -> String? in
                                    let current = appState.snapshot.todayEntries
                                    return current.indices.contains(idx) ? current[idx].id : nil
                                }
                                for id in idsToDelete {
                                    appState.deleteEntry(id: id)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("Today's Log")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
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

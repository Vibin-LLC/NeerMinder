import SwiftUI
import NeerMinderShared

// MARK: - Reusable Vibin LLC Wordmark (Righteous Font + Purple #7D3AF2 Dot on White Stem `ı`)

/// Renders `Vibin LLC` using the official Righteous typeface and brand CSS styling:
/// only the second lowercase `i` draws in `#7D3AF2` (purple dot) with a white dotless `ı` (`\u{0131}`)
/// overlaid directly on the stem—matching `.vibin-i` + `.vibin-i:before { content: "ı"; color: white; }`.
struct VibinLLCWordmark: View {
    var fontSize: CGFloat = 20

    private let vibinPurple = Color(red: 125.0 / 255.0, green: 58.0 / 255.0, blue: 242.0 / 255.0) // #7D3AF2

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 0) {
            Text("Vib")
                .foregroundStyle(.white)
            vibinLetterI
            Text("n LLC")
                .foregroundStyle(.white)
        }
        .font(.custom("Righteous", size: fontSize))
        .padding(.horizontal, 12)
        .padding(.vertical, 5)
        .background(
            LinearGradient(
                colors: [Color(red: 0.10, green: 0.09, blue: 0.16), Color(red: 0.16, green: 0.12, blue: 0.25)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            ),
            in: Capsule()
        )
        .overlay(
            Capsule()
                .stroke(vibinPurple.opacity(0.45), lineWidth: 1)
        )
    }

    private var vibinLetterI: some View {
        ZStack(alignment: .leading) {
            Text("i")
                .foregroundStyle(vibinPurple)
            Text("\u{0131}") // dotless i overlaid on stem in white so only the dot stays #7D3AF2
                .foregroundStyle(.white)
        }
    }
}

// MARK: - Reusable Visual Accent Color Palette Picker

/// Intuitive visual color swatch grid showing actual vibrant accent colors, selection ring,
/// checkmark, and name—used in both Settings → Theme and Onboarding!
struct AccentColorPaletteGrid: View {
    let selected: model.AccentPalette
    let onSelect: (model.AccentPalette) -> Void

    private let columns = [
        GridItem(.flexible(), spacing: 12),
        GridItem(.flexible(), spacing: 12),
        GridItem(.flexible(), spacing: 12)
    ]

    var body: some View {
        LazyVGrid(columns: columns, spacing: 14) {
            ForEach(NeerMinderAppState.allAccentPalettes, id: \.self) { palette in
                let swatch = NeerMinderAppState.color(for: palette)
                let isSelected = palette == selected
                Button {
                    onSelect(palette)
                } label: {
                    VStack(spacing: 8) {
                        ZStack {
                            Circle()
                                .fill(
                                    LinearGradient(
                                        colors: [swatch.opacity(0.78), swatch],
                                        startPoint: .topLeading,
                                        endPoint: .bottomTrailing
                                    )
                                )
                                .frame(width: 52, height: 52)
                                .shadow(color: swatch.opacity(isSelected ? 0.45 : 0.18), radius: isSelected ? 10 : 5, y: 4)

                            if isSelected {
                                Circle()
                                    .stroke(swatch, lineWidth: 3)
                                    .frame(width: 62, height: 62)

                                Image(systemName: "checkmark")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundStyle(.white)
                            }
                        }
                        .frame(height: 64)

                        Text(NeerMinderAppState.displayName(for: palette))
                            .font(.caption.weight(isSelected ? .bold : .medium))
                            .foregroundStyle(isSelected ? swatch : .primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .padding(.horizontal, 6)
                    .background(
                        isSelected ? swatch.opacity(0.11) : Color(.secondarySystemGroupedBackground),
                        in: RoundedRectangle(cornerRadius: 18, style: .continuous)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .stroke(isSelected ? swatch.opacity(0.6) : Color.primary.opacity(0.06), lineWidth: isSelected ? 1.8 : 1)
                    )
                }
                .buttonStyle(.plain)
            }
        }
    }
}

// MARK: - Multi-Step Onboarding Flow

struct OnboardingView: View {
    @Environment(NeerMinderAppState.self) private var appState
    let onComplete: () -> Void

    private enum Step: Int, CaseIterable {
        case welcomeHealth = 0
        case name = 1
        case sex = 2
        case accentColor = 3
        case weightUnits = 4
        case activity = 5
        case climate = 6
        case goalReminders = 7
    }

    @State private var step: Step = .welcomeHealth
    @State private var draftName: String = ""
    @State private var selectedSex: model.BiologicalProfile = .MALE
    @State private var selectedLifeStage: model.LifeStageAdjustment = .NONE
    @State private var selectedAccent: model.AccentPalette = .OCEAN
    @State private var weightKg: Double = 70.0
    @State private var useMetricWeight: Bool = false
    @State private var selectedUnit: model.UnitSystem = .US_OZ
    @State private var selectedActivity: model.ActivityLevel = .LIGHT
    @State private var selectedClimate: model.ClimateCondition = .TEMPERATE

    @State private var healthStatusNote: String? = nil
    @State private var isRequestingHealth = false
    @State private var remindersEnabled = false
    @State private var remindersNote: String? = nil
    @State private var isRequestingReminders = false
    @State private var goalReveal: Double = 0.0

    @FocusState private var nameFocused: Bool

    private var activeTint: Color {
        NeerMinderAppState.color(for: selectedAccent)
    }

    private var previewGoal: model.GoalBreakdown {
        let previewProfile = appState.snapshot.profile.updating(
            displayName: draftName.isEmpty ? "Hydrator" : draftName,
            weightKg: weightKg,
            biologicalProfile: selectedSex,
            activityLevel: selectedActivity,
            lifeStage: selectedLifeStage,
            climateCondition: selectedClimate,
            manualGoalMl: Optional<Double>.none,
            unitSystem: selectedUnit,
            accentPalette: selectedAccent,
            useMetricWeightKg: useMetricWeight
        )
        return engine.HydrationCalculator.shared.calculateGoal(
            profile: previewProfile,
            context: model.DynamicGoalContext(
                temperatureCelsius: nil,
                humidityPercent: nil,
                workoutMinutesToday: 0,
                activeCaloriesBurnedToday: 0
            )
        )
    }

    private func formatPreview(_ ml: Double) -> String {
        engine.HydrationCalculator.shared.formatVolume(
            volumeMl: ml,
            unitSystem: selectedUnit,
            includeUnit: true,
            twoDecimals: false
        )
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [activeTint.opacity(0.08), Color(.systemBackground)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {
                // Top Header: Circular Back Button + Segmented Progress Pills
                HStack(spacing: 12) {
                    if step != .welcomeHealth {
                        Button {
                            goBack()
                        } label: {
                            Image(systemName: "arrow.left")
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(activeTint)
                                .frame(width: 38, height: 38)
                                .background(activeTint.opacity(0.14), in: Circle())
                        }
                        .buttonStyle(.plain)
                    } else {
                        Color.clear.frame(width: 38, height: 38)
                    }

                    Spacer()

                    HStack(spacing: 6) {
                        ForEach(Step.allCases, id: \.rawValue) { s in
                            Capsule()
                                .fill(s.rawValue <= step.rawValue ? activeTint : Color.primary.opacity(0.12))
                                .frame(width: s == step ? 24 : 18, height: 5)
                                .animation(.spring(response: 0.35, dampingFraction: 0.8), value: step)
                        }
                    }

                    Spacer()

                    Color.clear.frame(width: 38, height: 38)
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)
                .padding(.bottom, 10)

                // Active Step Content
                Group {
                    switch step {
                    case .welcomeHealth:
                        welcomeHealthStep
                    case .name:
                        nameStep
                    case .sex:
                        sexStep
                    case .accentColor:
                        accentColorStep
                    case .weightUnits:
                        weightUnitsStep
                    case .activity:
                        activityStep
                    case .climate:
                        climateStep
                    case .goalReminders:
                        goalRemindersStep
                    }
                }
                .transition(.asymmetric(
                    insertion: .move(edge: .trailing).combined(with: .opacity),
                    removal: .move(edge: .leading).combined(with: .opacity)
                ))
            }
        }
        .tint(activeTint)
        .onAppear {
            let p = appState.snapshot.profile
            draftName = p.displayName == "Hydrator" ? "" : p.displayName
            selectedSex = p.biologicalProfile == .OTHER ? .MALE : p.biologicalProfile
            selectedLifeStage = p.lifeStage
            selectedAccent = p.accentPalette
            weightKg = p.weightKg
            useMetricWeight = p.useMetricWeightKg
            selectedUnit = p.unitSystem
            selectedActivity = p.activityLevel
            selectedClimate = p.climateCondition
        }
    }

    // MARK: - Step 0: Welcome & Sleek Apple Health Permission Pre-Prompt

    private var welcomeHealthStep: some View {
        VStack(spacing: 22) {
            Spacer()

            ZStack {
                Circle()
                    .fill(activeTint.opacity(0.12))
                    .frame(width: 126, height: 126)
                Circle()
                    .fill(activeTint.opacity(0.20))
                    .frame(width: 94, height: 94)
                Image(systemName: "drop.fill")
                    .font(.system(size: 46))
                    .foregroundStyle(activeTint.gradient)
            }

            VStack(spacing: 10) {
                Text("Welcome to NeerMinder")
                    .font(.system(size: 30, weight: .bold, design: .rounded))
                    .multilineTextAlignment(.center)

                Text("Smart, open-source hydration tracking—zero ads, zero paywalls, zero tracking.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 28)
            }

            // Sleek Apple Health Privacy Pre-Prompt Card
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 12) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(Color.pink.opacity(0.14))
                            .frame(width: 44, height: 44)
                        Image(systemName: "heart.fill")
                            .font(.title3)
                            .foregroundStyle(.pink)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Sync with Apple Health")
                            .font(.headline.weight(.bold))
                        Text("Auto-fills your biological sex & weight and syncs every sip privately on-device.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }

                if let healthStatusNote {
                    Label(healthStatusNote, systemImage: "checkmark.circle.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.green)
                }
            }
            .padding(16)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .stroke(Color.primary.opacity(0.07), lineWidth: 1)
            )
            .padding(.horizontal, 22)

            Spacer()

            VStack(spacing: 12) {
                Button {
                    connectHealthAndAdvance()
                } label: {
                    HStack(spacing: 8) {
                        if isRequestingHealth {
                            ProgressView().tint(.white)
                        } else {
                            Image(systemName: "heart.fill")
                            Text("Connect Apple Health & Continue")
                        }
                    }
                    .font(.headline.weight(.bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(activeTint.gradient, in: Capsule())
                    .shadow(color: activeTint.opacity(0.28), radius: 12, y: 5)
                }
                .buttonStyle(.plain)
                .disabled(isRequestingHealth)

                Button {
                    advance(to: .name)
                } label: {
                    Text("Set Up Manually Without Health")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 22)
        }
    }

    // MARK: - Step 1: What is your name?

    private var nameStep: some View {
        VStack(spacing: 16) {
            VStack(spacing: 8) {
                Text("What is your name?")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                    .multilineTextAlignment(.center)
                Text("Only used in your profile and notifications.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.top, 24)
            .padding(.horizontal, 24)

            Spacer()

            // Sleek bottom rounded card matching Screenshot 1
            VStack(spacing: 18) {
                HStack {
                    Button {
                        draftName = ""
                    } label: {
                        Image(systemName: "xmark")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(activeTint)
                            .frame(width: 32, height: 32)
                            .background(activeTint.opacity(0.14), in: Circle())
                    }
                    .buttonStyle(.plain)
                    .opacity(draftName.isEmpty ? 0.35 : 1.0)

                    Spacer()
                    Text("Your name")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                    Spacer()

                    Button {
                        nameFocused = false
                        advance(to: .sex)
                    } label: {
                        Image(systemName: "checkmark")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.white)
                            .frame(width: 32, height: 32)
                            .background(activeTint, in: Circle())
                    }
                    .buttonStyle(.plain)
                }

                TextField("Your name", text: $draftName)
                    .font(.system(size: 32, weight: .bold, design: .rounded))
                    .multilineTextAlignment(.center)
                    .textInputAutocapitalization(.words)
                    .autocorrectionDisabled()
                    .focused($nameFocused)
                    .submitLabel(.done)
                    .onSubmit {
                        nameFocused = false
                        advance(to: .sex)
                    }
                    .padding(.vertical, 14)

                Button {
                    nameFocused = false
                    advance(to: .sex)
                } label: {
                    Text(draftName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Skip for now" : "Continue")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 15)
                        .background(activeTint.gradient, in: Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(20)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 28, style: .continuous))
            .shadow(color: .black.opacity(0.08), radius: 20, y: -4)
            .padding(.horizontal, 14)
            .padding(.bottom, 16)
        }
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                nameFocused = true
            }
        }
    }

    // MARK: - Step 2: Biological Sex (Auto-Filled from HealthKit + Male->Blue / Female->Pink / Pregnant & Breastfeeding->Indigo)

    private struct SexChoice: Identifiable {
        let id: String
        let title: String
        let subtitle: String?
        let sfIcon: String?
        let emojiIcon: String?
        let bio: model.BiologicalProfile
        let stage: model.LifeStageAdjustment
    }

    private let sexChoices: [SexChoice] = [
        SexChoice(id: "male", title: "Male", subtitle: nil, sfIcon: "figure.stand", emojiIcon: nil, bio: .MALE, stage: .NONE),
        SexChoice(id: "female", title: "Female", subtitle: nil, sfIcon: "figure.stand.dress", emojiIcon: nil, bio: .FEMALE, stage: .NONE),
        SexChoice(id: "pregnant", title: "Female: Pregnant", subtitle: nil, sfIcon: nil, emojiIcon: "🤰", bio: .FEMALE, stage: .PREGNANT),
        SexChoice(id: "breastfeeding", title: "Female: Breastfeeding", subtitle: nil, sfIcon: nil, emojiIcon: "🤱", bio: .FEMALE, stage: .BREASTFEEDING),
        SexChoice(id: "other", title: "Other / Prefer Not to Say", subtitle: "Balanced weight-based hydration baseline", sfIcon: "person.fill", emojiIcon: nil, bio: .OTHER, stage: .NONE)
    ]

    private var sexStep: some View {
        VStack(spacing: 16) {
            VStack(spacing: 8) {
                Text("Biological Sex")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                Text(healthStatusNote != nil
                     ? "Auto-detected from Apple Health—confirm or adjust below."
                     : "Helps tailor your daily hydration recommendation.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 24)
            }
            .padding(.top, 12)

            ScrollView {
                VStack(spacing: 12) {
                    ForEach(sexChoices) { choice in
                        let isSelected = selectedSex == choice.bio && selectedLifeStage == choice.stage
                        let choiceTint = NeerMinderAppState.color(
                            for: NeerMinderAppState.defaultAccent(for: choice.bio, lifeStage: choice.stage)
                        )
                        Button {
                            HapticsManager.shared.playLightTap(enabled: true)
                            withAnimation(.spring(response: 0.32, dampingFraction: 0.82)) {
                                selectedSex = choice.bio
                                selectedLifeStage = choice.stage
                                selectedAccent = NeerMinderAppState.defaultAccent(for: choice.bio, lifeStage: choice.stage)
                            }
                        } label: {
                            HStack(spacing: 14) {
                                Group {
                                    if let emoji = choice.emojiIcon {
                                        Text(emoji)
                                            .font(.system(size: 28))
                                    } else if let sf = choice.sfIcon {
                                        Image(systemName: sf)
                                            .font(.title2)
                                            .foregroundStyle(isSelected ? choiceTint : .secondary)
                                    }
                                }
                                .frame(width: 38)

                                VStack(alignment: .leading, spacing: 3) {
                                    Text(choice.title)
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(isSelected ? choiceTint : .primary)
                                    if let subtitle = choice.subtitle {
                                        Text(subtitle)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                if isSelected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(choiceTint)
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, choice.subtitle == nil ? 18 : 16)
                            .background(
                                isSelected ? choiceTint.opacity(0.12) : Color(.secondarySystemGroupedBackground),
                                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .stroke(isSelected ? choiceTint : Color.primary.opacity(0.06), lineWidth: isSelected ? 2 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 6)
            }

            primaryContinueButton(title: "Continue") {
                advance(to: .accentColor)
            }
        }
    }

    // MARK: - Step 3: Intuitive Accent Color Picker

    private var accentColorStep: some View {
        VStack(spacing: 18) {
            VStack(spacing: 8) {
                Text("Pick Your Accent Color")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                Text("Personalize your liquid glow, progress bars, and widgets. You can change this anytime.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 24)
            }
            .padding(.top, 12)

            // Live mini preview pill showing how the accent color looks
            HStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(activeTint.opacity(0.16))
                        .frame(width: 54, height: 54)
                    Image(systemName: "drop.fill")
                        .font(.title)
                        .foregroundStyle(activeTint.gradient)
                }
                VStack(alignment: .leading, spacing: 6) {
                    Text(NeerMinderAppState.displayName(for: selectedAccent))
                        .font(.headline.weight(.bold))
                        .foregroundStyle(activeTint)
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(activeTint.opacity(0.16))
                            Capsule().fill(activeTint.gradient)
                                .frame(width: geo.size.width * 0.68)
                        }
                    }
                    .frame(height: 8)
                }
            }
            .padding(16)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .stroke(activeTint.opacity(0.28), lineWidth: 1.5)
            )
            .padding(.horizontal, 20)

            ScrollView {
                AccentColorPaletteGrid(selected: selectedAccent) { palette in
                    HapticsManager.shared.playLightTap(enabled: true)
                    withAnimation(.spring(response: 0.32, dampingFraction: 0.8)) {
                        selectedAccent = palette
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 6)
            }

            primaryContinueButton(title: "Continue") {
                advance(to: .weightUnits)
            }
        }
    }

    // MARK: - Step 4: Weight & Preferred Units

    private var weightUnitsStep: some View {
        let displayWeight: String = {
            if useMetricWeight {
                return "\(Int(weightKg.rounded())) kg"
            } else {
                let lbs = Int((weightKg / engine.HydrationCalculator.shared.KG_PER_LB).rounded())
                return "\(lbs) lbs"
            }
        }()

        return VStack(spacing: 20) {
            VStack(spacing: 8) {
                Text("Weight & Units")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                Text("Your body weight is the foundation of a healthy daily water target.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 24)
            }
            .padding(.top, 12)

            Spacer()

            VStack(spacing: 18) {
                Text(displayWeight)
                    .font(.system(size: 46, weight: .bold, design: .rounded).monospacedDigit())
                    .foregroundStyle(activeTint)
                    .contentTransition(.numericText())

                Slider(value: $weightKg, in: 35...180, step: 0.5)
                    .tint(activeTint)

                Picker("Weight Unit", selection: $useMetricWeight) {
                    Text("Pounds (lbs)").tag(false)
                    Text("Kilograms (kg)").tag(true)
                }
                .pickerStyle(.segmented)
            }
            .padding(20)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .padding(.horizontal, 20)

            VStack(alignment: .leading, spacing: 10) {
                Text("Preferred Drink Units")
                    .font(.subheadline.weight(.bold))
                Picker("Drink Units", selection: $selectedUnit) {
                    Text("oz").tag(model.UnitSystem.US_OZ)
                    Text("mL").tag(model.UnitSystem.METRIC_ML)
                    Text("L").tag(model.UnitSystem.METRIC_L)
                }
                .pickerStyle(.segmented)
            }
            .padding(18)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .padding(.horizontal, 20)

            Spacer()

            primaryContinueButton(title: "Continue") {
                advance(to: .activity)
            }
        }
    }

    // MARK: - Step 5: Activity Level

    private struct ActivityChoice: Identifiable {
        let id: String
        let level: model.ActivityLevel
        let title: String
        let desc: String
        let icon: String
    }

    private let activityChoices: [ActivityChoice] = [
        ActivityChoice(id: "sedentary", level: .SEDENTARY, title: "Sedentary", desc: "Less than 30 minutes a day of intentional exercise", icon: "figure.mind.and.body"),
        ActivityChoice(id: "light", level: .LIGHT, title: "Light Activity", desc: "You do intentional exercise every day for at least 30 minutes", icon: "figure.walk"),
        ActivityChoice(id: "moderate", level: .MODERATE, title: "Moderately Active", desc: "Exercise every day equivalent to walking for at least 1 hour 45 minutes", icon: "figure.dance"),
        ActivityChoice(id: "active", level: .ACTIVE, title: "Very Active", desc: "Intense workouts, sports training, or active physical work daily", icon: "figure.run")
    ]

    private var activityStep: some View {
        VStack(spacing: 16) {
            VStack(spacing: 8) {
                Text("Activity Level")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                Text("When burning calories, your body needs more fluids to stay hydrated.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 26)
            }
            .padding(.top, 10)

            ScrollView {
                VStack(spacing: 12) {
                    ForEach(activityChoices) { item in
                        let isSelected = selectedActivity == item.level
                        Button {
                            HapticsManager.shared.playLightTap(enabled: true)
                            withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) {
                                selectedActivity = item.level
                            }
                        } label: {
                            HStack(spacing: 16) {
                                Image(systemName: item.icon)
                                    .font(.system(size: 28))
                                    .foregroundStyle(isSelected ? activeTint : .secondary.opacity(0.65))
                                    .frame(width: 44)

                                VStack(alignment: .leading, spacing: 4) {
                                    Text(item.title)
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(isSelected ? activeTint : .secondary)
                                    Text(item.desc)
                                        .font(.subheadline)
                                        .foregroundStyle(.primary.opacity(0.8))
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                                Spacer(minLength: 6)
                                if isSelected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(activeTint)
                                }
                            }
                            .padding(18)
                            .background(
                                isSelected ? activeTint.opacity(0.11) : Color(.secondarySystemGroupedBackground),
                                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .stroke(isSelected ? activeTint : Color.primary.opacity(0.06), lineWidth: isSelected ? 2 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 6)
            }

            primaryContinueButton(title: "Continue") {
                advance(to: .climate)
            }
        }
    }

    // MARK: - Step 6: Climate / Weather

    private struct ClimateChoice: Identifiable {
        let id: String
        let condition: model.ClimateCondition
        let title: String
        let icon: String
    }

    private let climateChoices: [ClimateChoice] = [
        ClimateChoice(id: "hot", condition: .HOT, title: "Hot", icon: "sun.max.fill"),
        ClimateChoice(id: "temperate", condition: .TEMPERATE, title: "Temperate", icon: "cloud.sun.rain.fill"),
        ClimateChoice(id: "cold", condition: .COOL, title: "Cold", icon: "wind.snow")
    ]

    private var climateStep: some View {
        VStack(spacing: 18) {
            VStack(spacing: 8) {
                Text("Choose your climate/weather")
                    .font(.system(size: 27, weight: .bold, design: .rounded))
                    .multilineTextAlignment(.center)
                Text("Sweating increases water loss. Breathing in cold, dry air requires more water to warm and moisten it before reaching the lungs.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 26)
            }
            .padding(.top, 10)

            VStack(spacing: 14) {
                ForEach(climateChoices) { item in
                    let isSelected = selectedClimate == item.condition
                    Button {
                        HapticsManager.shared.playLightTap(enabled: true)
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) {
                            selectedClimate = item.condition
                        }
                    } label: {
                        HStack(spacing: 18) {
                            Image(systemName: item.icon)
                                .font(.system(size: 30))
                                .symbolRenderingMode(.hierarchical)
                                .foregroundStyle(isSelected ? activeTint : .secondary.opacity(0.65))
                                .frame(width: 44)

                            Text(item.title)
                                .font(.headline.weight(.bold))
                                .foregroundStyle(isSelected ? activeTint : .secondary)

                            Spacer()

                            if isSelected {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.title3)
                                    .foregroundStyle(activeTint)
                            }
                        }
                        .padding(.horizontal, 20)
                        .padding(.vertical, 22)
                        .background(
                            isSelected ? activeTint.opacity(0.11) : Color(.secondarySystemGroupedBackground),
                            in: RoundedRectangle(cornerRadius: 20, style: .continuous)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 20, style: .continuous)
                                .stroke(isSelected ? activeTint : Color.primary.opacity(0.06), lineWidth: isSelected ? 2 : 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)

            Spacer()

            primaryContinueButton(title: "Calculate Goal") {
                goalReveal = 0.0
                advance(to: .goalReminders)
            }
        }
    }

    // MARK: - Step 7: Calculated Daily Goal + Sleek Reminders Permission

    private var goalRemindersStep: some View {
        let g = previewGoal
        let total = max(1.0, g.totalGoalMl)

        return VStack(spacing: 18) {
            VStack(spacing: 6) {
                Text("Your Daily Goal")
                    .font(.system(size: 28, weight: .bold, design: .rounded))
                Text("Personalized for you—adjust anytime in Settings.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            .padding(.top, 10)

            VStack(spacing: 14) {
                Text(formatPreview(g.totalGoalMl * goalReveal))
                    .font(.system(size: 48, weight: .bold, design: .rounded).monospacedDigit())
                    .foregroundStyle(activeTint)
                    .contentTransition(.numericText())

                GeometryReader { geo in
                    let w = geo.size.width * goalReveal
                    HStack(spacing: 3) {
                        Capsule().fill(activeTint)
                            .frame(width: w * (g.baseGoalMl / total))
                        if g.activityBoostMl > 0 {
                            Capsule().fill(Color.teal)
                                .frame(width: w * (g.activityBoostMl / total))
                        }
                        if g.climateBoostMl > 0 {
                            Capsule().fill(Color.orange)
                                .frame(width: w * (g.climateBoostMl / total))
                        }
                        if g.lifeStageBoostMl > 0 {
                            Capsule().fill(Color.pink)
                                .frame(width: w * (g.lifeStageBoostMl / total))
                        }
                    }
                }
                .frame(height: 10)

                VStack(spacing: 6) {
                    goalRow(color: activeTint, label: "Baseline", value: formatPreview(g.baseGoalMl))
                    if g.activityBoostMl > 0 {
                        goalRow(color: .teal, label: "Activity", value: "+\(formatPreview(g.activityBoostMl))")
                    }
                    if g.climateBoostMl > 0 {
                        goalRow(color: .orange, label: "Climate", value: "+\(formatPreview(g.climateBoostMl))")
                    }
                    if g.lifeStageBoostMl > 0 {
                        goalRow(color: .pink, label: "Life Stage", value: "+\(formatPreview(g.lifeStageBoostMl))")
                    }
                }
            }
            .padding(20)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .padding(.horizontal, 20)

            // Sleek Notifications Pre-Prompt
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 12) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(activeTint.opacity(0.15))
                            .frame(width: 44, height: 44)
                        Image(systemName: "bell.badge.fill")
                            .font(.title3)
                            .foregroundStyle(activeTint)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Gentle Hydration Reminders")
                            .font(.headline.weight(.bold))
                        Text("Friendly nudges that adapt to your progress and pause once you hit your goal.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }

                if let remindersNote {
                    Label(remindersNote, systemImage: remindersEnabled ? "checkmark.circle.fill" : "info.circle.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(remindersEnabled ? .green : .secondary)
                } else {
                    Button {
                        requestNotificationsGracefully()
                    } label: {
                        HStack {
                            if isRequestingReminders {
                                ProgressView()
                            } else {
                                Image(systemName: "bell.fill")
                                Text("Enable Smart Reminders")
                            }
                        }
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(activeTint)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(activeTint.opacity(0.14), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .disabled(isRequestingReminders)
                }
            }
            .padding(16)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .padding(.horizontal, 20)

            Spacer()

            primaryContinueButton(title: "Start Hydrating") {
                finishOnboarding()
            }
        }
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.08) {
                withAnimation(.spring(response: 0.78, dampingFraction: 0.84)) {
                    goalReveal = 1.0
                }
            }
        }
    }

    private func goalRow(color: Color, label: String, value: String) -> some View {
        HStack {
            Circle().fill(color).frame(width: 8, height: 8)
            Text(label).font(.subheadline).foregroundStyle(.secondary)
            Spacer()
            Text(value).font(.subheadline.weight(.bold))
        }
    }

    private func primaryContinueButton(title: String, action: @escaping () -> Void) -> some View {
        Button {
            HapticsManager.shared.playLightTap(enabled: true)
            action()
        } label: {
            Text(title)
                .font(.headline.weight(.bold))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 16)
                .background(activeTint.gradient, in: Capsule())
                .shadow(color: activeTint.opacity(0.28), radius: 12, y: 5)
        }
        .buttonStyle(.plain)
        .padding(.horizontal, 24)
        .padding(.bottom, 22)
    }

    // MARK: - Actions & Permission Handling

    private func advance(to next: Step) {
        withAnimation(.spring(response: 0.42, dampingFraction: 0.86)) {
            step = next
        }
    }

    private func goBack() {
        nameFocused = false
        if let prev = Step(rawValue: step.rawValue - 1) {
            withAnimation(.spring(response: 0.42, dampingFraction: 0.86)) {
                step = prev
            }
        }
    }

    private func connectHealthAndAdvance() {
        guard HealthKitManager.shared.isAvailable else {
            advance(to: .name)
            return
        }
        isRequestingHealth = true
        Task {
            do {
                try await HealthKitManager.shared.requestAuthorization()
                appState.updateProfile { $0.updating(healthSyncEnabled: true) }
                let imported = await HealthKitManager.shared.importProfileCharacteristics(
                    into: appState,
                    applySexDefaultAccent: true
                )
                let importedDrinks = await HealthKitManager.shared.importHistoricalHealthData(
                    into: appState,
                    daysBack: 90
                )
                if let sex = imported.sex {
                    selectedSex = sex
                    selectedAccent = NeerMinderAppState.defaultAccent(for: sex)
                    healthStatusNote = importedDrinks > 0
                        ? "Connected • Imported \(importedDrinks) hydration logs & profile data"
                        : "Connected • Biological sex detected automatically"
                } else {
                    healthStatusNote = importedDrinks > 0
                        ? "Connected • Imported \(importedDrinks) hydration logs from Apple Health"
                        : "Connected to Apple Health"
                }
                if let kg = imported.weightKg {
                    weightKg = kg
                }
            } catch {
                // Gracefully proceed even if user denies or HealthKit is unavailable
                healthStatusNote = nil
            }
            isRequestingHealth = false
            advance(to: .name)
        }
    }

    private func requestNotificationsGracefully() {
        isRequestingReminders = true
        Task {
            let granted = await ReminderManager.shared.requestPermission()
            remindersEnabled = granted
            remindersNote = granted
                ? "Reminders enabled — you're all set!"
                : "You can turn on reminders anytime in Settings."
            isRequestingReminders = false
        }
    }

    private func finishOnboarding() {
        let finalName = draftName.trimmingCharacters(in: .whitespacesAndNewlines)
        let defaultCharacter = NeerAssetCatalog.defaultCharacterId(
            for: selectedSex,
            activityLevel: selectedActivity
        )
        appState.updateProfile { current in
            current.updating(
                displayName: finalName.isEmpty ? current.displayName : finalName,
                weightKg: weightKg,
                biologicalProfile: selectedSex,
                activityLevel: selectedActivity,
                lifeStage: selectedLifeStage,
                climateCondition: selectedClimate,
                unitSystem: selectedUnit,
                selectedCharacterId: defaultCharacter,
                accentPalette: selectedAccent,
                useMetricWeightKg: useMetricWeight
            )
        }
        if remindersEnabled {
            let r = appState.snapshot.reminderSettings
            appState.updateReminderSettings(
                model.ReminderSettings(
                    enabled: true,
                    mode: r.mode,
                    startHour: r.startHour,
                    startMinute: r.startMinute,
                    endHour: r.endHour,
                    endMinute: r.endMinute,
                    intervalMinutes: r.intervalMinutes,
                    waterLevelCheckpointCount: r.waterLevelCheckpointCount,
                    fixedTimesMinutesFromMidnight: r.fixedTimesMinutesFromMidnight,
                    activeDaysOfWeek: r.activeDaysOfWeek,
                    pauseWhenGoalReached: r.pauseWhenGoalReached,
                    snoozeAfterLogMinutes: r.snoozeAfterLogMinutes,
                    snoozeAfterLogEnabled: r.snoozeAfterLogEnabled,
                    showProgressInNotification: r.showProgressInNotification,
                    timeSensitiveNotifications: r.timeSensitiveNotifications,
                    dailySummaryNotification: r.dailySummaryNotification,
                    soundKey: r.soundKey,
                    disabledMessageIds: r.disabledMessageIds,
                    customFirstMessages: r.customFirstMessages,
                    customBelowMessages: r.customBelowMessages,
                    customAboveMessages: r.customAboveMessages
                )
            )
            Task {
                await ReminderManager.shared.rescheduleReminders(using: appState)
            }
        }
        onComplete()
    }
}

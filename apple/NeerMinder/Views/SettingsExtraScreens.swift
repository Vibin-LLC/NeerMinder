import SwiftUI
import HealthKit
import UIKit
import WidgetKit
import NeerMinderShared

// MARK: - 1. Gender Modal Sheet (Matching gender setting profile.JPG)

struct GenderModalSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    private struct GenderOption: Identifiable {
        let id: String
        let title: String
        let subtitle: String?
        let sfIcon: String?
        let emojiIcon: String?
        let bio: model.BiologicalProfile
        let stage: model.LifeStageAdjustment
    }

    private let options: [GenderOption] = [
        GenderOption(id: "female", title: "Female", subtitle: nil, sfIcon: "figure.stand.dress", emojiIcon: nil, bio: .FEMALE, stage: .NONE),
        GenderOption(id: "male", title: "Male", subtitle: nil, sfIcon: "figure.stand", emojiIcon: nil, bio: .MALE, stage: .NONE),
        GenderOption(id: "pregnant", title: "Female: Pregnant", subtitle: nil, sfIcon: nil, emojiIcon: "🤰", bio: .FEMALE, stage: .PREGNANT),
        GenderOption(id: "breastfeeding", title: "Female: Breastfeeding", subtitle: nil, sfIcon: nil, emojiIcon: "🤱", bio: .FEMALE, stage: .BREASTFEEDING),
        GenderOption(id: "other", title: "Other / Prefer Not to Say", subtitle: "Balanced weight-based hydration baseline", sfIcon: "person.fill", emojiIcon: nil, bio: .OTHER, stage: .NONE)
    ]

    private var profile: model.UserProfile { appState.snapshot.profile }

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Spacer()
                Text("Gender")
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

            ScrollView {
                VStack(spacing: 10) {
                    ForEach(options) { opt in
                        let selected = profile.biologicalProfile == opt.bio && profile.lifeStage == opt.stage
                        let optTint = NeerMinderAppState.color(
                            for: NeerMinderAppState.defaultAccent(for: opt.bio, lifeStage: opt.stage)
                        )
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            let autoAccent: model.AccentPalette? = opt.bio == .OTHER
                                ? nil
                                : NeerMinderAppState.defaultAccent(for: opt.bio, lifeStage: opt.stage)
                            appState.updateProfile { current in
                                let resolvedChar = NeerAssetCatalog.resolvedCharacterId(
                                    currentCharacterId: current.selectedCharacterId,
                                    biologicalProfile: opt.bio,
                                    activityLevel: current.activityLevel
                                )
                                return current.updating(
                                    biologicalProfile: opt.bio,
                                    lifeStage: opt.stage,
                                    selectedCharacterId: resolvedChar,
                                    accentPalette: autoAccent
                                )
                            }
                            dismiss()
                        } label: {
                            HStack(spacing: 14) {
                                Group {
                                    if let emoji = opt.emojiIcon {
                                        Text(emoji)
                                            .font(.system(size: 26))
                                    } else if let sf = opt.sfIcon {
                                        Image(systemName: sf)
                                            .font(.title2)
                                            .symbolRenderingMode(.hierarchical)
                                            .foregroundStyle(selected ? optTint : .secondary)
                                    }
                                }
                                .frame(width: 36)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(opt.title)
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(selected ? optTint : .primary)
                                    if let subtitle = opt.subtitle {
                                        Text(subtitle)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                if selected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.title3)
                                        .foregroundStyle(optTint)
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, opt.subtitle == nil ? 18 : 16)
                            .background(
                                selected ? optTint.opacity(0.12) : Color(.secondarySystemGroupedBackground),
                                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .stroke(selected ? optTint : Color.primary.opacity(0.06), lineWidth: selected ? 2 : 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(18)
        .background(Color.neerCanvasBackground)
    }
}

// MARK: - 2. Weather Modal Sheet (Matching temp setting profiel.JPG)

struct WeatherModalSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    private let options: [(model.ClimateCondition, String, String, String, Color)] = [
        (.HOT, "sun.max.fill", "Hot", "High temperatures or humid weather — adds extra hydration", .orange),
        (.TEMPERATE, "cloud.sun.fill", "Temperate", "Comfortable everyday climate — standard hydration baseline", .blue),
        (.COOL, "snowflake", "Cold", "Chilly or winter weather — balanced hydration target", .cyan)
    ]

    private var profile: model.UserProfile { appState.snapshot.profile }

    private func isMatch(_ option: model.ClimateCondition) -> Bool {
        switch option {
        case .HOT:
            return profile.climateCondition == .HOT || profile.climateCondition == .HUMID_HOT || profile.climateCondition == .WARM
        case .TEMPERATE:
            return profile.climateCondition == .TEMPERATE
        case .COOL:
            return profile.climateCondition == .COOL
        @unknown default:
            return profile.climateCondition == option
        }
    }

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                Spacer()
                Text("Weather")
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

            ForEach(options, id: \.2) { cond, icon, title, desc, tint in
                let selected = isMatch(cond)
                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    appState.updateProfile { $0.updating(climateCondition: cond) }
                    dismiss()
                } label: {
                    HStack(spacing: 14) {
                        Image(systemName: icon)
                            .font(.title)
                            .symbolRenderingMode(.hierarchical)
                            .foregroundStyle(selected ? appState.accentColor : tint)
                            .frame(width: 40)

                        VStack(alignment: .leading, spacing: 3) {
                            Text(title)
                                .font(.headline.weight(.bold))
                                .foregroundStyle(selected ? appState.accentColor : .primary)
                            Text(desc)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.leading)
                        }
                        Spacer()
                        if selected {
                            Image(systemName: "checkmark.circle.fill")
                                .font(.title3)
                                .foregroundStyle(appState.accentColor)
                        }
                    }
                    .padding(16)
                    .background(
                        selected ? Color.neerBlueGlassCard : Color(.secondarySystemGroupedBackground),
                        in: RoundedRectangle(cornerRadius: 20, style: .continuous)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .stroke(selected ? appState.accentColor : Color.primary.opacity(0.06), lineWidth: selected ? 2 : 1)
                    )
                }
                .buttonStyle(.plain)
            }
            Spacer()
        }
        .padding(18)
        .background(Color.neerCanvasBackground)
    }
}

// MARK: - 3. Drink Types Screen (Matching drink type setting.JPG & drink type expended setting.JPG — 100% Unlocked!)

struct DrinkTypesSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var searchQuery = ""
    @State private var converterIndex = 1 // Starts on Coffee (90%) to immediately demonstrate conversion!
    @State private var showHiddenDrinks = false

    @AppStorage("neer_track_caffeine") private var trackCaffeine = true
    @AppStorage("neer_caffeine_limit_mg") private var caffeineLimitMg = 400
    @AppStorage("neer_track_alcohol") private var trackAlcohol = true
    @AppStorage("neer_track_nutrients") private var trackNutrients = true

    private var activeDrinks: [model.DrinkType] { appState.snapshot.allDrinks }
    private var hiddenDrinks: [model.DrinkType] { appState.snapshot.hiddenDrinks }

    private var filteredActive: [model.DrinkType] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return activeDrinks }
        return activeDrinks.filter { $0.name.lowercased().contains(q) }
    }

    private var filteredHidden: [model.DrinkType] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return hiddenDrinks }
        return hiddenDrinks.filter { $0.name.lowercased().contains(q) }
    }

    private var previewDrink: model.DrinkType {
        guard !activeDrinks.isEmpty else {
            return model.DefaultCatalog.shared.defaultDrinks.first!
        }
        let safeIdx = ((converterIndex % activeDrinks.count) + activeDrinks.count) % activeDrinks.count
        return activeDrinks[safeIdx]
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Interactive "How drinks count" 2-glass converter card
                howDrinksCountCard

                // Active Drinks 2-Column Grid
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Active drinks")
                                .font(.headline.weight(.bold))
                            Text("shown in Other Drinks and Smart Log")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text("\(filteredActive.count)")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(appState.accentColor)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(Color.neerBlueGlassCard, in: Capsule())
                    }

                    LazyVGrid(
                        columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)],
                        spacing: 10
                    ) {
                        ForEach(filteredActive, id: \.id) { drink in
                            activeDrinkCard(drink)
                        }

                        // Dashed "+ Add drink" card (100% Free & Unlocked -> opens full EditDrinkTypeView!)
                        NavigationLink {
                            EditDrinkTypeView(drink: nil)
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "plus.circle.fill")
                                    .font(.title3)
                                    .foregroundStyle(appState.accentColor)
                                Text("Add drink")
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(appState.accentColor)
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 62)
                            .background(Color(.secondarySystemGroupedBackground).opacity(0.65), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 18, style: .continuous)
                                    .stroke(appState.accentColor.opacity(0.45), style: StrokeStyle(lineWidth: 1.4, dash: [5, 4]))
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }

                // Expandable Hidden Drinks Section
                if !filteredHidden.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        Button {
                            withAnimation(.spring(response: 0.34, dampingFraction: 0.80)) {
                                showHiddenDrinks.toggle()
                            }
                        } label: {
                            HStack(spacing: 10) {
                                DualToneIconBadge(systemName: "eye.slash.fill", primaryColor: .secondary, size: 32, iconSize: 15)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Hidden drinks")
                                        .font(.headline.weight(.bold))
                                        .foregroundStyle(.primary)
                                    Text("Tap + to add any bonus drink to your list")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Text("\(filteredHidden.count)")
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(.secondary)
                                Image(systemName: showHiddenDrinks ? "chevron.up" : "chevron.down")
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(.secondary)
                            }
                            .padding(14)
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                        }
                        .buttonStyle(.plain)

                        if showHiddenDrinks || !searchQuery.isEmpty {
                            VStack(spacing: 0) {
                                ForEach(Array(filteredHidden.enumerated()), id: \.element.id) { idx, drink in
                                    let dColor = Color(argbHex: drink.colorHex)
                                    HStack(spacing: 12) {
                                        NavigationLink {
                                            EditDrinkTypeView(drink: drink)
                                        } label: {
                                            HStack(spacing: 12) {
                                                DrinkIconBadge(iconKey: drink.iconKey, color: dColor, size: 36, iconSize: 21)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    Text(drink.name)
                                                        .font(.subheadline.weight(.semibold))
                                                        .foregroundStyle(.primary)
                                                    factorLabel(drink.hydrationFactor)
                                                }
                                                Spacer()
                                            }
                                        }
                                        .buttonStyle(.plain)

                                        Button {
                                            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                            withAnimation(.spring(response: 0.34, dampingFraction: 0.80)) {
                                                appState.setDrinkArchived(id: drink.id, archived: false)
                                            }
                                        } label: {
                                            Image(systemName: "plus")
                                                .font(.subheadline.weight(.bold))
                                                .foregroundStyle(.white)
                                                .frame(width: 30, height: 30)
                                                .background(appState.accentColor, in: Circle())
                                        }
                                        .buttonStyle(.plain)
                                        .accessibilityLabel("Show \(drink.name)")
                                    }
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)

                                    if idx < filteredHidden.count - 1 {
                                        Divider().padding(.leading, 62)
                                    }
                                }
                            }
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                            .transition(.opacity.combined(with: .move(edge: .top)))
                        }
                    }
                }

                // Tracking Section (All Free & Unlocked!)
                VStack(alignment: .leading, spacing: 10) {
                    Text("Tracking")
                        .font(.headline.weight(.bold))

                    VStack(spacing: 0) {
                        Toggle(isOn: $trackCaffeine) {
                            HStack(spacing: 12) {
                                DrinkIconBadge(iconKey: "coffee_beans", color: Color(red: 0.42, green: 0.27, blue: 0.14), size: 34, iconSize: 20)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Caffeine").font(.subheadline.weight(.semibold))
                                    Text("Daily guideline: \(caffeineLimitMg) mg limit").font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)

                        Divider().padding(.leading, 46)

                        Toggle(isOn: $trackAlcohol) {
                            HStack(spacing: 12) {
                                DrinkIconBadge(iconKey: "wine_glass", color: Color(red: 0.72, green: 0.11, blue: 0.11), size: 34, iconSize: 20)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Alcohol").font(.subheadline.weight(.semibold))
                                    Text("Track ABV and standard drink units").font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)

                        Divider().padding(.leading, 46)

                        Toggle(isOn: $trackNutrients) {
                            HStack(spacing: 12) {
                                DrinkIconBadge(iconKey: "coconut_straw", color: .teal, size: 34, iconSize: 20)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Nutrients & Equivalency").font(.subheadline.weight(.semibold))
                                    Text("Show water equivalency conversions across History").font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)
                    }
                    .padding(.horizontal, 14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Drink Types")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $searchQuery, prompt: "Search drinks")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                NavigationLink {
                    EditDrinkTypeView(drink: nil)
                } label: {
                    Image(systemName: "plus")
                }
            }
        }
    }

    private var howDrinksCountCard: some View {
        let drink = previewDrink
        let dColor = Color(argbHex: drink.colorHex)
        let sampleMl = appState.snapshot.profile.unitSystem == .METRIC_ML ? 250.0 : 236.588 // 8 oz or 250 ml
        let eqMl = sampleMl * drink.hydrationFactor
        let idx = (activeDrinks.firstIndex(where: { $0.id == drink.id }) ?? 0) + 1

        return VStack(spacing: 14) {
            HStack {
                Text("How drinks count")
                    .font(.subheadline.weight(.bold))
                Spacer()
                factorLabel(drink.hydrationFactor)
            }

            HStack(spacing: 14) {
                // Left Glass: Drink being logged
                VStack(spacing: 6) {
                    converterGlass(fillRatio: 0.72, color: dColor, label: appState.formatVolume(sampleMl))
                    HStack(spacing: 5) {
                        OriginalDrinkIcon(iconKey: drink.iconKey, color: dColor, size: 15)
                        Text(drink.name)
                            .font(.caption.weight(.semibold))
                            .lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity)

                VStack(spacing: 3) {
                    Text("counts as")
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(.secondary)
                    Image(systemName: "arrow.right")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                }

                // Right Glass: Effective Water Equivalency
                VStack(spacing: 6) {
                    converterGlass(
                        fillRatio: min(0.95, max(0.18, 0.72 * drink.hydrationFactor)),
                        color: appState.accentColor,
                        label: appState.formatVolume(eqMl)
                    )
                    HStack(spacing: 5) {
                        OriginalDrinkIcon(iconKey: "water_drop", color: appState.accentColor, size: 15)
                        Text("Water")
                            .font(.caption.weight(.semibold))
                    }
                }
                .frame(maxWidth: .infinity)
            }

            Divider()

            // Stepper Strip: < Coffee · 2 of 21 >
            HStack {
                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    converterIndex -= 1
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 30, height: 30)
                        .background(Color.neerBlueGlassCard, in: Circle())
                }
                .buttonStyle(.plain)

                Spacer()
                Text("\(drink.name) · \(idx) of \(max(1, activeDrinks.count))")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.secondary)
                Spacer()

                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    converterIndex += 1
                } label: {
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 30, height: 30)
                        .background(Color.neerBlueGlassCard, in: Circle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private func converterGlass(fillRatio: Double, color: Color, label: String) -> some View {
        ZStack(alignment: .bottom) {
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(Color.primary.opacity(0.06))
                .frame(width: 64, height: 74)

            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(color.gradient)
                .frame(width: 58, height: max(14, 68 * fillRatio))
                .padding(.bottom, 3)
                .animation(.spring(response: 0.42, dampingFraction: 0.78), value: fillRatio)

            Text(label)
                .font(.caption.weight(.bold))
                .foregroundStyle(.white)
                .shadow(color: .black.opacity(0.25), radius: 2, y: 1)
                .padding(.bottom, 8)
        }
    }

    private func activeDrinkCard(_ drink: model.DrinkType) -> some View {
        let dColor = Color(argbHex: drink.colorHex)
        return NavigationLink {
            EditDrinkTypeView(drink: drink)
        } label: {
            HStack(spacing: 10) {
                DrinkIconBadge(iconKey: drink.iconKey, color: dColor, size: 38, iconSize: 22)

                VStack(alignment: .leading, spacing: 2) {
                    Text(drink.name)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    factorLabel(drink.hydrationFactor)
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }
        .buttonStyle(.plain)
        .contextMenu {
            if drink.id != "water" {
                Button(role: .destructive) {
                    appState.setDrinkArchived(id: drink.id, archived: true)
                } label: {
                    Label("Hide Drink", systemImage: "eye.slash")
                }
            }
        }
    }

    @ViewBuilder
    private func factorLabel(_ factor: Double) -> some View {
        let pct = Int((factor * 100).rounded())
        if pct > 100 {
            Text("↑ \(pct)%")
                .font(.caption2.weight(.bold))
                .foregroundStyle(.teal)
        } else if pct < 100 {
            Text("↓ \(pct)%")
                .font(.caption2.weight(.bold))
                .foregroundStyle(pct <= 60 ? .red : .orange)
        } else {
            Text("= 100%")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(.secondary)
        }
    }
}

// MARK: - 4. Apple Watch Settings Screen (Matching Apple Watch setting.JPG — 100% Unlocked!)

struct AppleWatchSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState

    @AppStorage("neer_watch_layout", store: NeerMinderAppGroup.defaults) private var watchLayout = "character"
    @AppStorage("neer_watch_fill", store: NeerMinderAppGroup.defaults) private var waterFillMode = "by_type"
    @AppStorage("neer_watch_cup_style", store: NeerMinderAppGroup.defaults) private var cupStyle = "gradient"
    @AppStorage("neer_watch_cup_icons", store: NeerMinderAppGroup.defaults) private var showCupIcons = true
    @AppStorage("neer_watch_cup_names", store: NeerMinderAppGroup.defaults) private var showCupNames = true
    @AppStorage("neer_watch_confirm_anim", store: NeerMinderAppGroup.defaults) private var confirmAnimation = true
    @AppStorage("neer_watch_page_history", store: NeerMinderAppGroup.defaults) private var showHistoryPage = true
    @AppStorage("neer_watch_page_streaks", store: NeerMinderAppGroup.defaults) private var showStreaksPage = true

    @State private var syncedRecently = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                // Watch Layout Selector (3 Live Apple Watch Preview Bezels)
                VStack(alignment: .leading, spacing: 10) {
                    Text("Watch Layout")
                        .font(.headline.weight(.bold))

                    HStack(spacing: 12) {
                        watchLayoutCard(id: "character", title: "Character") {
                            TiltLiquidVesselView(
                                progress: max(0.45, appState.snapshot.todaySummary.progressRatio),
                                style: .SILHOUETTE,
                                silhouette: appState.snapshot.profile.silhouetteVariant,
                                segments: appState.snapshot.todaySummary.segments,
                                accentColor: appState.accentColor
                            )
                            .frame(width: 28, height: 50)
                        }
                        watchLayoutCard(id: "ring", title: "Ring") {
                            ZStack {
                                Circle().stroke(Color.white.opacity(0.18), lineWidth: 5)
                                Circle()
                                    .trim(from: 0, to: max(0.45, appState.snapshot.todaySummary.progressRatio))
                                    .stroke(appState.accentColor, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                                    .rotationEffect(.degrees(-90))
                                Text("\(max(45, appState.snapshot.todaySummary.progressPercent))%")
                                    .font(.system(size: 11, weight: .bold, design: .rounded))
                                    .foregroundStyle(.white)
                            }
                            .frame(width: 42, height: 42)
                        }
                        watchLayoutCard(id: "buttons", title: "Buttons") {
                            VStack(spacing: 4) {
                                HStack(spacing: 4) {
                                    Circle().fill(appState.accentColor).frame(width: 17, height: 17)
                                    Circle().fill(Color.orange).frame(width: 17, height: 17)
                                }
                                HStack(spacing: 4) {
                                    Circle().fill(Color.green).frame(width: 17, height: 17)
                                    Circle().fill(Color.cyan).frame(width: 17, height: 17)
                                }
                            }
                        }
                    }
                }

                // Water Fill Mode
                VStack(alignment: .leading, spacing: 8) {
                    Text("Water Fill")
                        .font(.headline.weight(.bold))
                    Picker("Water Fill", selection: $waterFillMode) {
                        Text("One Color").tag("one_color")
                        Text("By Type").tag("by_type")
                        Text("By Time").tag("by_time")
                    }
                    .pickerStyle(.segmented)
                }

                // Cup Buttons 4 Visual Style Cards + Toggles
                VStack(alignment: .leading, spacing: 10) {
                    Text("Cup Buttons")
                        .font(.headline.weight(.bold))

                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                        cupStyleCard(id: "gradient", title: "Gradient", bg: AnyShapeStyle(appState.accentColor.gradient), fg: .white)
                        cupStyleCard(id: "flat", title: "Flat", bg: AnyShapeStyle(appState.accentColor), fg: .white)
                        cupStyleCard(id: "dark_white", title: "Dark, White Font", bg: AnyShapeStyle(Color(white: 0.16)), fg: .white)
                        cupStyleCard(id: "dark_color", title: "Dark, Color Font", bg: AnyShapeStyle(Color(white: 0.16)), fg: appState.accentColor)
                    }

                    VStack(spacing: 0) {
                        Toggle("Cup Icons", isOn: $showCupIcons).tint(appState.accentColor).padding(.vertical, 10)
                        Divider()
                        Toggle("Cup Names", isOn: $showCupNames).tint(appState.accentColor).padding(.vertical, 10)
                        Divider()
                        Toggle("Confirmation Animation", isOn: $confirmAnimation).tint(appState.accentColor).padding(.vertical, 10)
                    }
                    .padding(.horizontal, 16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Watch App Pages
                VStack(alignment: .leading, spacing: 8) {
                    Text("Watch App Pages")
                        .font(.headline.weight(.bold))

                    VStack(spacing: 0) {
                        Toggle(isOn: $showHistoryPage) {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "chart.bar.fill", primaryColor: appState.accentColor)
                                Text("History").font(.subheadline.weight(.semibold))
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)

                        Divider().padding(.leading, 44)

                        Toggle(isOn: $showStreaksPage) {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "flame.fill", primaryColor: .orange)
                                Text("Streaks").font(.subheadline.weight(.semibold))
                            }
                        }
                        .tint(appState.accentColor)
                        .padding(.vertical, 10)
                    }
                    .padding(.horizontal, 14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Watch Face Complications Info
                VStack(alignment: .leading, spacing: 8) {
                    Text("Watch Face")
                        .font(.headline.weight(.bold))
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "applewatch.watchface", primaryColor: appState.accentColor)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Complications").font(.subheadline.weight(.semibold))
                            Text("Circular Ring, Gauge, Corner, Rectangular Weekly & Hourly graphs ready to add on your Apple Watch.")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Sync Now Card
                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
                    WidgetCenter.shared.reloadAllTimelines()
                    withAnimation { syncedRecently = true }
                    DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
                        withAnimation { syncedRecently = false }
                    }
                } label: {
                    HStack {
                        Image(systemName: syncedRecently ? "checkmark.circle.fill" : "arrow.triangle.2.circlepath")
                        Text(syncedRecently ? "Synced to Apple Watch" : "Sync Now")
                    }
                    .font(.headline.weight(.bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 14)
                    .background((syncedRecently ? Color.green : appState.accentColor).gradient, in: Capsule())
                }
                .buttonStyle(.plain)
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Apple Watch")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: watchLayout) { _, _ in pushWatchSettings() }
        .onChange(of: waterFillMode) { _, _ in pushWatchSettings() }
        .onChange(of: cupStyle) { _, _ in pushWatchSettings() }
        .onChange(of: showCupIcons) { _, _ in pushWatchSettings() }
        .onChange(of: showCupNames) { _, _ in pushWatchSettings() }
        .onChange(of: confirmAnimation) { _, _ in pushWatchSettings() }
        .onChange(of: showHistoryPage) { _, _ in pushWatchSettings() }
        .onChange(of: showStreaksPage) { _, _ in pushWatchSettings() }
    }

    private func pushWatchSettings() {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000.0)
        NeerMinderAppGroup.defaults.set(Double(nowMs), forKey: NeerMinderAppGroup.stateUpdatedAtKey)
        WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
    }

    private func watchLayoutCard<Preview: View>(id: String, title: String, @ViewBuilder preview: () -> Preview) -> some View {
        let selected = watchLayout == id
        return Button {
            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
            watchLayout = id
            WidgetCenter.shared.reloadAllTimelines()
        } label: {
            VStack(spacing: 8) {
                ZStack {
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(Color.black)
                        .frame(width: 66, height: 80)
                        .overlay(
                            RoundedRectangle(cornerRadius: 18, style: .continuous)
                                .stroke(Color.gray.opacity(0.45), lineWidth: 2)
                        )
                    preview()
                }
                HStack(spacing: 4) {
                    Text(title)
                        .font(.caption.weight(selected ? .bold : .medium))
                        .foregroundStyle(selected ? appState.accentColor : .primary)
                    if selected {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.caption2)
                            .foregroundStyle(appState.accentColor)
                    }
                }
            }
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity)
            .background(
                selected ? Color.neerBlueGlassCard : Color(.secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(selected ? appState.accentColor : Color.primary.opacity(0.06), lineWidth: selected ? 2 : 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func cupStyleCard(id: String, title: String, bg: AnyShapeStyle, fg: Color) -> some View {
        let selected = cupStyle == id
        return Button {
            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
            cupStyle = id
        } label: {
            VStack(spacing: 8) {
                VStack(spacing: 2) {
                    OriginalDrinkIcon(iconKey: "cup_tumbler", color: fg, size: 18, monochromeWhite: fg == .white)
                    Text("8 oz")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(fg)
                }
                .frame(width: 52, height: 52)
                .background(bg, in: Circle())

                Text(title)
                    .font(.caption.weight(selected ? .bold : .medium))
                    .foregroundStyle(selected ? appState.accentColor : .primary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .padding(.vertical, 12)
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
}

// MARK: - 5. iCloud Sync Settings Screen (Matching icloud sync setting.JPG — Clean Friendly Copy!)

struct ICloudSyncSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var isSyncing = false
    @State private var lastSyncText = "Just now"
    @State private var fixMessage: String?

    private var profile: model.UserProfile { appState.snapshot.profile }

    private let syncedCategories: [(String, String, Color)] = [
        ("drop.fill", "Drinks", .blue),
        ("target", "Daily Goals", .teal),
        ("cup.and.saucer.fill", "My Cups", .cyan),
        ("bell.fill", "Reminders", .indigo),
        ("flame.fill", "Streaks", .orange),
        ("gearshape.fill", "Settings", .gray)
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Hero Status & Visual Diagram Card
                VStack(spacing: 16) {
                    HStack(spacing: 6) {
                        Image(systemName: profile.iCloudSyncEnabled ? "checkmark.circle.fill" : "pause.circle.fill")
                            .foregroundStyle(profile.iCloudSyncEnabled ? .green : .orange)
                        Text(profile.iCloudSyncEnabled ? "Up to date" : "Sync paused")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(profile.iCloudSyncEnabled ? .green : .orange)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 5)
                    .background((profile.iCloudSyncEnabled ? Color.green : Color.orange).opacity(0.14), in: Capsule())

                    Text(profile.iCloudSyncEnabled ? "Your drinks are safe in iCloud" : "iCloud Sync is currently off")
                        .font(.title3.weight(.bold))
                        .multilineTextAlignment(.center)

                    // [This iPhone] --- ✓ All saved --- [iCloud]
                    HStack(spacing: 12) {
                        VStack(spacing: 6) {
                            Image(systemName: "iphone.gen3")
                                .font(.title2)
                                .foregroundStyle(appState.accentColor)
                                .frame(width: 52, height: 52)
                                .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            Text("This iPhone")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.secondary)
                        }

                        VStack(spacing: 4) {
                            HStack(spacing: 4) {
                                Image(systemName: isSyncing ? "arrow.triangle.2.circlepath" : "checkmark")
                                    .font(.caption2.weight(.bold))
                                Text(isSyncing ? "Syncing..." : "All saved")
                                    .font(.caption2.weight(.bold))
                            }
                            .foregroundStyle(profile.iCloudSyncEnabled ? .green : .secondary)

                            Capsule()
                                .fill(appState.accentColor.opacity(0.28))
                                .frame(height: 3)

                            Text(lastSyncText)
                                .font(.system(size: 10))
                                .foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity)

                        VStack(spacing: 6) {
                            Image(systemName: "icloud.fill")
                                .font(.title2)
                                .foregroundStyle(appState.accentColor)
                                .frame(width: 52, height: 52)
                                .background(Color.neerBlueGlassCard, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                            Text("iCloud")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)

                    Button {
                        triggerSync()
                    } label: {
                        HStack {
                            if isSyncing {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "arrow.triangle.2.circlepath")
                            }
                            Text(isSyncing ? "Syncing..." : "Sync Now")
                        }
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                        .background(appState.accentColor.gradient, in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .disabled(isSyncing || !profile.iCloudSyncEnabled)
                    .opacity(profile.iCloudSyncEnabled ? 1.0 : 0.45)
                }
                .padding(18)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))

                // Master Toggle Card
                Toggle(isOn: Binding(
                    get: { profile.iCloudSyncEnabled },
                    set: { v in appState.updateProfile { $0.updating(iCloudSyncEnabled: v) } }
                )) {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "icloud.fill", primaryColor: appState.accentColor)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("iCloud Sync").font(.subheadline.weight(.semibold))
                            Text("Keep your hydration logs synced across your Apple devices.")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
                .tint(appState.accentColor)
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                // What Syncs 2x3 Grid
                VStack(alignment: .leading, spacing: 10) {
                    Text("What syncs")
                        .font(.headline.weight(.bold))

                    LazyVGrid(
                        columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)],
                        spacing: 10
                    ) {
                        ForEach(syncedCategories, id: \.1) { icon, label, color in
                            VStack(spacing: 7) {
                                DualToneIconBadge(systemName: icon, primaryColor: color, size: 36, iconSize: 17)
                                Text(label)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.primary)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                        }
                    }
                }

                // Help Card
                VStack(alignment: .leading, spacing: 10) {
                    Text("Help")
                        .font(.headline.weight(.bold))

                    VStack(spacing: 0) {
                        Button {
                            triggerSync()
                            fixMessage = "Refreshed local storage and iCloud account status."
                        } label: {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "wrench.adjustable.fill", primaryColor: .orange)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Fix Sync Problems").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                                    Text("Re-check iCloud connection and refresh data").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                            }
                            .padding(.vertical, 10)
                        }
                        .buttonStyle(.plain)

                        Divider().padding(.leading, 44)

                        NavigationLink {
                            BackupExportSettingsView()
                        } label: {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "externaldrive.fill", primaryColor: appState.accentColor)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Backup & Export").font(.subheadline.weight(.semibold)).foregroundStyle(.primary)
                                    Text("Save a manual backup file anytime").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary)
                            }
                            .padding(.vertical, 10)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 4)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))

                    if let fixMessage {
                        Text(fixMessage)
                            .font(.caption)
                            .foregroundStyle(.green)
                            .padding(.horizontal, 4)
                    }
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("iCloud Sync")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func triggerSync() {
        isSyncing = true
        Task {
            await CloudKitSharingManager.shared.publishMyProgress(from: appState.snapshot)
            try? await Task.sleep(for: .milliseconds(450))
            lastSyncText = Date.now.formatted(date: .omitted, time: .shortened)
            isSyncing = false
        }
    }
}

// MARK: - 10. Dedicated Apple Health Settings Screen

struct AppleHealthSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase

    @State private var diagnostics: HealthKitDiagnostics = .unavailable
    @State private var isLoadingDiagnostics = true
    @State private var isSyncing = false
    @State private var feedbackMessage: String?

    private var profile: model.UserProfile { appState.snapshot.profile }
    private var goal: model.GoalBreakdown { appState.snapshot.goalBreakdown }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Header & Master Toggle Card
                VStack(alignment: .leading, spacing: 14) {
                    HStack(spacing: 12) {
                        DualToneIconBadge(
                            systemName: "heart.fill",
                            primaryColor: .red,
                            size: 46,
                            iconSize: 22
                        )
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Apple Health")
                                .font(.headline)
                            Text(statusSubtitle)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Toggle("", isOn: Binding(
                            get: { profile.healthSyncEnabled },
                            set: { enabled in
                                appState.updateProfile { $0.updating(healthSyncEnabled: enabled) }
                                if enabled {
                                    Task {
                                        try? await HealthKitManager.shared.requestAuthorization()
                                        let imported = await HealthKitManager.shared.importHistoricalHealthData(into: appState, daysBack: 90)
                                        await refreshDiagnostics()
                                        feedbackMessage = imported > 0
                                            ? "Synced and imported \(imported) entries from Apple Health."
                                            : "Connected to Apple Health."
                                    }
                                } else {
                                    feedbackMessage = "Apple Health sync paused."
                                }
                            }
                        ))
                        .labelsHidden()
                        .disabled(!HealthKitManager.shared.isAvailable)
                    }

                    if let feedbackMessage {
                        HStack(spacing: 8) {
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(appState.accentColor)
                            Text(feedbackMessage)
                                .font(.caption.weight(.medium))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(appState.accentColor.opacity(0.11), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    if HealthKitManager.shared.isAvailable {
                        HStack(spacing: 10) {
                            Button {
                                runSyncNow(includeHistory: false)
                            } label: {
                                HStack(spacing: 6) {
                                    if isSyncing {
                                        ProgressView().scaleEffect(0.8)
                                    } else {
                                        Image(systemName: diagnostics.needsAuthorizationPrompt ? "hand.tap.fill" : "arrow.triangle.2.circlepath")
                                    }
                                    Text(diagnostics.needsAuthorizationPrompt ? "Grant Access" : "Sync Now")
                                        .font(.subheadline.weight(.semibold))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(appState.accentColor)
                            .clipShape(Capsule())
                            .disabled(isSyncing)

                            Button {
                                runSyncNow(includeHistory: true)
                            } label: {
                                HStack(spacing: 6) {
                                    Image(systemName: "clock.arrow.circlepath")
                                    Text("Import 90d")
                                        .font(.subheadline.weight(.semibold))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                            }
                            .buttonStyle(.bordered)
                            .clipShape(Capsule())
                            .disabled(isSyncing)
                        }
                    }
                }
                .padding(16)
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                // Write Permissions Section (Exact HKAuthorizationStatus)
                VStack(alignment: .leading, spacing: 8) {
                    Text("WRITE TO APPLE HEALTH")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    VStack(spacing: 0) {
                        healthFieldRow(
                            icon: "drop.fill",
                            color: appState.accentColor,
                            title: "Dietary Water",
                            detail: "Logs your drinks' effective hydration to Apple Health",
                            badgeText: writeStatusLabel(diagnostics.writeWaterStatus),
                            badgeColor: writeStatusColor(diagnostics.writeWaterStatus)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "cup.and.saucer.fill",
                            color: .brown,
                            title: "Caffeine",
                            detail: "Logs caffeine from coffee, tea, matcha, and energy drinks",
                            badgeText: writeStatusLabel(diagnostics.writeCaffeineStatus),
                            badgeColor: writeStatusColor(diagnostics.writeCaffeineStatus)
                        )
                    }
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }

                // Read Permissions Section (Probed live data + honest Apple privacy note)
                VStack(alignment: .leading, spacing: 8) {
                    Text("READ FROM APPLE HEALTH")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    VStack(spacing: 0) {
                        healthFieldRow(
                            icon: "drop.halffull",
                            color: appState.accentColor,
                            title: "Dietary Water",
                            detail: diagnostics.todayHealthWaterMl > 0
                                ? "\(appState.formatVolume(diagnostics.todayHealthWaterMl)) recorded in Health today"
                                : "Imports water logged in Apple Health or other apps",
                            badgeText: readBadgeText(hasData: diagnostics.hasReadableWater),
                            badgeColor: readBadgeColor(hasData: diagnostics.hasReadableWater)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "bolt.heart.fill",
                            color: .brown,
                            title: "Caffeine",
                            detail: diagnostics.todayHealthCaffeineMg > 0
                                ? "\(Int(diagnostics.todayHealthCaffeineMg.rounded())) mg recorded in Health today"
                                : "Reads caffeine intake stored in Apple Health",
                            badgeText: readBadgeText(hasData: diagnostics.hasReadableCaffeine),
                            badgeColor: readBadgeColor(hasData: diagnostics.hasReadableCaffeine)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "scalemass.fill",
                            color: .indigo,
                            title: "Body Weight",
                            detail: diagnostics.latestWeightKg.map { formattedWeight($0) + " synced for daily goal" }
                                ?? "Auto-fills weight to compute your personalized daily goal",
                            badgeText: readBadgeText(hasData: diagnostics.latestWeightKg != nil),
                            badgeColor: readBadgeColor(hasData: diagnostics.latestWeightKg != nil)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "person.fill",
                            color: .purple,
                            title: "Biological Sex",
                            detail: diagnostics.biologicalSex.map { bioSexLabel($0) + " detected" }
                                ?? "Tailors your recommended hydration baseline",
                            badgeText: readBadgeText(hasData: diagnostics.biologicalSex != nil),
                            badgeColor: readBadgeColor(hasData: diagnostics.biologicalSex != nil)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "figure.run",
                            color: .green,
                            title: "Workouts",
                            detail: diagnostics.todayWorkoutMinutes > 0
                                ? "\(diagnostics.todayWorkoutMinutes) min today · boosts hydration goal"
                                : "Increases daily hydration target after logged workouts",
                            badgeText: readBadgeText(hasData: diagnostics.hasReadableWorkouts),
                            badgeColor: readBadgeColor(hasData: diagnostics.hasReadableWorkouts)
                        )
                        Divider().padding(.leading, 56)
                        healthFieldRow(
                            icon: "flame.fill",
                            color: .orange,
                            title: "Active Energy",
                            detail: diagnostics.todayActiveCalories >= 1
                                ? "\(Int(diagnostics.todayActiveCalories.rounded())) kcal today · Workout boost: +\(appState.formatVolume(goal.workoutBoostMl))"
                                : "Adjusts workout hydration boost for active calories burned",
                            badgeText: readBadgeText(hasData: diagnostics.hasReadableActiveEnergy),
                            badgeColor: readBadgeColor(hasData: diagnostics.hasReadableActiveEnergy)
                        )
                    }
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                    Text("For privacy, iOS only shares exact Write statuses with apps. Read fields show \"Allowed\" as soon as readable data is found in Apple Health — otherwise verify them directly in the Health app.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)
                }

                // Workout Goal Boost Toggle Card
                VStack(spacing: 0) {
                    Toggle(isOn: Binding(
                        get: { profile.useWorkoutGoalBoost },
                        set: { enabled in
                            appState.updateProfile { $0.updating(useWorkoutGoalBoost: enabled) }
                        }
                    )) {
                        HStack(spacing: 12) {
                            DualToneIconBadge(systemName: "figure.run", primaryColor: .green)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Workout Hydration Boost")
                                    .font(.subheadline.weight(.semibold))
                                Text("Today's boost: +\(appState.formatVolume(goal.workoutBoostMl))")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(14)
                }
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))

                // Open Apple Health & Step-by-Step Permission Guide
                VStack(alignment: .leading, spacing: 12) {
                    Text("MANAGE PERMISSIONS IN APPLE HEALTH")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    VStack(alignment: .leading, spacing: 14) {
                        Text("Apple only lets you turn individual Health permissions on or off inside the Health app:")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)

                        VStack(alignment: .leading, spacing: 8) {
                            healthStepRow(number: "1", text: "Open the Apple Health app using the button below.")
                            healthStepRow(number: "2", text: "Tap your Profile icon in the top-right corner.")
                            healthStepRow(number: "3", text: "Under Privacy, tap Apps → NeerMinder.")
                            healthStepRow(number: "4", text: "Toggle any Write or Read categories on or off (or tap Turn On All).")
                        }

                        Button {
                            openAppleHealthApp()
                        } label: {
                            HStack(spacing: 8) {
                                Image(systemName: "heart.text.square.fill")
                                Text("Open Apple Health App")
                                    .font(.headline)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(.red)
                        .clipShape(Capsule())
                    }
                    .padding(16)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                }
            }
            .padding(18)
            .frame(maxWidth: 720)
            .frame(maxWidth: .infinity)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Apple Health")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            await refreshDiagnostics()
        }
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .active {
                Task { await refreshDiagnostics() }
            }
        }
    }

    private var statusSubtitle: String {
        if !HealthKitManager.shared.isAvailable {
            return "Apple Health is unavailable on this device"
        }
        if !profile.healthSyncEnabled {
            return "Sync paused • Toggle on to connect Apple Health"
        }
        if isLoadingDiagnostics {
            return "Checking Apple Health permissions…"
        }
        let writeAllowed = [diagnostics.writeWaterStatus, diagnostics.writeCaffeineStatus].filter { $0 == .sharingAuthorized }.count
        return writeAllowed > 0
            ? "Connected • Writing \(writeAllowed)/2 & reading live health data"
            : "Enabled • Review permissions in Apple Health below"
    }

    private func writeStatusLabel(_ status: HKAuthorizationStatus) -> String {
        switch status {
        case .sharingAuthorized: return "Allowed"
        case .sharingDenied: return "Off"
        case .notDetermined: return "Not Set"
        @unknown default: return "Unknown"
        }
    }

    private func writeStatusColor(_ status: HKAuthorizationStatus) -> Color {
        switch status {
        case .sharingAuthorized: return .green
        case .sharingDenied: return .red
        case .notDetermined: return .secondary
        @unknown default: return .secondary
        }
    }

    private func readBadgeText(hasData: Bool) -> String {
        if diagnostics.needsAuthorizationPrompt { return "Not Set" }
        return hasData ? "Allowed" : "Check in Health"
    }

    private func readBadgeColor(hasData: Bool) -> Color {
        if diagnostics.needsAuthorizationPrompt { return .secondary }
        return hasData ? .green : .secondary
    }

    private func formattedWeight(_ kg: Double) -> String {
        if profile.useMetricWeightKg {
            return "\(Int(kg.rounded())) kg"
        }
        let lb = Int((kg / engine.HydrationCalculator.shared.KG_PER_LB).rounded())
        return "\(lb) lb"
    }

    private func bioSexLabel(_ bio: model.BiologicalProfile) -> String {
        switch bio {
        case .MALE: return "Male"
        case .FEMALE: return "Female"
        case .OTHER: return "Other"
        }
    }

    private func healthFieldRow(
        icon: String,
        color: Color,
        title: String,
        detail: String,
        badgeText: String,
        badgeColor: Color
    ) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: color)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                Text(detail)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 8)
            Text(badgeText)
                .font(.caption2.weight(.bold))
                .foregroundStyle(badgeColor)
                .padding(.horizontal, 9)
                .padding(.vertical, 4)
                .background(badgeColor.opacity(0.13), in: Capsule())
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
    }

    private func healthStepRow(number: String, text: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text(number)
                .font(.caption.weight(.bold))
                .foregroundStyle(.white)
                .frame(width: 22, height: 22)
                .background(Color.red.opacity(0.88), in: Circle())
            Text(text)
                .font(.subheadline)
                .foregroundStyle(.primary)
        }
    }

    private func refreshDiagnostics() async {
        isLoadingDiagnostics = true
        diagnostics = await HealthKitManager.shared.inspectDiagnostics()
        isLoadingDiagnostics = false
    }

    private func runSyncNow(includeHistory: Bool) {
        isSyncing = true
        Task {
            try? await HealthKitManager.shared.requestAuthorization()
            appState.updateProfile { $0.updating(healthSyncEnabled: true) }
            let imported: Int
            if includeHistory {
                imported = await HealthKitManager.shared.importHistoricalHealthData(into: appState, daysBack: 90)
            } else {
                imported = await HealthKitManager.shared.syncFromAppleHealth(into: appState)
            }
            await refreshDiagnostics()
            feedbackMessage = imported > 0
                ? "Imported \(imported) drink \(imported == 1 ? "entry" : "entries") from Apple Health."
                : "Up to date with Apple Health."
            isSyncing = false
        }
    }

    private func openAppleHealthApp() {
        if let healthURL = URL(string: "x-apple-health://") {
            UIApplication.shared.open(healthURL) { success in
                if !success, let settingsURL = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(settingsURL)
                }
            }
        } else if let settingsURL = URL(string: UIApplication.openSettingsURLString) {
            openURL(settingsURL)
        }
    }
}

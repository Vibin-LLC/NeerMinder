import SwiftUI
import UIKit
import NeerMinderShared

// MARK: - Edit Drink Type Screen (Matching edit drink settings.jpg)

struct EditDrinkTypeView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    /// `nil` when creating a brand-new custom drink; non-nil when editing any existing drink.
    let existingDrink: model.DrinkType?

    @State private var name: String
    @State private var isActive: Bool
    @State private var hydrationPercent: Int
    @State private var selectedIconKey: String
    @State private var selectedColorHex: Int64
    @State private var customColor: Color
    @State private var showAllIconsSheet = false

    private struct NamedColor: Identifiable {
        let id: String
        let name: String
        let hex: Int64
    }

    private let colorPalette: [NamedColor] = [
        NamedColor(id: "blue", name: "Blue", hex: 0xFF2B8CEE),
        NamedColor(id: "amber", name: "Amber", hex: 0xFFE09F24),
        NamedColor(id: "brown", name: "Brown", hex: 0xFF6B4423),
        NamedColor(id: "orange", name: "Orange", hex: 0xFFF59E0B),
        NamedColor(id: "lime", name: "Lime", hex: 0xFF22C55E),
        NamedColor(id: "cyan", name: "Cyan", hex: 0xFF06B6D4),
        NamedColor(id: "silver", name: "Silver", hex: 0xFFCBD5E1),
        NamedColor(id: "espresso", name: "Espresso", hex: 0xFF3E2723),
        NamedColor(id: "mustard", name: "Mustard", hex: 0xFFD4A017),
        NamedColor(id: "red", name: "Red", hex: 0xFFB91C1C),
        NamedColor(id: "rust", name: "Rust", hex: 0xFFB46927),
        NamedColor(id: "olive", name: "Olive", hex: 0xFF9E9D76),
        NamedColor(id: "chocolate", name: "Chocolate", hex: 0xFF7C4A32),
        NamedColor(id: "slate", name: "Slate", hex: 0xFF94A3B8),
        NamedColor(id: "gray", name: "Gray", hex: 0xFF8B95A5),
        NamedColor(id: "green", name: "Green", hex: 0xFF52B755),
        NamedColor(id: "caramel", name: "Caramel", hex: 0xFFA1785B),
        NamedColor(id: "purple", name: "Purple", hex: 0xFF8B5CF6),
        NamedColor(id: "pink", name: "Pink", hex: 0xFFEC4899),
        NamedColor(id: "indigo", name: "Indigo", hex: 0xFF6366F1),
        NamedColor(id: "yellow", name: "Yellow", hex: 0xFFEAB308),
        NamedColor(id: "sand", name: "Sand", hex: 0xFFA89F7A),
        NamedColor(id: "copper", name: "Copper", hex: 0xFFC07A4B),
        NamedColor(id: "sage", name: "Sage", hex: 0xFF7CB36B)
    ]

    private let hydrationPresets: [(pct: Int, subtitle: String)] = [
        (0, "doesn't count"),
        (50, "like Liquor"),
        (80, "like Wine"),
        (90, "like Coffee"),
        (100, "like Water"),
        (120, "like Milk")
    ]

    init(drink: model.DrinkType?) {
        self.existingDrink = drink
        let initialHex: Int64 = drink?.colorHex ?? 0xFF2B8CEE
        _name = State(initialValue: drink?.name ?? "")
        _isActive = State(initialValue: !(drink?.isArchived ?? false))
        _hydrationPercent = State(initialValue: Int(((drink?.hydrationFactor ?? 1.0) * 100.0).rounded()))
        _selectedIconKey = State(initialValue: drink?.iconKey ?? "cup_tumbler")
        _selectedColorHex = State(initialValue: initialHex)
        _customColor = State(initialValue: Color(argbHex: initialHex))
    }

    private var isBuiltIn: Bool {
        guard let existingDrink else { return false }
        return model.DefaultCatalog.shared.defaultDrinks.contains { $0.id == existingDrink.id }
    }

    private var selectedSwiftColor: Color {
        Color(argbHex: selectedColorHex)
    }

    private var displayedQuickIcons: [String] {
        var icons = OriginalDrinkIcon.quickIconKeys
        if !icons.contains(selectedIconKey) {
            icons[0] = selectedIconKey
        }
        return icons
    }

    private var canSave: Bool {
        !name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Live Preview Card
                previewCard

                // Name Section
                VStack(alignment: .leading, spacing: 8) {
                    sectionHeader("Name", subtitle: "used when you log a drink and with Siri")

                    HStack(spacing: 10) {
                        TextField("Drink name (e.g. Matcha Latte)", text: $name)
                            .font(.body.weight(.medium))
                            .textInputAutocapitalization(.words)
                        Image(systemName: "pencil")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(appState.accentColor)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Active Toggle Card
                if existingDrink?.id != "water" {
                    Toggle(isOn: $isActive) {
                        HStack(spacing: 12) {
                            DualToneIconBadge(systemName: "eye.fill", primaryColor: appState.accentColor)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Active")
                                    .font(.subheadline.weight(.semibold))
                                Text("Off moves it to Hidden drinks")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                    .tint(appState.accentColor)
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // Hydration Impact Section
                VStack(alignment: .leading, spacing: 8) {
                    sectionHeader("Hydration Impact", subtitle: "sets how much of it counts toward your goal")
                    hydrationImpactCard
                }

                // Icon Section (5x2 Quick Grid + All icons sheet launcher)
                VStack(alignment: .leading, spacing: 8) {
                    sectionHeader("Icon", subtitle: "the picture when you log it")
                    iconSelectionCard
                }

                // Color Section (24 named swatches + Custom ColorPicker wheel)
                VStack(alignment: .leading, spacing: 8) {
                    sectionHeader("Color", subtitle: "tints it when you log and in History")
                    colorSelectionCard
                }

                // Reset to defaults / Delete custom drink
                if let existingDrink {
                    Button(role: .destructive) {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        appState.deleteCustomDrink(id: existingDrink.id)
                        dismiss()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: isBuiltIn ? "arrow.counterclockwise" : "trash")
                                .font(.subheadline.weight(.semibold))
                            Text(isBuiltIn ? "Reset to defaults" : "Delete drink")
                                .font(.subheadline.weight(.semibold))
                        }
                        .foregroundStyle(.red)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle(existingDrink == nil ? "New Drink Type" : "Edit Drink Type")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button("Save") {
                    saveDrink()
                }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.white)
                .padding(.horizontal, 14)
                .padding(.vertical, 6)
                .background(appState.accentColor, in: Capsule())
                .disabled(!canSave)
                .opacity(canSave ? 1.0 : 0.45)
            }
        }
        .sheet(isPresented: $showAllIconsSheet) {
            DrinkIconPickerSheet(
                selectedIconKey: $selectedIconKey,
                tintColor: selectedSwiftColor
            )
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
        }
    }

    // MARK: - Live Preview Card

    private var previewCard: some View {
        let displayTitle = name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "New Drink" : name
        let sampleMl = appState.snapshot.profile.unitSystem == .METRIC_ML ? 250.0 : 236.588 // 8 oz or 250 ml
        let eqMl = sampleMl * (Double(hydrationPercent) / 100.0)
        let goalMl = appState.snapshot.goalBreakdown.totalGoalMl
        let arrow = hydrationPercent > 100 ? "↑" : (hydrationPercent < 100 ? "↓" : "=")

        return VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(selectedSwiftColor)
                        .frame(width: 58, height: 58)
                    OriginalDrinkIcon(
                        iconKey: selectedIconKey,
                        color: .white,
                        size: 30,
                        monochromeWhite: true
                    )
                }

                VStack(alignment: .leading, spacing: 3) {
                    Text(displayTitle)
                        .font(.title3.weight(.bold))
                        .lineLimit(1)
                    HStack(spacing: 4) {
                        Text(arrow)
                            .foregroundStyle(hydrationPercent > 100 ? .teal : (hydrationPercent < 100 ? appState.accentColor : .secondary))
                            .fontWeight(.bold)
                        Text("counts as \(hydrationPercent)% of water")
                            .foregroundStyle(.secondary)
                    }
                    .font(.subheadline)
                }
                Spacer()
            }

            Divider()

            VStack(alignment: .leading, spacing: 2) {
                Text("\(appState.formatVolume(sampleMl)) of \(displayTitle)")
                    .font(.subheadline.weight(.bold))
                HStack(spacing: 4) {
                    Text("counts as")
                        .foregroundStyle(.secondary)
                    Text(appState.formatVolume(eqMl))
                        .fontWeight(.bold)
                        .foregroundStyle(appState.accentColor)
                    Text("of your \(appState.formatVolume(goalMl)) goal")
                        .foregroundStyle(.secondary)
                }
                .font(.subheadline)
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    // MARK: - Hydration Impact Card

    private var hydrationImpactCard: some View {
        VStack(spacing: 16) {
            HStack {
                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    hydrationPercent = max(0, hydrationPercent - 5)
                } label: {
                    Image(systemName: "minus")
                        .font(.title3.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 44, height: 44)
                        .background(Color.neerBlueGlassCard, in: Circle())
                }
                .buttonStyle(.plain)

                Spacer()

                VStack(spacing: 2) {
                    Text("\(hydrationPercent)%")
                        .font(.system(size: 36, weight: .bold, design: .rounded))
                        .contentTransition(.numericText())
                    HStack(spacing: 4) {
                        Text("of water")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                        Image(systemName: hydrationPercent > 100 ? "chevron.up" : (hydrationPercent < 100 ? "chevron.down" : "equal"))
                            .font(.caption.weight(.bold))
                            .foregroundStyle(hydrationPercent > 100 ? .teal : appState.accentColor)
                    }
                }

                Spacer()

                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    hydrationPercent = min(150, hydrationPercent + 5)
                } label: {
                    Image(systemName: "plus")
                        .font(.title3.weight(.bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 44, height: 44)
                        .background(Color.neerBlueGlassCard, in: Circle())
                }
                .buttonStyle(.plain)
            }

            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)],
                spacing: 8
            ) {
                ForEach(hydrationPresets, id: \.pct) { preset in
                    let selected = hydrationPercent == preset.pct
                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        hydrationPercent = preset.pct
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            VStack(spacing: 2) {
                                Text("\(preset.pct)%")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(.primary)
                                Text(preset.subtitle)
                                    .font(.caption2)
                                    .foregroundStyle(selected ? appState.accentColor : .secondary)
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(
                                selected ? Color.neerBlueGlassCard : Color.primary.opacity(0.05),
                                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .stroke(selected ? appState.accentColor : Color.clear, lineWidth: 2)
                            )

                            if selected {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.caption)
                                    .foregroundStyle(appState.accentColor)
                                    .padding(4)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    // MARK: - Icon Selection Card

    private var iconSelectionCard: some View {
        VStack(spacing: 14) {
            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 5),
                spacing: 12
            ) {
                ForEach(displayedQuickIcons, id: \.self) { key in
                    let selected = selectedIconKey == key
                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        selectedIconKey = key
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            ZStack {
                                Circle()
                                    .fill(selectedSwiftColor)
                                    .frame(width: 44, height: 44)
                                OriginalDrinkIcon(iconKey: key, color: .white, size: 22, monochromeWhite: true)
                            }
                            .padding(4)
                            .background(
                                selected ? Color.neerBlueGlassCard : Color.clear,
                                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 14, style: .continuous)
                                    .stroke(selected ? appState.accentColor : Color.clear, lineWidth: 2)
                            )

                            if selected {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.caption)
                                    .foregroundStyle(appState.accentColor)
                                    .background(Circle().fill(.white).padding(1))
                                    .offset(x: 2, y: -2)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
            }

            Divider()

            Button {
                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                showAllIconsSheet = true
            } label: {
                HStack(spacing: 12) {
                    Image(systemName: "square.grid.2x2.fill")
                        .font(.title3)
                        .foregroundStyle(appState.accentColor)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("All icons")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                        Text("Search the full icon set (\(OriginalDrinkIcon.fullIconCatalog.count) icons)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
            }
            .buttonStyle(.plain)
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    // MARK: - Color Selection Card

    private var colorSelectionCard: some View {
        VStack(spacing: 14) {
            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)],
                spacing: 8
            ) {
                ForEach(colorPalette) { swatch in
                    let selected = selectedColorHex == swatch.hex
                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        selectedColorHex = swatch.hex
                        customColor = Color(argbHex: swatch.hex)
                    } label: {
                        HStack(spacing: 7) {
                            ZStack {
                                Circle()
                                    .fill(Color(argbHex: swatch.hex))
                                    .frame(width: 22, height: 22)
                                if selected {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 10, weight: .bold))
                                        .foregroundStyle(.white)
                                }
                            }
                            Text(swatch.name)
                                .font(.caption.weight(selected ? .bold : .medium))
                                .foregroundStyle(.primary)
                                .lineLimit(1)
                                .minimumScaleFactor(0.75)
                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, 9)
                        .padding(.vertical, 8)
                        .background(
                            selected ? Color.neerBlueGlassCard : Color.primary.opacity(0.05),
                            in: Capsule()
                        )
                        .overlay(
                            Capsule().stroke(selected ? appState.accentColor : Color.clear, lineWidth: 2)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }

            Divider()

            ColorPicker(selection: $customColor, supportsOpacity: false) {
                Text("Custom color")
                    .font(.subheadline.weight(.medium))
            }
            .onChange(of: customColor) { _, newColor in
                selectedColorHex = hexFromColor(newColor)
            }
        }
        .padding(16)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private func sectionHeader(_ title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.headline.weight(.bold))
            Text(subtitle).font(.caption).foregroundStyle(.secondary)
        }
    }

    private func saveDrink() {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }

        let id = existingDrink?.id ?? "custom_\(Int(Date().timeIntervalSince1970))"
        let updated = model.DrinkType(
            id: id,
            name: trimmed,
            category: existingDrink?.category ?? .CUSTOM,
            hydrationFactor: Double(hydrationPercent) / 100.0,
            colorHex: selectedColorHex,
            iconKey: selectedIconKey,
            caffeineMgPer100Ml: existingDrink?.caffeineMgPer100Ml ?? 0.0,
            alcoholAbvPercent: existingDrink?.alcoholAbvPercent ?? 0.0,
            isCustom: true,
            isArchived: existingDrink?.id == "water" ? false : !isActive
        )
        appState.saveCustomDrink(updated)
        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
        dismiss()
    }

    private func hexFromColor(_ color: Color) -> Int64 {
        let uiColor = UIColor(color)
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 1
        uiColor.getRed(&r, green: &g, blue: &b, alpha: &a)
        let ri = Int64(max(0, min(255, Int((r * 255).rounded()))))
        let gi = Int64(max(0, min(255, Int((g * 255).rounded()))))
        let bi = Int64(max(0, min(255, Int((b * 255).rounded()))))
        return (0xFF << 24) | (ri << 16) | (gi << 8) | bi
    }
}

// MARK: - Full Icon Picker Sheet (Matching icon select screen-nonexpanded.heic & expanded.jpg)

struct DrinkIconPickerSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    @Binding var selectedIconKey: String
    let tintColor: Color

    @State private var searchQuery = ""

    private var filteredIcons: [DrinkIconOption] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return OriginalDrinkIcon.fullIconCatalog }
        return OriginalDrinkIcon.fullIconCatalog.filter {
            $0.name.lowercased().contains(q) || $0.keywords.lowercased().contains(q)
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            // Top Header: Liquid Glass × button + centered "Icon" title
            HStack {
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 38, height: 38)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()
                Text("Icon")
                    .font(.headline.weight(.bold))
                Spacer()
                Color.clear.frame(width: 38, height: 38)
            }
            .padding(.horizontal, 18)
            .padding(.top, 14)
            .padding(.bottom, 10)

            // 5-Column Full Icon Grid
            ScrollView {
                if filteredIcons.isEmpty {
                    ContentUnavailableView("No Matching Icons", systemImage: "magnifyingglass", description: Text("Try searching \"coffee\", \"water\", \"tea\", or \"bottle\"."))
                        .padding(.top, 40)
                } else {
                    LazyVGrid(
                        columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 5),
                        spacing: 16
                    ) {
                        ForEach(filteredIcons) { option in
                            let selected = selectedIconKey == option.id
                            Button {
                                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                                selectedIconKey = option.id
                                dismiss()
                            } label: {
                                ZStack {
                                    Circle()
                                        .fill(tintColor)
                                        .frame(width: 50, height: 50)
                                    OriginalDrinkIcon(
                                        iconKey: option.id,
                                        color: .white,
                                        size: 25,
                                        monochromeWhite: true
                                    )
                                }
                                .padding(4)
                                .overlay {
                                    if selected {
                                        Circle()
                                            .stroke(appState.accentColor, lineWidth: 2.5)
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(option.name)
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 8)
                    .padding(.bottom, 86)
                }
            }
        }
        .background(Color.neerCanvasBackground)
        .overlay(alignment: .bottom) {
            // Floating Liquid Glass Search Bar pinned at bottom (matching reference screenshots!)
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(.secondary)
                TextField("Search", text: $searchQuery)
                    .textFieldStyle(.plain)
                if !searchQuery.isEmpty {
                    Button { searchQuery = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .glassEffect(.regular.interactive(), in: .capsule)
            .padding(.horizontal, 22)
            .padding(.bottom, 16)
        }
    }
}

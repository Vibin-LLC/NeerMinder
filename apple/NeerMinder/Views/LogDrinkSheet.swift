import SwiftUI
import NeerMinderShared

/// Clean, effortless full-screen "Other Drinks" experience with 3-row horizontal drink pills,
/// compact date/time pills, tactile numeric keypad, and zero clutter.
struct LogDrinkSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    var preselectedDate: Date? = nil
    var onOpenSmartVoice: (() -> Void)? = nil

    @State private var selectedDrinkId: String = "water"
    @State private var amountText: String = "8"
    @State private var entryUnit: model.UnitSystem = .US_OZ
    @State private var didInitUnit = false
    @State private var logDate: Date = .now
    @State private var showDatePicker = false
    @State private var showTimePicker = false
    @State private var showSearch = false
    @State private var searchQuery = ""
    @AppStorage("neer_home_use_picker", store: NeerMinderAppGroup.defaults) private var useWheelPicker = false

    private static let allEntryUnits: [model.UnitSystem] = [.US_OZ, .UK_OZ, .METRIC_ML, .METRIC_L, .US_PT]

    private static let minValidEntryMl: Double = 10.0
    private static let maxValidEntryMl: Double = 5000.0

    private var unitSuffix: String {
        engine.HydrationCalculator.shared.unitLabel(unitSystem: entryUnit)
    }

    private func unitMenuTitle(_ unit: model.UnitSystem) -> String {
        switch unit {
        case .US_OZ: "US Fluid Ounces (oz)"
        case .UK_OZ: "UK Fluid Ounces (uk oz)"
        case .METRIC_ML: "Milliliters (ml)"
        case .METRIC_L: "Liters (L)"
        case .US_PT: "US Pints (pt)"
        @unknown default: engine.HydrationCalculator.shared.unitLabel(unitSystem: unit)
        }
    }

    private var selectedDrink: model.DrinkType {
        appState.snapshot.allDrinks.first { $0.id == selectedDrinkId } ?? appState.snapshot.allDrinks.first!
    }

    private var numericDisplayValue: Double {
        Double(amountText) ?? 0.0
    }

    private var volumeMl: Double {
        engine.HydrationCalculator.shared.fromDisplayVolume(displayValue: numericDisplayValue, unitSystem: entryUnit)
    }

    /// Switches the per-entry unit WITHOUT converting the entered digits.
    /// Keeps the exact number if its volume in the new unit is reasonable (10 mL – 5,000 mL);
    /// otherwise resets to "0" so extreme/tiny values don't slip through.
    private func applyEntryUnit(_ targetUnit: model.UnitSystem) {
        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
        let rawVal = numericDisplayValue
        withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
            entryUnit = targetUnit
            if rawVal > 0 {
                let candidateMl = engine.HydrationCalculator.shared.fromDisplayVolume(
                    displayValue: rawVal,
                    unitSystem: targetUnit
                )
                if candidateMl < Self.minValidEntryMl || candidateMl > Self.maxValidEntryMl {
                    amountText = "0"
                }
            }
        }
    }

    private func cycleEntryUnit() {
        let idx = Self.allEntryUnits.firstIndex(of: entryUnit) ?? 0
        let nextUnit = Self.allEntryUnits[(idx + 1) % Self.allEntryUnits.count]
        applyEntryUnit(nextUnit)
    }

    private var effectiveMl: Double {
        engine.HydrationCalculator.shared.computeEffectiveHydrationMl(volumeMl: volumeMl, drinkType: selectedDrink)
    }

    private var filteredDrinks: [model.DrinkType] {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if q.isEmpty { return appState.snapshot.allDrinks }
        return appState.snapshot.allDrinks.filter { $0.name.lowercased().contains(q) }
    }

    /// Splits drinks into 3 balanced horizontal rows in a clean scrollable pill rail.
    private var drinkRows: [[model.DrinkType]] {
        let all = filteredDrinks
        var rows: [[model.DrinkType]] = [[], [], []]
        for (i, d) in all.enumerated() {
            rows[i % 3].append(d)
        }
        return rows
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Color.neerCanvasBackground.ignoresSafeArea()

            VStack(spacing: 14) {
                // Top Bar: Mic (Smart Voice Log) | "Other Drinks" | Close ×
                HStack {
                    Button {
                        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                        if let onOpenSmartVoice {
                            onOpenSmartVoice()
                        } else {
                            dismiss()
                        }
                    } label: {
                        Image(systemName: "mic.fill")
                            .font(.system(size: 16, weight: .semibold))
                            .foregroundStyle(appState.accentColor)
                            .frame(width: 42, height: 42)
                            .glassEffect(.regular.interactive(), in: .circle)
                    }
                    .buttonStyle(.plain)

                    Spacer()

                    Text("Other Drinks")
                        .font(.headline.weight(.bold))

                    Spacer()

                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(appState.accentColor)
                            .frame(width: 42, height: 42)
                            .glassEffect(.regular.interactive(), in: .circle)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 18)
                .padding(.top, 8)

                // Large Centered Amount (Tap to cycle unit; long-press for quick unit picker!)
                VStack(spacing: 4) {
                    Button {
                        cycleEntryUnit()
                    } label: {
                        HStack(alignment: .firstTextBaseline, spacing: 6) {
                            Text("\(amountText.isEmpty ? "0" : amountText)")
                                .font(.system(size: 40, weight: .bold, design: .rounded).monospacedDigit())
                                .foregroundStyle(.primary)
                                .contentTransition(.numericText())

                            HStack(spacing: 3) {
                                Text(unitSuffix)
                                    .font(.title3.weight(.bold))
                                Image(systemName: "arrow.triangle.2.circlepath")
                                    .font(.caption2.weight(.bold))
                            }
                            .foregroundStyle(appState.accentColor)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(appState.accentColor.opacity(0.12), in: Capsule())
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 4)
                        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .contextMenu {
                        ForEach(Self.allEntryUnits, id: \.self) { unit in
                            Button {
                                applyEntryUnit(unit)
                            } label: {
                                if unit == entryUnit {
                                    Label(unitMenuTitle(unit), systemImage: "checkmark")
                                } else {
                                    Text(unitMenuTitle(unit))
                                }
                            }
                        }
                    }
                    .accessibilityLabel("Change entry unit, currently \(unitSuffix). Hold for all units.")

                    Text(selectedDrink.name)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)

                    if abs(selectedDrink.hydrationFactor - 1.0) > 0.01 && numericDisplayValue > 0 {
                        Text("\(effectiveMl >= 0 ? "+" : "")\(appState.formatVolume(effectiveMl)) water equivalent (\(Int((selectedDrink.hydrationFactor * 100).rounded()))%)")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(effectiveMl < 0 ? .red : appState.accentColor)
                    }
                }
                .padding(.top, 4)

                if showSearch {
                    HStack {
                        Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
                        TextField("Filter drinks...", text: $searchQuery)
                            .textFieldStyle(.plain)
                        if !searchQuery.isEmpty {
                            Button { searchQuery = "" } label: {
                                Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(.regularMaterial, in: Capsule())
                    .padding(.horizontal, 20)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }

                // Drink Selector: Native Scroll Wheel (when "Use Picker" is enabled) OR 3-Row Staggered Pill Rail
                if useWheelPicker {
                    Picker("Drink Type", selection: $selectedDrinkId) {
                        ForEach(filteredDrinks, id: \.id) { drink in
                            Text(drink.name).tag(drink.id)
                        }
                    }
                    .pickerStyle(.wheel)
                    .frame(height: 164)
                    .padding(.horizontal, 18)
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        VStack(alignment: .leading, spacing: 10) {
                            ForEach(0..<drinkRows.count, id: \.self) { rowIdx in
                                HStack(spacing: 10) {
                                    ForEach(drinkRows[rowIdx], id: \.id) { drink in
                                        drinkPill(drink)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.vertical, 4)
                    }
                    .frame(height: 174)
                }

                Spacer(minLength: 4)

                // Date & Time Liquid Glass Pills
                HStack(spacing: 10) {
                    Button {
                        showDatePicker = true
                    } label: {
                        Label(logDate.formatted(date: .abbreviated, time: .omitted), systemImage: "calendar")
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.primary)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(.regularMaterial, in: Capsule())
                            .overlay(Capsule().stroke(.primary.opacity(0.08), lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    Button {
                        showTimePicker = true
                    } label: {
                        Label(logDate.formatted(date: .omitted, time: .shortened), systemImage: "clock")
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.primary)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(.regularMaterial, in: Capsule())
                            .overlay(Capsule().stroke(.primary.opacity(0.08), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }

                // Tactile Numeric Keypad (1..9, ., 0, ⌫)
                keypadGrid
                    .padding(.horizontal, 18)

                // Primary Add CTA
                Button {
                    commitLog()
                } label: {
                    Text("Add")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(width: 196, height: 50)
                        .background(appState.accentColor.gradient, in: Capsule())
                        .shadow(color: appState.accentColor.opacity(0.28), radius: 10, y: 4)
                }
                .buttonStyle(.plain)
                .disabled(numericDisplayValue <= 0)
                .opacity(numericDisplayValue <= 0 ? 0.5 : 1.0)
                .padding(.top, 4)
                .padding(.bottom, 18)
            }

            // Bottom-Right Floating Search Glass Circle
            Button {
                withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) {
                    showSearch.toggle()
                    if !showSearch { searchQuery = "" }
                }
            } label: {
                Image(systemName: showSearch ? "xmark" : "magnifyingglass")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(.primary)
                    .frame(width: 46, height: 46)
                    .glassEffect(.regular.interactive(), in: .circle)
            }
            .buttonStyle(.plain)
            .padding(.trailing, 20)
            .padding(.bottom, 18)
        }
        .onAppear {
            if let preselectedDate { logDate = preselectedDate }
            if !didInitUnit {
                didInitUnit = true
                let appUnit = appState.snapshot.profile.unitSystem
                entryUnit = appUnit
                amountText = appUnit == .METRIC_ML ? "250" : (appUnit == .METRIC_L ? "0.25" : (appUnit == .US_PT ? "1" : "8"))
            }
        }
        .sheet(isPresented: $showDatePicker) {
            NavigationStack {
                DatePicker("Date", selection: $logDate, displayedComponents: .date)
                    .datePickerStyle(.graphical)
                    .padding()
                    .navigationTitle("Select Date")
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showDatePicker = false }
                        }
                    }
            }
            .presentationDetents([.medium])
        }
        .sheet(isPresented: $showTimePicker) {
            NavigationStack {
                DatePicker("Time", selection: $logDate, displayedComponents: .hourAndMinute)
                    .datePickerStyle(.wheel)
                    .labelsHidden()
                    .padding()
                    .navigationTitle("Select Time")
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showTimePicker = false }
                        }
                    }
            }
            .presentationDetents([.fraction(0.35)])
        }
    }

    private func drinkPill(_ drink: model.DrinkType) -> some View {
        let isSelected = drink.id == selectedDrinkId
        let drinkColor = Color(argbHex: drink.colorHex)
        return Button {
            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
            withAnimation(.spring(response: 0.28, dampingFraction: 0.80)) {
                selectedDrinkId = drink.id
            }
        } label: {
            HStack(spacing: 8) {
                OriginalDrinkIcon(
                    iconKey: drink.iconKey,
                    color: drinkColor,
                    size: 20
                )

                Text(drink.name)
                    .font(.subheadline.weight(isSelected ? .bold : .medium))
                    .foregroundStyle(isSelected ? drinkColor : .primary.opacity(0.75))
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(
                isSelected ? drinkColor.opacity(0.14) : Color(.secondarySystemGroupedBackground).opacity(0.95),
                in: RoundedRectangle(cornerRadius: 16, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(isSelected ? drinkColor : Color.primary.opacity(0.07), lineWidth: isSelected ? 2.0 : 1.0)
            )
        }
        .buttonStyle(.plain)
    }

    private var keypadGrid: some View {
        let keys: [[String]] = [
            ["1", "2", "3"],
            ["4", "5", "6"],
            ["7", "8", "9"],
            [".", "0", "⌫"]
        ]
        return VStack(spacing: 9) {
            ForEach(keys, id: \.self) { row in
                HStack(spacing: 10) {
                    ForEach(row, id: \.self) { key in
                        Button {
                            handleKey(key)
                        } label: {
                            Group {
                                if key == "⌫" {
                                    Image(systemName: "delete.left")
                                        .font(.system(size: 17, weight: .semibold))
                                        .foregroundStyle(.red)
                                } else {
                                    Text(key)
                                        .font(.title3.weight(.medium))
                                        .foregroundStyle(.primary)
                                }
                            }
                            .frame(maxWidth: .infinity)
                            .frame(height: 44)
                            .background(Color(.secondarySystemGroupedBackground).opacity(0.92), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12, style: .continuous)
                                    .stroke(Color.primary.opacity(0.06), lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private func handleKey(_ key: String) {
        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
        switch key {
        case "⌫":
            if !amountText.isEmpty { amountText.removeLast() }
        case ".":
            if !amountText.contains(".") {
                amountText = amountText.isEmpty ? "0." : amountText + "."
            }
        default:
            if amountText == "0" {
                amountText = key
            } else if amountText.count < 6 {
                amountText += key
            }
        }
    }

    private func commitLog() {
        guard volumeMl > 0 else { return }
        let ts = Int64(logDate.timeIntervalSince1970 * 1000.0)
        let entry = appState.logDrink(
            volumeMl: volumeMl,
            drinkTypeId: selectedDrinkId,
            note: nil,
            source: .MANUAL,
            timestampEpochMs: ts
        )
        Task {
            if appState.snapshot.profile.healthSyncEnabled {
                await HealthKitManager.shared.writeDrinkEntry(entry)
            }
        }
        dismiss()
    }
}

import SwiftUI
import NeerMinderShared

/// Full-screen Voice & Text Water Logging screen for fast natural-language multi-drink & time entry,
/// powered by NeerMinder's 100% on-device hybrid engine (instant KMP parser + optional Apple Intelligence).
struct NaturalLanguageSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    private struct VoiceDrinkRow: Identifiable {
        let id = UUID()
        let parsed: nlp.ParsedDrinkItem
        var timestamp: Date
        var isLogged: Bool = false
    }

    var initialDemoInput: String? = nil

    @State private var nlEngine = NaturalLanguageEngine()
    @State private var inputText: String = ""
    @State private var rows: [VoiceDrinkRow] = []
    @State private var hasSearched: Bool = false
    @State private var editingTimeRowId: UUID?
    @State private var pulseListening: Bool = false
    @FocusState private var isTextFocused: Bool

    private let maxChars = 300

    private var unloggedRows: [VoiceDrinkRow] {
        rows.filter { !$0.isLogged }
    }

    private var cardSurface: Color {
        colorScheme == .dark ? Color(.secondarySystemGroupedBackground) : .white
    }

    private var cardBorder: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.primary.opacity(0.08)
    }

    private var buttonBlue: Color {
        appState.accentColor
    }

    var body: some View {
        ZStack {
            Color.neerCanvasBackground
                .ignoresSafeArea()
                .onTapGesture {
                    isTextFocused = false
                }

            VStack(spacing: 0) {
                topBar

                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 18) {
                        inputCardSection

                        if !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            searchActionBar
                        } else if isTextFocused {
                            focusedMicRow
                        }

                        if let err = nlEngine.voiceError {
                            Text(err)
                                .font(.caption)
                                .foregroundStyle(.orange)
                                .padding(.horizontal, 4)
                        }

                        if !rows.isEmpty {
                            detectedDrinksList
                        } else if hasSearched && !nlEngine.isParsingWithAI && !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            noMatchHint
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 14)
                    .padding(.bottom, 120)
                }
            }
        }
        .safeAreaInset(edge: .bottom) {
            bottomActionOverlay
        }
        .sheet(item: Binding(
            get: { editingTimeRowId.flatMap { id in rows.first(where: { $0.id == id }) } },
            set: { if $0 == nil { editingTimeRowId = nil } }
        )) { row in
            timeEditSheet(for: row)
        }
        .onChange(of: inputText) { oldValue, newValue in
            // Pressing Return on an empty field immediately dismisses the keyboard
            if newValue.contains("\n") && newValue.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                inputText = ""
                isTextFocused = false
                return
            }
            if newValue.count > maxChars {
                inputText = String(newValue.prefix(maxChars))
                return
            }
            let trimmed = newValue.trimmingCharacters(in: .whitespacesAndNewlines)
            if trimmed.isEmpty {
                rows = []
                hasSearched = false
            } else {
                // Instant <1ms Tier 1 live parse so results appear immediately as you type or speak
                let fastItems = nlEngine.parseFast(text: trimmed, using: appState)
                if !fastItems.isEmpty {
                    applyParsedItems(fastItems)
                }
            }
        }
        .onChange(of: nlEngine.transcript) { _, newTranscript in
            if !newTranscript.isEmpty {
                inputText = String(newTranscript.prefix(maxChars))
            }
        }
        .onChange(of: nlEngine.isRecording) { _, recording in
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) {
                pulseListening = recording
            }
            if !recording && !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Task { await runSearch(dismissKeyboard: true) }
            }
        }
        .onDisappear {
            nlEngine.stopRecording()
        }
        .task {
            if let demo = initialDemoInput, !demo.isEmpty, inputText.isEmpty {
                inputText = demo
                await runSearch(dismissKeyboard: true)
            }
        }
    }

    // MARK: - Top Navigation Bar

    private var topBar: some View {
        HStack {
            Button {
                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                nlEngine.stopRecording()
                dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(buttonBlue)
                    .frame(width: 44, height: 44)
                    .background(cardSurface, in: Circle())
                    .overlay(Circle().stroke(cardBorder, lineWidth: 1))
                    .shadow(color: .black.opacity(colorScheme == .dark ? 0.25 : 0.06), radius: 8, y: 2)
            }
            .buttonStyle(.plain)

            Spacer()

            Text("Voice Log")
                .font(.system(size: 18, weight: .semibold))
                .foregroundStyle(.primary)

            Spacer()

            if !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    nlEngine.stopRecording()
                    nlEngine.transcript = ""
                    inputText = ""
                    rows = []
                    hasSearched = false
                } label: {
                    Image(systemName: "arrow.counterclockwise")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(buttonBlue)
                        .frame(width: 44, height: 44)
                        .background(cardSurface, in: Circle())
                        .overlay(Circle().stroke(cardBorder, lineWidth: 1))
                        .shadow(color: .black.opacity(colorScheme == .dark ? 0.25 : 0.06), radius: 8, y: 2)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Start again")
            } else {
                Color.clear
                    .frame(width: 44, height: 44)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 10)
        .padding(.bottom, 8)
    }

    // MARK: - Input Card ("Voice & Text Water Logging" + 0/300)

    private var inputCardSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Text("Voice & Text Water Logging")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(.primary)

                Spacer()

                Text("\(inputText.count)/\(maxChars)")
                    .font(.subheadline)
                    .monospacedDigit()
                    .foregroundStyle(.secondary)
            }

            ZStack(alignment: .topLeading) {
                TextEditor(text: $inputText)
                    .focused($isTextFocused)
                    .scrollContentBackground(.hidden)
                    .font(.system(size: 16))
                    .foregroundStyle(.primary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .frame(minHeight: 122, maxHeight: 150)

                if inputText.isEmpty {
                    Text("Type or speak your Drink (e.g., 10 oz Juice, 10 oz Water)")
                        .font(.system(size: 16))
                        .foregroundStyle(Color(.placeholderText))
                        .padding(.horizontal, 17)
                        .padding(.vertical, 18)
                        .allowsHitTesting(false)
                }
            }
            .background(cardSurface, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(
                        nlEngine.isRecording ? Color.red.opacity(0.6) : cardBorder,
                        lineWidth: nlEngine.isRecording ? 1.5 : 1
                    )
            )
            .shadow(color: .black.opacity(colorScheme == .dark ? 0.18 : 0.03), radius: 8, y: 2)
        }
    }

    // MARK: - Inline Mic Button (when typing on empty field, matching Screenshot 3)

    private var focusedMicRow: some View {
        HStack {
            Spacer()
            Button {
                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                isTextFocused = false
                nlEngine.toggleVoiceRecording()
            } label: {
                Image(systemName: nlEngine.isRecording ? "stop.circle.fill" : "mic.fill")
                    .font(.system(size: 22, weight: .medium))
                    .foregroundStyle(nlEngine.isRecording ? .red : buttonBlue)
                    .frame(width: 40, height: 40)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(nlEngine.isRecording ? "Stop listening" : "Start voice dictation")
        }
        .padding(.top, -6)
    }

    // MARK: - Action Bar (Centered "Search" pill that never truncates + compact mic toggle)

    private var searchActionBar: some View {
        ZStack {
            Button {
                HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                Task { await runSearch(dismissKeyboard: true) }
            } label: {
                HStack(spacing: 6) {
                    if nlEngine.isParsingWithAI {
                        ProgressView()
                            .tint(.white)
                            .scaleEffect(0.85)
                    }
                    Text("Search")
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundStyle(.white)
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                }
                .padding(.horizontal, 40)
                .padding(.vertical, 13)
                .background(buttonBlue, in: Capsule())
                .shadow(color: buttonBlue.opacity(0.28), radius: 10, y: 4)
            }
            .buttonStyle(.plain)
            .fixedSize(horizontal: true, vertical: false)
            .disabled(nlEngine.isParsingWithAI)

            HStack {
                Spacer()
                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    isTextFocused = false
                    nlEngine.toggleVoiceRecording()
                } label: {
                    Image(systemName: nlEngine.isRecording ? "waveform.circle.fill" : "mic.fill")
                        .font(.system(size: 20, weight: .medium))
                        .foregroundStyle(nlEngine.isRecording ? .red : buttonBlue)
                        .frame(width: 40, height: 40)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(nlEngine.isRecording ? "Stop listening" : "Voice dictation")
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.top, 2)
    }

    // MARK: - Detected Drinks List (matching Screenshot 1 cards)

    private var detectedDrinksList: some View {
        VStack(spacing: 12) {
            ForEach(rows) { row in
                detectedDrinkCard(row)
            }
        }
        .padding(.top, 10)
    }

    private func detectedDrinkCard(_ row: VoiceDrinkRow) -> some View {
        let drink = model.DefaultCatalog.shared.findDrink(
            id: row.parsed.drinkTypeId,
            customDrinks: appState.snapshot.allDrinks
        )
        let titleText = formattedDrinkLine(item: row.parsed, drink: drink)
        let timeText = formattedRowTime(row.timestamp)

        return HStack(spacing: 14) {
            DrinkIconBadge(
                iconKey: drink.iconKey,
                color: Color(argbHex: drink.colorHex),
                size: 46,
                iconSize: 23
            )

            VStack(alignment: .leading, spacing: 3) {
                Text(titleText)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(.primary)

                Button {
                    if !row.isLogged {
                        editingTimeRowId = row.id
                    }
                } label: {
                    Text(timeText)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
            }

            Spacer()

            Button {
                logSingleRow(row)
            } label: {
                Image(systemName: row.isLogged ? "checkmark.circle.fill" : "plus.circle.fill")
                    .font(.system(size: 32))
                    .foregroundStyle(row.isLogged ? .green : buttonBlue)
                    .contentTransition(.symbolEffect(.replace))
            }
            .buttonStyle(.plain)
            .disabled(row.isLogged)
            .accessibilityLabel(row.isLogged ? "Logged \(row.parsed.drinkName)" : "Log \(row.parsed.drinkName)")
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 14)
        .background(cardSurface, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 28, style: .continuous)
                .stroke(cardBorder, lineWidth: 1)
        )
        .shadow(color: .black.opacity(colorScheme == .dark ? 0.16 : 0.03), radius: 8, y: 2)
        .opacity(row.isLogged ? 0.65 : 1.0)
    }

    private var noMatchHint: some View {
        VStack(spacing: 6) {
            Text("No drinks detected yet")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
            Text("Try something like \"2oz water at 3pm 5oz milk 2pm\" or \"16oz water rn\"")
                .font(.caption)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 20)
    }

    // MARK: - Bottom Overlay ("Log All" pill OR Large Circular Mic button, matching Screenshots 1 & 2)

    @ViewBuilder
    private var bottomActionOverlay: some View {
        if !unloggedRows.isEmpty {
            VStack(spacing: 0) {
                Button {
                    logAllRemaining()
                } label: {
                    Text(unloggedRows.count == rows.count ? "Log All" : "Log All (\(unloggedRows.count))")
                        .font(.system(size: 18, weight: .semibold))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 16)
                        .background(buttonBlue, in: Capsule())
                        .shadow(color: buttonBlue.opacity(0.30), radius: 12, y: 4)
                }
                .buttonStyle(.plain)
                .padding(.horizontal, 52)
                .padding(.bottom, 18)
                .padding(.top, 8)
            }
        } else if !isTextFocused {
            VStack(spacing: 10) {
                if nlEngine.isRecording {
                    Text("Listening… Tap to stop")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.red)
                }

                Button {
                    HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                    nlEngine.toggleVoiceRecording()
                } label: {
                    ZStack {
                        if nlEngine.isRecording {
                            Circle()
                                .fill(Color.red.opacity(0.22))
                                .frame(width: pulseListening ? 94 : 74, height: pulseListening ? 94 : 74)
                        }
                        Circle()
                            .fill(nlEngine.isRecording ? Color.red : buttonBlue)
                            .frame(width: 68, height: 68)
                            .shadow(
                                color: (nlEngine.isRecording ? Color.red : buttonBlue).opacity(0.32),
                                radius: 14,
                                y: 6
                            )
                        Image(systemName: nlEngine.isRecording ? "stop.fill" : "mic.fill")
                            .font(.system(size: nlEngine.isRecording ? 24 : 28, weight: .semibold))
                            .foregroundStyle(.white)
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel(nlEngine.isRecording ? "Stop listening" : "Speak drinks")
            }
            .padding(.bottom, 22)
            .padding(.top, 8)
        }
    }

    // MARK: - Optional Time Adjustment Sheet

    private func timeEditSheet(for row: VoiceDrinkRow) -> some View {
        let binding = Binding<Date>(
            get: { rows.first(where: { $0.id == row.id })?.timestamp ?? row.timestamp },
            set: { newDate in
                if let idx = rows.firstIndex(where: { $0.id == row.id }) {
                    rows[idx].timestamp = newDate
                }
            }
        )
        return NavigationStack {
            VStack(spacing: 16) {
                DatePicker("Drink Time", selection: binding, displayedComponents: [.date, .hourAndMinute])
                    .datePickerStyle(.wheel)
                    .labelsHidden()
                Spacer()
            }
            .padding()
            .navigationTitle("Adjust Time")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { editingTimeRowId = nil }
                }
            }
        }
        .presentationDetents([.fraction(0.38)])
    }

    // MARK: - Parsing & Logging Actions

    private func runSearch(dismissKeyboard: Bool) async {
        if dismissKeyboard {
            isTextFocused = false
        }
        if nlEngine.isRecording {
            nlEngine.stopRecording()
        }
        let items = await nlEngine.parse(text: inputText, using: appState, allowAIEnhancement: true)
        hasSearched = true
        applyParsedItems(items)
    }

    private func applyParsedItems(_ items: [nlp.ParsedDrinkItem]) {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000.0)
        rows = items.map { item in
            let tsMs = item.timestampEpochMs ?? nowMs
            return VoiceDrinkRow(
                parsed: item,
                timestamp: Date(timeIntervalSince1970: TimeInterval(tsMs) / 1000.0),
                isLogged: false
            )
        }
    }

    private func logSingleRow(_ row: VoiceDrinkRow) {
        guard let idx = rows.firstIndex(where: { $0.id == row.id }), !rows[idx].isLogged else { return }
        let tsMs = Int64(rows[idx].timestamp.timeIntervalSince1970 * 1000.0)
        let entry = appState.logDrink(
            volumeMl: row.parsed.volumeMl,
            drinkTypeId: row.parsed.drinkTypeId,
            note: row.parsed.rawPhrase,
            source: .NATURAL_LANGUAGE,
            timestampEpochMs: tsMs
        )
        withAnimation(.spring(response: 0.3, dampingFraction: 0.78)) {
            rows[idx].isLogged = true
        }
        HapticsManager.shared.playPourSplash(enabled: appState.snapshot.profile.hapticsEnabled)
        Task {
            if appState.snapshot.profile.healthSyncEnabled {
                await HealthKitManager.shared.writeDrinkEntry(entry)
            }
        }
        if unloggedRows.isEmpty {
            nlEngine.stopRecording()
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                dismiss()
            }
        }
    }

    private func logAllRemaining() {
        let remaining = unloggedRows
        guard !remaining.isEmpty else { return }
        var createdEntries: [model.DrinkEntry] = []
        for row in remaining {
            let tsMs = Int64(row.timestamp.timeIntervalSince1970 * 1000.0)
            let entry = appState.logDrink(
                volumeMl: row.parsed.volumeMl,
                drinkTypeId: row.parsed.drinkTypeId,
                note: row.parsed.rawPhrase,
                source: .NATURAL_LANGUAGE,
                timestampEpochMs: tsMs
            )
            createdEntries.append(entry)
        }
        HapticsManager.shared.playPourSplash(enabled: appState.snapshot.profile.hapticsEnabled)
        Task {
            if appState.snapshot.profile.healthSyncEnabled {
                for entry in createdEntries {
                    await HealthKitManager.shared.writeDrinkEntry(entry)
                }
            }
        }
        nlEngine.stopRecording()
        dismiss()
    }

    // MARK: - Formatting Helpers (e.g. "Water - 2oz" / "Milk - 5oz (6)" & "03:00 PM")

    private func formattedDrinkLine(item: nlp.ParsedDrinkItem, drink: model.DrinkType) -> String {
        let volStr = appState.formatVolume(item.volumeMl, includeUnit: true)
            .replacingOccurrences(of: " oz", with: "oz")
            .replacingOccurrences(of: " ml", with: "ml")
        let eqMl = engine.HydrationCalculator.shared.computeEffectiveHydrationMl(
            volumeMl: item.volumeMl,
            drinkType: drink
        )
        if abs(drink.hydrationFactor - 1.0) > 0.01 {
            let eqNum = appState.formatVolume(eqMl, includeUnit: false)
            return "\(item.drinkName) - \(volStr) (\(eqNum))"
        }
        return "\(item.drinkName) - \(volStr)"
    }

    private func formattedRowTime(_ date: Date) -> String {
        let cal = Calendar.current
        let formatter = DateFormatter()
        formatter.dateFormat = "hh:mm a"
        let timeOnly = formatter.string(from: date)
        if cal.isDateInYesterday(date) {
            return "Yesterday, \(timeOnly)"
        }
        return timeOnly
    }
}

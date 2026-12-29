import SwiftUI
import NeerMinderShared

// MARK: - 1. Liquid Glass "Your name" Modal Sheet (Matching Profile Edit Name Screenshot!)

struct YourNameModalSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    @State private var draftName: String
    @FocusState private var isFieldFocused: Bool

    init(currentName: String) {
        _draftName = State(initialValue: currentName)
    }

    private var canSave: Bool {
        !draftName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 24) {
            // Top Header: Liquid Glass × | "Your name" | Solid Blue ✓
            HStack {
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 40, height: 40)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()

                Text("Your name")
                    .font(.headline.weight(.bold))

                Spacer()

                Button {
                    commitSave()
                } label: {
                    Image(systemName: "checkmark")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 40, height: 40)
                        .background(appState.accentColor, in: Circle())
                        .shadow(color: appState.accentColor.opacity(0.28), radius: 8, y: 3)
                }
                .buttonStyle(.plain)
                .disabled(!canSave)
                .opacity(canSave ? 1.0 : 0.45)
            }
            .padding(.top, 16)

            // Large Centered Auto-Focused Name Field
            TextField("Your name", text: $draftName)
                .font(.system(size: 28, weight: .bold, design: .rounded))
                .multilineTextAlignment(.center)
                .textInputAutocapitalization(.words)
                .autocorrectionDisabled()
                .submitLabel(.done)
                .focused($isFieldFocused)
                .onSubmit { commitSave() }
                .padding(.horizontal, 12)

            Spacer(minLength: 8)
        }
        .padding(.horizontal, 20)
        .background(Color.neerCanvasBackground)
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                isFieldFocused = true
            }
        }
    }

    private func commitSave() {
        let trimmed = draftName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
        appState.updateProfile { $0.updating(displayName: trimmed) }
        dismiss()
    }
}

// MARK: - 2. Notification Messages Hub (Matching Notification Messages Screenshot!)

struct NotificationMessagesHubView: View {
    @Environment(NeerMinderAppState.self) private var appState

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                messageCategoryRow(
                    title: "First Water Level Messages",
                    bucket: .FIRST_WATER_LEVEL
                )
                messageCategoryRow(
                    title: "Below Water Level Messages",
                    bucket: .BELOW_WATER_LEVEL
                )
                messageCategoryRow(
                    title: "Above Water Level Messages",
                    bucket: .ABOVE_WATER_LEVEL
                )
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Notification Messages")
        .navigationBarTitleDisplayMode(.inline)
    }

    private func messageCategoryRow(title: String, bucket: reminders.ReminderMessageBucket) -> some View {
        NavigationLink {
            ReminderMessageBucketView(bucket: bucket)
        } label: {
            HStack {
                Text(title)
                    .font(.body.weight(.medium))
                    .foregroundStyle(.primary)
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 18)
            .background(Color(.secondarySystemGroupedBackground), in: Capsule())
            .overlay(
                Capsule().stroke(Color.primary.opacity(0.06), lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 3. Message Category Editor (First / Below / Above Water Level!)

struct ReminderMessageBucketView: View {
    @Environment(NeerMinderAppState.self) private var appState
    let bucket: reminders.ReminderMessageBucket

    @State private var showAddCustomSheet = false

    private var r: model.ReminderSettings { appState.snapshot.reminderSettings }
    private var profile: model.UserProfile { appState.snapshot.profile }
    private var goalMl: Double { appState.snapshot.goalBreakdown.totalGoalMl }

    private var navTitle: String {
        switch bucket {
        case .FIRST_WATER_LEVEL: "First Water Level"
        case .BELOW_WATER_LEVEL: "Below Water Level"
        case .ABOVE_WATER_LEVEL: "Above Water Level"
        @unknown default: "Messages"
        }
    }

    private var defaultTemplates: [reminders.ReminderMessageTemplate] {
        reminders.ReminderPlanner.shared.defaultTemplatesFor(bucket: bucket)
    }

    private var customMessages: [String] {
        switch bucket {
        case .FIRST_WATER_LEVEL: r.customFirstMessages
        case .BELOW_WATER_LEVEL: r.customBelowMessages
        case .ABOVE_WATER_LEVEL: r.customAboveMessages
        @unknown default: []
        }
    }

    private var disabledSet: Set<String> {
        Set(r.disabledMessageIds)
    }

    private func renderedPreview(_ template: String) -> String {
        reminders.ReminderPlanner.shared.formatMessageTemplate(
            template: template,
            displayName: profile.displayName,
            goalMl: goalMl,
            currentMl: goalMl * 0.70,
            expectedPercent: 100,
            unitSystem: profile.unitSystem,
            twoDecimals: profile.showTwoDecimals
        )
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Active Messages")
                    .font(.headline.weight(.bold))
                    .padding(.horizontal, 4)

                VStack(spacing: 0) {
                    // Built-in default messages with tappable checkmarks
                    ForEach(Array(defaultTemplates.enumerated()), id: \.element.id) { idx, item in
                        let isEnabled = !disabledSet.contains(item.id)
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            toggleDefaultMessage(id: item.id)
                        } label: {
                            HStack(alignment: .center, spacing: 14) {
                                Text(renderedPreview(item.template))
                                    .font(.subheadline)
                                    .foregroundStyle(isEnabled ? .primary : .secondary)
                                    .multilineTextAlignment(.leading)
                                    .frame(maxWidth: .infinity, alignment: .leading)

                                Image(systemName: "checkmark")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(isEnabled ? appState.accentColor : .clear)
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 14)
                        }
                        .buttonStyle(.plain)

                        Divider().padding(.leading, 16)
                    }

                    // User's Custom Messages
                    ForEach(Array(customMessages.enumerated()), id: \.offset) { idx, msg in
                        HStack(alignment: .center, spacing: 14) {
                            Text(renderedPreview(msg))
                                .font(.subheadline)
                                .foregroundStyle(.primary)
                                .multilineTextAlignment(.leading)
                                .frame(maxWidth: .infinity, alignment: .leading)

                            Button(role: .destructive) {
                                removeCustomMessage(at: idx)
                            } label: {
                                Image(systemName: "trash")
                                    .font(.caption)
                                    .foregroundStyle(.red.opacity(0.75))
                            }
                            .buttonStyle(.plain)

                            Image(systemName: "checkmark")
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(appState.accentColor)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 14)

                        Divider().padding(.leading, 16)
                    }

                    // Add Custom Message CTA at bottom of card
                    Button {
                        HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                        showAddCustomSheet = true
                    } label: {
                        Text("Add Custom Message")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(appState.accentColor)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 16)
                    }
                    .buttonStyle(.plain)
                }
                .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .stroke(Color.primary.opacity(0.06), lineWidth: 1)
                )
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle(navTitle)
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showAddCustomSheet) {
            AddCustomReminderMessageSheet(onSave: { newMessage in
                addCustomMessage(newMessage)
            })
            .presentationDetents([.height(250)])
        }
    }

    private func toggleDefaultMessage(id: String) {
        var next = disabledSet
        if next.contains(id) {
            next.remove(id)
        } else {
            // Keep at least one message active across defaults + customs
            let remainingActive = defaultTemplates.filter { !next.contains($0.id) && $0.id != id }.count + customMessages.count
            guard remainingActive > 0 else { return }
            next.insert(id)
        }
        saveReminderSettings(disabledMessageIds: Array(next).sorted())
    }

    private func addCustomMessage(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        switch bucket {
        case .FIRST_WATER_LEVEL:
            saveReminderSettings(customFirstMessages: r.customFirstMessages + [trimmed])
        case .BELOW_WATER_LEVEL:
            saveReminderSettings(customBelowMessages: r.customBelowMessages + [trimmed])
        case .ABOVE_WATER_LEVEL:
            saveReminderSettings(customAboveMessages: r.customAboveMessages + [trimmed])
        @unknown default:
            break
        }
    }

    private func removeCustomMessage(at index: Int) {
        switch bucket {
        case .FIRST_WATER_LEVEL:
            var list = r.customFirstMessages
            if list.indices.contains(index) { list.remove(at: index) }
            saveReminderSettings(customFirstMessages: list)
        case .BELOW_WATER_LEVEL:
            var list = r.customBelowMessages
            if list.indices.contains(index) { list.remove(at: index) }
            saveReminderSettings(customBelowMessages: list)
        case .ABOVE_WATER_LEVEL:
            var list = r.customAboveMessages
            if list.indices.contains(index) { list.remove(at: index) }
            saveReminderSettings(customAboveMessages: list)
        @unknown default:
            break
        }
    }

    private func saveReminderSettings(
        disabledMessageIds: [String]? = nil,
        customFirstMessages: [String]? = nil,
        customBelowMessages: [String]? = nil,
        customAboveMessages: [String]? = nil
    ) {
        let updated = model.ReminderSettings(
            enabled: r.enabled,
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
            disabledMessageIds: disabledMessageIds ?? r.disabledMessageIds,
            customFirstMessages: customFirstMessages ?? r.customFirstMessages,
            customBelowMessages: customBelowMessages ?? r.customBelowMessages,
            customAboveMessages: customAboveMessages ?? r.customAboveMessages
        )
        appState.updateReminderSettings(updated)
        Task { await ReminderManager.shared.rescheduleReminders(using: appState) }
    }
}

// MARK: - 4. Liquid Glass "Custom Message" Input Sheet (Matching "Your name" Paradigm!)

struct AddCustomReminderMessageSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss

    let onSave: (String) -> Void

    @State private var draft = ""
    @FocusState private var isFocused: Bool

    private var canSave: Bool {
        !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 18) {
            HStack {
                Button { dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 40, height: 40)
                        .glassEffect(.regular.interactive(), in: .circle)
                }
                .buttonStyle(.plain)

                Spacer()
                Text("Custom Message")
                    .font(.headline.weight(.bold))
                Spacer()

                Button {
                    commit()
                } label: {
                    Image(systemName: "checkmark")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 40, height: 40)
                        .background(appState.accentColor, in: Circle())
                }
                .buttonStyle(.plain)
                .disabled(!canSave)
                .opacity(canSave ? 1.0 : 0.45)
            }
            .padding(.top, 16)

            TextField("e.g. Hey {name}, grab a cold glass of water!", text: $draft, axis: .vertical)
                .font(.title3.weight(.semibold))
                .multilineTextAlignment(.center)
                .lineLimit(2...4)
                .focused($isFocused)

            Text("Tip: Use {name}, {goal}, or {percent} to personalize automatically.")
                .font(.caption)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)

            Spacer(minLength: 4)
        }
        .padding(.horizontal, 20)
        .background(Color.neerCanvasBackground)
        .onAppear {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                isFocused = true
            }
        }
    }

    private func commit() {
        let trimmed = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        onSave(trimmed)
        dismiss()
    }
}

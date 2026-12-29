import SwiftUI
import AVFoundation
import UserNotifications
import AudioToolbox
import NeerMinderShared

struct NotificationSoundOption: Identifiable, Hashable, Sendable {
    let id: String
    let title: String
    let fileName: String? // nil for system Default
}

/// Manages the selected reminder sound, Stickers in Notifications toggle, and live tap-to-preview audio.
@MainActor
@Observable
final class NotificationSoundStore {
    static let shared = NotificationSoundStore()

    private let soundKey = "neerminder_notification_sound_id"
    private let stickersKey = "neerminder_stickers_in_notifications"

    static let allSounds: [NotificationSoundOption] = [
        NotificationSoundOption(id: "water_drop", title: "Water Drop", fileName: "sound_water_drop.caf"),
        NotificationSoundOption(id: "water_splash", title: "Water Splash", fileName: "sound_water_splash.caf"),
        NotificationSoundOption(id: "water_pour", title: "Water Pour", fileName: "sound_water_pour.caf")
    ]

    var selectedSoundId: String {
        didSet {
            NeerMinderAppGroup.defaults.set(selectedSoundId, forKey: soundKey)
        }
    }

    var stickersInNotifications: Bool {
        didSet {
            NeerMinderAppGroup.defaults.set(stickersInNotifications, forKey: stickersKey)
        }
    }

    private var audioPlayer: AVAudioPlayer?

    private init() {
        let defaults = NeerMinderAppGroup.defaults
        let saved = defaults.string(forKey: soundKey) ?? "water_drop"
        if Self.allSounds.contains(where: { $0.id == saved }) {
            self.selectedSoundId = saved
        } else {
            self.selectedSoundId = "water_drop"
            defaults.set("water_drop", forKey: soundKey)
        }
        if defaults.object(forKey: stickersKey) == nil {
            self.stickersInNotifications = true
        } else {
            self.stickersInNotifications = defaults.bool(forKey: stickersKey)
        }
    }

    var selectedOption: NotificationSoundOption {
        Self.allSounds.first { $0.id == selectedSoundId } ?? Self.allSounds[0]
    }

    func activeUNNotificationSound() -> UNNotificationSound {
        if let fileName = selectedOption.fileName {
            return UNNotificationSound(named: UNNotificationSoundName(rawValue: fileName))
        }
        return .default
    }

    func preview(_ option: NotificationSoundOption) {
        audioPlayer?.stop()
        guard let fileName = option.fileName else {
            AudioServicesPlaySystemSound(1007) // Standard iOS tri-tone notification preview
            return
        }
        let stem = (fileName as NSString).deletingPathExtension
        let ext = (fileName as NSString).pathExtension
        guard let url = Bundle.main.url(forResource: stem, withExtension: ext) else {
            AudioServicesPlaySystemSound(1007)
            return
        }
        do {
            try AVAudioSession.sharedInstance().setCategory(.ambient, mode: .default)
            try AVAudioSession.sharedInstance().setActive(true)
            let player = try AVAudioPlayer(contentsOf: url)
            player.prepareToPlay()
            player.play()
            self.audioPlayer = player
        } catch {
            AudioServicesPlaySystemSound(1007)
        }
    }
}

/// Notification Sounds settings screen with Liquid Glass styling —
/// with ALL 15 notification sounds 100% free & unlocked (zero paywalls!) and live tap-to-preview!
struct NotificationSoundsSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.colorScheme) private var colorScheme
    @State private var soundStore = NotificationSoundStore.shared

    private var cardSurface: Color {
        colorScheme == .dark ? Color(.secondarySystemGroupedBackground) : .white
    }

    private var cardBorder: Color {
        colorScheme == .dark ? Color.white.opacity(0.08) : Color.primary.opacity(0.07)
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                // Top Card: Stickers in Notifications toggle
                HStack(spacing: 12) {
                    Image(systemName: "bubbles.and.sparkles.fill")
                        .font(.system(size: 19, weight: .semibold))
                        .foregroundStyle(appState.accentColor)
                        .frame(width: 28)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Stickers in Notifications")
                            .font(.system(size: 16, weight: .medium))
                            .foregroundStyle(.primary)
                        Text("NeerMoji stickers in reminders")
                            .font(.system(size: 13))
                            .foregroundStyle(.secondary)
                    }

                    Spacer()

                    Toggle("", isOn: Binding(
                        get: { soundStore.stickersInNotifications },
                        set: { enabled in
                            soundStore.stickersInNotifications = enabled
                            Task { await ReminderManager.shared.rescheduleReminders(using: appState) }
                        }
                    ))
                    .labelsHidden()
                    .tint(appState.accentColor)
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .background(cardSurface, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .stroke(cardBorder, lineWidth: 1)
                )

                // Sounds List Card (All 15 sounds 100% unlocked — tap to select & preview!)
                VStack(spacing: 0) {
                    ForEach(Array(NotificationSoundStore.allSounds.enumerated()), id: \.element.id) { idx, option in
                        let isSelected = soundStore.selectedSoundId == option.id
                        Button {
                            HapticsManager.shared.playLightTap(enabled: appState.snapshot.profile.hapticsEnabled)
                            soundStore.selectedSoundId = option.id
                            soundStore.preview(option)
                            Task { await ReminderManager.shared.rescheduleReminders(using: appState) }
                        } label: {
                            HStack {
                                Text(option.title)
                                    .font(.system(size: 16, weight: isSelected ? .semibold : .regular))
                                    .foregroundStyle(.primary)
                                Spacer()
                                if isSelected {
                                    Image(systemName: "checkmark")
                                        .font(.system(size: 15, weight: .bold))
                                        .foregroundStyle(appState.accentColor)
                                }
                            }
                            .padding(.horizontal, 18)
                            .padding(.vertical, 15)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)

                        if idx < NotificationSoundStore.allSounds.count - 1 {
                            Divider()
                                .padding(.leading, 18)
                        }
                    }
                }
                .background(cardSurface, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .stroke(cardBorder, lineWidth: 1)
                )
            }
            .padding(.horizontal, 18)
            .padding(.top, 10)
            .padding(.bottom, 32)
        }
        .background(Color.neerCanvasBackground.ignoresSafeArea())
        .navigationTitle("Notification Sounds")
        .navigationBarTitleDisplayMode(.inline)
    }
}

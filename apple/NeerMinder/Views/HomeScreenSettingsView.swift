import SwiftUI
import NeerMinderShared

/// Clean Home Screen Settings (Default / Ring / Layered previews,
/// Water Fill mode, Water Level Indicator, On Home toggles, Logging & Motion toggles).
struct HomeLookSettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var showCharacterSheet = false

    @AppStorage("neer_home_layout", store: NeerMinderAppGroup.defaults) private var homeLayout = "default"
    @AppStorage("neer_home_water_fill", store: NeerMinderAppGroup.defaults) private var waterFillMode = "one_color"
    @AppStorage("neer_home_water_level_indicator", store: NeerMinderAppGroup.defaults) private var waterLevelIndicator = false
    @AppStorage("neer_home_show_calendar", store: NeerMinderAppGroup.defaults) private var showCalendar = true
    @AppStorage("neer_home_show_share", store: NeerMinderAppGroup.defaults) private var showShareButton = true
    @AppStorage("neer_home_menu_style", store: NeerMinderAppGroup.defaults) private var menuStyle = "circular"
    @AppStorage("neer_home_voice_in_menu", store: NeerMinderAppGroup.defaults) private var voiceInMenu = true
    @AppStorage("neer_home_use_picker", store: NeerMinderAppGroup.defaults) private var usePicker = false
    @AppStorage("neer_home_shake_undo", store: NeerMinderAppGroup.defaults) private var shakeToUndo = false
    @AppStorage("neer_home_fill_from_bottom", store: NeerMinderAppGroup.defaults) private var fillFromBottom = false

    private var profile: model.UserProfile { appState.snapshot.profile }

    private var layoutCaption: String {
        switch homeLayout {
        case "ring": "A ring shows your progress, with your cups below."
        case "layered": "Each drink adds a colorful layer to your character."
        default: "Your character fills as you drink. Tap + to log a cup."
        }
    }

    private var waterFillCaption: String {
        switch waterFillMode {
        case "by_type": "Each drink fills in its own signature color."
        case "by_time": "Fill color shifts gently across the day."
        default: "Every drink fills in one color."
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                // 1. Visual Home Layout Selector (Default | Ring | Layered)
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 12) {
                        layoutPreviewCard(id: "default", title: "Default") {
                            VStack(spacing: 5) {
                                HStack {
                                    RoundedRectangle(cornerRadius: 4)
                                        .fill(appState.accentColor.opacity(0.25))
                                        .frame(width: 14, height: 14)
                                    Spacer()
                                }
                                StaticCharacterFillView(
                                    progress: 0.62,
                                    characterId: profile.selectedCharacterId,
                                    style: .SILHOUETTE,
                                    silhouette: profile.silhouetteVariant,
                                    fillColor: appState.accentColor,
                                    outlineColor: .primary.opacity(0.65),
                                    backingColor: .primary.opacity(0.06)
                                )
                                .frame(width: 34, height: 58)

                                Circle()
                                    .fill(appState.accentColor)
                                    .frame(width: 16, height: 16)
                                    .overlay(Image(systemName: "plus").font(.system(size: 8, weight: .bold)).foregroundStyle(.white))
                                Capsule()
                                    .fill(appState.accentColor.opacity(0.35))
                                    .frame(height: 4)
                            }
                            .padding(8)
                        }

                        layoutPreviewCard(id: "ring", title: "Ring") {
                            VStack(spacing: 8) {
                                ZStack {
                                    Circle().stroke(appState.accentColor.opacity(0.2), lineWidth: 5)
                                    Circle()
                                        .trim(from: 0, to: 0.68)
                                        .stroke(appState.accentColor, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                                        .rotationEffect(.degrees(-90))
                                    Capsule().fill(Color.primary.opacity(0.35)).frame(width: 16, height: 3)
                                }
                                .frame(width: 42, height: 42)
                                .padding(.top, 6)

                                LazyVGrid(columns: [GridItem(.flexible(), spacing: 4), GridItem(.flexible(), spacing: 4)], spacing: 4) {
                                    RoundedRectangle(cornerRadius: 4).fill(appState.accentColor.opacity(0.25)).frame(height: 14)
                                    RoundedRectangle(cornerRadius: 4).fill(Color.orange.opacity(0.28)).frame(height: 14)
                                    RoundedRectangle(cornerRadius: 4).fill(Color.green.opacity(0.28)).frame(height: 14)
                                    RoundedRectangle(cornerRadius: 4).fill(Color.cyan.opacity(0.28)).frame(height: 14)
                                }
                            }
                            .padding(8)
                        }

                        layoutPreviewCard(id: "layered", title: "Layered") {
                            VStack(spacing: 5) {
                                HStack {
                                    RoundedRectangle(cornerRadius: 4)
                                        .fill(appState.accentColor.opacity(0.25))
                                        .frame(width: 14, height: 14)
                                    Spacer()
                                }
                                StaticCharacterFillView(
                                    progress: 0.72,
                                    characterId: profile.selectedCharacterId,
                                    style: .SILHOUETTE,
                                    silhouette: profile.silhouetteVariant,
                                    fillColor: .green,
                                    outlineColor: .primary.opacity(0.65),
                                    backingColor: .primary.opacity(0.06)
                                )
                                .frame(width: 34, height: 58)

                                HStack(spacing: 3) {
                                    Circle().stroke(appState.accentColor, lineWidth: 1.5).frame(width: 10, height: 10)
                                    Circle().stroke(Color.orange, lineWidth: 1.5).frame(width: 10, height: 10)
                                    Circle().stroke(Color.green, lineWidth: 1.5).frame(width: 10, height: 10)
                                    Circle().stroke(Color.cyan, lineWidth: 1.5).frame(width: 10, height: 10)
                                }
                                Capsule()
                                    .fill(LinearGradient(colors: [appState.accentColor, .green, .orange], startPoint: .leading, endPoint: .trailing))
                                    .frame(height: 4)
                            }
                            .padding(8)
                        }
                    }

                    Text(layoutCaption)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)
                }

                // Character Quick Picker Row
                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    showCharacterSheet = true
                } label: {
                    HStack(spacing: 12) {
                        StaticCharacterFillView(
                            progress: max(0.35, appState.snapshot.todaySummary.progressRatio),
                            characterId: profile.selectedCharacterId,
                            style: .SILHOUETTE,
                            silhouette: profile.silhouetteVariant,
                            fillColor: appState.accentColor,
                            outlineColor: .primary.opacity(0.72),
                            backingColor: .primary.opacity(0.06)
                        )
                        .frame(width: 36, height: 54)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("Character")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Text(NeerAssetCatalog.character(for: profile.selectedCharacterId).name)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                }
                .buttonStyle(.plain)

                // 2. Water Fill
                VStack(alignment: .leading, spacing: 8) {
                    Text("Water Fill")
                        .font(.headline.weight(.bold))
                        .padding(.horizontal, 4)

                    Picker("Water Fill", selection: $waterFillMode) {
                        Text("One Color").tag("one_color")
                        Text("By Type").tag("by_type")
                        Text("By Time").tag("by_time")
                    }
                    .pickerStyle(.segmented)

                    Text(waterFillCaption)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)
                }

                // 3. Water Level Indicator (100% Unlocked — Zero Paywalls!)
                VStack(alignment: .leading, spacing: 6) {
                    Text("Water Level")
                        .font(.headline.weight(.bold))
                        .padding(.horizontal, 4)
                    Text("See where your hydration level should be based on time of day.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 4)

                    toggleCard {
                        settingToggleRow(
                            icon: "gauge.with.dots.needle.33percent",
                            color: appState.accentColor,
                            title: "Water Level Indicator",
                            subtitle: nil,
                            isOn: $waterLevelIndicator
                        )
                    }
                }

                // 4. On Home (Calendar + Share Button — Coach WaterMoji skipped!)
                if homeLayout != "ring" {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("On Home")
                            .font(.headline.weight(.bold))
                            .padding(.horizontal, 4)

                        toggleCard {
                            settingToggleRow(
                                icon: "calendar",
                                color: appState.accentColor,
                                title: "Calendar",
                                subtitle: "Today's date. Tap it to open History.",
                                isOn: $showCalendar
                            )
                            Divider().padding(.leading, 48)
                            settingToggleRow(
                                icon: "square.and.arrow.up",
                                color: appState.accentColor,
                                title: "Share Button",
                                subtitle: "Share a picture of today's progress.",
                                isOn: $showShareButton
                            )
                        }
                    }
                }

                // 5. Logging (Menu Style + Voice Log in Menu + Use Picker + Water Haptics — Menu Appearance skipped!)
                VStack(alignment: .leading, spacing: 8) {
                    Text("Logging")
                        .font(.headline.weight(.bold))
                        .padding(.horizontal, 4)

                    toggleCard {
                        if homeLayout != "ring" {
                            HStack(spacing: 12) {
                                DualToneIconBadge(systemName: "plus.circle.fill", primaryColor: appState.accentColor)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Menu Style")
                                        .font(.subheadline.weight(.semibold))
                                    Text(menuStyle == "circular" ? "Cups arrange in a circle around the + button." : "Cups appear in a tidy quick-add row.")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Picker("Menu Style", selection: $menuStyle) {
                                    Text("Circular").tag("circular")
                                    Text("Row").tag("row")
                                }
                                .labelsHidden()
                                .tint(.secondary)
                            }
                            .padding(.vertical, 10)

                            Divider().padding(.leading, 48)
                        }

                        settingToggleRow(
                            icon: "waveform",
                            color: appState.accentColor,
                            title: "Voice Log in Menu",
                            subtitle: "Adds a Voice Log cup next to your cups.",
                            isOn: $voiceInMenu
                        )

                        Divider().padding(.leading, 48)

                        settingToggleRow(
                            icon: "list.bullet.rectangle",
                            color: appState.accentColor,
                            title: "Use Picker",
                            subtitle: "Choose other drinks with a scroll wheel. Easier with VoiceOver.",
                            isOn: $usePicker
                        )

                        Divider().padding(.leading, 48)

                        settingToggleRow(
                            icon: "iphone.radiowaves.left.and.right",
                            color: appState.accentColor,
                            title: "Water Haptics",
                            subtitle: "Feel the water pour in and the bubbles pop.",
                            isOn: Binding(
                                get: { profile.waterHapticsEnabled },
                                set: { v in appState.updateProfile { $0.updating(waterHapticsEnabled: v) } }
                            )
                        )
                    }
                }

                // 6. Motion (Shake To Undo + Water Fill Tilt + Fill From Bottom)
                VStack(alignment: .leading, spacing: 8) {
                    Text("Motion")
                        .font(.headline.weight(.bold))
                        .padding(.horizontal, 4)

                    toggleCard {
                        settingToggleRow(
                            icon: "arrow.uturn.backward.circle.fill",
                            color: appState.accentColor,
                            title: "Shake To Undo",
                            subtitle: "Shake to undo your last log.",
                            isOn: $shakeToUndo
                        )

                        if homeLayout != "ring" {
                            Divider().padding(.leading, 48)
                            settingToggleRow(
                                icon: "iphone.landscape",
                                color: appState.accentColor,
                                title: "Water Fill Tilt",
                                subtitle: "The water moves as you tilt your iPhone.",
                                isOn: Binding(
                                    get: { profile.tiltPhysicsEnabled },
                                    set: { v in appState.updateProfile { $0.updating(tiltPhysicsEnabled: v) } }
                                )
                            )
                            Divider().padding(.leading, 48)
                            settingToggleRow(
                                icon: "arrow.up.to.line",
                                color: appState.accentColor,
                                title: "Fill From Bottom",
                                subtitle: "New water rises from the bottom instead of raining down.",
                                isOn: $fillFromBottom
                            )
                        }
                    }
                }
            }
            .padding(18)
        }
        .background(Color.neerCanvasBackground)
        .navigationTitle("Home Screen")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showCharacterSheet) {
            CharacterSelectionSheet()
                .presentationDetents([.large])
        }
    }

    private func layoutPreviewCard<Preview: View>(
        id: String,
        title: String,
        @ViewBuilder preview: () -> Preview
    ) -> some View {
        let selected = homeLayout == id
        return Button {
            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
            withAnimation(.spring(response: 0.3, dampingFraction: 0.82)) {
                homeLayout = id
                if id == "ring" {
                    appState.updateProfile { $0.updating(homeDisplayStyle: .RINGS) }
                } else {
                    appState.updateProfile { $0.updating(homeDisplayStyle: .SILHOUETTE) }
                    if id == "layered" {
                        waterFillMode = "by_type"
                    }
                }
            }
        } label: {
            VStack(spacing: 6) {
                preview()
                    .frame(maxWidth: .infinity)
                    .frame(height: 122)
                    .background(Color(.systemBackground), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .padding(6)

                HStack(spacing: 4) {
                    if selected {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(appState.accentColor)
                    }
                    Text(title)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(selected ? appState.accentColor : .primary)
                }
                .padding(.bottom, 8)
            }
            .frame(maxWidth: .infinity)
            .background(
                selected ? appState.accentColor.opacity(0.10) : Color(.secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .stroke(selected ? appState.accentColor : Color.primary.opacity(0.08), lineWidth: selected ? 2.2 : 1)
            )
        }
        .buttonStyle(.plain)
    }

    private func toggleCard<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        VStack(spacing: 0) {
            content()
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 4)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }

    private func settingToggleRow(
        icon: String,
        color: Color,
        title: String,
        subtitle: String?,
        isOn: Binding<Bool>
    ) -> some View {
        Toggle(isOn: isOn) {
            HStack(spacing: 12) {
                DualToneIconBadge(systemName: icon, primaryColor: color)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                    if let subtitle {
                        Text(subtitle)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
        .tint(appState.accentColor)
        .padding(.vertical, 8)
    }
}

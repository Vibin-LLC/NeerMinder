import SwiftUI
import StoreKit
import NeerMinderShared

/// Clean Settings Hub with dual-tone icons and rich sub-screens.
/// Automatically adapts between iPhone `NavigationStack` and iPadOS 2-column `NavigationSplitView`!
struct SettingsView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.openURL) private var openURL
    @State private var selectedPadDetail: SettingsDetailRoute? = .profile
    @State private var showOnboardingReplay: Bool = false
    @State private var showLicensesSheet: Bool = false

    private enum SettingsDetailRoute: String, Hashable, CaseIterable {
        case profile
        case reminders
        case notificationSounds
        case myCups
        case drinkTypes
        case homeScreen
        case appleWatch
        case theme
        case units
        case weekStart
        case dayReset
        case iCloudSync
        case googleDriveSync
        case backupExport
        case advanced
        case tipJar
    }

    private var profile: model.UserProfile { appState.snapshot.profile }
    private var reminders: model.ReminderSettings { appState.snapshot.reminderSettings }
    private var goal: model.GoalBreakdown { appState.snapshot.goalBreakdown }

    var body: some View {
        if horizontalSizeClass == .regular {
            NavigationSplitView {
                settingsListContent(isSplitSidebar: true)
                    .navigationSplitViewColumnWidth(min: 310, ideal: 350, max: 400)
            } detail: {
                NavigationStack {
                    detailDestination(for: selectedPadDetail ?? .profile)
                }
            }
            .navigationSplitViewStyle(.balanced)
        } else {
            NavigationStack {
                settingsListContent(isSplitSidebar: false)
            }
        }
    }

    @ViewBuilder
    private func detailDestination(for route: SettingsDetailRoute) -> some View {
        switch route {
        case .profile: ProfileGoalSettingsView()
        case .reminders: RemindersSettingsView()
        case .notificationSounds: NotificationSoundsSettingsView()
        case .myCups: MyCupsSettingsView()
        case .drinkTypes: DrinkTypesSettingsView()
        case .homeScreen: HomeLookSettingsView()
        case .appleWatch: AppleWatchSettingsView()
        case .theme: ThemeLookSettingsView()
        case .units: UnitsSettingsView()
        case .weekStart: WeekStartSettingsView()
        case .dayReset: DayResetSettingsView()
        case .iCloudSync: ICloudSyncSettingsView()
        case .googleDriveSync: GoogleDriveSyncSettingsView()
        case .backupExport: BackupExportSettingsView()
        case .advanced: AdvancedSettingsView()
        case .tipJar: TipJarView()
        }
    }

    private func settingsListContent(isSplitSidebar: Bool) -> some View {
        List {
            // MARK: Profile
            Section {
                settingsLink(route: .profile, isSplitSidebar: isSplitSidebar) {
                    HStack(spacing: 14) {
                        StaticCharacterFillView(
                            progress: appState.snapshot.todaySummary.progressRatio,
                            characterId: profile.selectedCharacterId,
                            style: profile.homeDisplayStyle,
                            silhouette: profile.silhouetteVariant,
                            fillColor: appState.accentColor,
                            outlineColor: .primary.opacity(0.72),
                            backingColor: Color.primary.opacity(0.06)
                        )
                        .frame(width: 44, height: 68)

                        VStack(alignment: .leading, spacing: 3) {
                            Text(profile.displayName)
                                .font(.headline)
                            Text("Daily Goal: \(appState.formatVolume(goal.totalGoalMl))")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                            Text(goal.isManualOverride ? "Manual Goal" : "Recommended Goal")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                    }
                    .padding(.vertical, 4)
                }
            } header: {
                sectionHeader("Profile", subtitle: "adjust daily goal and more")
            }

            // MARK: Reminders & Drinks
            Section {
                settingsLink(route: .reminders, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "bell.fill",
                        color: .blue,
                        title: "Reminders",
                        value: reminders.enabled ? reminderModeLabel(reminders.mode) : "Off"
                    )
                }

                settingsLink(route: .notificationSounds, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "speaker.wave.2.fill",
                        color: .blue,
                        title: "Notification Sounds",
                        value: NotificationSoundStore.shared.selectedOption.title
                    )
                }

                settingsLink(route: .myCups, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "cup.and.saucer.fill",
                        color: .cyan,
                        title: "My Cups",
                        value: "\(appState.snapshot.cups.count)"
                    )
                }

                settingsLink(route: .drinkTypes, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "wineglass.fill",
                        color: .indigo,
                        title: "Drink Types",
                        value: "\(appState.snapshot.allDrinks.count)"
                    )
                }
            } header: {
                sectionHeader("Reminders & Drinks", subtitle: "what reminds you, and what you log")
            }

            // MARK: Look & Feel
            Section {
                settingsLink(route: .homeScreen, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "iphone.gen3",
                        color: .blue,
                        title: "Home Screen",
                        value: displayStyleLabel(profile.homeDisplayStyle)
                    )
                }

                settingsLink(route: .appleWatch, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "applewatch",
                        color: .indigo,
                        title: "Apple Watch",
                        value: nil
                    )
                }

                settingsLink(route: .theme, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "circle.lefthalf.filled",
                        color: appState.accentColor,
                        title: "Theme",
                        value: themeModeLabel(profile.themeMode)
                    )
                }

                Picker(selection: Binding(
                    get: { profile.appIconBadgeMode },
                    set: { val in
                        appState.updateProfile { $0.updating(appIconBadgeMode: val) }
                        Task { await ReminderManager.shared.updateAppIconBadge(using: appState) }
                    }
                )) {
                    Text("Off").tag(model.AppIconBadgeMode.NONE)
                    Text("Progress %").tag(model.AppIconBadgeMode.PERCENTAGE)
                    Text("Remaining").tag(model.AppIconBadgeMode.REMAINING)
                } label: {
                    settingsRowLabel(icon: "app.badge.fill", color: .pink, title: "App Icon Badge")
                }
            } header: {
                sectionHeader("Look & Feel", subtitle: "how Home, your watch and the app look")
            }

            // MARK: Units & Days
            Section {
                settingsLink(route: .units, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "ruler.fill",
                        color: .blue,
                        title: "Units",
                        value: unitsSummaryLabel()
                    )
                }

                settingsLink(route: .weekStart, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "calendar",
                        color: .teal,
                        title: "Week Start",
                        value: weekdayName(Int(profile.weekStartDayOfWeek))
                    )
                }

                settingsLink(route: .dayReset, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "clock.arrow.circlepath",
                        color: .indigo,
                        title: "Day Reset Time",
                        value: profile.dayResetHour == 0 ? "12:00 AM" : "\(profile.dayResetHour):00 AM"
                    )
                }
            } header: {
                sectionHeader("Units & Days", subtitle: nil)
            }

            // MARK: Your Data
            Section {
                Toggle(isOn: Binding(
                    get: { profile.healthSyncEnabled },
                    set: { enabled in
                        appState.updateProfile { $0.updating(healthSyncEnabled: enabled) }
                        if enabled {
                            Task {
                                try? await HealthKitManager.shared.requestAuthorization()
                                await HealthKitManager.shared.syncFromAppleHealth(into: appState)
                            }
                        }
                    }
                )) {
                    settingsRowLabel(icon: "heart.fill", color: .red, title: "Apple Health Sync")
                }

                settingsLink(route: .iCloudSync, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "icloud.fill",
                        color: .blue,
                        title: "iCloud Sync",
                        value: profile.iCloudSyncEnabled ? "On" : "Off"
                    )
                }

                settingsLink(route: .googleDriveSync, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "externaldrive.badge.icloud",
                        color: .green,
                        title: "Google Drive Sync",
                        value: GoogleDriveSyncManager.shared.isConnected ? "On" : "Off"
                    )
                }

                settingsLink(route: .backupExport, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "externaldrive.fill",
                        color: .blue,
                        title: "Backup & Export",
                        value: nil
                    )
                }

                settingsLink(route: .advanced, isSplitSidebar: isSplitSidebar) {
                    settingsRow(
                        icon: "wrench.and.screwdriver.fill",
                        color: .blue,
                        title: "Advanced",
                        value: nil
                    )
                }
            } header: {
                sectionHeader("Your Data", subtitle: "where your drinks are saved")
            }

            // MARK: Support & Feedback
            Section {
                settingsLink(route: .tipJar, isSplitSidebar: isSplitSidebar) {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "heart.fill", primaryColor: .pink)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Tip Jar")
                                .font(.body.weight(.medium))
                                .foregroundStyle(.primary)
                            Text("Optional support for our free AFOSS project")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                }

                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    if let url = URL(string: "https://apps.apple.com/app/id6853008201?action=write-review") {
                        openURL(url)
                    }
                } label: {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "star.fill", primaryColor: .orange)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Rate NeerMinder")
                                .font(.body.weight(.medium))
                                .foregroundStyle(.primary)
                            Text("A quick rating really helps an indie AFOSS app grow!")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Image(systemName: "arrow.up.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }
                }
                .buttonStyle(.plain)

                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    Task { await openContactUsEmail() }
                } label: {
                    HStack(spacing: 12) {
                        DualToneIconBadge(systemName: "envelope.fill", primaryColor: appState.accentColor)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Contact Us")
                                .font(.body.weight(.medium))
                                .foregroundStyle(.primary)
                            Text("Report a bug or suggest a new feature")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Image(systemName: "arrow.up.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }
                }
                .buttonStyle(.plain)
            } header: {
                sectionHeader("Support & Feedback", subtitle: nil)
            }

            // MARK: About NeerMinder
            Section {
                VStack(alignment: .leading, spacing: 12) {
                    HStack(spacing: 12) {
                        Image("neerminder_app_icon")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 52, height: 52)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .shadow(color: .black.opacity(0.14), radius: 5, y: 2)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("NeerMinder")
                                .font(.headline.weight(.bold))
                            Text("AFOSS (Agentic FOSS) • GNU GPLv3")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(appState.accentColor)
                            Text("Free, open-source, and ad-free forever.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer(minLength: 0)
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            if let url = URL(string: "https://github.com/Vibin-LLC/NeerMinder") {
                                openURL(url)
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Image("logo_github")
                                    .renderingMode(.template)
                                    .resizable()
                                    .scaledToFit()
                                    .frame(width: 14, height: 14)
                                Text("View Source")
                                    .font(.caption.weight(.bold))
                                Image(systemName: "arrow.up.right")
                                    .font(.caption2.weight(.bold))
                                    .opacity(0.75)
                            }
                            .foregroundStyle(appState.accentColor)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(appState.accentColor.opacity(0.12), in: Capsule())
                        }
                        .buttonStyle(.plain)

                        Button {
                            HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                            showLicensesSheet = true
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "doc.text.fill")
                                    .font(.caption.weight(.bold))
                                Text("View Licenses")
                                    .font(.caption.weight(.bold))
                            }
                            .foregroundStyle(.primary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(Color.primary.opacity(0.08), in: Capsule())
                        }
                        .buttonStyle(.plain)
                    }

                    Divider()

                    Button {
                        showOnboardingReplay = true
                    } label: {
                        Label("Run Setup & Onboarding Again", systemImage: "sparkles")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(appState.accentColor)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.vertical, 6)
            } header: {
                sectionHeader("About", subtitle: nil)
            }

            // MARK: Made By Vibin LLC (Dedicated Studio Card with Tagline)
            Section {
                Button {
                    HapticsManager.shared.playLightTap(enabled: profile.hapticsEnabled)
                    if let url = URL(string: "https://vibin.llc/?ref=neerminder") {
                        openURL(url)
                    }
                } label: {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .center, spacing: 10) {
                            VibinLLCWordmark(fontSize: 19)
                            Spacer()
                            Image(systemName: "arrow.up.right")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(.tertiary)
                        }

                        Text("Software that sets the Vibe")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.primary)

                        Text("Independent studio crafting free, thoughtful software.")
                            .font(.caption)
                            .foregroundStyle(.secondary)

                        HStack(spacing: 5) {
                            Image(systemName: "globe")
                                .font(.caption2.weight(.bold))
                            Text("vibin.llc")
                                .font(.caption.weight(.bold))
                        }
                        .foregroundStyle(Color(red: 125.0 / 255.0, green: 58.0 / 255.0, blue: 242.0 / 255.0))
                        .padding(.horizontal, 11)
                        .padding(.vertical, 5)
                        .background(
                            Color(red: 125.0 / 255.0, green: 58.0 / 255.0, blue: 242.0 / 255.0).opacity(0.12),
                            in: Capsule()
                        )
                    }
                    .padding(.vertical, 6)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            } header: {
                sectionHeader("Made By", subtitle: nil)
            }
        }
        .fullScreenCover(isPresented: $showOnboardingReplay) {
            OnboardingView {
                showOnboardingReplay = false
            }
        }
        .sheet(isPresented: $showLicensesSheet) {
            OpenSourceLicensesSheet()
        }
        .listStyle(.insetGrouped)
        .scrollContentBackground(.hidden)
        .background(Color.neerCanvasBackground)
        .navigationTitle("Settings")
    }

    private func openContactUsEmail() async {
        let verificationId = await resolveVerificationId()
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let buildNumber = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        let osVersion = UIDevice.current.systemVersion

        let subject = "NeerMinder Feedback / Bug Report"
        let body = """
        Hi NeerMinder team,

        [Share any feature idea or bug you found here]



        ---
        App: NeerMinder \(appVersion) (\(buildNumber)) • iOS \(osVersion)
        Verification ID: \(verificationId)
        (This unique ID is included automatically to help verify you're a real person and prevent spam/bots.)
        """

        var comps = URLComponents()
        comps.scheme = "mailto"
        comps.path = "neerminder@vibin.llc"
        comps.queryItems = [
            URLQueryItem(name: "subject", value: subject),
            URLQueryItem(name: "body", value: body)
        ]
        if let url = comps.url {
            openURL(url)
        }
    }

    private func resolveVerificationId() async -> String {
        if let result = try? await AppTransaction.shared {
            switch result {
            case .verified(let appTx):
                if !appTx.appTransactionID.isEmpty {
                    return appTx.appTransactionID
                }
                return "\(appTx.bundleID)-\(appTx.originalAppVersion)-\(Int(appTx.originalPurchaseDate.timeIntervalSince1970))"
            case .unverified(let appTx, _):
                if !appTx.appTransactionID.isEmpty {
                    return appTx.appTransactionID
                }
            }
        }
        if let vendorId = UIDevice.current.identifierForVendor?.uuidString {
            return "IDFV-\(vendorId.prefix(12))"
        }
        return "UNAVAILABLE"
    }

    @ViewBuilder
    private func settingsLink<Label: View>(
        route: SettingsDetailRoute,
        isSplitSidebar: Bool,
        @ViewBuilder label: () -> Label
    ) -> some View {
        if isSplitSidebar {
            let selected = (selectedPadDetail ?? .profile) == route
            Button {
                selectedPadDetail = route
            } label: {
                HStack {
                    label()
                    Spacer(minLength: 4)
                    Image(systemName: "chevron.right")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .listRowBackground(selected ? Color.neerBlueGlassCard : nil)
        } else {
            NavigationLink {
                detailDestination(for: route)
            } label: {
                label()
            }
        }
    }

    private func sectionHeader(_ title: String, subtitle: String?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.primary)
                .textCase(nil)
            if let subtitle {
                Text(subtitle)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .textCase(nil)
            }
        }
        .padding(.bottom, 2)
    }

    private func settingsRow(icon: String, color: Color, title: String, value: String?) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: color)
            Text(title).font(.body)
            Spacer()
            if let value {
                Text(value).font(.subheadline).foregroundStyle(.secondary)
            }
        }
    }

    private func settingsRowLabel(icon: String, color: Color, title: String) -> some View {
        HStack(spacing: 12) {
            DualToneIconBadge(systemName: icon, primaryColor: color)
            Text(title)
        }
    }

    private func reminderModeLabel(_ mode: model.ReminderMode) -> String {
        switch mode {
        case .FIXED_TIMES: "Set Times"
        case .INTERVAL: "Interval"
        case .SMART_ADAPTIVE: "Water Level"
        @unknown default: "Set Times"
        }
    }

    private func displayStyleLabel(_ style: model.HomeDisplayStyle) -> String {
        switch style {
        case .SILHOUETTE: "Default"
        case .MASCOT_DROP: "Neer Drop"
        case .BOTTLE: "Bottle"
        case .LOTUS: "Lotus"
        case .RINGS: "Rings"
        case .WAVE: "Wave"
        @unknown default: "Default"
        }
    }

    private func themeModeLabel(_ mode: model.AppThemeMode) -> String {
        switch mode {
        case .SYSTEM: "System"
        case .LIGHT: "Light"
        case .DARK: "Dark"
        @unknown default: "System"
        }
    }

    private func unitsSummaryLabel() -> String {
        let vol: String = switch profile.unitSystem {
        case .US_OZ: "US Oz"
        case .UK_OZ: "UK Oz"
        case .METRIC_ML: "ml"
        case .METRIC_L: "L"
        case .US_PT: "US pt"
        @unknown default: "US Oz"
        }
        return "\(vol), \(profile.useMetricWeightKg ? "kg" : "lbs")"
    }

    private func weekdayName(_ iso: Int) -> String {
        switch iso {
        case 1: "Monday"
        case 2: "Tuesday"
        case 3: "Wednesday"
        case 4: "Thursday"
        case 5: "Friday"
        case 6: "Saturday"
        case 7: "Sunday"
        default: "Sunday"
        }
    }
}

private struct OpenSourceLicensesSheet: View {
    @Environment(NeerMinderAppState.self) private var appState
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(model.TipJarCatalog.shared.openSourceLicenses, id: \.name) { item in
                        Button {
                            if let url = URL(string: item.url) {
                                openURL(url)
                            }
                        } label: {
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(item.name)
                                        .font(.subheadline.weight(.bold))
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    Text(item.license)
                                        .font(.caption2.weight(.bold))
                                        .foregroundStyle(appState.accentColor)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(appState.accentColor.opacity(0.12), in: Capsule())
                                }
                                Text(item.note)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.vertical, 3)
                        }
                        .buttonStyle(.plain)
                    }
                } header: {
                    Text("Open Source & Asset Attributions")
                } footer: {
                    Text("NeerMinder is licensed under the GNU General Public License v3.0. All third-party libraries and assets remain the property of their respective authors under their listed licenses.")
                }
            }
            .navigationTitle("Licenses")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

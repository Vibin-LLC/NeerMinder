import SwiftUI
import UIKit
import CloudKit
import NeerMinderShared

final class NeerMinderSceneDelegate: NSObject, UIWindowSceneDelegate {
    func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        if let shareMetadata = connectionOptions.cloudKitShareMetadata {
            Task { @MainActor in
                try? await Task.sleep(for: .milliseconds(200))
                await CloudKitSharingManager.shared.acceptShare(metadata: shareMetadata)
                NeerMinderDeepLinkRouter.shared.pendingScreen = .sharing
            }
        }
        if let shortcutItem = connectionOptions.shortcutItem {
            Task { @MainActor in
                // Small delay on cold start so RootTabView is mounted to receive deep links & splash
                try? await Task.sleep(for: .milliseconds(250))
                HomeQuickActionsManager.shared.handle(shortcutItem)
            }
        }
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        Task { @MainActor in
            let handled = HomeQuickActionsManager.shared.handle(shortcutItem)
            completionHandler(handled)
        }
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        userDidAcceptCloudKitShareWith cloudKitShareMetadata: CKShare.Metadata
    ) {
        Task { @MainActor in
            await CloudKitSharingManager.shared.acceptShare(metadata: cloudKitShareMetadata)
            NeerMinderDeepLinkRouter.shared.pendingScreen = .sharing
        }
    }
}

final class NeerMinderAppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        application.registerForRemoteNotifications()
        return true
    }

    func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        let config = UISceneConfiguration(name: nil, sessionRole: connectingSceneSession.role)
        config.delegateClass = NeerMinderSceneDelegate.self
        return config
    }

    func application(
        _ application: UIApplication,
        userDidAcceptCloudKitShareWith cloudKitShareMetadata: CKShare.Metadata
    ) {
        Task { @MainActor in
            await CloudKitSharingManager.shared.acceptShare(metadata: cloudKitShareMetadata)
            NeerMinderDeepLinkRouter.shared.pendingScreen = .sharing
        }
    }

    func application(
        _ application: UIApplication,
        didReceiveRemoteNotification userInfo: [AnyHashable: Any],
        fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void
    ) {
        Task { @MainActor in
            await CloudKitSharingManager.shared.handleRemoteNotification()
            completionHandler(.newData)
        }
    }
}

@main
struct NeerMinderApp: App {
    @UIApplicationDelegateAdaptor(NeerMinderAppDelegate.self) private var appDelegate
    @State private var appState = NeerMinderAppState.shared
    @Environment(\.scenePhase) private var scenePhase

    init() {
        ReminderManager.shared.configure()
        WatchSyncManager.shared.activate()
    }

    var body: some Scene {
        WindowGroup {
            appRootContent
                .environment(appState)
                .tint(appState.accentColor)
                .preferredColorScheme(appState.preferredColorScheme)
                .task {
                    HomeQuickActionsManager.shared.syncShortcuts(from: appState)
                    await HealthKitManager.shared.syncFromAppleHealth(into: appState)
                    await ReminderManager.shared.rescheduleReminders(using: appState)
                    await CloudKitSharingManager.shared.publishMyProgress(from: appState.snapshot)
                    await CloudKitSharingManager.shared.fetchIncomingReactions(notifyIfNew: false)
                    if GoogleDriveSyncManager.shared.isEnabled {
                        await GoogleDriveSyncManager.shared.syncNow(using: appState)
                    }
                }
                .onChange(of: appState.snapshot.cups) { _, _ in
                    HomeQuickActionsManager.shared.syncShortcuts(from: appState)
                }
                .onChange(of: appState.snapshot.profile.unitSystem) { _, _ in
                    HomeQuickActionsManager.shared.syncShortcuts(from: appState)
                }
                .onChange(of: scenePhase) { _, newPhase in
                    if newPhase == .active {
                        appState.refresh()
                        WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
                        HomeQuickActionsManager.shared.syncShortcuts(from: appState)
                        Task {
                            await HealthKitManager.shared.syncFromAppleHealth(into: appState)
                            await ReminderManager.shared.updateAppIconBadge(using: appState)
                            await CloudKitSharingManager.shared.flushPendingWidgetReactions(senderName: appState.snapshot.profile.displayName)
                            await CloudKitSharingManager.shared.fetchIncomingReactions(notifyIfNew: false)
                            if GoogleDriveSyncManager.shared.isEnabled {
                                await GoogleDriveSyncManager.shared.syncNow(using: appState)
                            }
                        }
                    } else if newPhase == .background {
                        HomeQuickActionsManager.shared.syncShortcuts(from: appState)
                    }
                }
        }
    }

    @ViewBuilder
    private var appRootContent: some View {
        #if DEBUG
        switch Self.screenshotRouteArgument {
        case "today":
            RootTabView(initialTab: 0, forceSkipOnboarding: true)
        case "history":
            RootTabView(initialTab: 1, forceSkipOnboarding: true)
        case "sharing":
            SharingView()
        case "settings":
            RootTabView(initialTab: 3, forceSkipOnboarding: true)
        case "other_drinks":
            LogDrinkSheet()
        case "voice":
            NaturalLanguageSheet(initialDemoInput: "16 oz iced coffee at 9am, 12 oz green tea at 1pm, and 20 oz water now")
        case "characters":
            CharacterSelectionSheet()
        case "tipjar":
            NavigationStack { TipJarView() }
        default:
            RootTabView(initialTab: 0)
        }
        #else
        RootTabView()
        #endif
    }

    #if DEBUG
    private static var screenshotRouteArgument: String? {
        ProcessInfo.processInfo.arguments
            .first(where: { $0.hasPrefix("--screenshot-screen=") })
            .map { String($0.dropFirst("--screenshot-screen=".count)) }
    }
    #endif
}

struct RootTabView: View {
    @Environment(NeerMinderAppState.self) private var appState
    @State private var router = NeerMinderDeepLinkRouter.shared
    @AppStorage("neerminder_has_completed_onboarding_v1") private var hasCompletedOnboarding: Bool = false
    @State private var selectedTab: Int
    @State private var openOtherDrinksFromShortcut: Bool = false
    @State private var openVoiceLogFromShortcut: Bool = false
    private let forceSkipOnboarding: Bool

    init(initialTab: Int = 0, forceSkipOnboarding: Bool = false) {
        _selectedTab = State(initialValue: initialTab)
        self.forceSkipOnboarding = forceSkipOnboarding
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            Tab("Today", systemImage: "drop.fill", value: 0) {
                TodayView(onOpenHistory: {
                    withAnimation(.spring(response: 0.35, dampingFraction: 0.85)) {
                        selectedTab = 1
                    }
                })
            }
            Tab("History", systemImage: "chart.bar.fill", value: 1) {
                HistoryView()
            }
            Tab("Sharing", systemImage: "person.2.fill", value: 2) {
                SharingView()
            }
            Tab("Settings", systemImage: "gearshape.fill", value: 3) {
                SettingsView()
            }
        }
        .tabBarMinimizeBehavior(.onScrollDown)
        .onAppear {
            if let pending = router.pendingScreen {
                applyDeepLink(pending)
            }
        }
        .onChange(of: router.pendingScreen) { _, destination in
            guard let destination else { return }
            applyDeepLink(destination)
        }
        .fullScreenCover(isPresented: $openOtherDrinksFromShortcut) {
            LogDrinkSheet(onOpenSmartVoice: {
                openOtherDrinksFromShortcut = false
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                    openVoiceLogFromShortcut = true
                }
            })
        }
        .fullScreenCover(isPresented: $openVoiceLogFromShortcut) {
            NaturalLanguageSheet()
        }
        .fullScreenCover(isPresented: Binding(
            get: { !hasCompletedOnboarding && !forceSkipOnboarding },
            set: { if !$0 { hasCompletedOnboarding = true } }
        )) {
            OnboardingView {
                hasCompletedOnboarding = true
            }
        }
    }

    private func applyDeepLink(_ destination: NeerMinderScreenDestination) {
        switch destination {
        case .today:
            selectedTab = 0
        case .history:
            selectedTab = 1
        case .sharing:
            selectedTab = 2
        case .settings:
            selectedTab = 3
        case .otherDrinks:
            selectedTab = 0
            openOtherDrinksFromShortcut = true
        case .voiceLog:
            selectedTab = 0
            openVoiceLogFromShortcut = true
        }
        router.pendingScreen = nil
    }
}

extension Notification.Name {
    static let neerminderDeviceDidShake = Notification.Name("neerminderDeviceDidShake")
}

extension UIWindow {
    open override func motionEnded(_ motion: UIEvent.EventSubtype, with event: UIEvent?) {
        super.motionEnded(motion, with: event)
        if motion == .motionShake {
            NotificationCenter.default.post(name: .neerminderDeviceDidShake, object: nil)
        }
    }
}

import Foundation
import WidgetKit
#if canImport(WatchConnectivity)
import WatchConnectivity
#endif

private struct IncomingWatchPayload: Sendable {
    let isSyncRequest: Bool
    let stateJson: String?
    let updatedAtMs: Int64
    let deletedIds: [String]
    let sourcePlatform: String
    let watchSettingsData: Data?

    nonisolated static func parse(_ dict: [String: Any]) -> IncomingWatchPayload {
        let isReq = (dict["request_sync"] as? Bool) ?? false
        let stateJson = dict["store_state_json"] as? String
        let updatedAtMs: Int64
        if let v = dict["updated_at_ms"] as? Int64 {
            updatedAtMs = v
        } else if let n = dict["updated_at_ms"] as? NSNumber {
            updatedAtMs = n.int64Value
        } else {
            updatedAtMs = 0
        }
        let deletedIds = dict["deleted_entry_ids"] as? [String] ?? []
        let sourcePlatform = dict["source_platform"] as? String ?? ""
        let watchSettingsData: Data?
        if let ws = dict["watch_settings"] as? [String: Any] {
            watchSettingsData = try? JSONSerialization.data(withJSONObject: ws)
        } else {
            watchSettingsData = nil
        }
        return IncomingWatchPayload(
            isSyncRequest: isReq,
            stateJson: stateJson,
            updatedAtMs: updatedAtMs,
            deletedIds: deletedIds,
            sourcePlatform: sourcePlatform,
            watchSettingsData: watchSettingsData
        )
    }
}

/// Bidirectional iPhone ↔ Apple Watch state & Watch-settings sync manager over `WCSession`.
/// Compiled into both the iOS app and watchOS app so every drink log, deletion, profile change,
/// accent color, unit change, custom cup, and Apple Watch setting stays live across both devices.
@MainActor
final class WatchSyncManager: NSObject {
    static let shared = WatchSyncManager()

    static let watchSettingKeys: [String] = [
        "neer_watch_layout",
        "neer_watch_fill",
        "neer_watch_cup_style",
        "neer_watch_cup_icons",
        "neer_watch_cup_names",
        "neer_watch_confirm_anim",
        "neer_watch_page_history",
        "neer_watch_page_streaks"
    ]

    private var isActivated = false
    private(set) var lastSyncDate: Date? = nil

    private override init() {
        super.init()
    }

    func activate() {
        #if canImport(WatchConnectivity)
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        if !isActivated {
            session.delegate = self
            session.activate()
            isActivated = true
        } else if session.activationState == .activated {
            let existing = session.receivedApplicationContext
            if !existing.isEmpty {
                applyIncomingPayload(IncomingWatchPayload.parse(existing))
            }
        }
        #endif
    }

    /// Pushes current store state + Watch settings from this device to the paired iPhone / Apple Watch.
    func pushLocalStateToCounterpart(includeWatchSettings: Bool = true) {
        #if canImport(WatchConnectivity)
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        guard session.activationState == .activated else {
            activate()
            return
        }
        #if os(iOS)
        guard session.isPaired, session.isWatchAppInstalled else { return }
        #endif

        let payload = buildPayload(includeWatchSettings: includeWatchSettings)
        guard !payload.isEmpty else { return }

        // 1. Update Application Context (guaranteed latest state delivery on wake)
        try? session.updateApplicationContext(payload)

        // 2. If counterpart is actively reachable, deliver instantaneously via sendMessage
        if session.isReachable {
            session.sendMessage(payload, replyHandler: nil, errorHandler: nil)
        } else {
            // 3. Queue userInfo on watchOS so Watch drink logs never get dropped
            #if os(watchOS)
            session.transferUserInfo(payload)
            #endif
        }
        lastSyncDate = Date()
        #endif
    }

    /// Explicitly requests a fresh state push from the counterpart (e.g. when Watch opens).
    func requestFreshSyncFromCounterpart() {
        #if canImport(WatchConnectivity)
        guard WCSession.isSupported() else { return }
        let session = WCSession.default
        guard session.activationState == .activated else {
            activate()
            return
        }
        if session.isReachable {
            session.sendMessage(["request_sync": true], replyHandler: { reply in
                let parsed = IncomingWatchPayload.parse(reply)
                Task { @MainActor in
                    WatchSyncManager.shared.applyIncomingPayload(parsed)
                }
            }, errorHandler: nil)
        }
        let ctx = session.receivedApplicationContext
        if !ctx.isEmpty {
            applyIncomingPayload(IncomingWatchPayload.parse(ctx))
        }
        #endif
    }

    fileprivate func buildPayload(includeWatchSettings: Bool) -> [String: Any] {
        let appState = NeerMinderAppState.shared
        // Rolling 14-day window keeps WCSession.updateApplicationContext payloads <10 KB even after 10+ years of logs.
        let rawJson = appState.kmpStore.exportWatchWindowState(windowDays: 14)
        let updatedAt = appState.stateUpdatedAtMs
        let deletedIds = appState.deletedEntryIds

        #if os(iOS)
        let platform = "ios"
        #else
        let platform = "watchos"
        #endif

        var payload: [String: Any] = [
            "store_state_json": rawJson,
            "updated_at_ms": updatedAt,
            "deleted_entry_ids": deletedIds,
            "source_platform": platform
        ]

        if includeWatchSettings {
            let defaults = NeerMinderAppGroup.defaults
            var settingsDict: [String: Any] = [:]
            for key in Self.watchSettingKeys {
                if let val = defaults.object(forKey: key) {
                    settingsDict[key] = val
                }
            }
            if !settingsDict.isEmpty {
                payload["watch_settings"] = settingsDict
            }
        }
        return payload
    }

    fileprivate func applyIncomingPayload(_ incoming: IncomingWatchPayload) {
        let appState = NeerMinderAppState.shared
        let defaults = NeerMinderAppGroup.defaults

        // Apply Watch UI settings (iPhone is authoritative when syncing to Watch)
        if let data = incoming.watchSettingsData,
           let watchSettings = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] {
            #if os(watchOS)
            let applyWatchSettings = (incoming.sourcePlatform == "ios" || incoming.updatedAtMs >= appState.stateUpdatedAtMs)
            #else
            let applyWatchSettings = (incoming.updatedAtMs > appState.stateUpdatedAtMs)
            #endif
            if applyWatchSettings {
                for (k, v) in watchSettings where Self.watchSettingKeys.contains(k) {
                    defaults.set(v, forKey: k)
                }
            }
        }

        // Merge store JSON safely (entry union + tombstones; iPhone settings always propagate to Watch!)
        if let rawJson = incoming.stateJson, !rawJson.isEmpty {
            #if os(watchOS)
            let preferRemoteSettings = (incoming.sourcePlatform == "ios" || incoming.updatedAtMs >= appState.stateUpdatedAtMs)
            #else
            let preferRemoteSettings = (incoming.updatedAtMs > appState.stateUpdatedAtMs)
            #endif
            appState.applyRemoteSyncedState(
                rawJson: rawJson,
                preferRemoteSettings: preferRemoteSettings,
                remoteDeletedIds: incoming.deletedIds,
                remoteUpdatedAtMs: incoming.updatedAtMs
            )
        }

        lastSyncDate = Date()
        WidgetCenter.shared.reloadAllTimelines()
    }
}

#if canImport(WatchConnectivity)
extension WatchSyncManager: WCSessionDelegate {
    nonisolated func session(
        _ session: WCSession,
        activationDidCompleteWith activationState: WCSessionActivationState,
        error: Error?
    ) {
        guard activationState == .activated else { return }
        let existing = session.receivedApplicationContext
        let parsed = existing.isEmpty ? nil : IncomingWatchPayload.parse(existing)
        Task { @MainActor in
            if let parsed {
                WatchSyncManager.shared.applyIncomingPayload(parsed)
            }
            #if os(iOS)
            WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
            #else
            WatchSyncManager.shared.requestFreshSyncFromCounterpart()
            #endif
        }
    }

    #if os(iOS)
    nonisolated func sessionDidBecomeInactive(_ session: WCSession) {}

    nonisolated func sessionDidDeactivate(_ session: WCSession) {
        session.activate()
    }

    nonisolated func sessionWatchStateDidChange(_ session: WCSession) {
        Task { @MainActor in
            WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
        }
    }
    #endif

    nonisolated func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String: Any]) {
        let parsed = IncomingWatchPayload.parse(applicationContext)
        Task { @MainActor in
            WatchSyncManager.shared.applyIncomingPayload(parsed)
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveUserInfo userInfo: [String: Any] = [:]) {
        let parsed = IncomingWatchPayload.parse(userInfo)
        Task { @MainActor in
            WatchSyncManager.shared.applyIncomingPayload(parsed)
        }
    }

    nonisolated func session(_ session: WCSession, didReceiveMessage message: [String: Any]) {
        let parsed = IncomingWatchPayload.parse(message)
        Task { @MainActor in
            if parsed.isSyncRequest {
                WatchSyncManager.shared.pushLocalStateToCounterpart(includeWatchSettings: true)
            } else {
                WatchSyncManager.shared.applyIncomingPayload(parsed)
            }
        }
    }

    nonisolated func session(
        _ session: WCSession,
        didReceiveMessage message: [String: Any],
        replyHandler: @escaping ([String: Any]) -> Void
    ) {
        let parsed = IncomingWatchPayload.parse(message)
        nonisolated(unsafe) let reply = replyHandler
        Task { @MainActor in
            if parsed.isSyncRequest {
                reply(WatchSyncManager.shared.buildPayload(includeWatchSettings: true))
            } else {
                WatchSyncManager.shared.applyIncomingPayload(parsed)
                reply(["ok": true])
            }
        }
    }
}
#endif

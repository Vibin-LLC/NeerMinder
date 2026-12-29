import Foundation
import CloudKit
import CryptoKit
import SwiftUI
import UIKit
import UserNotifications
import WidgetKit
import Observation
import NeerMinderShared

enum FriendReactionKind: String, Sendable {
    case nudge
    case cheer

    var emoji: String { self == .nudge ? "💧" : "🎉" }
    var actionTitle: String { self == .nudge ? "Nudge" : "Cheer" }
}

struct SharedFriendProgress: Identifiable, Hashable {
    let id: String
    let recordName: String
    let zoneName: String
    let zoneOwnerName: String
    let displayName: String
    let intakeMl: Double
    let goalMl: Double
    let progressRatio: Double
    let lastUpdated: Date
    let silhouetteRaw: String
    let characterId: String
    /// Friend's 256-bit E2EE key read exclusively from their private Read-Only `CKShare`.
    let reactionKeyData: Data?

    var zoneID: CKRecordZone.ID {
        CKRecordZone.ID(zoneName: zoneName, ownerName: zoneOwnerName)
    }

    var recordID: CKRecord.ID {
        CKRecord.ID(recordName: recordName, zoneID: zoneID)
    }
}

struct IncomingFriendReaction: Identifiable, Hashable {
    let id: String
    let recordName: String
    let kind: FriendReactionKind
    let fromName: String
    let message: String
    let createdAt: Date
}

private struct EncryptedReactionPayload: Codable {
    let kind: String
    let fromName: String
    let message: String
}

/// Zero-Knowledge End-to-End Encrypted CloudKit Sharing (`CKShare`) + Nudge/Cheer Manager.
///
/// Privacy & Security Model (zero backend servers!):
/// 1. `HydrationShareProfile` lives in the user's Private CloudKit DB with `record.encryptedValues`
///    (Apple-managed E2EE) and is shared via a strictly **Read-Only** `CKShare` (`allowReadOnly`).
///    Invited friends can ONLY view progress—never edit it—and the developer cannot see user profiles.
/// 2. Each user holds a random 256-bit `reactionKey` stored inside `record.encryptedValues["reactionKey"]`,
///    accessible ONLY to themselves and accepted `CKShare` friends.
/// 3. `HydrationReaction` records in the Public DB store ONLY:
///    - `inboxToken`: `SHA256("neerminder-inbox-v1:" + reactionKey)` (opaque hash, no user IDs!)
///    - `encryptedPayload`: AES-256-GCM authenticated ciphertext of `{ kind, fromName, message }`
///    - `createdAt`: timestamp for 48-hour inbox cleanup
///    Neither the developer nor anyone without `reactionKey` can read, forge, or link reactions!
@MainActor
@Observable
final class CloudKitSharingManager {
    static let shared = CloudKitSharingManager()

    private let containerID = "iCloud.llc.vibin.neerminder"
    private let zoneID = CKRecordZone.ID(zoneName: "NeerMinderHydrationZone", ownerName: CKCurrentUserDefaultName)
    private let profileRecordType = "HydrationShareProfile"
    private let reactionRecordType = "HydrationReaction"
    private let reactionSubID = "neerminder-e2ee-reactions-v2"
    private let seenReactionsDefaultsKey = "neerminder_seen_ck_reaction_ids"
    private let myReactionKeyDefaultsKey = "neerminder_my_e2ee_reaction_key_v1"

    var friends: [SharedFriendProgress] = []
    var incomingReactions: [IncomingFriendReaction] = []
    var activeShare: CKShare?
    var statusMessage: String?
    var lastActionFeedback: String?
    var sendingReactionKey: String?
    var isLoading: Bool = false

    private var container: CKContainer {
        CKContainer(identifier: containerID)
    }

    // MARK: - E2EE Key Management (CryptoKit AES-256-GCM + SHA-256)

    private func loadOrCreateLocalReactionKey() -> Data {
        if let existing = NeerMinderAppGroup.defaults.data(forKey: myReactionKeyDefaultsKey),
           existing.count == 32 {
            return existing
        }
        let key = SymmetricKey(size: .bits256)
        let data = key.withUnsafeBytes { Data($0) }
        NeerMinderAppGroup.defaults.set(data, forKey: myReactionKeyDefaultsKey)
        return data
    }

    private func persistLocalReactionKey(_ keyData: Data) {
        guard keyData.count == 32 else { return }
        NeerMinderAppGroup.defaults.set(keyData, forKey: myReactionKeyDefaultsKey)
    }

    /// Derives an opaque, privacy-preserving inbox lookup token from a 256-bit reaction key.
    private static func deriveInboxToken(from keyData: Data) -> String {
        var input = Data("neerminder-inbox-v1:".utf8)
        input.append(keyData)
        let digest = SHA256.hash(data: input)
        return Data(digest).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func encryptPayload(_ payload: EncryptedReactionPayload, keyData: Data) throws -> Data {
        let jsonData = try JSONEncoder().encode(payload)
        let symmetricKey = SymmetricKey(data: keyData)
        let sealedBox = try AES.GCM.seal(jsonData, using: symmetricKey)
        guard let combined = sealedBox.combined else {
            throw NSError(domain: "NeerMinderE2EE", code: -1, userInfo: [NSLocalizedDescriptionKey: "Failed to seal AES-GCM box"])
        }
        return combined
    }

    private static func decryptPayload(_ ciphertext: Data, keyData: Data) -> EncryptedReactionPayload? {
        guard keyData.count == 32 else { return nil }
        let symmetricKey = SymmetricKey(data: keyData)
        guard let box = try? AES.GCM.SealedBox(combined: ciphertext),
              let plaintext = try? AES.GCM.open(box, using: symmetricKey),
              let decoded = try? JSONDecoder().decode(EncryptedReactionPayload.self, from: plaintext) else {
            return nil
        }
        return decoded
    }

    private func populateEncryptedProfileRecord(
        _ record: CKRecord,
        from snapshot: store.NeerMinderSnapshot
    ) -> Data {
        // Reuse existing iCloud key across user's devices (iPhone + iPad) if already present
        let reactionKey: Data
        if let cloudKey = record.encryptedValues["reactionKey"] as? Data, cloudKey.count == 32 {
            reactionKey = cloudKey
            persistLocalReactionKey(cloudKey)
        } else {
            reactionKey = loadOrCreateLocalReactionKey()
        }

        record.encryptedValues["displayName"] = snapshot.profile.displayName
        record.encryptedValues["intakeMl"] = snapshot.todaySummary.totalEffectiveHydrationMl
        record.encryptedValues["goalMl"] = snapshot.todaySummary.goalMl
        record.encryptedValues["progressRatio"] = snapshot.todaySummary.progressRatio
        record.encryptedValues["dayKey"] = snapshot.todaySummary.dayKey
        record.encryptedValues["silhouette"] = snapshot.profile.silhouetteVariant.description
        record.encryptedValues["characterId"] = snapshot.profile.selectedCharacterId
        record.encryptedValues["reactionKey"] = reactionKey
        record["updatedAt"] = Date() as CKRecordValue
        return reactionKey
    }

    // MARK: - Publish & Subscribe

    func publishMyProgress(from snapshot: store.NeerMinderSnapshot) async {
        guard snapshot.profile.iCloudSyncEnabled else { return }
        do {
            let db = container.privateCloudDatabase
            _ = try? await db.save(CKRecordZone(zoneID: zoneID))
            let recordID = CKRecord.ID(recordName: "my_daily_hydration", zoneID: zoneID)
            let record = (try? await db.record(for: recordID)) ?? CKRecord(recordType: profileRecordType, recordID: recordID)
            let myKey = populateEncryptedProfileRecord(record, from: snapshot)
            _ = try await db.save(record)
            await ensureReactionSubscription(forKey: myKey)
        } catch {
            statusMessage = "Sign in to iCloud in Settings to share progress and exchange nudges."
        }
    }

    /// Registers a CloudKit Public DB query subscription matching ONLY our opaque `inboxToken`
    /// so incoming E2EE Nudges & Cheers trigger native push updates with zero custom servers!
    func ensureReactionSubscription(forKey keyData: Data? = nil) async {
        let resolvedKey = keyData ?? loadOrCreateLocalReactionKey()
        let token = Self.deriveInboxToken(from: resolvedKey)
        let publicDB = container.publicCloudDatabase
        let pred = NSPredicate(format: "inboxToken == %@", token)
        let pubSub = CKQuerySubscription(
            recordType: reactionRecordType,
            predicate: pred,
            subscriptionID: reactionSubID,
            options: [.firesOnRecordCreation]
        )
        let info = CKSubscription.NotificationInfo()
        info.title = "NeerMinder"
        info.alertBody = "A friend sent you a hydration nudge or cheer! 💧"
        info.soundName = "default"
        info.shouldSendContentAvailable = true
        pubSub.notificationInfo = info
        _ = try? await publicDB.save(pubSub)
    }

    func prepareShareForPresentation(snapshot: store.NeerMinderSnapshot) async -> CKShare? {
        isLoading = true
        defer { isLoading = false }
        do {
            let db = container.privateCloudDatabase
            _ = try? await db.save(CKRecordZone(zoneID: zoneID))
            let recordID = CKRecord.ID(recordName: "my_daily_hydration", zoneID: zoneID)
            let record = (try? await db.record(for: recordID)) ?? CKRecord(recordType: profileRecordType, recordID: recordID)
            let myKey = populateEncryptedProfileRecord(record, from: snapshot)

            // Strictly Read-Only private CKShare so invited friends can ONLY view progress (never edit it!)
            let share: CKShare
            if let existingRef = record.share,
               let existingShare = try? await db.record(for: existingRef.recordID) as? CKShare {
                share = existingShare
            } else {
                share = CKShare(rootRecord: record)
            }
            share[CKShare.SystemFieldKey.title] = "\(snapshot.profile.displayName)'s NeerMinder Hydration" as CKRecordValue
            share.publicPermission = .none
            for participant in share.participants where participant.role != .owner {
                participant.permission = .readOnly
            }

            _ = try await db.modifyRecords(saving: [record, share], deleting: [])
            await ensureReactionSubscription(forKey: myKey)
            self.activeShare = share
            self.statusMessage = nil
            return share
        } catch {
            self.statusMessage = "Sign in to iCloud in your device Settings to invite friends."
            return nil
        }
    }

    // MARK: - Fetch Shared Friends

    func fetchSharedFriends() async {
        isLoading = true
        defer { isLoading = false }
        do {
            let sharedDB = container.sharedCloudDatabase
            let zones = try await sharedDB.allRecordZones()
            var loaded: [SharedFriendProgress] = []
            for zone in zones {
                let query = CKQuery(recordType: profileRecordType, predicate: NSPredicate(value: true))
                let (results, _) = try await sharedDB.records(matching: query, inZoneWith: zone.zoneID)
                for (_, result) in results {
                    if case .success(let rec) = result {
                        let displayName = (rec.encryptedValues["displayName"] as? String)
                            ?? (rec["displayName"] as? String)
                            ?? "Friend"
                        let intakeMl = (rec.encryptedValues["intakeMl"] as? Double)
                            ?? (rec["intakeMl"] as? Double)
                            ?? 0.0
                        let goalMl = (rec.encryptedValues["goalMl"] as? Double)
                            ?? (rec["goalMl"] as? Double)
                            ?? 2000.0
                        let progressRatio = (rec.encryptedValues["progressRatio"] as? Double)
                            ?? (rec["progressRatio"] as? Double)
                            ?? 0.0
                        let silhouetteRaw = (rec.encryptedValues["silhouette"] as? String)
                            ?? (rec["silhouette"] as? String)
                            ?? "CLASSIC"
                        let characterId = (rec.encryptedValues["characterId"] as? String)
                            ?? (rec["characterId"] as? String)
                            ?? "classic_casual"
                        let reactionKeyData = rec.encryptedValues["reactionKey"] as? Data

                        loaded.append(SharedFriendProgress(
                            id: rec.recordID.recordName + "_" + zone.zoneID.ownerName,
                            recordName: rec.recordID.recordName,
                            zoneName: zone.zoneID.zoneName,
                            zoneOwnerName: zone.zoneID.ownerName,
                            displayName: displayName,
                            intakeMl: intakeMl,
                            goalMl: goalMl,
                            progressRatio: progressRatio,
                            lastUpdated: rec["updatedAt"] as? Date ?? Date(),
                            silhouetteRaw: silhouetteRaw,
                            characterId: characterId,
                            reactionKeyData: reactionKeyData
                        ))
                    }
                }
            }
            self.friends = loaded.sorted { $0.displayName.localizedCaseInsensitiveCompare($1.displayName) == .orderedAscending }
            syncFriendsCacheForWidgets()
        } catch {
            self.statusMessage = nil
        }
    }

    private func syncFriendsCacheForWidgets(incrementedPokeFriendId: String? = nil) {
        let existingById = Dictionary(uniqueKeysWithValues: NeerWidgetFriendsCache.load().map { ($0.id, $0) })
        let todayKey = Self.todayDayKey()
        let cached: [CachedWidgetFriend] = friends.map { f in
            let prev = existingById[f.id]
            let prevCount = (prev?.lastPokeDayKey == todayKey) ? (prev?.pokesSentToday ?? 0) : 0
            let nextCount = (f.id == incrementedPokeFriendId) ? min(3, prevCount + 1) : prevCount
            return CachedWidgetFriend(
                id: f.id,
                recordName: f.recordName,
                zoneName: f.zoneName,
                zoneOwnerName: f.zoneOwnerName,
                displayName: f.displayName,
                intakeMl: f.intakeMl,
                goalMl: f.goalMl,
                progressRatio: f.progressRatio,
                characterId: f.characterId,
                pokesSentToday: nextCount,
                lastPokeDayKey: todayKey,
                reactionKeyBase64: f.reactionKeyData?.base64EncodedString()
            )
        }
        NeerWidgetFriendsCache.save(cached)
        WidgetCenter.shared.reloadAllTimelines()
    }

    private static func todayDayKey() -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt.string(from: Date())
    }

    // MARK: - E2EE Nudge & Cheer (AES-256-GCM Ciphertext + Opaque Inbox Token)

    /// Encrypts a Nudge or Cheer with the friend's private `reactionKey` (AES-256-GCM)
    /// and writes ONLY `{ inboxToken, encryptedPayload, createdAt }` to CloudKit Public DB.
    func sendReaction(to friend: SharedFriendProgress, kind: FriendReactionKind, from senderName: String) async {
        let key = "\(friend.id)_\(kind.rawValue)"
        sendingReactionKey = key
        defer { sendingReactionKey = nil }

        guard let friendKeyData = friend.reactionKeyData, friendKeyData.count == 32 else {
            lastActionFeedback = nil
            statusMessage = "Ask \(friend.displayName) to open NeerMinder once to enable encrypted nudges & cheers."
            return
        }

        let safeSender = senderName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "A friend" : senderName
        let bodyText = kind == .nudge
            ? "\(safeSender) nudged you to grab a drink of water! 💧"
            : "\(safeSender) cheered your hydration progress! 🎉"

        do {
            let payload = EncryptedReactionPayload(
                kind: kind.rawValue,
                fromName: safeSender,
                message: bodyText
            )
            let ciphertext = try Self.encryptPayload(payload, keyData: friendKeyData)
            let token = Self.deriveInboxToken(from: friendKeyData)

            let publicDB = container.publicCloudDatabase
            let reactionID = CKRecord.ID(recordName: "react_\(UUID().uuidString)")
            let record = CKRecord(recordType: reactionRecordType, recordID: reactionID)
            record["inboxToken"] = token as CKRecordValue
            record["encryptedPayload"] = ciphertext as CKRecordValue
            record["createdAt"] = Date() as CKRecordValue

            _ = try await publicDB.save(record)
            if kind == .nudge {
                syncFriendsCacheForWidgets(incrementedPokeFriendId: friend.id)
            }
            lastActionFeedback = kind == .nudge
                ? "Sent an encrypted nudge to \(friend.displayName)! 💧"
                : "Sent an encrypted cheer to \(friend.displayName)! 🎉"
            statusMessage = nil
        } catch {
            lastActionFeedback = nil
            statusMessage = "Couldn't deliver reaction right now. Make sure you're signed in to iCloud."
        }
    }

    /// Queries our opaque `inboxToken` in Public DB and locally decrypts each AES-256-GCM payload
    /// using our private 256-bit `reactionKey` (rejecting any unauthenticated/forged record).
    func fetchIncomingReactions(notifyIfNew: Bool = false) async {
        do {
            let myKey = loadOrCreateLocalReactionKey()
            let myToken = Self.deriveInboxToken(from: myKey)
            let publicDB = container.publicCloudDatabase
            let cutoff = Date().addingTimeInterval(-48 * 3600)
            let predicate = NSPredicate(
                format: "inboxToken == %@ AND createdAt >= %@",
                myToken,
                cutoff as NSDate
            )
            let query = CKQuery(recordType: reactionRecordType, predicate: predicate)
            query.sortDescriptors = [NSSortDescriptor(key: "createdAt", ascending: false)]

            let (results, _) = try await publicDB.records(matching: query)
            var items: [IncomingFriendReaction] = []
            for (_, res) in results {
                if case .success(let rec) = res,
                   let ciphertext = rec["encryptedPayload"] as? Data,
                   let decoded = Self.decryptPayload(ciphertext, keyData: myKey) {
                    let kind = FriendReactionKind(rawValue: decoded.kind) ?? .nudge
                    items.append(IncomingFriendReaction(
                        id: rec.recordID.recordName,
                        recordName: rec.recordID.recordName,
                        kind: kind,
                        fromName: decoded.fromName,
                        message: decoded.message,
                        createdAt: rec["createdAt"] as? Date ?? Date()
                    ))
                }
            }
            items.sort { $0.createdAt > $1.createdAt }
            self.incomingReactions = items

            if notifyIfNew {
                deliverLocalNotificationsForUnseen(items)
            }
        } catch {
            // Gracefully ignore when record type hasn't been created yet
        }
    }

    func dismissReaction(_ reaction: IncomingFriendReaction) async {
        incomingReactions.removeAll { $0.id == reaction.id }
        let publicDB = container.publicCloudDatabase
        let recID = CKRecord.ID(recordName: reaction.recordName)
        _ = try? await publicDB.deleteRecord(withID: recID)
    }

    private func deliverLocalNotificationsForUnseen(_ items: [IncomingFriendReaction]) {
        let defaults = UserDefaults.standard
        var seen = Set(defaults.stringArray(forKey: seenReactionsDefaultsKey) ?? [])
        var changed = false
        for item in items where !seen.contains(item.id) {
            seen.insert(item.id)
            changed = true
            let content = UNMutableNotificationContent()
            content.title = item.kind == .nudge ? "Hydration Nudge 💧" : "Hydration Cheer 🎉"
            content.body = item.message
            content.sound = .default
            let req = UNNotificationRequest(identifier: "ck_react_\(item.id)", content: content, trigger: nil)
            UNUserNotificationCenter.current().add(req)
        }
        if changed {
            defaults.set(Array(seen.suffix(100)), forKey: seenReactionsDefaultsKey)
        }
    }

    func acceptShare(metadata: CKShare.Metadata) async {
        do {
            try await container.accept(metadata)
            await fetchSharedFriends()
            lastActionFeedback = "Connected with your friend on NeerMinder! 💧"
        } catch {
            statusMessage = "Could not accept friend invite: \(error.localizedDescription)"
        }
    }

    func handleRemoteNotification() async {
        await fetchIncomingReactions(notifyIfNew: true)
        await fetchSharedFriends()
    }

    func flushPendingWidgetReactions(senderName: String) async {
        guard let data = NeerMinderAppGroup.defaults.data(forKey: NeerMinderAppGroup.pendingReactionsKey),
              let queued = try? JSONDecoder().decode([PendingWidgetReaction].self, from: data),
              !queued.isEmpty else { return }

        NeerMinderAppGroup.defaults.removeObject(forKey: NeerMinderAppGroup.pendingReactionsKey)
        if friends.isEmpty {
            await fetchSharedFriends()
        }
        for item in queued {
            guard let friend = friends.first(where: { $0.id == item.friendId }) else { continue }
            let kind = FriendReactionKind(rawValue: item.kind) ?? .nudge
            await sendReaction(to: friend, kind: kind, from: senderName)
        }
    }

    func shareContainer() -> CKContainer { container }
}

/// SwiftUI bridge for native `UICloudSharingController` with Read-Only private permissions
/// so invited friends can only view your hydration progress (never edit it).
struct CloudSharingSheetView: UIViewControllerRepresentable {
    let share: CKShare
    let container: CKContainer

    func makeUIViewController(context: Context) -> UICloudSharingController {
        let controller = UICloudSharingController(share: share, container: container)
        controller.availablePermissions = [.allowReadOnly, .allowPrivate]
        return controller
    }

    func updateUIViewController(_ uiViewController: UICloudSharingController, context: Context) {}
}

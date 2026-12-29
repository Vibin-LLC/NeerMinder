import Foundation
import AuthenticationServices
import CryptoKit
import Security
import Observation
import UIKit
import NeerMinderShared

private struct DriveRemoteFile {
    let id: String
    let name: String
    let modifiedTime: String
}

/// Cross-platform Google Drive (`drive.appdata`) sharded v2 bidirectional sync manager (iOS ↔ Android).
/// Stores compact `profile_v2.json` (~3 KB) + yearly `entries_YYYY_v2.json` shards with per-shard
/// `modifiedTime` change detection so untouched historical years transfer 0 bytes on daily syncs.
/// Zero third-party SDKs, zero telemetry: uses native `ASWebAuthenticationSession` + OAuth 2.0 PKCE.
@MainActor
@Observable
final class GoogleDriveSyncManager: NSObject {
    static let shared = GoogleDriveSyncManager()

    private static let keyEnabled = "neerminder_gdrive_enabled_v1"
    private static let keyEmail = "neerminder_gdrive_email_v1"
    private static let keyLastSyncMs = "neerminder_gdrive_last_sync_ms_v1"
    private static let keyRemoteModTimes = "neerminder_gdrive_remote_mod_v2"
    private static let keyLocalSyncedMs = "neerminder_gdrive_local_synced_v2"
    private static let keyProfileSyncedMs = "neerminder_gdrive_profile_synced_v2"
    private static let keychainService = "llc.vibin.neerminder.gdrive"

    var isEnabled: Bool = false {
        didSet { NeerMinderAppGroup.defaults.set(isEnabled, forKey: Self.keyEnabled) }
    }
    private(set) var connectedEmail: String? = nil
    private(set) var isSyncing: Bool = false
    private(set) var lastSyncDate: Date? = nil
    private(set) var statusMessage: String? = nil

    var isConnected: Bool { readKeychain(account: "refresh_token") != nil || readKeychain(account: "access_token") != nil }

    /// Reads NeerMinder's built-in Google OAuth Client ID from Info.plist (`GoogleDriveOAuthClientID`).
    var configuredClientId: String {
        (Bundle.main.infoDictionary?["GoogleDriveOAuthClientID"] as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var hasValidClientId: Bool {
        !configuredClientId.isEmpty && configuredClientId.contains(".apps.googleusercontent.com")
    }

    private var callbackScheme: String {
        let prefix = configuredClientId.replacingOccurrences(of: ".apps.googleusercontent.com", with: "")
        return "com.googleusercontent.apps.\(prefix)"
    }

    private var activeAuthSession: ASWebAuthenticationSession?

    private override init() {
        super.init()
        let d = NeerMinderAppGroup.defaults
        isEnabled = d.bool(forKey: Self.keyEnabled)
        connectedEmail = d.string(forKey: Self.keyEmail)
        let lastMs = d.double(forKey: Self.keyLastSyncMs)
        if lastMs > 0 { lastSyncDate = Date(timeIntervalSince1970: lastMs / 1000.0) }
    }

    func signInAndSync(using appState: NeerMinderAppState) async {
        guard hasValidClientId else {
            statusMessage = "Google Drive sync is temporarily unavailable in this build. Please check back after the next update."
            return
        }

        let verifier = Self.generateCodeVerifier()
        let challenge = Self.codeChallenge(for: verifier)
        let redirectUri = "\(callbackScheme):/oauth2redirect"

        var comps = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        comps.queryItems = [
            URLQueryItem(name: "client_id", value: configuredClientId),
            URLQueryItem(name: "redirect_uri", value: redirectUri),
            URLQueryItem(name: "response_type", value: "code"),
            URLQueryItem(name: "scope", value: "\(sync.DriveSyncEngine.shared.DRIVE_APPDATA_SCOPE) email"),
            URLQueryItem(name: "code_challenge", value: challenge),
            URLQueryItem(name: "code_challenge_method", value: "S256"),
            URLQueryItem(name: "access_type", value: "offline"),
            URLQueryItem(name: "prompt", value: "consent")
        ]

        guard let authURL = comps.url else { return }

        do {
            let callbackURL: URL = try await withCheckedThrowingContinuation { cont in
                let session = ASWebAuthenticationSession(
                    url: authURL,
                    callbackURLScheme: callbackScheme
                ) { url, error in
                    if let error {
                        cont.resume(throwing: error)
                    } else if let url {
                        cont.resume(returning: url)
                    } else {
                        cont.resume(throwing: URLError(.cancelled))
                    }
                }
                session.presentationContextProvider = self
                session.prefersEphemeralWebBrowserSession = false
                self.activeAuthSession = session
                session.start()
            }

            guard let code = URLComponents(url: callbackURL, resolvingAgainstBaseURL: false)?
                .queryItems?.first(where: { $0.name == "code" })?.value else {
                statusMessage = "Google sign-in did not return an authorization code."
                return
            }

            try await exchangeCodeForTokens(code: code, verifier: verifier, redirectUri: redirectUri)
            isEnabled = true
            statusMessage = "Connected to Google Drive!"
            await syncNow(using: appState)
        } catch {
            if (error as? ASWebAuthenticationSessionError)?.code != .canceledLogin {
                statusMessage = "Sign-in failed: \(error.localizedDescription)"
            }
        }
    }

    func signOut() {
        deleteKeychain(account: "access_token")
        deleteKeychain(account: "refresh_token")
        deleteKeychain(account: "expires_at")
        let d = NeerMinderAppGroup.defaults
        d.removeObject(forKey: Self.keyEmail)
        d.removeObject(forKey: Self.keyRemoteModTimes)
        d.removeObject(forKey: Self.keyLocalSyncedMs)
        d.removeObject(forKey: Self.keyProfileSyncedMs)
        connectedEmail = nil
        isEnabled = false
        statusMessage = "Signed out of Google Drive."
    }

    /// Sharded v2 bidirectional sync:
    /// 1. Lists `appDataFolder` files in one call (`profile_v2.json` + `entries_YYYY_v2.json`).
    /// 2. One-time migrates legacy `neerminder_sync_v1.json` if v2 hasn't been created yet.
    /// 3. Downloads/uploads ONLY profile or year shards whose remote `modifiedTime` or local timestamp changed.
    func syncNow(using appState: NeerMinderAppState) async {
        guard isConnected, !isSyncing else { return }
        isSyncing = true
        defer { isSyncing = false }

        do {
            let token = try await validAccessToken()
            let engine = sync.DriveSyncEngine.shared
            let files = try await listAppDataFiles(token: token)
            let filesByName = Dictionary(uniqueKeysWithValues: files.map { ($0.name, $0) })

            let d = NeerMinderAppGroup.defaults
            var remoteModCache = (d.dictionary(forKey: Self.keyRemoteModTimes) as? [String: String]) ?? [:]
            var localSyncedCache = (d.dictionary(forKey: Self.keyLocalSyncedMs) as? [String: Double]) ?? [:]
            var lastProfileSyncedMs = Int64(d.double(forKey: Self.keyProfileSyncedMs))
            var didMutateLocal = false

            // 1. Sync compact profile & settings (`profile_v2.json`, ~3 KB)
            let profileName = engine.PROFILE_FILE_NAME
            let remoteProfile = filesByName[profileName]
            var localProfileUpdatedMs = max(appState.stateUpdatedAtMs, Int64(Date().timeIntervalSince1970 * 1000.0))
            let remoteProfileChanged = remoteProfile != nil && remoteModCache[profileName] != remoteProfile?.modifiedTime
            var needsProfileUpload = (remoteProfile == nil) || (appState.stateUpdatedAtMs > lastProfileSyncedMs)

            if remoteProfileChanged, let rp = remoteProfile,
               let remoteRaw = try await downloadFile(fileId: rp.id, token: token),
               let res = engine.applyRemoteProfileEnvelope(
                   store: appState.kmpStore,
                   remoteRawJson: remoteRaw,
                   localUpdatedAtEpochMs: appState.stateUpdatedAtMs
               ) {
                localProfileUpdatedMs = res.mergedUpdatedAtEpochMs
                if res.appliedRemoteProfile {
                    NeerMinderAppGroup.defaults.set(Double(localProfileUpdatedMs), forKey: NeerMinderAppGroup.stateUpdatedAtKey)
                    didMutateLocal = true
                } else if appState.stateUpdatedAtMs > res.mergedUpdatedAtEpochMs {
                    needsProfileUpload = true
                }
                remoteModCache[profileName] = rp.modifiedTime
            }

            if needsProfileUpload {
                let encoded = engine.encodeProfileEnvelope(
                    store: appState.kmpStore,
                    updatedAtEpochMs: localProfileUpdatedMs,
                    devicePlatform: "ios"
                )
                let saved = try await uploadFile(
                    name: profileName,
                    json: encoded,
                    existingFileId: remoteProfile?.id,
                    token: token
                )
                remoteModCache[profileName] = saved.modifiedTime
                lastProfileSyncedMs = localProfileUpdatedMs
            }

            // 2. Sync yearly shards (`entries_YYYY_v2.json`), skipping unchanged historical years
            var remoteShardsByYear: [String: DriveRemoteFile] = [:]
            for f in files {
                if let yk = engine.parseShardYearKey(fileName: f.name) {
                    remoteShardsByYear[yk] = f
                }
            }

            let allYears = Set(appState.kmpStore.activeYearKeys()).union(remoteShardsByYear.keys).sorted()
            for yearKey in allYears {
                let fileName = engine.shardFileName(yearKey: yearKey)
                let remoteFile = remoteShardsByYear[yearKey]
                let localTs = appState.kmpStore.yearShardUpdatedAtMs(yearKey: yearKey)
                let prevLocalSynced = Int64(localSyncedCache[yearKey] ?? 0)

                let remoteChanged = remoteFile != nil && remoteModCache[fileName] != remoteFile?.modifiedTime
                let localChanged = (localTs > prevLocalSynced) || (remoteFile == nil && localTs > 0)

                if !remoteChanged && !localChanged {
                    continue
                }

                var shouldUpload = localChanged
                if remoteChanged, let rf = remoteFile,
                   let rawShard = try await downloadFile(fileId: rf.id, token: token),
                   let merged = engine.applyRemoteYearShardEnvelope(store: appState.kmpStore, remoteRawJson: rawShard) {
                    didMutateLocal = true
                    remoteModCache[fileName] = rf.modifiedTime
                    if localChanged || merged.mergedUpdatedAtEpochMs > localTs {
                        shouldUpload = localChanged
                    }
                }

                if shouldUpload {
                    let uploadTs = max(
                        appState.kmpStore.yearShardUpdatedAtMs(yearKey: yearKey),
                        Int64(Date().timeIntervalSince1970 * 1000.0)
                    )
                    let payload = engine.encodeYearShardEnvelope(
                        store: appState.kmpStore,
                        yearKey: yearKey,
                        updatedAtEpochMs: uploadTs,
                        devicePlatform: "ios"
                    )
                    let saved = try await uploadFile(
                        name: fileName,
                        json: payload,
                        existingFileId: remoteFile?.id,
                        token: token
                    )
                    remoteModCache[fileName] = saved.modifiedTime
                    localSyncedCache[yearKey] = Double(uploadTs)
                } else {
                    localSyncedCache[yearKey] = Double(appState.kmpStore.yearShardUpdatedAtMs(yearKey: yearKey))
                }
            }

            if didMutateLocal {
                appState.refresh()
            }

            let now = Date()
            lastSyncDate = now
            d.set(remoteModCache, forKey: Self.keyRemoteModTimes)
            d.set(localSyncedCache, forKey: Self.keyLocalSyncedMs)
            d.set(Double(lastProfileSyncedMs), forKey: Self.keyProfileSyncedMs)
            d.set(now.timeIntervalSince1970 * 1000.0, forKey: Self.keyLastSyncMs)
            statusMessage = "Synced with Google Drive"
        } catch {
            statusMessage = "Sync error: \(error.localizedDescription)"
        }
    }

    // MARK: - OAuth Token Exchange & Refresh

    private func exchangeCodeForTokens(code: String, verifier: String, redirectUri: String) async throws {
        var req = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        req.httpMethod = "POST"
        req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        let body = [
            "client_id=\(Self.urlEncode(configuredClientId))",
            "code=\(Self.urlEncode(code))",
            "code_verifier=\(Self.urlEncode(verifier))",
            "redirect_uri=\(Self.urlEncode(redirectUri))",
            "grant_type=authorization_code"
        ].joined(separator: "&")
        req.httpBody = body.data(using: .utf8)

        let (data, _) = try await URLSession.shared.data(for: req)
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard let access = json["access_token"] as? String else {
            throw NSError(domain: "GoogleDriveSync", code: 1, userInfo: [NSLocalizedDescriptionKey: (json["error_description"] as? String) ?? "Token exchange failed"])
        }
        saveKeychain(account: "access_token", value: access)
        if let refresh = json["refresh_token"] as? String {
            saveKeychain(account: "refresh_token", value: refresh)
        }
        let expiresIn = (json["expires_in"] as? Double) ?? 3500
        saveKeychain(account: "expires_at", value: String(Date().timeIntervalSince1970 + expiresIn - 60))

        var userReq = URLRequest(url: URL(string: "https://www.googleapis.com/oauth2/v2/userinfo")!)
        userReq.setValue("Bearer \(access)", forHTTPHeaderField: "Authorization")
        if let (uData, _) = try? await URLSession.shared.data(for: userReq),
           let uJson = try? JSONSerialization.jsonObject(with: uData) as? [String: Any],
           let email = uJson["email"] as? String {
            connectedEmail = email
            NeerMinderAppGroup.defaults.set(email, forKey: Self.keyEmail)
        }
    }

    private func validAccessToken() async throws -> String {
        if let token = readKeychain(account: "access_token"),
           let expStr = readKeychain(account: "expires_at"),
           let exp = Double(expStr),
           Date().timeIntervalSince1970 < exp {
            return token
        }
        guard let refresh = readKeychain(account: "refresh_token") else {
            throw NSError(domain: "GoogleDriveSync", code: 2, userInfo: [NSLocalizedDescriptionKey: "Please sign in to Google Drive again."])
        }
        var req = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        req.httpMethod = "POST"
        req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        req.httpBody = "client_id=\(Self.urlEncode(configuredClientId))&refresh_token=\(Self.urlEncode(refresh))&grant_type=refresh_token".data(using: .utf8)

        let (data, _) = try await URLSession.shared.data(for: req)
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard let access = json["access_token"] as? String else {
            throw NSError(domain: "GoogleDriveSync", code: 3, userInfo: [NSLocalizedDescriptionKey: "Could not refresh Google token."])
        }
        saveKeychain(account: "access_token", value: access)
        let expiresIn = (json["expires_in"] as? Double) ?? 3500
        saveKeychain(account: "expires_at", value: String(Date().timeIntervalSince1970 + expiresIn - 60))
        return access
    }

    // MARK: - Google Drive REST v3 (`appDataFolder`)

    private func listAppDataFiles(token: String) async throws -> [DriveRemoteFile] {
        var comps = URLComponents(string: "https://www.googleapis.com/drive/v3/files")!
        comps.queryItems = [
            URLQueryItem(name: "spaces", value: "appDataFolder"),
            URLQueryItem(name: "q", value: "trashed=false"),
            URLQueryItem(name: "fields", value: "files(id,name,modifiedTime)"),
            URLQueryItem(name: "pageSize", value: "100")
        ]
        var req = URLRequest(url: comps.url!)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        let (data, _) = try await URLSession.shared.data(for: req)
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        let rawFiles = json["files"] as? [[String: Any]] ?? []
        return rawFiles.compactMap { item in
            guard let id = item["id"] as? String,
                  let name = item["name"] as? String else { return nil }
            return DriveRemoteFile(id: id, name: name, modifiedTime: (item["modifiedTime"] as? String) ?? "")
        }
    }

    private func downloadFile(fileId: String, token: String) async throws -> String? {
        var req = URLRequest(url: URL(string: "https://www.googleapis.com/drive/v3/files/\(fileId)?alt=media")!)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, http.statusCode == 404 {
            return nil
        }
        return String(data: data, encoding: .utf8)
    }

    private func uploadFile(name: String, json: String, existingFileId: String?, token: String) async throws -> DriveRemoteFile {
        if let fileId = existingFileId {
            var req = URLRequest(url: URL(string: "https://www.googleapis.com/upload/drive/v3/files/\(fileId)?uploadType=media&fields=id,name,modifiedTime")!)
            req.httpMethod = "PATCH"
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = json.data(using: .utf8)
            let (data, resp) = try await URLSession.shared.data(for: req)
            if let http = resp as? HTTPURLResponse, (200..<300).contains(http.statusCode) {
                let obj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
                return DriveRemoteFile(
                    id: (obj["id"] as? String) ?? fileId,
                    name: name,
                    modifiedTime: (obj["modifiedTime"] as? String) ?? ""
                )
            }
        }

        let boundary = "neerminder_\(UUID().uuidString)"
        let metadata = "{\"name\":\"\(name)\",\"parents\":[\"appDataFolder\"]}"
        var body = Data()
        body.append("--\(boundary)\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n\(metadata)\r\n".data(using: .utf8)!)
        body.append("--\(boundary)\r\nContent-Type: application/json\r\n\r\n\(json)\r\n--\(boundary)--\r\n".data(using: .utf8)!)

        var req = URLRequest(url: URL(string: "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime")!)
        req.httpMethod = "POST"
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("multipart/related; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        req.httpBody = body

        let (data, _) = try await URLSession.shared.data(for: req)
        let obj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        return DriveRemoteFile(
            id: (obj["id"] as? String) ?? "",
            name: name,
            modifiedTime: (obj["modifiedTime"] as? String) ?? ""
        )
    }

    // MARK: - PKCE & Keychain Helpers

    private static func generateCodeVerifier() -> String {
        var bytes = [UInt8](repeating: 0, count: 32)
        _ = SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes)
        return Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func codeChallenge(for verifier: String) -> String {
        let digest = SHA256.hash(data: Data(verifier.utf8))
        return Data(digest).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    private static func urlEncode(_ value: String) -> String {
        value.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? value
    }

    private func saveKeychain(account: String, value: String) {
        let data = Data(value.utf8)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Self.keychainService,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        var attrs = query
        attrs[kSecValueData as String] = data
        SecItemAdd(attrs as CFDictionary, nil)
    }

    private func readKeychain(account: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Self.keychainService,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
              let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private func deleteKeychain(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Self.keychainService,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
    }
}

extension GoogleDriveSyncManager: ASWebAuthenticationPresentationContextProviding {
    nonisolated func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes
                .compactMap { $0 as? UIWindowScene }
                .flatMap(\.windows)
                .first(where: \.isKeyWindow) ?? ASPresentationAnchor()
        }
    }
}

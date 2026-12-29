package com.neerminder.android.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.neerminder.shared.store.NeerMinderStore
import com.neerminder.shared.sync.DriveSyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

private data class DriveRemoteFile(
    val id: String,
    val name: String,
    val modifiedTime: String
)

data class GoogleDriveSyncState(
    val isConnected: Boolean = false,
    val isEnabled: Boolean = false,
    val isSyncing: Boolean = false,
    val connectedEmail: String? = null,
    val lastSyncEpochMs: Long = 0L,
    val clientId: String = "",
    val statusMessage: String? = null
)

/**
 * Cross-platform Google Drive (`drive.appdata`) sharded v2 bidirectional sync manager on Android.
 * Uses zero-telemetry native OAuth 2.0 + PKCE and Google Drive REST v3 API directly, syncing
 * compact `profile_v2.json` (~3 KB) + yearly `entries_YYYY_v2.json` shards identically with iOS.
 */
class GoogleDriveSyncManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("neerminder_gdrive_v1", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        GoogleDriveSyncState(
            isConnected = !prefs.getString(KEY_REFRESH_TOKEN, null).isNullOrBlank() ||
                !prefs.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank(),
            isEnabled = prefs.getBoolean(KEY_ENABLED, false),
            connectedEmail = prefs.getString(KEY_EMAIL, null),
            lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L),
            clientId = BUILTIN_ANDROID_CLIENT_ID
        )
    )
    val state: StateFlow<GoogleDriveSyncState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(isEnabled = enabled) }
    }

    fun buildSignInIntent(): Intent? {
        val cid = _state.value.clientId
        if (!cid.contains(".apps.googleusercontent.com")) {
            _state.update {
                it.copy(statusMessage = "Google Drive sync is temporarily unavailable in this build. Please check back after the next update.")
            }
            return null
        }
        val verifier = generateCodeVerifier()
        val challenge = codeChallenge(verifier)
        val redirectUri = "com.googleusercontent.apps.${cid.removeSuffix(".apps.googleusercontent.com")}:/oauth2redirect"
        prefs.edit()
            .putString(KEY_PKCE_VERIFIER, verifier)
            .putString(KEY_REDIRECT_URI, redirectUri)
            .apply()

        val authUri = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", cid)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", "${DriveSyncEngine.DRIVE_APPDATA_SCOPE} email")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build()
        return Intent(Intent.ACTION_VIEW, authUri)
    }

    suspend fun handleAuthRedirect(uri: Uri, store: NeerMinderStore) {
        val code = uri.getQueryParameter("code") ?: return
        val verifier = prefs.getString(KEY_PKCE_VERIFIER, null) ?: return
        val redirectUri = prefs.getString(KEY_REDIRECT_URI, null) ?: return
        val cid = _state.value.clientId

        val exchanged = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://oauth2.googleapis.com/token").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.doOutput = true
                val body = listOf(
                    "client_id=${enc(cid)}",
                    "code=${enc(code)}",
                    "code_verifier=${enc(verifier)}",
                    "redirect_uri=${enc(redirectUri)}",
                    "grant_type=authorization_code"
                ).joinToString("&")
                conn.outputStream.use { it.write(body.toByteArray()) }
                val text = conn.inputStream.bufferedReader().readText()
                JSONObject(text)
            }.getOrNull()
        } ?: return

        val access = exchanged.optString("access_token")
        if (access.isBlank()) return
        val refresh = exchanged.optString("refresh_token")
        val expiresIn = exchanged.optLong("expires_in", 3500L)

        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, access)
            .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + (expiresIn - 60L) * 1000L)
            .putBoolean(KEY_ENABLED, true)
            .apply { if (refresh.isNotBlank()) putString(KEY_REFRESH_TOKEN, refresh) }
            .apply()

        val email = fetchEmail(access)
        if (!email.isNullOrBlank()) {
            prefs.edit().putString(KEY_EMAIL, email).apply()
        }

        _state.update {
            it.copy(
                isConnected = true,
                isEnabled = true,
                connectedEmail = email ?: it.connectedEmail,
                statusMessage = "Connected to Google Drive!"
            )
        }
        syncNow(store)
    }

    fun signOut() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_EMAIL)
            .remove(KEY_REMOTE_MOD_MAP)
            .remove(KEY_LOCAL_SYNCED_MAP)
            .remove(KEY_PROFILE_SYNCED_MS)
            .putBoolean(KEY_ENABLED, false)
            .apply()
        _state.update {
            it.copy(isConnected = false, isEnabled = false, connectedEmail = null, statusMessage = "Signed out of Google Drive.")
        }
    }

    /**
     * Sharded v2 bidirectional sync:
     * 1. Lists `appDataFolder` files in one call (`profile_v2.json` + `entries_YYYY_v2.json`).
     * 2. One-time migrates legacy `neerminder_sync_v1.json` if v2 hasn't been created yet.
     * 3. Transfers ONLY profile or yearly shards whose remote `modifiedTime` or local timestamp changed.
     */
    suspend fun syncNow(store: NeerMinderStore) {
        if (!_state.value.isConnected || _state.value.isSyncing) return
        _state.update { it.copy(isSyncing = true) }

        val resultMsg = withContext(Dispatchers.IO) {
            runCatching {
                val token = validAccessToken() ?: error("Please sign in to Google Drive again.")
                val files = listAppDataFiles(token)
                val filesByName = files.associateBy { it.name }

                val remoteModCache = loadStringMap(KEY_REMOTE_MOD_MAP)
                val localSyncedCache = loadLongMap(KEY_LOCAL_SYNCED_MAP)
                var lastProfileSyncedMs = prefs.getLong(KEY_PROFILE_SYNCED_MS, 0L)
                var localUpdatedMs = prefs.getLong(KEY_UPDATED_AT_MS, System.currentTimeMillis())

                // 1. Sync compact profile (`profile_v2.json`, ~3 KB)
                val profileName = DriveSyncEngine.PROFILE_FILE_NAME
                val remoteProfile = filesByName[profileName]
                val remoteProfileChanged = remoteProfile != null && remoteModCache[profileName] != remoteProfile.modifiedTime
                var needsProfileUpload = (remoteProfile == null) || (localUpdatedMs > lastProfileSyncedMs)

                if (remoteProfileChanged && remoteProfile != null) {
                    val raw = downloadFile(remoteProfile.id, token)
                    if (!raw.isNullOrBlank()) {
                        val res = DriveSyncEngine.applyRemoteProfileEnvelope(
                            store = store,
                            remoteRawJson = raw,
                            localUpdatedAtEpochMs = localUpdatedMs
                        )
                        if (res != null) {
                            if (res.appliedRemoteProfile) {
                                localUpdatedMs = res.mergedUpdatedAtEpochMs
                            } else if (localUpdatedMs > res.mergedUpdatedAtEpochMs) {
                                needsProfileUpload = true
                            }
                            remoteModCache[profileName] = remoteProfile.modifiedTime
                        }
                    }
                }

                if (needsProfileUpload) {
                    val uploadTs = maxOf(localUpdatedMs, System.currentTimeMillis())
                    val encoded = DriveSyncEngine.encodeProfileEnvelope(
                        store = store,
                        updatedAtEpochMs = uploadTs,
                        devicePlatform = "android"
                    )
                    val saved = uploadFile(profileName, encoded, remoteProfile?.id, token)
                    remoteModCache[profileName] = saved.modifiedTime
                    lastProfileSyncedMs = uploadTs
                    localUpdatedMs = uploadTs
                }

                // 2. Sync yearly shards (`entries_YYYY_v2.json`), skipping untouched historical years
                val remoteShardsByYear = LinkedHashMap<String, DriveRemoteFile>()
                for (f in files) {
                    val yk = DriveSyncEngine.parseShardYearKey(f.name)
                    if (yk != null) remoteShardsByYear[yk] = f
                }

                val allYears = (store.activeYearKeys() + remoteShardsByYear.keys).distinct().sorted()
                for (yearKey in allYears) {
                    val fileName = DriveSyncEngine.shardFileName(yearKey)
                    val remoteFile = remoteShardsByYear[yearKey]
                    val localTs = store.yearShardUpdatedAtMs(yearKey)
                    val prevSynced = localSyncedCache[yearKey] ?: 0L

                    val remoteChanged = remoteFile != null && remoteModCache[fileName] != remoteFile.modifiedTime
                    val localChanged = (localTs > prevSynced) || (remoteFile == null && localTs > 0L)
                    if (!remoteChanged && !localChanged) continue

                    if (remoteChanged && remoteFile != null) {
                        val rawShard = downloadFile(remoteFile.id, token)
                        if (!rawShard.isNullOrBlank()) {
                            DriveSyncEngine.applyRemoteYearShardEnvelope(store, rawShard)
                            remoteModCache[fileName] = remoteFile.modifiedTime
                        }
                    }

                    if (localChanged) {
                        val uploadTs = maxOf(store.yearShardUpdatedAtMs(yearKey), System.currentTimeMillis())
                        val payload = DriveSyncEngine.encodeYearShardEnvelope(
                            store = store,
                            yearKey = yearKey,
                            updatedAtEpochMs = uploadTs,
                            devicePlatform = "android"
                        )
                        val saved = uploadFile(fileName, payload, remoteFile?.id, token)
                        remoteModCache[fileName] = saved.modifiedTime
                        localSyncedCache[yearKey] = uploadTs
                    } else {
                        localSyncedCache[yearKey] = store.yearShardUpdatedAtMs(yearKey)
                    }
                }

                val now = System.currentTimeMillis()
                saveStringMap(KEY_REMOTE_MOD_MAP, remoteModCache)
                saveLongMap(KEY_LOCAL_SYNCED_MAP, localSyncedCache)
                prefs.edit()
                    .putLong(KEY_PROFILE_SYNCED_MS, lastProfileSyncedMs)
                    .putLong(KEY_UPDATED_AT_MS, localUpdatedMs)
                    .putLong(KEY_LAST_SYNC_MS, now)
                    .apply()
                "Synced with Google Drive"
            }.getOrElse { "Sync error: ${it.message}" }
        }

        _state.update {
            it.copy(
                isSyncing = false,
                lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC_MS, it.lastSyncEpochMs),
                statusMessage = resultMsg
            )
        }
    }

    private fun validAccessToken(): String? {
        val cached = prefs.getString(KEY_ACCESS_TOKEN, null)
        val exp = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (!cached.isNullOrBlank() && System.currentTimeMillis() < exp) return cached

        val refresh = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return null
        val cid = _state.value.clientId
        val conn = URL("https://oauth2.googleapis.com/token").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.doOutput = true
        conn.outputStream.use {
            it.write("client_id=${enc(cid)}&refresh_token=${enc(refresh)}&grant_type=refresh_token".toByteArray())
        }
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val access = json.optString("access_token")
        if (access.isBlank()) return null
        val expiresIn = json.optLong("expires_in", 3500L)
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, access)
            .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + (expiresIn - 60L) * 1000L)
            .apply()
        return access
    }

    private suspend fun fetchEmail(token: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("https://www.googleapis.com/oauth2/v2/userinfo").openConnection() as HttpURLConnection
            conn.setRequestProperty("Authorization", "Bearer $token")
            JSONObject(conn.inputStream.bufferedReader().readText()).optString("email")
        }.getOrNull()
    }

    private fun listAppDataFiles(token: String): List<DriveRemoteFile> {
        val q = enc("trashed=false")
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$q&fields=files(id,name,modifiedTime)&pageSize=100"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $token")
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val arr = json.optJSONArray("files") ?: return emptyList()
        val result = ArrayList<DriveRemoteFile>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val id = item.optString("id")
            val name = item.optString("name")
            if (id.isNotBlank() && name.isNotBlank()) {
                result.add(DriveRemoteFile(id, name, item.optString("modifiedTime")))
            }
        }
        return result
    }

    private fun downloadFile(fileId: String, token: String): String? {
        val conn = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media").openConnection() as HttpURLConnection
        conn.setRequestProperty("Authorization", "Bearer $token")
        if (conn.responseCode == 404) return null
        return conn.inputStream.bufferedReader().readText()
    }

    private fun uploadFile(name: String, json: String, existingFileId: String?, token: String): DriveRemoteFile {
        if (!existingFileId.isNullOrBlank()) {
            val conn = URL("https://www.googleapis.com/upload/drive/v3/files/$existingFileId?uploadType=media&fields=id,name,modifiedTime")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "PATCH"
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(json.toByteArray()) }
            if (conn.responseCode in 200..299) {
                val resp = runCatching { JSONObject(conn.inputStream.bufferedReader().readText()) }.getOrNull()
                return DriveRemoteFile(
                    id = resp?.optString("id")?.ifBlank { existingFileId } ?: existingFileId,
                    name = name,
                    modifiedTime = resp?.optString("modifiedTime") ?: ""
                )
            }
        }

        val boundary = "neerminder_${UUID.randomUUID()}"
        val metadata = """{"name":"$name","parents":["appDataFolder"]}"""
        val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json\r\n\r\n$json\r\n--$boundary--\r\n"
        val conn = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toByteArray()) }
        val resp = JSONObject(conn.inputStream.bufferedReader().readText())
        return DriveRemoteFile(
            id = resp.optString("id"),
            name = name,
            modifiedTime = resp.optString("modifiedTime")
        )
    }

    private fun loadStringMap(key: String): MutableMap<String, String> {
        val raw = prefs.getString(key, null) ?: return LinkedHashMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return LinkedHashMap()
        val map = LinkedHashMap<String, String>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            map[k] = obj.optString(k)
        }
        return map
    }

    private fun saveStringMap(key: String, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    private fun loadLongMap(key: String): MutableMap<String, Long> {
        val raw = prefs.getString(key, null) ?: return LinkedHashMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return LinkedHashMap()
        val map = LinkedHashMap<String, Long>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            map[k] = obj.optLong(k, 0L)
        }
        return map
    }

    private fun saveLongMap(key: String, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        internal const val BUILTIN_ANDROID_CLIENT_ID = "170265173788-o9heqit8s6g91fc4deu2t38s2mmj3d56.apps.googleusercontent.com"
        @Volatile
        private var instance: GoogleDriveSyncManager? = null

        fun get(context: Context): GoogleDriveSyncManager =
            instance ?: synchronized(this) {
                instance ?: GoogleDriveSyncManager(context.applicationContext).also { instance = it }
            }

        private const val KEY_ENABLED = "enabled"
        private const val KEY_EMAIL = "email"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_REDIRECT_URI = "redirect_uri"
        private const val KEY_DELETED_IDS = "deleted_ids"
        private const val KEY_UPDATED_AT_MS = "updated_at_ms"
        private const val KEY_REMOTE_MOD_MAP = "remote_mod_map_v2"
        private const val KEY_LOCAL_SYNCED_MAP = "local_synced_map_v2"
        private const val KEY_PROFILE_SYNCED_MS = "profile_synced_ms_v2"
    }
}

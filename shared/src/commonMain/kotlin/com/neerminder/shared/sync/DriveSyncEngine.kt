package com.neerminder.shared.sync

import com.neerminder.shared.store.NeerMinderStore
import com.neerminder.shared.store.ProfileMetaState
import com.neerminder.shared.store.YearEntriesShard
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Compact v2 profile & settings file (~3 KB) stored at `appDataFolder/profile_v2.json`. */
@Serializable
data class DriveProfileEnvelope(
    val schemaVersion: Int = 2,
    val updatedAtEpochMs: Long,
    val devicePlatform: String,
    val profileMeta: ProfileMetaState
)

/** Yearly drink log shard stored at `appDataFolder/entries_YYYY_v2.json` with unbounded per-year tombstones. */
@Serializable
data class DriveYearShardEnvelope(
    val schemaVersion: Int = 2,
    val yearKey: String,
    val updatedAtEpochMs: Long,
    val devicePlatform: String,
    val shard: YearEntriesShard
)

@Serializable
data class DriveProfileMergeResult(
    val mergedUpdatedAtEpochMs: Long,
    val appliedRemoteProfile: Boolean
)

@Serializable
data class DriveShardMergeResult(
    val yearKey: String,
    val mergedUpdatedAtEpochMs: Long,
    val entryCount: Int,
    val tombstoneCount: Int
)

object DriveSyncEngine {
    const val PROFILE_FILE_NAME = "profile_v2.json"
    const val SHARD_PREFIX = "entries_"
    const val SHARD_SUFFIX = "_v2.json"
    const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun shardFileName(yearKey: String): String = "${SHARD_PREFIX}${yearKey}${SHARD_SUFFIX}"

    fun parseShardYearKey(fileName: String): String? {
        if (!fileName.startsWith(SHARD_PREFIX) || !fileName.endsWith(SHARD_SUFFIX)) return null
        val key = fileName.removePrefix(SHARD_PREFIX).removeSuffix(SHARD_SUFFIX)
        return if (key.length == 4 && key.all { it.isDigit() }) key else null
    }

    fun encodeProfileEnvelope(
        store: NeerMinderStore,
        updatedAtEpochMs: Long,
        devicePlatform: String
    ): String {
        val env = DriveProfileEnvelope(
            schemaVersion = 2,
            updatedAtEpochMs = updatedAtEpochMs,
            devicePlatform = devicePlatform,
            profileMeta = store.exportProfileMetaState()
        )
        return json.encodeToString(env)
    }

    fun applyRemoteProfileEnvelope(
        store: NeerMinderStore,
        remoteRawJson: String,
        localUpdatedAtEpochMs: Long
    ): DriveProfileMergeResult? {
        val remote = runCatching { json.decodeFromString<DriveProfileEnvelope>(remoteRawJson) }.getOrNull()
            ?: return null
        val remoteIsNewer = remote.updatedAtEpochMs > localUpdatedAtEpochMs
        val applied = store.mergeRemoteProfileMeta(remote.profileMeta, preferRemote = remoteIsNewer)
        return DriveProfileMergeResult(
            mergedUpdatedAtEpochMs = maxOf(localUpdatedAtEpochMs, remote.updatedAtEpochMs),
            appliedRemoteProfile = applied
        )
    }

    fun encodeYearShardEnvelope(
        store: NeerMinderStore,
        yearKey: String,
        updatedAtEpochMs: Long,
        devicePlatform: String
    ): String {
        val shard = store.exportYearShard(yearKey = yearKey, updatedAtEpochMs = updatedAtEpochMs)
        val env = DriveYearShardEnvelope(
            schemaVersion = 2,
            yearKey = yearKey,
            updatedAtEpochMs = shard.updatedAtEpochMs,
            devicePlatform = devicePlatform,
            shard = shard
        )
        return json.encodeToString(env)
    }

    fun applyRemoteYearShardEnvelope(
        store: NeerMinderStore,
        remoteRawJson: String
    ): DriveShardMergeResult? {
        val remote = runCatching { json.decodeFromString<DriveYearShardEnvelope>(remoteRawJson) }.getOrNull()
            ?: return null
        val merged = store.mergeRemoteYearShard(remote.shard)
        return DriveShardMergeResult(
            yearKey = merged.yearKey,
            mergedUpdatedAtEpochMs = merged.updatedAtEpochMs,
            entryCount = merged.entries.size,
            tombstoneCount = merged.deletedEntryIds.size
        )
    }
}

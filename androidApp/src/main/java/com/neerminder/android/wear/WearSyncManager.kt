package com.neerminder.android.wear

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.neerminder.shared.store.NeerMinderStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WearWatchPrefs(
    val watchLayout: String = "ring",           // "ring" | "drop" | "buttons"
    val waterFillMode: String = "by_type",      // "one_color" | "by_type" | "by_time"
    val cupStyle: String = "gradient",          // "gradient" | "flat" | "dark_white" | "dark_color"
    val showCupIcons: Boolean = true,
    val showCupNames: Boolean = true,
    val confirmAnimation: Boolean = true,
    val showHistoryPage: Boolean = true,
    val showStreaksPage: Boolean = true
) {
    companion object {
        private const val PREFS_NAME = "neerminder_wear_watch_prefs"
        private const val KEY_JSON = "prefs_json"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun load(context: Context): WearWatchPrefs {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_JSON, null) ?: return WearWatchPrefs()
            return runCatching { json.decodeFromString<WearWatchPrefs>(raw) }.getOrDefault(WearWatchPrefs())
        }

        fun save(context: Context, prefs: WearWatchPrefs) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, json.encodeToString(prefs))
                .apply()
        }

        fun encode(prefs: WearWatchPrefs): String = json.encodeToString(prefs)

        fun prefsInstance(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}

/**
 * Bidirectional Android Phone <-> Wear OS sync over Google Play Services Wearable Data Layer.
 * Uses the same compact 14-day rolling window payload (`exportWatchWindowState(14)`) as Apple Watch.
 */
object WearSyncManager {
    const val PATH_PHONE_STATE = "/neerminder/phone_state"
    const val PATH_WATCH_STATE = "/neerminder/watch_state"
    const val PATH_REQUEST_SYNC = "/neerminder/request_sync"

    const val KEY_WINDOW_JSON = "window_json"
    const val KEY_WATCH_PREFS_JSON = "watch_prefs_json"
    const val KEY_UPDATED_AT = "updated_at"

    /** Pushes the rolling 14-day hydration window + Wear OS layout/style preferences to paired watches. */
    fun pushStateToWatch(context: Context, store: NeerMinderStore) {
        runCatching {
            val windowJson = store.exportWatchWindowState(14)
            val watchPrefsJson = WearWatchPrefs.encode(WearWatchPrefs.load(context))
            val req = PutDataMapRequest.create(PATH_PHONE_STATE).apply {
                dataMap.putString(KEY_WINDOW_JSON, windowJson)
                dataMap.putString(KEY_WATCH_PREFS_JSON, watchPrefsJson)
                dataMap.putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context.applicationContext).putDataItem(req)
        }
    }

    /** Pulls any cached `/neerminder/watch_state` DataItem from connected Wear OS watches on app launch. */
    fun pullWatchStateIfPresent(
        context: Context,
        store: NeerMinderStore,
        onMerged: () -> Unit = {}
    ) {
        runCatching {
            val uri = Uri.Builder()
                .scheme("wear")
                .authority("*")
                .path(PATH_WATCH_STATE)
                .build()
            Wearable.getDataClient(context.applicationContext)
                .getDataItems(uri)
                .addOnSuccessListener { buffer ->
                    var mergedAny = false
                    try {
                        for (item in buffer) {
                            val dataMap = DataMapItem.fromDataItem(item).dataMap
                            val remoteJson = dataMap.getString(KEY_WINDOW_JSON)
                            if (!remoteJson.isNullOrBlank()) {
                                if (store.mergeRemoteState(remoteJson, preferRemoteSettings = false)) {
                                    mergedAny = true
                                }
                            }
                        }
                    } finally {
                        buffer.release()
                    }
                    if (mergedAny) onMerged()
                }
        }
    }

    /** Queries connected Wear OS watch display names for the Wear OS Settings status card. */
    fun queryConnectedWatches(context: Context, onResult: (List<String>) -> Unit) {
        runCatching {
            Wearable.getNodeClient(context.applicationContext)
                .connectedNodes
                .addOnSuccessListener { nodes ->
                    onResult(nodes.map { it.displayName.ifBlank { "Wear OS Watch" } })
                }
                .addOnFailureListener { onResult(emptyList()) }
        }.onFailure { onResult(emptyList()) }
    }
}

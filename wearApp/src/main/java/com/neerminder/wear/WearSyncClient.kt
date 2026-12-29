package com.neerminder.wear

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.neerminder.shared.store.NeerMinderStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WearLocalPrefs(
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
        private const val PREFS_NAME = "neerminder_wear_local_prefs"
        private const val KEY_JSON = "prefs_json"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun load(context: Context): WearLocalPrefs {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_JSON, null) ?: return WearLocalPrefs()
            return runCatching { json.decodeFromString<WearLocalPrefs>(raw) }.getOrDefault(WearLocalPrefs())
        }

        fun saveRawJson(context: Context, rawJson: String) {
            val parsed = runCatching { json.decodeFromString<WearLocalPrefs>(rawJson) }.getOrNull() ?: return
            save(context, parsed)
        }

        fun save(context: Context, prefs: WearLocalPrefs) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JSON, json.encodeToString(prefs))
                .apply()
        }

        fun prefsInstance(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}

/**
 * Wear OS side of the bidirectional Wearable Data Layer sync + live Complication/Tile updater.
 */
object WearSyncClient {
    const val PATH_PHONE_STATE = "/neerminder/phone_state"
    const val PATH_WATCH_STATE = "/neerminder/watch_state"
    const val PATH_REQUEST_SYNC = "/neerminder/request_sync"

    const val KEY_WINDOW_JSON = "window_json"
    const val KEY_WATCH_PREFS_JSON = "watch_prefs_json"
    const val KEY_UPDATED_AT = "updated_at"

    /** Pushes the watch's rolling 14-day hydration logs to the paired Android phone immediately. */
    fun pushWatchLogsToPhone(context: Context, store: NeerMinderStore) {
        runCatching {
            val req = PutDataMapRequest.create(PATH_WATCH_STATE).apply {
                dataMap.putString(KEY_WINDOW_JSON, store.exportWatchWindowState(14))
                dataMap.putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context.applicationContext).putDataItem(req)
        }
    }

    /** Pulls any cached phone state DataItem AND asks connected phone nodes for a fresh sync. */
    fun requestSyncFromPhone(context: Context, store: NeerMinderStore) {
        val appCtx = context.applicationContext
        // 1. Read any already-replicated DataItem from the phone immediately
        runCatching {
            val uri = Uri.Builder()
                .scheme("wear")
                .authority("*")
                .path(PATH_PHONE_STATE)
                .build()
            Wearable.getDataClient(appCtx).getDataItems(uri).addOnSuccessListener { buffer ->
                var merged = false
                try {
                    for (item in buffer) {
                        val map = DataMapItem.fromDataItem(item).dataMap
                        map.getString(KEY_WATCH_PREFS_JSON)?.let { WearLocalPrefs.saveRawJson(appCtx, it) }
                        val remoteJson = map.getString(KEY_WINDOW_JSON)
                        if (!remoteJson.isNullOrBlank()) {
                            if (store.mergeRemoteState(remoteJson, preferRemoteSettings = true)) {
                                merged = true
                            }
                        }
                    }
                } finally {
                    buffer.release()
                }
                if (merged) refreshAllWearSurfaces(appCtx)
            }
        }

        // 2. Ask connected phone node(s) to push a fresh snapshot
        runCatching {
            Wearable.getNodeClient(appCtx).connectedNodes.addOnSuccessListener { nodes ->
                val msgClient = Wearable.getMessageClient(appCtx)
                nodes.forEach { node ->
                    msgClient.sendMessage(node.id, PATH_REQUEST_SYNC, ByteArray(0))
                }
            }
        }
    }

    /** Refreshes all 4 Watch Face Complications and the Hydration Tile simultaneously. */
    fun refreshAllWearSurfaces(context: Context) {
        val appCtx = context.applicationContext
        val services = listOf(
            HydrationComplicationService::class.java,
            IntakeComplicationService::class.java,
            RemainingComplicationService::class.java,
            StreakComplicationService::class.java
        )
        services.forEach { cls ->
            runCatching {
                ComplicationDataSourceUpdateRequester.create(
                    appCtx,
                    ComponentName(appCtx, cls)
                ).requestUpdateAll()
            }
        }
        runCatching {
            TileService.getUpdater(appCtx).requestUpdate(HydrationTileService::class.java)
        }
    }
}

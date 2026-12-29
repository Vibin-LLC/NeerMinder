package com.neerminder.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Background Wearable Data Layer listener on the Wear OS watch:
 * - Receives live phone state (goal, units, accent color, cups, drinks, 14-day logs) & Watch settings
 * - Updates local Wear store, Watch preferences, all 4 Complications, and the Hydration Tile immediately
 */
class WatchWearListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val store = WearStoreHolder.get(applicationContext)
        var changed = false

        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == WearSyncClient.PATH_PHONE_STATE
            ) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                dataMap.getString(WearSyncClient.KEY_WATCH_PREFS_JSON)?.let { prefsJson ->
                    WearLocalPrefs.saveRawJson(applicationContext, prefsJson)
                    changed = true
                }
                val remoteJson = dataMap.getString(WearSyncClient.KEY_WINDOW_JSON)
                if (!remoteJson.isNullOrBlank()) {
                    if (store.mergeRemoteState(remoteJson, preferRemoteSettings = true)) {
                        changed = true
                    }
                }
            }
        }

        if (changed) {
            WearSyncClient.refreshAllWearSurfaces(applicationContext)
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearSyncClient.PATH_REQUEST_SYNC) {
            val store = WearStoreHolder.get(applicationContext)
            WearSyncClient.pushWatchLogsToPhone(applicationContext, store)
        }
    }
}

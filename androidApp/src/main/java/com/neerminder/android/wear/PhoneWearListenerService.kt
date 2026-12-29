package com.neerminder.android.wear

import androidx.glance.appwidget.updateAll
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.neerminder.android.data.AndroidStoreHolder
import com.neerminder.android.services.HealthConnectManager
import com.neerminder.android.services.ReminderNotificationChannels
import com.neerminder.android.widget.NeerMinderCompactWidget
import com.neerminder.android.widget.NeerMinderGlanceWidget
import com.neerminder.android.widget.NeerMinderQuickCupsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Background Wearable Data Layer listener on the Android phone:
 * - Merges drinks logged on the Wear OS watch into the phone store, widgets, and Health Connect
 * - Responds to watch sync requests with the latest 14-day window + watch settings
 */
class PhoneWearListenerService : WearableListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val store = AndroidStoreHolder.get(applicationContext)
        val beforeIds = store.currentSnapshot().todayEntries.map { it.id }.toSet()
        var mergedAny = false

        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == WearSyncManager.PATH_WATCH_STATE
            ) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val remoteJson = dataMap.getString(WearSyncManager.KEY_WINDOW_JSON)
                if (!remoteJson.isNullOrBlank()) {
                    if (store.mergeRemoteState(remoteJson, preferRemoteSettings = false)) {
                        mergedAny = true
                    }
                }
            }
        }

        if (mergedAny) {
            val snap = store.currentSnapshot()
            val newlyAdded = snap.todayEntries.filter { it.id !in beforeIds }
            serviceScope.launch {
                if (snap.profile.healthSyncEnabled && newlyAdded.isNotEmpty()) {
                    val hc = HealthConnectManager(applicationContext)
                    newlyAdded.forEach { entry -> hc.writeHydrationEntry(entry) }
                }
                runCatching { NeerMinderGlanceWidget().updateAll(applicationContext) }
                runCatching { NeerMinderCompactWidget().updateAll(applicationContext) }
                runCatching { NeerMinderQuickCupsWidget().updateAll(applicationContext) }
                ReminderNotificationChannels.scheduleSmartReminders(applicationContext)
                // Echo merged state back so watch stays consistent if phone also had newer logs
                WearSyncManager.pushStateToWatch(applicationContext, store)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearSyncManager.PATH_REQUEST_SYNC) {
            val store = AndroidStoreHolder.get(applicationContext)
            WearSyncManager.pushStateToWatch(applicationContext, store)
        }
    }
}

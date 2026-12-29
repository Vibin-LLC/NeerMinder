package com.neerminder.android.services

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.glance.appwidget.updateAll
import com.neerminder.android.data.AndroidStoreHolder
import com.neerminder.android.widget.NeerMinderGlanceWidget
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.LogSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile — 1-tap +8oz water logging right from the notification shade!
 */
class NeerMinderQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val store = AndroidStoreHolder.get(this)
        store.logDrink(volumeMl = 236.59, drinkTypeId = "water", note = "Quick Settings Tile", source = LogSource.SHORTCUT)
        refreshTile()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { NeerMinderGlanceWidget().updateAll(applicationContext) }
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val store = AndroidStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val intake = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, snap.profile.unitSystem)
        tile.label = "Log Water (+8oz)"
        tile.subtitle = "$intake • ${s.progressPercent}%"
        tile.state = if (s.goalMet) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}

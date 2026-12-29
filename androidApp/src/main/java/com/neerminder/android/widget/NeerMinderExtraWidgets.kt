package com.neerminder.android.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.neerminder.android.data.AndroidStoreHolder
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.LogSource

private val DrinkVolumeKey = ActionParameters.Key<Double>("drink_volume_ml")
private val DrinkIdKey = ActionParameters.Key<String>("drink_type_id")

class QuickCupWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val vol = parameters[DrinkVolumeKey] ?: 236.59
        val drinkId = parameters[DrinkIdKey] ?: "water"
        val store = AndroidStoreHolder.get(context)
        store.logDrink(volumeMl = vol, drinkTypeId = drinkId, note = "Widget quick add", source = LogSource.WIDGET)
        runCatching { NeerMinderGlanceWidget().updateAll(context) }
        runCatching { NeerMinderCompactWidget().updateAll(context) }
        runCatching { NeerMinderQuickCupsWidget().updateAll(context) }
    }
}

/**
 * Compact 2x1 Lock-Screen & Home-Screen Gauge Widget showing progress %, remaining, and 1-tap +8oz.
 */
class NeerMinderCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = AndroidStoreHolder.get(context)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem
        val remaining = HydrationCalculator.formatVolume(s.remainingMl, units)

        provideContent {
            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFFF3F8FF)))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "💧 ${s.progressPercent}%",
                        style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, color = ColorProvider(Color(0xFF0F172A)))
                    )
                    Text(
                        text = "$remaining left • ${snap.handbook.currentStreakDays}d streak",
                        style = TextStyle(fontSize = 11.sp, color = ColorProvider(Color(0xFF475569)))
                    )
                }
                Button(
                    text = "+8oz",
                    onClick = actionRunCallback<QuickCupWidgetAction>(
                        actionParametersOf(DrinkVolumeKey to 236.59, DrinkIdKey to "water")
                    )
                )
            }
        }
    }
}

class NeerMinderCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NeerMinderCompactWidget()
}

/**
 * Multi-Cup Quick Add Widget (Glass, Bottle, Coffee, Tumbler in 1 tap).
 */
class NeerMinderQuickCupsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = AndroidStoreHolder.get(context)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(Color(0xFFF3F8FF)))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💧 Quick Log • ${s.progressPercent}%",
                    style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ColorProvider(Color(0xFF1D4ED8)))
                )
                Spacer(GlanceModifier.height(8.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Button(
                        text = "Glass 8oz",
                        onClick = actionRunCallback<QuickCupWidgetAction>(
                            actionParametersOf(DrinkVolumeKey to 236.59, DrinkIdKey to "water")
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Button(
                        text = "Bottle 17oz",
                        onClick = actionRunCallback<QuickCupWidgetAction>(
                            actionParametersOf(DrinkVolumeKey to 500.0, DrinkIdKey to "water")
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Button(
                        text = "Coffee 12oz",
                        onClick = actionRunCallback<QuickCupWidgetAction>(
                            actionParametersOf(DrinkVolumeKey to 354.88, DrinkIdKey to "coffee")
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Button(
                        text = "Coco 11oz",
                        onClick = actionRunCallback<QuickCupWidgetAction>(
                            actionParametersOf(DrinkVolumeKey to 330.0, DrinkIdKey to "coconut_water")
                        ),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
        }
    }
}

class NeerMinderQuickCupsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NeerMinderQuickCupsWidget()
}

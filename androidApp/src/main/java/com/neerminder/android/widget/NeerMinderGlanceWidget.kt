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

private val VolumeMlKey = ActionParameters.Key<Double>("volume_ml")

class QuickAddWaterWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val vol = parameters[VolumeMlKey] ?: 236.59
        val store = AndroidStoreHolder.get(context)
        store.logDrink(volumeMl = vol, drinkTypeId = "water", note = "Widget quick add", source = LogSource.WIDGET)
        NeerMinderGlanceWidget().updateAll(context)
    }
}

/**
 * Interactive Jetpack Glance Home Screen & Lock Screen Widget for NeerMinder.
 */
class NeerMinderGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = AndroidStoreHolder.get(context)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem
        val intake = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units)
        val remaining = HydrationCalculator.formatVolume(s.remainingMl, units)
        val goal = HydrationCalculator.formatVolume(s.goalMl, units)

        provideContent {
            WidgetBody(
                percent = s.progressPercent,
                intake = intake,
                remaining = remaining,
                goal = goal
            )
        }
    }

    @Composable
    private fun WidgetBody(percent: Int, intake: String, remaining: String, goal: String) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFFF3F8FF)))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Horizontal.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "💧 NeerMinder",
                    style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ColorProvider(Color(0xFF1D4ED8)))
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = "$percent%",
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, color = ColorProvider(Color(0xFF0F172A)))
            )
            Text(
                text = "$intake / $goal • $remaining left",
                style = TextStyle(fontSize = 12.sp, color = ColorProvider(Color(0xFF475569)))
            )
            Spacer(GlanceModifier.height(10.dp))
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Button(
                    text = "+8 oz",
                    onClick = actionRunCallback<QuickAddWaterWidgetAction>(
                        actionParametersOf(VolumeMlKey to 236.59)
                    )
                )
                Spacer(GlanceModifier.width(8.dp))
                Button(
                    text = "+500 ml",
                    onClick = actionRunCallback<QuickAddWaterWidgetAction>(
                        actionParametersOf(VolumeMlKey to 500.0)
                    )
                )
            }
        }
    }
}

class NeerMinderWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NeerMinderGlanceWidget()
}

package com.neerminder.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.neerminder.shared.engine.HydrationCalculator

/**
 * Primary Wear OS Watch Face Complication with a clean minimal ring + centered droplet.
 */
class HydrationComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return buildData(type, 68, "44oz", "21oz", null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val store = WearStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem

        val tapAction = PendingIntent.getActivity(
            this,
            0,
            Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return buildData(
            type = request.complicationType,
            percent = s.progressPercent.coerceIn(0, 100),
            intake = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units),
            remaining = HydrationCalculator.formatVolume(s.remainingMl, units),
            tapAction = tapAction
        )
    }

    private fun dropImage(): MonochromaticImage =
        MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_water_drop)).build()

    private fun buildData(
        type: ComplicationType,
        percent: Int,
        intake: String,
        remaining: String,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val desc = PlainComplicationText.Builder("NeerMinder hydration $percent percent").build()
        return when (type) {
            // Clean full progress ring + crisp centered water droplet (no cluttered text!)
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = percent.toFloat(),
                min = 0f,
                max = 100f,
                contentDescription = desc
            )
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$percent%").build(),
                contentDescription = desc
            )
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$percent% • $intake").build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("Remaining: $remaining").build())
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }
}

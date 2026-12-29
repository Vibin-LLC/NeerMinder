package com.neerminder.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.neerminder.shared.engine.HydrationCalculator

/**
 * Wear OS Watch Face Complication: Intake Volume Gauge (ranged arc + intake number + droplet).
 */
class IntakeComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return buildData(type, 70f, "44.9", "44.9oz", null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val store = WearStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem

        val tapAction = PendingIntent.getActivity(
            this,
            3,
            Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return buildData(
            type = request.complicationType,
            percent = s.progressPercent.coerceIn(0, 100).toFloat(),
            intakeNumberOnly = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units, includeUnit = false),
            intakeWithUnit = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units),
            tapAction = tapAction
        )
    }

    private fun dropImage(): MonochromaticImage =
        MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_water_drop)).build()

    private fun buildData(
        type: ComplicationType,
        percent: Float,
        intakeNumberOnly: String,
        intakeWithUnit: String,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val desc = PlainComplicationText.Builder("NeerMinder intake $intakeWithUnit").build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = percent,
                min = 0f,
                max = 100f,
                contentDescription = desc
            )
                .setText(PlainComplicationText.Builder(intakeNumberOnly).build())
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(intakeWithUnit).build(),
                contentDescription = desc
            )
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }
}

/**
 * Wear OS Watch Face Complication: Remaining Water Volume (RANGED_VALUE, SHORT_TEXT, LONG_TEXT).
 */
class RemainingComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return buildData(type, 64f, "23oz", "42oz", null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val store = WearStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem

        val tapAction = PendingIntent.getActivity(
            this,
            1,
            Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return buildData(
            type = request.complicationType,
            percent = s.progressPercent.coerceIn(0, 100).toFloat(),
            remaining = HydrationCalculator.formatVolume(s.remainingMl, units),
            intake = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units),
            tapAction = tapAction
        )
    }

    private fun dropImage(): MonochromaticImage =
        MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_water_drop)).build()

    private fun buildData(
        type: ComplicationType,
        percent: Float,
        remaining: String,
        intake: String,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val desc = PlainComplicationText.Builder("NeerMinder remaining $remaining").build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = percent,
                min = 0f,
                max = 100f,
                contentDescription = desc
            )
                .setText(PlainComplicationText.Builder(remaining).build())
                .setTitle(PlainComplicationText.Builder("Left").build())
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(remaining).build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("Left").build())
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$remaining left to drink").build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("$intake today").build())
                .setMonochromaticImage(dropImage())
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }
}

/**
 * Wear OS Watch Face Complication: Hydration Streak & Drinks Count (SHORT_TEXT, LONG_TEXT).
 */
class StreakComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return buildData(type, 5, 68, 4, null)
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val store = WearStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val tapAction = PendingIntent.getActivity(
            this,
            2,
            Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return buildData(
            type = request.complicationType,
            streakDays = snap.handbook.currentStreakDays,
            percent = snap.todaySummary.progressPercent,
            drinksCount = snap.todaySummary.entryCount,
            tapAction = tapAction
        )
    }

    private fun buildData(
        type: ComplicationType,
        streakDays: Int,
        percent: Int,
        drinksCount: Int,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val desc = PlainComplicationText.Builder("NeerMinder streak $streakDays days").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("${streakDays}d").build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("Streak").build())
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("${streakDays}d streak • $percent%").build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("$drinksCount drinks today").build())
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }
}

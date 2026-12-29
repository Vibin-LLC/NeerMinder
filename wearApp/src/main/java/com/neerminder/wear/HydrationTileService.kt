package com.neerminder.wear

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.AccentPalette

/**
 * Wear OS Hydration Tile with synced accent progress ring, percentage, intake, remaining, and 1-tap open.
 */
class HydrationTileService : TileService() {

    private fun accentArgb(palette: AccentPalette): Int = when (palette) {
        AccentPalette.OCEAN -> 0xFF2B8CEE.toInt()
        AccentPalette.LAGOON -> 0xFF06B6D4.toInt()
        AccentPalette.PINK -> 0xFFEC4899.toInt()
        AccentPalette.CORAL -> 0xFFF46B5C.toInt()
        AccentPalette.INDIGO -> 0xFF6366F1.toInt()
        AccentPalette.EMERALD -> 0xFF10B981.toInt()
        AccentPalette.SUNSET -> 0xFFF59E0B.toInt()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val store = WearStoreHolder.get(this)
        store.reloadFromPersistence()
        val snap = store.currentSnapshot()
        val s = snap.todaySummary
        val units = snap.profile.unitSystem
        val accent = accentArgb(snap.profile.accentPalette)
        val intake = HydrationCalculator.formatVolume(s.totalEffectiveHydrationMl, units)
        val remaining = HydrationCalculator.formatVolume(s.remainingMl, units)
        val sweepDegrees = (s.progressRatio.toFloat().coerceIn(0.02f, 1f) * 360f)

        val openAppAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(WearMainActivity::class.java.name)
                    .build()
            )
            .build()

        // Outer circular progress track + filled accent arc
        val trackArc = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(DimensionBuilders.degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(DimensionBuilders.degrees(360f))
                    .setThickness(DimensionBuilders.dp(8f))
                    .setColor(argb(0x33FFFFFF))
                    .build()
            )
            .build()

        val progressArc = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(DimensionBuilders.degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(DimensionBuilders.degrees(sweepDegrees))
                    .setThickness(DimensionBuilders.dp(8f))
                    .setColor(argb(accent))
                    .build()
            )
            .build()

        val centerContent = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("NeerMinder")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(DimensionBuilders.sp(12f))
                            .setColor(argb(accent))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("${s.progressPercent}%")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(DimensionBuilders.sp(38f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(0xFFFFFFFF.toInt()))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(if (s.goalMet) "$intake • Goal Met!" else "$intake • $remaining left")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(DimensionBuilders.sp(12f))
                            .setColor(argb(0xCCFFFFFF.toInt()))
                            .build()
                    )
                    .build()
            )
            .build()

        val layout = LayoutElementBuilders.Box.Builder()
            .setWidth(DimensionBuilders.expand())
            .setHeight(DimensionBuilders.expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId("open_neerminder")
                            .setOnClick(openAppAction)
                            .build()
                    )
                    .build()
            )
            .addContent(trackArc)
            .addContent(progressArc)
            .addContent(centerContent)
            .build()

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(layout).build())
                    .build()
            )
            .build()

        return Futures.immediateFuture(
            TileBuilders.Tile.Builder()
                .setResourcesVersion("2")
                .setFreshnessIntervalMillis(15 * 60 * 1000L)
                .setTileTimeline(timeline)
                .build()
        )
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder().setVersion("2").build()
        )
    }
}

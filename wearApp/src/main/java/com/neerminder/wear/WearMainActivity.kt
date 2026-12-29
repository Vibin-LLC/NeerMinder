package com.neerminder.wear

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.neerminder.shared.analytics.HistoryRange
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.store.NeerMinderSnapshot
import com.neerminder.shared.store.NeerMinderStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearHydrationApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val store = WearStoreHolder.get(this)
        WearSyncClient.requestSyncFromPhone(this, store)
    }
}

private fun wearAccentFor(palette: AccentPalette): Color = when (palette) {
    AccentPalette.OCEAN -> Color(0xFF2B8CEE)
    AccentPalette.LAGOON -> Color(0xFF06B6D4)
    AccentPalette.PINK -> Color(0xFFEC4899)
    AccentPalette.CORAL -> Color(0xFFF46B5C)
    AccentPalette.INDIGO -> Color(0xFF6366F1)
    AccentPalette.EMERALD -> Color(0xFF10B981)
    AccentPalette.SUNSET -> Color(0xFFF59E0B)
}

private fun wearDrinkIconFor(iconKey: String): ImageVector = when (iconKey) {
    "water_drop", "drop" -> Icons.Rounded.WaterDrop
    "coffee_beans", "coffee", "hot_cocoa_mug", "mug" -> Icons.Rounded.Coffee
    "tea_cup", "tea", "herbal_mug", "leaf" -> Icons.Rounded.EmojiFoodBeverage
    "energy_bolt", "bolt" -> Icons.Rounded.Bolt
    "beer_stein", "beer" -> Icons.Rounded.SportsBar
    "wine_glass", "wine", "cocktail_glass", "cocktail" -> Icons.Rounded.WineBar
    "sparkling_bottle", "sparkles" -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.LocalDrink
}

@Composable
private fun rememberWearLocalPrefs(): State<WearLocalPrefs> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(WearLocalPrefs.load(context)) }
    DisposableEffect(context) {
        val sp = WearLocalPrefs.prefsInstance(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            state.value = WearLocalPrefs.load(context)
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

@Composable
private fun WearHydrationApp() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val store = remember { WearStoreHolder.get(context) }
    val snapshot by store.snapshot.collectAsState()
    val prefs by rememberWearLocalPrefs()

    val profile = snapshot.profile
    val summary = snapshot.todaySummary
    val accent = wearAccentFor(profile.accentPalette)

    var showDrinkEntry by remember { mutableStateOf(false) }
    var confirmBadge by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        WearSyncClient.requestSyncFromPhone(context, store)
    }

    fun compactVol(ml: Double): String = HydrationCalculator.formatVolume(
        ml,
        profile.unitSystem,
        twoDecimals = profile.showTwoDecimals
    ).replace(" oz", "oz").replace(" ml", "ml")

    fun flashConfirmation(label: String) {
        if (!prefs.confirmAnimation) return
        scope.launch {
            confirmBadge = label
            delay(1050L)
            confirmBadge = null
        }
    }

    fun onAfterWatchMutation(label: String? = null) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        WearSyncClient.pushWatchLogsToPhone(context, store)
        WearSyncClient.refreshAllWearSurfaces(context)
        if (label != null) flashConfirmation(label)
    }

    fun handleCupTap(cup: CupPreset) {
        val entry = store.logCup(cup.id, source = LogSource.WATCH)
        if (entry != null) {
            onAfterWatchMutation("+${compactVol(entry.volumeMl)}")
        }
    }

    val pages = remember(prefs.showHistoryPage, prefs.showStreaksPage) {
        buildList {
            add("dashboard")
            if (prefs.showHistoryPage) add("history")
            if (prefs.showStreaksPage) add("streaks")
            add("logs")
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    val activeFillColor = remember(prefs.waterFillMode, summary.segments, accent) {
        if (prefs.waterFillMode == "by_type") {
            summary.segments.lastOrNull()?.let { Color(it.colorHex) } ?: accent
        } else {
            accent
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.30f), Color(0xFF040914))
                )
            )
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { idx ->
            when (pages[idx]) {
                "dashboard" -> when (prefs.watchLayout) {
                    "drop" -> WearDropDashboard(
                        snapshot = snapshot,
                        prefs = prefs,
                        accent = accent,
                        fillColor = activeFillColor,
                        compactVol = ::compactVol,
                        onOpenDrinkEntry = { showDrinkEntry = true },
                        onCycleLayout = {
                            val next = when (prefs.watchLayout) {
                                "ring" -> "drop"
                                "drop" -> "buttons"
                                else -> "ring"
                            }
                            WearLocalPrefs.save(context, prefs.copy(watchLayout = next))
                        },
                        onCupTap = ::handleCupTap
                    )

                    "buttons" -> WearButtonsDashboard(
                        snapshot = snapshot,
                        prefs = prefs,
                        accent = accent,
                        compactVol = ::compactVol,
                        onOpenDrinkEntry = { showDrinkEntry = true },
                        onCupTap = ::handleCupTap
                    )

                    else -> WearRingDashboard(
                        snapshot = snapshot,
                        accent = accent,
                        fillColor = activeFillColor,
                        compactVol = ::compactVol,
                        onOpenDrinkEntry = { showDrinkEntry = true },
                        onSyncNow = {
                            WearSyncClient.requestSyncFromPhone(context, store)
                            flashConfirmation("Synced")
                        },
                        onCupTap = ::handleCupTap
                    )
                }

                "history" -> WearHistoryPage(
                    store = store,
                    snapshot = snapshot,
                    accent = accent,
                    compactVol = ::compactVol
                )

                "streaks" -> WearStreaksPage(
                    store = store,
                    snapshot = snapshot,
                    accent = accent
                )

                else -> WearTodaysLogsPage(
                    snapshot = snapshot,
                    accent = accent,
                    compactVol = ::compactVol,
                    onDelete = { id ->
                        if (store.deleteEntry(id)) onAfterWatchMutation("Removed")
                    }
                )
            }
        }

        // Subtle horizontal page indicator dots at bottom edge
        if (pages.size > 1 && !showDrinkEntry) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
            ) {
                pages.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .size(if (pagerState.currentPage == i) 6.dp else 4.dp)
                            .clip(CircleShape)
                            .background(
                                if (pagerState.currentPage == i) Color.White
                                else Color.White.copy(alpha = 0.35f)
                            )
                    )
                }
            }
        }

        // Custom Drink Entry Sheet (tap water drop, ring, or Other — swipe number OR tap -/+)
        AnimatedVisibility(
            visible = showDrinkEntry,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.fillMaxSize()
        ) {
            WearCustomDrinkEntryOverlay(
                snapshot = snapshot,
                accent = accent,
                compactVol = ::compactVol,
                onDismiss = { showDrinkEntry = false },
                onLog = { volumeMl, drinkId ->
                    val entry = store.logDrink(volumeMl, drinkId, source = LogSource.WATCH)
                    showDrinkEntry = false
                    onAfterWatchMutation("+${compactVol(entry.volumeMl)}")
                }
            )
        }

        // Confirmation Checkmark Flash
        AnimatedVisibility(
            visible = confirmBadge != null,
            enter = fadeIn() + scaleIn(initialScale = 0.78f),
            exit = fadeOut() + scaleOut(targetScale = 0.78f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(accent.copy(alpha = 0.94f))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                Text(confirmBadge.orEmpty(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
}

// ============================================================================
// LAYOUT 1: RING DASHBOARD (Tight round-screen layout, tap drop or ring to log)
// ============================================================================

@Composable
private fun WearRingDashboard(
    snapshot: NeerMinderSnapshot,
    accent: Color,
    fillColor: Color,
    compactVol: (Double) -> String,
    onOpenDrinkEntry: () -> Unit,
    onSyncNow: () -> Unit,
    onCupTap: (CupPreset) -> Unit
) {
    val summary = snapshot.todaySummary
    val primaryCup = snapshot.cups.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        // Top-left water drop -> Drink Entry UI
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 12.dp, start = 14.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.45f))
                .clickable(onClick = onOpenDrinkEntry),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.WaterDrop, contentDescription = "Add drink", tint = Color.White, modifier = Modifier.size(15.dp))
        }

        // Top-right quick sync button
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 14.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onSyncNow),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Sync, contentDescription = "Sync", tint = Color.White, modifier = Modifier.size(14.dp))
        }

        // Center Gauge Ring (tap to open Drink Entry!)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(124.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenDrinkEntry),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val st = 11.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.15f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = st, cap = StrokeCap.Round)
                )
                drawArc(
                    color = fillColor,
                    startAngle = -90f,
                    sweepAngle = 360f * summary.progressRatio.toFloat().coerceIn(0.02f, 1f),
                    useCenter = false,
                    style = Stroke(width = st, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${summary.progressPercent}%", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(compactVol(summary.totalEffectiveHydrationMl), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.88f))
                Text(
                    if (summary.goalMet) "Goal!" else "-${compactVol(summary.remainingMl)}",
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }

        // Bottom 1-tap primary quick-cup pill
        if (primaryCup != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { onCupTap(primaryCup) }
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    "+${compactVol(primaryCup.volumeMl)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

// ============================================================================
// LAYOUT 2: DROP / VESSEL + QUICK CUPS (Matches Apple Watch Character Layout)
// ============================================================================

@Composable
private fun WearDropDashboard(
    snapshot: NeerMinderSnapshot,
    prefs: WearLocalPrefs,
    accent: Color,
    fillColor: Color,
    compactVol: (Double) -> String,
    onOpenDrinkEntry: () -> Unit,
    onCycleLayout: () -> Unit,
    onCupTap: (CupPreset) -> Unit
) {
    val summary = snapshot.todaySummary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp, bottom = 14.dp, start = 12.dp, end = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.45f))
                    .clickable(onClick = onOpenDrinkEntry),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.WaterDrop, contentDescription = "Log drink", tint = Color.White, modifier = Modifier.size(13.dp))
            }
            Text(
                "${summary.progressPercent}% • ${compactVol(summary.totalEffectiveHydrationMl)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onCycleLayout),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.GridView, contentDescription = "Switch layout", tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Tappable liquid-filled droplet vessel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClick = onOpenDrinkEntry),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    val w = size.width
                    val h = size.height
                    val dropPath = Path().apply {
                        moveTo(w * 0.50f, h * 0.05f)
                        cubicTo(w * 0.68f, h * 0.28f, w * 0.94f, h * 0.48f, w * 0.90f, h * 0.68f)
                        cubicTo(w * 0.87f, h * 0.88f, w * 0.70f, h * 0.96f, w * 0.50f, h * 0.96f)
                        cubicTo(w * 0.30f, h * 0.96f, w * 0.13f, h * 0.88f, w * 0.10f, h * 0.68f)
                        cubicTo(w * 0.06f, h * 0.48f, w * 0.32f, h * 0.28f, w * 0.50f, h * 0.05f)
                        close()
                    }
                    drawPath(dropPath, Color.White.copy(alpha = 0.09f))
                    val ratio = summary.progressRatio.toFloat().coerceIn(0f, 1f)
                    if (ratio > 0.01f) {
                        clipPath(dropPath) {
                            val topY = h * (1f - ratio)
                            drawRect(
                                brush = Brush.verticalGradient(listOf(fillColor.copy(alpha = 0.82f), fillColor)),
                                topLeft = Offset(0f, topY),
                                size = Size(w, h - topY)
                            )
                        }
                    }
                    drawPath(dropPath, Color.White.copy(alpha = 0.88f), style = Stroke(width = 2.dp.toPx()))
                }
            }

            // Right scrollable column of quick cups
            Column(
                modifier = Modifier
                    .width(66.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                snapshot.cups.take(4).forEach { cup ->
                    WearCupTile(
                        cup = cup,
                        snapshot = snapshot,
                        prefs = prefs,
                        compactVol = compactVol,
                        compact = true,
                        onClick = { onCupTap(cup) }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(onClick = onOpenDrinkEntry),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Other", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

// ============================================================================
// LAYOUT 3: QUICK CUP GRID + LINEAR PROGRESS BAR
// ============================================================================

@Composable
private fun WearButtonsDashboard(
    snapshot: NeerMinderSnapshot,
    prefs: WearLocalPrefs,
    accent: Color,
    compactVol: (Double) -> String,
    onOpenDrinkEntry: () -> Unit,
    onCupTap: (CupPreset) -> Unit
) {
    val summary = snapshot.todaySummary
    val cupRows = remember(snapshot.cups) { snapshot.cups.take(4).chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${compactVol(summary.totalEffectiveHydrationMl)} • ${summary.progressPercent}%",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.45f))
                    .clickable(onClick = onOpenDrinkEntry),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.WaterDrop, contentDescription = "Custom", tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }

        // Compact capsule bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(summary.progressRatio.toFloat().coerceIn(0.04f, 1f))
                    .clip(CircleShape)
                    .background(accent)
            )
        }

        cupRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { cup ->
                    WearCupTile(
                        cup = cup,
                        snapshot = snapshot,
                        prefs = prefs,
                        compactVol = compactVol,
                        compact = false,
                        modifier = Modifier.weight(1f),
                        onClick = { onCupTap(cup) }
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent)
                .clickable(onClick = onOpenDrinkEntry),
            contentAlignment = Alignment.Center
        ) {
            Text("Other Drink", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
private fun WearCupTile(
    cup: CupPreset,
    snapshot: NeerMinderSnapshot,
    prefs: WearLocalPrefs,
    compactVol: (Double) -> String,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val drink = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snapshot.allDrinks)
    val tint = Color(drink.colorHex)
    val fg = if (prefs.cupStyle == "dark_color") tint else Color.White
    val bgModifier = when (prefs.cupStyle) {
        "flat" -> Modifier.background(tint)
        "dark_white", "dark_color" -> Modifier.background(Color(0xFF1E2430))
        else -> Modifier.background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.85f), tint)))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(if (prefs.showCupNames) 44.dp else 36.dp)
            .clip(RoundedCornerShape(if (compact) 12.dp else 11.dp))
            .then(bgModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (prefs.showCupIcons) {
                Icon(wearDrinkIconFor(drink.iconKey), contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            }
            Text(
                compactVol(cup.volumeMl),
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1
            )
        }
        if (prefs.showCupNames) {
            Text(
                drink.name,
                fontSize = 8.sp,
                color = fg.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ============================================================================
// CUSTOM DRINK ENTRY (Swipe vertical on number OR tap -/+ buttons!)
// ============================================================================

@Composable
private fun WearCustomDrinkEntryOverlay(
    snapshot: NeerMinderSnapshot,
    accent: Color,
    compactVol: (Double) -> String,
    onDismiss: () -> Unit,
    onLog: (volumeMl: Double, drinkId: String) -> Unit
) {
    val units = snapshot.profile.unitSystem
    val isMetric = units == UnitSystem.METRIC_ML || units == UnitSystem.METRIC_L
    val stepMl = if (isMetric) 50.0 else HydrationCalculator.ML_PER_US_OZ
    var volumeMl by remember { mutableDoubleStateOf(if (isMetric) 250.0 else 8.0 * HydrationCalculator.ML_PER_US_OZ) }
    var selectedDrinkId by remember { mutableStateOf("water") }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    val selectedDrink = snapshot.allDrinks.firstOrNull { it.id == selectedDrinkId } ?: snapshot.allDrinks.first()
    val drinkColor = Color(selectedDrink.colorHex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070C17))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Drink selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            snapshot.allDrinks.take(10).forEach { drink ->
                val chosen = drink.id == selectedDrinkId
                val c = Color(drink.colorHex)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (chosen) c else Color.White.copy(alpha = 0.12f))
                        .clickable { selectedDrinkId = drink.id }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        drink.name,
                        fontSize = 10.sp,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // Swipeable number range + -/+ quick adjust buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(stepMl) {
                    detectVerticalDragGestures(
                        onDragEnd = { dragAccum = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragAccum -= dragAmount
                            val threshold = 18f
                            while (dragAccum >= threshold) {
                                volumeMl = (volumeMl + stepMl).coerceIn(stepMl, 2000.0)
                                dragAccum -= threshold
                            }
                            while (dragAccum <= -threshold) {
                                volumeMl = (volumeMl - stepMl).coerceIn(stepMl, 2000.0)
                                dragAccum += threshold
                            }
                        }
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
                    .clickable { volumeMl = (volumeMl - stepMl).coerceAtLeast(stepMl) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Less", tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    compactVol(volumeMl),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = drinkColor
                )
                Text("Swipe or tap ±", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f))
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
                    .clickable { volumeMl = (volumeMl + stepMl).coerceAtMost(2000.0) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "More", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        // Cancel & Log buttons
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { onLog(volumeMl, selectedDrinkId) },
                contentAlignment = Alignment.Center
            ) {
                Text("Log Drink", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

// ============================================================================
// PAGE 1: 7-DAY HISTORY CHART
// ============================================================================

@Composable
private fun WearHistoryPage(
    store: NeerMinderStore,
    snapshot: NeerMinderSnapshot,
    accent: Color,
    compactVol: (Double) -> String
) {
    val report = remember(snapshot) {
        store.buildHistoryReport(HistoryRange.WEEK, snapshot.todaySummary.dayKey, null)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("7-Day History", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text("Avg ${compactVol(report.dailyAverageMl)}/day", fontSize = 11.sp, color = accent, fontWeight = FontWeight.SemiBold)

        val maxVal = max(report.goalMl * 1.12, (report.buckets.maxOfOrNull { it.totalEffectiveMl } ?: 0.0) * 1.1)
        Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val goalY = size.height * (1f - (report.goalMl / maxVal).toFloat().coerceIn(0f, 1f))
            drawLine(
                color = accent.copy(alpha = 0.65f),
                start = Offset(0f, goalY),
                end = Offset(size.width, goalY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            val count = report.buckets.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.54f).coerceIn(6f, 18f)
            report.buckets.forEachIndexed { i, b ->
                val x = i * slotW + (slotW - barW) * 0.5f
                val h = ((b.totalEffectiveMl / maxVal) * size.height).toFloat().coerceAtLeast(2f)
                drawRoundRect(
                    color = if (b.totalEffectiveMl >= report.goalMl) Color(0xFF10B981) else accent,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            report.buckets.forEach { b ->
                Text(b.label.take(1), fontSize = 9.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

// ============================================================================
// PAGE 2: STREAKS
// ============================================================================

@Composable
private fun WearStreaksPage(
    store: NeerMinderStore,
    snapshot: NeerMinderSnapshot,
    accent: Color
) {
    val report = remember(snapshot) {
        store.buildHistoryReport(HistoryRange.WEEK, snapshot.todaySummary.dayKey, null)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(4.dp))
        Text("${report.currentStreakDays} Days", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text("Current Streak", fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${report.bestStreakDays}d", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent)
                Text("Best", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${report.goalsMetCount}/${report.totalDaysInRange}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                Text("7d Goals", fontSize = 9.sp, color = Color.White.copy(alpha = 0.65f))
            }
        }
    }
}

// ============================================================================
// PAGE 3: TODAY'S LOGS
// ============================================================================

@Composable
private fun WearTodaysLogsPage(
    snapshot: NeerMinderSnapshot,
    accent: Color,
    compactVol: (Double) -> String,
    onDelete: (String) -> Unit
) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Text("Today's Logs", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        if (snapshot.todayEntries.isEmpty()) {
            item {
                Text(
                    "No drinks logged yet today.",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            items(snapshot.todayEntries.reversed(), key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.11f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.drinkName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(compactVol(entry.volumeMl), fontSize = 11.sp, color = accent, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.22f))
                            .clickable { onDelete(entry.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFF87171), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

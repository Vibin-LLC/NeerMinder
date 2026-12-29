package com.neerminder.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.shared.analytics.HistoryAnalyticsEngine
import com.neerminder.shared.analytics.HistoryRange
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DrinkEntry
import com.neerminder.shared.model.UnitSystem
import com.neerminder.shared.store.NeerMinderSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    onDataChanged: () -> Unit
) {
    val context = LocalContext.current
    val historyPrefs = remember { context.getSharedPreferences("neerminder_ui_prefs", android.content.Context.MODE_PRIVATE) }
    var selectedRange by remember {
        val saved = historyPrefs.getString("neerminder_history_selected_range_v1", "WEEK") ?: "WEEK"
        val initial = runCatching { HistoryRange.valueOf(saved) }.getOrDefault(HistoryRange.WEEK)
        mutableStateOf(initial)
    }
    var anchorDayKey by remember { mutableStateOf(snapshot.todaySummary.dayKey) }
    var filterDrinkId by remember { mutableStateOf<String?>(null) }
    var filterMenuOpen by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<DrinkEntry?>(null) }

    val revealAnim = remember { Animatable(0f) }
    var numbersAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(selectedRange, anchorDayKey, filterDrinkId) {
        numbersAppeared = false
        revealAnim.snapTo(0f)
        numbersAppeared = true
        revealAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 740, easing = FastOutSlowInEasing)
        )
    }
    val reveal = revealAnim.value

    val report = remember(snapshot, selectedRange, anchorDayKey, filterDrinkId) {
        controller.buildHistoryReport(selectedRange, anchorDayKey, filterDrinkId)
    }
    val accent = accentColorFor(snapshot.profile.accentPalette)
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, snapshot.profile.unitSystem) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("History", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { filterMenuOpen = true }) {
                        val label = filterDrinkId?.let { id -> snapshot.allDrinks.firstOrNull { it.id == id }?.name } ?: "All Drinks"
                        Text(label)
                    }
                    DropdownMenu(expanded = filterMenuOpen, onDismissRequest = { filterMenuOpen = false }) {
                        DropdownMenuItem(text = { Text("All Drinks") }, onClick = { filterDrinkId = null; filterMenuOpen = false })
                        snapshot.allDrinks.forEach { drink ->
                            DropdownMenuItem(
                                text = { Text(drink.name) },
                                onClick = { filterDrinkId = drink.id; filterMenuOpen = false }
                            )
                        }
                    }
                }
            }
        }

        // D | W | M | Y Segmented Row
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val ranges = listOf(HistoryRange.DAY to "D", HistoryRange.WEEK to "W", HistoryRange.MONTH to "M", HistoryRange.YEAR to "Y")
                ranges.forEachIndexed { idx, (range, label) ->
                    SegmentedButton(
                        selected = selectedRange == range,
                        onClick = {
                            selectedRange = range
                            historyPrefs.edit().putString("neerminder_history_selected_range_v1", range.name).apply()
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, ranges.size)
                    ) { Text(label) }
                }
            }
        }

        // Dedicated Daily Cumulative Curve + Today's Logs UI when D is selected (matching history daily.JPG!)
        if (selectedRange == HistoryRange.DAY) {
            val chronological = report.entries.sortedBy { it.timestampEpochMs }
            val goalMl = report.goalMl.coerceAtLeast(1.0)
            var running = 0.0
            val dailyPoints = chronological.map { entry ->
                running = (running + entry.effectiveHydrationMl).coerceAtLeast(0.0)
                val zdt = Instant.ofEpochMilli(entry.timestampEpochMs).atZone(ZoneId.systemDefault())
                val hr = zdt.hour + zdt.minute / 60f
                Triple(entry, hr, running)
            }
            val headerLabel = if (anchorDayKey == snapshot.todaySummary.dayKey) "Today" else report.periodLabel

            item {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                anchorDayKey = HistoryAnalyticsEngine.shiftAnchorDayKey(anchorDayKey, HistoryRange.DAY, -1)
                            }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous") }
                            Text(headerLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                anchorDayKey = HistoryAnalyticsEngine.shiftAnchorDayKey(anchorDayKey, HistoryRange.DAY, 1)
                            }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next") }
                        }

                        Column {
                            Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            NumericFlipText(
                                text = fmt(if (numbersAppeared) report.totalEffectiveMl else 0.0),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }

                        val maxY = max(goalMl * 1.12, (dailyPoints.maxOfOrNull { it.third } ?: 0.0) * 1.15)
                        Canvas(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                            val goalY = size.height * (1f - (goalMl / maxY).toFloat().coerceIn(0f, 1f))
                            drawLine(
                                color = accent,
                                start = Offset(0f, goalY),
                                end = Offset(size.width, goalY),
                                strokeWidth = 5f,
                                cap = StrokeCap.Round
                            )

                            if (dailyPoints.isNotEmpty()) {
                                val linePath = Path()
                                val areaPath = Path()
                                dailyPoints.forEachIndexed { idx, (_, hr, cumMl) ->
                                    val x = (hr / 24f).coerceIn(0f, 1f) * size.width
                                    val y = size.height * (1f - ((cumMl * reveal) / maxY).toFloat().coerceIn(0f, 1f))
                                    if (idx == 0) {
                                        linePath.moveTo(x, y)
                                        areaPath.moveTo(x, size.height)
                                        areaPath.lineTo(x, y)
                                    } else {
                                        linePath.lineTo(x, y)
                                        areaPath.lineTo(x, y)
                                    }
                                    if (idx == dailyPoints.lastIndex) {
                                        areaPath.lineTo(x, size.height)
                                        areaPath.close()
                                    }
                                }
                                drawPath(
                                    areaPath,
                                    brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), Color.Transparent))
                                )
                                drawPath(linePath, color = accent, style = Stroke(width = 6f, cap = StrokeCap.Round))
                                dailyPoints.forEach { (_, hr, cumMl) ->
                                    val x = (hr / 24f).coerceIn(0f, 1f) * size.width
                                    val y = size.height * (1f - ((cumMl * reveal) / maxY).toFloat().coerceIn(0f, 1f))
                                    drawCircle(accent, radius = 8f, center = Offset(x, y))
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("12 AM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("12 PM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("12 AM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                Text(
                    if (anchorDayKey == snapshot.todaySummary.dayKey) "Today's Logs" else "Day's Logs",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (dailyPoints.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Text(
                            "No drinks logged for this day yet.",
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val timeFmt = DateTimeFormatter.ofPattern("hh:mm a")
                items(dailyPoints.reversed(), key = { it.first.id }) { (entry, _, cumMl) ->
                    val drink = com.neerminder.shared.model.DefaultCatalog.findDrink(entry.drinkTypeId, snapshot.allDrinks)
                    val pct = if (numbersAppeared) ((cumMl / goalMl) * 100.0).roundToInt() else 0
                    val ratio = ((cumMl / goalMl).toFloat() * reveal).coerceIn(0f, 1f)
                    val timeText = Instant.ofEpochMilli(entry.timestampEpochMs).atZone(ZoneId.systemDefault()).format(timeFmt)

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { editingEntry = entry }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DrinkIconBadge(iconKey = drink.iconKey, tint = Color(entry.colorHex), size = 42.dp, iconSize = 22.dp)
                                Column {
                                    Text("${entry.drinkName} - ${fmt(entry.volumeMl)}", fontWeight = FontWeight.Bold)
                                    Text("$timeText • Tap to edit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("daily goal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("$pct%", fontWeight = FontWeight.Bold)
                                }
                                Canvas(modifier = Modifier.size(28.dp)) {
                                    drawArc(accent.copy(alpha = 0.16f), 0f, 360f, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                                    if (ratio > 0.005f) {
                                        drawArc(accent, -90f, 360f * ratio.coerceAtLeast(0.02f), false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
        // Stacked multi-color bar chart card for W / M / Y
        item {
            Card(shape = RoundedCornerShape(22.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            anchorDayKey = HistoryAnalyticsEngine.shiftAnchorDayKey(anchorDayKey, selectedRange, -1)
                        }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous") }
                        Text(report.periodLabel, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = {
                            anchorDayKey = HistoryAnalyticsEngine.shiftAnchorDayKey(anchorDayKey, selectedRange, 1)
                        }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next") }
                    }

                    Column {
                        Text("Average", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        NumericFlipText(
                            text = fmt(if (numbersAppeared) report.dailyAverageMl else 0.0),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }

                    val maxVal = max(report.goalMl * 1.15, (report.buckets.maxOfOrNull { it.totalEffectiveMl } ?: 0.0) * 1.1)
                    Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                        val goalY = size.height * (1f - (report.goalMl / maxVal).toFloat().coerceIn(0f, 1f))
                        drawLine(
                            color = accent.copy(alpha = 0.6f),
                            start = Offset(0f, goalY),
                            end = Offset(size.width, goalY),
                            strokeWidth = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                        )

                        val count = report.buckets.size.coerceAtLeast(1)
                        val slotW = size.width / count
                        val barW = (slotW * 0.56f).coerceIn(8f, 44f)

                        report.buckets.forEachIndexed { idx, bucket ->
                            val x = idx * slotW + (slotW - barW) / 2f
                            var bottomY = size.height
                            bucket.segments.forEach { seg ->
                                val segH = (((seg.effectiveHydrationMl * reveal) / maxVal) * size.height).toFloat().coerceAtLeast(0f)
                                if (segH > 1f) {
                                    drawRoundRect(
                                        color = Color(seg.colorHex),
                                        topLeft = Offset(x, bottomY - segH),
                                        size = Size(barW, segH),
                                        cornerRadius = CornerRadius(8f, 8f)
                                    )
                                    bottomY -= segH
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        report.buckets.forEach { b ->
                            Text(b.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // All 6 Stats Unlocked (Zero Paywalls!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile("Total", fmt(if (numbersAppeared) report.totalEffectiveMl else 0.0), Modifier.weight(1f))
                    StatTile("Avg. Drink Size", fmt(if (numbersAppeared) report.averageDrinkSizeMl else 0.0), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile("Most Logged", report.mostLoggedDrinkName ?: "—", Modifier.weight(1f))
                    StatTile(
                        "Goal Achieved",
                        if (numbersAppeared) "${report.goalsMetCount}/${report.totalDaysInRange} (${report.goalAchievedPercent}%)" else "0/${report.totalDaysInRange} (0%)",
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile(
                        "Streak",
                        if (numbersAppeared) "${report.currentStreakDays}d (Best ${report.bestStreakDays}d)" else "0d",
                        Modifier.weight(1f)
                    )
                    StatTile(
                        "Caffeine / Alc",
                        if (numbersAppeared) "${report.totalCaffeineMg.roundToInt()}mg • ${String.format(Locale.US, "%.1fu", report.totalAlcoholUnits)}" else "0mg • 0.0u",
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // Extra Deep Stats for Week / Month / Year Views
        if (selectedRange != HistoryRange.DAY) {
            item {
                Card(shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Goal Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        report.goalBreakdownBrackets.forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(b.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(48.dp))
                                SmoothCapsuleProgressBar(
                                    progress = (b.share.toFloat() * reveal).coerceIn(0f, 1f),
                                    color = Color(b.colorHex),
                                    height = 8.dp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${b.dayCount}d", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(b.colorHex))
                            }
                        }
                        Text(
                            "Most common: ${report.mostCommonBracketLabel} • Goals met: ${report.goalsMetCount}/${report.totalDaysInRange}d",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                val c = report.criticalStats
                Card(shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Critical Hydration Days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Low hydration threshold: ${fmt(c.thresholdMl)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Zero Intake Days")
                            Text("${c.zeroIntakeDays}", fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Below ${fmt(c.thresholdMl)}")
                            Text("${c.belowThresholdDays}", fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${fmt(c.thresholdMl)} & Above")
                            Text("${c.healthyDays}", fontWeight = FontWeight.Bold, color = Color(0xFF22C55E))
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.10f)),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Goal Completion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total drunk")
                            Text(fmt(report.totalEffectiveMl), fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total goal")
                            Text(fmt(report.periodTotalGoalMl))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Completion so far", fontWeight = FontWeight.SemiBold)
                            NumericFlipText(
                                text = "${if (numbersAppeared) report.periodCompletionPercent else 0}%",
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        SmoothCapsuleProgressBar(
                            progress = ((report.periodCompletionPercent / 100f) * reveal).coerceIn(0f, 1f),
                            color = accent,
                            height = 8.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        item {
            Text("Logged Entries (${report.entries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(report.entries.take(30), key = { it.id }) { entry ->
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { editingEntry = entry }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val drink = com.neerminder.shared.model.DefaultCatalog.findDrink(entry.drinkTypeId, snapshot.allDrinks)
                        DrinkIconBadge(iconKey = drink.iconKey, tint = Color(entry.colorHex), size = 34.dp, iconSize = 19.dp)
                        Column {
                            Text(entry.drinkName, fontWeight = FontWeight.SemiBold)
                            Text("Net ${fmt(entry.effectiveHydrationMl)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmt(entry.volumeMl), fontWeight = FontWeight.Bold)
                        IconButton(onClick = { editingEntry = entry }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                        }
                        IconButton(onClick = {
                            controller.deleteEntry(entry.id)
                            onDataChanged()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
        }
    }

    editingEntry?.let { current ->
        EditDrinkEntryDialog(
            entry = current,
            snapshot = snapshot,
            onDismiss = { editingEntry = null },
            onSave = { newVol, newDrinkId, newTs, newNote ->
                controller.updateEntry(current.id, newVol, newDrinkId, newTs, newNote)
                onDataChanged()
                editingEntry = null
            },
            onDelete = {
                controller.deleteEntry(current.id)
                onDataChanged()
                editingEntry = null
            }
        )
    }
}

@Composable
private fun EditDrinkEntryDialog(
    entry: DrinkEntry,
    snapshot: NeerMinderSnapshot,
    onDismiss: () -> Unit,
    onSave: (volumeMl: Double, drinkTypeId: String, timestampEpochMs: Long, note: String?) -> Unit,
    onDelete: () -> Unit
) {
    var selectedDrinkId by remember(entry.id) { mutableStateOf(entry.drinkTypeId) }
    var volumeMl by remember(entry.id) { mutableDoubleStateOf(entry.volumeMl.coerceAtLeast(15.0)) }
    var timestampMs by remember(entry.id) { mutableLongStateOf(entry.timestampEpochMs) }
    var note by remember(entry.id) { mutableStateOf(entry.note.orEmpty()) }

    val selectedDrink = remember(selectedDrinkId, snapshot.allDrinks) {
        com.neerminder.shared.model.DefaultCatalog.findDrink(selectedDrinkId, snapshot.allDrinks)
    }
    val drinkColor = Color(selectedDrink.colorHex)
    val unitSystem = snapshot.profile.unitSystem
    val isMetric = unitSystem == UnitSystem.METRIC_ML || unitSystem == UnitSystem.METRIC_L
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, unitSystem) }
    val presets = remember(isMetric) {
        if (isMetric) listOf(150.0, 250.0, 350.0, 500.0, 750.0)
        else {
            val oz = HydrationCalculator.ML_PER_US_OZ
            listOf(4 * oz, 8 * oz, 12 * oz, 16 * oz, 20 * oz, 24 * oz)
        }
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("MMM d, hh:mm a") }
    val timeDisplay = remember(timestampMs) {
        Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).format(timeFormatter)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DrinkIconBadge(iconKey = selectedDrink.iconKey, tint = drinkColor, size = 36.dp, iconSize = 20.dp)
                Column {
                    Text("Edit Drink", fontWeight = FontWeight.Bold)
                    Text(
                        "${selectedDrink.name} • Hydration ${fmt(volumeMl * selectedDrink.hydrationFactor)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = drinkColor
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Amount slider + presets
                Text("Amount: ${fmt(volumeMl)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = drinkColor)
                Slider(
                    value = volumeMl.toFloat().coerceIn(30f, 1500f),
                    onValueChange = { volumeMl = it.toDouble() },
                    valueRange = 30f..1500f
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(volumeMl - preset) < 8.0,
                            onClick = { volumeMl = preset },
                            label = { Text(fmt(preset)) }
                        )
                    }
                }

                // Drink type selector
                Text("Drink Type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snapshot.allDrinks.forEach { drink ->
                        val chosen = drink.id == selectedDrinkId
                        val c = Color(drink.colorHex)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (chosen) 2.dp else 0.dp,
                                    color = if (chosen) c else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .background(if (chosen) c.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable { selectedDrinkId = drink.id }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            DrinkIconBadge(iconKey = drink.iconKey, tint = c, size = 36.dp, iconSize = 18.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                drink.name,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Time adjuster
                Text("Time Logged: $timeDisplay", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-30L to "-30m", -15L to "-15m", 15L to "+15m", 30L to "+30m").forEach { (mins, label) ->
                        OutlinedButton(
                            onClick = { timestampMs += mins * 60_000L },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val trimmed = note.trim().ifEmpty { null }
                onSave(volumeMl, selectedDrinkId, timestampMs, trimmed)
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

@Composable
private fun StatTile(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            NumericFlipText(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

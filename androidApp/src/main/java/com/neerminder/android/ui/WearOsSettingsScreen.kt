package com.neerminder.android.ui

import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HapticsController
import com.neerminder.android.wear.WearSyncManager
import com.neerminder.android.wear.WearWatchPrefs
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full iOS-parity Wear OS Watch companion settings screen:
 * live watch connection status, layout previews (Ring / Drop / Buttons), Water Fill mode,
 * Cup Button styles & toggles, Watch App Pages, Complications & Tile info, and Sync Now.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WearOsSettingsScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsState = remember { mutableStateOf(WearWatchPrefs.load(context)) }
    val prefs = prefsState.value

    DisposableEffect(context) {
        val sp = WearWatchPrefs.prefsInstance(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            prefsState.value = WearWatchPrefs.load(context)
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    var connectedWatches by remember { mutableStateOf<List<String>?>(null) }
    var syncedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        WearSyncManager.queryConnectedWatches(context) { names ->
            connectedWatches = names
        }
    }

    fun updatePrefs(transform: (WearWatchPrefs) -> WearWatchPrefs) {
        val next = transform(prefs)
        prefsState.value = next
        WearWatchPrefs.save(context, next)
        WearSyncManager.pushStateToWatch(context, controller.store)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = { Text("Wear OS Watch", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Connection Status Card
            item {
                val names = connectedWatches
                val isConnected = !names.isNullOrEmpty()
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DualToneIconBadge(
                            icon = Icons.Rounded.Watch,
                            tint = if (isConnected) Color(0xFF10B981) else accent,
                            size = 42.dp,
                            iconSize = 21.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                when {
                                    names == null -> "Checking paired watches..."
                                    isConnected -> "Connected: ${names.joinToString(", ")}"
                                    else -> "Ready for Wear OS"
                                },
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isConnected) "Logs, accent color, units & cups stay in sync automatically."
                                else "Install NeerMinder on any Wear OS watch (Galaxy Watch, Pixel Watch, etc.) for automatic sync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Watch Layout Selector (3 Round Watch Bezel Previews)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Watch Layout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WatchLayoutCard(
                            title = "Ring",
                            selected = prefs.watchLayout == "ring",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { updatePrefs { it.copy(watchLayout = "ring") } }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val st = 5.dp.toPx()
                                    drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, style = Stroke(st))
                                    drawArc(accent, -90f, 240f, false, style = Stroke(st, cap = StrokeCap.Round))
                                }
                                Text(
                                    "${maxOf(45, snapshot.todaySummary.progressPercent)}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        WatchLayoutCard(
                            title = "Drop",
                            selected = prefs.watchLayout == "drop",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { updatePrefs { it.copy(watchLayout = "drop") } }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(Modifier.width(16.dp).height(9.dp).clip(RoundedCornerShape(3.dp)).background(accent))
                                    Box(Modifier.width(16.dp).height(9.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF10B981)))
                                }
                            }
                        }

                        WatchLayoutCard(
                            title = "Buttons",
                            selected = prefs.watchLayout == "buttons",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { updatePrefs { it.copy(watchLayout = "buttons") } }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(accent))
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(0xFFF59E0B)))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(0xFF10B981)))
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(0xFF06B6D4)))
                                }
                            }
                        }
                    }
                }
            }

            // Water Fill Mode
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Water Fill", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("one_color" to "One Color", "by_type" to "By Type", "by_time" to "By Time").forEach { (id, lbl) ->
                            val selected = prefs.waterFillMode == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent else Color.Transparent)
                                    .clickable { updatePrefs { it.copy(waterFillMode = id) } }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    lbl,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Cup Buttons Styles + Toggles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Cup Buttons", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CupStylePreviewCard(
                            title = "Gradient",
                            selected = prefs.cupStyle == "gradient",
                            accent = accent,
                            pillBrush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.8f), accent)),
                            pillFg = Color.White,
                            modifier = Modifier.weight(1f)
                        ) { updatePrefs { it.copy(cupStyle = "gradient") } }

                        CupStylePreviewCard(
                            title = "Flat",
                            selected = prefs.cupStyle == "flat",
                            accent = accent,
                            pillBrush = Brush.verticalGradient(listOf(accent, accent)),
                            pillFg = Color.White,
                            modifier = Modifier.weight(1f)
                        ) { updatePrefs { it.copy(cupStyle = "flat") } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        CupStylePreviewCard(
                            title = "Dark, White Font",
                            selected = prefs.cupStyle == "dark_white",
                            accent = accent,
                            pillBrush = Brush.verticalGradient(listOf(Color(0xFF262B36), Color(0xFF262B36))),
                            pillFg = Color.White,
                            modifier = Modifier.weight(1f)
                        ) { updatePrefs { it.copy(cupStyle = "dark_white") } }

                        CupStylePreviewCard(
                            title = "Dark, Color Font",
                            selected = prefs.cupStyle == "dark_color",
                            accent = accent,
                            pillBrush = Brush.verticalGradient(listOf(Color(0xFF262B36), Color(0xFF262B36))),
                            pillFg = accent,
                            modifier = Modifier.weight(1f)
                        ) { updatePrefs { it.copy(cupStyle = "dark_color") } }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            SimpleToggleRow("Cup Icons", prefs.showCupIcons) { v -> updatePrefs { it.copy(showCupIcons = v) } }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SimpleToggleRow("Cup Names", prefs.showCupNames) { v -> updatePrefs { it.copy(showCupNames = v) } }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SimpleToggleRow("Confirmation Animation", prefs.confirmAnimation) { v -> updatePrefs { it.copy(confirmAnimation = v) } }
                        }
                    }
                }
            }

            // Watch App Pages
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Watch App Pages", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DualToneIconBadge(Icons.Rounded.BarChart, accent)
                                Text("History", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Switch(checked = prefs.showHistoryPage, onCheckedChange = { v -> updatePrefs { it.copy(showHistoryPage = v) } })
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DualToneIconBadge(Icons.Rounded.LocalFireDepartment, Color(0xFFF97316))
                                Text("Streaks", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Switch(checked = prefs.showStreaksPage, onCheckedChange = { v -> updatePrefs { it.copy(showStreaksPage = v) } })
                            }
                        }
                    }
                }
            }

            // Watch Face Complications & Tile Info
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Watch Face & Tile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DualToneIconBadge(Icons.Rounded.WatchLater, accent)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Complications & Tile", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Progress Ring, Intake Gauge, Remaining Volume, Streak Complications, and the Hydration Tile are ready to add on your Wear OS watch.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Sync Now Button
            item {
                Button(
                    onClick = {
                        HapticsController.playLightTap(context, snapshot.profile.hapticsEnabled)
                        WearSyncManager.pushStateToWatch(context, controller.store)
                        WearSyncManager.pullWatchStateIfPresent(context, controller.store)
                        WearSyncManager.queryConnectedWatches(context) { connectedWatches = it }
                        scope.launch {
                            syncedRecently = true
                            delay(2400L)
                            syncedRecently = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(
                        if (syncedRecently) Icons.Rounded.CheckCircle else Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (syncedRecently) "Synced to Wear OS" else "Sync Now",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun WatchLayoutCard(
    title: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A111D))
                .border(2.5.dp, Color(0xFF2B3548), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            preview()
        }
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CupStylePreviewCard(
    title: String,
    selected: Boolean,
    accent: Color,
    pillBrush: Brush,
    pillFg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(pillBrush),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = pillFg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("8oz", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pillFg)
        }
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SimpleToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

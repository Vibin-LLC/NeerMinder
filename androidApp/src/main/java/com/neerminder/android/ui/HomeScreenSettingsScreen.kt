package com.neerminder.android.ui

import android.content.Context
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.shared.model.HomeDisplayStyle
import com.neerminder.shared.store.NeerMinderSnapshot

/**
 * Shared Home Screen display preferences mirrored between HomeScreenSettingsScreen and TodayScreen
 * (matching iOS HomeScreenSettingsView AppStorage keys).
 */
data class AndroidHomePrefs(
    val homeLayout: String = "default",          // "default" | "ring" | "layered"
    val waterFillMode: String = "one_color",     // "one_color" | "by_type" | "by_time"
    val waterLevelIndicator: Boolean = false,
    val showCalendar: Boolean = true,
    val showShareButton: Boolean = true,
    val voiceInMenu: Boolean = true,
    val shakeToUndo: Boolean = false,
    val fillFromBottom: Boolean = false
) {
    companion object {
        private const val PREFS_NAME = "neerminder_home_prefs"

        fun load(context: Context): AndroidHomePrefs {
            val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return AndroidHomePrefs(
                homeLayout = sp.getString("neer_home_layout", "default") ?: "default",
                waterFillMode = sp.getString("neer_home_water_fill", "one_color") ?: "one_color",
                waterLevelIndicator = sp.getBoolean("neer_home_water_level_indicator", false),
                showCalendar = sp.getBoolean("neer_home_show_calendar", true),
                showShareButton = sp.getBoolean("neer_home_show_share", true),
                voiceInMenu = sp.getBoolean("neer_home_voice_in_menu", true),
                shakeToUndo = sp.getBoolean("neer_home_shake_undo", false),
                fillFromBottom = sp.getBoolean("neer_home_fill_from_bottom", false)
            )
        }

        fun save(context: Context, prefs: AndroidHomePrefs) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString("neer_home_layout", prefs.homeLayout)
                .putString("neer_home_water_fill", prefs.waterFillMode)
                .putBoolean("neer_home_water_level_indicator", prefs.waterLevelIndicator)
                .putBoolean("neer_home_show_calendar", prefs.showCalendar)
                .putBoolean("neer_home_show_share", prefs.showShareButton)
                .putBoolean("neer_home_voice_in_menu", prefs.voiceInMenu)
                .putBoolean("neer_home_shake_undo", prefs.shakeToUndo)
                .putBoolean("neer_home_fill_from_bottom", prefs.fillFromBottom)
                .apply()
        }

        fun prefsInstance(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}

@Composable
fun rememberAndroidHomePrefs(): State<AndroidHomePrefs> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(AndroidHomePrefs.load(context)) }
    DisposableEffect(context) {
        val sp = AndroidHomePrefs.prefsInstance(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            state.value = AndroidHomePrefs.load(context)
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

/**
 * Full iOS-parity Home Screen Settings (Default / Ring / Layered miniature previews,
 * Character picker, Water Fill mode, Water Level Indicator, On Home toggles, Logging & Motion toggles).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreenSettingsScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    onOpenCharacters: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val profile = snapshot.profile
    val homePrefs by rememberAndroidHomePrefs()

    fun updateHomePrefs(transform: (AndroidHomePrefs) -> AndroidHomePrefs) {
        AndroidHomePrefs.save(context, transform(homePrefs))
    }

    val layoutCaption = when (homePrefs.homeLayout) {
        "ring" -> "A ring shows your progress, with your cups below."
        "layered" -> "Each drink adds a colorful layer to your character."
        else -> "Your character fills as you drink. Tap + to log a cup."
    }

    val waterFillCaption = when (homePrefs.waterFillMode) {
        "by_type" -> "Each drink fills in its own signature color."
        "by_time" -> "Fill color shifts gently across the day."
        else -> "Every drink fills in one color."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = { Text("Home Screen", fontWeight = FontWeight.Bold) },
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
            // 1. Visual Home Layout Selector (Default | Ring | Layered)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LayoutPreviewCard(
                            id = "default",
                            title = "Default",
                            selected = homePrefs.homeLayout == "default",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                updateHomePrefs { it.copy(homeLayout = "default") }
                                controller.updateProfile { it.copy(homeDisplayStyle = HomeDisplayStyle.SILHOUETTE) }
                            }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(accent.copy(alpha = 0.25f))
                                    )
                                }
                                TiltLiquidVessel(
                                    progress = 0.62,
                                    style = HomeDisplayStyle.SILHOUETTE,
                                    silhouette = profile.silhouetteVariant,
                                    characterId = profile.selectedCharacterId,
                                    segments = emptyList(),
                                    accentColor = accent,
                                    tiltAngle = 0f,
                                    splashEnergy = 0f,
                                    modifier = Modifier.width(34.dp).height(58.dp)
                                )
                                Box(
                                    modifier = Modifier.size(16.dp).clip(CircleShape).background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                }
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(accent.copy(alpha = 0.35f))
                                )
                            }
                        }

                        LayoutPreviewCard(
                            id = "ring",
                            title = "Ring",
                            selected = homePrefs.homeLayout == "ring",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                updateHomePrefs { it.copy(homeLayout = "ring") }
                                controller.updateProfile { it.copy(homeDisplayStyle = HomeDisplayStyle.RINGS) }
                            }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier.padding(top = 6.dp).size(42.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val st = 5.dp.toPx()
                                        drawArc(accent.copy(alpha = 0.2f), 0f, 360f, false, style = Stroke(st))
                                        drawArc(accent, -90f, 245f, false, style = Stroke(st, cap = StrokeCap.Round))
                                    }
                                    Box(
                                        modifier = Modifier.width(16.dp).height(3.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.25f)))
                                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF59E0B).copy(alpha = 0.28f)))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF10B981).copy(alpha = 0.28f)))
                                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF06B6D4).copy(alpha = 0.28f)))
                                    }
                                }
                            }
                        }

                        LayoutPreviewCard(
                            id = "layered",
                            title = "Layered",
                            selected = homePrefs.homeLayout == "layered",
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                updateHomePrefs { it.copy(homeLayout = "layered", waterFillMode = "by_type") }
                                controller.updateProfile { it.copy(homeDisplayStyle = HomeDisplayStyle.SILHOUETTE) }
                            }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(accent.copy(alpha = 0.25f))
                                    )
                                }
                                TiltLiquidVessel(
                                    progress = 0.72,
                                    style = HomeDisplayStyle.SILHOUETTE,
                                    silhouette = profile.silhouetteVariant,
                                    characterId = profile.selectedCharacterId,
                                    segments = emptyList(),
                                    accentColor = Color(0xFF10B981),
                                    tiltAngle = 0f,
                                    splashEnergy = 0f,
                                    modifier = Modifier.width(34.dp).height(58.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(accent, Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFF06B6D4)).forEach { c ->
                                        Box(Modifier.size(10.dp).border(1.5.dp, c, CircleShape))
                                    }
                                }
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                                        .background(Brush.horizontalGradient(listOf(accent, Color(0xFF10B981), Color(0xFFF59E0B))))
                                )
                            }
                        }
                    }

                    Text(
                        layoutCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            // Character Quick Picker Row
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpenCharacters)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TiltLiquidVessel(
                            progress = maxOf(0.38, snapshot.todaySummary.progressRatio),
                            style = HomeDisplayStyle.SILHOUETTE,
                            silhouette = profile.silhouetteVariant,
                            characterId = profile.selectedCharacterId,
                            segments = emptyList(),
                            accentColor = accent,
                            tiltAngle = 0f,
                            splashEnergy = 0f,
                            modifier = Modifier.width(36.dp).height(54.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Character", fontWeight = FontWeight.SemiBold)
                            Text(
                                AndroidAssetCatalog.character(profile.selectedCharacterId).name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 2. Water Fill (One Color | By Type | By Time)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Water Fill", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("one_color" to "One Color", "by_type" to "By Type", "by_time" to "By Time").forEach { (id, lbl) ->
                            val selected = homePrefs.waterFillMode == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent else Color.Transparent)
                                    .clickable { updateHomePrefs { it.copy(waterFillMode = id) } }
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
                    Text(
                        waterFillCaption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            // 3. Water Level Indicator
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Water Level", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                    Text(
                        "See where your hydration level should be based on time of day.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    HomeToggleCard {
                        HomeSettingToggleRow(
                            icon = Icons.Rounded.Speed,
                            tint = accent,
                            title = "Water Level Indicator",
                            subtitle = null,
                            checked = homePrefs.waterLevelIndicator,
                            onCheckedChange = { v -> updateHomePrefs { it.copy(waterLevelIndicator = v) } }
                        )
                    }
                }
            }

            // 4. On Home (Calendar + Share Button)
            if (homePrefs.homeLayout != "ring") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("On Home", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                        HomeToggleCard {
                            HomeSettingToggleRow(
                                icon = Icons.Rounded.CalendarToday,
                                tint = accent,
                                title = "Calendar",
                                subtitle = "Today's date. Tap it to open History.",
                                checked = homePrefs.showCalendar,
                                onCheckedChange = { v -> updateHomePrefs { it.copy(showCalendar = v) } }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            HomeSettingToggleRow(
                                icon = Icons.Rounded.Share,
                                tint = accent,
                                title = "Share Button",
                                subtitle = "Share a summary of today's progress.",
                                checked = homePrefs.showShareButton,
                                onCheckedChange = { v -> updateHomePrefs { it.copy(showShareButton = v) } }
                            )
                        }
                    }
                }
            }

            // 5. Logging (Voice Log in Menu + Water Haptics + Haptic Feedback)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Logging", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                    HomeToggleCard {
                        HomeSettingToggleRow(
                            icon = Icons.Rounded.GraphicEq,
                            tint = accent,
                            title = "Voice Log in Menu",
                            subtitle = "Adds a Voice Log cup next to your cups.",
                            checked = homePrefs.voiceInMenu,
                            onCheckedChange = { v -> updateHomePrefs { it.copy(voiceInMenu = v) } }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        HomeSettingToggleRow(
                            icon = Icons.Rounded.Vibration,
                            tint = accent,
                            title = "Water Haptics",
                            subtitle = "Feel the water pour in and the bubbles pop.",
                            checked = profile.waterHapticsEnabled,
                            onCheckedChange = { v -> controller.updateProfile { it.copy(waterHapticsEnabled = v) } }
                        )
                        HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        HomeSettingToggleRow(
                            icon = Icons.Rounded.TouchApp,
                            tint = Color(0xFF6366F1),
                            title = "Haptic Feedback",
                            subtitle = "Gentle tactile taps across buttons and menus.",
                            checked = profile.hapticsEnabled,
                            onCheckedChange = { v -> controller.updateProfile { it.copy(hapticsEnabled = v) } }
                        )
                    }
                }
            }

            // 6. Motion (Shake To Undo + Water Fill Tilt + Fill From Bottom)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Motion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                    HomeToggleCard {
                        HomeSettingToggleRow(
                            icon = Icons.Rounded.Undo,
                            tint = accent,
                            title = "Shake To Undo",
                            subtitle = "Shake to undo your last log.",
                            checked = homePrefs.shakeToUndo,
                            onCheckedChange = { v -> updateHomePrefs { it.copy(shakeToUndo = v) } }
                        )
                        if (homePrefs.homeLayout != "ring") {
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            HomeSettingToggleRow(
                                icon = Icons.Rounded.ScreenRotation,
                                tint = accent,
                                title = "Water Fill Tilt",
                                subtitle = "The water moves as you tilt your phone.",
                                checked = profile.tiltPhysicsEnabled,
                                onCheckedChange = { v -> controller.updateProfile { it.copy(tiltPhysicsEnabled = v) } }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            HomeSettingToggleRow(
                                icon = Icons.Rounded.ArrowUpward,
                                tint = accent,
                                title = "Fill From Bottom",
                                subtitle = "New water rises from the bottom instead of raining down.",
                                checked = homePrefs.fillFromBottom,
                                onCheckedChange = { v -> updateHomePrefs { it.copy(fillFromBottom = v) } }
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun LayoutPreviewCard(
    id: String,
    title: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(122.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.background)
        ) {
            preview()
        }
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun HomeToggleCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun HomeSettingToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

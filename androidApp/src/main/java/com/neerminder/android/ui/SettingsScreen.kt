package com.neerminder.android.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HealthConnectManager
import com.neerminder.android.services.ReminderNotificationChannels
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.reminders.ReminderMessageBucket
import com.neerminder.shared.reminders.ReminderPlanner
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Clean categorized Settings screen with dual-tone icons and friendly non-technical copy.
 */
@Composable
fun SettingsScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    healthConnect: HealthConnectManager,
    onReplayOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = snapshot.profile
    val reminders = snapshot.reminderSettings
    val goal = snapshot.goalBreakdown
    val accent = accentColorFor(profile.accentPalette)
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, profile.unitSystem) }

    var importStatus by remember { mutableStateOf<String?>(null) }
    var editingDrink by remember { mutableStateOf<DrinkType?>(null) }
    var creatingNewDrink by remember { mutableStateOf(false) }
    var showCharactersDialog by remember { mutableStateOf(false) }
    var showEditNameSheet by remember { mutableStateOf(false) }
    var showTipJarModal by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showGoogleDriveDialog by remember { mutableStateOf(false) }
    val driveManager = remember(context) { com.neerminder.android.sync.GoogleDriveSyncManager.get(context) }
    val driveState by driveManager.state.collectAsState()
    var showNotificationSoundsDialog by remember { mutableStateOf(false) }
    var activeMessageBucket by remember { mutableStateOf<ReminderMessageBucket?>(null) }

    val soundPrefs = remember { context.getSharedPreferences("neerminder_sound_prefs", Context.MODE_PRIVATE) }
    var selectedSoundId by remember {
        mutableStateOf(
            soundPrefs.getString("sound_id", "water_drop")
                ?.takeIf { it in setOf("water_drop", "water_splash", "water_pour") }
                ?: "water_drop"
        )
    }
    var stickersInNotifications by remember { mutableStateOf(soundPrefs.getBoolean("stickers_in_notifications", true)) }

    val hcPermLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(healthConnect.requiredPermissions)) {
            controller.updateProfile { it.copy(healthSyncEnabled = true) }
            scope.launch { healthConnect.syncFromHealthConnect(controller.store) }
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() }.getOrNull()
            if (!text.isNullOrBlank()) {
                val count = controller.importWaterMinderCsv(text)
                importStatus = "Imported $count entries!"
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        // MARK: Profile
        item {
            SectionTitle("Profile", "adjust daily goal and more")
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        TiltLiquidVessel(
                            progress = snapshot.todaySummary.progressRatio,
                            style = profile.homeDisplayStyle,
                            silhouette = profile.silhouetteVariant,
                            characterId = profile.selectedCharacterId,
                            segments = snapshot.todaySummary.segments,
                            accentColor = accent,
                            tiltAngle = 0f,
                            splashEnergy = 0f,
                            modifier = Modifier.width(42.dp).height(66.dp)
                        )
                        Column(modifier = Modifier.weight(1f).clickable { showEditNameSheet = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit name", tint = accent, modifier = Modifier.size(16.dp))
                            }
                            Text("Daily Goal: ${fmt(goal.totalGoalMl)}", color = accent, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (goal.isManualOverride) "Manual Goal" else "Recommended Goal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { showCharactersDialog = true }) {
                            Text("Characters")
                        }
                    }

                    Text("Weight: ${profile.weightKg.roundToInt()} kg", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = profile.weightKg.toFloat(),
                        onValueChange = { w -> controller.updateProfile { it.copy(weightKg = w.toDouble()) } },
                        valueRange = 35f..180f
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ActivityLevel.entries) { level ->
                            FilterChip(
                                selected = profile.activityLevel == level,
                                onClick = { controller.updateProfile { it.copy(activityLevel = level) } },
                                label = { Text(level.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BiologicalProfile.entries.forEach { bio ->
                            FilterChip(
                                selected = profile.biologicalProfile == bio,
                                onClick = {
                                    controller.updateProfile {
                                        val nextAccent = when (bio) {
                                            BiologicalProfile.MALE -> AccentPalette.OCEAN
                                            BiologicalProfile.FEMALE -> AccentPalette.PINK
                                            BiologicalProfile.OTHER -> it.accentPalette
                                        }
                                        it.copy(biologicalProfile = bio, accentPalette = nextAccent)
                                    }
                                },
                                label = { Text(bio.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LifeStageAdjustment.entries.forEach { stage ->
                            val stageLabel = when (stage) {
                                LifeStageAdjustment.NONE -> "None"
                                LifeStageAdjustment.PREGNANT -> "🤰 Pregnant"
                                LifeStageAdjustment.BREASTFEEDING -> "🤱 Breastfeeding"
                            }
                            FilterChip(
                                selected = profile.lifeStage == stage,
                                onClick = {
                                    controller.updateProfile {
                                        val nextAccent = if (stage == LifeStageAdjustment.PREGNANT || stage == LifeStageAdjustment.BREASTFEEDING) {
                                            AccentPalette.INDIGO
                                        } else {
                                            defaultAccentFor(it.biologicalProfile, stage)
                                        }
                                        it.copy(lifeStage = stage, accentPalette = nextAccent)
                                    }
                                },
                                label = { Text(stageLabel) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            ClimateCondition.HOT to "Hot",
                            ClimateCondition.TEMPERATE to "Temperate",
                            ClimateCondition.COOL to "Cold"
                        ).forEach { (cond, label) ->
                            FilterChip(
                                selected = profile.climateCondition == cond,
                                onClick = { controller.updateProfile { it.copy(climateCondition = cond) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // MARK: Reminders & Drinks
        item {
            SectionTitle("Reminders & Drinks", "what reminds you, and what you log")
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconSwitchRow(Icons.Rounded.NotificationsActive, Color(0xFF2B8CEE), "Reminders", reminders.enabled) { enabled ->
                        controller.updateReminderSettings(reminders.copy(enabled = enabled))
                        ReminderNotificationChannels.scheduleSmartReminders(context)
                    }
                    // 3-Mode Selector (Set Times | Interval | Water Level)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            ReminderMode.FIXED_TIMES to "Set Times",
                            ReminderMode.INTERVAL to "Interval",
                            ReminderMode.SMART_ADAPTIVE to "Water Level"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = reminders.mode == mode,
                                onClick = {
                                    controller.updateReminderSettings(reminders.copy(mode = mode))
                                    ReminderNotificationChannels.scheduleSmartReminders(context)
                                },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (reminders.mode == ReminderMode.INTERVAL) {
                        Text("Every", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(15, 30, 45, 60, 90, 120)) { mins ->
                                FilterChip(
                                    selected = reminders.intervalMinutes == mins,
                                    onClick = {
                                        controller.updateReminderSettings(reminders.copy(intervalMinutes = mins))
                                        ReminderNotificationChannels.scheduleSmartReminders(context)
                                    },
                                    label = { Text("$mins min") }
                                )
                            }
                        }
                    } else if (reminders.mode == ReminderMode.SMART_ADAPTIVE) {
                        val cps = ReminderPlanner.computeWaterLevelCheckpoints(reminders, goal.totalGoalMl)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Checkpoints: ${reminders.waterLevelCheckpointCount}", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val next = (reminders.waterLevelCheckpointCount - 1).coerceAtLeast(2)
                                        controller.updateReminderSettings(reminders.copy(waterLevelCheckpointCount = next))
                                        ReminderNotificationChannels.scheduleSmartReminders(context)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) { Icon(Icons.Rounded.Remove, contentDescription = "Fewer", modifier = Modifier.size(16.dp)) }
                                FilledTonalIconButton(
                                    onClick = {
                                        val next = (reminders.waterLevelCheckpointCount + 1).coerceAtMost(16)
                                        controller.updateReminderSettings(reminders.copy(waterLevelCheckpointCount = next))
                                        ReminderNotificationChannels.scheduleSmartReminders(context)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) { Icon(Icons.Rounded.Add, contentDescription = "More", modifier = Modifier.size(16.dp)) }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(cps, key = { it.index }) { cp ->
                                val hr = (cp.minutesFromMidnight / 60) % 24
                                val mn = cp.minutesFromMidnight % 60
                                val h12 = if (hr % 12 == 0) 12 else hr % 12
                                val ampm = if (hr >= 12) "PM" else "AM"
                                Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.10f)) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(String.format("%d:%02d %s", h12, mn, ampm), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Text("${cp.targetPercent}% · ${fmt(cp.targetMl)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    // Notification Messages + Notification Sounds Quick Row
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            AssistChip(
                                onClick = { showNotificationSoundsDialog = true },
                                leadingIcon = { Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Sounds") }
                            )
                        }
                        items(
                            listOf(
                                ReminderMessageBucket.FIRST_WATER_LEVEL to "First Level Msgs",
                                ReminderMessageBucket.BELOW_WATER_LEVEL to "Below Level Msgs",
                                ReminderMessageBucket.ABOVE_WATER_LEVEL to "Above Level Msgs"
                            )
                        ) { (bucket, label) ->
                            AssistChip(
                                onClick = { activeMessageBucket = bucket },
                                label = { Text(label) }
                            )
                        }
                    }

                    IconSwitchRow(
                        Icons.Rounded.CheckCircle,
                        Color(0xFF10B981),
                        if (reminders.mode == ReminderMode.SMART_ADAPTIVE) "On Track (Skip Reached)" else "Pause When Goal Reached",
                        reminders.pauseWhenGoalReached
                    ) { pause ->
                        controller.updateReminderSettings(reminders.copy(pauseWhenGoalReached = pause))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.Shield, Color(0xFFF59E0B))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Overhydration Guard", fontWeight = FontWeight.Medium)
                            Text("Pace limit: ${fmt(profile.overhydrationHourlyLimitMl)}/hr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Slider(
                        value = profile.overhydrationHourlyLimitMl.toFloat(),
                        onValueChange = { limit -> controller.updateProfile { it.copy(overhydrationHourlyLimitMl = limit.toDouble()) } },
                        valueRange = 600f..2000f
                    )

                    // Drink Types Quick Manager (Active + Expandable Hidden Drinks — 100% Free!)
                    var showHiddenDrinks by remember { mutableStateOf(false) }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Drinks (${snapshot.allDrinks.size})", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { creatingNewDrink = true }) { Text("+ Add") }
                            TextButton(onClick = { showHiddenDrinks = !showHiddenDrinks }) {
                                Text(if (showHiddenDrinks) "Hide Bonus" else "Bonus (${snapshot.hiddenDrinks.size})")
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(snapshot.allDrinks, key = { it.id }) { drink ->
                            val dColor = Color(drink.colorHex)
                            val pct = (drink.hydrationFactor * 100).roundToInt()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = dColor.copy(alpha = 0.12f),
                                modifier = Modifier.clickable { editingDrink = drink }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OriginalDrinkIcon(iconKey = drink.iconKey, color = dColor, size = 18.dp)
                                    Column {
                                        Text(drink.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            when {
                                                pct > 100 -> "↑ $pct%"
                                                pct < 100 -> "↓ $pct%"
                                                else -> "= 100%"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pct > 100) Color(0xFF0D9488) else if (pct < 100) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (showHiddenDrinks && snapshot.hiddenDrinks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            snapshot.hiddenDrinks.forEach { drink ->
                                val dColor = Color(drink.colorHex)
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { editingDrink = drink },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DrinkIconBadge(iconKey = drink.iconKey, tint = dColor, size = 32.dp, iconSize = 18.dp)
                                        Text("${drink.name} (${(drink.hydrationFactor * 100).roundToInt()}%)", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    FilledTonalIconButton(
                                        onClick = { controller.setDrinkArchived(drink.id, false) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Show ${drink.name}", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // MARK: Look & Feel
        item {
            SectionTitle("Look & Feel", "how Home, your watch and the app look")
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.PhoneAndroid, Color(0xFF2B8CEE))
                        Text("Home Screen", fontWeight = FontWeight.Medium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HomeDisplayStyle.entries) { style ->
                            FilterChip(
                                selected = profile.homeDisplayStyle == style,
                                onClick = { controller.updateProfile { it.copy(homeDisplayStyle = style) } },
                                label = { Text(style.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.Contrast, accent)
                        Text("Theme & Accent", fontWeight = FontWeight.Medium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = profile.themeMode == mode,
                                onClick = { controller.updateProfile { it.copy(themeMode = mode) } },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    AccentColorSwatchRow(
                        selected = profile.accentPalette,
                        onSelect = { pal -> controller.updateProfile { it.copy(accentPalette = pal) } }
                    )

                    IconSwitchRow(Icons.Rounded.Waves, Color(0xFF06B6D4), "Liquid Tilt Physics", profile.tiltPhysicsEnabled) { enabled ->
                        controller.updateProfile { it.copy(tiltPhysicsEnabled = enabled) }
                    }
                    IconSwitchRow(Icons.Rounded.Vibration, Color(0xFF8B5CF6), "Haptic Feedback", profile.hapticsEnabled) { enabled ->
                        controller.updateProfile { it.copy(hapticsEnabled = enabled) }
                    }
                }
            }
        }

        // MARK: Units & Days
        item {
            SectionTitle("Units & Days", null)
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.Straighten, Color(0xFF2B8CEE))
                        Text("Units", fontWeight = FontWeight.Medium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(UnitSystem.entries) { u ->
                            FilterChip(
                                selected = profile.unitSystem == u,
                                onClick = { controller.updateProfile { it.copy(unitSystem = u) } },
                                label = { Text(u.name.replace("_", " ")) }
                            )
                        }
                    }
                    IconSwitchRow(Icons.Rounded.Numbers, accent, "Two Decimal Places (.00)", profile.showTwoDecimals) { enabled ->
                        controller.updateProfile { it.copy(showTwoDecimals = enabled) }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.Schedule, Color(0xFF6366F1))
                        Text(
                            "Day Reset Time: ${if (profile.dayResetHour == 0) "12:00 AM" else "${profile.dayResetHour}:00 AM"}",
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Slider(
                        value = profile.dayResetHour.toFloat(),
                        onValueChange = { hr -> controller.updateProfile { it.copy(dayResetHour = hr.roundToInt()) } },
                        valueRange = 0f..5f,
                        steps = 4
                    )
                }
            }
        }

        // MARK: Your Data
        item {
            SectionTitle("Your Data", "where your drinks are saved")
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconSwitchRow(Icons.Rounded.Favorite, Color(0xFFEF4444), "Health Connect Sync", profile.healthSyncEnabled) { enabled ->
                        if (enabled) {
                            hcPermLauncher.launch(healthConnect.requiredPermissions)
                        } else {
                            controller.updateProfile { it.copy(healthSyncEnabled = false) }
                        }
                    }
                    Text(
                        "Connects automatically with Google Health & Samsung Health via Health Connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val json = controller.store.exportBackupJson()
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(share, "Export NeerMinder Backup"))
                        }) { Text("Backup JSON") }

                        OutlinedButton(onClick = {
                            csvImportLauncher.launch(arrayOf("text/*", "text/csv"))
                        }) { Text("Import WaterMinder CSV") }
                    }
                    importStatus?.let {
                        Text(it, color = accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // MARK: Google Drive Cross-Platform Sync (Android ↔ iOS)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { showGoogleDriveDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DualToneIconBadge(Icons.Rounded.CloudSync, Color(0xFF10B981))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Google Drive Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (driveState.isConnected) "Connected • ${driveState.connectedEmail ?: "Active"}"
                            else "Sync seamlessly between Android & iOS",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // MARK: Support & Feedback (Tip Jar + Rate + Contact Us)
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showTipJarModal = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DualToneIconBadge(Icons.Rounded.Favorite, Color(0xFFEC4899))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Tip Jar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Optional support for our free AFOSS project",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val pkg = context.packageName
                                val marketIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg"))
                                val webIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                                runCatching { context.startActivity(marketIntent) }
                                    .onFailure { runCatching { context.startActivity(webIntent) } }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DualToneIconBadge(Icons.Rounded.Star, Color(0xFFFF9800))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Rate NeerMinder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "A quick rating really helps an indie AFOSS app grow!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val prefs = context.getSharedPreferences("neerminder_meta", Context.MODE_PRIVATE)
                                val installId = prefs.getString("install_verify_id", null) ?: java.util.UUID.randomUUID().toString().take(12).uppercase().also {
                                    prefs.edit().putString("install_verify_id", it).apply()
                                }
                                val body = "Hi NeerMinder team,\n\n[Share any feature idea or bug you found here]\n\n\n---\nApp: NeerMinder (Android ${android.os.Build.VERSION.RELEASE})\nVerification ID: AND-$installId\n(This unique ID is included automatically to help verify you're a real person and prevent spam/bots.)"
                                val mailto = android.net.Uri.parse(
                                    "mailto:neerminder@vibin.llc?subject=${android.net.Uri.encode("NeerMinder Feedback / Bug Report")}&body=${android.net.Uri.encode(body)}"
                                )
                                runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, mailto)) }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DualToneIconBadge(Icons.Rounded.Email, accent)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Contact Us", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Report a bug or suggest a new feature",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // MARK: About NeerMinder (App Icon + View Code + View Licenses + Replay Onboarding)
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.neerminder.android.R.drawable.ic_neerminder_app_icon),
                            contentDescription = "NeerMinder App Icon",
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("NeerMinder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("AFOSS (Agentic FOSS) • GNU GPLv3", style = MaterialTheme.typography.bodySmall, color = accent, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Free, open-source, and ad-free forever.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Vibin-LLC/NeerMinder")))
                                }
                            },
                            label = { Text("View Source", fontWeight = FontWeight.Bold) },
                            leadingIcon = {
                                Icon(
                                    painter = androidx.compose.ui.res.painterResource(com.neerminder.android.R.drawable.ic_logo_github),
                                    contentDescription = "GitHub",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                        AssistChip(
                            onClick = { showLicensesDialog = true },
                            label = { Text("View Licenses", fontWeight = FontWeight.Bold) },
                            leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }

                    HorizontalDivider()
                    TextButton(onClick = onReplayOnboarding) {
                        Text("Run Setup & Onboarding Again", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // MARK: Made by Vibin LLC (Dedicated Studio Card with Tagline)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://vibin.llc/?ref=neerminder"))
                            )
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        VibinLLCWordmark(fontSize = 18.sp)
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "Software that sets the Vibe",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Independent studio crafting free, thoughtful software.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = Color(0xFF7D3AF2).copy(alpha = 0.12f),
                        shape = CircleShape
                    ) {
                        Text(
                            "vibin.llc",
                            color = Color(0xFF7D3AF2),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
    if (showGoogleDriveDialog) {
        AlertDialog(
            onDismissRequest = { showGoogleDriveDialog = false },
            title = { Text("Google Drive Sync", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Back up your hydration logs and keep everything in sync across your Android, iPhone, and iPad devices using your Google Drive. NeerMinder uses a private space reserved just for this app and can never see or access any of your other Drive files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (driveState.isConnected) {
                        Text("Connected: ${driveState.connectedEmail ?: "Google Account"}", fontWeight = FontWeight.SemiBold)
                    }
                    driveState.statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = accent)
                    }
                }
            },
            confirmButton = {
                if (driveState.isConnected) {
                    TextButton(
                        enabled = !driveState.isSyncing,
                        onClick = { scope.launch { driveManager.syncNow(controller.store) } }
                    ) { Text(if (driveState.isSyncing) "Syncing..." else "Sync Now") }
                } else {
                    TextButton(onClick = {
                        driveManager.buildSignInIntent()?.let { intent ->
                            runCatching { context.startActivity(intent) }
                        }
                    }) { Text("Sign in with Google") }
                }
            },
            dismissButton = {
                if (driveState.isConnected) {
                    TextButton(onClick = { driveManager.signOut() }) { Text("Disconnect") }
                } else {
                    TextButton(onClick = { showGoogleDriveDialog = false }) { Text("Close") }
                }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.neerminder.shared.model.TipJarCatalog.openSourceLicenses.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(item.url)))
                                    }
                                }
                                .padding(vertical = 2.dp)
                        ) {
                            Text("${item.name} (${item.license})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Done") }
            }
        )
    }

    if (showTipJarModal) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showTipJarModal = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            TipJarScreen(accent = accent, onDismiss = { showTipJarModal = false })
        }
    }

    if (showEditNameSheet) {
        var draft by remember { mutableStateOf(profile.displayName) }
        AlertDialog(
            onDismissRequest = { showEditNameSheet = false },
            title = { Text("Your name", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) controller.updateProfile { it.copy(displayName = trimmed) }
                        showEditNameSheet = false
                    },
                    enabled = draft.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameSheet = false }) { Text("Cancel") }
            }
        )
    }

    activeMessageBucket?.let { bucket ->
        val templates = ReminderPlanner.defaultTemplatesFor(bucket)
        val disabled = reminders.disabledMessageIds.toSet()
        AlertDialog(
            onDismissRequest = { activeMessageBucket = null },
            title = {
                Text(
                    when (bucket) {
                        ReminderMessageBucket.FIRST_WATER_LEVEL -> "First Water Level"
                        ReminderMessageBucket.BELOW_WATER_LEVEL -> "Below Water Level"
                        ReminderMessageBucket.ABOVE_WATER_LEVEL -> "Above Water Level"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(templates, key = { it.id }) { item ->
                        val active = !disabled.contains(item.id)
                        val preview = ReminderPlanner.formatMessageTemplate(
                            template = item.template,
                            displayName = profile.displayName,
                            goalMl = goal.totalGoalMl,
                            currentMl = goal.totalGoalMl * 0.70,
                            expectedPercent = 100,
                            unitSystem = profile.unitSystem,
                            twoDecimals = profile.showTwoDecimals
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val next = disabled.toMutableSet()
                                if (next.contains(item.id)) next.remove(item.id) else next.add(item.id)
                                controller.updateReminderSettings(reminders.copy(disabledMessageIds = next.toList()))
                            }.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (active) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = accent)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeMessageBucket = null }) { Text("Done") }
            }
        )
    }

    if (showCharactersDialog) {
        CharacterSelectionDialog(
            snapshot = snapshot,
            onDismiss = { showCharactersDialog = false },
            onSelect = { style, charId ->
                controller.updateProfile { it.copy(homeDisplayStyle = style, selectedCharacterId = charId) }
            }
        )
    }

    if (editingDrink != null || creatingNewDrink) {
        EditDrinkTypeDialog(
            existingDrink = editingDrink,
            snapshot = snapshot,
            onDismiss = {
                editingDrink = null
                creatingNewDrink = false
            },
            onSave = { saved ->
                controller.saveCustomDrink(saved)
                editingDrink = null
                creatingNewDrink = false
            },
            onResetOrDelete = { id ->
                controller.deleteCustomDrink(id)
                editingDrink = null
                creatingNewDrink = false
            }
        )
    }

    if (showNotificationSoundsDialog) {
        val allSounds = listOf(
            "water_drop" to "Water Drop",
            "water_splash" to "Water Splash",
            "water_pour" to "Water Pour"
        )
        AlertDialog(
            onDismissRequest = { showNotificationSoundsDialog = false },
            title = { Text("Notification Sounds", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Stickers in Notifications", fontWeight = FontWeight.SemiBold)
                                Text("NeerMoji stickers in reminders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = stickersInNotifications,
                                onCheckedChange = { enabled ->
                                    stickersInNotifications = enabled
                                    soundPrefs.edit().putBoolean("stickers_in_notifications", enabled).apply()
                                }
                            )
                        }
                        HorizontalDivider()
                    }
                    items(allSounds) { (id, title) ->
                        val selected = selectedSoundId == id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSoundId = id
                                    soundPrefs.edit().putString("sound_id", id).apply()
                                    val resId = context.resources.getIdentifier("sound_$id", "raw", context.packageName)
                                    if (resId != 0) {
                                        runCatching {
                                            MediaPlayer.create(context, resId)?.apply {
                                                setOnCompletionListener { it.release() }
                                                start()
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(title, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationSoundsDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String?) {
    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IconSwitchRow(
    icon: ImageVector,
    tint: Color,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DualToneIconBadge(icon = icon, tint = tint)
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

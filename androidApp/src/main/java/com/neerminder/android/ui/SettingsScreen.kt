package com.neerminder.android.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.neerminder.android.R
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HealthConnectManager
import com.neerminder.android.services.ReminderNotificationChannels
import com.neerminder.android.sync.GoogleDriveSyncManager
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.reminders.ReminderMessageBucket
import com.neerminder.shared.reminders.ReminderPlanner
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private enum class SettingsRoute {
    HUB,
    PROFILE,
    REMINDERS,
    NOTIFICATION_SOUNDS,
    MY_CUPS,
    DRINK_TYPES,
    HOME_SCREEN,
    WEAR_OS,
    THEME,
    UNITS,
    WEEK_START,
    DAY_RESET,
    HEALTH_CONNECT,
    GOOGLE_DRIVE,
    BACKUP_EXPORT,
    ADVANCED
}

/**
 * Clean, iOS-consistent grouped Settings Hub with focused drill-down sub-screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, profile.unitSystem, twoDecimals = profile.showTwoDecimals) }

    var activeRoute by remember { mutableStateOf(SettingsRoute.HUB) }
    var showTipJarModal by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showCharactersDialog by remember { mutableStateOf(false) }
    var editingDrink by remember { mutableStateOf<DrinkType?>(null) }
    var creatingNewDrink by remember { mutableStateOf(false) }

    val driveManager = remember(context) { GoogleDriveSyncManager.get(context) }
    val driveState by driveManager.state.collectAsState()

    var hcGrantedCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(activeRoute, profile.healthSyncEnabled) {
        hcGrantedCount = healthConnect.getPermissionStatus().grantedCount
    }

    val soundPrefs = remember { context.getSharedPreferences("neerminder_sound_prefs", Context.MODE_PRIVATE) }
    var selectedSoundId by remember {
        mutableStateOf(
            soundPrefs.getString("sound_id", "water_drop")
                ?.takeIf { it in setOf("water_drop", "water_splash", "water_pour") }
                ?: "water_drop"
        )
    }
    var stickersInNotifications by remember {
        mutableStateOf(soundPrefs.getBoolean("stickers_in_notifications", true))
    }

    BackHandler(enabled = activeRoute != SettingsRoute.HUB) {
        activeRoute = SettingsRoute.HUB
    }

    AnimatedContent(
        targetState = activeRoute,
        transitionSpec = {
            if (targetState != SettingsRoute.HUB) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "settings_nav"
    ) { route ->
        when (route) {
            SettingsRoute.HUB -> SettingsHubView(
                snapshot = snapshot,
                accent = accent,
                fmt = fmt,
                selectedSoundId = selectedSoundId,
                driveConnected = driveState.isConnected,
                hcGrantedCount = hcGrantedCount,
                onNavigate = { activeRoute = it },
                onOpenTipJar = { showTipJarModal = true },
                onOpenLicenses = { showLicensesDialog = true }
            )

            SettingsRoute.HEALTH_CONNECT -> HealthConnectSettingsScreen(
                snapshot = snapshot,
                controller = controller,
                healthConnect = healthConnect,
                accent = accent,
                fmt = fmt,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.PROFILE -> ProfileSubScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                fmt = fmt,
                onBack = { activeRoute = SettingsRoute.HUB },
                onOpenCharacterPicker = { showCharactersDialog = true }
            )

            SettingsRoute.REMINDERS -> RemindersSettingsScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                fmt = fmt,
                selectedSoundName = soundDisplayName(selectedSoundId),
                onOpenSounds = { activeRoute = SettingsRoute.NOTIFICATION_SOUNDS },
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.NOTIFICATION_SOUNDS -> NotificationSoundsSubScreen(
                selectedSoundId = selectedSoundId,
                stickersEnabled = stickersInNotifications,
                accent = accent,
                onSelectSound = { id ->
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
                },
                onToggleStickers = { enabled ->
                    stickersInNotifications = enabled
                    soundPrefs.edit().putBoolean("stickers_in_notifications", enabled).apply()
                },
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.MY_CUPS -> MyCupsSubScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                fmt = fmt,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.DRINK_TYPES -> DrinkTypesSubScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                onEditDrink = { editingDrink = it },
                onCreateDrink = { creatingNewDrink = true },
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.HOME_SCREEN -> HomeScreenSettingsScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                onOpenCharacters = { showCharactersDialog = true },
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.WEAR_OS -> WearOsSettingsScreen(
                snapshot = snapshot,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.THEME -> ThemeSubScreen(
                profile = profile,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.UNITS -> UnitsSubScreen(
                profile = profile,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.WEEK_START -> WeekStartSubScreen(
                profile = profile,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.DAY_RESET -> DayResetSubScreen(
                profile = profile,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.GOOGLE_DRIVE -> GoogleDriveSubScreen(
                driveManager = driveManager,
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.BACKUP_EXPORT -> BackupExportSubScreen(
                controller = controller,
                accent = accent,
                onBack = { activeRoute = SettingsRoute.HUB }
            )

            SettingsRoute.ADVANCED -> AdvancedSubScreen(
                profile = profile,
                controller = controller,
                accent = accent,
                fmt = fmt,
                onReplayOnboarding = {
                    activeRoute = SettingsRoute.HUB
                    onReplayOnboarding()
                },
                onBack = { activeRoute = SettingsRoute.HUB }
            )
        }
    }

    if (showTipJarModal) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showTipJarModal = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            TipJarScreen(accent = accent, onDismiss = { showTipJarModal = false })
        }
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

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Licenses", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(TipJarCatalog.openSourceLicenses) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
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
}

// ============================================================================
// MAIN SETTINGS HUB (Matches iOS SettingsView.swift grouped sections & rows)
// ============================================================================

@Composable
private fun SettingsHubView(
    snapshot: NeerMinderSnapshot,
    accent: Color,
    fmt: (Double) -> String,
    selectedSoundId: String,
    driveConnected: Boolean,
    hcGrantedCount: Int,
    onNavigate: (SettingsRoute) -> Unit,
    onOpenTipJar: () -> Unit,
    onOpenLicenses: () -> Unit
) {
    val context = LocalContext.current
    val profile = snapshot.profile
    val reminders = snapshot.reminderSettings
    val goal = snapshot.goalBreakdown

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        // MARK: Profile
        item {
            SettingsSection(title = "Profile", subtitle = "adjust daily goal and more") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(SettingsRoute.PROFILE) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TiltLiquidVessel(
                        progress = snapshot.todaySummary.progressRatio,
                        style = profile.homeDisplayStyle,
                        silhouette = profile.silhouetteVariant,
                        characterId = profile.selectedCharacterId,
                        segments = snapshot.todaySummary.segments,
                        accentColor = accent,
                        tiltAngle = 0f,
                        splashEnergy = 0f,
                        modifier = Modifier.width(42.dp).height(64.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Daily Goal: ${fmt(goal.totalGoalMl)}", color = accent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (goal.isManualOverride) "Manual Goal" else "Recommended Goal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // MARK: Reminders & Drinks
        item {
            SettingsSection(title = "Reminders & Drinks", subtitle = "what reminds you, and what you log") {
                SettingsNavRow(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = Color(0xFF2B8CEE),
                    title = "Reminders",
                    value = if (reminders.enabled) reminderModeLabel(reminders.mode) else "Off",
                    onClick = { onNavigate(SettingsRoute.REMINDERS) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.VolumeUp,
                    tint = Color(0xFF0EA5E9),
                    title = "Notification Sounds",
                    value = soundDisplayName(selectedSoundId),
                    onClick = { onNavigate(SettingsRoute.NOTIFICATION_SOUNDS) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.LocalCafe,
                    tint = Color(0xFF06B6D4),
                    title = "My Cups",
                    value = "${snapshot.cups.size}",
                    onClick = { onNavigate(SettingsRoute.MY_CUPS) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.LocalBar,
                    tint = Color(0xFF6366F1),
                    title = "Drink Types",
                    value = "${snapshot.allDrinks.size}",
                    onClick = { onNavigate(SettingsRoute.DRINK_TYPES) }
                )
            }
        }

        // MARK: Look & Feel
        item {
            SettingsSection(title = "Look & Feel", subtitle = "how Home, your watch and the app look") {
                SettingsNavRow(
                    icon = Icons.Rounded.PhoneAndroid,
                    tint = Color(0xFF2B8CEE),
                    title = "Home Screen",
                    value = displayStyleLabel(profile.homeDisplayStyle),
                    onClick = { onNavigate(SettingsRoute.HOME_SCREEN) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.Watch,
                    tint = Color(0xFF6366F1),
                    title = "Wear OS Watch",
                    value = null,
                    onClick = { onNavigate(SettingsRoute.WEAR_OS) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.Contrast,
                    tint = accent,
                    title = "Theme & Accent",
                    value = "${themeModeLabel(profile.themeMode)} • ${accentDisplayName(profile.accentPalette)}",
                    onClick = { onNavigate(SettingsRoute.THEME) }
                )
            }
        }

        // MARK: Units & Days
        item {
            SettingsSection(title = "Units & Days", subtitle = null) {
                SettingsNavRow(
                    icon = Icons.Rounded.Straighten,
                    tint = Color(0xFF2B8CEE),
                    title = "Units",
                    value = unitSummaryLabel(profile.unitSystem, profile.useMetricWeightKg),
                    onClick = { onNavigate(SettingsRoute.UNITS) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.CalendarMonth,
                    tint = Color(0xFF14B8A6),
                    title = "Week Start",
                    value = weekdayName(profile.weekStartDayOfWeek),
                    onClick = { onNavigate(SettingsRoute.WEEK_START) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.Schedule,
                    tint = Color(0xFF6366F1),
                    title = "Day Reset Time",
                    value = if (profile.dayResetHour == 0) "12:00 AM" else "${profile.dayResetHour}:00 AM",
                    onClick = { onNavigate(SettingsRoute.DAY_RESET) }
                )
            }
        }

        // MARK: Your Data
        item {
            SettingsSection(title = "Your Data", subtitle = "where your drinks are saved") {
                SettingsNavRow(
                    icon = Icons.Rounded.Favorite,
                    tint = Color(0xFFEF4444),
                    title = "Health Connect",
                    value = when {
                        profile.healthSyncEnabled && hcGrantedCount > 0 -> "On ($hcGrantedCount/5)"
                        profile.healthSyncEnabled -> "Setup"
                        else -> "Off"
                    },
                    onClick = { onNavigate(SettingsRoute.HEALTH_CONNECT) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.CloudSync,
                    tint = Color(0xFF10B981),
                    title = "Google Drive Sync",
                    value = if (driveConnected) "On" else "Off",
                    onClick = { onNavigate(SettingsRoute.GOOGLE_DRIVE) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.SaveAlt,
                    tint = Color(0xFF2B8CEE),
                    title = "Backup & Export",
                    value = null,
                    onClick = { onNavigate(SettingsRoute.BACKUP_EXPORT) }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.Build,
                    tint = Color(0xFF64748B),
                    title = "Advanced",
                    value = null,
                    onClick = { onNavigate(SettingsRoute.ADVANCED) }
                )
            }
        }

        // MARK: Support & Feedback
        item {
            SettingsSection(title = "Support & Feedback", subtitle = null) {
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.Favorite,
                    tint = Color(0xFFEC4899),
                    title = "Tip Jar",
                    subtitle = "Optional support for our free AFOSS project",
                    onClick = onOpenTipJar
                )
                SettingsRowDivider()
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.Star,
                    tint = Color(0xFFF59E0B),
                    title = "Rate NeerMinder",
                    subtitle = "A quick rating really helps an indie AFOSS app grow!",
                    onClick = {
                        val pkg = context.packageName
                        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                        runCatching { context.startActivity(marketIntent) }
                            .onFailure { runCatching { context.startActivity(webIntent) } }
                    }
                )
                SettingsRowDivider()
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.Email,
                    tint = accent,
                    title = "Contact Us",
                    subtitle = "Report a bug or suggest a new feature",
                    onClick = {
                        val prefs = context.getSharedPreferences("neerminder_meta", Context.MODE_PRIVATE)
                        val installId = prefs.getString("install_verify_id", null)
                            ?: UUID.randomUUID().toString().take(12).uppercase().also {
                                prefs.edit().putString("install_verify_id", it).apply()
                            }
                        val body = "Hi NeerMinder team,\n\n[Share any feature idea or bug you found here]\n\n\n---\nApp: NeerMinder (Android ${Build.VERSION.RELEASE})\nVerification ID: AND-$installId\n(This unique ID is included automatically to help verify you're a real person and prevent spam/bots.)"
                        val mailto = Uri.parse(
                            "mailto:neerminder@vibin.llc?subject=${Uri.encode("NeerMinder Feedback / Bug Report")}&body=${Uri.encode(body)}"
                        )
                        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, mailto)) }
                    }
                )
            }
        }

        // MARK: About NeerMinder
        item {
            SettingsSection(title = "About NeerMinder", subtitle = null) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_neerminder_app_icon),
                            contentDescription = "NeerMinder App Icon",
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Vibin-LLC/NeerMinder")))
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_logo_github),
                                contentDescription = "GitHub",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("View Source", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onOpenLicenses,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View Licenses", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // MARK: Vibin LLC Dedicated Studio Card
        item {
            SettingsCard(
                modifier = Modifier.clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://vibin.llc/?ref=neerminder")))
                    }
                }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        VibinLLCWordmark(fontSize = 18.sp)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Software that sets the Vibe", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Independent studio crafting free, thoughtful software.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(color = Color(0xFF7D3AF2).copy(alpha = 0.12f), shape = CircleShape) {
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

        item { Spacer(Modifier.height(10.dp)) }
    }
}

// ============================================================================
// SUB-SCREEN 1: PROFILE & DAILY GOAL (With clean WeightStepperEditor!)
// ============================================================================

@Composable
private fun ProfileSubScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    fmt: (Double) -> String,
    onBack: () -> Unit,
    onOpenCharacterPicker: () -> Unit
) {
    val profile = snapshot.profile
    val goal = snapshot.goalBreakdown
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showManualGoalDialog by remember { mutableStateOf(false) }

    SettingsSubScaffold(title = "Profile", onBack = onBack) {
        // Character + Name Card
        item {
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TiltLiquidVessel(
                            progress = snapshot.todaySummary.progressRatio,
                            style = profile.homeDisplayStyle,
                            silhouette = profile.silhouetteVariant,
                            characterId = profile.selectedCharacterId,
                            segments = snapshot.todaySummary.segments,
                            accentColor = accent,
                            tiltAngle = 0f,
                            splashEnergy = 0f,
                            modifier = Modifier.width(46.dp).height(70.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Daily Goal: ${fmt(goal.totalGoalMl)}", color = accent, fontWeight = FontWeight.SemiBold)
                        }
                        FilledTonalButton(
                            onClick = onOpenCharacterPicker,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accent.copy(alpha = 0.14f),
                                contentColor = accent
                            )
                        ) {
                            Text("Character", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showEditNameDialog = true }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Name", fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(profile.displayName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit name", tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showManualGoalDialog = true }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Daily Goal", fontWeight = FontWeight.Medium)
                            Text(
                                if (goal.isManualOverride) "Manual override active" else "Auto-calculated from profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(fmt(goal.totalGoalMl), fontWeight = FontWeight.Bold, color = accent)
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Transparent Daily Goal Breakdown (shows Weight Base + Activity + Climate + Health Connect Workout Boost)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    val dyn = snapshot.dynamicGoalContext
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Goal Breakdown",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (goal.isManualOverride) "Manual Base Goal" else "Base (Weight & Profile)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(fmt(goal.baseGoalMl), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                        if (goal.activityBoostMl > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Activity Level", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("+${fmt(goal.activityBoostMl)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (goal.climateBoostMl > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Climate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("+${fmt(goal.climateBoostMl)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (goal.lifeStageBoostMl > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Life Stage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("+${fmt(goal.lifeStageBoostMl)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Workouts & Active Calories",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "${dyn.workoutMinutesToday} min • ${dyn.activeCaloriesBurnedToday.roundToInt()} kcal via Health Connect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                )
                            }
                            Text(
                                "+${fmt(goal.workoutBoostMl)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (goal.workoutBoostMl > 0.0) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Weight Section (Clean Textbox + -/+ Stepper + Unit Toggle — NO SLIDER!)
        item {
            SettingsSection(title = "Weight", subtitle = "used to compute your daily target") {
                Column(modifier = Modifier.padding(16.dp)) {
                    WeightStepperEditor(
                        weightKg = profile.weightKg,
                        useMetricKg = profile.useMetricWeightKg,
                        accent = accent,
                        onWeightKgChange = { kg -> controller.updateProfile { it.copy(weightKg = kg) } },
                        onUseMetricChange = { metric -> controller.updateProfile { it.copy(useMetricWeightKg = metric) } }
                    )
                }
            }
        }

        // Biological Sex & Life Stage
        item {
            SettingsSection(title = "Biological Sex", subtitle = null) {
                data class SexChoice(val bio: BiologicalProfile, val stage: LifeStageAdjustment, val label: String, val emoji: String)
                val items = listOf(
                    SexChoice(BiologicalProfile.MALE, LifeStageAdjustment.NONE, "Male", "🧍‍♂️"),
                    SexChoice(BiologicalProfile.FEMALE, LifeStageAdjustment.NONE, "Female", "🧍‍♀️"),
                    SexChoice(BiologicalProfile.FEMALE, LifeStageAdjustment.PREGNANT, "Female: Pregnant", "🤰"),
                    SexChoice(BiologicalProfile.FEMALE, LifeStageAdjustment.BREASTFEEDING, "Female: Breastfeeding", "🤱"),
                    SexChoice(BiologicalProfile.OTHER, LifeStageAdjustment.NONE, "Other / Prefer Not to Say", "🧑")
                )
                items.forEachIndexed { idx, item ->
                    val selected = profile.biologicalProfile == item.bio && profile.lifeStage == item.stage
                    if (idx > 0) SettingsRowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.updateProfile { current ->
                                    val resolvedChar = AndroidAssetCatalog.resolvedCharacterId(
                                        currentCharacterId = current.selectedCharacterId,
                                        biologicalProfile = item.bio,
                                        activityLevel = current.activityLevel
                                    )
                                    current.copy(
                                        biologicalProfile = item.bio,
                                        lifeStage = item.stage,
                                        selectedCharacterId = resolvedChar
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(item.emoji, fontSize = 24.sp)
                        Text(
                            item.label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent)
                        }
                    }
                }
            }
        }

        // Activity Level (full untruncated descriptions + smart default character update)
        item {
            SettingsSection(title = "Activity Level", subtitle = null) {
                data class ActivityChoice(
                    val level: ActivityLevel,
                    val title: String,
                    val description: String,
                    val icon: androidx.compose.ui.graphics.vector.ImageVector
                )
                val levels = listOf(
                    ActivityChoice(ActivityLevel.SEDENTARY, "Sedentary", "Less than 30 minutes a day of intentional exercise", Icons.Rounded.SelfImprovement),
                    ActivityChoice(ActivityLevel.LIGHT, "Light Activity", "You do intentional exercise every day for at least 30 minutes", Icons.Rounded.DirectionsWalk),
                    ActivityChoice(ActivityLevel.MODERATE, "Moderately Active", "Exercise every day equivalent to walking for at least 1 hour 45 minutes", Icons.Rounded.DirectionsRun),
                    ActivityChoice(ActivityLevel.ACTIVE, "Very Active", "Exercise every day equivalent to briskly walking for at least 4 hours", Icons.Rounded.FitnessCenter),
                    ActivityChoice(ActivityLevel.ATHLETE, "Athlete", "Intense daily training or endurance workouts", Icons.Rounded.EmojiEvents)
                )
                levels.forEachIndexed { idx, choice ->
                    val selected = profile.activityLevel == choice.level
                    if (idx > 0) SettingsRowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.updateProfile { current ->
                                    val resolvedChar = AndroidAssetCatalog.resolvedCharacterId(
                                        currentCharacterId = current.selectedCharacterId,
                                        biologicalProfile = current.biologicalProfile,
                                        activityLevel = choice.level
                                    )
                                    current.copy(
                                        activityLevel = choice.level,
                                        selectedCharacterId = resolvedChar
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DualToneIconBadge(
                            icon = choice.icon,
                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 34.dp,
                            iconSize = 18.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                choice.title,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                choice.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent)
                        }
                    }
                }
            }
        }

        // Climate
        item {
            SettingsSection(title = "Climate / Weather", subtitle = null) {
                val climates = listOf(
                    Triple(ClimateCondition.COOL, "Cold", Icons.Rounded.AcUnit),
                    Triple(ClimateCondition.TEMPERATE, "Temperate", Icons.Rounded.WbCloudy),
                    Triple(ClimateCondition.WARM, "Warm", Icons.Rounded.LightMode),
                    Triple(ClimateCondition.HOT, "Hot", Icons.Rounded.WbSunny)
                )
                climates.forEachIndexed { idx, (cond, title, icon) ->
                    val selected = profile.climateCondition == cond
                    if (idx > 0) SettingsRowDivider()
                    SettingsCheckRow(
                        icon = icon,
                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = title,
                        selected = selected,
                        accent = accent
                    ) {
                        controller.updateProfile { it.copy(climateCondition = cond) }
                    }
                }
            }
        }
    }

    if (showEditNameDialog) {
        var draft by remember { mutableStateOf(profile.displayName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Your Name", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draft.trim()
                        if (trimmed.isNotEmpty()) controller.updateProfile { it.copy(displayName = trimmed) }
                        showEditNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    enabled = draft.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showManualGoalDialog) {
        val currentDisplay = HydrationCalculator.toDisplayVolume(goal.totalGoalMl, profile.unitSystem)
        var draftGoal by remember {
            mutableStateOf(
                if (profile.unitSystem == UnitSystem.METRIC_L) String.format(Locale.US, "%.2f", currentDisplay)
                else currentDisplay.roundToInt().toString()
            )
        }
        val unitLbl = HydrationCalculator.unitLabel(profile.unitSystem)
        AlertDialog(
            onDismissRequest = { showManualGoalDialog = false },
            title = { Text("Daily Hydration Goal", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftGoal,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1 && clean.length <= 6) draftGoal = clean
                        },
                        label = { Text("Target ($unitLbl)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (goal.isManualOverride) {
                        TextButton(onClick = {
                            controller.updateProfile { it.copy(manualGoalMl = null) }
                            showManualGoalDialog = false
                        }) {
                            Text("Reset to Recommended Goal", color = accent)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = draftGoal.toDoubleOrNull()
                        if (parsed != null && parsed > 0) {
                            val ml = HydrationCalculator.fromDisplayVolume(parsed, profile.unitSystem).coerceIn(500.0, 8000.0)
                            controller.updateProfile { it.copy(manualGoalMl = ml) }
                        }
                        showManualGoalDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showManualGoalDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// ============================================================================
// SUB-SCREEN 2: REMINDERS
// ============================================================================

@Composable
private fun RemindersSubScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    fmt: (Double) -> String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val reminders = snapshot.reminderSettings
    val profile = snapshot.profile
    val goal = snapshot.goalBreakdown
    var activeMessageBucket by remember { mutableStateOf<ReminderMessageBucket?>(null) }

    SettingsSubScaffold(title = "Reminders", onBack = onBack) {
        item {
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = accent,
                    title = "Enable Reminders",
                    subtitle = "Smart hydration nudges throughout the day",
                    checked = reminders.enabled,
                    onCheckedChange = { enabled ->
                        controller.updateReminderSettings(reminders.copy(enabled = enabled))
                        ReminderNotificationChannels.scheduleSmartReminders(context)
                    }
                )
            }
        }

        item {
            SettingsSection(title = "Reminder Mode", subtitle = null) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ReminderMode.FIXED_TIMES to "Set Times",
                            ReminderMode.INTERVAL to "Interval",
                            ReminderMode.SMART_ADAPTIVE to "Water Level"
                        ).forEach { (mode, label) ->
                            val selected = reminders.mode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent else Color.Transparent)
                                    .clickable {
                                        controller.updateReminderSettings(reminders.copy(mode = mode))
                                        ReminderNotificationChannels.scheduleSmartReminders(context)
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    when (reminders.mode) {
                        ReminderMode.INTERVAL -> {
                            Text("Remind me every", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }

                        ReminderMode.SMART_ADAPTIVE -> {
                            val cps = ReminderPlanner.computeWaterLevelCheckpoints(reminders, goal.totalGoalMl)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Daily Checkpoints: ${reminders.waterLevelCheckpointCount}", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            val next = (reminders.waterLevelCheckpointCount - 1).coerceAtLeast(2)
                                            controller.updateReminderSettings(reminders.copy(waterLevelCheckpointCount = next))
                                            ReminderNotificationChannels.scheduleSmartReminders(context)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) { Icon(Icons.Rounded.Remove, contentDescription = "Fewer", modifier = Modifier.size(16.dp)) }
                                    FilledTonalIconButton(
                                        onClick = {
                                            val next = (reminders.waterLevelCheckpointCount + 1).coerceAtMost(16)
                                            controller.updateReminderSettings(reminders.copy(waterLevelCheckpointCount = next))
                                            ReminderNotificationChannels.scheduleSmartReminders(context)
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) { Icon(Icons.Rounded.Add, contentDescription = "More", modifier = Modifier.size(16.dp)) }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(cps, key = { it.index }) { cp ->
                                    val hr = (cp.minutesFromMidnight / 60) % 24
                                    val mn = cp.minutesFromMidnight % 60
                                    val h12 = if (hr % 12 == 0) 12 else hr % 12
                                    val ampm = if (hr >= 12) "PM" else "AM"
                                    Surface(shape = RoundedCornerShape(12.dp), color = accent.copy(alpha = 0.11f)) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text(String.format("%d:%02d %s", h12, mn, ampm), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            Text("${cp.targetPercent}% · ${fmt(cp.targetMl)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        ReminderMode.FIXED_TIMES -> {
                            Text(
                                "Scheduled daily reminders from ${formatHour(reminders.startHour)} to ${formatHour(reminders.endHour)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSection(title = "Behavior & Messages", subtitle = null) {
                SettingsToggleRow(
                    icon = Icons.Rounded.CheckCircle,
                    tint = Color(0xFF10B981),
                    title = if (reminders.mode == ReminderMode.SMART_ADAPTIVE) "Skip When On Track" else "Pause When Goal Reached",
                    subtitle = null,
                    checked = reminders.pauseWhenGoalReached,
                    onCheckedChange = { pause ->
                        controller.updateReminderSettings(reminders.copy(pauseWhenGoalReached = pause))
                        ReminderNotificationChannels.scheduleSmartReminders(context)
                    }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.ChatBubble,
                    tint = accent,
                    title = "First Water Level Messages",
                    value = null,
                    onClick = { activeMessageBucket = ReminderMessageBucket.FIRST_WATER_LEVEL }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    tint = Color(0xFFF59E0B),
                    title = "Below Water Level Messages",
                    value = null,
                    onClick = { activeMessageBucket = ReminderMessageBucket.BELOW_WATER_LEVEL }
                )
                SettingsRowDivider()
                SettingsNavRow(
                    icon = Icons.Rounded.Celebration,
                    tint = Color(0xFF10B981),
                    title = "Above Water Level Messages",
                    value = null,
                    onClick = { activeMessageBucket = ReminderMessageBucket.ABOVE_WATER_LEVEL }
                )
            }
        }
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
}

// ============================================================================
// SUB-SCREEN 3: NOTIFICATION SOUNDS
// ============================================================================

@Composable
private fun NotificationSoundsSubScreen(
    selectedSoundId: String,
    stickersEnabled: Boolean,
    accent: Color,
    onSelectSound: (String) -> Unit,
    onToggleStickers: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val allSounds = listOf(
        "water_drop" to "Water Drop",
        "water_splash" to "Water Splash",
        "water_pour" to "Water Pour"
    )
    SettingsSubScaffold(title = "Notification Sounds", onBack = onBack) {
        item {
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.EmojiEmotions,
                    tint = Color(0xFFEC4899),
                    title = "Stickers in Notifications",
                    subtitle = "Show NeerMoji artwork in reminder alerts",
                    checked = stickersEnabled,
                    onCheckedChange = onToggleStickers
                )
            }
        }
        item {
            SettingsSection(title = "Sound Effect", subtitle = "tap to preview") {
                allSounds.forEachIndexed { idx, (id, title) ->
                    if (idx > 0) SettingsRowDivider()
                    SettingsCheckRow(
                        icon = Icons.Rounded.VolumeUp,
                        tint = if (selectedSoundId == id) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = title,
                        selected = selectedSoundId == id,
                        accent = accent
                    ) { onSelectSound(id) }
                }
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 4: MY CUPS
// ============================================================================

@Composable
private fun MyCupsSubScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    fmt: (Double) -> String,
    onBack: () -> Unit
) {
    var editingCup by remember { mutableStateOf<CupPreset?>(null) }
    var addingNewCup by remember { mutableStateOf(false) }

    SettingsSubScaffold(
        title = "My Cups",
        onBack = onBack,
        actions = {
            IconButton(onClick = { addingNewCup = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add cup", tint = accent)
            }
        }
    ) {
        item {
            Text(
                "Your top 4 cups appear around the + quick-add button on the Home screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            SettingsCard {
                snapshot.cups.forEachIndexed { idx, cup ->
                    if (idx > 0) SettingsRowDivider()
                    val drink = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snapshot.allDrinks)
                    val color = Color(drink.colorHex)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCup = cup }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DrinkIconBadge(iconKey = cup.iconKey, tint = color, size = 36.dp, iconSize = 20.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cup.name, fontWeight = FontWeight.SemiBold)
                            Text("${drink.name} • ${fmt(cup.volumeMl)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (snapshot.cups.size > 1) {
                            IconButton(onClick = { controller.deleteCupPreset(cup.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove cup", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingCup != null || addingNewCup) {
        val current = editingCup
        val unitSystem = snapshot.profile.unitSystem
        val unitLbl = HydrationCalculator.unitLabel(unitSystem)
        var name by remember(current?.id) { mutableStateOf(current?.name ?: "Bottle") }
        var volumeText by remember(current?.id) {
            val initMl = current?.volumeMl ?: 355.0
            val disp = HydrationCalculator.toDisplayVolume(initMl, unitSystem)
            mutableStateOf(
                if (unitSystem == UnitSystem.METRIC_L) String.format(Locale.US, "%.2f", disp)
                else disp.roundToInt().toString()
            )
        }
        var drinkId by remember(current?.id) { mutableStateOf(current?.defaultDrinkTypeId ?: "water") }

        AlertDialog(
            onDismissRequest = { editingCup = null; addingNewCup = false },
            title = { Text(if (current == null) "Add Quick Cup" else "Edit Quick Cup", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Cup Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = volumeText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1 && clean.length <= 6) volumeText = clean
                        },
                        label = { Text("Amount ($unitLbl)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(snapshot.allDrinks.take(10), key = { it.id }) { d ->
                            FilterChip(
                                selected = drinkId == d.id,
                                onClick = { drinkId = d.id },
                                label = { Text(d.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dispVal = volumeText.toDoubleOrNull() ?: 0.0
                        if (dispVal > 0 && name.isNotBlank()) {
                            val ml = HydrationCalculator.fromDisplayVolume(dispVal, unitSystem).coerceIn(15.0, 3000.0)
                            val drink = DefaultCatalog.findDrink(drinkId, snapshot.allDrinks)
                            val updated = CupPreset(
                                id = current?.id ?: "cup_${System.currentTimeMillis()}",
                                name = name.trim(),
                                volumeMl = ml,
                                iconKey = drink.iconKey,
                                defaultDrinkTypeId = drink.id,
                                sortOrder = current?.sortOrder ?: snapshot.cups.size
                            )
                            controller.saveCupPreset(updated)
                        }
                        editingCup = null
                        addingNewCup = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingCup = null; addingNewCup = false }) { Text("Cancel") }
            }
        )
    }
}

// ============================================================================
// SUB-SCREEN 5: DRINK TYPES
// ============================================================================

@Composable
private fun DrinkTypesSubScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    onEditDrink: (DrinkType) -> Unit,
    onCreateDrink: () -> Unit,
    onBack: () -> Unit
) {
    SettingsSubScaffold(
        title = "Drink Types",
        onBack = onBack,
        actions = {
            IconButton(onClick = onCreateDrink) {
                Icon(Icons.Rounded.Add, contentDescription = "Create drink", tint = accent)
            }
        }
    ) {
        item {
            SettingsSection(title = "Active Drinks (${snapshot.allDrinks.size})", subtitle = "tap any drink to customize icon, color & hydration %") {
                snapshot.allDrinks.forEachIndexed { idx, drink ->
                    if (idx > 0) SettingsRowDivider()
                    val dColor = Color(drink.colorHex)
                    val pct = (drink.hydrationFactor * 100).roundToInt()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditDrink(drink) }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DrinkIconBadge(iconKey = drink.iconKey, tint = dColor, size = 36.dp, iconSize = 20.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(drink.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Hydration: $pct%",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pct > 100) Color(0xFF0D9488) else if (pct < 100) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (snapshot.hiddenDrinks.isNotEmpty()) {
            item {
                SettingsSection(title = "Bonus Drinks (${snapshot.hiddenDrinks.size})", subtitle = "tap + to add to your active list") {
                    snapshot.hiddenDrinks.forEachIndexed { idx, drink ->
                        if (idx > 0) SettingsRowDivider()
                        val dColor = Color(drink.colorHex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditDrink(drink) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DrinkIconBadge(iconKey = drink.iconKey, tint = dColor, size = 34.dp, iconSize = 18.dp)
                            Text(
                                "${drink.name} (${(drink.hydrationFactor * 100).roundToInt()}%)",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Medium
                            )
                            FilledTonalIconButton(
                                onClick = { controller.setDrinkArchived(drink.id, false) },
                                modifier = Modifier.size(34.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = accent.copy(alpha = 0.14f),
                                    contentColor = accent
                                )
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Show ${drink.name}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 6: HOME SCREEN
// ============================================================================

@Composable
private fun HomeScreenSubScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    onOpenCharacters: () -> Unit,
    onBack: () -> Unit
) {
    val profile = snapshot.profile
    SettingsSubScaffold(title = "Home Screen", onBack = onBack) {
        item {
            SettingsSection(title = "Display Style", subtitle = null) {
                SettingsNavRow(
                    icon = Icons.Rounded.Person,
                    tint = accent,
                    title = "Characters & Vessels",
                    value = AndroidAssetCatalog.character(profile.selectedCharacterId).name,
                    onClick = onOpenCharacters
                )
                SettingsRowDivider()
                HomeDisplayStyle.entries.forEachIndexed { idx, style ->
                    if (idx > 0) SettingsRowDivider()
                    val selected = profile.homeDisplayStyle == style
                    SettingsCheckRow(
                        icon = Icons.Rounded.WaterDrop,
                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = displayStyleLabel(style),
                        selected = selected,
                        accent = accent
                    ) {
                        controller.updateProfile { it.copy(homeDisplayStyle = style) }
                    }
                }
            }
        }
        item {
            SettingsSection(title = "Motion & Haptics", subtitle = null) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Waves,
                    tint = Color(0xFF06B6D4),
                    title = "Water Fill Tilt",
                    subtitle = "Liquid responds smoothly as you tilt your phone",
                    checked = profile.tiltPhysicsEnabled,
                    onCheckedChange = { enabled -> controller.updateProfile { it.copy(tiltPhysicsEnabled = enabled) } }
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.Vibration,
                    tint = Color(0xFF6366F1),
                    title = "Haptic Feedback",
                    subtitle = "Tactile taps & splash feel when logging drinks",
                    checked = profile.hapticsEnabled,
                    onCheckedChange = { enabled -> controller.updateProfile { it.copy(hapticsEnabled = enabled) } }
                )
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 7: THEME & ACCENT COLOR
// ============================================================================

@Composable
private fun ThemeSubScreen(
    profile: UserProfile,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    SettingsSubScaffold(title = "Theme & Accent", onBack = onBack) {
        item {
            SettingsSection(title = "Appearance", subtitle = null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = profile.themeMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accent else Color.Transparent)
                                .clickable { controller.updateProfile { it.copy(themeMode = mode) } }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                themeModeLabel(mode),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSection(title = "Accent Color", subtitle = "updates liquid glow, charts, buttons & widgets") {
                Column(modifier = Modifier.padding(14.dp)) {
                    AccentColorPaletteGrid(
                        selected = profile.accentPalette,
                        onSelect = { pal -> controller.updateProfile { it.copy(accentPalette = pal) } },
                        columns = 3
                    )
                }
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 8: UNITS
// ============================================================================

@Composable
private fun UnitsSubScreen(
    profile: UserProfile,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    SettingsSubScaffold(title = "Units", onBack = onBack) {
        item {
            SettingsSection(title = "Drink Volume Units", subtitle = null) {
                val units = listOf(
                    UnitSystem.US_OZ to "US Fluid Ounces (oz)",
                    UnitSystem.UK_OZ to "UK Fluid Ounces (uk oz)",
                    UnitSystem.METRIC_ML to "Milliliters (mL)",
                    UnitSystem.METRIC_L to "Liters (L)",
                    UnitSystem.US_PT to "US Pints (pt)"
                )
                units.forEachIndexed { idx, (unit, label) ->
                    if (idx > 0) SettingsRowDivider()
                    SettingsCheckRow(
                        icon = Icons.Rounded.Straighten,
                        tint = if (profile.unitSystem == unit) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = label,
                        selected = profile.unitSystem == unit,
                        accent = accent
                    ) { controller.updateProfile { it.copy(unitSystem = unit) } }
                }
            }
        }
        item {
            SettingsSection(title = "Weight & Precision", subtitle = null) {
                SettingsToggleRow(
                    icon = Icons.Rounded.MonitorWeight,
                    tint = Color(0xFF0EA5E9),
                    title = "Metric Weight (kg)",
                    subtitle = if (profile.useMetricWeightKg) "Using kilograms (kg)" else "Using pounds (lbs)",
                    checked = profile.useMetricWeightKg,
                    onCheckedChange = { metric -> controller.updateProfile { it.copy(useMetricWeightKg = metric) } }
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    icon = Icons.Rounded.Numbers,
                    tint = accent,
                    title = "Two Decimal Places (.00)",
                    subtitle = null,
                    checked = profile.showTwoDecimals,
                    onCheckedChange = { enabled -> controller.updateProfile { it.copy(showTwoDecimals = enabled) } }
                )
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 9 & 10: WEEK START & DAY RESET TIME
// ============================================================================

@Composable
private fun WeekStartSubScreen(
    profile: UserProfile,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    SettingsSubScaffold(title = "Week Start", onBack = onBack) {
        item {
            SettingsSection(title = "First Day of Week", subtitle = "used in History weekly charts") {
                val days = listOf(7, 1, 2, 3, 4, 5, 6)
                days.forEachIndexed { idx, isoDay ->
                    if (idx > 0) SettingsRowDivider()
                    SettingsCheckRow(
                        icon = Icons.Rounded.CalendarMonth,
                        tint = if (profile.weekStartDayOfWeek == isoDay) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = weekdayName(isoDay),
                        selected = profile.weekStartDayOfWeek == isoDay,
                        accent = accent
                    ) { controller.updateProfile { it.copy(weekStartDayOfWeek = isoDay) } }
                }
            }
        }
    }
}

@Composable
private fun DayResetSubScreen(
    profile: UserProfile,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    SettingsSubScaffold(title = "Day Reset Time", onBack = onBack) {
        item {
            SettingsSection(title = "New Hydration Day Starts At", subtitle = "helpful for night owls") {
                (0..5).forEach { hr ->
                    if (hr > 0) SettingsRowDivider()
                    val label = if (hr == 0) "12:00 AM (Midnight)" else "$hr:00 AM"
                    SettingsCheckRow(
                        icon = Icons.Rounded.Schedule,
                        tint = if (profile.dayResetHour == hr) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = label,
                        selected = profile.dayResetHour == hr,
                        accent = accent
                    ) { controller.updateProfile { it.copy(dayResetHour = hr) } }
                }
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 11: GOOGLE DRIVE SYNC
// ============================================================================

@Composable
private fun GoogleDriveSubScreen(
    driveManager: GoogleDriveSyncManager,
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val driveState by driveManager.state.collectAsState()

    SettingsSubScaffold(title = "Google Drive Sync", onBack = onBack) {
        item {
            SettingsCard {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DualToneIconBadge(Icons.Rounded.CloudSync, Color(0xFF10B981), size = 44.dp, iconSize = 22.dp)
                        Column {
                            Text("Cross-Platform Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (driveState.isConnected) "Connected • ${driveState.connectedEmail ?: "Google Account"}"
                                else "Not connected",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (driveState.isConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        "Back up your hydration logs and keep everything in sync across Android, iPhone, and iPad using your Google Drive. NeerMinder only accesses its own private app space and can never see your other Drive files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    driveState.statusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.SemiBold)
                    }

                    if (driveState.isConnected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                enabled = !driveState.isSyncing,
                                onClick = { scope.launch { driveManager.syncNow(controller.store) } },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                shape = CircleShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (driveState.isSyncing) "Syncing..." else "Sync Now", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { driveManager.signOut() },
                                shape = CircleShape
                            ) { Text("Disconnect") }
                        }
                    } else {
                        Button(
                            onClick = {
                                driveManager.buildSignInIntent()?.let { intent ->
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sign in with Google", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 12: BACKUP & EXPORT
// ============================================================================

@Composable
private fun BackupExportSubScreen(
    controller: NeerMinderAndroidController,
    accent: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() }.getOrNull()
            if (!text.isNullOrBlank()) {
                val count = controller.importWaterMinderCsv(text)
                statusMessage = "Imported $count entries from CSV!"
            }
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() }.getOrNull()
            if (!text.isNullOrBlank()) {
                val ok = controller.importBackupJson(text)
                statusMessage = if (ok) "Backup restored successfully!" else "Could not parse backup JSON."
            }
        }
    }

    SettingsSubScaffold(title = "Backup & Export", onBack = onBack) {
        item {
            SettingsSection(title = "Export Your Data", subtitle = "100% open formats, yours forever") {
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.DataObject,
                    tint = accent,
                    title = "Export Full JSON Backup",
                    subtitle = "Includes profile, custom drinks, cups & history",
                    onClick = {
                        val json = controller.store.exportBackupJson()
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        context.startActivity(Intent.createChooser(share, "Export NeerMinder Backup"))
                    }
                )
                SettingsRowDivider()
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.TableChart,
                    tint = Color(0xFF10B981),
                    title = "Export CSV Spreadsheet",
                    subtitle = "All logged drinks in universal CSV format",
                    onClick = {
                        val csv = controller.exportCsv()
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(share, "Export Hydration CSV"))
                    }
                )
            }
        }

        item {
            SettingsSection(title = "Import Data", subtitle = null) {
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.Restore,
                    tint = Color(0xFF6366F1),
                    title = "Restore JSON Backup",
                    subtitle = "Import a NeerMinder backup file",
                    onClick = { jsonImportLauncher.launch(arrayOf("application/json", "text/*")) }
                )
                SettingsRowDivider()
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.UploadFile,
                    tint = Color(0xFF0EA5E9),
                    title = "Import Hydration CSV",
                    subtitle = "Bring in history from a CSV export",
                    onClick = { csvImportLauncher.launch(arrayOf("text/*", "text/csv")) }
                )
            }
        }

        statusMessage?.let { msg ->
            item {
                Text(msg, color = accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

// ============================================================================
// SUB-SCREEN 13: ADVANCED
// ============================================================================

@Composable
private fun AdvancedSubScreen(
    profile: UserProfile,
    controller: NeerMinderAndroidController,
    accent: Color,
    fmt: (Double) -> String,
    onReplayOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    var confirmErase by remember { mutableStateOf(false) }

    SettingsSubScaffold(title = "Advanced", onBack = onBack) {
        item {
            SettingsSection(title = "Safety", subtitle = null) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Shield,
                    tint = Color(0xFFF59E0B),
                    title = "Overhydration Guard",
                    subtitle = "Alert if drinking more than ${fmt(profile.overhydrationHourlyLimitMl)}/hr",
                    checked = profile.overhydrationAlertEnabled,
                    onCheckedChange = { enabled -> controller.updateProfile { it.copy(overhydrationAlertEnabled = enabled) } }
                )
                if (profile.overhydrationAlertEnabled) {
                    SettingsRowDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hourly Pace Limit", fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalIconButton(
                                onClick = {
                                    controller.updateProfile {
                                        it.copy(overhydrationHourlyLimitMl = (it.overhydrationHourlyLimitMl - 100.0).coerceAtLeast(600.0))
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp)) }
                            Text(fmt(profile.overhydrationHourlyLimitMl), fontWeight = FontWeight.Bold, color = accent)
                            FilledTonalIconButton(
                                onClick = {
                                    controller.updateProfile {
                                        it.copy(overhydrationHourlyLimitMl = (it.overhydrationHourlyLimitMl + 100.0).coerceAtMost(2000.0))
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        }

        item {
            SettingsSection(title = "Setup & Reset", subtitle = null) {
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.Replay,
                    tint = accent,
                    title = "Run Setup & Onboarding Again",
                    subtitle = "Walk through Health Connect, profile & goal setup",
                    onClick = onReplayOnboarding
                )
                SettingsRowDivider()
                SettingsSubtitleNavRow(
                    icon = Icons.Rounded.DeleteForever,
                    tint = Color(0xFFEF4444),
                    title = "Erase All Drink History",
                    subtitle = "Permanently clears all logged entries on this device",
                    onClick = { confirmErase = true }
                )
            }
        }
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Erase All History?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes all logged drink entries on this device. Your profile and cups will stay intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        controller.eraseAllHistory()
                        confirmErase = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
                ) { Text("Erase History") }
            },
            dismissButton = {
                TextButton(onClick = { confirmErase = false }) { Text("Cancel") }
            }
        )
    }
}

// ============================================================================
// SHARED CLEAN SETTINGS BUILDING BLOCKS
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSubScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = { Text(title, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SettingsCard(content = content)
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSubtitleNavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsCheckRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent)
        }
    }
}

private fun reminderModeLabel(mode: ReminderMode): String = when (mode) {
    ReminderMode.FIXED_TIMES -> "Set Times"
    ReminderMode.INTERVAL -> "Interval"
    ReminderMode.SMART_ADAPTIVE -> "Water Level"
}

private fun soundDisplayName(id: String): String = when (id) {
    "water_splash" -> "Water Splash"
    "water_pour" -> "Water Pour"
    else -> "Water Drop"
}

private fun displayStyleLabel(style: HomeDisplayStyle): String = when (style) {
    HomeDisplayStyle.SILHOUETTE -> "Character"
    HomeDisplayStyle.MASCOT_DROP -> "Neer Drop"
    HomeDisplayStyle.BOTTLE -> "Hydro Bottle"
    HomeDisplayStyle.LOTUS -> "Lotus"
    HomeDisplayStyle.RINGS -> "Rings"
    HomeDisplayStyle.WAVE -> "Wave"
}

private fun themeModeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.SYSTEM -> "System"
    AppThemeMode.LIGHT -> "Light"
    AppThemeMode.DARK -> "Dark"
}

private fun unitSummaryLabel(u: UnitSystem, metricWeight: Boolean): String {
    val vol = when (u) {
        UnitSystem.US_OZ -> "oz"
        UnitSystem.UK_OZ -> "uk oz"
        UnitSystem.METRIC_ML -> "mL"
        UnitSystem.METRIC_L -> "L"
        UnitSystem.US_PT -> "pt"
    }
    return "$vol • ${if (metricWeight) "kg" else "lbs"}"
}

private fun weekdayName(isoDay: Int): String = when (isoDay) {
    1 -> "Monday"
    2 -> "Tuesday"
    3 -> "Wednesday"
    4 -> "Thursday"
    5 -> "Friday"
    6 -> "Saturday"
    else -> "Sunday"
}

private fun formatHour(hour: Int): String {
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    val ampm = if (hour >= 12) "PM" else "AM"
    return "$h12:00 $ampm"
}

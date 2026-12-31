package com.neerminder.android

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HealthConnectManager
import com.neerminder.android.services.ReminderNotificationChannels
import com.neerminder.android.ui.*
import com.neerminder.android.wear.WearSyncManager
import com.neerminder.android.widget.NeerMinderCompactWidget
import com.neerminder.android.widget.NeerMinderGlanceWidget
import com.neerminder.android.widget.NeerMinderQuickCupsWidget
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DefaultCatalog
import com.neerminder.shared.model.LogSource
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingShortcutIntent = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingShortcutIntent.value = intent

        setContent {
            val context = LocalContext.current
            val controller = remember { NeerMinderAndroidController(context) }
            val healthConnect = remember { HealthConnectManager(context) }
            val driveManager = remember { com.neerminder.android.sync.GoogleDriveSyncManager.get(context) }
            val snapshot by controller.snapshot.collectAsState()
            val scope = rememberCoroutineScope()

            val prefs = remember { context.getSharedPreferences("neerminder_ui_prefs", MODE_PRIVATE) }
            var hasCompletedOnboarding by remember {
                mutableStateOf(prefs.getBoolean("neerminder_has_completed_onboarding_v1", false))
            }
            var selectedTab by remember { mutableIntStateOf(0) }
            var openNlOnLaunch by remember { mutableStateOf(false) }
            var showHealthRationale by remember {
                mutableStateOf(isHealthRationaleIntent(intent))
            }

            suspend fun refreshAllWidgets() {
                runCatching { NeerMinderGlanceWidget().updateAll(context) }
                runCatching { NeerMinderCompactWidget().updateAll(context) }
                runCatching { NeerMinderQuickCupsWidget().updateAll(context) }
            }

            // Sync Android launcher long-press shortcuts to match the + button orbital shortcuts
            LaunchedEffect(snapshot.cups, snapshot.profile.unitSystem, snapshot.allDrinks, snapshot.profile.accentPalette) {
                syncDynamicLauncherShortcuts(context, snapshot)
            }

            // Handle both cold-launch and warm-launch launcher shortcuts & Google Drive OAuth redirects
            val currentShortcutIntent by pendingShortcutIntent
            LaunchedEffect(currentShortcutIntent) {
                val incoming = currentShortcutIntent ?: return@LaunchedEffect
                if (isHealthRationaleIntent(incoming)) {
                    showHealthRationale = true
                    pendingShortcutIntent.value = null
                    return@LaunchedEffect
                }
                val dataUri = incoming.data
                if (dataUri != null && dataUri.scheme?.startsWith("com.googleusercontent.apps.") == true) {
                    driveManager.handleAuthRedirect(dataUri, controller.store)
                    refreshAllWidgets()
                    pendingShortcutIntent.value = null
                    return@LaunchedEffect
                }
                val action = incoming.getStringExtra("neerminder_action")
                val cupId = incoming.getStringExtra("neerminder_cup_id")
                when (action) {
                    "log_cup" -> if (!cupId.isNullOrBlank()) {
                        selectedTab = 0
                        val entry = controller.logCup(cupId, LogSource.SHORTCUT)
                        if (entry != null && snapshot.profile.healthSyncEnabled) {
                            healthConnect.writeHydrationEntry(entry)
                        }
                        refreshAllWidgets()
                        ReminderNotificationChannels.scheduleSmartReminders(context)
                    }
                    "quick_water" -> {
                        selectedTab = 0
                        val entry = controller.logDrink(236.59, "water", "App Shortcut", LogSource.SHORTCUT)
                        healthConnect.writeHydrationEntry(entry)
                        refreshAllWidgets()
                    }
                    "nl_log" -> {
                        selectedTab = 0
                        openNlOnLaunch = true
                    }
                    "history" -> {
                        selectedTab = 1
                    }
                }
                pendingShortcutIntent.value = null
            }

            LaunchedEffect(Unit) {
                healthConnect.syncFromHealthConnect(controller.store)
                ReminderNotificationChannels.scheduleSmartReminders(context)
                WearSyncManager.pullWatchStateIfPresent(context, controller.store) {
                    scope.launch { refreshAllWidgets() }
                }
                WearSyncManager.pushStateToWatch(context, controller.store)
                if (driveManager.state.value.isEnabled) {
                    driveManager.syncNow(controller.store)
                    refreshAllWidgets()
                }
            }

            // Automatically push latest profile, cups, and 14-day window to paired Wear OS watches whenever data changes
            LaunchedEffect(
                snapshot.todaySummary.totalEffectiveHydrationMl,
                snapshot.totalEntryCount,
                snapshot.profile,
                snapshot.cups
            ) {
                WearSyncManager.pushStateToWatch(context, controller.store)
            }

            NeerMinderTheme(
                themeMode = snapshot.profile.themeMode,
                accentPalette = snapshot.profile.accentPalette
            ) {
                if (showHealthRationale) {
                    HealthConnectRationaleScreen(
                        accent = accentColorFor(snapshot.profile.accentPalette),
                        onClose = {
                            if (isHealthRationaleIntent(intent)) {
                                finish()
                            } else {
                                showHealthRationale = false
                            }
                        }
                    )
                } else if (!hasCompletedOnboarding) {
                    OnboardingScreen(
                        snapshot = snapshot,
                        controller = controller,
                        healthConnect = healthConnect,
                        onComplete = {
                            prefs.edit().putBoolean("neerminder_has_completed_onboarding_v1", true).apply()
                            hasCompletedOnboarding = true
                        }
                    )
                } else {
                // Clean 3-tab Android navigation (Today, History, Settings — Handbook shelved, Sharing iOS-only).
                val accent = accentColorFor(snapshot.profile.accentPalette)
                Scaffold(
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            val navItemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = accent,
                                selectedTextColor = accent,
                                indicatorColor = accent.copy(alpha = 0.14f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Rounded.WaterDrop, contentDescription = "Today") },
                                label = { Text("Today") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Rounded.BarChart, contentDescription = "History") },
                                label = { Text("History") },
                                colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                label = { Text("Settings") },
                                colors = navItemColors
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (selectedTab) {
                            0 -> TodayScreen(
                                snapshot = snapshot,
                                controller = controller,
                                openNlSheetInitially = openNlOnLaunch,
                                onNlSheetConsumed = { openNlOnLaunch = false },
                                onOpenHistory = { selectedTab = 1 },
                                onAfterLog = { entry ->
                                    scope.launch {
                                        if (entry != null && snapshot.profile.healthSyncEnabled) {
                                            healthConnect.writeHydrationEntry(entry)
                                        }
                                        refreshAllWidgets()
                                        ReminderNotificationChannels.scheduleSmartReminders(context)
                                    }
                                }
                            )
                            1 -> HistoryScreen(
                                snapshot = snapshot,
                                controller = controller,
                                onDataChanged = {
                                    scope.launch { refreshAllWidgets() }
                                }
                            )
                            2 -> SettingsScreen(
                                snapshot = snapshot,
                                controller = controller,
                                healthConnect = healthConnect,
                                onReplayOnboarding = { hasCompletedOnboarding = false }
                            )
                        }
                    }
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShortcutIntent.value = intent
    }

    private fun isHealthRationaleIntent(incoming: Intent?): Boolean {
        val action = incoming?.action ?: return false
        return action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" ||
            action == "android.intent.action.VIEW_PERMISSION_USAGE"
    }

    private fun syncDynamicLauncherShortcuts(context: Context, snapshot: NeerMinderSnapshot) {
        val shortcuts = mutableListOf<ShortcutInfoCompat>()
        snapshot.cups.take(3).forEachIndexed { idx, cup ->
            val drink = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snapshot.allDrinks)
            val vol = HydrationCalculator.formatVolume(
                cup.volumeMl,
                snapshot.profile.unitSystem,
                twoDecimals = snapshot.profile.showTwoDecimals
            )
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                putExtra("neerminder_action", "log_cup")
                putExtra("neerminder_cup_id", cup.id)
            }
            val drinkIcon = ShortcutIconRenderer.createDrinkShortcutIcon(
                iconKey = cup.iconKey.ifBlank { drink.iconKey },
                colorHex = drink.colorHex
            )
            shortcuts.add(
                ShortcutInfoCompat.Builder(context, "quick_cup_${cup.id}")
                    .setShortLabel("$vol ${drink.name}")
                    .setLongLabel("$vol ${drink.name}")
                    .setIcon(drinkIcon)
                    .setRank(idx)
                    .setIntent(launchIntent)
                    .build()
            )
        }
        val voiceIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("neerminder_action", "nl_log")
        }
        val accentArgb = accentColorFor(snapshot.profile.accentPalette).toArgb()
        shortcuts.add(
            ShortcutInfoCompat.Builder(context, "voice_log")
                .setShortLabel("Voice Log")
                .setLongLabel("Speak or Type Drinks")
                .setIcon(ShortcutIconRenderer.createVoiceShortcutIcon(accentArgb))
                .setRank(shortcuts.size)
                .setIntent(voiceIntent)
                .build()
        )
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }
}

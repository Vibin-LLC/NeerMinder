package com.neerminder.android.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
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
import com.neerminder.android.services.HealthConnectPermissionStatus
import com.neerminder.android.services.HealthConnectSyncSummary
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full Health Connect management & live synced insights screen inside Settings -> Your Data -> Health Connect.
 * Clearly shows every Health Connect data type (Hydration, Weight, Exercise Sessions, Active Calories Burned),
 * live synced values, the resulting Workout Hydration Boost, and graceful per-permission controls.
 */
@Composable
fun HealthConnectSettingsScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    healthConnect: HealthConnectManager,
    accent: Color,
    fmt: (Double) -> String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = snapshot.profile
    val goal = snapshot.goalBreakdown
    val dynamicCtx = snapshot.dynamicGoalContext

    var permStatus by remember { mutableStateOf(HealthConnectPermissionStatus(sdkAvailable = healthConnect.isAvailable())) }
    var syncSummary by remember { mutableStateOf<HealthConnectSyncSummary?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    suspend fun refreshStatusAndSync(runSync: Boolean) {
        val status = healthConnect.getPermissionStatus()
        permStatus = status
        if (runSync && profile.healthSyncEnabled && status.hasAnyPermission) {
            isSyncing = true
            syncSummary = healthConnect.syncFromHealthConnect(controller.store)
            isSyncing = false
        }
    }

    LaunchedEffect(profile.healthSyncEnabled) {
        refreshStatusAndSync(runSync = profile.healthSyncEnabled)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            val status = healthConnect.getPermissionStatus()
            permStatus = status
            if (granted.isNotEmpty() || status.hasAnyPermission) {
                controller.updateProfile { it.copy(healthSyncEnabled = true) }
                isSyncing = true
                syncSummary = healthConnect.syncFromHealthConnect(controller.store)
                isSyncing = false
                statusBanner = if (status.hasAllPermissions) {
                    "All Health Connect permissions enabled and synced."
                } else {
                    "Synced with ${status.grantedCount} of ${status.totalCount} Health Connect permissions. Other features remain optional."
                }
            } else {
                statusBanner = "No permissions granted. You can enable individual data types anytime."
            }
        }
    }

    val weightDisplay = if (profile.useMetricWeightKg) {
        "${profile.weightKg.roundToInt()} kg"
    } else {
        "${(profile.weightKg / HydrationCalculator.KG_PER_LB).roundToInt()} lb"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Health Connect",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Master Sync Toggle & Action Bar
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            DualToneIconBadge(
                                icon = Icons.Rounded.Favorite,
                                tint = Color(0xFFEF4444),
                                size = 44.dp,
                                iconSize = 22.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Health Connect Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        !permStatus.sdkAvailable -> "Health Connect is not available on this device"
                                        profile.healthSyncEnabled && permStatus.hasAnyPermission ->
                                            "Connected (${permStatus.grantedCount}/${permStatus.totalCount} permissions active)"
                                        profile.healthSyncEnabled -> "Enabled — grant permissions below to start syncing"
                                        else -> "Privately sync with Google Health & Samsung Health"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = profile.healthSyncEnabled,
                                enabled = permStatus.sdkAvailable,
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        if (permStatus.hasAnyPermission) {
                                            controller.updateProfile { it.copy(healthSyncEnabled = true) }
                                            scope.launch { refreshStatusAndSync(runSync = true) }
                                        } else {
                                            permissionLauncher.launch(healthConnect.requiredPermissions)
                                        }
                                    } else {
                                        controller.updateProfile { it.copy(healthSyncEnabled = false) }
                                        statusBanner = "Health Connect sync paused."
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = accent
                                )
                            )
                        }

                        statusBanner?.let { msg ->
                            Surface(
                                color = accent.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accent,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (permStatus.sdkAvailable) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (!permStatus.hasAnyPermission) {
                                            permissionLauncher.launch(healthConnect.requiredPermissions)
                                        } else {
                                            scope.launch {
                                                controller.updateProfile { it.copy(healthSyncEnabled = true) }
                                                refreshStatusAndSync(runSync = true)
                                                statusBanner = "Synced latest Health Connect data."
                                            }
                                        }
                                    },
                                    enabled = !isSyncing,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (isSyncing) "Syncing..." else if (permStatus.hasAnyPermission) "Sync Now" else "Grant Access",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { healthConnect.openHealthConnectSettings() },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Permissions", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Live Workout & Activity Hydration Boost Card (Visibly shows ExerciseSession + ActiveCaloriesBurned!)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "WORKOUT & GOAL HYDRATION BOOST",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Auto-Boost Goal After Workouts",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Adds fluid to today's target from synced Exercise Sessions (+10 ml/min) and Active Calories (+0.9 ml/kcal).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = profile.useWorkoutGoalBoost,
                                    onCheckedChange = { enabled ->
                                        controller.updateProfile { it.copy(useWorkoutGoalBoost = enabled) }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = accent
                                    )
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            // Live metrics grid for Workouts, Active Calories, and Weight -> Goal
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HealthMetricTile(
                                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                    tint = Color(0xFF10B981),
                                    label = "Workouts Today",
                                    value = if (permStatus.readExercise) "${dynamicCtx.workoutMinutesToday} min" else "Not granted",
                                    modifier = Modifier.weight(1f)
                                )
                                HealthMetricTile(
                                    icon = Icons.Rounded.LocalFireDepartment,
                                    tint = Color(0xFFF97316),
                                    label = "Active Calories",
                                    value = if (permStatus.readActiveCalories) "${dynamicCtx.activeCaloriesBurnedToday.roundToInt()} kcal" else "Not granted",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HealthMetricTile(
                                    icon = Icons.Rounded.MonitorWeight,
                                    tint = Color(0xFF6366F1),
                                    label = "Body Weight",
                                    value = weightDisplay,
                                    modifier = Modifier.weight(1f)
                                )
                                HealthMetricTile(
                                    icon = Icons.Rounded.WaterDrop,
                                    tint = accent,
                                    label = "Workout Boost",
                                    value = "+${fmt(goal.workoutBoostMl)}",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Surface(
                                color = accent.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Today's Personalized Goal",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        fmt(goal.totalGoalMl),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Individual Data Permissions (Graceful Per-Permission Control)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "HEALTH CONNECT DATA TYPES",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HealthPermissionRow(
                                icon = Icons.Rounded.WaterDrop,
                                tint = accent,
                                title = "Hydration (Read & Write)",
                                description = "Syncs drinks you log in NeerMinder to Health Connect and imports external water logs from Samsung Health or Google Health.",
                                granted = permStatus.readHydration && permStatus.writeHydration,
                                partial = permStatus.readHydration xor permStatus.writeHydration,
                                onRequest = {
                                    permissionLauncher.launch(
                                        setOf(HealthConnectManager.PERM_READ_HYDRATION, HealthConnectManager.PERM_WRITE_HYDRATION)
                                    )
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            HealthPermissionRow(
                                icon = Icons.Rounded.MonitorWeight,
                                tint = Color(0xFF6366F1),
                                title = "Weight (Read)",
                                description = "Auto-fills your profile weight to calculate your personalized base daily hydration goal.",
                                granted = permStatus.readWeight,
                                partial = false,
                                onRequest = { permissionLauncher.launch(setOf(HealthConnectManager.PERM_READ_WEIGHT)) }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            HealthPermissionRow(
                                icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                                tint = Color(0xFF10B981),
                                title = "Exercise Sessions (Read)",
                                description = "Reads today's workout duration to increase your daily hydration goal (+10 ml per active minute).",
                                granted = permStatus.readExercise,
                                partial = false,
                                onRequest = { permissionLauncher.launch(setOf(HealthConnectManager.PERM_READ_EXERCISE)) }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            HealthPermissionRow(
                                icon = Icons.Rounded.LocalFireDepartment,
                                tint = Color(0xFFF97316),
                                title = "Active Calories Burned (Read)",
                                description = "Measures workout intensity (+0.9 ml per active kcal) so high-intensity workouts boost your hydration target accurately.",
                                granted = permStatus.readActiveCalories,
                                partial = false,
                                onRequest = { permissionLauncher.launch(setOf(HealthConnectManager.PERM_READ_ACTIVE_CALORIES)) }
                            )
                        }
                    }
                }
            }

            // 4. Privacy & Limited Use Guarantee
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(20.dp))
                            Text("On-Device Privacy Guarantee", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Every Health Connect permission is completely optional. NeerMinder processes your Health Connect data exclusively on-device, never sells or shares it, never runs ads or analytics, and adheres strictly to the Health Connect Permissions Policy (including Limited Use).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://neerminder.vibin.llc/privacy/")))
                                }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("Read Full Privacy Policy →", color = accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HealthMetricTile(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = tint.copy(alpha = 0.09f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HealthPermissionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
    granted: Boolean,
    partial: Boolean,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !granted, onClick = onRequest)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint, size = 34.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Surface(
                    color = when {
                        granted -> Color(0xFF10B981).copy(alpha = 0.14f)
                        partial -> Color(0xFFF59E0B).copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shape = CircleShape
                ) {
                    Text(
                        when {
                            granted -> "Granted"
                            partial -> "Partial"
                            else -> "Grant"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            granted -> Color(0xFF10B981)
                            partial -> Color(0xFFF59E0B)
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Dedicated Health Connect Privacy Policy & Permissions Rationale screen shown when Android launches
 * `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE` or `android.intent.action.VIEW_PERMISSION_USAGE`.
 */
@Composable
fun HealthConnectRationaleScreen(
    accent: Color,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DualToneIconBadge(
                        icon = Icons.Rounded.VerifiedUser,
                        tint = Color(0xFF10B981),
                        size = 40.dp,
                        iconSize = 22.dp
                    )
                    Column {
                        Text("Health Connect Privacy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Water Tracker by NeerMinder", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Why NeerMinder Uses Health Connect", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "NeerMinder is 100% free, open-source (GNU GPLv3), and has zero ads, analytics, or telemetry. Every Health Connect permission is optional and works independently:",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    RationaleItemCard(
                        icon = Icons.Rounded.WaterDrop,
                        tint = accent,
                        title = "Hydration (Read & Write)",
                        body = "Writes drinks you log in NeerMinder to Health Connect and reads hydration entries recorded by other apps (like Samsung Health or Google Health) so your daily hydration progress stays accurate everywhere."
                    )
                }

                item {
                    RationaleItemCard(
                        icon = Icons.Rounded.MonitorWeight,
                        tint = Color(0xFF6366F1),
                        title = "Weight (Read)",
                        body = "Reads your latest body weight to automatically size and update your personalized daily water intake recommendation (~31–35 ml per kg) in Onboarding and Profile Settings."
                    )
                }

                item {
                    RationaleItemCard(
                        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                        tint = Color(0xFF10B981),
                        title = "Exercise Sessions (Read)",
                        body = "Reads today's workout durations to display your active workout minutes and automatically boost your daily hydration goal (+10 ml per active minute) to replace sweat loss."
                    )
                }

                item {
                    RationaleItemCard(
                        icon = Icons.Rounded.LocalFireDepartment,
                        tint = Color(0xFFF97316),
                        title = "Active Calories Burned (Read)",
                        body = "Reads today's active energy expenditure (+0.9 ml per active kcal) so high-intensity workouts boost your daily hydration goal accurately in Today, Profile, and Health Connect settings."
                    )
                }

                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF10B981).copy(alpha = 0.09f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Limited Use & Zero Tracking", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "All Health Connect data is processed strictly on your device. Vibin LLC operates no backend servers for health data, never sells or transfers your health data to third parties, and complies fully with the Google Play Health Connect Permissions Policy (including Limited Use).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://neerminder.vibin.llc/privacy/")))
                                    }
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Open Full Privacy Policy (neerminder.vibin.llc/privacy/) →", color = accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Done", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun RationaleItemCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            DualToneIconBadge(icon = icon, tint = tint, size = 36.dp, iconSize = 19.dp)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

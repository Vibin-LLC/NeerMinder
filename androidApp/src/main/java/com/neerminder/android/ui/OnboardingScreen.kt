package com.neerminder.android.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HealthConnectManager
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    healthConnect: HealthConnectManager,
    onComplete: () -> Unit
) {
    val p = snapshot.profile
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 8

    val localeMetric = remember { isMetricLocaleDefault() }
    val localeUnit = remember { defaultLocaleUnitSystem() }

    var draftName by remember { mutableStateOf(if (p.displayName == "Hydrator") "" else p.displayName) }
    var selectedSex by remember {
        mutableStateOf(if (p.biologicalProfile == BiologicalProfile.OTHER) BiologicalProfile.MALE else p.biologicalProfile)
    }
    var selectedLifeStage by remember { mutableStateOf(p.lifeStage) }
    var selectedAccent by remember { mutableStateOf(p.accentPalette) }
    var weightKg by remember { mutableDoubleStateOf(p.weightKg) }
    var useMetricWeight by remember { mutableStateOf(localeMetric) }
    var selectedUnit by remember { mutableStateOf(localeUnit) }
    var selectedActivity by remember { mutableStateOf(p.activityLevel) }
    var selectedClimate by remember { mutableStateOf(p.climateCondition) }

    var healthEnabled by remember { mutableStateOf(p.healthSyncEnabled) }
    var healthStatusNote by remember { mutableStateOf<String?>(null) }
    var weightAutoFilledFromHealth by remember { mutableStateOf(false) }
    var isRequestingHealth by remember { mutableStateOf(false) }
    var notifStatus by remember { mutableStateOf<String?>(null) }

    val hcAvailable = remember { healthConnect.isAvailable() }

    val hcPermLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            isRequestingHealth = false
            val status = healthConnect.getPermissionStatus()
            if (granted.isNotEmpty() || status.hasAnyPermission) {
                healthEnabled = true
                val latestWeight = if (status.readWeight) healthConnect.readLatestWeightKg() else null
                if (latestWeight != null) {
                    weightKg = latestWeight
                    weightAutoFilledFromHealth = true
                    healthStatusNote = "Connected (${status.grantedCount}/${status.totalCount})! Your weight was auto-filled."
                } else {
                    healthStatusNote = "Health Connect connected (${status.grantedCount}/${status.totalCount} permissions)."
                }
            } else {
                healthStatusNote = "No permissions granted. You can connect Health Connect anytime in Settings."
            }
            if (step == 0) step = 1
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifStatus = if (granted) "Reminders enabled!" else "You can enable reminders anytime in Settings."
    }

    val activeTint = accentColorFor(selectedAccent)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(activeTint.copy(alpha = 0.08f), MaterialTheme.colorScheme.background)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                // Top bar with Back button + segmented progress pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (step > 0) {
                        FilledTonalIconButton(
                            onClick = { step -= 1 },
                            modifier = Modifier.size(38.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = activeTint.copy(alpha = 0.14f),
                                contentColor = activeTint
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = activeTint)
                        }
                    } else {
                        Spacer(Modifier.size(38.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 0 until totalSteps) {
                            Box(
                                modifier = Modifier
                                    .width(if (i == step) 22.dp else 14.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(if (i <= step) activeTint else MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }

                    Spacer(Modifier.size(38.dp))
                }

                Spacer(Modifier.height(16.dp))

                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.weight(1f),
                    label = "onboarding_step"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (currentStep) {
                            // Step 0: Welcome & Health Connect Pre-Prompt (Android parity with iOS Apple Health step)
                            0 -> {
                                Spacer(Modifier.height(16.dp))
                                Box(
                                    modifier = Modifier
                                        .size(112.dp)
                                        .clip(CircleShape)
                                        .background(activeTint.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(CircleShape)
                                            .background(activeTint.copy(alpha = 0.20f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.WaterDrop,
                                            contentDescription = null,
                                            tint = activeTint,
                                            modifier = Modifier.size(44.dp)
                                        )
                                    }
                                }

                                Text(
                                    "Welcome to NeerMinder",
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    "Smart, open-source hydration tracking—zero ads, zero paywalls, zero tracking.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )

                                Spacer(Modifier.height(6.dp))

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            DualToneIconBadge(
                                                icon = Icons.Rounded.Favorite,
                                                tint = Color(0xFFEC4899),
                                                size = 44.dp,
                                                iconSize = 22.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Sync with Health Connect", fontWeight = FontWeight.Bold)
                                                Text(
                                                    "Optional on-device sync: reads & writes Hydration logs, auto-fills Weight for your goal, and reads Exercise Sessions & Active Calories to boost your target after workouts. You can allow all or only the types you want.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        healthStatusNote?.let { note ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF10B981),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    note,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color(0xFF10B981),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Step 1: Name
                            1 -> {
                                Spacer(Modifier.height(20.dp))
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(CircleShape)
                                        .background(activeTint.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = activeTint, modifier = Modifier.size(44.dp))
                                }
                                Text("What is your name?", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(
                                    "Only used in your profile and notifications.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = draftName,
                                    onValueChange = { draftName = it },
                                    label = { Text("Your name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = activeTint,
                                        focusedLabelColor = activeTint,
                                        cursorColor = activeTint
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Step 2: Biological Sex (Larger crisp emojis!)
                            2 -> {
                                Text("Biological Sex", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Helps tailor your daily hydration recommendation.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                data class SexItem(
                                    val bio: BiologicalProfile,
                                    val stage: LifeStageAdjustment,
                                    val label: String,
                                    val sub: String?,
                                    val emoji: String
                                )
                                listOf(
                                    SexItem(BiologicalProfile.MALE, LifeStageAdjustment.NONE, "Male", null, "🧍‍♂️"),
                                    SexItem(BiologicalProfile.FEMALE, LifeStageAdjustment.NONE, "Female", null, "🧍‍♀️"),
                                    SexItem(BiologicalProfile.FEMALE, LifeStageAdjustment.PREGNANT, "Female: Pregnant", null, "🤰"),
                                    SexItem(BiologicalProfile.FEMALE, LifeStageAdjustment.BREASTFEEDING, "Female: Breastfeeding", null, "🤱"),
                                    SexItem(BiologicalProfile.OTHER, LifeStageAdjustment.NONE, "Other / Prefer Not to Say", "Balanced weight-based hydration baseline", "🧑")
                                ).forEach { item ->
                                    val chosen = selectedSex == item.bio && selectedLifeStage == item.stage
                                    val choiceColor = accentColorFor(defaultAccentFor(item.bio, item.stage))
                                    OnboardingChoiceCard(
                                        title = item.label,
                                        subtitle = item.sub,
                                        selected = chosen,
                                        tint = choiceColor,
                                        leadingContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        if (chosen) choiceColor.copy(alpha = 0.16f)
                                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(item.emoji, fontSize = 30.sp)
                                            }
                                        }
                                    ) {
                                        selectedSex = item.bio
                                        selectedLifeStage = item.stage
                                        selectedAccent = defaultAccentFor(item.bio, item.stage)
                                    }
                                }
                            }

                            // Step 3: Accent Color (Vertical 3-column grid + live preview)
                            3 -> {
                                Text("Pick Your Accent Color", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(
                                    "Personalize your liquid glow, progress bars, and widgets.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                // Live preview card
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(1.5.dp, activeTint.copy(alpha = 0.32f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(activeTint.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = activeTint, modifier = Modifier.size(26.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(accentDisplayName(selectedAccent), fontWeight = FontWeight.Bold, color = activeTint)
                                            SmoothCapsuleProgressBar(
                                                progress = 0.68f,
                                                color = activeTint,
                                                trackColor = activeTint.copy(alpha = 0.16f),
                                                height = 8.dp,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }

                                AccentColorPaletteGrid(
                                    selected = selectedAccent,
                                    onSelect = { selectedAccent = it },
                                    columns = 3
                                )
                            }

                            // Step 4: Weight & Units (Localized defaults + Textbox + -/+ buttons + Health Connect autofill)
                            4 -> {
                                Text("Weight & Units", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "Your body weight is the foundation of a healthy daily water target.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                if (weightAutoFilledFromHealth) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF10B981).copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = Color(0xFF10B981),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                "Auto-filled from Health Connect",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF10B981)
                                            )
                                        }
                                    }
                                }

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        WeightStepperEditor(
                                            weightKg = weightKg,
                                            useMetricKg = useMetricWeight,
                                            accent = activeTint,
                                            onWeightKgChange = { weightKg = it },
                                            onUseMetricChange = { metric ->
                                                useMetricWeight = metric
                                                if (metric && selectedUnit == UnitSystem.US_OZ) {
                                                    selectedUnit = UnitSystem.METRIC_ML
                                                } else if (!metric && selectedUnit == UnitSystem.METRIC_ML) {
                                                    selectedUnit = UnitSystem.US_OZ
                                                }
                                            }
                                        )
                                    }
                                }

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("Preferred Drink Units", fontWeight = FontWeight.Bold)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .padding(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(
                                                UnitSystem.US_OZ to "oz",
                                                UnitSystem.METRIC_ML to "mL",
                                                UnitSystem.METRIC_L to "L",
                                                UnitSystem.UK_OZ to "uk oz"
                                            ).forEach { (u, lbl) ->
                                                val chosen = selectedUnit == u
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (chosen) activeTint else Color.Transparent)
                                                        .clickable { selectedUnit = u }
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        lbl,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Step 5: Activity Level (With intuitive activity icons!)
                            5 -> {
                                Text("Activity Level", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "When burning calories, your body needs more fluids to stay hydrated.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                data class ActivityItem(
                                    val level: ActivityLevel,
                                    val title: String,
                                    val desc: String,
                                    val icon: ImageVector
                                )
                                listOf(
                                    ActivityItem(
                                        ActivityLevel.SEDENTARY,
                                        "Sedentary",
                                        "Less than 30 minutes a day of intentional exercise",
                                        Icons.Rounded.SelfImprovement
                                    ),
                                    ActivityItem(
                                        ActivityLevel.LIGHT,
                                        "Light Activity",
                                        "Intentional exercise every day for at least 30 minutes",
                                        Icons.Rounded.DirectionsWalk
                                    ),
                                    ActivityItem(
                                        ActivityLevel.MODERATE,
                                        "Moderately Active",
                                        "Equivalent to walking at least 1 hr 45 mins daily",
                                        Icons.Rounded.DirectionsRun
                                    ),
                                    ActivityItem(
                                        ActivityLevel.ACTIVE,
                                        "Very Active",
                                        "Intense daily workouts or active physical work",
                                        Icons.Rounded.FitnessCenter
                                    )
                                ).forEach { item ->
                                    val chosen = selectedActivity == item.level
                                    OnboardingChoiceCard(
                                        title = item.title,
                                        subtitle = item.desc,
                                        selected = chosen,
                                        tint = activeTint,
                                        leadingContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        if (chosen) activeTint.copy(alpha = 0.16f)
                                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    item.icon,
                                                    contentDescription = null,
                                                    tint = if (chosen) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                        }
                                    ) {
                                        selectedActivity = item.level
                                    }
                                }
                            }

                            // Step 6: Climate / Weather (With intuitive sun / cloud / snowflake icons!)
                            6 -> {
                                Text("Choose your climate/weather", fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                Text(
                                    "Sweating increases water loss. Breathing in cold, dry air also requires more water.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                data class ClimateItem(
                                    val condition: ClimateCondition,
                                    val label: String,
                                    val desc: String,
                                    val icon: ImageVector,
                                    val iconTint: Color
                                )
                                listOf(
                                    ClimateItem(ClimateCondition.HOT, "Hot", "Warm or humid days with higher sweat loss", Icons.Rounded.WbSunny, Color(0xFFF59E0B)),
                                    ClimateItem(ClimateCondition.TEMPERATE, "Temperate", "Mild, comfortable everyday weather", Icons.Rounded.WbCloudy, activeTint),
                                    ClimateItem(ClimateCondition.COOL, "Cold", "Cool, dry air that draws extra moisture", Icons.Rounded.AcUnit, Color(0xFF0EA5E9))
                                ).forEach { item ->
                                    val chosen = selectedClimate == item.condition
                                    OnboardingChoiceCard(
                                        title = item.label,
                                        subtitle = item.desc,
                                        selected = chosen,
                                        tint = activeTint,
                                        leadingContent = {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        if (chosen) item.iconTint.copy(alpha = 0.16f)
                                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    item.icon,
                                                    contentDescription = null,
                                                    tint = if (chosen) item.iconTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                        }
                                    ) {
                                        selectedClimate = item.condition
                                    }
                                }
                            }

                            // Step 7: Calculated Goal & Reminders
                            7 -> {
                                val previewProfile = p.copy(
                                    weightKg = weightKg,
                                    biologicalProfile = selectedSex,
                                    lifeStage = selectedLifeStage,
                                    activityLevel = selectedActivity,
                                    climateCondition = selectedClimate,
                                    unitSystem = selectedUnit,
                                    accentPalette = selectedAccent,
                                    useMetricWeightKg = useMetricWeight
                                )
                                val goal = HydrationCalculator.calculateGoal(previewProfile)
                                var goalAppeared by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { goalAppeared = true }

                                Spacer(Modifier.height(12.dp))
                                Text("Your Daily Goal", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                NumericFlipText(
                                    text = if (goalAppeared) {
                                        HydrationCalculator.formatVolume(goal.totalGoalMl, selectedUnit)
                                    } else {
                                        HydrationCalculator.formatVolume(0.0, selectedUnit)
                                    },
                                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 46.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = activeTint
                                )
                                Text(
                                    "Tailored to your body weight, activity, and climate.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            DualToneIconBadge(Icons.Rounded.NotificationsActive, activeTint, size = 42.dp, iconSize = 20.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Gentle Hydration Reminders", fontWeight = FontWeight.Bold)
                                                Text(
                                                    "Get friendly nudges that adapt to your daily progress.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (notifStatus != null) {
                                            Text(
                                                notifStatus!!,
                                                color = activeTint,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    if (Build.VERSION.SDK_INT >= 33) {
                                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    } else {
                                                        notifStatus = "Reminders enabled!"
                                                    }
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = activeTint),
                                                shape = CircleShape
                                            ) {
                                                Text("Enable Reminders", fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                // Bottom Action Area (Crisp white text on activeTint button — never purple!)
                if (step == 0) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (hcAvailable) {
                                    isRequestingHealth = true
                                    runCatching {
                                        hcPermLauncher.launch(healthConnect.requiredPermissions)
                                    }.onFailure {
                                        isRequestingHealth = false
                                        step = 1
                                    }
                                } else {
                                    step = 1
                                }
                            },
                            enabled = !isRequestingHealth,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = activeTint,
                                contentColor = Color.White,
                                disabledContainerColor = activeTint.copy(alpha = 0.55f),
                                disabledContentColor = Color.White
                            ),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(54.dp)
                        ) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (hcAvailable) "Connect Health Connect & Continue" else "Get Started",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color.White
                            )
                        }

                        if (hcAvailable) {
                            TextButton(
                                onClick = { step = 1 },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text("Set Up Manually Without Health", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            if (step < totalSteps - 1) {
                                step += 1
                            } else {
                                val finalName = draftName.trim()
                                val defaultCharacterId = AndroidAssetCatalog.defaultCharacterId(
                                    biologicalProfile = selectedSex,
                                    activityLevel = selectedActivity
                                )
                                controller.updateProfile { current ->
                                    current.copy(
                                        displayName = if (finalName.isEmpty()) current.displayName else finalName,
                                        weightKg = weightKg,
                                        biologicalProfile = selectedSex,
                                        lifeStage = selectedLifeStage,
                                        activityLevel = selectedActivity,
                                        climateCondition = selectedClimate,
                                        unitSystem = selectedUnit,
                                        accentPalette = selectedAccent,
                                        selectedCharacterId = defaultCharacterId,
                                        useMetricWeightKg = useMetricWeight,
                                        healthSyncEnabled = healthEnabled
                                    )
                                }
                                if (healthEnabled) {
                                    scope.launch { healthConnect.syncFromHealthConnect(controller.store) }
                                }
                                onComplete()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = activeTint,
                            contentColor = Color.White
                        ),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Text(
                            when (step) {
                                1 -> if (draftName.isBlank()) "Skip for now" else "Continue"
                                6 -> "Calculate Goal"
                                7 -> "Start Hydrating"
                                else -> "Continue"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingChoiceCard(
    title: String,
    subtitle: String?,
    selected: Boolean,
    tint: Color,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) tint.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (leadingContent != null) {
            leadingContent()
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = if (selected) tint else MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = tint)
        }
    }
}

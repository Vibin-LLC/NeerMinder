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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    onComplete: () -> Unit
) {
    val p = snapshot.profile
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 7

    var draftName by remember { mutableStateOf(if (p.displayName == "Hydrator") "" else p.displayName) }
    var selectedSex by remember { mutableStateOf(if (p.biologicalProfile == BiologicalProfile.OTHER) BiologicalProfile.MALE else p.biologicalProfile) }
    var selectedLifeStage by remember { mutableStateOf(p.lifeStage) }
    var selectedAccent by remember { mutableStateOf(p.accentPalette) }
    var weightKg by remember { mutableDoubleStateOf(p.weightKg) }
    var selectedUnit by remember { mutableStateOf(p.unitSystem) }
    var selectedActivity by remember { mutableStateOf(p.activityLevel) }
    var selectedClimate by remember { mutableStateOf(p.climateCondition) }
    var notifStatus by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifStatus = if (granted) "Reminders enabled!" else "You can enable reminders anytime in Settings."
    }

    val activeTint = accentColorFor(selectedAccent)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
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
                    FilledTonalIconButton(onClick = { step -= 1 }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = activeTint)
                    }
                } else {
                    Spacer(Modifier.size(38.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until totalSteps) {
                        Box(
                            modifier = Modifier
                                .width(if (i == step) 24.dp else 16.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(if (i <= step) activeTint else MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }

                Spacer(Modifier.size(38.dp))
            }

            Spacer(Modifier.height(18.dp))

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
                        0 -> {
                            Spacer(Modifier.height(24.dp))
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(activeTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = activeTint, modifier = Modifier.size(48.dp))
                            }
                            Text("What is your name?", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text("Only used in your profile and notifications.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = draftName,
                                onValueChange = { draftName = it },
                                label = { Text("Your name") },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        1 -> {
                            Text("Biological Sex", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text("Helps tailor your daily hydration recommendation.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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
                                    title = "${item.emoji}  ${item.label}",
                                    subtitle = item.sub,
                                    selected = chosen,
                                    tint = choiceColor
                                ) {
                                    selectedSex = item.bio
                                    selectedLifeStage = item.stage
                                    selectedAccent = defaultAccentFor(item.bio, item.stage)
                                }
                            }
                        }
                        2 -> {
                            Text("Pick Your Accent Color", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text("Personalize your liquid glow, progress bars, and widgets.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            AccentColorSwatchRow(selected = selectedAccent, onSelect = { selectedAccent = it })
                        }
                        3 -> {
                            Text("Weight & Units", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            val lbs = (weightKg / HydrationCalculator.KG_PER_LB).roundToInt()
                            Text(
                                text = "${weightKg.roundToInt()} kg • $lbs lbs",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = activeTint
                            )
                            Slider(
                                value = weightKg.toFloat(),
                                onValueChange = { weightKg = it.toDouble() },
                                valueRange = 35f..180f
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(UnitSystem.US_OZ to "oz", UnitSystem.METRIC_ML to "mL", UnitSystem.METRIC_L to "L").forEach { (u, lbl) ->
                                    FilterChip(
                                        selected = selectedUnit == u,
                                        onClick = { selectedUnit = u },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                        }
                        4 -> {
                            Text("Activity Level", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text("When burning calories, your body needs more fluids to stay hydrated.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            listOf(
                                Triple(ActivityLevel.SEDENTARY, "Sedentary", "Less than 30 minutes a day of intentional exercise"),
                                Triple(ActivityLevel.LIGHT, "Light Activity", "Intentional exercise every day for at least 30 minutes"),
                                Triple(ActivityLevel.MODERATE, "Moderately Active", "Equivalent to walking at least 1 hr 45 mins daily"),
                                Triple(ActivityLevel.ACTIVE, "Very Active", "Intense daily workouts or active physical work")
                            ).forEach { (lvl, title, desc) ->
                                OnboardingChoiceCard(title, desc, selectedActivity == lvl, activeTint) {
                                    selectedActivity = lvl
                                }
                            }
                        }
                        5 -> {
                            Text("Choose your climate/weather", fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text("Sweating and dry cold air both increase fluid needs.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            listOf(
                                ClimateCondition.HOT to "Hot",
                                ClimateCondition.TEMPERATE to "Temperate",
                                ClimateCondition.COOL to "Cold"
                            ).forEach { (cond, label) ->
                                OnboardingChoiceCard(label, null, selectedClimate == cond, activeTint) {
                                    selectedClimate = cond
                                }
                            }
                        }
                        6 -> {
                            val previewProfile = p.copy(
                                weightKg = weightKg,
                                biologicalProfile = selectedSex,
                                lifeStage = selectedLifeStage,
                                activityLevel = selectedActivity,
                                climateCondition = selectedClimate,
                                unitSystem = selectedUnit,
                                accentPalette = selectedAccent
                            )
                            val goal = HydrationCalculator.calculateGoal(previewProfile)
                            Text("Your Daily Goal", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(
                                HydrationCalculator.formatVolume(goal.totalGoalMl, selectedUnit),
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold,
                                color = activeTint
                            )
                            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Gentle Hydration Reminders", fontWeight = FontWeight.Bold)
                                    Text("Get friendly nudges that adapt to your daily progress.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (notifStatus != null) {
                                        Text(notifStatus!!, color = activeTint, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        OutlinedButton(onClick = {
                                            if (Build.VERSION.SDK_INT >= 33) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                notifStatus = "Reminders enabled!"
                                            }
                                        }) {
                                            Text("Enable Reminders")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (step < totalSteps - 1) {
                        step += 1
                    } else {
                        val finalName = draftName.trim()
                        controller.updateProfile { current ->
                            current.copy(
                                displayName = if (finalName.isEmpty()) current.displayName else finalName,
                                weightKg = weightKg,
                                biologicalProfile = selectedSex,
                                lifeStage = selectedLifeStage,
                                activityLevel = selectedActivity,
                                climateCondition = selectedClimate,
                                unitSystem = selectedUnit,
                                accentPalette = selectedAccent
                            )
                        }
                        onComplete()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = activeTint),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Text(
                    when (step) {
                        5 -> "Calculate Goal"
                        6 -> "Start Hydrating"
                        else -> "Continue"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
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
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) tint.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) tint else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = if (selected) tint else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = tint)
        }
    }
}

package com.neerminder.android.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HapticsController
import com.neerminder.android.services.rememberMotionFluidState
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

fun drinkIconFor(iconKey: String): ImageVector = when (iconKey) {
    "drop" -> Icons.Rounded.WaterDrop
    "sparkles" -> Icons.Rounded.AutoAwesome
    "bolt" -> Icons.Rounded.Bolt
    "leaf" -> Icons.Rounded.Eco
    "tea" -> Icons.Rounded.EmojiFoodBeverage
    "coffee", "mug" -> Icons.Rounded.Coffee
    "citrus", "blender" -> Icons.Rounded.LocalBar
    "bottle", "tumbler", "flask" -> Icons.Rounded.LocalDrink
    "beer" -> Icons.Rounded.SportsBar
    "wine", "cocktail" -> Icons.Rounded.WineBar
    "bowl" -> Icons.Rounded.SoupKitchen
    else -> Icons.Rounded.LocalDrink
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    openNlSheetInitially: Boolean = false,
    onNlSheetConsumed: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onAfterLog: (DrinkEntry?) -> Unit
) {
    val context = LocalContext.current
    val profile = snapshot.profile
    val summary = snapshot.todaySummary
    val overhydration = snapshot.overhydrationStatus
    val accent = accentColorFor(profile.accentPalette)
    val homePrefs by rememberAndroidHomePrefs()

    val activeDisplayStyle = remember(homePrefs.homeLayout, profile.homeDisplayStyle) {
        when (homePrefs.homeLayout) {
            "ring" -> HomeDisplayStyle.RINGS
            else -> if (profile.homeDisplayStyle == HomeDisplayStyle.RINGS) HomeDisplayStyle.SILHOUETTE else profile.homeDisplayStyle
        }
    }

    val activeFillSegments = remember(homePrefs.waterFillMode, summary.segments, summary.totalEffectiveHydrationMl) {
        when (homePrefs.waterFillMode) {
            "by_type" -> summary.segments
            "by_time" -> {
                val hour = LocalTime.now().hour
                val hex = when {
                    hour < 12 -> 0xFF38BDF8L
                    hour < 17 -> 0xFF2563EBL
                    else -> 0xFF6366F1L
                }
                listOf(
                    DrinkColorSegment(
                        drinkTypeId = "time",
                        drinkName = "Hydration",
                        colorHex = hex,
                        effectiveHydrationMl = summary.totalEffectiveHydrationMl,
                        rawVolumeMl = summary.totalEffectiveHydrationMl,
                        shareOfIntake = 1.0
                    )
                )
            }
            else -> emptyList()
        }
    }

    val expectedTimeOfDayProgress = remember(snapshot.reminderSettings) {
        val r = snapshot.reminderSettings
        val now = LocalTime.now()
        val nowMin = now.hour * 60.0 + now.minute
        val startMin = r.startHour * 60.0 + r.startMinute
        val endMin = maxOf(startMin + 60.0, r.endHour * 60.0 + r.endMinute)
        ((nowMin - startMin) / (endMin - startMin)).coerceIn(0.0, 1.0).toFloat()
    }

    val motionFluid by rememberMotionFluidState(enabled = profile.tiltPhysicsEnabled)
    var splashEnergy by remember { mutableFloatStateOf(0f) }
    var splashNonce by remember { mutableIntStateOf(0) }
    var lastLoggedColor by remember { mutableStateOf(accent) }

    var showQuickCupsMenu by remember { mutableStateOf(false) }
    var isDragSelecting by remember { mutableStateOf(false) }
    var hoveredBubbleId by remember { mutableStateOf<String?>(null) }
    var showOtherDrinksFullScreen by remember { mutableStateOf(false) }
    var showNlFullScreen by remember { mutableStateOf(openNlSheetInitially) }
    var showTodayDrawer by remember { mutableStateOf(false) }
    var showCharacterMenu by remember { mutableStateOf(false) }
    var showCharacterPicker by remember { mutableStateOf(false) }
    var showTipJarDialog by remember { mutableStateOf(false) }
    val gestureScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val orbitRadiusPx = with(density) { 92.dp.toPx() }
    val cupAngles = remember { listOf(-150.0, -90.0, -30.0, 30.0) }
    val voiceAngle = 150.0
    val voiceBubbleId = "__voice_log__"

    val plusRotation by animateFloatAsState(
        targetValue = if (showQuickCupsMenu) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.72f),
        label = "plus_rotate"
    )

    LaunchedEffect(openNlSheetInitially) {
        if (openNlSheetInitially) {
            showNlFullScreen = true
            onNlSheetConsumed()
        }
    }

    LaunchedEffect(splashNonce) {
        if (splashNonce > 0) {
            splashEnergy = 1f
            while (splashEnergy >= 0.02f) {
                delay(33)
                splashEnergy *= 0.90f
            }
            splashEnergy = 0f
        }
    }

    fun fmt(ml: Double) = HydrationCalculator.formatVolume(ml, profile.unitSystem)

    fun triggerLogFeedback(entry: DrinkEntry?) {
        if (entry != null) {
            lastLoggedColor = Color(entry.colorHex)
        }
        splashNonce++
        if (snapshot.todaySummary.goalMet) {
            HapticsController.playGoalCelebration(context, profile.hapticsEnabled)
        } else {
            HapticsController.playPourSplash(context, profile.hapticsEnabled && profile.waterHapticsEnabled)
        }
        if (snapshot.overhydrationStatus.severity != OverhydrationSeverity.NONE) {
            HapticsController.playOverhydrationWarning(context, profile.hapticsEnabled)
        }
        onAfterLog(entry)
    }

    var footerAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60)
        footerAppeared = true
    }

    val quickCups = snapshot.cups.take(4)
    val latestShowMenu by rememberUpdatedState(showQuickCupsMenu)
    val latestCups by rememberUpdatedState(quickCups)
    val characterInteraction = remember { MutableInteractionSource() }
    val backdropInteraction = remember { MutableInteractionSource() }
    val footerInteraction = remember { MutableInteractionSource() }

    val wheelExpand by animateFloatAsState(
        targetValue = if (showQuickCupsMenu) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
        label = "wheel_expand"
    )

    val hoveredLabel = remember(hoveredBubbleId, quickCups, snapshot.allDrinks, profile.unitSystem) {
        when (val id = hoveredBubbleId) {
            null -> null
            voiceBubbleId -> "Voice Log"
            else -> quickCups.firstOrNull { it.id == id }?.let { cup ->
                val d = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snapshot.allDrinks)
                "${d.name} · ${fmt(cup.volumeMl)}"
            }
        }
    }

    @Composable
    fun ProgressFooterContent(interactive: Boolean) {
        val displayVolume = if (footerAppeared) summary.totalEffectiveHydrationMl else 0.0
        val displayPercent = if (footerAppeared) summary.progressPercent else 0
        val displayRatio = if (footerAppeared) summary.progressRatio.toFloat().coerceIn(0f, 1f) else 0f

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            interactionSource = footerInteraction,
                            indication = null
                        ) {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            showTodayDrawer = true
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(bottom = 8.dp)
        ) {
            if (snapshot.goalBreakdown.workoutBoostMl > 0.0) {
                val dyn = snapshot.dynamicGoalContext
                val workoutDetail = buildList {
                    if (dyn.workoutMinutesToday > 0) add("${dyn.workoutMinutesToday}m workout")
                    if (dyn.activeCaloriesBurnedToday >= 1.0) add("${dyn.activeCaloriesBurnedToday.roundToInt()} kcal")
                }.joinToString(" · ")
                Surface(
                    color = Color(0xFF10B981).copy(alpha = 0.13f),
                    shape = CircleShape,
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Text(
                        text = buildString {
                            append("🏃 +${fmt(snapshot.goalBreakdown.workoutBoostMl)} workout boost")
                            if (workoutDetail.isNotEmpty()) append(" ($workoutDetail)")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF059669),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                NumericFlipText(
                    text = "${fmt(displayVolume)} • $displayPercent%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (summary.goalMet) "Goal Reached!" else "Remaining: ${fmt(summary.remainingMl)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (summary.goalMet) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            SmoothCapsuleProgressBar(
                progress = displayRatio,
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                height = 11.dp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.06f),
                        MaterialTheme.colorScheme.background,
                        accent.copy(alpha = 0.025f)
                    )
                )
            )
    ) {
        // LAYER 1: Main Home Content (character + floating top corner controls + progress footer)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showQuickCupsMenu) Modifier.blur(8.dp) else Modifier)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            // Centered full-height column so the character stays large and is NEVER squished by side buttons
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (overhydration.severity != OverhydrationSeverity.NONE && overhydration.message != null) {
                    Spacer(Modifier.height(74.dp))
                    Surface(
                        color = Color(0xFFFFF3E0),
                        contentColor = Color(0xFFE65100),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null)
                            Text(overhydration.message!!, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                } else {
                    Spacer(Modifier.height(10.dp))
                }

                // Large, generously sized original character / vessel (zero ripple on tap/long-press!)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight(0.92f)
                            .widthIn(min = 210.dp, max = 270.dp)
                            .heightIn(min = 320.dp, max = 460.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TiltLiquidVessel(
                            progress = summary.progressRatio,
                            style = activeDisplayStyle,
                            silhouette = profile.silhouetteVariant,
                            characterId = profile.selectedCharacterId,
                            segments = activeFillSegments,
                            accentColor = accent,
                            tiltAngle = motionFluid.tiltAngle,
                            splashEnergy = splashEnergy,
                            enable360Physics = profile.tiltPhysicsEnabled,
                            gravityX = motionFluid.gravityX,
                            gravityY = motionFluid.gravityY,
                            accelX = motionFluid.accelX,
                            accelY = motionFluid.accelY,
                            pourTrigger = if (homePrefs.fillFromBottom) 0 else splashNonce,
                            pourColor = lastLoggedColor,
                            modifier = Modifier
                                .fillMaxSize()
                                .combinedClickable(
                                    interactionSource = characterInteraction,
                                    indication = null,
                                    onClick = {
                                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                                        showQuickCupsMenu = !showQuickCupsMenu
                                    },
                                    onLongClick = {
                                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                                        showCharacterMenu = true
                                    }
                                )
                        )

                        // Optional Water Level Indicator (dashed expected hydration target line + %)
                        if (homePrefs.waterLevelIndicator && homePrefs.homeLayout != "ring") {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val yDp = (maxHeight * (1f - expectedTimeOfDayProgress)).coerceIn(14.dp, maxHeight - 14.dp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset(y = yDp - 10.dp)
                                ) {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.weight(1f).height(2.dp)) {
                                        drawLine(
                                            color = accent.copy(alpha = 0.78f),
                                            start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                                            end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2f),
                                            strokeWidth = 2.dp.toPx(),
                                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            "${(expectedTimeOfDayProgress * 100).roundToInt()}%",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showCharacterMenu,
                        onDismissRequest = { showCharacterMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Change Character") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            onClick = {
                                showCharacterMenu = false
                                showCharacterPicker = true
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Exact vertical reservation for the floating + / ≡ row in Layer 3
                Spacer(Modifier.height(66.dp))

                Spacer(Modifier.height(14.dp))

                ProgressFooterContent(interactive = true)
            }

            // Floating Top-Left Calendar Badge (controlled by Home Screen -> Calendar toggle!)
            if (homePrefs.showCalendar) {
            val today = remember { LocalDate.now() }
            val timeStr = remember { LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a")) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable {
                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                        onOpenHistory()
                    }
                ) {
                    Column(
                        modifier = Modifier.width(60.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = today.dayOfMonth.toString(),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(accent)
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            }

            // Floating Top-Right Action Buttons (Smart Log, optional Share, Tip Jar — never pushes character down!)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                val sideBtnColors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
                FilledTonalIconButton(
                    onClick = {
                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                        showNlFullScreen = true
                    },
                    colors = sideBtnColors,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = "Smart voice and text log",
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (homePrefs.showShareButton) {
                    FilledTonalIconButton(
                        onClick = {
                            val shareText = "I'm at ${summary.progressPercent}% (${fmt(summary.totalEffectiveHydrationMl)} / ${fmt(summary.goalMl)}) of my daily hydration goal in NeerMinder! 💧"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Progress"))
                        },
                        colors = sideBtnColors,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Share progress",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = {
                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                        showTipJarDialog = true
                    },
                    colors = sideBtnColors,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Rounded.Favorite,
                        contentDescription = "Open Tip Jar",
                        tint = Color(0xFFEC4899),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // LAYER 2: Clean translucent backdrop veil (ZERO ripple on dismiss!)
        AnimatedVisibility(
            visible = showQuickCupsMenu,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize().zIndex(5f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = backdropInteraction,
                        indication = null
                    ) {
                        showQuickCupsMenu = false
                    }
            )
        }

        // LAYER 3: Unblurred + / × button anchored in exact same position with radial quick-cup wheel springing right out of it!
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .zIndex(10f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(44.dp))

                // Anchor Box centered directly on the 66dp + button so orbital bubbles expand right out of its center!
                Box(contentAlignment = Alignment.Center) {
                    // Live floating hover label pill while drag-selecting
                    if (isDragSelecting && hoveredLabel != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.offset(y = (-156).dp)
                        ) {
                            Text(
                                text = hoveredLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // 4 Quick Cup bubbles + Voice Log bubble smoothly springing from (0,0) to orbital positions
                    if (wheelExpand > 0.01f) {
                        quickCups.forEachIndexed { idx, cup ->
                            val rad = cupAngles[idx % cupAngles.size] * PI / 180.0
                            val dx = (cos(rad) * orbitRadiusPx * wheelExpand).roundToInt()
                            val dy = (sin(rad) * orbitRadiusPx * wheelExpand).roundToInt()
                            val drink = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snapshot.allDrinks)
                            val bubbleColor = Color(drink.colorHex)
                            val isHovered = hoveredBubbleId == cup.id
                            val hoverScale by animateFloatAsState(
                                targetValue = if (isHovered) 1.24f else if (hoveredBubbleId != null) 0.90f else 1f,
                                animationSpec = spring(dampingRatio = 0.68f),
                                label = "cup_hover_scale"
                            )
                            val combinedScale = (0.25f + 0.75f * wheelExpand) * hoverScale

                            Surface(
                                shape = CircleShape,
                                color = bubbleColor,
                                border = if (isHovered) BorderStroke(3.dp, Color.White) else null,
                                shadowElevation = if (isHovered) 14.dp else 8.dp,
                                modifier = Modifier
                                    .offset { IntOffset(dx, dy) }
                                    .scale(combinedScale)
                                    .alpha(wheelExpand.coerceIn(0f, 1f))
                                    .zIndex(if (isHovered) 5f else 1f)
                                    .size(66.dp)
                                    .clickable(
                                        enabled = showQuickCupsMenu && !isDragSelecting,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        val entry = controller.logCup(cup.id)
                                        triggerLogFeedback(entry)
                                        showQuickCupsMenu = false
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    OriginalDrinkIcon(
                                        iconKey = cup.iconKey,
                                        color = Color.White,
                                        size = 24.dp,
                                        monochromeWhite = true
                                    )
                                    Text(
                                        fmt(cup.volumeMl),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Voice Log orbital bubble at 150° (lower-left — controlled by Home Screen -> Voice Log in Menu)
                        if (homePrefs.voiceInMenu) {
                        val voiceRad = voiceAngle * PI / 180.0
                        val voiceHovered = hoveredBubbleId == voiceBubbleId
                        val voiceHoverScale by animateFloatAsState(
                            targetValue = if (voiceHovered) 1.24f else if (hoveredBubbleId != null) 0.90f else 1f,
                            animationSpec = spring(dampingRatio = 0.68f),
                            label = "voice_hover_scale"
                        )
                        val voiceCombinedScale = (0.25f + 0.75f * wheelExpand) * voiceHoverScale
                        Surface(
                            shape = CircleShape,
                            color = accent,
                            border = if (voiceHovered) BorderStroke(3.dp, Color.White) else null,
                            shadowElevation = if (voiceHovered) 14.dp else 8.dp,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (cos(voiceRad) * orbitRadiusPx * wheelExpand).roundToInt(),
                                        (sin(voiceRad) * orbitRadiusPx * wheelExpand).roundToInt()
                                    )
                                }
                                .scale(voiceCombinedScale)
                                .alpha(wheelExpand.coerceIn(0f, 1f))
                                .zIndex(if (voiceHovered) 5f else 1f)
                                .size(66.dp)
                                .clickable(
                                    enabled = showQuickCupsMenu && !isDragSelecting,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    showQuickCupsMenu = false
                                    showNlFullScreen = true
                                }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Voice Log", tint = Color.White, modifier = Modifier.size(22.dp))
                                Text("Voice Log", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        }
                    }

                    // Central + / × button (stays pixel-locked in place; supports tap AND hold-drag-release!)
                    Surface(
                        shape = CircleShape,
                        color = accent,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(66.dp)
                            .zIndex(8f)
                            .pointerInput(Unit) {
                                val halfSize = size.width / 2f
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var dragging = false
                                    var activeHover: String? = null
                                    val holdJob = gestureScope.launch {
                                        delay(190L)
                                        if (!latestShowMenu) {
                                            dragging = true
                                            isDragSelecting = true
                                            showQuickCupsMenu = true
                                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                                        }
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            holdJob.cancel()
                                            if (dragging) {
                                                val chosen = activeHover
                                                isDragSelecting = false
                                                hoveredBubbleId = null
                                                showQuickCupsMenu = false
                                                if (chosen == voiceBubbleId) {
                                                    HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                    showNlFullScreen = true
                                                } else if (chosen != null) {
                                                    latestCups.firstOrNull { it.id == chosen }?.let { cup ->
                                                        val entry = controller.logCup(cup.id)
                                                        triggerLogFeedback(entry)
                                                    }
                                                }
                                            } else {
                                                HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                showQuickCupsMenu = !latestShowMenu
                                            }
                                            break
                                        }

                                        val dx = change.position.x - halfSize
                                        val dy = change.position.y - halfSize
                                        val distCenter = hypot(dx, dy)

                                        if (!dragging && distCenter > 42f) {
                                            holdJob.cancel()
                                            dragging = true
                                            isDragSelecting = true
                                            if (!latestShowMenu) {
                                                showQuickCupsMenu = true
                                                HapticsController.playLightTap(context, profile.hapticsEnabled)
                                            }
                                        }

                                        if (dragging) {
                                            change.consume()
                                            val nextHover = if (distCenter < 72f || distCenter > orbitRadiusPx * 2.15f) {
                                                null
                                            } else {
                                                var bestId: String? = null
                                                var bestDist = orbitRadiusPx * 0.74f
                                                latestCups.forEachIndexed { idx, cup ->
                                                    val rad = cupAngles[idx % cupAngles.size] * PI / 180.0
                                                    val bx = (cos(rad) * orbitRadiusPx).toFloat()
                                                    val by = (sin(rad) * orbitRadiusPx).toFloat()
                                                    val d = hypot(dx - bx, dy - by)
                                                    if (d < bestDist) {
                                                        bestDist = d
                                                        bestId = cup.id
                                                    }
                                                }
                                                val vRad = voiceAngle * PI / 180.0
                                                val vd = hypot(
                                                    dx - (cos(vRad) * orbitRadiusPx).toFloat(),
                                                    dy - (sin(vRad) * orbitRadiusPx).toFloat()
                                                )
                                                if (vd < bestDist) bestId = voiceBubbleId
                                                bestId
                                            }
                                            if (nextHover != activeHover) {
                                                activeHover = nextHover
                                                hoveredBubbleId = nextHover
                                                if (nextHover != null) {
                                                    HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Quick add cups — tap or hold and slide",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp).rotate(plusRotation)
                            )
                        }
                    }
                }

                // Other Drinks button (fades cleanly when orbital wheel opens so zero overlap)
                FilledTonalIconButton(
                    onClick = {
                        if (!showQuickCupsMenu) {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            showOtherDrinksFullScreen = true
                        }
                    },
                    enabled = !showQuickCupsMenu,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .size(44.dp)
                        .alpha(1f - wheelExpand.coerceIn(0f, 1f))
                        .scale(1f - 0.3f * wheelExpand.coerceIn(0f, 1f))
                ) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Other drinks", modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Invisible mirror of ProgressFooterContent so the + button aligns pixel-identically with Layer 1!
            Box(modifier = Modifier.alpha(0f)) {
                ProgressFooterContent(interactive = false)
            }
        }
    }

    // Full-screen "Other Drinks" dialog (clean 3-row pill rail + numeric keypad)
    if (showOtherDrinksFullScreen) {
        Dialog(
            onDismissRequest = { showOtherDrinksFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            FullScreenOtherDrinksView(
                snapshot = snapshot,
                onDismiss = { showOtherDrinksFullScreen = false },
                onOpenVoice = {
                    showOtherDrinksFullScreen = false
                    showNlFullScreen = true
                },
                onLog = { vol, drinkId, note ->
                    val entry = controller.logDrink(vol, drinkId, note, LogSource.MANUAL)
                    triggerLogFeedback(entry)
                    showOtherDrinksFullScreen = false
                }
            )
        }
    }

    // Full-screen Smart Natural Language dialog
    if (showNlFullScreen) {
        Dialog(
            onDismissRequest = { showNlFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            FullScreenSmartLogView(
                snapshot = snapshot,
                controller = controller,
                onDismiss = { showNlFullScreen = false },
                onLogItems = { items ->
                    val entries = controller.logParsedDrinks(items)
                    entries.forEach { triggerLogFeedback(it) }
                    showNlFullScreen = false
                }
            )
        }
    }

    if (showCharacterPicker) {
        CharacterSelectionDialog(
            snapshot = snapshot,
            onDismiss = { showCharacterPicker = false },
            onSelect = { style, id ->
                controller.updateProfile { it.copy(homeDisplayStyle = style, selectedCharacterId = id) }
                showCharacterPicker = false
            }
        )
    }

    if (showTipJarDialog) {
        Dialog(
            onDismissRequest = { showTipJarDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                TipJarScreen(
                    accent = accent,
                    onDismiss = { showTipJarDialog = false }
                )
            }
        }
    }

    if (showTodayDrawer) {
        ModalBottomSheet(onDismissRequest = { showTodayDrawer = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Today's Drinks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (snapshot.todayEntries.isEmpty()) {
                    Text("No drinks logged yet today.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(snapshot.todayEntries, key = { it.id }) { entry ->
                            val drink = DefaultCatalog.findDrink(entry.drinkTypeId, snapshot.allDrinks)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    DrinkIconBadge(iconKey = drink.iconKey, tint = Color(entry.colorHex))
                                    Column {
                                        Text(entry.drinkName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Water eq: ${if (entry.effectiveHydrationMl >= 0) "+" else ""}${fmt(entry.effectiveHydrationMl)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (entry.effectiveHydrationMl < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(fmt(entry.volumeMl), fontWeight = FontWeight.Bold)
                                    IconButton(onClick = {
                                        controller.deleteEntry(entry.id)
                                        onAfterLog(null)
                                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete") }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenOtherDrinksView(
    snapshot: NeerMinderSnapshot,
    onDismiss: () -> Unit,
    onOpenVoice: () -> Unit,
    onLog: (Double, String, String?) -> Unit
) {
    val appUnits = snapshot.profile.unitSystem
    val allEntryUnits = remember {
        listOf(UnitSystem.US_OZ, UnitSystem.UK_OZ, UnitSystem.METRIC_ML, UnitSystem.METRIC_L, UnitSystem.US_PT)
    }
    var entryUnit by remember { mutableStateOf(appUnits) }
    var showUnitMenu by remember { mutableStateOf(false) }
    val unitSuffix = HydrationCalculator.unitLabel(entryUnit)
    var selectedDrinkId by remember { mutableStateOf("water") }
    var amountText by remember {
        mutableStateOf(
            when (appUnits) {
                UnitSystem.METRIC_ML -> "250"
                UnitSystem.METRIC_L -> "0.25"
                UnitSystem.US_PT -> "1"
                else -> "8"
            }
        )
    }
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }

    val selectedDrink = snapshot.allDrinks.firstOrNull { it.id == selectedDrinkId } ?: snapshot.allDrinks.first()
    val filteredDrinks = remember(snapshot.allDrinks, query) {
        if (query.isBlank()) snapshot.allDrinks
        else snapshot.allDrinks.filter { it.name.contains(query, ignoreCase = true) }
    }
    val rows = remember(filteredDrinks) {
        val r = listOf(mutableListOf<DrinkType>(), mutableListOf(), mutableListOf())
        filteredDrinks.forEachIndexed { idx, d -> r[idx % 3].add(d) }
        r
    }

    val displayVal = amountText.toDoubleOrNull() ?: 0.0
    val volumeMl = HydrationCalculator.fromDisplayVolume(displayVal, entryUnit)
    val effectiveMl = HydrationCalculator.computeEffectiveHydrationMl(volumeMl, selectedDrink)
    val accent = accentColorFor(snapshot.profile.accentPalette)
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, appUnits, twoDecimals = snapshot.profile.showTwoDecimals) }

    fun unitMenuTitle(u: UnitSystem): String = when (u) {
        UnitSystem.US_OZ -> "US Fluid Ounces (oz)"
        UnitSystem.UK_OZ -> "UK Fluid Ounces (uk oz)"
        UnitSystem.METRIC_ML -> "Milliliters (ml)"
        UnitSystem.METRIC_L -> "Liters (L)"
        UnitSystem.US_PT -> "US Pints (pt)"
    }

    fun applyEntryUnit(target: UnitSystem) {
        val rawVal = amountText.toDoubleOrNull() ?: 0.0
        entryUnit = target
        if (rawVal > 0.0) {
            val candidateMl = HydrationCalculator.fromDisplayVolume(rawVal, target)
            if (candidateMl < 10.0 || candidateMl > 5000.0) {
                amountText = "0"
            }
        }
    }

    fun cycleEntryUnit() {
        val idx = allEntryUnits.indexOf(entryUnit).coerceAtLeast(0)
        applyEntryUnit(allEntryUnits[(idx + 1) % allEntryUnits.size])
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(onClick = onOpenVoice) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice log", tint = accent)
                }
                Text("Other Drinks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = accent)
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Large Centered Readout (Tap to cycle unit; long-press for quick unit menu!)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = { cycleEntryUnit() },
                                    onLongClick = { showUnitMenu = true }
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = amountText.ifEmpty { "0" },
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(unitSuffix, fontWeight = FontWeight.Bold, color = accent)
                                    Icon(Icons.Rounded.Sync, contentDescription = "Switch unit", tint = accent, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        DropdownMenu(
                            expanded = showUnitMenu,
                            onDismissRequest = { showUnitMenu = false }
                        ) {
                            allEntryUnits.forEach { u ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = unitMenuTitle(u),
                                            fontWeight = if (u == entryUnit) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = if (u == entryUnit) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = accent) }
                                    } else null,
                                    onClick = {
                                        showUnitMenu = false
                                        applyEntryUnit(u)
                                    }
                                )
                            }
                        }
                    }
                    Text(selectedDrink.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (kotlin.math.abs(selectedDrink.hydrationFactor - 1.0) > 0.01 && displayVal > 0) {
                        Text(
                            text = "${if (effectiveMl >= 0) "+" else ""}${fmt(effectiveMl)} water eq (${(selectedDrink.hydrationFactor * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (effectiveMl < 0) MaterialTheme.colorScheme.error else accent
                        )
                    }
                }

                if (showSearch) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Filter drinks...") },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 3-Row Horizontal Drink Pill Rail
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { rowDrinks ->
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rowDrinks, key = { it.id }) { drink ->
                                val selected = drink.id == selectedDrinkId
                                val dColor = Color(drink.colorHex)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) dColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.clickable { selectedDrinkId = drink.id }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OriginalDrinkIcon(iconKey = drink.iconKey, color = dColor, size = 20.dp)
                                        Text(
                                            drink.name,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) dColor else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // Numeric Keypad
                val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "⌫"))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    keys.forEach { keyRow ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            keyRow.forEach { key ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clickable {
                                            when (key) {
                                                "⌫" -> if (amountText.isNotEmpty()) amountText = amountText.dropLast(1)
                                                "." -> if (!amountText.contains(".")) amountText = if (amountText.isEmpty()) "0." else "$amountText."
                                                else -> amountText = if (amountText == "0") key else if (amountText.length < 6) amountText + key else amountText
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (key == "⌫") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { if (volumeMl > 0) onLog(volumeMl, selectedDrinkId, null) },
                    enabled = displayVal > 0,
                    shape = CircleShape,
                    modifier = Modifier.width(196.dp).height(48.dp)
                ) {
                    Text("Add", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
            }

            FilledTonalIconButton(
                onClick = {
                    showSearch = !showSearch
                    if (!showSearch) query = ""
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = "Search drinks")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenSmartLogView(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    onDismiss: () -> Unit,
    onLogItems: (List<com.neerminder.shared.nlp.ParsedDrinkItem>) -> Unit
) {
    val maxChars = 300
    var phrase by remember { mutableStateOf("") }
    var searchRevision by remember { mutableIntStateOf(0) }
    var loggedIndices by remember { mutableStateOf(setOf<Int>()) }
    val parsed = remember(phrase, searchRevision) {
        controller.parseNaturalLanguage(phrase)
    }
    LaunchedEffect(phrase, searchRevision) {
        loggedIndices = emptySet()
    }
    val remaining = parsed.filterIndexed { idx, _ -> idx !in loggedIndices }
    val accent = accentColorFor(snapshot.profile.accentPalette)
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault()) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            phrase = spoken.take(maxChars)
            searchRevision++
        }
    }

    val launchVoice = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you drank and when...")
        }
        runCatching { voiceLauncher.launch(intent) }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Voice Log", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = accent)
                    }
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 36.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                if (remaining.isNotEmpty()) {
                    Button(
                        onClick = { onLogItems(remaining) },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text(
                            if (remaining.size == parsed.size) "Log All" else "Log All (${remaining.size})",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        )
                    }
                } else {
                    FloatingActionButton(
                        onClick = { launchVoice() },
                        shape = CircleShape,
                        containerColor = accent,
                        contentColor = Color.White,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Speak drinks", modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Voice & Text Water Logging",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${phrase.length}/$maxChars",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it.take(maxChars) },
                    placeholder = { Text("Type or speak your Drink (e.g., 10 oz Juice, 10 oz Water)") },
                    minLines = 4,
                    maxLines = 6,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (phrase.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = {
                                phrase = ""
                                loggedIndices = emptySet()
                            }
                        ) {
                            Text("Start again", color = accent, fontSize = 16.sp)
                        }

                        Button(
                            onClick = { searchRevision++ },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)
                        ) {
                            Text("Search", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        }

                        IconButton(onClick = { launchVoice() }) {
                            Icon(Icons.Rounded.Mic, contentDescription = "Voice dictation", tint = accent)
                        }
                    }
                }
            }

            if (parsed.isNotEmpty()) {
                items(parsed.indices.toList()) { idx ->
                    val item = parsed[idx]
                    val isLogged = idx in loggedIndices
                    val drink = DefaultCatalog.findDrink(item.drinkTypeId, snapshot.allDrinks)
                    val volStr = HydrationCalculator.formatVolume(
                        item.volumeMl,
                        snapshot.profile.unitSystem,
                        includeUnit = true,
                        twoDecimals = snapshot.profile.showTwoDecimals
                    ).replace(" oz", "oz").replace(" ml", "ml")
                    val eqMl = HydrationCalculator.computeEffectiveHydrationMl(item.volumeMl, drink)
                    val titleLine = if (abs(drink.hydrationFactor - 1.0) > 0.01) {
                        val eqNum = HydrationCalculator.formatVolume(
                            eqMl,
                            snapshot.profile.unitSystem,
                            includeUnit = false,
                            twoDecimals = snapshot.profile.showTwoDecimals
                        )
                        "${item.drinkName} - $volStr ($eqNum)"
                    } else {
                        "${item.drinkName} - $volStr"
                    }
                    val tsMs = item.timestampEpochMs ?: System.currentTimeMillis()
                    val zoned = Instant.ofEpochMilli(tsMs).atZone(ZoneId.systemDefault())
                    val isYesterday = zoned.toLocalDate().isEqual(LocalDate.now().minusDays(1))
                    val timeStr = (if (isYesterday) "Yesterday, " else "") + zoned.format(timeFormatter)

                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        tonalElevation = 1.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                DualToneIconBadge(
                                    icon = drinkIconFor(drink.iconKey),
                                    tint = Color(drink.colorHex),
                                    size = 44.dp,
                                    iconSize = 22.dp
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(titleLine, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    Text(
                                        timeStr,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            IconButton(
                                enabled = !isLogged,
                                onClick = {
                                    controller.logParsedDrinks(listOf(item))
                                    val updated = loggedIndices + idx
                                    loggedIndices = updated
                                    if (updated.size >= parsed.size) {
                                        onDismiss()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isLogged) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircle,
                                    contentDescription = if (isLogged) "Logged" else "Log ${item.drinkName}",
                                    tint = if (isLogged) Color(0xFF22C55E) else accent,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

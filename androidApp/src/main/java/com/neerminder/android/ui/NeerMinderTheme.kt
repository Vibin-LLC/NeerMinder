package com.neerminder.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.R
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.AccentPalette
import com.neerminder.shared.model.AppThemeMode
import com.neerminder.shared.model.BiologicalProfile
import com.neerminder.shared.model.LifeStageAdjustment
import com.neerminder.shared.model.UnitSystem
import java.util.Locale
import kotlin.math.roundToInt

val RighteousFontFamily = FontFamily(Font(R.font.righteous_regular))

fun accentColorFor(palette: AccentPalette): Color = when (palette) {
    AccentPalette.OCEAN -> Color(0xFF2B8CEE)
    AccentPalette.LAGOON -> Color(0xFF06B6D4)
    AccentPalette.PINK -> Color(0xFFEC4899)
    AccentPalette.CORAL -> Color(0xFFF46B5C)
    AccentPalette.INDIGO -> Color(0xFF6366F1)
    AccentPalette.EMERALD -> Color(0xFF10B981)
    AccentPalette.SUNSET -> Color(0xFFF59E0B)
}

fun accentDisplayName(palette: AccentPalette): String = when (palette) {
    AccentPalette.OCEAN -> "Ocean Blue"
    AccentPalette.LAGOON -> "Lagoon Teal"
    AccentPalette.PINK -> "Blossom Pink"
    AccentPalette.CORAL -> "Coral"
    AccentPalette.INDIGO -> "Indigo"
    AccentPalette.EMERALD -> "Emerald"
    AccentPalette.SUNSET -> "Sunset"
}

fun defaultAccentFor(
    sex: BiologicalProfile,
    lifeStage: LifeStageAdjustment = LifeStageAdjustment.NONE
): AccentPalette {
    if (lifeStage == LifeStageAdjustment.PREGNANT || lifeStage == LifeStageAdjustment.BREASTFEEDING) {
        return AccentPalette.INDIGO
    }
    return when (sex) {
        BiologicalProfile.FEMALE -> AccentPalette.PINK
        BiologicalProfile.MALE -> AccentPalette.OCEAN
        BiologicalProfile.OTHER -> AccentPalette.OCEAN
    }
}

/** True when the device locale defaults to metric units (kg / mL), false for US/imperial locales (lbs / oz). */
fun isMetricLocaleDefault(): Boolean {
    val country = Locale.getDefault().country.uppercase(Locale.US)
    return country !in setOf("US", "LR", "MM")
}

fun defaultLocaleUnitSystem(): UnitSystem {
    val country = Locale.getDefault().country.uppercase(Locale.US)
    return when (country) {
        "US", "LR", "MM" -> UnitSystem.US_OZ
        else -> UnitSystem.METRIC_ML
    }
}

/**
 * Renders "Vibin LLC" in the official Righteous typeface with a #7D3AF2 purple dot
 * and white dotless `ı` (\u0131) stem on only the second `i` letter.
 */
@Composable
fun VibinLLCWordmark(fontSize: TextUnit = 18.sp, modifier: Modifier = Modifier) {
    val vibinPurple = Color(0xFF7D3AF2)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF1A1729), Color(0xFF291F40)))
            )
            .border(1.dp, vibinPurple.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Vib", fontFamily = RighteousFontFamily, fontSize = fontSize, color = Color.White)
        VibinLetterI(fontSize, vibinPurple)
        Text("n LLC", fontFamily = RighteousFontFamily, fontSize = fontSize, color = Color.White)
    }
}

@Composable
private fun VibinLetterI(fontSize: TextUnit, purple: Color) {
    Box {
        Text("i", fontFamily = RighteousFontFamily, fontSize = fontSize, color = purple)
        Text("\u0131", fontFamily = RighteousFontFamily, fontSize = fontSize, color = Color.White)
    }
}

/**
 * Intuitive vertical grid swatch selector for AccentPalette showing actual color circles & names
 * (3 columns, fits cleanly inside any vertically scrolling screen).
 */
@Composable
fun AccentColorPaletteGrid(
    selected: AccentPalette,
    onSelect: (AccentPalette) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    val ordered = remember {
        listOf(
            AccentPalette.OCEAN,
            AccentPalette.PINK,
            AccentPalette.LAGOON,
            AccentPalette.INDIGO,
            AccentPalette.EMERALD,
            AccentPalette.CORAL,
            AccentPalette.SUNSET
        )
    }
    val rows = remember(ordered, columns) { ordered.chunked(columns) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { pal ->
                    val swatch = accentColorFor(pal)
                    val isSelected = pal == selected
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (isSelected) swatch.copy(alpha = 0.13f)
                                else MaterialTheme.colorScheme.surfaceContainerLow
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) swatch.copy(alpha = 0.72f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable { onSelect(pal) }
                            .padding(vertical = 12.dp, horizontal = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(54.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .border(2.5.dp, swatch, CircleShape)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(swatch.copy(alpha = 0.80f), swatch))),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            accentDisplayName(pal),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) swatch else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AccentColorSwatchRow(
    selected: AccentPalette,
    onSelect: (AccentPalette) -> Unit,
    modifier: Modifier = Modifier
) {
    AccentColorPaletteGrid(selected = selected, onSelect = onSelect, modifier = modifier)
}

/**
 * Clean, intuitive numeric weight input with quick `-` / `+` stepper buttons and unit toggle (lbs / kg).
 * Shared across Onboarding and Settings → Profile.
 */
@Composable
fun WeightStepperEditor(
    weightKg: Double,
    useMetricKg: Boolean,
    accent: Color,
    onWeightKgChange: (Double) -> Unit,
    onUseMetricChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    fun formatDisplay(kg: Double, metric: Boolean): String {
        return if (metric) {
            val rounded = (kg * 2.0).roundToInt() / 2.0
            if (rounded % 1.0 == 0.0) rounded.roundToInt().toString()
            else String.format(Locale.US, "%.1f", rounded)
        } else {
            (kg / HydrationCalculator.KG_PER_LB).roundToInt().toString()
        }
    }

    var textValue by remember { mutableStateOf(formatDisplay(weightKg, useMetricKg)) }

    // Keep text synchronized when unit toggles or Health Connect updates weight externally
    LaunchedEffect(weightKg, useMetricKg) {
        val currentParsed = textValue.toDoubleOrNull()
        val expected = if (useMetricKg) weightKg else (weightKg / HydrationCalculator.KG_PER_LB)
        if (currentParsed == null || kotlin.math.abs(currentParsed - expected) > 0.45) {
            textValue = formatDisplay(weightKg, useMetricKg)
        }
    }

    fun stepBy(delta: Double) {
        val nextKg = if (useMetricKg) {
            (weightKg + delta).coerceIn(30.0, 220.0)
        } else {
            val nextLbs = ((weightKg / HydrationCalculator.KG_PER_LB).roundToInt() + delta.roundToInt()).coerceIn(66, 485)
            nextLbs * HydrationCalculator.KG_PER_LB
        }
        onWeightKgChange(nextKg)
        textValue = formatDisplay(nextKg, useMetricKg)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalIconButton(
                onClick = { stepBy(if (useMetricKg) -0.5 else -1.0) },
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = accent.copy(alpha = 0.14f),
                    contentColor = accent
                )
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease weight")
            }

            OutlinedTextField(
                value = textValue,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() || (useMetricKg && it == '.') }
                    if (filtered.count { it == '.' } <= 1 && filtered.length <= 5) {
                        textValue = filtered
                        filtered.toDoubleOrNull()?.let { num ->
                            val kg = if (useMetricKg) num else num * HydrationCalculator.KG_PER_LB
                            if (kg in 30.0..220.0) {
                                onWeightKgChange(kg)
                            }
                        }
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = accent
                ),
                suffix = {
                    Text(
                        if (useMetricKg) "kg" else "lbs",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (useMetricKg) KeyboardType.Decimal else KeyboardType.Number
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    cursorColor = accent
                ),
                modifier = Modifier.weight(1f)
            )

            FilledTonalIconButton(
                onClick = { stepBy(if (useMetricKg) 0.5 else 1.0) },
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = accent.copy(alpha = 0.14f),
                    contentColor = accent
                )
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase weight")
            }
        }

        // Clean lbs / kg unit toggle pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(false to "Pounds (lbs)", true to "Kilograms (kg)").forEach { (metric, label) ->
                val selected = useMetricKg == metric
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent else Color.Transparent)
                        .clickable { onUseMetricChange(metric) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * SwiftUI `.contentTransition(.numericText())`-style crisp vertical slot flip animation
 * so values transition cleanly from 0 to their target without counting through ugly decimals.
 */
@Composable
fun NumericFlipText(
    text: String,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(animationSpec = tween(380, easing = FastOutSlowInEasing)) { it / 2 } +
                fadeIn(animationSpec = tween(320)))
                .togetherWith(
                    slideOutVertically(animationSpec = tween(260, easing = FastOutSlowInEasing)) { -it / 2 } +
                        fadeOut(animationSpec = tween(200))
                )
        },
        modifier = modifier,
        label = "numeric_flip"
    ) { value ->
        Text(
            text = value,
            style = style,
            fontWeight = fontWeight,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Single continuous rounded capsule progress bar (avoids Material 3 1.3's split-track gap & stop dot
 * that made a single progress bar look like two separate bars).
 */
@Composable
fun SmoothCapsuleProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 11.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "capsule_progress"
    )
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        if (animated > 0.002f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated.coerceAtLeast(0.02f))
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(color.copy(alpha = 0.84f), color)
                        )
                    )
            )
        }
    }
}

@Composable
fun NeerMinderTheme(
    themeMode: AppThemeMode,
    accentPalette: AccentPalette,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val accent = accentColorFor(accentPalette)
    val colors = if (darkTheme) {
        val bg = Color(0xFF0C1118)
        val surface = Color(0xFF131A24)
        val surfaceLow = Color(0xFF161F2B)
        val surfaceMid = Color(0xFF1B2534)
        val surfaceHigh = Color(0xFF212C3D)
        val surfaceHighest = Color(0xFF273447)
        val primaryContainer = lerp(surface, accent, 0.24f)
        val onPrimaryContainer = lerp(accent, Color.White, 0.65f)
        val secondary = lerp(accent, Color(0xFF94A3B8), 0.25f)
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = lerp(surface, accent, 0.20f),
            onSecondaryContainer = lerp(accent, Color.White, 0.72f),
            tertiary = Color(0xFF38BDF8),
            onTertiary = Color(0xFF082F49),
            tertiaryContainer = Color(0xFF12354D),
            onTertiaryContainer = Color(0xFFBAE6FD),
            background = bg,
            onBackground = Color(0xFFF1F5F9),
            surface = surface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = surfaceMid,
            onSurfaceVariant = Color(0xFF94A3B8),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color(0xFF0A0F15),
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surfaceMid,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = Color(0xFF475569),
            outlineVariant = Color(0xFF293548),
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A)
        )
    } else {
        val bg = lerp(Color(0xFFF5F8FC), accent, 0.03f)
        val surface = Color(0xFFFFFFFF)
        val surfaceLow = lerp(Color(0xFFF7FAFD), accent, 0.025f)
        val surfaceMid = lerp(Color(0xFFF0F5FA), accent, 0.045f)
        val surfaceHigh = lerp(Color(0xFFE9F0F8), accent, 0.065f)
        val surfaceHighest = lerp(Color(0xFFE2ECF6), accent, 0.085f)
        val primaryContainer = lerp(Color.White, accent, 0.14f)
        val onPrimaryContainer = lerp(accent, Color(0xFF0F172A), 0.45f)
        val secondary = lerp(accent, Color(0xFF475569), 0.25f)
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = lerp(Color.White, accent, 0.13f),
            onSecondaryContainer = lerp(accent, Color(0xFF0F172A), 0.42f),
            tertiary = Color(0xFF0EA5E9),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFE0F2FE),
            onTertiaryContainer = Color(0xFF075985),
            background = bg,
            onBackground = Color(0xFF0F172A),
            surface = surface,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = surfaceMid,
            onSurfaceVariant = Color(0xFF526277),
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surfaceMid,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest,
            outline = Color(0xFF94A3B8),
            outlineVariant = Color(0xFFD7E2EE),
            error = Color(0xFFDC2626),
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}

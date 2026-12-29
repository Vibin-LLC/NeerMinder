package com.neerminder.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.R
import com.neerminder.shared.model.AccentPalette
import com.neerminder.shared.model.AppThemeMode
import com.neerminder.shared.model.BiologicalProfile
import com.neerminder.shared.model.LifeStageAdjustment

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
 * Intuitive visual swatch selector for AccentPalette showing actual color circles & names.
 */
@Composable
fun AccentColorSwatchRow(
    selected: AccentPalette,
    onSelect: (AccentPalette) -> Unit,
    modifier: Modifier = Modifier
) {
    val ordered = listOf(
        AccentPalette.OCEAN,
        AccentPalette.PINK,
        AccentPalette.LAGOON,
        AccentPalette.INDIGO,
        AccentPalette.EMERALD,
        AccentPalette.CORAL,
        AccentPalette.SUNSET
    )
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(ordered) { pal ->
            val swatch = accentColorFor(pal)
            val isSelected = pal == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(78.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) swatch.copy(alpha = 0.12f) else Color.Transparent)
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) swatch.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelect(pal) }
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(swatch.copy(alpha = 0.8f), swatch))),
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
                Spacer(Modifier.height(6.dp))
                Text(
                    accentDisplayName(pal),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) swatch else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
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
        darkColorScheme(
            primary = accent,
            secondary = accent.copy(alpha = 0.85f),
            tertiary = Color(0xFF38BDF8),
            background = Color(0xFF0D1117),
            surface = Color(0xFF131922),
            surfaceContainerHighest = Color(0xFF1E2633)
        )
    } else {
        lightColorScheme(
            primary = accent,
            secondary = accent.copy(alpha = 0.85f),
            tertiary = Color(0xFF0EA5E9),
            background = Color(0xFFF7FAFF),
            surface = Color(0xFFFFFFFF),
            surfaceContainerHighest = Color(0xFFEDF4FD)
        )
    }

    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}

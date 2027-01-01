package com.neerminder.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neerminder.shared.model.ActivityLevel
import com.neerminder.shared.model.BiologicalProfile
import com.neerminder.shared.model.HomeDisplayStyle
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlinx.coroutines.launch

data class AndroidCharacterOption(
    val id: String,
    val name: String,
    val category: String,
    val assetPrefix: String?,
    val fallbackStyle: HomeDisplayStyle = HomeDisplayStyle.SILHOUETTE
)

object AndroidAssetCatalog {
    val categories = listOf("Classic", "Active", "Pets", "Summer", "Winter", "Robots", "Memes", "Vessels")

    val characters = listOf(
        AndroidCharacterOption("classic_casual", "Casual", "Classic", "char_classic_casual"),
        AndroidCharacterOption("classic_woman", "Breezy", "Classic", "char_classic_woman"),
        AndroidCharacterOption("fit_girl", "Athletic", "Active", "char_fit_girl"),
        AndroidCharacterOption("active_man", "Lean", "Active", "char_active_man"),
        AndroidCharacterOption("flex_man", "Flex", "Active", "char_flex_man"),
        AndroidCharacterOption("active_pose", "Stride", "Active", "char_active_pose"),
        AndroidCharacterOption("cute_puppy", "Puppy", "Pets", "char_cute_puppy"),
        AndroidCharacterOption("summer_surfer", "Surfer", "Summer", "char_summer_surfer"),
        AndroidCharacterOption("winter_hoodie", "Cozy Parka", "Winter", "char_winter_hoodie"),
        AndroidCharacterOption("robot_retro", "Retro Mecha", "Robots", "char_robot_retro"),
        AndroidCharacterOption("robot_cyber", "Cyber Bot", "Robots", "char_robot_cyber"),
        AndroidCharacterOption("meme_sahur", "Tung Tung Sahur", "Memes", "char_meme_sahur"),
        AndroidCharacterOption("vessel_drop", "Neer Drop", "Vessels", null, HomeDisplayStyle.MASCOT_DROP),
        AndroidCharacterOption("vessel_bottle", "Hydro Bottle", "Vessels", null, HomeDisplayStyle.BOTTLE),
        AndroidCharacterOption("vessel_lotus", "Lotus", "Vessels", null, HomeDisplayStyle.LOTUS)
    )

    val autoDefaultCharacterIds = setOf(
        "classic_casual",
        "classic_woman",
        "fit_girl",
        "active_man"
    )

    /**
     * Picks the smart default character based on biological sex and activity level:
     * - Female + Very Active/Athlete -> `fit_girl` ("Athletic")
     * - Female (other activity levels) -> `classic_woman` ("Breezy")
     * - Male/Other + Very Active/Athlete -> `active_man` ("Lean")
     * - Male/Other (other activity levels) -> `classic_casual` ("Casual")
     */
    fun defaultCharacterId(
        biologicalProfile: BiologicalProfile,
        activityLevel: ActivityLevel
    ): String {
        val isVeryActive = activityLevel == ActivityLevel.ACTIVE || activityLevel == ActivityLevel.ATHLETE
        return when (biologicalProfile) {
            BiologicalProfile.FEMALE -> if (isVeryActive) "fit_girl" else "classic_woman"
            else -> if (isVeryActive) "active_man" else "classic_casual"
        }
    }

    /** Preserves manually picked custom avatars while updating standard defaults automatically. */
    fun resolvedCharacterId(
        currentCharacterId: String,
        biologicalProfile: BiologicalProfile,
        activityLevel: ActivityLevel
    ): String {
        if (currentCharacterId !in autoDefaultCharacterIds) return currentCharacterId
        return defaultCharacterId(biologicalProfile, activityLevel)
    }

    val stickerNames = listOf(
        "neermoji_01_chug",
        "neermoji_02_think",
        "neermoji_03_desert",
        "neermoji_04_gym",
        "neermoji_05_coffee",
        "neermoji_06_victory",
        "neermoji_08_sparkle",
        "neermoji_10_sahur",
        "neermoji_11_fit_hydrate",
        "neermoji_12_fit_victory"
    )

    fun character(id: String): AndroidCharacterOption =
        characters.firstOrNull { it.id == id } ?: characters.first()

    fun loadDrawableBitmap(context: Context, name: String): Bitmap? {
        val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (resId == 0) return null
        return runCatching { BitmapFactory.decodeResource(context.resources, resId) }.getOrNull()
    }
}

private sealed interface CharacterListRow {
    val category: String
    data class Header(override val category: String) : CharacterListRow
    data class GridRow(override val category: String, val options: List<AndroidCharacterOption>) : CharacterListRow
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterSelectionDialog(
    snapshot: NeerMinderSnapshot,
    onDismiss: () -> Unit,
    onSelect: (HomeDisplayStyle, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = snapshot.profile
    val accent = accentColorFor(profile.accentPalette)

    val currentId = when (profile.homeDisplayStyle) {
        HomeDisplayStyle.MASCOT_DROP -> "vessel_drop"
        HomeDisplayStyle.BOTTLE -> "vessel_bottle"
        HomeDisplayStyle.LOTUS -> "vessel_lotus"
        else -> profile.selectedCharacterId
    }

    // Build unified vertically scrollable list across ALL categories + exact header indices for quick-jump!
    val (rows, categoryHeaderIndex) = remember {
        val built = mutableListOf<CharacterListRow>()
        val headerIdx = mutableMapOf<String, Int>()
        for (cat in AndroidAssetCatalog.categories) {
            val catChars = AndroidAssetCatalog.characters.filter { it.category == cat }
            if (catChars.isNotEmpty()) {
                headerIdx[cat] = built.size
                built += CharacterListRow.Header(cat)
                catChars.chunked(3).forEach { chunk ->
                    built += CharacterListRow.GridRow(cat, chunk)
                }
            }
        }
        built to headerIdx
    }

    val listState = rememberLazyListState()
    val chipRowState = rememberLazyListState()

    val activeCategory by remember {
        derivedStateOf {
            rows.getOrNull(listState.firstVisibleItemIndex)?.category
                ?: AndroidAssetCatalog.categories.first()
        }
    }

    LaunchedEffect(Unit) {
        val initialCat = AndroidAssetCatalog.character(currentId).category
        categoryHeaderIndex[initialCat]?.let { idx ->
            if (idx > 0) listState.scrollToItem(idx)
        }
    }

    LaunchedEffect(activeCategory) {
        val chipIdx = AndroidAssetCatalog.categories.indexOf(activeCategory)
        if (chipIdx >= 0) {
            chipRowState.animateScrollToItem(chipIdx)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Characters", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Water-Filled Hero Preview
                TiltLiquidVessel(
                    progress = snapshot.todaySummary.progressRatio.coerceAtLeast(0.42),
                    style = if (profile.homeDisplayStyle == HomeDisplayStyle.RINGS || profile.homeDisplayStyle == HomeDisplayStyle.WAVE) {
                        HomeDisplayStyle.SILHOUETTE
                    } else profile.homeDisplayStyle,
                    silhouette = profile.silhouetteVariant,
                    characterId = profile.selectedCharacterId,
                    segments = snapshot.todaySummary.segments,
                    accentColor = accent,
                    tiltAngle = 0f,
                    splashEnergy = 0f,
                    modifier = Modifier.width(132.dp).height(196.dp)
                )

                Text(
                    AndroidAssetCatalog.character(currentId).name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )

                // Quick-Jump Horizontal Category Tabs
                LazyRow(
                    state = chipRowState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AndroidAssetCatalog.categories) { cat ->
                        val selected = activeCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = {
                                categoryHeaderIndex[cat]?.let { targetIdx ->
                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                }
                            },
                            label = {
                                Text(
                                    cat,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }

                // Unified Vertically Scrollable List of ALL Categories
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(rows.size) { index ->
                        when (val row = rows[index]) {
                            is CharacterListRow.Header -> {
                                Text(
                                    row.category,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = if (index == 0) 2.dp else 8.dp, start = 2.dp)
                                )
                            }
                            is CharacterListRow.GridRow -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    row.options.forEach { opt ->
                                        val selected = currentId == opt.id
                                        val lineBmp = remember(opt.assetPrefix) {
                                            opt.assetPrefix?.let { AndroidAssetCatalog.loadDrawableBitmap(context, "${it}_lineart") }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            border = if (selected) BorderStroke(2.5.dp, accent) else null,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    if (opt.assetPrefix != null) {
                                                        onSelect(HomeDisplayStyle.SILHOUETTE, opt.id)
                                                    } else {
                                                        onSelect(opt.fallbackStyle, opt.id)
                                                    }
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (lineBmp != null) {
                                                    Image(
                                                        bitmap = lineBmp.asImageBitmap(),
                                                        contentDescription = opt.name,
                                                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)),
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.height(100.dp).fillMaxWidth()
                                                    )
                                                } else {
                                                    TiltLiquidVessel(
                                                        progress = 0.35,
                                                        style = opt.fallbackStyle,
                                                        silhouette = profile.silhouetteVariant,
                                                        characterId = opt.id,
                                                        segments = emptyList(),
                                                        accentColor = accent,
                                                        tiltAngle = 0f,
                                                        splashEnergy = 0f,
                                                        modifier = Modifier.height(100.dp).width(70.dp)
                                                    )
                                                }
                                                Text(
                                                    opt.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    repeat(3 - row.options.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

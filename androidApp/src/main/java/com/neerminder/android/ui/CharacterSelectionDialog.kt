package com.neerminder.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import com.neerminder.shared.model.HomeDisplayStyle
import com.neerminder.shared.store.NeerMinderSnapshot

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterSelectionDialog(
    snapshot: NeerMinderSnapshot,
    onDismiss: () -> Unit,
    onSelect: (HomeDisplayStyle, String) -> Unit
) {
    val context = LocalContext.current
    val profile = snapshot.profile
    val accent = accentColorFor(profile.accentPalette)

    val currentId = when (profile.homeDisplayStyle) {
        HomeDisplayStyle.MASCOT_DROP -> "vessel_drop"
        HomeDisplayStyle.BOTTLE -> "vessel_bottle"
        HomeDisplayStyle.LOTUS -> "vessel_lotus"
        else -> profile.selectedCharacterId
    }

    var selectedCategory by remember { mutableStateOf(AndroidAssetCatalog.character(currentId).category) }
    val filtered = remember(selectedCategory) {
        AndroidAssetCatalog.characters.filter { it.category == selectedCategory }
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    modifier = Modifier.width(136.dp).height(206.dp)
                )

                Text(
                    AndroidAssetCatalog.character(currentId).name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )

                // Horizontal Category Tabs
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AndroidAssetCatalog.categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, fontWeight = if (selectedCategory == cat) FontWeight.Bold else FontWeight.Medium) }
                        )
                    }
                }

                // 3-Column Visual Character Preview Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.id }) { opt ->
                        val selected = currentId == opt.id
                        val lineBmp = remember(opt.assetPrefix) {
                            opt.assetPrefix?.let { AndroidAssetCatalog.loadDrawableBitmap(context, "${it}_lineart") }
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = if (selected) BorderStroke(2.5.dp, accent) else null,
                            modifier = Modifier.clickable {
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
                                        modifier = Modifier.height(104.dp).fillMaxWidth()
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
                                        modifier = Modifier.height(104.dp).width(72.dp)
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
                }
            }
        }
    }
}

package com.neerminder.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.store.NeerMinderSnapshot
import kotlin.math.roundToInt

private data class AndroidIconOption(val id: String, val name: String, val keywords: String)
private data class AndroidColorSwatch(val name: String, val hex: Long)

private val androidIconCatalog = listOf(
    AndroidIconOption("water_drop", "Water Drop", "water drop pure"),
    AndroidIconOption("cup_tumbler", "Water Glass", "glass tumbler cup water"),
    AndroidIconOption("coffee_beans", "Coffee Beans", "coffee espresso caffeine bean"),
    AndroidIconOption("tea_cup", "Teacup", "tea hot saucer"),
    AndroidIconOption("sparkling_bottle", "Sparkling Bottle", "sparkling carbonated fizz bottle"),
    AndroidIconOption("coconut_straw", "Coconut", "coconut tropical straw"),
    AndroidIconOption("citrus_slice", "Citrus", "juice orange lemon lime fruit"),
    AndroidIconOption("sports_runner", "Sports Bottle", "sports electrolyte workout bottle"),
    AndroidIconOption("energy_bolt", "Energy Can", "energy bolt caffeine can"),
    AndroidIconOption("shaker_bottle", "Protein Shaker", "protein shake gym shaker"),
    AndroidIconOption("blender_jar", "Smoothie Cup", "smoothie blender shake"),
    AndroidIconOption("milk_bottle", "Milk Bottle", "milk dairy bottle"),
    AndroidIconOption("skim_milk_bottle", "Milk Carton", "skim milk carton"),
    AndroidIconOption("hot_cocoa_mug", "Hot Cocoa Mug", "hot chocolate cocoa mug"),
    AndroidIconOption("soup_bowl", "Soup Bowl", "soup broth ramen bowl"),
    AndroidIconOption("soda_bottle", "Soda Bottle", "soda cola pop bottle"),
    AndroidIconOption("beer_stein", "Beer Stein", "beer ale mug alcohol"),
    AndroidIconOption("wine_glass", "Wine Glass", "wine stem alcohol"),
    AndroidIconOption("liquor_bottle", "Spirits Bottle", "liquor whiskey vodka spirits"),
    AndroidIconOption("milk_pitcher", "Milk Pitcher", "goat milk pitcher jug"),
    AndroidIconOption("kombucha_bottle", "Kombucha", "kombucha fermented leaf bottle"),
    AndroidIconOption("herbal_mug", "Herbal Tea", "herbal green tea leaf mug"),
    AndroidIconOption("plant_carton", "Plant Milk", "soy oat almond milk carton"),
    AndroidIconOption("cocktail_glass", "Cocktail", "cocktail margarita martini")
)

private val androidColorPalette = listOf(
    AndroidColorSwatch("Blue", 0xFF2B8CEE),
    AndroidColorSwatch("Amber", 0xFFE09F24),
    AndroidColorSwatch("Brown", 0xFF6B4423),
    AndroidColorSwatch("Orange", 0xFFF59E0B),
    AndroidColorSwatch("Lime", 0xFF22C55E),
    AndroidColorSwatch("Cyan", 0xFF06B6D4),
    AndroidColorSwatch("Silver", 0xFFCBD5E1),
    AndroidColorSwatch("Espresso", 0xFF3E2723),
    AndroidColorSwatch("Mustard", 0xFFD4A017),
    AndroidColorSwatch("Red", 0xFFB91C1C),
    AndroidColorSwatch("Rust", 0xFFB46927),
    AndroidColorSwatch("Olive", 0xFF9E9D76),
    AndroidColorSwatch("Chocolate", 0xFF7C4A32),
    AndroidColorSwatch("Slate", 0xFF94A3B8),
    AndroidColorSwatch("Gray", 0xFF8B95A5),
    AndroidColorSwatch("Green", 0xFF52B755),
    AndroidColorSwatch("Caramel", 0xFFA1785B),
    AndroidColorSwatch("Purple", 0xFF8B5CF6),
    AndroidColorSwatch("Pink", 0xFFEC4899),
    AndroidColorSwatch("Indigo", 0xFF6366F1),
    AndroidColorSwatch("Yellow", 0xFFEAB308),
    AndroidColorSwatch("Sand", 0xFFA89F7A),
    AndroidColorSwatch("Copper", 0xFFC07A4B),
    AndroidColorSwatch("Sage", 0xFF7CB36B)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDrinkTypeDialog(
    existingDrink: DrinkType?,
    snapshot: NeerMinderSnapshot,
    onDismiss: () -> Unit,
    onSave: (DrinkType) -> Unit,
    onResetOrDelete: (String) -> Unit
) {
    val accent = accentColorFor(snapshot.profile.accentPalette)
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, snapshot.profile.unitSystem, twoDecimals = snapshot.profile.showTwoDecimals) }

    var name by remember { mutableStateOf(existingDrink?.name ?: "") }
    var isActive by remember { mutableStateOf(!(existingDrink?.isArchived ?: false)) }
    var hydrationPct by remember { mutableIntStateOf(((existingDrink?.hydrationFactor ?: 1.0) * 100.0).roundToInt()) }
    var iconKey by remember { mutableStateOf(existingDrink?.iconKey ?: "cup_tumbler") }
    var colorHex by remember { mutableLongStateOf(existingDrink?.colorHex ?: 0xFF2B8CEE) }
    var showAllIcons by remember { mutableStateOf(false) }

    val isBuiltIn = existingDrink != null && DefaultCatalog.defaultDrinks.any { it.id == existingDrink.id }
    val selectedColor = Color(colorHex)
    val presets = listOf(0 to "doesn't count", 50 to "like Liquor", 80 to "like Wine", 90 to "like Coffee", 100 to "like Water", 120 to "like Milk")

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (existingDrink == null) "New Drink Type" else "Edit Drink Type", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                    },
                    actions = {
                        Button(
                            onClick = {
                                val trimmed = name.trim()
                                if (trimmed.isNotEmpty()) {
                                    onSave(
                                        DrinkType(
                                            id = existingDrink?.id ?: "custom_${System.currentTimeMillis()}",
                                            name = trimmed,
                                            category = existingDrink?.category ?: DrinkCategory.CUSTOM,
                                            hydrationFactor = hydrationPct / 100.0,
                                            colorHex = colorHex,
                                            iconKey = iconKey,
                                            caffeineMgPer100Ml = existingDrink?.caffeineMgPer100Ml ?: 0.0,
                                            alcoholAbvPercent = existingDrink?.alcoholAbvPercent ?: 0.0,
                                            isCustom = true,
                                            isArchived = if (existingDrink?.id == "water") false else !isActive
                                        )
                                    )
                                }
                            },
                            enabled = name.isNotBlank(),
                            shape = CircleShape,
                            modifier = Modifier.padding(end = 10.dp)
                        ) { Text("Save", fontWeight = FontWeight.Bold) }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Preview Card
                item {
                    val sampleMl = if (snapshot.profile.unitSystem == UnitSystem.METRIC_ML) 250.0 else 236.588
                    val eqMl = sampleMl * (hydrationPct / 100.0)
                    val title = name.ifBlank { "New Drink" }
                    Card(shape = RoundedCornerShape(22.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Box(
                                    modifier = Modifier.size(56.dp).clip(CircleShape).background(selectedColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OriginalDrinkIcon(iconKey = iconKey, color = Color.White, size = 28.dp, monochromeWhite = true)
                                }
                                Column {
                                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("counts as $hydrationPct% of water", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider()
                            Text("${fmt(sampleMl)} of $title counts as ${fmt(eqMl)} of your ${fmt(snapshot.goalBreakdown.totalGoalMl)} goal", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // Name + Active
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (existingDrink?.id != "water") {
                        Spacer(Modifier.height(10.dp))
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Active", fontWeight = FontWeight.SemiBold)
                                    Text("Off moves it to Hidden drinks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = isActive, onCheckedChange = { isActive = it })
                            }
                        }
                    }
                }

                // Hydration Impact
                item {
                    Text("Hydration Impact", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Card(shape = RoundedCornerShape(22.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalIconButton(onClick = { hydrationPct = (hydrationPct - 5).coerceAtLeast(0) }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$hydrationPct%", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                                    Text("of water", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalIconButton(onClick = { hydrationPct = (hydrationPct + 5).coerceAtMost(150) }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase")
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                presets.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        row.forEach { (pct, sub) ->
                                            val sel = hydrationPct == pct
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (sel) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                border = if (sel) BorderStroke(2.dp, accent) else null,
                                                modifier = Modifier.weight(1f).clickable { hydrationPct = pct }
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(vertical = 10.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text("$pct%", fontWeight = FontWeight.Bold)
                                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = if (sel) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Icon Quick Grid + All Icons
                item {
                    Text("Icon", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Card(shape = RoundedCornerShape(22.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val quick = remember(iconKey) {
                                val base = androidIconCatalog.take(10).map { it.id }.toMutableList()
                                if (!base.contains(iconKey)) base[0] = iconKey
                                base
                            }
                            quick.chunked(5).forEach { row ->
                                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { key ->
                                        val sel = iconKey == key
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(CircleShape)
                                                .background(if (sel) accent.copy(alpha = 0.16f) else Color.Transparent)
                                                .clickable { iconKey = key },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier.size(42.dp).clip(CircleShape).background(selectedColor),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                OriginalDrinkIcon(iconKey = key, color = Color.White, size = 21.dp, monochromeWhite = true)
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showAllIcons = true }.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.GridView, contentDescription = null, tint = accent)
                                    Column {
                                        Text("All icons", fontWeight = FontWeight.SemiBold)
                                        Text("Search the full icon set (${androidIconCatalog.size} icons)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                            }
                        }
                    }
                }

                // Color Palette
                item {
                    Text("Color", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Card(shape = RoundedCornerShape(22.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidColorPalette.chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    row.forEach { swatch ->
                                        val sel = colorHex == swatch.hex
                                        Surface(
                                            shape = CircleShape,
                                            color = if (sel) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            border = if (sel) BorderStroke(2.dp, accent) else null,
                                            modifier = Modifier.weight(1f).clickable { colorHex = swatch.hex }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.size(20.dp).clip(CircleShape).background(Color(swatch.hex)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (sel) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                }
                                                Text(swatch.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Reset to defaults / Delete
                if (existingDrink != null) {
                    item {
                        OutlinedButton(
                            onClick = { onResetOrDelete(existingDrink.id) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(if (isBuiltIn) Icons.Rounded.RestartAlt else Icons.Rounded.Delete, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBuiltIn) "Reset to defaults" else "Delete drink")
                        }
                    }
                }
            }
        }
    }

    if (showAllIcons) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(search) {
            if (search.isBlank()) androidIconCatalog
            else androidIconCatalog.filter {
                it.name.contains(search, ignoreCase = true) || it.keywords.contains(search, ignoreCase = true)
            }
        }
        ModalBottomSheet(onDismissRequest = { showAllIcons = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text("Icon", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.id }) { opt ->
                        val sel = iconKey == opt.id
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(if (sel) accent.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable {
                                    iconKey = opt.id
                                    showAllIcons = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(selectedColor),
                                contentAlignment = Alignment.Center
                            ) {
                                OriginalDrinkIcon(iconKey = opt.id, color = Color.White, size = 23.dp, monochromeWhite = true)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

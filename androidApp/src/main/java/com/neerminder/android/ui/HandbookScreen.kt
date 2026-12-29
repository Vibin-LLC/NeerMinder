package com.neerminder.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neerminder.shared.store.NeerMinderSnapshot
import java.util.Locale

@Composable
fun HandbookScreen(snapshot: NeerMinderSnapshot) {
    val handbook = snapshot.handbook
    val accent = accentColorFor(snapshot.profile.accentPalette)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Handbook", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        // Streak & Lifetime Hero
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                HeroCard("Streak", "${handbook.currentStreakDays}d", Modifier.weight(1f), Color(0xFFF97316))
                HeroCard("Best", "${handbook.bestStreakDays}d", Modifier.weight(1f), Color(0xFFEAB308))
                HeroCard("Lifetime", String.format(Locale.US, "%.1fL", handbook.totalLifetimeLiters), Modifier.weight(1f), accent)
            }
        }

        // Tip of the Day
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = accent)
                        Text("TODAY'S TIP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accent)
                    }
                    Text(handbook.tipOfTheDay.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(handbook.tipOfTheDay.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item { Text("Active Challenges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

        items(handbook.challenges, key = { it.id }) { challenge ->
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = accent)
                            Text(challenge.title, fontWeight = FontWeight.SemiBold)
                        }
                        Text("${challenge.completedDays}/${challenge.targetDays}d", color = accent, fontWeight = FontWeight.Bold)
                    }
                    Text(challenge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(
                        progress = { (challenge.completedDays.toFloat() / challenge.targetDays.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent
                    )
                }
            }
        }

        item {
            val unlocked = handbook.achievements.count { it.isUnlocked }
            Text("Achievements ($unlocked/${handbook.achievements.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        items(handbook.achievements, key = { it.id }) { item ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = if (item.isUnlocked) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { item.progress.toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (item.isUnlocked) Color(0xFF10B981) else accent
                        )
                    }
                }
            }
        }

        item { Text("Hydration Science Guide", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

        items(handbook.allTips, key = { it.id }) { tip ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tip.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    Text(tip.title, fontWeight = FontWeight.SemiBold)
                    Text(tip.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HeroCard(title: String, value: String, modifier: Modifier, color: Color) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

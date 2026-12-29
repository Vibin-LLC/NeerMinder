package com.neerminder.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.data.NeerMinderAndroidController
import com.neerminder.android.services.HapticsController
import com.neerminder.android.services.ReminderNotificationChannels
import com.neerminder.shared.model.ReminderMode
import com.neerminder.shared.model.ReminderSettings
import com.neerminder.shared.reminders.ReminderMessageBucket
import com.neerminder.shared.reminders.ReminderPlanner
import com.neerminder.shared.store.NeerMinderSnapshot
import java.time.LocalTime

private enum class ReminderTimePickerTarget {
    ADD_FIXED_TIME,
    DAY_START,
    DAY_END
}

/**
 * Full iOS-parity Reminders Settings screen:
 * - Sticky top card with live 24-hour adaptive timeline (Set Times dots / Interval band / Water Level stepped curve) + Next Reminder preview
 * - Scrollable lower section: 3 visual mode cards, Set Times grid + TimePicker, Interval pills + Day Start/End,
 *   Water Level checkpoints stepper + 4-column breakdown grid, Days of Week (S M T W T F S), Skip Reminders,
 *   Notifications (Messages Hub, Sounds, Show Progress, Time Sensitive, Daily Summary), and Send Test Reminder (3s).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersSettingsScreen(
    snapshot: NeerMinderSnapshot,
    controller: NeerMinderAndroidController,
    accent: Color,
    fmt: (Double) -> String,
    selectedSoundName: String,
    onOpenSounds: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val r = snapshot.reminderSettings
    val profile = snapshot.profile
    val goalMl = snapshot.goalBreakdown.totalGoalMl

    var activePickerTarget by remember { mutableStateOf<ReminderTimePickerTarget?>(null) }
    var showMessagesHub by remember { mutableStateOf(false) }
    var activeMessageBucket by remember { mutableStateOf<ReminderMessageBucket?>(null) }
    var testSentToast by remember { mutableStateOf(false) }

    val presetTimes = remember {
        listOf(
            30, 120, 210,
            300, 390, 480,
            570, 660, 750,
            840, 930, 1020,
            1110, 1200, 1290,
            1380
        )
    }
    val intervalOptions = remember { listOf(15, 30, 45, 60, 90, 120) }

    val checkpoints = remember(r, goalMl) {
        ReminderPlanner.computeWaterLevelCheckpoints(r, goalMl)
    }

    val scheduledMinutes = remember(r, checkpoints) {
        when (r.mode) {
            ReminderMode.FIXED_TIMES -> r.fixedTimesMinutesFromMidnight.sorted()
            ReminderMode.INTERVAL -> {
                val start = r.startHour * 60 + r.startMinute
                val end = r.endHour * 60 + r.endMinute
                val step = r.intervalMinutes.coerceAtLeast(15)
                buildList {
                    var t = start
                    while (t <= end) {
                        add(t)
                        t += step
                    }
                }
            }
            ReminderMode.SMART_ADAPTIVE -> checkpoints.map { it.minutesFromMidnight }
        }
    }

    val nowTime = remember { LocalTime.now() }
    val nowMinutes = nowTime.hour * 60 + nowTime.minute
    val nextReminderLabel = remember(scheduledMinutes, nowMinutes, r.startHour, r.startMinute) {
        val nextToday = scheduledMinutes.firstOrNull { it > nowMinutes }
        if (nextToday != null) {
            formatMinutes12h(nextToday)
        } else {
            val first = scheduledMinutes.firstOrNull() ?: (r.startHour * 60 + r.startMinute)
            "Tomorrow ${formatMinutes12h(first)}"
        }
    }

    val activeSubtitle = when (r.mode) {
        ReminderMode.FIXED_TIMES -> "${scheduledMinutes.count()} reminders a day · Next: $nextReminderLabel"
        ReminderMode.INTERVAL -> "${scheduledMinutes.count()} reminders a day · Every ${r.intervalMinutes} min"
        ReminderMode.SMART_ADAPTIVE -> "${checkpoints.size} checkpoints · Next: $nextReminderLabel"
    }

    fun updateReminders(transform: (ReminderSettings) -> ReminderSettings) {
        controller.updateReminderSettings(transform(r))
        ReminderNotificationChannels.scheduleSmartReminders(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CenterAlignedTopAppBar(
            title = { Text("Reminders", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        // STICKY UPPER CARD (Pinned while "Remind Me" and below scroll underneath!)
        StickyRemindersHeaderCard(
            reminders = r,
            displayName = profile.displayName,
            subtitle = activeSubtitle,
            nextReminderLabel = nextReminderLabel,
            scheduledMinutes = scheduledMinutes,
            checkpoints = checkpoints,
            nowMinutes = nowMinutes,
            accent = accent,
            onToggleEnabled = { enabled -> updateReminders { it.copy(enabled = enabled) } },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // SCROLLABLE LOWER SECTION ("Remind Me" & below)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. Remind Me — 3 visual mode cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Remind Me", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReminderModeCard(
                            mode = ReminderMode.FIXED_TIMES,
                            title = "Set Times",
                            selected = r.mode == ReminderMode.FIXED_TIMES,
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        ) {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            updateReminders { it.copy(mode = ReminderMode.FIXED_TIMES) }
                        }
                        ReminderModeCard(
                            mode = ReminderMode.INTERVAL,
                            title = "Interval",
                            selected = r.mode == ReminderMode.INTERVAL,
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        ) {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            updateReminders { it.copy(mode = ReminderMode.INTERVAL) }
                        }
                        ReminderModeCard(
                            mode = ReminderMode.SMART_ADAPTIVE,
                            title = "Water Level",
                            selected = r.mode == ReminderMode.SMART_ADAPTIVE,
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        ) {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            updateReminders { it.copy(mode = ReminderMode.SMART_ADAPTIVE) }
                        }
                    }
                    Text(
                        when (r.mode) {
                            ReminderMode.FIXED_TIMES -> "Reminders at the times you choose."
                            ReminderMode.INTERVAL -> "A reminder every so often between Day Start and Day End."
                            ReminderMode.SMART_ADAPTIVE -> "Your goal is split into checkpoints through the day. At each one, you hear whether you're on track or behind."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Mode-Specific Editor
            when (r.mode) {
                ReminderMode.FIXED_TIMES -> {
                    item {
                        val selectedSet = r.fixedTimesMinutesFromMidnight.toSet()
                        val allDisplayed = (presetTimes + selectedSet).distinct().sorted()
                        val rows = allDisplayed.chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Times", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rows.forEach { rowTimes ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowTimes.forEach { mins ->
                                                val isOn = mins in selectedSet
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isOn) accent else MaterialTheme.colorScheme.surfaceContainerHigh
                                                        )
                                                        .clickable {
                                                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                            val next = selectedSet.toMutableSet()
                                                            if (isOn) next.remove(mins) else next.add(mins)
                                                            updateReminders { it.copy(fixedTimesMinutesFromMidnight = next.sorted()) }
                                                        }
                                                        .padding(vertical = 10.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        formatMinutes12h(mins),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (isOn) Color.White else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                            repeat(3 - rowTimes.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }

                                    // "+ Add" pill button
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .border(1.2.dp, accent.copy(alpha = 0.55f), CircleShape)
                                            .clickable { activePickerTarget = ReminderTimePickerTarget.ADD_FIXED_TIME }
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Time", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accent)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tap a time to turn it on or off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(
                                    onClick = {
                                        updateReminders {
                                            it.copy(fixedTimesMinutesFromMidnight = listOf(480, 570, 660, 750, 840, 930, 1020))
                                        }
                                    }
                                ) {
                                    Text("Reset Default", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                ReminderMode.INTERVAL -> {
                    item {
                        val startMins = r.startHour * 60 + r.startMinute
                        val endMins = r.endHour * 60 + r.endMinute
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Every", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), CircleShape)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                intervalOptions.forEach { mins ->
                                    val selected = r.intervalMinutes == mins
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (selected) accent else Color.Transparent)
                                            .clickable {
                                                HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                updateReminders { it.copy(intervalMinutes = mins) }
                                            }
                                            .padding(horizontal = 14.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            "$mins min",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    WindowTimeRow(
                                        icon = Icons.Rounded.WbSunny,
                                        title = "Day Start",
                                        minutes = startMins,
                                        accent = accent
                                    ) { activePickerTarget = ReminderTimePickerTarget.DAY_START }
                                    HorizontalDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    WindowTimeRow(
                                        icon = Icons.Rounded.NightsStay,
                                        title = "Day End",
                                        minutes = endMins,
                                        accent = accent
                                    ) { activePickerTarget = ReminderTimePickerTarget.DAY_END }
                                }
                            }
                            Text(
                                "${scheduledMinutes.size} reminders a day, every ${r.intervalMinutes} min from ${formatMinutes12h(startMins)} to ${formatMinutes12h(endMins)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                ReminderMode.SMART_ADAPTIVE -> {
                    item {
                        val startMins = r.startHour * 60 + r.startMinute
                        val endMins = r.endHour * 60 + r.endMinute
                        val cpRows = checkpoints.chunked(4)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Checkpoints", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    WindowTimeRow(
                                        icon = Icons.Rounded.WbSunny,
                                        title = "Day Start",
                                        minutes = startMins,
                                        accent = accent
                                    ) { activePickerTarget = ReminderTimePickerTarget.DAY_START }
                                    HorizontalDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    WindowTimeRow(
                                        icon = Icons.Rounded.NightsStay,
                                        title = "Day End",
                                        minutes = endMins,
                                        accent = accent
                                    ) { activePickerTarget = ReminderTimePickerTarget.DAY_END }
                                    HorizontalDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                                    // Checkpoints Count Stepper
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                                        Text("Checkpoints", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text("${r.waterLevelCheckpointCount}", fontWeight = FontWeight.Bold)
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clickable {
                                                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                        val next = (r.waterLevelCheckpointCount - 1).coerceAtLeast(2)
                                                        updateReminders { it.copy(waterLevelCheckpointCount = next) }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Fewer", modifier = Modifier.size(16.dp))
                                            }
                                            Box(Modifier.width(1.dp).height(16.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                            Box(
                                                modifier = Modifier
                                                    .clickable {
                                                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                                                        val next = (r.waterLevelCheckpointCount + 1).coerceAtMost(16)
                                                        updateReminders { it.copy(waterLevelCheckpointCount = next) }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "More", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }

                                    // 4-Column Checkpoint Breakdown Grid
                                    Column(
                                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        cpRows.forEach { rowCps ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                rowCps.forEach { cp ->
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                            .padding(vertical = 7.dp, horizontal = 3.dp)
                                                    ) {
                                                        Text(
                                                            formatMinutes12h(cp.minutesFromMidnight),
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            "${cp.targetPercent}% · ${fmt(cp.targetMl)}",
                                                            fontSize = 9.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                repeat(4 - rowCps.size) { Spacer(Modifier.weight(1f)) }
                                            }
                                        }
                                    }
                                }
                            }
                            Text(
                                "Your ${fmt(goalMl)} goal is split into ${checkpoints.size} checkpoints from ${formatMinutes12h(startMins)} to ${formatMinutes12h(endMins)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 3. Days of Week Selector (S M T W T F S)
            item {
                val orderedDays = remember {
                    listOf(7 to "S", 1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S")
                }
                val activeSet = r.activeDaysOfWeek.toSet()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        orderedDays.forEach { (iso, letter) ->
                            val isOn = iso in activeSet
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(if (isOn) accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        HapticsController.playLightTap(context, profile.hapticsEnabled)
                                        val next = activeSet.toMutableSet()
                                        if (isOn && next.size > 1) next.remove(iso) else next.add(iso)
                                        updateReminders { it.copy(activeDaysOfWeek = next.sorted()) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    letter,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOn) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(
                        if (activeSet.size == 7) "Reminders every day. Tap a day to give it a break."
                        else "Active on ${activeSet.size} days a week.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 4. Skip Reminders
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Skip Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            ReminderToggleRow(
                                icon = Icons.Rounded.CheckCircle,
                                tint = accent,
                                title = if (r.mode == ReminderMode.SMART_ADAPTIVE) "On Track" else "Goal Reached",
                                subtitle = if (r.mode == ReminderMode.SMART_ADAPTIVE)
                                    "Skip a checkpoint you've already reached."
                                else
                                    "No more reminders today once you reach your goal.",
                                checked = r.pauseWhenGoalReached,
                                onCheckedChange = { v -> updateReminders { it.copy(pauseWhenGoalReached = v) } }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ReminderToggleRow(
                                icon = Icons.Rounded.WaterDrop,
                                tint = accent,
                                title = "Just Logged (snooze)",
                                subtitle = "No reminder for 30 min after you log a drink.",
                                checked = r.snoozeAfterLogEnabled,
                                onCheckedChange = { v -> updateReminders { it.copy(snoozeAfterLogEnabled = v) } }
                            )
                        }
                    }
                }
            }

            // 5. Notifications (Messages, Sounds, Show Progress, Time Sensitive, Daily Summary)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMessagesHub = true }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DualToneIconBadge(Icons.Rounded.ChatBubble, accent)
                                Text("Messages", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (r.mode == ReminderMode.INTERVAL) {
                                    Text("Advanced", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenSounds)
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DualToneIconBadge(Icons.Rounded.VolumeUp, accent)
                                Text("Sounds", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(selectedSoundName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ReminderToggleRow(
                                icon = Icons.Rounded.PieChart,
                                tint = accent,
                                title = "Show Progress",
                                subtitle = "Each reminder shows how far along you are today.",
                                checked = r.showProgressInNotification,
                                onCheckedChange = { v -> updateReminders { it.copy(showProgressInNotification = v) } }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ReminderToggleRow(
                                icon = Icons.Rounded.NotificationImportant,
                                tint = accent,
                                title = "Time Sensitive",
                                subtitle = "Prioritize reminders even when Do Not Disturb is active.",
                                checked = r.timeSensitiveNotifications,
                                onCheckedChange = { v -> updateReminders { it.copy(timeSensitiveNotifications = v) } }
                            )
                            HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            ReminderToggleRow(
                                icon = Icons.Rounded.Summarize,
                                tint = accent,
                                title = "Daily Summary",
                                subtitle = "Your last reminder of the day becomes a recap of how you did.",
                                checked = r.dailySummaryNotification,
                                onCheckedChange = { v -> updateReminders { it.copy(dailySummaryNotification = v) } }
                            )
                        }
                    }
                }
            }

            // 6. Send Test Reminder (3s)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = {
                            HapticsController.playLightTap(context, profile.hapticsEnabled)
                            ReminderNotificationChannels.sendTestReminder(context)
                            testSentToast = true
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accent.copy(alpha = 0.14f),
                            contentColor = accent
                        ),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send Test Reminder (3s)", fontWeight = FontWeight.Bold)
                    }
                    if (testSentToast) {
                        Text(
                            "Test reminder queued — expand the notification in 3 seconds to see NeerMojis & quick cups!",
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    // Material 3 TimePicker Dialog for Add Time / Day Start / Day End
    activePickerTarget?.let { target ->
        val initHour = when (target) {
            ReminderTimePickerTarget.DAY_START -> r.startHour
            ReminderTimePickerTarget.DAY_END -> r.endHour
            ReminderTimePickerTarget.ADD_FIXED_TIME -> 12
        }
        val initMin = when (target) {
            ReminderTimePickerTarget.DAY_START -> r.startMinute
            ReminderTimePickerTarget.DAY_END -> r.endMinute
            ReminderTimePickerTarget.ADD_FIXED_TIME -> 0
        }
        val timePickerState = rememberTimePickerState(initialHour = initHour, initialMinute = initMin, is24Hour = false)
        AlertDialog(
            onDismissRequest = { activePickerTarget = null },
            title = {
                Text(
                    when (target) {
                        ReminderTimePickerTarget.DAY_START -> "Day Start"
                        ReminderTimePickerTarget.DAY_END -> "Day End"
                        ReminderTimePickerTarget.ADD_FIXED_TIME -> "Add Reminder Time"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (target) {
                            ReminderTimePickerTarget.DAY_START -> {
                                updateReminders { it.copy(startHour = timePickerState.hour, startMinute = timePickerState.minute) }
                            }
                            ReminderTimePickerTarget.DAY_END -> {
                                updateReminders { it.copy(endHour = timePickerState.hour, endMinute = timePickerState.minute) }
                            }
                            ReminderTimePickerTarget.ADD_FIXED_TIME -> {
                                val mins = timePickerState.hour * 60 + timePickerState.minute
                                val updated = (r.fixedTimesMinutesFromMidnight + mins).distinct().sorted()
                                updateReminders { it.copy(fixedTimesMinutesFromMidnight = updated) }
                            }
                        }
                        activePickerTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { activePickerTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Messages Hub Dialog (choose bucket -> toggle templates)
    if (showMessagesHub) {
        AlertDialog(
            onDismissRequest = { showMessagesHub = false },
            title = { Text("Notification Messages", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "NeerMinder rotates through friendly reminders so alerts stay fresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    listOf(
                        ReminderMessageBucket.FIRST_WATER_LEVEL to "First Water Level",
                        ReminderMessageBucket.BELOW_WATER_LEVEL to "Below Water Level",
                        ReminderMessageBucket.ABOVE_WATER_LEVEL to "Above Water Level"
                    ).forEach { (bucket, label) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                showMessagesHub = false
                                activeMessageBucket = bucket
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMessagesHub = false }) { Text("Done") } }
        )
    }

    activeMessageBucket?.let { bucket ->
        val templates = ReminderPlanner.defaultTemplatesFor(bucket)
        val disabled = r.disabledMessageIds.toSet()
        AlertDialog(
            onDismissRequest = { activeMessageBucket = null },
            title = {
                Text(
                    when (bucket) {
                        ReminderMessageBucket.FIRST_WATER_LEVEL -> "First Water Level"
                        ReminderMessageBucket.BELOW_WATER_LEVEL -> "Below Water Level"
                        ReminderMessageBucket.ABOVE_WATER_LEVEL -> "Above Water Level"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(templates, key = { it.id }) { item ->
                        val active = !disabled.contains(item.id)
                        val preview = ReminderPlanner.formatMessageTemplate(
                            template = item.template,
                            displayName = profile.displayName,
                            goalMl = goalMl,
                            currentMl = goalMl * 0.70,
                            expectedPercent = 100,
                            unitSystem = profile.unitSystem,
                            twoDecimals = profile.showTwoDecimals
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                val next = disabled.toMutableSet()
                                if (next.contains(item.id)) next.remove(item.id) else next.add(item.id)
                                updateReminders { it.copy(disabledMessageIds = next.toList()) }
                            }.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preview, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (active) Icon(Icons.Rounded.Check, contentDescription = "Active", tint = accent)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeMessageBucket = null }) { Text("Done") } }
        )
    }
}

@Composable
private fun StickyRemindersHeaderCard(
    reminders: ReminderSettings,
    displayName: String,
    subtitle: String,
    nextReminderLabel: String,
    scheduledMinutes: List<Int>,
    checkpoints: List<com.neerminder.shared.reminders.WaterLevelCheckpoint>,
    nowMinutes: Int,
    accent: Color,
    onToggleEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val baselineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DualToneIconBadge(Icons.Rounded.NotificationsActive, accent, size = 36.dp, iconSize = 18.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reminders", fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Switch(checked = reminders.enabled, onCheckedChange = onToggleEnabled)
            }

            // Adaptive 24-Hour Timeline Visualization
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                    val nowFrac = nowMinutes / 1440f
                    val baselineY = size.height - 6.dp.toPx()

                    drawLine(
                        color = baselineColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    val startFrac = (reminders.startHour * 60 + reminders.startMinute) / 1440f
                    val endFrac = (reminders.endHour * 60 + reminders.endMinute) / 1440f

                    when (reminders.mode) {
                        ReminderMode.INTERVAL -> {
                            val x1 = startFrac * size.width
                            val x2 = maxOf(x1 + 8f, endFrac * size.width)
                            drawRoundRect(
                                color = accent.copy(alpha = 0.14f),
                                topLeft = Offset(x1, 4f),
                                size = Size(x2 - x1, baselineY - 4f),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                            scheduledMinutes.forEach { slot ->
                                val x = (slot / 1440f) * size.width
                                drawCircle(accent, radius = 3.5.dp.toPx(), center = Offset(x, baselineY))
                            }
                        }

                        ReminderMode.SMART_ADAPTIVE -> {
                            val x1 = startFrac * size.width
                            val x2 = maxOf(x1 + 8f, endFrac * size.width)
                            drawRoundRect(
                                color = accent.copy(alpha = 0.10f),
                                topLeft = Offset(x1, 4f),
                                size = Size(x2 - x1, baselineY - 4f),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                            if (checkpoints.isNotEmpty()) {
                                val topY = 8f
                                val usableH = baselineY - topY
                                val stepPath = Path().apply { moveTo(0f, baselineY) }
                                val areaPath = Path().apply { moveTo(0f, baselineY) }
                                var prevY = baselineY
                                checkpoints.forEach { cp ->
                                    val x = (cp.minutesFromMidnight / 1440f) * size.width
                                    val y = baselineY - usableH * (cp.targetPercent / 100f)
                                    stepPath.lineTo(x, prevY)
                                    stepPath.lineTo(x, y)
                                    areaPath.lineTo(x, prevY)
                                    areaPath.lineTo(x, y)
                                    prevY = y
                                }
                                stepPath.lineTo(size.width, prevY)
                                areaPath.lineTo(size.width, prevY)
                                areaPath.lineTo(size.width, baselineY)
                                areaPath.close()

                                drawPath(areaPath, accent.copy(alpha = 0.18f))
                                drawPath(stepPath, accent, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                checkpoints.forEach { cp ->
                                    val x = (cp.minutesFromMidnight / 1440f) * size.width
                                    val y = baselineY - usableH * (cp.targetPercent / 100f)
                                    drawCircle(accent, radius = 3.2.dp.toPx(), center = Offset(x, y))
                                }
                            }
                        }

                        ReminderMode.FIXED_TIMES -> {
                            scheduledMinutes.forEach { slot ->
                                val x = (slot / 1440f) * size.width
                                val isNext = formatMinutes12h(slot) == nextReminderLabel
                                if (isNext) {
                                    drawCircle(accent.copy(alpha = 0.24f), radius = 8.dp.toPx(), center = Offset(x, baselineY))
                                }
                                drawCircle(accent, radius = if (isNext) 4.8.dp.toPx() else 3.3.dp.toPx(), center = Offset(x, baselineY))
                            }
                        }
                    }

                    // Orange current-time needle
                    val nowX = (nowFrac * size.width).coerceIn(4f, size.width - 4f)
                    val orange = Color(0xFFF97316)
                    drawLine(
                        color = orange,
                        start = Offset(nowX, 10.dp.toPx()),
                        end = Offset(nowX, baselineY + 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(orange, radius = 3.2.dp.toPx(), center = Offset(nowX, 8.dp.toPx()))
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM").forEach { lbl ->
                        Text(lbl, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Next Reminder Preview Banner
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Next reminder", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.09f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), accent))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("NeerMinder", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(nextReminderLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "$displayName, time to drink more water!",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .border(2.5.dp, accent.copy(alpha = 0.30f), CircleShape)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderModeCard(
    mode: ReminderMode,
    title: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (selected) accent else accent.copy(alpha = 0.75f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (mode) {
                    ReminderMode.FIXED_TIMES -> {
                        val y = h * 0.68f
                        drawLine(tint.copy(alpha = 0.25f), Offset(w * 0.10f, y), Offset(w * 0.90f, y), strokeWidth = 1.5.dp.toPx())
                        listOf(0.18f, 0.36f, 0.62f, 0.82f).forEach { f ->
                            drawCircle(tint, radius = 3.2.dp.toPx(), center = Offset(w * f, y))
                        }
                        drawLine(
                            tint,
                            Offset(w * 0.62f, y - 5.dp.toPx()),
                            Offset(w * 0.62f, h * 0.28f),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                        )
                        drawCircle(tint, radius = 3.8.dp.toPx(), center = Offset(w * 0.62f, h * 0.22f))
                    }

                    ReminderMode.INTERVAL -> {
                        val y = h * 0.72f
                        val xs = listOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
                        xs.forEach { f -> drawCircle(tint, radius = 3.2.dp.toPx(), center = Offset(w * f, y)) }
                        for (i in 0 until xs.lastIndex) {
                            val b = Path().apply {
                                moveTo(w * xs[i], h * 0.50f)
                                lineTo(w * xs[i], h * 0.36f)
                                lineTo(w * xs[i + 1], h * 0.36f)
                                lineTo(w * xs[i + 1], h * 0.50f)
                            }
                            drawPath(b, tint.copy(alpha = 0.65f), style = Stroke(1.3.dp.toPx()))
                        }
                    }

                    ReminderMode.SMART_ADAPTIVE -> {
                        val pts = listOf(0.14f to 0.76f, 0.34f to 0.60f, 0.56f to 0.44f, 0.76f to 0.26f)
                        val step = Path().apply { moveTo(w * 0.08f, h * 0.76f) }
                        val area = Path().apply {
                            moveTo(w * 0.08f, h * 0.86f)
                            lineTo(w * 0.08f, h * 0.76f)
                        }
                        var py = h * 0.76f
                        pts.forEach { (fx, fy) ->
                            val x = w * fx
                            val y = h * fy
                            step.lineTo(x, py); step.lineTo(x, y)
                            area.lineTo(x, py); area.lineTo(x, y)
                            py = y
                        }
                        step.lineTo(w * 0.92f, py)
                        area.lineTo(w * 0.92f, py)
                        area.lineTo(w * 0.92f, h * 0.86f)
                        area.close()
                        drawPath(area, tint.copy(alpha = 0.20f))
                        drawPath(step, tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        pts.forEach { (fx, fy) -> drawCircle(tint, radius = 2.8.dp.toPx(), center = Offset(w * fx, h * fy)) }
                    }
                }
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun WindowTimeRow(
    icon: ImageVector,
    title: String,
    minutes: Int,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text(formatMinutes12h(minutes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ReminderToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DualToneIconBadge(icon = icon, tint = tint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatMinutes12h(total: Int): String {
    val h = (total / 60) % 24
    val m = total % 60
    val period = if (h >= 12) "PM" else "AM"
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format("%d:%02d %s", h12, m, period)
}

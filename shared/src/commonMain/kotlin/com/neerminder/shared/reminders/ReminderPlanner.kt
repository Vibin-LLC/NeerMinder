package com.neerminder.shared.reminders

import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DailyHydrationSummary
import com.neerminder.shared.model.ReminderMode
import com.neerminder.shared.model.ReminderSettings
import com.neerminder.shared.model.UnitSystem
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class ReminderMessageBucket {
    FIRST_WATER_LEVEL,
    BELOW_WATER_LEVEL,
    ABOVE_WATER_LEVEL
}

@Serializable
data class ReminderMessageTemplate(
    val id: String,
    val bucket: ReminderMessageBucket,
    val template: String
)

@Serializable
data class WaterLevelCheckpoint(
    val index: Int,
    val minutesFromMidnight: Int,
    val targetPercent: Int,
    val targetMl: Double
)

@Serializable
data class PlannedReminder(
    val hour: Int,
    val minute: Int,
    val title: String,
    val body: String,
    /** Randomly selected comic NeerMoji sticker name for expanded notifications */
    val stickerAssetName: String = "neermoji_01_chug",
    /** When true, the long-hold notification displays the user's live water-filled character instead of a sticker */
    val showLiveCharacter: Boolean = false
)

object ReminderPlanner {

    private val stickerNames = listOf(
        "neermoji_01_chug",
        "neermoji_02_think",
        "neermoji_03_desert",
        "neermoji_04_gym",
        "neermoji_05_coffee",
        "neermoji_06_victory",
        "neermoji_08_sparkle",
        "neermoji_10_sahur"
    )

    val firstLevelTemplates: List<ReminderMessageTemplate> = listOf(
        ReminderMessageTemplate("first_01", ReminderMessageBucket.FIRST_WATER_LEVEL, "{name}, time to drink more water!"),
        ReminderMessageTemplate("first_02", ReminderMessageBucket.FIRST_WATER_LEVEL, "Time for another glass of water!"),
        ReminderMessageTemplate("first_03", ReminderMessageBucket.FIRST_WATER_LEVEL, "{name}, it's water time!"),
        ReminderMessageTemplate("first_04", ReminderMessageBucket.FIRST_WATER_LEVEL, "Have some water to stay hydrated!"),
        ReminderMessageTemplate("first_05", ReminderMessageBucket.FIRST_WATER_LEVEL, "{name}, time for a break with a cup of water!"),
        ReminderMessageTemplate("first_06", ReminderMessageBucket.FIRST_WATER_LEVEL, "We know you're busy, but it's time to drink some water. 😉"),
        ReminderMessageTemplate("first_07", ReminderMessageBucket.FIRST_WATER_LEVEL, "What's H2O? 💧 It's for drinking! Time for your next glass."),
        ReminderMessageTemplate("first_08", ReminderMessageBucket.FIRST_WATER_LEVEL, "Water you waiting for? It's time for a refreshing sip! 😊"),
        ReminderMessageTemplate("first_09", ReminderMessageBucket.FIRST_WATER_LEVEL, "Hope you're having a great day! 🤗 Right now, it's time for some water."),
        ReminderMessageTemplate("first_10", ReminderMessageBucket.FIRST_WATER_LEVEL, "⏰ It's that time again — 💧 drinking water time!"),
        ReminderMessageTemplate("first_11", ReminderMessageBucket.FIRST_WATER_LEVEL, "You deserve a quick breather, and a fresh glass of water."),
        ReminderMessageTemplate("first_12", ReminderMessageBucket.FIRST_WATER_LEVEL, "🎯 Time for the next step toward your daily goal — another glass of water."),
        ReminderMessageTemplate("first_13", ReminderMessageBucket.FIRST_WATER_LEVEL, "Water you think of our reminder game? (Btw, time for a sip!)"),
        ReminderMessageTemplate("first_14", ReminderMessageBucket.FIRST_WATER_LEVEL, "Back with your friendly hydration boost — grab a drink! 💧"),
        ReminderMessageTemplate("first_15", ReminderMessageBucket.FIRST_WATER_LEVEL, "🚰 Hey {name}, grab a glass and take a refreshing sip!"),
        ReminderMessageTemplate("first_16", ReminderMessageBucket.FIRST_WATER_LEVEL, "It's been a little while — time to hydrate."),
        ReminderMessageTemplate("first_17", ReminderMessageBucket.FIRST_WATER_LEVEL, "Your body runs best on steady hydration — let's top it up!"),
        ReminderMessageTemplate("first_18", ReminderMessageBucket.FIRST_WATER_LEVEL, "Like leg day, never skip your next glass of water!"),
        ReminderMessageTemplate("first_19", ReminderMessageBucket.FIRST_WATER_LEVEL, "You're doing great! Reward yourself with an ice-cold glass of water."),
        ReminderMessageTemplate("first_20", ReminderMessageBucket.FIRST_WATER_LEVEL, "H2Whoa, look at the time! Ready for another glass?"),
        ReminderMessageTemplate("first_21", ReminderMessageBucket.FIRST_WATER_LEVEL, "One cup, two cups, three cups more — time to pour!"),
        ReminderMessageTemplate("first_22", ReminderMessageBucket.FIRST_WATER_LEVEL, "Is it that time already? Seems to be! Have a drink of water now."),
        ReminderMessageTemplate("first_23", ReminderMessageBucket.FIRST_WATER_LEVEL, "Stay sharp, {name} — a cold glass of water works wonders!"),
        ReminderMessageTemplate("first_24", ReminderMessageBucket.FIRST_WATER_LEVEL, "Pause and pour, {name}! Your future self will thank you.")
    )

    val belowLevelTemplates: List<ReminderMessageTemplate> = listOf(
        ReminderMessageTemplate("below_01", ReminderMessageBucket.BELOW_WATER_LEVEL, "Your hydration level is low! At this time you should be at {expectedPct}% of your {goal} daily goal. Have a drink!"),
        ReminderMessageTemplate("below_02", ReminderMessageBucket.BELOW_WATER_LEVEL, "You normally drink more by this time of day. Grab a drink now to meet your daily goal!"),
        ReminderMessageTemplate("below_03", ReminderMessageBucket.BELOW_WATER_LEVEL, "You are at {percent}% of your goal. Hydrate now, {name}!"),
        ReminderMessageTemplate("below_04", ReminderMessageBucket.BELOW_WATER_LEVEL, "{name}, you still need {remaining} to reach your daily hydration goal. Have something to drink soon!"),
        ReminderMessageTemplate("below_05", ReminderMessageBucket.BELOW_WATER_LEVEL, "{name}, you've logged {current} so far. At this time you should be at {expected}!"),
        ReminderMessageTemplate("below_06", ReminderMessageBucket.BELOW_WATER_LEVEL, "{name}, just wanted to let you know you're a bit behind on your hydration goal today — why not have a glass now? 🤔"),
        ReminderMessageTemplate("below_07", ReminderMessageBucket.BELOW_WATER_LEVEL, "Hey {name}, we know you're busy, but your hydration level is low. 💧 Have a drink to get back on track."),
        ReminderMessageTemplate("below_08", ReminderMessageBucket.BELOW_WATER_LEVEL, "You should be at {expectedPct}% of your daily hydration goal, so it's time to hydrate!"),
        ReminderMessageTemplate("below_09", ReminderMessageBucket.BELOW_WATER_LEVEL, "Another drink will get you closer to your goal. Currently, you're at {percent}%. Hydrate now!"),
        ReminderMessageTemplate("below_10", ReminderMessageBucket.BELOW_WATER_LEVEL, "Have a drink of water now to make sure you reach your {goal} daily hydration goal. 🤓"),
        ReminderMessageTemplate("below_11", ReminderMessageBucket.BELOW_WATER_LEVEL, "👏 Your daily hydration goal is {goal}. You're currently at {percent}%. You've got this!"),
        ReminderMessageTemplate("below_12", ReminderMessageBucket.BELOW_WATER_LEVEL, "Just checking in as your hydration is lower than usual right now. Hydrate now, {name}.")
    )

    val aboveLevelTemplates: List<ReminderMessageTemplate> = listOf(
        ReminderMessageTemplate("above_01", ReminderMessageBucket.ABOVE_WATER_LEVEL, "Your hydration level is good. Keep it up!"),
        ReminderMessageTemplate("above_02", ReminderMessageBucket.ABOVE_WATER_LEVEL, "Here's where you're at — you've achieved {percent}% of your daily hydration goal, so you're right on track. 👏 Keep going!"),
        ReminderMessageTemplate("above_03", ReminderMessageBucket.ABOVE_WATER_LEVEL, "👍 Awesome work, {name}, on reaching {percent}% of your daily hydration goal. Let's keep it going!"),
        ReminderMessageTemplate("above_04", ReminderMessageBucket.ABOVE_WATER_LEVEL, "🤩 Crushing it today, {name}! Keep sipping smoothly toward your {goal} goal.")
    )

    fun defaultTemplatesFor(bucket: ReminderMessageBucket): List<ReminderMessageTemplate> = when (bucket) {
        ReminderMessageBucket.FIRST_WATER_LEVEL -> firstLevelTemplates
        ReminderMessageBucket.BELOW_WATER_LEVEL -> belowLevelTemplates
        ReminderMessageBucket.ABOVE_WATER_LEVEL -> aboveLevelTemplates
    }

    /**
     * Splits the user's daily goal into [count] evenly spaced checkpoints between Day Start and Day End,
     * for the Water Level Checkpoints preview grid.
     */
    fun computeWaterLevelCheckpoints(
        settings: ReminderSettings,
        goalMl: Double
    ): List<WaterLevelCheckpoint> {
        val startMin = settings.startHour * 60 + settings.startMinute
        val endMin = settings.endHour * 60 + settings.endMinute
        val safeEnd = if (endMin > startMin) endMin else startMin + 60
        val count = settings.waterLevelCheckpointCount.coerceIn(2, 16)
        val span = (safeEnd - startMin).toDouble()

        return (0 until count).map { idx ->
            val timeFrac = if (count == 1) 1.0 else idx.toDouble() / (count - 1).toDouble()
            val mins = (startMin + span * timeFrac).roundToInt()
            // First checkpoint starts around ~15%, climbing smoothly to 100% at Day End
            val pctFrac = (idx + 1).toDouble() / count.toDouble()
            val targetPct = if (idx == count - 1) 100 else ((pctFrac * 100.0) / 5.0).roundToInt() * 5
            val clampedPct = targetPct.coerceIn(5, 100)
            WaterLevelCheckpoint(
                index = idx,
                minutesFromMidnight = mins,
                targetPercent = clampedPct,
                targetMl = goalMl * (clampedPct / 100.0)
            )
        }
    }

    fun formatMessageTemplate(
        template: String,
        displayName: String,
        goalMl: Double,
        currentMl: Double,
        expectedPercent: Int,
        unitSystem: UnitSystem,
        twoDecimals: Boolean = false
    ): String {
        val cleanName = displayName.trim().ifEmpty { "Friend" }
        val safeGoal = goalMl.coerceAtLeast(1.0)
        val pct = ((currentMl / safeGoal) * 100.0).roundToInt().coerceIn(0, 999)
        val remainingMl = (safeGoal - currentMl).coerceAtLeast(0.0)
        val expectedMl = safeGoal * (expectedPercent.coerceIn(0, 100) / 100.0)

        return template
            .replace("{name}", cleanName)
            .replace("{goal}", HydrationCalculator.formatVolume(safeGoal, unitSystem, true, twoDecimals))
            .replace("{current}", HydrationCalculator.formatVolume(currentMl, unitSystem, true, twoDecimals))
            .replace("{remaining}", HydrationCalculator.formatVolume(remainingMl, unitSystem, true, twoDecimals))
            .replace("{expected}", HydrationCalculator.formatVolume(expectedMl, unitSystem, true, twoDecimals))
            .replace("{percent}", pct.toString())
            .replace("{expectedPct}", expectedPercent.coerceIn(0, 100).toString())
    }

    /**
     * Generates varied, friendly, personalized reminders for the day based on [ReminderSettings]
     * and current progress — honoring enabled/disabled templates, custom messages, Interval cadence,
     * and Water Level Checkpoints.
     */
    fun planForToday(
        settings: ReminderSettings,
        summary: DailyHydrationSummary,
        unitSystem: UnitSystem,
        currentHour: Int,
        currentMinute: Int,
        displayName: String = "Friend",
        twoDecimals: Boolean = false
    ): List<PlannedReminder> {
        if (!settings.enabled) return emptyList()
        if (settings.pauseWhenGoalReached && summary.goalMet) return emptyList()

        val startMin = settings.startHour * 60 + settings.startMinute
        val endMin = settings.endHour * 60 + settings.endMinute
        val nowMin = currentHour * 60 + currentMinute
        if (endMin <= startMin && settings.mode != ReminderMode.FIXED_TIMES) return emptyList()

        val disabled = settings.disabledMessageIds.toHashSet()
        fun activePool(bucket: ReminderMessageBucket): List<String> {
            val defaults = defaultTemplatesFor(bucket)
                .filterNot { disabled.contains(it.id) }
                .map { it.template }
            val customs = when (bucket) {
                ReminderMessageBucket.FIRST_WATER_LEVEL -> settings.customFirstMessages
                ReminderMessageBucket.BELOW_WATER_LEVEL -> settings.customBelowMessages
                ReminderMessageBucket.ABOVE_WATER_LEVEL -> settings.customAboveMessages
            }
            val combined = defaults + customs
            return combined.ifEmpty { listOf(defaultTemplatesFor(bucket).first().template) }
        }

        val daySeed = abs(summary.dayKey.hashCode())

        if (settings.mode == ReminderMode.SMART_ADAPTIVE) {
            // Water Level Checkpoints Mode!
            val checkpoints = computeWaterLevelCheckpoints(settings, summary.goalMl)
            return checkpoints
                .filter { it.minutesFromMidnight > nowMin }
                .filter { cp ->
                    if (!settings.pauseWhenGoalReached) return@filter true
                    // "On Track: Skip a checkpoint you've already reached"
                    summary.progressPercent < cp.targetPercent
                }
                .mapIndexed { idx, cp ->
                    val seed = daySeed + idx * 7 + cp.index * 5
                    val bucket = when {
                        cp.index == 0 -> ReminderMessageBucket.FIRST_WATER_LEVEL
                        summary.progressPercent >= cp.targetPercent -> ReminderMessageBucket.ABOVE_WATER_LEVEL
                        else -> ReminderMessageBucket.BELOW_WATER_LEVEL
                    }
                    val pool = activePool(bucket)
                    val raw = pool[abs(seed) % pool.size]
                    val body = formatMessageTemplate(
                        template = raw,
                        displayName = displayName,
                        goalMl = summary.goalMl,
                        currentMl = summary.totalEffectiveHydrationMl,
                        expectedPercent = cp.targetPercent,
                        unitSystem = unitSystem,
                        twoDecimals = twoDecimals
                    )
                    PlannedReminder(
                        hour = cp.minutesFromMidnight / 60,
                        minute = cp.minutesFromMidnight % 60,
                        title = "NeerMinder",
                        body = body,
                        stickerAssetName = stickerNames[abs(seed + idx * 3) % stickerNames.size],
                        showLiveCharacter = abs(seed) % 3 == 0
                    )
                }
        }

        val candidateMinutes: List<Int> = when (settings.mode) {
            ReminderMode.FIXED_TIMES -> settings.fixedTimesMinutesFromMidnight
                .distinct()
                .sorted()

            ReminderMode.INTERVAL -> {
                val step = settings.intervalMinutes.coerceIn(15, 360)
                buildList {
                    var t = startMin
                    while (t <= endMin) {
                        add(t)
                        t += step
                    }
                }
            }

            ReminderMode.SMART_ADAPTIVE -> emptyList()
        }

        val firstPool = activePool(ReminderMessageBucket.FIRST_WATER_LEVEL)
        return candidateMinutes
            .filter { it > nowMin }
            .mapIndexed { idx, slotMin ->
                val hour = slotMin / 60
                val minute = slotMin % 60
                val seed = daySeed + idx * 7 + hour * 3
                val raw = firstPool[abs(seed) % firstPool.size]
                val body = formatMessageTemplate(
                    template = raw,
                    displayName = displayName,
                    goalMl = summary.goalMl,
                    currentMl = summary.totalEffectiveHydrationMl,
                    expectedPercent = 100,
                    unitSystem = unitSystem,
                    twoDecimals = twoDecimals
                )
                PlannedReminder(
                    hour = hour,
                    minute = minute,
                    title = "NeerMinder",
                    body = body,
                    stickerAssetName = stickerNames[abs(seed + idx * 3) % stickerNames.size],
                    showLiveCharacter = abs(seed) % 3 == 0
                )
            }
    }
}

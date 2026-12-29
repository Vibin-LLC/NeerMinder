package com.neerminder.shared.analytics

import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DrinkEntry
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class AchievementItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconKey: String,
    val progress: Double,
    val isUnlocked: Boolean,
    val category: String
)

@Serializable
data class HydrationChallenge(
    val id: String,
    val title: String,
    val description: String,
    val targetDays: Int,
    val completedDays: Int,
    val iconKey: String
)

@Serializable
data class HydrationTip(
    val id: String,
    val title: String,
    val body: String,
    val category: String
)

@Serializable
data class HandbookSnapshot(
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val totalLifetimeLiters: Double,
    val achievements: List<AchievementItem>,
    val challenges: List<HydrationChallenge>,
    val tipOfTheDay: HydrationTip,
    val allTips: List<HydrationTip>
)

object HandbookEngine {

    val tips: List<HydrationTip> = listOf(
        HydrationTip(
            id = "tip_morning",
            title = "Start with a Morning Glass",
            body = "You lose 300–500 ml of water overnight through breathing and perspiration. Drinking a glass within 30 minutes of waking jumpstarts alertness.",
            category = "Habits"
        ),
        HydrationTip(
            id = "tip_coffee",
            title = "Coffee Still Hydrates (Mostly)",
            body = "Moderate coffee and tea contribute roughly 80–90% of their volume toward daily hydration—water is best, yet your morning cup still counts.",
            category = "Drink Science"
        ),
        HydrationTip(
            id = "tip_alcohol",
            title = "Match Alcohol 1-to-1 with Water",
            body = "Alcohol suppresses vasopressin (ADH), increasing fluid loss. Spirits have a net dehydrating effect—pair each alcoholic drink with a full glass of water.",
            category = "Drink Science"
        ),
        HydrationTip(
            id = "tip_pace",
            title = "Sip Steadily, Don't Chug",
            body = "Your kidneys process about 0.8–1.0 L per hour comfortably. Steady sipping improves absorption and avoids overhydration warnings.",
            category = "Safety"
        ),
        HydrationTip(
            id = "tip_electrolytes",
            title = "Electrolytes Matter in Heat & Workouts",
            body = "Sweating depletes sodium and potassium alongside water. On hot days or after intense workouts, milk or electrolyte drinks retain fluid more effectively.",
            category = "Performance"
        ),
        HydrationTip(
            id = "tip_night_owl",
            title = "Custom Day Reset Time",
            body = "Up past midnight? Adjust your Day Reset Time in Settings so late-night sips count toward your actual waking day—completely free in NeerMinder.",
            category = "App Tip"
        )
    )

    fun evaluate(
        entries: List<DrinkEntry>,
        todayDayKey: String,
        goalMl: Double,
        dayResetHour: Int = 0,
        timeZoneId: String? = null
    ): HandbookSnapshot {
        val tz = if (timeZoneId != null) TimeZone.of(timeZoneId) else TimeZone.currentSystemDefault()
        val todayDate = LocalDate.parse(todayDayKey)
        val byDay = entries.groupBy {
            HydrationCalculator.hydrationDayKey(it.timestampEpochMs, dayResetHour, timeZoneId)
        }

        val (currentStreak, bestStreak) = HistoryAnalyticsEngine.computeStreaks(byDay, todayDate, goalMl)
        val totalEffectiveLiters = entries.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0) / 1000.0
        val daysGoalMet = byDay.values.count { list -> list.sumOf { it.effectiveHydrationMl } >= goalMl }
        val distinctDrinkTypes = entries.map { it.drinkTypeId }.toSet().size
        val earlyBirdDays = byDay.values.count { list ->
            list.any { Instant.fromEpochMilliseconds(it.timestampEpochMs).toLocalDateTime(tz).hour < 9 }
        }
        val pureWaterGoalDays = byDay.values.count { list ->
            list.isNotEmpty() &&
                list.all { it.drinkTypeId == "water" || it.drinkTypeId == "sparkling_water" } &&
                list.sumOf { it.effectiveHydrationMl } >= goalMl
        }

        val achievements = listOf(
            achievement("first_sip", "First Drop", "Log your very first drink in NeerMinder", "drop", entries.size.toDouble(), 1.0, "Milestones"),
            achievement("goal_1", "Daily Goal Crushed", "Reach 100% of your hydration goal", "checkmark_seal", daysGoalMet.toDouble(), 1.0, "Milestones"),
            achievement("streak_3", "3-Day Flow", "Hit your goal 3 days in a row", "flame", bestStreak.toDouble(), 3.0, "Streaks"),
            achievement("streak_7", "7-Day Wave", "Maintain a full week hydration streak", "flame", bestStreak.toDouble(), 7.0, "Streaks"),
            achievement("streak_30", "30-Day Ocean", "Hit your daily goal for 30 straight days", "crown", bestStreak.toDouble(), 30.0, "Streaks"),
            achievement("early_bird", "Early Bird", "Log a drink before 9:00 AM on 5 days", "sunrise", earlyBirdDays.toDouble(), 5.0, "Habits"),
            achievement("pure_water", "Pure Neer", "Hit your goal using only water", "sparkles", pureWaterGoalDays.toDouble(), 1.0, "Habits"),
            achievement("variety_5", "Connoisseur", "Track 5 different beverage types", "cup", distinctDrinkTypes.toDouble(), 5.0, "Discovery"),
            achievement("vol_10l", "10 Liter Club", "Hydrate 10 liters lifetime", "water_waves", totalEffectiveLiters, 10.0, "Volume"),
            achievement("vol_100l", "100 Liter Club", "Hydrate 100 liters lifetime", "water_waves", totalEffectiveLiters, 100.0, "Volume"),
            achievement("vol_500l", "Hydro Legend", "Hydrate 500 liters lifetime", "trophy", totalEffectiveLiters, 500.0, "Volume")
        )

        val challenges = listOf(
            HydrationChallenge(
                id = "challenge_7day",
                title = "7-Day Hydration Streak",
                description = "Reach your daily hydration goal 7 days in a row.",
                targetDays = 7,
                completedDays = currentStreak.coerceAtMost(7),
                iconKey = "flame"
            ),
            HydrationChallenge(
                id = "challenge_early",
                title = "Morning Kickstart",
                description = "Log your first drink before 9:00 AM for 5 days.",
                targetDays = 5,
                completedDays = earlyBirdDays.coerceAtMost(5),
                iconKey = "sunrise"
            ),
            HydrationChallenge(
                id = "challenge_pure",
                title = "Pure Water Week",
                description = "Hit your goal with pure water on 3 separate days.",
                targetDays = 3,
                completedDays = pureWaterGoalDays.coerceAtMost(3),
                iconKey = "drop"
            )
        )

        val tipIdx = (todayDate.dayOfYear % tips.size).coerceIn(0, tips.lastIndex)
        return HandbookSnapshot(
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            totalLifetimeLiters = totalEffectiveLiters,
            achievements = achievements,
            challenges = challenges,
            tipOfTheDay = tips[tipIdx],
            allTips = tips
        )
    }

    private fun achievement(
        id: String,
        title: String,
        subtitle: String,
        iconKey: String,
        current: Double,
        target: Double,
        category: String
    ): AchievementItem {
        val ratio = (current / target.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
        return AchievementItem(
            id = id,
            title = title,
            subtitle = subtitle,
            iconKey = iconKey,
            progress = ratio,
            isUnlocked = current >= target,
            category = category
        )
    }
}

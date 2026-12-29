package com.neerminder.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class UnitSystem {
    US_OZ,
    UK_OZ,
    METRIC_ML,
    METRIC_L,
    US_PT
}

@Serializable
enum class BiologicalProfile {
    MALE,
    FEMALE,
    OTHER
}

@Serializable
enum class ActivityLevel {
    SEDENTARY,
    LIGHT,
    MODERATE,
    ACTIVE,
    ATHLETE
}

@Serializable
enum class LifeStageAdjustment {
    NONE,
    PREGNANT,
    BREASTFEEDING
}

@Serializable
enum class ClimateCondition {
    COOL,
    TEMPERATE,
    WARM,
    HOT,
    HUMID_HOT
}

@Serializable
enum class HomeDisplayStyle {
    SILHOUETTE,
    MASCOT_DROP,
    BOTTLE,
    LOTUS,
    RINGS,
    WAVE
}

@Serializable
enum class SilhouetteVariant {
    CLASSIC,
    ATHLETIC,
    RELAXED,
    CURVY
}

@Serializable
enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class AccentPalette {
    OCEAN,
    LAGOON,
    PINK,
    CORAL,
    INDIGO,
    EMERALD,
    SUNSET
}

@Serializable
enum class AppIconBadgeMode {
    NONE,
    PERCENTAGE,
    REMAINING
}

@Serializable
enum class DrinkCategory {
    WATER,
    TEA_COFFEE,
    DAIRY_PLANT,
    JUICE_SMOOTHIE,
    ELECTROLYTE,
    SODA,
    SOUP,
    ALCOHOL,
    CUSTOM
}

@Serializable
enum class LogSource {
    MANUAL,
    QUICK_CUP,
    NATURAL_LANGUAGE,
    WIDGET,
    WATCH,
    SHORTCUT,
    HEALTH_SYNC,
    IMPORT
}

@Serializable
enum class ReminderMode {
    SMART_ADAPTIVE,
    INTERVAL,
    FIXED_TIMES
}

@Serializable
data class DrinkType(
    val id: String,
    val name: String,
    val category: DrinkCategory,
    /**
     * Multiplier applied to raw volume to compute net effective hydration.
     * Water = 1.0, Electrolyte = 1.15, Milk = 1.10, Coffee = 0.85, Beer = 0.60, Wine = 0.45, Spirits = -0.50.
     */
    val hydrationFactor: Double,
    /** ARGB hex color, e.g. 0xFF2B8CEE */
    val colorHex: Long,
    val iconKey: String,
    val caffeineMgPer100Ml: Double = 0.0,
    val alcoholAbvPercent: Double = 0.0,
    val isCustom: Boolean = false,
    val isArchived: Boolean = false
)

@Serializable
data class CupPreset(
    val id: String,
    val name: String,
    val volumeMl: Double,
    val iconKey: String,
    val defaultDrinkTypeId: String = "water",
    val sortOrder: Int = 0
)

@Serializable
data class DrinkEntry(
    val id: String,
    val timestampEpochMs: Long,
    val volumeMl: Double,
    val effectiveHydrationMl: Double,
    val drinkTypeId: String,
    val drinkName: String,
    val colorHex: Long,
    val caffeineMg: Double = 0.0,
    val alcoholUnits: Double = 0.0,
    val note: String? = null,
    val source: LogSource = LogSource.MANUAL,
    val externalHealthId: String? = null
)

@Serializable
data class UserProfile(
    val displayName: String = "Hydrator",
    val weightKg: Double = 70.0,
    val biologicalProfile: BiologicalProfile = BiologicalProfile.OTHER,
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val lifeStage: LifeStageAdjustment = LifeStageAdjustment.NONE,
    val climateCondition: ClimateCondition = ClimateCondition.TEMPERATE,
    val manualGoalMl: Double? = null,
    val useDynamicWeatherGoal: Boolean = true,
    val useWorkoutGoalBoost: Boolean = true,
    val unitSystem: UnitSystem = UnitSystem.US_OZ,
    /** 1 = Monday, 7 = Sunday (ISO-8601) */
    val weekStartDayOfWeek: Int = 7,
    /** Hour [0..5] when a new hydration day begins (for night owls) */
    val dayResetHour: Int = 0,
    val overhydrationHourlyLimitMl: Double = 1000.0,
    val overhydrationDailyMultiplier: Double = 1.75,
    val homeDisplayStyle: HomeDisplayStyle = HomeDisplayStyle.SILHOUETTE,
    val silhouetteVariant: SilhouetteVariant = SilhouetteVariant.CLASSIC,
    val selectedCharacterId: String = "classic_casual",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.OCEAN,
    val hapticsEnabled: Boolean = true,
    val waterHapticsEnabled: Boolean = true,
    val overhydrationAlertEnabled: Boolean = true,
    val showTwoDecimals: Boolean = false,
    val useMetricWeightKg: Boolean = false,
    val tiltPhysicsEnabled: Boolean = true,
    val appIconBadgeMode: AppIconBadgeMode = AppIconBadgeMode.NONE,
    val healthSyncEnabled: Boolean = false,
    val iCloudSyncEnabled: Boolean = true
)

@Serializable
data class ReminderSettings(
    val enabled: Boolean = true,
    val mode: ReminderMode = ReminderMode.FIXED_TIMES,
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val endHour: Int = 19,
    val endMinute: Int = 0,
    val intervalMinutes: Int = 60,
    val waterLevelCheckpointCount: Int = 8,
    val fixedTimesMinutesFromMidnight: List<Int> = listOf(480, 570, 660, 750, 840, 930, 1020),
    /** Active days of week using ISO 1=Mon .. 7=Sun */
    val activeDaysOfWeek: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val pauseWhenGoalReached: Boolean = true,
    val snoozeAfterLogMinutes: Int = 30,
    val snoozeAfterLogEnabled: Boolean = false,
    val showProgressInNotification: Boolean = true,
    val timeSensitiveNotifications: Boolean = false,
    val dailySummaryNotification: Boolean = false,
    val soundKey: String = "droplet_chime",
    val disabledMessageIds: List<String> = emptyList(),
    val customFirstMessages: List<String> = emptyList(),
    val customBelowMessages: List<String> = emptyList(),
    val customAboveMessages: List<String> = emptyList()
)

@Serializable
data class DynamicGoalContext(
    val temperatureCelsius: Double? = null,
    val humidityPercent: Double? = null,
    val workoutMinutesToday: Int = 0,
    val activeCaloriesBurnedToday: Double = 0.0
)

@Serializable
data class GoalBreakdown(
    val baseGoalMl: Double,
    val activityBoostMl: Double,
    val climateBoostMl: Double,
    val lifeStageBoostMl: Double,
    val workoutBoostMl: Double,
    val totalGoalMl: Double,
    val isManualOverride: Boolean
)

@Serializable
enum class OverhydrationSeverity {
    NONE,
    HOURLY_PACE_WARNING,
    DAILY_LIMIT_WARNING,
    BOTH
}

@Serializable
data class OverhydrationStatus(
    val severity: OverhydrationSeverity,
    val lastHourVolumeMl: Double,
    val hourlyLimitMl: Double,
    val todayEffectiveMl: Double,
    val dailyUpperLimitMl: Double,
    val message: String?
)

@Serializable
data class DailyHydrationSummary(
    val dayKey: String,
    val totalRawVolumeMl: Double,
    val totalEffectiveHydrationMl: Double,
    val goalMl: Double,
    val progressRatio: Double,
    val progressPercent: Int,
    val remainingMl: Double,
    val totalCaffeineMg: Double,
    val totalAlcoholUnits: Double,
    val entryCount: Int,
    val goalMet: Boolean,
    val segments: List<DrinkColorSegment>
)

@Serializable
data class DrinkColorSegment(
    val drinkTypeId: String,
    val drinkName: String,
    val colorHex: Long,
    val effectiveHydrationMl: Double,
    val rawVolumeMl: Double,
    val shareOfIntake: Double
)

@Serializable
data class ExportPayload(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val profile: UserProfile,
    val reminderSettings: ReminderSettings,
    val customDrinks: List<DrinkType>,
    val cups: List<CupPreset>,
    val entries: List<DrinkEntry>
)

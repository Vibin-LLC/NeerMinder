package com.neerminder.shared.engine

import com.neerminder.shared.model.*
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Instant

object HydrationCalculator {

    const val ML_PER_US_OZ: Double = 29.5735295625
    const val ML_PER_UK_OZ: Double = 28.4130625
    const val ML_PER_US_PT: Double = 473.176473
    const val KG_PER_LB: Double = 0.45359237
    private const val ONE_HOUR_MS: Long = 3_600_000L

    fun toDisplayVolume(volumeMl: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.US_OZ -> volumeMl / ML_PER_US_OZ
        UnitSystem.UK_OZ -> volumeMl / ML_PER_UK_OZ
        UnitSystem.METRIC_ML -> volumeMl
        UnitSystem.METRIC_L -> volumeMl / 1000.0
        UnitSystem.US_PT -> volumeMl / ML_PER_US_PT
    }

    fun fromDisplayVolume(displayValue: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.US_OZ -> displayValue * ML_PER_US_OZ
        UnitSystem.UK_OZ -> displayValue * ML_PER_UK_OZ
        UnitSystem.METRIC_ML -> displayValue
        UnitSystem.METRIC_L -> displayValue * 1000.0
        UnitSystem.US_PT -> displayValue * ML_PER_US_PT
    }

    fun unitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.US_OZ, UnitSystem.UK_OZ -> "oz"
        UnitSystem.METRIC_ML -> "ml"
        UnitSystem.METRIC_L -> "L"
        UnitSystem.US_PT -> "pt"
    }

    fun formatVolume(
        volumeMl: Double,
        unitSystem: UnitSystem,
        includeUnit: Boolean = true,
        twoDecimals: Boolean = false
    ): String {
        val value = toDisplayVolume(volumeMl, unitSystem)
        val formatted = when (unitSystem) {
            UnitSystem.METRIC_ML -> {
                if (twoDecimals) formatTwoDecimals(value) else value.roundToInt().toString()
            }
            UnitSystem.METRIC_L, UnitSystem.US_PT -> {
                if (twoDecimals) formatTwoDecimals(value) else formatTwoDecimalsTrimmed(value)
            }
            UnitSystem.US_OZ, UnitSystem.UK_OZ -> {
                if (twoDecimals) {
                    formatTwoDecimals(value)
                } else {
                    val roundedTenth = (value * 10.0).roundToInt() / 10.0
                    if (roundedTenth % 1.0 == 0.0) roundedTenth.roundToInt().toString()
                    else formatOneDecimal(roundedTenth)
                }
            }
        }
        return if (includeUnit) "$formatted${unitLabel(unitSystem)}" else formatted
    }

    private fun formatOneDecimal(v: Double): String {
        val tenths = (v * 10.0).roundToInt()
        val whole = tenths / 10
        val frac = abs(tenths % 10)
        return if (frac == 0) "$whole" else "$whole.$frac"
    }

    private fun formatTwoDecimals(v: Double): String {
        val hundredths = (v * 100.0).roundToInt()
        val whole = hundredths / 100
        val frac = abs(hundredths % 100).toString().padStart(2, '0')
        return "$whole.$frac"
    }

    private fun formatTwoDecimalsTrimmed(v: Double): String {
        val raw = formatTwoDecimals(v)
        return raw.trimEnd('0').trimEnd('.')
    }

    /**
     * Science-based daily goal calculation:
     * - Base: ~33 ml/kg (adjusted slightly by biological profile)
     * - Activity level boost
     * - Climate / live weather boost
     * - Life stage boost (pregnancy +300 ml, breastfeeding +700 ml)
     * - Synced workout boost (~10 ml per active minute or ~1 ml per active kcal)
     */
    fun calculateGoal(
        profile: UserProfile,
        context: DynamicGoalContext = DynamicGoalContext()
    ): GoalBreakdown {
        val profileMultiplier = when (profile.biologicalProfile) {
            BiologicalProfile.MALE -> 35.0
            BiologicalProfile.FEMALE -> 31.0
            BiologicalProfile.OTHER -> 33.0
        }
        val baseGoal = (profile.weightKg.coerceIn(30.0, 220.0) * profileMultiplier)
            .coerceIn(1400.0, 4500.0)

        val activityBoost = when (profile.activityLevel) {
            ActivityLevel.SEDENTARY -> 0.0
            ActivityLevel.LIGHT -> 250.0
            ActivityLevel.MODERATE -> 450.0
            ActivityLevel.ACTIVE -> 700.0
            ActivityLevel.ATHLETE -> 1000.0
        }

        val climateBoost = if (profile.useDynamicWeatherGoal && context.temperatureCelsius != null) {
            val tempBoost = when {
                context.temperatureCelsius >= 35.0 -> 700.0
                context.temperatureCelsius >= 29.0 -> 450.0
                context.temperatureCelsius >= 24.0 -> 220.0
                else -> 0.0
            }
            val humidityBoost = if ((context.humidityPercent ?: 0.0) >= 70.0 && context.temperatureCelsius >= 25.0) {
                180.0
            } else {
                0.0
            }
            tempBoost + humidityBoost
        } else {
            when (profile.climateCondition) {
                ClimateCondition.COOL -> 0.0
                ClimateCondition.TEMPERATE -> 0.0
                ClimateCondition.WARM -> 250.0
                ClimateCondition.HOT -> 500.0
                ClimateCondition.HUMID_HOT -> 650.0
            }
        }

        val lifeStageBoost = when (profile.lifeStage) {
            LifeStageAdjustment.NONE -> 0.0
            LifeStageAdjustment.PREGNANT -> 300.0
            LifeStageAdjustment.BREASTFEEDING -> 700.0
        }

        val workoutBoost = if (profile.useWorkoutGoalBoost) {
            val byMinutes = context.workoutMinutesToday.coerceAtLeast(0) * 10.0
            val byCalories = context.activeCaloriesBurnedToday.coerceAtLeast(0.0) * 0.9
            max(byMinutes, byCalories).coerceAtMost(1500.0)
        } else {
            0.0
        }

        val manual = profile.manualGoalMl
        if (manual != null && manual > 0.0) {
            val adjustedManual = manual +
                (if (profile.useDynamicWeatherGoal && context.temperatureCelsius != null) climateBoost else 0.0) +
                workoutBoost
            return GoalBreakdown(
                baseGoalMl = manual,
                activityBoostMl = 0.0,
                climateBoostMl = if (profile.useDynamicWeatherGoal && context.temperatureCelsius != null) climateBoost else 0.0,
                lifeStageBoostMl = 0.0,
                workoutBoostMl = workoutBoost,
                totalGoalMl = roundGoalMl(adjustedManual),
                isManualOverride = true
            )
        }

        val total = roundGoalMl(baseGoal + activityBoost + climateBoost + lifeStageBoost + workoutBoost)
        return GoalBreakdown(
            baseGoalMl = roundGoalMl(baseGoal),
            activityBoostMl = activityBoost,
            climateBoostMl = climateBoost,
            lifeStageBoostMl = lifeStageBoost,
            workoutBoostMl = workoutBoost,
            totalGoalMl = total,
            isManualOverride = false
        )
    }

    private fun roundGoalMl(rawMl: Double): Double = ((rawMl / 50.0).roundToInt() * 50.0).coerceAtLeast(500.0)

    fun computeEffectiveHydrationMl(volumeMl: Double, drinkType: DrinkType): Double {
        return volumeMl * drinkType.hydrationFactor
    }

    fun computeCaffeineMg(volumeMl: Double, drinkType: DrinkType): Double {
        return (volumeMl / 100.0) * drinkType.caffeineMgPer100Ml
    }

    /** Standard alcohol units (1 unit = 10 ml pure ethanol). */
    fun computeAlcoholUnits(volumeMl: Double, drinkType: DrinkType): Double {
        if (drinkType.alcoholAbvPercent <= 0.0) return 0.0
        return (volumeMl * (drinkType.alcoholAbvPercent / 100.0)) / 10.0
    }

    fun createEntry(
        id: String,
        timestampEpochMs: Long,
        volumeMl: Double,
        drinkType: DrinkType,
        note: String? = null,
        source: LogSource = LogSource.MANUAL,
        externalHealthId: String? = null
    ): DrinkEntry {
        val safeVolume = volumeMl.coerceAtLeast(1.0)
        return DrinkEntry(
            id = id,
            timestampEpochMs = timestampEpochMs,
            volumeMl = safeVolume,
            effectiveHydrationMl = computeEffectiveHydrationMl(safeVolume, drinkType),
            drinkTypeId = drinkType.id,
            drinkName = drinkType.name,
            colorHex = drinkType.colorHex,
            caffeineMg = computeCaffeineMg(safeVolume, drinkType),
            alcoholUnits = computeAlcoholUnits(safeVolume, drinkType),
            note = note,
            source = source,
            externalHealthId = externalHealthId
        )
    }

    /**
     * Computes the logical hydration day key (YYYY-MM-DD), shifting midnight by [dayResetHour]
     * so night owls logging at 1:30 AM with a 3 AM reset still credit yesterday's hydration day.
     */
    fun hydrationDayKey(
        timestampEpochMs: Long,
        dayResetHour: Int = 0,
        timeZoneId: String? = null
    ): String {
        val tz = if (timeZoneId != null) TimeZone.of(timeZoneId) else TimeZone.currentSystemDefault()
        val local = Instant.fromEpochMilliseconds(timestampEpochMs).toLocalDateTime(tz)
        val clampedReset = dayResetHour.coerceIn(0, 5)
        val logicalDate: LocalDate = if (local.hour < clampedReset) {
            local.date.minus(1, DateTimeUnit.DAY)
        } else {
            local.date
        }
        return logicalDate.toString()
    }

    fun summarizeDay(
        dayKey: String,
        entries: List<DrinkEntry>,
        goalMl: Double
    ): DailyHydrationSummary {
        val safeGoal = goalMl.coerceAtLeast(1.0)
        val totalRaw = entries.sumOf { it.volumeMl }
        val totalEffective = entries.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0)
        val totalCaffeine = entries.sumOf { it.caffeineMg }
        val totalAlcohol = entries.sumOf { it.alcoholUnits }
        val ratio = (totalEffective / safeGoal).coerceAtLeast(0.0)
        val percent = (ratio * 100.0).roundToInt()
        val remaining = (safeGoal - totalEffective).coerceAtLeast(0.0)

        val positiveSegments = entries
            .groupBy { it.drinkTypeId }
            .map { (typeId, group) ->
                val eff = group.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0)
                val raw = group.sumOf { it.volumeMl }
                DrinkColorSegment(
                    drinkTypeId = typeId,
                    drinkName = group.first().drinkName,
                    colorHex = group.first().colorHex,
                    effectiveHydrationMl = eff,
                    rawVolumeMl = raw,
                    shareOfIntake = 0.0
                )
            }
            .filter { it.rawVolumeMl > 0.0 }
            .sortedByDescending { it.effectiveHydrationMl }

        val sumPositiveEff = positiveSegments.sumOf { it.effectiveHydrationMl }.coerceAtLeast(1.0)
        val normalizedSegments = positiveSegments.map {
            it.copy(shareOfIntake = (it.effectiveHydrationMl / sumPositiveEff).coerceIn(0.0, 1.0))
        }

        return DailyHydrationSummary(
            dayKey = dayKey,
            totalRawVolumeMl = totalRaw,
            totalEffectiveHydrationMl = totalEffective,
            goalMl = safeGoal,
            progressRatio = ratio,
            progressPercent = percent,
            remainingMl = remaining,
            totalCaffeineMg = totalCaffeine,
            totalAlcoholUnits = totalAlcohol,
            entryCount = entries.size,
            goalMet = totalEffective >= safeGoal,
            segments = normalizedSegments
        )
    }

    fun evaluateOverhydration(
        entries: List<DrinkEntry>,
        nowEpochMs: Long,
        dailyGoalMl: Double,
        profile: UserProfile
    ): OverhydrationStatus {
        val oneHourAgo = nowEpochMs - ONE_HOUR_MS
        val lastHourVolume = entries
            .filter { it.timestampEpochMs in oneHourAgo..nowEpochMs }
            .sumOf { it.volumeMl }

        val todayEffective = entries.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0)
        val dailyUpper = dailyGoalMl * profile.overhydrationDailyMultiplier.coerceAtLeast(1.25)

        if (!profile.overhydrationAlertEnabled) {
            return OverhydrationStatus(
                severity = OverhydrationSeverity.NONE,
                lastHourVolumeMl = lastHourVolume,
                hourlyLimitMl = profile.overhydrationHourlyLimitMl,
                todayEffectiveMl = todayEffective,
                dailyUpperLimitMl = dailyUpper,
                message = null
            )
        }

        val hourlyExceeded = lastHourVolume > profile.overhydrationHourlyLimitMl
        val dailyExceeded = todayEffective > dailyUpper

        val severity = when {
            hourlyExceeded && dailyExceeded -> OverhydrationSeverity.BOTH
            hourlyExceeded -> OverhydrationSeverity.HOURLY_PACE_WARNING
            dailyExceeded -> OverhydrationSeverity.DAILY_LIMIT_WARNING
            else -> OverhydrationSeverity.NONE
        }

        val message = when (severity) {
            OverhydrationSeverity.NONE -> null
            OverhydrationSeverity.HOURLY_PACE_WARNING ->
                "Pace check: you logged ${formatVolume(lastHourVolume, profile.unitSystem)} in the past hour. Kidneys process ~0.8–1L/hr comfortably—consider spacing out your sips."
            OverhydrationSeverity.DAILY_LIMIT_WARNING ->
                "High intake alert: you've reached ${((todayEffective / dailyGoalMl) * 100).roundToInt()}% of your daily goal. Avoid excessive fluid intake without electrolytes."
            OverhydrationSeverity.BOTH ->
                "Overhydration caution: both your hourly pace (${formatVolume(lastHourVolume, profile.unitSystem)}/hr) and daily total are very high. Pause and rest."
        }

        return OverhydrationStatus(
            severity = severity,
            lastHourVolumeMl = lastHourVolume,
            hourlyLimitMl = profile.overhydrationHourlyLimitMl,
            todayEffectiveMl = todayEffective,
            dailyUpperLimitMl = dailyUpper,
            message = message
        )
    }
}

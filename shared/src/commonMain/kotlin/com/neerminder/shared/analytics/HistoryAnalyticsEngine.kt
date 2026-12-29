package com.neerminder.shared.analytics

import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DrinkColorSegment
import com.neerminder.shared.model.DrinkEntry
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.time.Instant

@Serializable
enum class HistoryRange {
    DAY,
    WEEK,
    MONTH,
    YEAR
}

@Serializable
data class ChartBucket(
    val key: String,
    val label: String,
    val totalEffectiveMl: Double,
    val totalRawMl: Double,
    val segments: List<DrinkColorSegment>
)

@Serializable
data class GoalBreakdownBracket(
    val label: String,
    val dayCount: Int,
    val share: Double,
    val colorHex: Long
)

@Serializable
data class CriticalHydrationStats(
    val thresholdMl: Double,
    val zeroIntakeDays: Int,
    val belowThresholdDays: Int,
    val healthyDays: Int
)

@Serializable
data class HistoryReport(
    val range: HistoryRange,
    val periodLabel: String,
    val startDayKey: String,
    val endDayKey: String,
    val goalMl: Double,
    val buckets: List<ChartBucket>,
    val totalEffectiveMl: Double,
    val totalRawMl: Double,
    val dailyAverageMl: Double,
    val averageDrinkSizeMl: Double,
    val mostLoggedDrinkId: String?,
    val mostLoggedDrinkName: String?,
    val mostLoggedCount: Int,
    val goalsMetCount: Int,
    val totalDaysInRange: Int,
    val goalAchievedPercent: Int,
    val currentStreakDays: Int,
    val bestStreakDays: Int,
    val drinkBreakdown: List<DrinkColorSegment>,
    val goalBreakdownBrackets: List<GoalBreakdownBracket>,
    val mostCommonBracketLabel: String,
    val criticalStats: CriticalHydrationStats,
    val periodTotalGoalMl: Double,
    val periodCompletionPercent: Int,
    val totalCaffeineMg: Double,
    val totalAlcoholUnits: Double,
    val entries: List<DrinkEntry>
)

object HistoryAnalyticsEngine {

    private val shortWeekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val shortMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun buildReport(
        allEntries: List<DrinkEntry>,
        range: HistoryRange,
        anchorDayKey: String,
        goalMl: Double,
        dayResetHour: Int = 0,
        weekStartDayOfWeek: Int = 7,
        filterDrinkTypeId: String? = null,
        timeZoneId: String? = null
    ): HistoryReport {
        val tz = if (timeZoneId != null) TimeZone.of(timeZoneId) else TimeZone.currentSystemDefault()
        val anchorDate = LocalDate.parse(anchorDayKey)

        val entriesByDay: Map<String, List<DrinkEntry>> = allEntries
            .groupBy { HydrationCalculator.hydrationDayKey(it.timestampEpochMs, dayResetHour, timeZoneId) }

        val (currentStreak, bestStreak) = computeStreaks(entriesByDay, anchorDate, goalMl)

        val filteredAll = if (filterDrinkTypeId != null) {
            allEntries.filter { it.drinkTypeId == filterDrinkTypeId }
        } else {
            allEntries
        }
        val filteredByDay = filteredAll.groupBy {
            HydrationCalculator.hydrationDayKey(it.timestampEpochMs, dayResetHour, timeZoneId)
        }

        val (startDate, endDate, buckets, periodLabel) = when (range) {
            HistoryRange.DAY -> {
                val dayEntries = filteredByDay[anchorDate.toString()].orEmpty()
                val hourBuckets = (0..23 step 3).map { startHour ->
                    val endHour = startHour + 3
                    val bucketEntries = dayEntries.filter { entry ->
                        val h = Instant.fromEpochMilliseconds(entry.timestampEpochMs).toLocalDateTime(tz).hour
                        h in startHour until endHour
                    }
                    val label = when (startHour) {
                        0 -> "12a"
                        6 -> "6a"
                        12 -> "12p"
                        18 -> "6p"
                        else -> "${if (startHour % 12 == 0) 12 else startHour % 12}${if (startHour < 12) "a" else "p"}"
                    }
                    toChartBucket("$anchorDate-$startHour", label, bucketEntries)
                }
                val label = "${shortMonths[anchorDate.month.number - 1]} ${anchorDate.day}, ${anchorDate.year}"
                Quad(anchorDate, anchorDate, hourBuckets, label)
            }

            HistoryRange.WEEK -> {
                val start = startOfWeek(anchorDate, weekStartDayOfWeek)
                val end = start.plus(6, DateTimeUnit.DAY)
                val dayBuckets = (0..6).map { offset ->
                    val d = start.plus(offset, DateTimeUnit.DAY)
                    val label = shortWeekdays[d.dayOfWeek.isoDayNumber - 1]
                    toChartBucket(d.toString(), label, filteredByDay[d.toString()].orEmpty())
                }
                val label = "${formatShortDate(start)} to ${formatShortDate(end)}"
                Quad(start, end, dayBuckets, label)
            }

            HistoryRange.MONTH -> {
                val start = LocalDate(anchorDate.year, anchorDate.month.number, 1)
                val nextMonth = start.plus(1, DateTimeUnit.MONTH)
                val end = nextMonth.minus(1, DateTimeUnit.DAY)
                val dayCount = end.day
                val dayBuckets = (0 until dayCount).map { offset ->
                    val d = start.plus(offset, DateTimeUnit.DAY)
                    val label = if (d.day == 1 || d.day % 5 == 0 || d.day == dayCount) {
                        d.day.toString()
                    } else ""
                    toChartBucket(d.toString(), label, filteredByDay[d.toString()].orEmpty())
                }
                val label = "${shortMonths[start.month.number - 1]} ${start.year}"
                Quad(start, end, dayBuckets, label)
            }

            HistoryRange.YEAR -> {
                val start = LocalDate(anchorDate.year, 1, 1)
                val end = LocalDate(anchorDate.year, 12, 31)
                val monthBuckets = (1..12).map { month ->
                    val mStart = LocalDate(anchorDate.year, month, 1)
                    val mEnd = mStart.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
                    val mEntries = collectEntriesInRange(filteredByDay, mStart, mEnd)
                    val daysWithLogs = (0 until mEnd.day).count { off ->
                        !filteredByDay[mStart.plus(off, DateTimeUnit.DAY).toString()].isNullOrEmpty()
                    }.coerceAtLeast(1)
                    // For year view, display daily average per month so bars compare cleanly against daily goal
                    val rawBucket = toChartBucket("${anchorDate.year}-$month", shortMonths[month - 1], mEntries)
                    rawBucket.copy(
                        totalEffectiveMl = rawBucket.totalEffectiveMl / daysWithLogs,
                        totalRawMl = rawBucket.totalRawMl / daysWithLogs,
                        segments = rawBucket.segments.map {
                            it.copy(
                                effectiveHydrationMl = it.effectiveHydrationMl / daysWithLogs,
                                rawVolumeMl = it.rawVolumeMl / daysWithLogs
                            )
                        }
                    )
                }
                Quad(start, end, monthBuckets, anchorDate.year.toString())
            }
        }

        val rangeEntries = collectEntriesInRange(filteredByDay, startDate, endDate)
            .sortedByDescending { it.timestampEpochMs }

        val totalEffective = rangeEntries.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0)
        val totalRaw = rangeEntries.sumOf { it.volumeMl }
        val totalCaffeine = rangeEntries.sumOf { it.caffeineMg }
        val totalAlcohol = rangeEntries.sumOf { it.alcoholUnits }

        val allDays = generateDateRange(startDate, endDate)
        val activeDays = allDays.count { !filteredByDay[it.toString()].isNullOrEmpty() }.coerceAtLeast(1)
        val dailyAverage = totalEffective / activeDays
        val avgDrinkSize = if (rangeEntries.isEmpty()) 0.0 else totalRaw / rangeEntries.size

        val goalsMet = allDays.count { day ->
            val sum = filteredByDay[day.toString()].orEmpty().sumOf { it.effectiveHydrationMl }
            sum >= goalMl
        }
        val goalPct = if (allDays.isEmpty()) 0 else ((goalsMet.toDouble() / allDays.size) * 100.0).roundToInt()

        val mostLoggedGroup = rangeEntries.groupBy { it.drinkTypeId }.maxByOrNull { it.value.size }
        val breakdown = buildSegments(rangeEntries)

        // Goal Breakdown Brackets across days in range (0%, 1-49%, 50-74%, 75-99%, 100%+)
        val dailyTotals = allDays.map { d ->
            filteredByDay[d.toString()].orEmpty().sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0)
        }
        val dayDenom = allDays.size.coerceAtLeast(1).toDouble()
        val zeroDays = dailyTotals.count { it <= 0.1 }
        val b1to49 = dailyTotals.count { it > 0.1 && (it / goalMl) < 0.50 }
        val b50to74 = dailyTotals.count { (it / goalMl) in 0.50..<0.75 }
        val b75to99 = dailyTotals.count { (it / goalMl) in 0.75..<1.00 }
        val b100Plus = dailyTotals.count { (it / goalMl) >= 1.00 }

        val brackets = listOf(
            GoalBreakdownBracket("0%", zeroDays, zeroDays / dayDenom, 0xFFEF4444),
            GoalBreakdownBracket("1–49%", b1to49, b1to49 / dayDenom, 0xFFF97316),
            GoalBreakdownBracket("50–74%", b50to74, b50to74 / dayDenom, 0xFFF59E0B),
            GoalBreakdownBracket("75–99%", b75to99, b75to99 / dayDenom, 0xFF38BDF8),
            GoalBreakdownBracket("100%+", b100Plus, b100Plus / dayDenom, 0xFF22C55E)
        )
        val mostCommonBracket = brackets.maxByOrNull { it.dayCount }?.label ?: "0%"

        // Critical Hydration Days (default threshold = 50% of daily goal)
        val critThreshold = goalMl * 0.50
        val critZero = dailyTotals.count { it <= 0.1 }
        val critBelow = dailyTotals.count { it > 0.1 && it < critThreshold }
        val critHealthy = dailyTotals.count { it >= critThreshold }
        val criticalStats = CriticalHydrationStats(
            thresholdMl = critThreshold,
            zeroIntakeDays = critZero,
            belowThresholdDays = critBelow,
            healthyDays = critHealthy
        )

        val periodTotalGoal = goalMl * allDays.size.coerceAtLeast(1)
        val periodCompletionPct = ((totalEffective / periodTotalGoal.coerceAtLeast(1.0)) * 100.0).roundToInt().coerceIn(0, 999)

        return HistoryReport(
            range = range,
            periodLabel = periodLabel,
            startDayKey = startDate.toString(),
            endDayKey = endDate.toString(),
            goalMl = goalMl,
            buckets = buckets,
            totalEffectiveMl = totalEffective,
            totalRawMl = totalRaw,
            dailyAverageMl = dailyAverage,
            averageDrinkSizeMl = avgDrinkSize,
            mostLoggedDrinkId = mostLoggedGroup?.key,
            mostLoggedDrinkName = mostLoggedGroup?.value?.firstOrNull()?.drinkName,
            mostLoggedCount = mostLoggedGroup?.value?.size ?: 0,
            goalsMetCount = goalsMet,
            totalDaysInRange = allDays.size,
            goalAchievedPercent = goalPct,
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            drinkBreakdown = breakdown,
            goalBreakdownBrackets = brackets,
            mostCommonBracketLabel = mostCommonBracket,
            criticalStats = criticalStats,
            periodTotalGoalMl = periodTotalGoal,
            periodCompletionPercent = periodCompletionPct,
            totalCaffeineMg = totalCaffeine,
            totalAlcoholUnits = totalAlcohol,
            entries = rangeEntries
        )
    }

    fun shiftAnchorDayKey(anchorDayKey: String, range: HistoryRange, delta: Int): String {
        val date = LocalDate.parse(anchorDayKey)
        val shifted = when (range) {
            HistoryRange.DAY -> date.plus(delta, DateTimeUnit.DAY)
            HistoryRange.WEEK -> date.plus(delta * 7, DateTimeUnit.DAY)
            HistoryRange.MONTH -> date.plus(delta, DateTimeUnit.MONTH)
            HistoryRange.YEAR -> date.plus(delta, DateTimeUnit.YEAR)
        }
        return shifted.toString()
    }

    fun computeStreaks(
        entriesByDay: Map<String, List<DrinkEntry>>,
        todayDate: LocalDate,
        goalMl: Double
    ): Pair<Int, Int> {
        val metDays = entriesByDay
            .filterValues { list -> list.sumOf { it.effectiveHydrationMl } >= goalMl }
            .keys
            .map { LocalDate.parse(it) }
            .sorted()

        if (metDays.isEmpty()) return 0 to 0

        var best = 1
        var run = 1
        for (i in 1 until metDays.size) {
            if (metDays[i - 1].plus(1, DateTimeUnit.DAY) == metDays[i]) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
        }

        val metSet = metDays.toHashSet()
        var current = 0
        var cursor = if (metSet.contains(todayDate)) todayDate else todayDate.minus(1, DateTimeUnit.DAY)
        while (metSet.contains(cursor)) {
            current++
            cursor = cursor.minus(1, DateTimeUnit.DAY)
        }
        return current to best
    }

    private fun startOfWeek(date: LocalDate, weekStartDayOfWeek: Int): LocalDate {
        val targetStart = weekStartDayOfWeek.coerceIn(1, 7)
        val diff = (date.dayOfWeek.isoDayNumber - targetStart + 7) % 7
        return date.minus(diff, DateTimeUnit.DAY)
    }

    private fun formatShortDate(date: LocalDate): String {
        val mm = date.month.number.toString().padStart(2, '0')
        val dd = date.day.toString().padStart(2, '0')
        val yy = (date.year % 100).toString().padStart(2, '0')
        return "$mm/$dd/$yy"
    }

    private fun generateDateRange(start: LocalDate, end: LocalDate): List<LocalDate> {
        val list = mutableListOf<LocalDate>()
        var cursor = start
        while (cursor <= end) {
            list.add(cursor)
            cursor = cursor.plus(1, DateTimeUnit.DAY)
        }
        return list
    }

    private fun collectEntriesInRange(
        byDay: Map<String, List<DrinkEntry>>,
        start: LocalDate,
        end: LocalDate
    ): List<DrinkEntry> {
        val result = mutableListOf<DrinkEntry>()
        var cursor = start
        while (cursor <= end) {
            byDay[cursor.toString()]?.let { result.addAll(it) }
            cursor = cursor.plus(1, DateTimeUnit.DAY)
        }
        return result
    }

    private fun toChartBucket(key: String, label: String, entries: List<DrinkEntry>): ChartBucket {
        val segments = buildSegments(entries)
        return ChartBucket(
            key = key,
            label = label,
            totalEffectiveMl = entries.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0),
            totalRawMl = entries.sumOf { it.volumeMl },
            segments = segments
        )
    }

    private fun buildSegments(entries: List<DrinkEntry>): List<DrinkColorSegment> {
        val rawSegments = entries
            .groupBy { it.drinkTypeId }
            .map { (typeId, group) ->
                DrinkColorSegment(
                    drinkTypeId = typeId,
                    drinkName = group.first().drinkName,
                    colorHex = group.first().colorHex,
                    effectiveHydrationMl = group.sumOf { it.effectiveHydrationMl }.coerceAtLeast(0.0),
                    rawVolumeMl = group.sumOf { it.volumeMl },
                    shareOfIntake = 0.0
                )
            }
            .sortedByDescending { it.effectiveHydrationMl }

        val sum = rawSegments.sumOf { it.effectiveHydrationMl }.coerceAtLeast(1.0)
        return rawSegments.map {
            it.copy(shareOfIntake = (it.effectiveHydrationMl / sum).coerceIn(0.0, 1.0))
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

package com.neerminder.shared

import com.neerminder.shared.analytics.HistoryRange
import com.neerminder.shared.data.DataPortability
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.nlp.NaturalLanguageDrinkParser
import com.neerminder.shared.reminders.ReminderPlanner
import com.neerminder.shared.store.InMemoryPersistenceDriver
import com.neerminder.shared.store.InMemoryShardedPersistenceDriver
import com.neerminder.shared.store.NeerMinderStore
import com.neerminder.shared.sync.DriveSyncEngine
import kotlin.math.abs
import kotlin.test.*

class NeerMinderSharedTest {

    @Test
    fun goalCalculationReflectsWeightActivityWeatherLifeStageAndWorkouts() {
        val baseProfile = UserProfile(
            weightKg = 70.0,
            biologicalProfile = BiologicalProfile.MALE,
            activityLevel = ActivityLevel.MODERATE,
            lifeStage = LifeStageAdjustment.NONE,
            climateCondition = ClimateCondition.TEMPERATE
        )
        val base = HydrationCalculator.calculateGoal(baseProfile)
        assertFalse(base.isManualOverride)
        assertTrue(base.totalGoalMl in 2700.0..3100.0, "Expected ~2900ml, got ${base.totalGoalMl}")

        val hotWorkout = HydrationCalculator.calculateGoal(
            baseProfile.copy(lifeStage = LifeStageAdjustment.PREGNANT),
            DynamicGoalContext(temperatureCelsius = 33.0, humidityPercent = 75.0, workoutMinutesToday = 45)
        )
        assertTrue(hotWorkout.climateBoostMl > 500.0)
        assertEquals(300.0, hotWorkout.lifeStageBoostMl)
        assertEquals(450.0, hotWorkout.workoutBoostMl)
        assertTrue(hotWorkout.totalGoalMl > base.totalGoalMl + 1000.0)
    }

    @Test
    fun alcoholAndCoffeeHydrationFactorsAndUnits() {
        val coffee = DefaultCatalog.findDrink("coffee")
        val spirits = DefaultCatalog.findDrink("spirits")
        val beer = DefaultCatalog.findDrink("beer")

        val coffeeEntry = HydrationCalculator.createEntry("1", 1_766_650_000_000L, 250.0, coffee)
        assertTrue(coffeeEntry.effectiveHydrationMl < 250.0 && coffeeEntry.effectiveHydrationMl > 180.0)
        assertEquals(100.0, coffeeEntry.caffeineMg, 0.5)

        val spiritEntry = HydrationCalculator.createEntry("2", 1_766_650_000_000L, 50.0, spirits)
        assertEquals(25.0, spiritEntry.effectiveHydrationMl, 1.0)
        assertTrue(spiritEntry.alcoholUnits > 1.5)

        val beerEntry = HydrationCalculator.createEntry("3", 1_766_650_000_000L, 500.0, beer)
        assertEquals(450.0, beerEntry.effectiveHydrationMl, 1.0)
        assertEquals(2.5, beerEntry.alcoholUnits, 0.05)

        val coconutWater = DefaultCatalog.findDrink("coconut_water")
        val cocoEntry = HydrationCalculator.createEntry("4", 1_766_650_000_000L, 300.0, coconutWater)
        assertEquals(360.0, cocoEntry.effectiveHydrationMl, 1.0)
    }

    @Test
    fun customDayResetHourCreditsLateNightLogsToPreviousDay() {
        // 2026-12-25 01:30:00 UTC = 1798162200000L
        val dec25_0130Utc = 1798162200000L
        assertEquals("2026-12-25", HydrationCalculator.hydrationDayKey(dec25_0130Utc, dayResetHour = 0, timeZoneId = "UTC"))
        assertEquals("2026-12-24", HydrationCalculator.hydrationDayKey(dec25_0130Utc, dayResetHour = 3, timeZoneId = "UTC"))
    }

    @Test
    fun overhydrationTriggersOnFastHourlyPaceAndExcessiveDailyTotal() {
        val now = 1_798_190_000_000L
        val profile = UserProfile(manualGoalMl = 2000.0, overhydrationHourlyLimitMl = 1000.0, overhydrationDailyMultiplier = 1.75)
        val water = DefaultCatalog.findDrink("water")
        val fastEntries = listOf(
            HydrationCalculator.createEntry("a", now - 20 * 60_000L, 650.0, water),
            HydrationCalculator.createEntry("b", now - 5 * 60_000L, 550.0, water)
        )
        val hourlyAlert = HydrationCalculator.evaluateOverhydration(fastEntries, now, 2000.0, profile)
        assertEquals(OverhydrationSeverity.HOURLY_PACE_WARNING, hourlyAlert.severity)
        assertNotNull(hourlyAlert.message)

        val hugeEntries = fastEntries + HydrationCalculator.createEntry("c", now - 5 * 3_600_000L, 2600.0, water)
        val bothAlert = HydrationCalculator.evaluateOverhydration(hugeEntries, now, 2000.0, profile)
        assertEquals(OverhydrationSeverity.BOTH, bothAlert.severity)
    }

    @Test
    fun naturalLanguageParserHandlesMultipleDrinksUnitsAndSynonyms() {
        val parsed = NaturalLanguageDrinkParser.parse(
            "two 12oz coffees and half a liter of sparkling water + a pint of IPA",
            preferredUnits = UnitSystem.US_OZ
        )
        assertEquals(3, parsed.size)

        assertEquals("coffee", parsed[0].drinkTypeId)
        assertTrue(abs(parsed[0].volumeMl - 24 * HydrationCalculator.ML_PER_US_OZ) < 5.0)

        assertEquals("sparkling_water", parsed[1].drinkTypeId)
        assertEquals(500.0, parsed[1].volumeMl, 1.0)

        assertEquals("beer", parsed[2].drinkTypeId)
        assertEquals(473.18, parsed[2].volumeMl, 1.0)
    }

    @Test
    fun naturalLanguageParserSupportsDoubleEspressoAndWineGlass() {
        val parsed = NaturalLanguageDrinkParser.parse("double espresso and a glass of red wine")
        assertEquals(2, parsed.size)
        assertEquals("espresso", parsed[0].drinkTypeId)
        assertEquals(60.0, parsed[0].volumeMl, 1.0)
        assertEquals("wine", parsed[1].drinkTypeId)
        assertEquals(150.0, parsed[1].volumeMl, 1.0)
    }

    @Test
    fun naturalLanguageParserSplitsUnseparatedDrinksWithPerItemTimes() {
        // 2026-12-26T10:52:00Z
        val now = 1_798_282_320_000L
        val parsed = NaturalLanguageDrinkParser.parse(
            input = "2oz water at 3pm 5oz milk 2pm",
            preferredUnits = UnitSystem.US_OZ,
            nowEpochMs = now,
            timeZoneId = "UTC"
        )
        assertEquals(2, parsed.size)

        assertEquals("water", parsed[0].drinkTypeId)
        assertTrue(abs(parsed[0].volumeMl - 2.0 * HydrationCalculator.ML_PER_US_OZ) < 1.0)
        assertTrue(parsed[0].hasExplicitTime)
        // 15:00:00Z on 2026-12-26
        assertEquals(1_798_297_200_000L, parsed[0].timestampEpochMs)

        assertEquals("milk", parsed[1].drinkTypeId)
        assertTrue(abs(parsed[1].volumeMl - 5.0 * HydrationCalculator.ML_PER_US_OZ) < 1.0)
        assertTrue(parsed[1].hasExplicitTime)
        // 14:00:00Z on 2026-12-26
        assertEquals(1_798_293_600_000L, parsed[1].timestampEpochMs)
    }

    @Test
    fun naturalLanguageParserHandlesRnRelativeAndSharedTimes() {
        val now = 1_798_282_320_000L // 2026-12-26T10:52:00Z

        val rnAndAgo = NaturalLanguageDrinkParser.parse(
            input = "16oz water rn and 12oz protein shake 30 mins ago",
            preferredUnits = UnitSystem.US_OZ,
            nowEpochMs = now,
            timeZoneId = "UTC"
        )
        assertEquals(2, rnAndAgo.size)
        assertEquals("water", rnAndAgo[0].drinkTypeId)
        assertEquals(now, rnAndAgo[0].timestampEpochMs)
        assertTrue(rnAndAgo[0].hasExplicitTime)

        assertEquals("protein_shake", rnAndAgo[1].drinkTypeId)
        assertEquals(now - 30L * 60_000L, rnAndAgo[1].timestampEpochMs)
        assertTrue(rnAndAgo[1].hasExplicitTime)

        val spaceOnlyThree = NaturalLanguageDrinkParser.parse(
            input = "20oz water 12oz coffee 8oz juice",
            preferredUnits = UnitSystem.US_OZ,
            nowEpochMs = now,
            timeZoneId = "UTC"
        )
        assertEquals(3, spaceOnlyThree.size)
        assertEquals("water", spaceOnlyThree[0].drinkTypeId)
        assertEquals("coffee", spaceOnlyThree[1].drinkTypeId)
        assertEquals("juice", spaceOnlyThree[2].drinkTypeId)

        val sharedLeadingTime = NaturalLanguageDrinkParser.parse(
            input = "at 2pm I had 8oz water and 6oz juice",
            preferredUnits = UnitSystem.US_OZ,
            nowEpochMs = now,
            timeZoneId = "UTC"
        )
        assertEquals(2, sharedLeadingTime.size)
        assertEquals(1_798_293_600_000L, sharedLeadingTime[0].timestampEpochMs)
        assertEquals(1_798_293_600_000L, sharedLeadingTime[1].timestampEpochMs)

        val bareAtHour = NaturalLanguageDrinkParser.parse(
            input = "water at 3",
            preferredUnits = UnitSystem.US_OZ,
            nowEpochMs = now,
            timeZoneId = "UTC"
        )
        assertEquals(1, bareAtHour.size)
        assertEquals(240.0, bareAtHour[0].volumeMl, 1.0) // "3" is 3pm, NOT 3 glasses!
        assertEquals(1_798_297_200_000L, bareAtHour[0].timestampEpochMs)
    }

    @Test
    fun storeLogsPersistsUndoesComputesHistoryAndImportsWaterMinderCsv() {
        var now = 1_798_195_200_000L // 2026-12-25T10:40:00Z
        val driver = InMemoryPersistenceDriver()
        val store = NeerMinderStore(persistence = driver, clockEpochMsProvider = { now })

        store.updateProfile(store.currentSnapshot().profile.copy(manualGoalMl = 2000.0, unitSystem = UnitSystem.METRIC_ML))
        store.logDrink(500.0, "water")
        store.logDrink(350.0, "coffee")
        assertEquals(2, store.currentSnapshot().todayEntries.size)
        assertTrue(store.currentSnapshot().canUndo)

        // Undo removes coffee
        store.undoLastLog()
        assertEquals(1, store.currentSnapshot().todayEntries.size)
        assertEquals(500.0, store.currentSnapshot().todaySummary.totalEffectiveHydrationMl, 0.1)

        // Persist reload check
        val reloaded = NeerMinderStore(persistence = driver, clockEpochMsProvider = { now })
        assertEquals(1, reloaded.currentSnapshot().todayEntries.size)

        // WaterMinder CSV migration check
        val wmCsv = """
            Date,Amount,Unit,Type
            2026-12-24 08:30:00,16,oz,Water
            2026-12-24 11:00:00,12,oz,Coffee
            2026-12-24 19:00:00,500,ml,Electrolyte
        """.trimIndent()
        val importedCount = reloaded.importWaterMinderCsv(wmCsv)
        assertEquals(3, importedCount)

        // History report check
        val weekReport = reloaded.buildHistoryReport(HistoryRange.WEEK, "2026-12-25")
        assertEquals(4, weekReport.entries.size)
        assertEquals(7, weekReport.buckets.size)
        assertTrue(weekReport.totalEffectiveMl > 1500.0)
        assertNotNull(weekReport.mostLoggedDrinkName)

        // JSON export/import roundtrip
        val backupJson = reloaded.exportBackupJson()
        val freshStore = NeerMinderStore(clockEpochMsProvider = { now })
        assertTrue(freshStore.importBackupJson(backupJson))
        assertEquals(4, freshStore.currentSnapshot().totalEntryCount)
    }

    @Test
    fun shardedPersistenceIsolatesWritesPerYearAndProfile() {
        val ts2024 = 1_719_835_200_000L // 2024-07-01T12:00:00Z
        val ts2025 = 1_751_371_200_000L // 2025-07-01T12:00:00Z
        val ts2026 = 1_782_907_200_000L // 2026-07-01T12:00:00Z

        val shardedDriver = InMemoryShardedPersistenceDriver()
        val store = NeerMinderStore(shardedPersistence = shardedDriver, clockEpochMsProvider = { ts2026 })
        store.updateProfile(store.currentSnapshot().profile.copy(displayName = "Sethu"))
        store.logDrink(300.0, "water", timestampEpochMs = ts2024)
        store.logDrink(400.0, "coffee", timestampEpochMs = ts2025)
        assertEquals(listOf("2024", "2025"), shardedDriver.listShardKeys())
        val writes2024Before = shardedDriver.shardWriteCounts["2024"] ?: 0
        val writes2025Before = shardedDriver.shardWriteCounts["2025"] ?: 0
        val profileWritesBefore = shardedDriver.profileWriteCount

        // Logging in 2026 ONLY writes shard "2026" (never rewrites 2024, 2025, or profile!)
        store.logDrink(500.0, "water", timestampEpochMs = ts2026)
        assertEquals(writes2024Before, shardedDriver.shardWriteCounts["2024"] ?: 0)
        assertEquals(writes2025Before, shardedDriver.shardWriteCounts["2025"] ?: 0)
        assertEquals(profileWritesBefore, shardedDriver.profileWriteCount)
        assertEquals(1, shardedDriver.shardWriteCounts["2026"])

        // Updating profile ONLY writes profile_v2.json (never rewrites any entry shards!)
        store.updateProfile(store.currentSnapshot().profile.copy(accentPalette = AccentPalette.INDIGO))
        assertEquals(profileWritesBefore + 1, shardedDriver.profileWriteCount)
        assertEquals(1, shardedDriver.shardWriteCounts["2026"])

        // Cold reload from sharded driver restores all 3 years intact
        val reloaded = NeerMinderStore(shardedPersistence = shardedDriver, clockEpochMsProvider = { ts2026 })
        assertEquals(3, reloaded.totalEntryCount())
        assertEquals(AccentPalette.INDIGO, reloaded.currentSnapshot().profile.accentPalette)
    }

    @Test
    fun watchRollingWindowKeepsPayloadTinyWithoutErasingOldIphoneHistory() {
        val ts2024 = 1_719_835_200_000L // 2024-07-01
        val tsNow = 1_798_500_000_000L  // 2026-12-28

        val phone = NeerMinderStore(shardedPersistence = InMemoryShardedPersistenceDriver(), clockEpochMsProvider = { tsNow })
        phone.logDrink(350.0, "water", timestampEpochMs = ts2024)
        phone.logDrink(500.0, "water", timestampEpochMs = tsNow - 3_600_000L)

        // Watch window (14 days) excludes 2024 history
        val watchPayload = phone.exportWatchWindowState(windowDays = 14)
        assertFalse(watchPayload.contains(ts2024.toString()))

        val watch = NeerMinderStore(shardedPersistence = InMemoryShardedPersistenceDriver(), clockEpochMsProvider = { tsNow })
        assertTrue(watch.mergeRemoteState(watchPayload, preferRemoteSettings = true))
        assertEquals(1, watch.totalEntryCount())

        // User logs on Watch, Watch pushes back to Phone -> Phone preserves 2024 history AND gains Watch log!
        watch.logDrink(250.0, "coffee", timestampEpochMs = tsNow)
        val backPayload = watch.exportWatchWindowState(windowDays = 14)
        assertTrue(phone.mergeRemoteState(backPayload, preferRemoteSettings = false))
        assertEquals(3, phone.totalEntryCount())
    }

    @Test
    fun driveV2ShardedSyncMergesEntriesAndUnboundedTombstonesAcrossDevices() {
        val ts2026 = 1_782_907_200_000L
        val deviceA = NeerMinderStore(shardedPersistence = InMemoryShardedPersistenceDriver(), clockEpochMsProvider = { ts2026 })
        val deviceB = NeerMinderStore(shardedPersistence = InMemoryShardedPersistenceDriver(), clockEpochMsProvider = { ts2026 })

        val e1 = deviceA.logDrink(300.0, "water", timestampEpochMs = ts2026)
        val e2 = deviceA.logDrink(250.0, "tea", timestampEpochMs = ts2026 + 60_000L)
        deviceA.updateProfile(deviceA.currentSnapshot().profile.copy(displayName = "CrossPlatform"))

        // Device A -> Drive -> Device B
        val profJson = DriveSyncEngine.encodeProfileEnvelope(deviceA, ts2026 + 1000L, "ios")
        val shardJson = DriveSyncEngine.encodeYearShardEnvelope(deviceA, "2026", ts2026 + 1000L, "ios")

        val profMerge = DriveSyncEngine.applyRemoteProfileEnvelope(deviceB, profJson, localUpdatedAtEpochMs = 0L)
        assertNotNull(profMerge)
        assertTrue(profMerge.appliedRemoteProfile)
        assertEquals("CrossPlatform", deviceB.currentSnapshot().profile.displayName)

        val shardMerge = DriveSyncEngine.applyRemoteYearShardEnvelope(deviceB, shardJson)
        assertNotNull(shardMerge)
        assertEquals(2, deviceB.totalEntryCount())

        // Device B deletes e1 and adds e3 -> sync back to Device A
        assertTrue(deviceB.deleteEntry(e1.id))
        deviceB.logDrink(400.0, "coffee", timestampEpochMs = ts2026 + 120_000L)
        val shardFromB = DriveSyncEngine.encodeYearShardEnvelope(deviceB, "2026", ts2026 + 200_000L, "android")

        val backMerge = DriveSyncEngine.applyRemoteYearShardEnvelope(deviceA, shardFromB)
        assertNotNull(backMerge)
        assertEquals(2, deviceA.totalEntryCount())
        assertTrue(deviceA.entriesByIds(listOf(e1.id)).isEmpty())
        assertEquals(1, deviceA.entriesByIds(listOf(e2.id)).size)
    }

    @Test
    fun multiYearStressTestBoundsSnapshotWhilePreservingAllHistory() {
        val base2022 = 1_641_000_000_000L // Jan 2022
        val dayMs = 86_400_000L
        val driver = InMemoryShardedPersistenceDriver()
        val store = NeerMinderStore(shardedPersistence = driver, clockEpochMsProvider = { base2022 + 1800L * dayMs })

        // Seed 5 years (1,800 days x 3 drinks/day = 5,400 entries) via bulk import
        val entries = buildList(5400) {
            var idx = 0
            for (d in 0 until 1800) {
                for (slot in 0 until 3) {
                    val ts = base2022 + d * dayMs + slot * 14_400_000L
                    add(
                        HydrationCalculator.createEntry(
                            id = "bulk_${idx++}",
                            timestampEpochMs = ts,
                            volumeMl = 300.0,
                            drinkType = DefaultCatalog.findDrink("water")
                        )
                    )
                }
            }
        }
        val payload = DataPortability.exportJson(
            ExportPayload(
                exportedAtEpochMs = base2022,
                profile = UserProfile(),
                reminderSettings = ReminderSettings(),
                customDrinks = emptyList(),
                cups = DefaultCatalog.defaultCups,
                entries = entries
            )
        )
        assertTrue(store.importBackupJson(payload))
        assertEquals(5400, store.totalEntryCount())
        assertEquals(50, store.currentSnapshot().recentEntries.size)
        assertTrue(driver.listShardKeys().size >= 5)
    }

    @Test
    fun smartAdaptiveRemindersPauseWhenGoalMet() {
        val settings = ReminderSettings(
            enabled = true,
            mode = ReminderMode.SMART_ADAPTIVE,
            startHour = 8,
            endHour = 20,
            intervalMinutes = 120,
            pauseWhenGoalReached = true
        )
        val behindSummary = HydrationCalculator.summarizeDay("2026-12-25", emptyList(), 2000.0)
        val reminders = ReminderPlanner.planForToday(settings, behindSummary, UnitSystem.US_OZ, 9, 0)
        assertTrue(reminders.isNotEmpty())

        val metSummary = HydrationCalculator.summarizeDay(
            "2026-12-25",
            listOf(HydrationCalculator.createEntry("1", 1000L, 2100.0, DefaultCatalog.findDrink("water"))),
            2000.0
        )
        val paused = ReminderPlanner.planForToday(settings, metSummary, UnitSystem.US_OZ, 9, 0)
        assertTrue(paused.isEmpty())
    }
}

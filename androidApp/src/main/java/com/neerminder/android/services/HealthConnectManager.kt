package com.neerminder.android.services

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Volume
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DefaultCatalog
import com.neerminder.shared.model.DrinkEntry
import com.neerminder.shared.model.DynamicGoalContext
import com.neerminder.shared.model.LogSource
import com.neerminder.shared.store.NeerMinderStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Bidirectional Android Health Connect integration (Android 14+ built-in).
 * Automatically interoperates with Google Health (Fitbit), Samsung Health, and any Health Connect app.
 */
class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(HydrationRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    )

    fun isAvailable(): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    private fun clientOrNull(): HealthConnectClient? {
        return if (isAvailable()) HealthConnectClient.getOrCreate(context) else null
    }

    suspend fun hasAllPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        return granted.containsAll(requiredPermissions)
    }

    /** Reads the user's most recent body weight (kg) from Health Connect for onboarding auto-fill. */
    suspend fun readLatestWeightKg(): Double? {
        val client = clientOrNull() ?: return null
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        if (HealthPermission.getReadPermission(WeightRecord::class) !in granted) return null
        val now = Instant.now()
        return runCatching {
            val weightResp = client.readRecords(
                ReadRecordsRequest(
                    WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minusSeconds(365L * 86400L), now)
                )
            )
            weightResp.records.maxByOrNull { it.time }?.weight?.inKilograms
                ?.takeIf { it in 30.0..220.0 }
        }.getOrNull()
    }

    suspend fun writeHydrationEntry(entry: DrinkEntry) {
        if (entry.effectiveHydrationMl <= 0.0) return
        val client = clientOrNull() ?: return
        if (!hasAllPermissions()) return

        val instant = Instant.ofEpochMilli(entry.timestampEpochMs)
        val offset = ZoneId.systemDefault().rules.getOffset(instant)
        val record = HydrationRecord(
            startTime = instant,
            startZoneOffset = offset,
            endTime = instant.plusSeconds(1),
            endZoneOffset = offset,
            volume = Volume.milliliters(entry.effectiveHydrationMl),
            metadata = Metadata.manualEntry(clientRecordId = entry.id)
        )
        runCatching { client.insertRecords(listOf(record)) }
    }

    suspend fun syncFromHealthConnect(store: NeerMinderStore) {
        val client = clientOrNull() ?: return
        if (!store.currentSnapshot().profile.healthSyncEnabled) return
        if (!hasAllPermissions()) return

        val now = Instant.now()
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val todayRange = TimeRangeFilter.between(startOfDay, now)

        // 1. Read external hydration records (e.g. from Samsung Health or Google Health)
        runCatching {
            val response = client.readRecords(
                ReadRecordsRequest(HydrationRecord::class, timeRangeFilter = todayRange)
            )
            val water = DefaultCatalog.findDrink("water")
            val external = response.records
                .filter { it.metadata.dataOrigin.packageName != context.packageName }
                .mapNotNull { rec ->
                    val ml = rec.volume.inMilliliters
                    if (ml < 1.0) null else HydrationCalculator.createEntry(
                        id = "hc_${rec.metadata.id}",
                        timestampEpochMs = rec.startTime.toEpochMilli(),
                        volumeMl = ml,
                        drinkType = water,
                        note = "Health Connect",
                        source = LogSource.HEALTH_SYNC,
                        externalHealthId = rec.metadata.id
                    )
                }
            store.mergeExternalHealthEntries(external)
        }

        // 2. Read today's workouts & active calories for dynamic goal boosts
        val workoutMinutes = runCatching {
            val sessions = client.readRecords(
                ReadRecordsRequest(ExerciseSessionRecord::class, timeRangeFilter = todayRange)
            )
            sessions.records.sumOf {
                ((it.endTime.toEpochMilli() - it.startTime.toEpochMilli()) / 60_000L).toInt().coerceAtLeast(0)
            }
        }.getOrDefault(0)

        val activeKcal = runCatching {
            val calResp = client.readRecords(
                ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, timeRangeFilter = todayRange)
            )
            calResp.records.sumOf { it.energy.inKilocalories }
        }.getOrDefault(0.0)

        store.updateDynamicGoalContext(
            DynamicGoalContext(
                workoutMinutesToday = workoutMinutes,
                activeCaloriesBurnedToday = activeKcal
            )
        )

        // 3. Read most recent weight
        runCatching {
            val weightResp = client.readRecords(
                ReadRecordsRequest(
                    WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minusSeconds(90L * 86400L), now)
                )
            )
            val latestKg = weightResp.records.maxByOrNull { it.time }?.weight?.inKilograms
            if (latestKg != null && latestKg in 30.0..220.0) {
                store.updateProfile(store.currentSnapshot().profile.copy(weightKg = latestKg))
            }
        }
    }
}

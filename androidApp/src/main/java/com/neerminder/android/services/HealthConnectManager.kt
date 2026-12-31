package com.neerminder.android.services

import android.content.Context
import android.content.Intent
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

data class HealthConnectPermissionStatus(
    val sdkAvailable: Boolean = false,
    val readHydration: Boolean = false,
    val writeHydration: Boolean = false,
    val readWeight: Boolean = false,
    val readExercise: Boolean = false,
    val readActiveCalories: Boolean = false
) {
    val grantedCount: Int
        get() = listOf(readHydration, writeHydration, readWeight, readExercise, readActiveCalories).count { it }
    val totalCount: Int get() = 5
    val hasAnyPermission: Boolean get() = grantedCount > 0
    val hasAllPermissions: Boolean get() = grantedCount == totalCount
}

data class HealthConnectSyncSummary(
    val synced: Boolean = false,
    val importedHydrationCount: Int = 0,
    val workoutMinutesToday: Int = 0,
    val activeCaloriesBurnedToday: Double = 0.0,
    val latestWeightKg: Double? = null,
    val lastSyncedEpochMs: Long = 0L
)

/**
 * Bidirectional Android Health Connect integration (Android 14+ built-in).
 * Automatically interoperates with Google Health (Fitbit), Samsung Health, and any Health Connect app.
 *
 * Every permission is checked and handled independently so users can grant any subset gracefully.
 */
class HealthConnectManager(private val context: Context) {

    companion object {
        val PERM_READ_HYDRATION: String = HealthPermission.getReadPermission(HydrationRecord::class)
        val PERM_WRITE_HYDRATION: String = HealthPermission.getWritePermission(HydrationRecord::class)
        val PERM_READ_WEIGHT: String = HealthPermission.getReadPermission(WeightRecord::class)
        val PERM_READ_EXERCISE: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val PERM_READ_ACTIVE_CALORIES: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    }

    val requiredPermissions: Set<String> = setOf(
        PERM_READ_HYDRATION,
        PERM_WRITE_HYDRATION,
        PERM_READ_WEIGHT,
        PERM_READ_EXERCISE,
        PERM_READ_ACTIVE_CALORIES
    )

    fun isAvailable(): Boolean {
        return runCatching {
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
        }.getOrDefault(false)
    }

    private fun clientOrNull(): HealthConnectClient? {
        return if (isAvailable()) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null
    }

    suspend fun getGrantedPermissions(): Set<String> {
        val client = clientOrNull() ?: return emptySet()
        return runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
    }

    suspend fun getPermissionStatus(): HealthConnectPermissionStatus {
        val available = isAvailable()
        if (!available) return HealthConnectPermissionStatus(sdkAvailable = false)
        val granted = getGrantedPermissions()
        return HealthConnectPermissionStatus(
            sdkAvailable = true,
            readHydration = PERM_READ_HYDRATION in granted,
            writeHydration = PERM_WRITE_HYDRATION in granted,
            readWeight = PERM_READ_WEIGHT in granted,
            readExercise = PERM_READ_EXERCISE in granted,
            readActiveCalories = PERM_READ_ACTIVE_CALORIES in granted
        )
    }

    suspend fun hasAllPermissions(): Boolean = getPermissionStatus().hasAllPermissions

    suspend fun hasAnyPermission(): Boolean = getPermissionStatus().hasAnyPermission

    fun openHealthConnectSettings() {
        val intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /** Reads the user's most recent body weight (kg) from Health Connect if READ_WEIGHT is granted. */
    suspend fun readLatestWeightKg(): Double? {
        val client = clientOrNull() ?: return null
        val granted = getGrantedPermissions()
        if (PERM_READ_WEIGHT !in granted) return null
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

    /** Writes a logged drink to Health Connect whenever WRITE_HYDRATION is granted (works gracefully even if other permissions were declined). */
    suspend fun writeHydrationEntry(entry: DrinkEntry) {
        if (entry.effectiveHydrationMl <= 0.0) return
        val client = clientOrNull() ?: return
        val granted = getGrantedPermissions()
        if (PERM_WRITE_HYDRATION !in granted) return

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

    /**
     * Gracefully syncs whichever Health Connect data types the user granted:
     * - READ_HYDRATION: imports external water logs (Samsung Health, Google Health, etc.)
     * - READ_EXERCISE: reads today's workout duration to compute dynamic workout hydration boost
     * - READ_ACTIVE_CALORIES_BURNED: reads today's active calories burned for workout hydration boost
     * - READ_WEIGHT: keeps profile body weight updated for personalized base hydration goal calculation
     */
    suspend fun syncFromHealthConnect(store: NeerMinderStore): HealthConnectSyncSummary {
        val client = clientOrNull() ?: return HealthConnectSyncSummary()
        if (!store.currentSnapshot().profile.healthSyncEnabled) return HealthConnectSyncSummary()
        val granted = getGrantedPermissions()
        if (granted.isEmpty()) return HealthConnectSyncSummary()

        val now = Instant.now()
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val todayRange = TimeRangeFilter.between(startOfDay, now)

        var importedCount = 0
        // 1. Read external hydration records (only if READ_HYDRATION is granted)
        if (PERM_READ_HYDRATION in granted) {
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
                importedCount = external.size
                store.mergeExternalHealthEntries(external)
            }
        }

        // 2. Read today's workouts (only if READ_EXERCISE is granted)
        val workoutMinutes = if (PERM_READ_EXERCISE in granted) {
            runCatching {
                val sessions = client.readRecords(
                    ReadRecordsRequest(ExerciseSessionRecord::class, timeRangeFilter = todayRange)
                )
                sessions.records.sumOf {
                    ((it.endTime.toEpochMilli() - it.startTime.toEpochMilli()) / 60_000L).toInt().coerceAtLeast(0)
                }
            }.getOrDefault(0)
        } else {
            0
        }

        // 3. Read today's active calories burned (only if READ_ACTIVE_CALORIES_BURNED is granted)
        val activeKcal = if (PERM_READ_ACTIVE_CALORIES in granted) {
            runCatching {
                val calResp = client.readRecords(
                    ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, timeRangeFilter = todayRange)
                )
                calResp.records.sumOf { it.energy.inKilocalories }
            }.getOrDefault(0.0)
        } else {
            0.0
        }

        val currentContext = store.currentSnapshot().dynamicGoalContext
        store.updateDynamicGoalContext(
            currentContext.copy(
                workoutMinutesToday = workoutMinutes,
                activeCaloriesBurnedToday = activeKcal
            )
        )

        // 4. Read most recent body weight (only if READ_WEIGHT is granted)
        var latestKg: Double? = null
        if (PERM_READ_WEIGHT in granted) {
            runCatching {
                val weightResp = client.readRecords(
                    ReadRecordsRequest(
                        WeightRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(now.minusSeconds(90L * 86400L), now)
                    )
                )
                val kg = weightResp.records.maxByOrNull { it.time }?.weight?.inKilograms
                if (kg != null && kg in 30.0..220.0) {
                    latestKg = kg
                    store.updateProfile(store.currentSnapshot().profile.copy(weightKg = kg))
                }
            }
        }

        return HealthConnectSyncSummary(
            synced = true,
            importedHydrationCount = importedCount,
            workoutMinutesToday = workoutMinutes,
            activeCaloriesBurnedToday = activeKcal,
            latestWeightKg = latestKg,
            lastSyncedEpochMs = System.currentTimeMillis()
        )
    }
}

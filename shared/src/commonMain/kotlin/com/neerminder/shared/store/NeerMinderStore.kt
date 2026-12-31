package com.neerminder.shared.store

import com.neerminder.shared.analytics.HandbookEngine
import com.neerminder.shared.analytics.HandbookSnapshot
import com.neerminder.shared.analytics.HistoryAnalyticsEngine
import com.neerminder.shared.analytics.HistoryRange
import com.neerminder.shared.analytics.HistoryReport
import com.neerminder.shared.data.DataPortability
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import com.neerminder.shared.nlp.NaturalLanguageDrinkParser
import com.neerminder.shared.nlp.ParsedDrinkItem
import com.neerminder.shared.reminders.PlannedReminder
import com.neerminder.shared.reminders.ReminderPlanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.time.Clock

interface PersistenceDriver {
    fun loadRawState(): String?
    fun saveRawState(serialized: String)
}

/**
 * Scalable multi-year persistence driver partitioning metadata (~3 KB) from yearly entry shards (`YYYY`).
 * Logging a drink only writes the active year's shard instead of rewriting multi-year history.
 */
interface ShardedPersistenceDriver {
    fun loadProfileMeta(): String?
    fun saveProfileMeta(serialized: String)
    fun listShardKeys(): List<String>
    fun loadShard(shardKey: String): String?
    fun saveShard(shardKey: String, serialized: String)
    fun deleteShard(shardKey: String)
}

class CallbackPersistenceDriver(
    private val onLoad: () -> String?,
    private val onSave: (String) -> Unit
) : PersistenceDriver {
    override fun loadRawState(): String? = onLoad()
    override fun saveRawState(serialized: String) = onSave(serialized)
}

class CallbackShardedPersistenceDriver(
    private val onLoadProfileMeta: () -> String?,
    private val onSaveProfileMeta: (String) -> Unit,
    private val onListShardKeys: () -> List<String>,
    private val onLoadShard: (String) -> String?,
    private val onSaveShard: (String, String) -> Unit,
    private val onDeleteShard: (String) -> Unit
) : ShardedPersistenceDriver {
    override fun loadProfileMeta(): String? = onLoadProfileMeta()
    override fun saveProfileMeta(serialized: String) = onSaveProfileMeta(serialized)
    override fun listShardKeys(): List<String> = onListShardKeys()
    override fun loadShard(shardKey: String): String? = onLoadShard(shardKey)
    override fun saveShard(shardKey: String, serialized: String) = onSaveShard(shardKey, serialized)
    override fun deleteShard(shardKey: String) = onDeleteShard(shardKey)
}

class InMemoryPersistenceDriver : PersistenceDriver {
    private var state: String? = null
    override fun loadRawState(): String? = state
    override fun saveRawState(serialized: String) {
        state = serialized
    }
}

class InMemoryShardedPersistenceDriver : ShardedPersistenceDriver {
    var profileMeta: String? = null
    val shards: MutableMap<String, String> = LinkedHashMap()
    var profileWriteCount: Int = 0
        private set
    val shardWriteCounts: MutableMap<String, Int> = LinkedHashMap()

    override fun loadProfileMeta(): String? = profileMeta
    override fun saveProfileMeta(serialized: String) {
        profileMeta = serialized
        profileWriteCount++
    }

    override fun listShardKeys(): List<String> = shards.keys.sorted()
    override fun loadShard(shardKey: String): String? = shards[shardKey]
    override fun saveShard(shardKey: String, serialized: String) {
        shards[shardKey] = serialized
        shardWriteCounts[shardKey] = (shardWriteCounts[shardKey] ?: 0) + 1
    }

    override fun deleteShard(shardKey: String) {
        shards.remove(shardKey)
    }
}

/** Legacy v1 single-blob state format (retained for Watch window sync, JSON export, and one-time migration). */
@Serializable
data class PersistedStoreState(
    val profile: UserProfile = UserProfile(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val customDrinks: List<DrinkType> = emptyList(),
    val cups: List<CupPreset> = DefaultCatalog.defaultCups,
    val entries: List<DrinkEntry> = emptyList(),
    val dynamicGoalContext: DynamicGoalContext = DynamicGoalContext()
)

/** Compact v2 profile & configuration file (~3 KB), stored separately from multi-year drink logs. */
@Serializable
data class ProfileMetaState(
    val schemaVersion: Int = 2,
    val profile: UserProfile = UserProfile(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val customDrinks: List<DrinkType> = emptyList(),
    val cups: List<CupPreset> = DefaultCatalog.defaultCups,
    val dynamicGoalContext: DynamicGoalContext = DynamicGoalContext()
)

/** Yearly drink log shard (`entries_YYYY.json`) with per-year unbounded deletion tombstones. */
@Serializable
data class YearEntriesShard(
    val schemaVersion: Int = 2,
    val yearKey: String,
    val updatedAtEpochMs: Long = 0L,
    val entries: List<DrinkEntry> = emptyList(),
    val deletedEntryIds: List<String> = emptyList()
)

data class NeerMinderSnapshot(
    val profile: UserProfile,
    val reminderSettings: ReminderSettings,
    val allDrinks: List<DrinkType>,
    val hiddenDrinks: List<DrinkType>,
    val cups: List<CupPreset>,
    val goalBreakdown: GoalBreakdown,
    val dynamicGoalContext: DynamicGoalContext = DynamicGoalContext(),
    val todaySummary: DailyHydrationSummary,
    val todayEntries: List<DrinkEntry>,
    /** Most recent 50 entries (bounded so Swift Export snapshots stay O(1) even with 50,000+ logs). */
    val recentEntries: List<DrinkEntry>,
    val totalEntryCount: Int,
    val overhydrationStatus: OverhydrationStatus,
    val handbook: HandbookSnapshot,
    val canUndo: Boolean
)

/**
 * Central shared state manager exported directly to Swift (iOS / watchOS / Widgets)
 * and consumed directly by Android (Compose / Glance / Wear OS).
 *
 * Uses yearly sharded persistence (`ProfileMetaState` + `YearEntriesShard`) and cached analytics
 * so daily drink logging stays O(active year) even after 10+ years of logs.
 */
class NeerMinderStore private constructor(
    private val legacyPersistence: PersistenceDriver?,
    private val shardedPersistence: ShardedPersistenceDriver?,
    private val clockEpochMsProvider: () -> Long
) {
    constructor(
        persistence: PersistenceDriver = InMemoryPersistenceDriver(),
        clockEpochMsProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() }
    ) : this(legacyPersistence = persistence, shardedPersistence = null, clockEpochMsProvider = clockEpochMsProvider)

    constructor(
        shardedPersistence: ShardedPersistenceDriver,
        clockEpochMsProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() }
    ) : this(legacyPersistence = null, shardedPersistence = shardedPersistence, clockEpochMsProvider = clockEpochMsProvider)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var profileMeta: ProfileMetaState = ProfileMetaState()
    private val entriesById: LinkedHashMap<String, DrinkEntry> = LinkedHashMap()
    private val entryYearById: HashMap<String, String> = HashMap()
    private val entriesByYear: HashMap<String, MutableList<DrinkEntry>> = HashMap()
    private val tombstonesByYear: HashMap<String, MutableSet<String>> = HashMap()
    private val shardUpdatedAtMs: HashMap<String, Long> = HashMap()

    private val undoStack = ArrayDeque<DrinkEntry>()
    private var idCounter: Long = 0L

    private var cachedHandbook: HandbookSnapshot? = null
    private var cachedHandbookKey: String = ""

    private val _snapshot: MutableStateFlow<NeerMinderSnapshot>
    val snapshot: StateFlow<NeerMinderSnapshot>

    init {
        loadInitialState()
        _snapshot = MutableStateFlow(buildSnapshot())
        snapshot = _snapshot.asStateFlow()
    }

    fun currentSnapshot(): NeerMinderSnapshot = _snapshot.value

    companion object {
        fun createWithCallbacks(
            onLoad: () -> String?,
            onSave: (String) -> Unit
        ): NeerMinderStore = NeerMinderStore(
            persistence = CallbackPersistenceDriver(onLoad, onSave)
        )

        fun createSharded(
            onLoadProfileMeta: () -> String?,
            onSaveProfileMeta: (String) -> Unit,
            onListShardKeysCsv: () -> String,
            onLoadShard: (String) -> String?,
            onSaveShard: (String, String) -> Unit,
            onDeleteShard: (String) -> Unit
        ): NeerMinderStore = NeerMinderStore(
            shardedPersistence = CallbackShardedPersistenceDriver(
                onLoadProfileMeta = onLoadProfileMeta,
                onSaveProfileMeta = onSaveProfileMeta,
                onListShardKeys = {
                    onListShardKeysCsv()
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                },
                onLoadShard = onLoadShard,
                onSaveShard = onSaveShard,
                onDeleteShard = onDeleteShard
            )
        )

        fun yearKeyForTimestamp(timestampEpochMs: Long): String =
            HydrationCalculator.hydrationDayKey(
                timestampEpochMs = timestampEpochMs,
                dayResetHour = 0,
                timeZoneId = "UTC"
            ).substring(0, 4)
    }

    fun reloadFromPersistence() {
        loadInitialState()
        invalidateHandbookCache()
        emitSnapshot()
    }

    /** Returns the full canonical JSON snapshot (used for legacy backups/tests). */
    fun exportRawState(): String = json.encodeToString(toLegacyState())

    /**
     * Compact rolling-window export for Apple Watch / Wear OS sync.
     * Keeps `WCSession.updateApplicationContext` payloads under ~10 KB even with 10+ years of history.
     */
    fun exportWatchWindowState(windowDays: Int = 14): String {
        val now = clockEpochMsProvider()
        val cutoffMs = now - windowDays.coerceIn(1, 90).toLong() * 86_400_000L
        val recent = entriesById.values
            .filter { it.timestampEpochMs >= cutoffMs }
            .sortedBy { it.timestampEpochMs }
        val windowed = PersistedStoreState(
            profile = profileMeta.profile,
            reminderSettings = profileMeta.reminderSettings,
            customDrinks = profileMeta.customDrinks,
            cups = profileMeta.cups,
            entries = recent,
            dynamicGoalContext = profileMeta.dynamicGoalContext
        )
        return json.encodeToString(windowed)
    }

    /** Returns sorted active year shard keys (e.g., `["2025", "2026"]`). */
    fun activeYearKeys(): List<String> =
        (entriesByYear.keys + tombstonesByYear.keys).distinct().sorted()

    fun yearShardUpdatedAtMs(yearKey: String): Long = shardUpdatedAtMs[yearKey] ?: 0L

    fun exportProfileMetaState(): ProfileMetaState = profileMeta

    fun exportProfileMetaJson(): String = json.encodeToString(profileMeta)

    fun exportYearShard(yearKey: String, updatedAtEpochMs: Long? = null): YearEntriesShard {
        val entries = entriesByYear[yearKey]?.sortedBy { it.timestampEpochMs } ?: emptyList()
        val deleted = tombstonesByYear[yearKey]?.sorted() ?: emptyList()
        val ts = updatedAtEpochMs ?: (shardUpdatedAtMs[yearKey] ?: clockEpochMsProvider())
        return YearEntriesShard(
            schemaVersion = 2,
            yearKey = yearKey,
            updatedAtEpochMs = ts,
            entries = entries,
            deletedEntryIds = deleted
        )
    }

    fun exportYearShardJson(yearKey: String, updatedAtEpochMs: Long? = null): String =
        json.encodeToString(exportYearShard(yearKey, updatedAtEpochMs))

    /** Applies a remote [ProfileMetaState] if remote is newer than local. */
    fun mergeRemoteProfileMeta(remoteMeta: ProfileMetaState, preferRemote: Boolean): Boolean {
        if (!preferRemote) return false
        profileMeta = remoteMeta.copy(
            cups = remoteMeta.cups.ifEmpty { DefaultCatalog.defaultCups }
        )
        invalidateHandbookCache()
        persistProfileOnly()
        emitSnapshot()
        return true
    }

    /**
     * Merges a single remote [YearEntriesShard] into the local store:
     * - Unions entries by ID while honoring the union of local + remote unbounded deletion tombstones.
     * - Only writes the single merged year shard to disk.
     */
    fun mergeRemoteYearShard(remoteShard: YearEntriesShard): YearEntriesShard {
        val yearKey = remoteShard.yearKey
        val localUpdated = shardUpdatedAtMs[yearKey] ?: 0L
        val remoteIsNewer = remoteShard.updatedAtEpochMs > localUpdated

        val mergedDeleted = tombstonesByYear.getOrPut(yearKey) { LinkedHashSet() }
        mergedDeleted.addAll(remoteShard.deletedEntryIds)

        // Remove any locally existing entries in this year that are now tombstoned
        val existingInYear = entriesByYear.getOrPut(yearKey) { mutableListOf() }
        if (mergedDeleted.isNotEmpty()) {
            val iter = existingInYear.iterator()
            while (iter.hasNext()) {
                val e = iter.next()
                if (mergedDeleted.contains(e.id)) {
                    iter.remove()
                    entriesById.remove(e.id)
                    entryYearById.remove(e.id)
                }
            }
            // Also purge tombstoned IDs if an entry moved years
            for (delId in mergedDeleted) {
                val oldYear = entryYearById[delId]
                if (oldYear != null && oldYear != yearKey) {
                    removeEntryInternal(delId)
                }
            }
        }

        // Union remote entries
        for (remoteEntry in remoteShard.entries) {
            if (mergedDeleted.contains(remoteEntry.id)) continue
            val existing = entriesById[remoteEntry.id]
            if (existing == null || remoteIsNewer) {
                upsertEntryInternal(remoteEntry)
            }
        }

        val finalTs = maxOf(localUpdated, remoteShard.updatedAtEpochMs)
        shardUpdatedAtMs[yearKey] = finalTs
        invalidateHandbookCache()
        persistYears(setOf(yearKey))
        emitSnapshot()
        return exportYearShard(yearKey, finalTs)
    }

    /**
     * Merges a remote serialized PersistedStoreState into the local store (used by WatchConnectivity
     * rolling-window sync and legacy v1 Drive migration):
     * - Unions drink entries by ID without erasing older years outside the Watch window.
     * - Honors tombstones (`remoteDeletedEntryIds`).
     * - Applies remote profile/cups/customDrinks/reminders when `preferRemoteSettings` is true.
     */
    fun mergeRemoteState(
        remoteRawJson: String,
        preferRemoteSettings: Boolean,
        remoteDeletedEntryIds: List<String> = emptyList()
    ): Boolean {
        val remote = runCatching { json.decodeFromString<PersistedStoreState>(remoteRawJson) }.getOrNull()
            ?: return false

        val deletedSet = remoteDeletedEntryIds.toHashSet()
        val dirtyYears = LinkedHashSet<String>()

        // Apply deletions & record tombstones per year
        for (delId in deletedSet) {
            val existingYear = entryYearById[delId]
            if (existingYear != null) {
                removeEntryInternal(delId)
                tombstonesByYear.getOrPut(existingYear) { LinkedHashSet() }.add(delId)
                dirtyYears.add(existingYear)
            }
        }

        // Union remote entries
        for (e in remote.entries) {
            if (deletedSet.contains(e.id)) continue
            val yk = yearKeyForTimestamp(e.timestampEpochMs)
            if (tombstonesByYear[yk]?.contains(e.id) == true) continue
            val existing = entriesById[e.id]
            if (existing == null || preferRemoteSettings) {
                val oldYear = entryYearById[e.id]
                if (oldYear != null && oldYear != yk) dirtyYears.add(oldYear)
                upsertEntryInternal(e)
                dirtyYears.add(yk)
            }
        }

        val now = clockEpochMsProvider()
        for (y in dirtyYears) {
            shardUpdatedAtMs[y] = now
        }

        if (preferRemoteSettings) {
            profileMeta = ProfileMetaState(
                schemaVersion = 2,
                profile = remote.profile,
                reminderSettings = remote.reminderSettings,
                customDrinks = remote.customDrinks,
                cups = remote.cups.ifEmpty { DefaultCatalog.defaultCups },
                dynamicGoalContext = remote.dynamicGoalContext
            )
            persistProfileOnly()
        }
        if (dirtyYears.isNotEmpty()) {
            persistYears(dirtyYears)
        } else if (legacyPersistence != null && preferRemoteSettings) {
            persistLegacyBlob()
        }
        invalidateHandbookCache()
        emitSnapshot()
        return true
    }

    fun lastLoggedEntry(): DrinkEntry? = entriesById.values.maxByOrNull { it.timestampEpochMs }

    fun recentEntries(limit: Int = 50): List<DrinkEntry> {
        val cap = limit.coerceAtLeast(0)
        if (cap == 0 || entriesById.isEmpty()) return emptyList()
        return entriesById.values
            .sortedByDescending { it.timestampEpochMs }
            .take(cap)
    }

    fun entriesByIds(ids: List<String>): List<DrinkEntry> {
        if (ids.isEmpty()) return emptyList()
        return ids.mapNotNull { entriesById[it] }.sortedByDescending { it.timestampEpochMs }
    }

    fun totalEntryCount(): Int = entriesById.size

    fun logDrink(
        volumeMl: Double,
        drinkTypeId: String = "water",
        note: String? = null,
        source: LogSource = LogSource.MANUAL,
        timestampEpochMs: Long? = null,
        externalHealthId: String? = null
    ): DrinkEntry {
        val now = timestampEpochMs ?: clockEpochMsProvider()
        val drink = DefaultCatalog.findDrink(drinkTypeId, profileMeta.customDrinks)
        val entry = HydrationCalculator.createEntry(
            id = nextId(now),
            timestampEpochMs = now,
            volumeMl = volumeMl,
            drinkType = drink,
            note = note,
            source = source,
            externalHealthId = externalHealthId
        )
        val yk = upsertEntryInternal(entry)
        shardUpdatedAtMs[yk] = clockEpochMsProvider()
        undoStack.addLast(entry)
        if (undoStack.size > 20) undoStack.removeFirst()
        invalidateHandbookCache()
        persistYears(setOf(yk))
        emitSnapshot()
        return entry
    }

    fun logCup(cupId: String, overrideDrinkTypeId: String? = null, source: LogSource = LogSource.QUICK_CUP): DrinkEntry? {
        val cup = profileMeta.cups.firstOrNull { it.id == cupId } ?: return null
        return logDrink(
            volumeMl = cup.volumeMl,
            drinkTypeId = overrideDrinkTypeId ?: cup.defaultDrinkTypeId,
            note = cup.name,
            source = source
        )
    }

    fun parseNaturalLanguage(input: String, nowEpochMs: Long? = null): List<ParsedDrinkItem> {
        return NaturalLanguageDrinkParser.parse(
            input = input,
            preferredUnits = profileMeta.profile.unitSystem,
            customDrinks = profileMeta.customDrinks,
            nowEpochMs = nowEpochMs ?: clockEpochMsProvider()
        )
    }

    fun logParsedDrinks(items: List<ParsedDrinkItem>, timestampEpochMs: Long? = null): List<DrinkEntry> {
        if (items.isEmpty()) return emptyList()
        val fallbackNow = timestampEpochMs ?: clockEpochMsProvider()
        val dirtyYears = LinkedHashSet<String>()
        val created = items.mapIndexed { idx, item ->
            val drink = DefaultCatalog.findDrink(item.drinkTypeId, profileMeta.customDrinks)
            val resolvedTs = item.timestampEpochMs ?: (fallbackNow + idx)
            val entry = HydrationCalculator.createEntry(
                id = nextId(resolvedTs + idx),
                timestampEpochMs = resolvedTs,
                volumeMl = item.volumeMl,
                drinkType = drink,
                note = item.rawPhrase,
                source = LogSource.NATURAL_LANGUAGE
            )
            val yk = upsertEntryInternal(entry)
            dirtyYears.add(yk)
            undoStack.addLast(entry)
            if (undoStack.size > 20) undoStack.removeFirst()
            entry
        }
        val ts = clockEpochMsProvider()
        dirtyYears.forEach { shardUpdatedAtMs[it] = ts }
        invalidateHandbookCache()
        persistYears(dirtyYears)
        emitSnapshot()
        return created
    }

    fun undoLastLog(): DrinkEntry? {
        val last = undoStack.removeLastOrNull() ?: return null
        val yk = removeEntryInternal(last.id) ?: return last
        tombstonesByYear.getOrPut(yk) { LinkedHashSet() }.add(last.id)
        shardUpdatedAtMs[yk] = clockEpochMsProvider()
        invalidateHandbookCache()
        persistYears(setOf(yk))
        emitSnapshot()
        return last
    }

    fun deleteEntry(entryId: String): Boolean {
        val yk = removeEntryInternal(entryId) ?: return false
        tombstonesByYear.getOrPut(yk) { LinkedHashSet() }.add(entryId)
        shardUpdatedAtMs[yk] = clockEpochMsProvider()
        invalidateHandbookCache()
        persistYears(setOf(yk))
        emitSnapshot()
        return true
    }

    fun updateEntry(entryId: String, newVolumeMl: Double, newDrinkTypeId: String, newTimestampEpochMs: Long, newNote: String?): Boolean {
        val existing = entriesById[entryId] ?: return false
        val oldYear = entryYearById[entryId]
        val drink = DefaultCatalog.findDrink(newDrinkTypeId, profileMeta.customDrinks)
        val updated = HydrationCalculator.createEntry(
            id = existing.id,
            timestampEpochMs = newTimestampEpochMs,
            volumeMl = newVolumeMl,
            drinkType = drink,
            note = newNote,
            source = existing.source,
            externalHealthId = existing.externalHealthId
        )
        val newYear = upsertEntryInternal(updated)
        val dirty = LinkedHashSet<String>()
        if (oldYear != null && oldYear != newYear) {
            tombstonesByYear.getOrPut(oldYear) { LinkedHashSet() }.add(existing.id)
            dirty.add(oldYear)
        }
        dirty.add(newYear)
        val ts = clockEpochMsProvider()
        dirty.forEach { shardUpdatedAtMs[it] = ts }
        invalidateHandbookCache()
        persistYears(dirty)
        emitSnapshot()
        return true
    }

    fun updateProfile(profile: UserProfile) {
        val oldGoal = HydrationCalculator.calculateGoal(profileMeta.profile, profileMeta.dynamicGoalContext).totalGoalMl
        val newGoal = HydrationCalculator.calculateGoal(profile, profileMeta.dynamicGoalContext).totalGoalMl
        val goalChanged = oldGoal != newGoal || profile.dayResetHour != profileMeta.profile.dayResetHour
        profileMeta = profileMeta.copy(profile = profile)
        if (goalChanged) invalidateHandbookCache()
        persistProfileOnly()
        emitSnapshot()
    }

    fun updateReminderSettings(settings: ReminderSettings) {
        profileMeta = profileMeta.copy(reminderSettings = settings)
        persistProfileOnly()
        emitSnapshot()
    }

    fun updateDynamicGoalContext(context: DynamicGoalContext) {
        profileMeta = profileMeta.copy(dynamicGoalContext = context)
        invalidateHandbookCache()
        persistProfileOnly()
        emitSnapshot()
    }

    fun saveCustomDrink(drink: DrinkType) {
        val custom = drink.copy(isCustom = true)
        val updated = profileMeta.customDrinks.filterNot { it.id == custom.id } + custom
        profileMeta = profileMeta.copy(customDrinks = updated)
        persistProfileOnly()
        emitSnapshot()
    }

    fun deleteCustomDrink(drinkId: String) {
        profileMeta = profileMeta.copy(
            customDrinks = profileMeta.customDrinks.filterNot { it.id == drinkId }
        )
        persistProfileOnly()
        emitSnapshot()
    }

    fun setDrinkArchived(drinkId: String, archived: Boolean) {
        val current = DefaultCatalog.findDrink(drinkId, profileMeta.customDrinks)
        val updatedDrink = current.copy(isArchived = archived)
        val updatedList = profileMeta.customDrinks.filterNot { it.id == drinkId } + updatedDrink
        profileMeta = profileMeta.copy(customDrinks = updatedList)
        persistProfileOnly()
        emitSnapshot()
    }

    fun saveCupPreset(cup: CupPreset) {
        val updated = (profileMeta.cups.filterNot { it.id == cup.id } + cup).sortedBy { it.sortOrder }
        profileMeta = profileMeta.copy(cups = updated)
        persistProfileOnly()
        emitSnapshot()
    }

    fun deleteCupPreset(cupId: String) {
        profileMeta = profileMeta.copy(
            cups = profileMeta.cups.filterNot { it.id == cupId }
        )
        persistProfileOnly()
        emitSnapshot()
    }

    /** Erases all logged drink history while keeping profile, goal, cups, drinks, and reminders intact. */
    fun eraseAllHistory() {
        undoStack.clear()
        val oldYears = activeYearKeys()
        entriesById.clear()
        entryYearById.clear()
        entriesByYear.clear()
        tombstonesByYear.clear()
        shardUpdatedAtMs.clear()
        invalidateHandbookCache()
        val sp = shardedPersistence
        if (sp != null) {
            for (y in oldYears) {
                runCatching { sp.deleteShard(y) }
            }
        } else {
            persistLegacyBlob()
        }
        emitSnapshot()
    }

    /**
     * Merges externally synced entries (e.g. from Apple Health or Android Health Connect)
     * deduplicating by externalHealthId or near-identical timestamp+volume.
     */
    fun mergeExternalHealthEntries(externalEntries: List<DrinkEntry>): Int {
        val existingExternalIds = entriesById.values.mapNotNull { it.externalHealthId }.toHashSet()
        val dirtyYears = LinkedHashSet<String>()
        var added = 0
        for (ext in externalEntries) {
            val idMatch = ext.externalHealthId != null && existingExternalIds.contains(ext.externalHealthId)
            if (idMatch) continue
            val yk = yearKeyForTimestamp(ext.timestampEpochMs)
            val yearList = entriesByYear[yk].orEmpty()
            val fuzzyMatch = yearList.any { local ->
                kotlin.math.abs(local.timestampEpochMs - ext.timestampEpochMs) < 60_000L &&
                    kotlin.math.abs(local.volumeMl - ext.volumeMl) < 5.0
            }
            if (!fuzzyMatch) {
                upsertEntryInternal(ext)
                dirtyYears.add(yk)
                added++
            }
        }
        if (added == 0) return 0
        val ts = clockEpochMsProvider()
        dirtyYears.forEach { shardUpdatedAtMs[it] = ts }
        invalidateHandbookCache()
        persistYears(dirtyYears)
        emitSnapshot()
        return added
    }

    fun buildHistoryReport(
        range: HistoryRange,
        anchorDayKey: String,
        filterDrinkTypeId: String? = null
    ): HistoryReport {
        val goal = HydrationCalculator.calculateGoal(profileMeta.profile, profileMeta.dynamicGoalContext).totalGoalMl
        // Scope to relevant year shards so multi-year history reports stay super fast
        val scopedEntries = entriesForRange(range, anchorDayKey)
        return HistoryAnalyticsEngine.buildReport(
            allEntries = scopedEntries,
            range = range,
            anchorDayKey = anchorDayKey,
            goalMl = goal,
            dayResetHour = profileMeta.profile.dayResetHour,
            weekStartDayOfWeek = profileMeta.profile.weekStartDayOfWeek,
            filterDrinkTypeId = filterDrinkTypeId
        )
    }

    fun planRemindersForToday(currentHour: Int, currentMinute: Int): List<PlannedReminder> {
        val snap = _snapshot.value
        return ReminderPlanner.planForToday(
            settings = snap.reminderSettings,
            summary = snap.todaySummary,
            unitSystem = snap.profile.unitSystem,
            currentHour = currentHour,
            currentMinute = currentMinute,
            displayName = snap.profile.displayName,
            twoDecimals = snap.profile.showTwoDecimals
        )
    }

    fun exportBackupJson(): String {
        val payload = ExportPayload(
            exportedAtEpochMs = clockEpochMsProvider(),
            profile = profileMeta.profile,
            reminderSettings = profileMeta.reminderSettings,
            customDrinks = profileMeta.customDrinks,
            cups = profileMeta.cups,
            entries = entriesById.values.sortedBy { it.timestampEpochMs }
        )
        return DataPortability.exportJson(payload)
    }

    fun exportCsv(): String = DataPortability.exportCsv(entriesById.values.sortedBy { it.timestampEpochMs })

    fun importBackupJson(rawJson: String): Boolean {
        val payload = runCatching { DataPortability.importJson(rawJson) }.getOrNull() ?: return false
        val oldYears = activeYearKeys()
        profileMeta = ProfileMetaState(
            schemaVersion = 2,
            profile = payload.profile,
            reminderSettings = payload.reminderSettings,
            customDrinks = payload.customDrinks,
            cups = payload.cups.ifEmpty { DefaultCatalog.defaultCups },
            dynamicGoalContext = profileMeta.dynamicGoalContext
        )
        entriesById.clear()
        entryYearById.clear()
        entriesByYear.clear()
        tombstonesByYear.clear()
        shardUpdatedAtMs.clear()
        val now = clockEpochMsProvider()
        for (e in payload.entries) {
            val yk = upsertEntryInternal(e)
            shardUpdatedAtMs[yk] = now
        }
        invalidateHandbookCache()
        val sp = shardedPersistence
        if (sp != null) {
            val newYears = activeYearKeys().toSet()
            for (old in oldYears) {
                if (!newYears.contains(old)) runCatching { sp.deleteShard(old) }
            }
            persistAllShards()
        } else {
            persistLegacyBlob()
        }
        emitSnapshot()
        return true
    }

    fun importWaterMinderCsv(csvText: String): Int {
        val parsed = DataPortability.importWaterMinderCsv(
            csvText = csvText,
            defaultUnitSystem = profileMeta.profile.unitSystem,
            customDrinks = profileMeta.customDrinks
        )
        if (parsed.isEmpty()) return 0
        val existingKeys = entriesById.values.mapTo(HashSet()) { "${it.timestampEpochMs}_${it.volumeMl.toInt()}" }
        val dirtyYears = LinkedHashSet<String>()
        var imported = 0
        for (e in parsed) {
            val key = "${e.timestampEpochMs}_${e.volumeMl.toInt()}"
            if (existingKeys.add(key)) {
                val yk = upsertEntryInternal(e)
                dirtyYears.add(yk)
                imported++
            }
        }
        if (imported == 0) return 0
        val ts = clockEpochMsProvider()
        dirtyYears.forEach { shardUpdatedAtMs[it] = ts }
        invalidateHandbookCache()
        persistYears(dirtyYears)
        emitSnapshot()
        return imported
    }

    // MARK: - Internal Indexing & Persistence

    private fun entriesForRange(range: HistoryRange, anchorDayKey: String): List<DrinkEntry> {
        val anchorYear = anchorDayKey.take(4).toIntOrNull() ?: return entriesById.values.toList()
        // Include adjacent year to gracefully handle Dec 31 / Jan 1 week boundaries & timezone offsets
        val candidateYears = listOf(
            (anchorYear - 1).toString(),
            anchorYear.toString(),
            (anchorYear + 1).toString()
        )
        val result = ArrayList<DrinkEntry>()
        for (y in candidateYears) {
            entriesByYear[y]?.let { result.addAll(it) }
        }
        return result
    }

    private fun upsertEntryInternal(entry: DrinkEntry): String {
        val yk = yearKeyForTimestamp(entry.timestampEpochMs)
        val prevYear = entryYearById[entry.id]
        if (prevYear != null) {
            entriesByYear[prevYear]?.removeAll { it.id == entry.id }
        }
        entriesById[entry.id] = entry
        entryYearById[entry.id] = yk
        entriesByYear.getOrPut(yk) { mutableListOf() }.add(entry)
        tombstonesByYear[yk]?.remove(entry.id)
        return yk
    }

    private fun removeEntryInternal(entryId: String): String? {
        val existing = entriesById.remove(entryId) ?: return null
        val yk = entryYearById.remove(entryId) ?: yearKeyForTimestamp(existing.timestampEpochMs)
        entriesByYear[yk]?.removeAll { it.id == entryId }
        return yk
    }

    private fun nextId(now: Long): String {
        var candidate: String
        do {
            idCounter++
            candidate = "nm_${now}_$idCounter"
        } while (entriesById.containsKey(candidate))
        return candidate
    }

    private fun loadInitialState() {
        entriesById.clear()
        entryYearById.clear()
        entriesByYear.clear()
        tombstonesByYear.clear()
        shardUpdatedAtMs.clear()

        val sp = shardedPersistence
        if (sp != null) {
            val rawMeta = sp.loadProfileMeta()
            val shardKeys = sp.listShardKeys()

            if (rawMeta != null || shardKeys.isNotEmpty()) {
                profileMeta = rawMeta
                    ?.let { runCatching { json.decodeFromString<ProfileMetaState>(it) }.getOrNull() }
                    ?: ProfileMetaState()
                for (key in shardKeys) {
                    val rawShard = sp.loadShard(key) ?: continue
                    val shard = runCatching { json.decodeFromString<YearEntriesShard>(rawShard) }.getOrNull() ?: continue
                    shardUpdatedAtMs[shard.yearKey] = shard.updatedAtEpochMs
                    if (shard.deletedEntryIds.isNotEmpty()) {
                        tombstonesByYear.getOrPut(shard.yearKey) { LinkedHashSet() }.addAll(shard.deletedEntryIds)
                    }
                    for (entry in shard.entries) {
                        upsertEntryInternal(entry)
                    }
                }
                return
            }

            profileMeta = ProfileMetaState()
            return
        }

        val raw = legacyPersistence?.loadRawState()
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { json.decodeFromString<PersistedStoreState>(raw) }.getOrNull()
            if (parsed != null) {
                applyLegacyStateInMemory(parsed)
                return
            }
        }
        profileMeta = ProfileMetaState()
    }

    private fun applyLegacyStateInMemory(legacy: PersistedStoreState) {
        profileMeta = ProfileMetaState(
            schemaVersion = 2,
            profile = legacy.profile,
            reminderSettings = legacy.reminderSettings,
            customDrinks = legacy.customDrinks,
            cups = legacy.cups.ifEmpty { DefaultCatalog.defaultCups },
            dynamicGoalContext = legacy.dynamicGoalContext
        )
        val now = clockEpochMsProvider()
        for (entry in legacy.entries.distinctBy { it.id }) {
            val yk = upsertEntryInternal(entry)
            shardUpdatedAtMs[yk] = now
        }
    }

    private fun toLegacyState(): PersistedStoreState = PersistedStoreState(
        profile = profileMeta.profile,
        reminderSettings = profileMeta.reminderSettings,
        customDrinks = profileMeta.customDrinks,
        cups = profileMeta.cups,
        entries = entriesById.values.sortedBy { it.timestampEpochMs },
        dynamicGoalContext = profileMeta.dynamicGoalContext
    )

    private fun persistProfileOnly() {
        val sp = shardedPersistence
        if (sp != null) {
            runCatching { sp.saveProfileMeta(json.encodeToString(profileMeta)) }
        } else {
            persistLegacyBlob()
        }
    }

    private fun persistYears(yearKeys: Set<String>) {
        val sp = shardedPersistence
        if (sp != null) {
            for (yk in yearKeys) {
                val entries = entriesByYear[yk].orEmpty()
                val tombstones = tombstonesByYear[yk].orEmpty()
                if (entries.isEmpty() && tombstones.isEmpty()) {
                    runCatching { sp.deleteShard(yk) }
                } else {
                    val shard = exportYearShard(yk)
                    runCatching { sp.saveShard(yk, json.encodeToString(shard)) }
                }
            }
        } else {
            persistLegacyBlob()
        }
    }

    private fun persistAllShards() {
        if (shardedPersistence == null) {
            persistLegacyBlob()
            return
        }
        persistProfileOnly()
        persistYears(activeYearKeys().toSet())
    }

    private fun persistLegacyBlob() {
        legacyPersistence?.let { driver ->
            runCatching { driver.saveRawState(json.encodeToString(toLegacyState())) }
        }
    }

    private fun invalidateHandbookCache() {
        cachedHandbook = null
        cachedHandbookKey = ""
    }

    private fun emitSnapshot() {
        _snapshot.value = buildSnapshot()
    }

    private fun buildSnapshot(): NeerMinderSnapshot {
        val now = clockEpochMsProvider()
        val profile = profileMeta.profile
        val goalBreakdown = HydrationCalculator.calculateGoal(profile, profileMeta.dynamicGoalContext)
        val todayKey = HydrationCalculator.hydrationDayKey(now, profile.dayResetHour)
        val todayYear = todayKey.substring(0, 4).toIntOrNull()

        // Fast today lookup: only scan current year (and adjacent year around Jan 1 / Dec 31)
        val candidateTodayEntries: List<DrinkEntry> = if (todayYear != null) {
            val list = ArrayList<DrinkEntry>()
            entriesByYear[todayYear.toString()]?.let { list.addAll(it) }
            entriesByYear[(todayYear - 1).toString()]?.let { list.addAll(it) }
            entriesByYear[(todayYear + 1).toString()]?.let { list.addAll(it) }
            list
        } else {
            entriesById.values.toList()
        }

        val todayEntries = candidateTodayEntries
            .filter { HydrationCalculator.hydrationDayKey(it.timestampEpochMs, profile.dayResetHour) == todayKey }
            .sortedByDescending { it.timestampEpochMs }

        val todaySummary = HydrationCalculator.summarizeDay(
            dayKey = todayKey,
            entries = todayEntries,
            goalMl = goalBreakdown.totalGoalMl
        )
        val overhydration = HydrationCalculator.evaluateOverhydration(
            entries = todayEntries,
            nowEpochMs = now,
            dailyGoalMl = goalBreakdown.totalGoalMl,
            profile = profile
        )

        val handbookCacheKey = "${todayKey}_${goalBreakdown.totalGoalMl.toInt()}_${profile.dayResetHour}"
        val handbook = if (cachedHandbook != null && cachedHandbookKey == handbookCacheKey) {
            cachedHandbook!!
        } else {
            val evaluated = HandbookEngine.evaluate(
                entries = entriesById.values.toList(),
                todayDayKey = todayKey,
                goalMl = goalBreakdown.totalGoalMl,
                dayResetHour = profile.dayResetHour
            )
            cachedHandbook = evaluated
            cachedHandbookKey = handbookCacheKey
            evaluated
        }

        val overridesById = profileMeta.customDrinks.associateBy { it.id }
        val mergedDefaults = DefaultCatalog.defaultDrinks.map { overridesById[it.id] ?: it }
        val extraCustoms = profileMeta.customDrinks.filter { c -> DefaultCatalog.defaultDrinks.none { it.id == c.id } }
        val combinedDrinks = (mergedDefaults + extraCustoms).distinctBy { it.id }
        val allDrinks = combinedDrinks.filterNot { it.isArchived }
        val hiddenDrinks = combinedDrinks.filter { it.isArchived }

        val recent = candidateTodayEntries
            .ifEmpty { entriesById.values.toList() }
            .sortedByDescending { it.timestampEpochMs }
            .take(50)

        return NeerMinderSnapshot(
            profile = profile,
            reminderSettings = profileMeta.reminderSettings,
            allDrinks = allDrinks,
            hiddenDrinks = hiddenDrinks,
            cups = profileMeta.cups.distinctBy { it.id }.sortedBy { it.sortOrder },
            goalBreakdown = goalBreakdown,
            dynamicGoalContext = profileMeta.dynamicGoalContext,
            todaySummary = todaySummary,
            todayEntries = todayEntries,
            recentEntries = recent,
            totalEntryCount = entriesById.size,
            overhydrationStatus = overhydration,
            handbook = handbook,
            canUndo = undoStack.isNotEmpty()
        )
    }
}

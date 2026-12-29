package com.neerminder.android.data

import android.content.Context
import com.neerminder.shared.analytics.HistoryRange
import com.neerminder.shared.analytics.HistoryReport
import com.neerminder.shared.model.*
import com.neerminder.shared.nlp.ParsedDrinkItem
import com.neerminder.shared.store.NeerMinderSnapshot
import com.neerminder.shared.store.NeerMinderStore
import com.neerminder.shared.store.ShardedPersistenceDriver
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.Executors

/**
 * Sharded atomic file persistence (`profile_v2.json` + `entries_YYYY.json`) with background serial writes
 * so logging a drink never blocks the UI thread or rewrites past years.
 */
class ShardedFilePersistenceDriver(
    private val baseDir: File
) : ShardedPersistenceDriver {
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "neerminder-sharded-io").apply { isDaemon = true }
    }

    private fun profileFile(): File = File(baseDir, "profile_v2.json")
    private fun shardFile(yearKey: String): File = File(baseDir, "entries_$yearKey.json")

    override fun loadProfileMeta(): String? = readSync(profileFile())

    override fun saveProfileMeta(serialized: String) {
        writeAtomicAsync(profileFile(), serialized)
    }

    override fun listShardKeys(): List<String> {
        return runCatching {
            ioExecutor.submit<List<String>> {
                baseDir.listFiles()
                    ?.mapNotNull { file ->
                        val name = file.name
                        if (name.startsWith("entries_") && name.endsWith(".json")) {
                            val key = name.removePrefix("entries_").removeSuffix(".json")
                            if (key.length == 4 && key.all { it.isDigit() }) key else null
                        } else {
                            null
                        }
                    }
                    ?.sorted()
                    ?: emptyList()
            }.get()
        }.getOrDefault(emptyList())
    }

    override fun loadShard(shardKey: String): String? = readSync(shardFile(shardKey))

    override fun saveShard(shardKey: String, serialized: String) {
        writeAtomicAsync(shardFile(shardKey), serialized)
    }

    override fun deleteShard(shardKey: String) {
        ioExecutor.execute {
            runCatching { shardFile(shardKey).delete() }
        }
    }

    private fun readSync(file: File): String? {
        return runCatching {
            ioExecutor.submit<String?> {
                if (file.exists()) file.readText() else null
            }.get()
        }.getOrNull()
    }

    private fun writeAtomicAsync(target: File, content: String) {
        ioExecutor.execute {
            runCatching {
                baseDir.mkdirs()
                val tmp = File(baseDir, "${target.name}.tmp")
                tmp.writeText(content)
                if (!tmp.renameTo(target)) {
                    target.writeText(content)
                    tmp.delete()
                }
            }
        }
    }
}

object AndroidStoreHolder {
    @Volatile
    private var instance: NeerMinderStore? = null

    fun get(context: Context): NeerMinderStore {
        return instance ?: synchronized(this) {
            instance ?: NeerMinderStore(
                shardedPersistence = ShardedFilePersistenceDriver(
                    baseDir = File(context.applicationContext.filesDir, "neerminder_store_v2")
                )
            ).also { instance = it }
        }
    }
}

class NeerMinderAndroidController(private val context: Context) {
    val store: NeerMinderStore = AndroidStoreHolder.get(context)
    val snapshot: StateFlow<NeerMinderSnapshot> = store.snapshot

    fun logDrink(
        volumeMl: Double,
        drinkTypeId: String = "water",
        note: String? = null,
        source: LogSource = LogSource.MANUAL,
        timestampEpochMs: Long? = null
    ): DrinkEntry = store.logDrink(volumeMl, drinkTypeId, note, source, timestampEpochMs)

    fun logCup(cupId: String, source: LogSource = LogSource.QUICK_CUP): DrinkEntry? =
        store.logCup(cupId, source = source)

    fun parseNaturalLanguage(input: String): List<ParsedDrinkItem> = store.parseNaturalLanguage(input)

    fun logParsedDrinks(items: List<ParsedDrinkItem>): List<DrinkEntry> = store.logParsedDrinks(items)

    fun undoLastLog(): DrinkEntry? = store.undoLastLog()

    fun deleteEntry(id: String): Boolean = store.deleteEntry(id)

    fun updateEntry(
        id: String,
        volumeMl: Double,
        drinkTypeId: String,
        timestampEpochMs: Long,
        note: String?
    ): Boolean = store.updateEntry(id, volumeMl, drinkTypeId, timestampEpochMs, note)

    fun updateProfile(transform: (UserProfile) -> UserProfile) {
        store.updateProfile(transform(store.currentSnapshot().profile))
    }

    fun updateReminderSettings(settings: ReminderSettings) {
        store.updateReminderSettings(settings)
    }

    fun saveCustomDrink(drink: DrinkType) {
        store.saveCustomDrink(drink)
    }

    fun deleteCustomDrink(drinkId: String) {
        store.deleteCustomDrink(drinkId)
    }

    fun setDrinkArchived(drinkId: String, archived: Boolean) {
        store.setDrinkArchived(drinkId, archived)
    }

    fun saveCupPreset(cup: CupPreset) {
        store.saveCupPreset(cup)
    }

    fun deleteCupPreset(cupId: String) {
        store.deleteCupPreset(cupId)
    }

    fun eraseAllHistory() {
        store.eraseAllHistory()
    }

    fun exportCsv(): String = store.exportCsv()

    fun importBackupJson(rawJson: String): Boolean = store.importBackupJson(rawJson)

    fun buildHistoryReport(
        range: HistoryRange,
        anchorDayKey: String,
        filterDrinkTypeId: String? = null
    ): HistoryReport = store.buildHistoryReport(range, anchorDayKey, filterDrinkTypeId)

    fun importWaterMinderCsv(csv: String): Int = store.importWaterMinderCsv(csv)
}

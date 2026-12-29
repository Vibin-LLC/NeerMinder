package com.neerminder.wear

import android.content.Context
import com.neerminder.shared.store.NeerMinderStore
import com.neerminder.shared.store.ShardedPersistenceDriver
import java.io.File
import java.util.concurrent.Executors

private class WearShardedPersistence(
    private val baseDir: File
) : ShardedPersistenceDriver {
    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "neerminder-wear-io").apply { isDaemon = true }
    }

    private fun profileFile(): File = File(baseDir, "profile_v2.json")
    private fun shardFile(yearKey: String): File = File(baseDir, "entries_$yearKey.json")

    override fun loadProfileMeta(): String? = readSync(profileFile())
    override fun saveProfileMeta(serialized: String) = writeAtomicAsync(profileFile(), serialized)

    override fun listShardKeys(): List<String> = runCatching {
        io.submit<List<String>> {
            baseDir.listFiles()
                ?.mapNotNull { f ->
                    val n = f.name
                    if (n.startsWith("entries_") && n.endsWith(".json")) {
                        val key = n.removePrefix("entries_").removeSuffix(".json")
                        if (key.length == 4 && key.all { it.isDigit() }) key else null
                    } else null
                }
                ?.sorted()
                ?: emptyList()
        }.get()
    }.getOrDefault(emptyList())

    override fun loadShard(shardKey: String): String? = readSync(shardFile(shardKey))
    override fun saveShard(shardKey: String, serialized: String) = writeAtomicAsync(shardFile(shardKey), serialized)
    override fun deleteShard(shardKey: String) { io.execute { runCatching { shardFile(shardKey).delete() } } }

    private fun readSync(file: File): String? = runCatching {
        io.submit<String?> { if (file.exists()) file.readText() else null }.get()
    }.getOrNull()

    private fun writeAtomicAsync(target: File, content: String) {
        io.execute {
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

object WearStoreHolder {
    @Volatile
    private var instance: NeerMinderStore? = null

    fun get(context: Context): NeerMinderStore {
        return instance ?: synchronized(this) {
            instance ?: NeerMinderStore(
                shardedPersistence = WearShardedPersistence(
                    baseDir = File(context.applicationContext.filesDir, "neerminder_wear_v2")
                )
            ).also { instance = it }
        }
    }
}

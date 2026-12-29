package com.neerminder.shared.data

import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.*
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

object DataPortability {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportJson(payload: ExportPayload): String = json.encodeToString(payload)

    fun importJson(raw: String): ExportPayload = json.decodeFromString(raw)

    fun exportCsv(entries: List<DrinkEntry>): String {
        val header = "id,timestamp_epoch_ms,drink_type_id,drink_name,volume_ml,effective_hydration_ml,caffeine_mg,alcohol_units,source,note"
        val rows = entries.sortedBy { it.timestampEpochMs }.map { e ->
            val escapedNote = (e.note ?: "").replace("\"", "\"\"")
            val escapedName = e.drinkName.replace("\"", "\"\"")
            listOf(
                e.id,
                e.timestampEpochMs.toString(),
                e.drinkTypeId,
                "\"$escapedName\"",
                formatDouble(e.volumeMl),
                formatDouble(e.effectiveHydrationMl),
                formatDouble(e.caffeineMg),
                formatDouble(e.alcoholUnits),
                e.source.name,
                "\"$escapedNote\""
            ).joinToString(",")
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    /**
     * Imports a WaterMinder CSV export (or generic hydration CSV with columns like Date/Time, Amount, Unit, Type).
     * Lets users migrate their entire historical data into NeerMinder in 1 tap.
     */
    fun importWaterMinderCsv(
        csvText: String,
        defaultUnitSystem: UnitSystem = UnitSystem.US_OZ,
        customDrinks: List<DrinkType> = emptyList(),
        timeZoneId: String? = null
    ): List<DrinkEntry> {
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 2) return emptyList()

        val tz = if (timeZoneId != null) TimeZone.of(timeZoneId) else TimeZone.currentSystemDefault()
        val headerCols = splitCsvLine(lines.first()).map { it.lowercase().trim() }

        val dateIdx = headerCols.indexOfFirst { it.contains("date") || it.contains("time") }.takeIf { it >= 0 } ?: 0
        val amountIdx = headerCols.indexOfFirst { it.contains("amount") || it.contains("volume") || it.contains("value") }.takeIf { it >= 0 } ?: 1
        val unitIdx = headerCols.indexOfFirst { it.contains("unit") }
        val typeIdx = headerCols.indexOfFirst { it.contains("type") || it.contains("drink") || it.contains("beverage") }

        val imported = mutableListOf<DrinkEntry>()
        lines.drop(1).forEachIndexed { idx, line ->
            val cols = splitCsvLine(line)
            if (cols.size <= maxOf(dateIdx, amountIdx)) return@forEachIndexed

            val rawDate = cols[dateIdx].trim()
            val rawAmount = cols[amountIdx].trim().replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: return@forEachIndexed
            if (rawAmount <= 0.0) return@forEachIndexed

            val unitStr = if (unitIdx in cols.indices) cols[unitIdx].lowercase().trim() else ""
            val volumeMl = when {
                unitStr.contains("ml") -> rawAmount
                unitStr.contains("l") && !unitStr.contains("fl") -> rawAmount * 1000.0
                unitStr.contains("oz") -> rawAmount * HydrationCalculator.ML_PER_US_OZ
                else -> HydrationCalculator.fromDisplayVolume(rawAmount, defaultUnitSystem)
            }

            val rawType = if (typeIdx in cols.indices) cols[typeIdx].trim() else "Water"
            val drink = matchImportedDrink(rawType, customDrinks)
            val epochMs = parseFlexibleTimestamp(rawDate, tz) ?: return@forEachIndexed

            imported.add(
                HydrationCalculator.createEntry(
                    id = "import_${epochMs}_$idx",
                    timestampEpochMs = epochMs,
                    volumeMl = volumeMl,
                    drinkType = drink,
                    note = "Imported from CSV",
                    source = LogSource.IMPORT
                )
            )
        }
        return imported
    }

    private fun matchImportedDrink(rawType: String, customDrinks: List<DrinkType>): DrinkType {
        val lower = rawType.lowercase()
        val all = customDrinks + DefaultCatalog.defaultDrinks
        return all.firstOrNull { it.name.lowercase() == lower }
            ?: all.firstOrNull { lower.contains(it.name.lowercase()) || it.name.lowercase().contains(lower) }
            ?: DefaultCatalog.defaultDrinks.first()
    }

    private fun parseFlexibleTimestamp(raw: String, tz: TimeZone): Long? {
        // Epoch millis
        raw.toLongOrNull()?.let { if (it > 1_000_000_000_000L) return it }
        // ISO-8601 instant or local datetime ("2026-12-25T09:30:00" or "2026-12-25 09:30:00")
        val normalized = raw.replace(" ", "T").removeSuffix("Z")
        return runCatching {
            val ldt = LocalDateTime.parse(normalized)
            ldt.toInstant(tz).toEpochMilliseconds()
        }.getOrNull() ?: runCatching {
            // YYYY-MM-DD only
            val ldt = LocalDateTime.parse("${raw.take(10)}T12:00:00")
            ldt.toInstant(tz).toEpochMilliseconds()
        }.getOrNull()
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    out.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(c)
            }
        }
        out.add(sb.toString())
        return out
    }

    private fun formatDouble(v: Double): String {
        val hundredths = kotlin.math.round(v * 100.0).toLong()
        val whole = hundredths / 100
        val frac = abs(hundredths % 100).toString().padStart(2, '0')
        return "$whole.$frac"
    }
}

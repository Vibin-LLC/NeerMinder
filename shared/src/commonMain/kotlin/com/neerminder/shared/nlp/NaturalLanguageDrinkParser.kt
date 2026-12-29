package com.neerminder.shared.nlp

import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DefaultCatalog
import com.neerminder.shared.model.DrinkType
import com.neerminder.shared.model.UnitSystem
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

@Serializable
data class ParsedDrinkItem(
    val drinkTypeId: String,
    val drinkName: String,
    val volumeMl: Double,
    val quantity: Double,
    val rawPhrase: String,
    val confidence: Double,
    val timestampEpochMs: Long? = null,
    val hasExplicitTime: Boolean = false
)

/**
 * 100% on-device natural language drink & time parser shared across iOS, watchOS, Android, and Wear OS.
 *
 * Handles:
 * - Multi-drink sentences with OR without separators:
 *     "2oz water at 3pm 5oz milk 2pm"
 *     "two 12oz coffees and half a liter of sparkling water"
 *     "16oz water rn 12oz iced coffee 30 mins ago"
 *     "10 oz Juice, 10 oz Water"
 * - Natural time expressions:
 *     "rn", "right now", "now", "just now", "atm"
 *     "at 3pm", "2pm", "3:30 pm", "14:30", "at 9 o'clock", "at noon", "midnight"
 *     "20 mins ago", "half an hour ago", "an hour ago", "2 hrs ago"
 *     "this morning", "at lunch", "this afternoon", "at dinner", "yesterday at 4pm"
 */
object NaturalLanguageDrinkParser {

    private data class MatchSpan(val start: Int, val end: Int)

    private data class DrinkMatch(
        val drink: DrinkType,
        val start: Int,
        val end: Int
    )

    private data class ExtractedTime(
        val timestampEpochMs: Long,
        val cleanedText: String,
        val matchedSpans: List<MatchSpan>,
        val isNowAlias: Boolean = false
    )

    private val numberWords: Map<String, Double> = mapOf(
        "a" to 1.0,
        "an" to 1.0,
        "one" to 1.0,
        "single" to 1.0,
        "two" to 2.0,
        "couple" to 2.0,
        "double" to 2.0,
        "three" to 3.0,
        "triple" to 3.0,
        "four" to 4.0,
        "five" to 5.0,
        "six" to 6.0,
        "seven" to 7.0,
        "eight" to 8.0,
        "nine" to 9.0,
        "ten" to 10.0,
        "eleven" to 11.0,
        "twelve" to 12.0,
        "fifteen" to 15.0,
        "twenty" to 20.0,
        "thirty" to 30.0,
        "forty" to 40.0,
        "forty-five" to 45.0,
        "half" to 0.5,
        "quarter" to 0.25
    )

    private val hourWords: Map<String, Int> = mapOf(
        "one" to 1,
        "two" to 2,
        "three" to 3,
        "four" to 4,
        "five" to 5,
        "six" to 6,
        "seven" to 7,
        "eight" to 8,
        "nine" to 9,
        "ten" to 10,
        "eleven" to 11,
        "twelve" to 12
    )

    private val unitToMl: Map<String, Double> = mapOf(
        "ml" to 1.0,
        "milliliter" to 1.0,
        "milliliters" to 1.0,
        "millilitre" to 1.0,
        "millilitres" to 1.0,
        "l" to 1000.0,
        "liter" to 1000.0,
        "liters" to 1000.0,
        "litre" to 1000.0,
        "litres" to 1000.0,
        "oz" to HydrationCalculator.ML_PER_US_OZ,
        "floz" to HydrationCalculator.ML_PER_US_OZ,
        "ounce" to HydrationCalculator.ML_PER_US_OZ,
        "ounces" to HydrationCalculator.ML_PER_US_OZ,
        "cup" to 236.59,
        "cups" to 236.59,
        "glass" to 240.0,
        "glasses" to 240.0,
        "mug" to 355.0,
        "mugs" to 355.0,
        "bottle" to 500.0,
        "bottles" to 500.0,
        "can" to 355.0,
        "cans" to 355.0,
        "pint" to 473.18,
        "pints" to 473.18,
        "quart" to 946.35,
        "quarts" to 946.35,
        "shot" to 44.36,
        "shots" to 44.36,
        "tumbler" to 710.0,
        "tumblers" to 710.0,
        "stanley" to 1183.0,
        "flask" to 1000.0,
        "flasks" to 1000.0,
        "sip" to 60.0,
        "sips" to 60.0,
        "tall" to 355.0,
        "grande" to 473.0,
        "venti" to 591.0,
        "trenta" to 916.0,
        "bowl" to 350.0,
        "bowls" to 350.0
    )

    // Ordered longest / most-specific first so "sparkling water" matches before "water",
    // "iced tea" before "tea", "skim milk" before "milk", etc.
    private val drinkSynonyms: List<Pair<String, String>> = listOf(
        "carbonated water" to "sparkling_water",
        "sparkling water" to "sparkling_water",
        "mineral water" to "sparkling_water",
        "seltzer water" to "sparkling_water",
        "tonic water" to "sparkling_water",
        "seltzer" to "sparkling_water",
        "club soda" to "sparkling_water",
        "la croix" to "sparkling_water",
        "lacroix" to "sparkling_water",
        "topo chico" to "sparkling_water",
        "perrier" to "sparkling_water",
        "san pellegrino" to "sparkling_water",
        "coconut water" to "coconut_water",
        "sports drink" to "electrolyte",
        "electrolyte drink" to "electrolyte",
        "electrolytes" to "electrolyte",
        "electrolyte" to "electrolyte",
        "liquid iv" to "electrolyte",
        "gatorade" to "electrolyte",
        "powerade" to "electrolyte",
        "bodyarmor" to "electrolyte",
        "pedialyte" to "electrolyte",
        "lmnt" to "electrolyte",
        "prime hydration" to "electrolyte",
        "ors" to "electrolyte",
        "energy drink" to "energy_drink",
        "red bull" to "energy_drink",
        "redbull" to "energy_drink",
        "monster" to "energy_drink",
        "celsius" to "energy_drink",
        "alani nu" to "energy_drink",
        "alani" to "energy_drink",
        "ghost energy" to "energy_drink",
        "protein shake" to "protein_shake",
        "whey shake" to "protein_shake",
        "protein" to "protein_shake",
        "hot chocolate" to "hot_chocolate",
        "hot cocoa" to "hot_chocolate",
        "cocoa" to "hot_chocolate",
        "chamomile tea" to "chamomile_tea",
        "chamomile" to "chamomile_tea",
        "peppermint tea" to "herbal_tea",
        "herbal tea" to "herbal_tea",
        "green tea" to "green_tea",
        "matcha latte" to "green_tea",
        "matcha" to "green_tea",
        "bubble tea" to "bubble_tea",
        "boba tea" to "bubble_tea",
        "boba" to "bubble_tea",
        "milk tea" to "bubble_tea",
        "iced tea" to "iced_tea",
        "sweet tea" to "iced_tea",
        "black tea" to "black_tea",
        "chai latte" to "black_tea",
        "chai" to "black_tea",
        "earl grey" to "black_tea",
        "cold brew" to "cold_brew",
        "iced coffee" to "cold_brew",
        "espresso" to "espresso",
        "cappuccino" to "cappuccino",
        "flat white" to "latte",
        "macchiato" to "latte",
        "cortado" to "latte",
        "mocha" to "latte",
        "latte" to "latte",
        "americano" to "coffee",
        "coffees" to "coffee",
        "coffee" to "coffee",
        "orange juice" to "juice",
        "apple juice" to "juice",
        "cranberry juice" to "juice",
        "grape juice" to "juice",
        "pineapple juice" to "juice",
        "mango juice" to "juice",
        "fruit juice" to "juice",
        "oj" to "juice",
        "juice" to "juice",
        "lemonade" to "lemonade",
        "limeade" to "lemonade",
        "kombucha" to "kombucha",
        "milkshake" to "milkshake",
        "smoothies" to "smoothie",
        "smoothie" to "smoothie",
        "goat milk" to "goat_milk",
        "skim milk" to "skim_milk",
        "nonfat milk" to "skim_milk",
        "oat milk" to "oat_milk",
        "almond milk" to "almond_milk",
        "soy milk" to "soy_milk",
        "chocolate milk" to "milk",
        "whole milk" to "milk",
        "2% milk" to "milk",
        "milk" to "milk",
        "diet coke" to "diet_soda",
        "coke zero" to "diet_soda",
        "diet pepsi" to "diet_soda",
        "diet soda" to "diet_soda",
        "zero sugar soda" to "diet_soda",
        "dr pepper" to "soda",
        "mountain dew" to "soda",
        "root beer" to "soda",
        "ginger ale" to "soda",
        "soft drink" to "soda",
        "coca cola" to "soda",
        "coke" to "soda",
        "cola" to "soda",
        "pepsi" to "soda",
        "sprite" to "soda",
        "fanta" to "soda",
        "soda" to "soda",
        "ramen broth" to "soup",
        "bone broth" to "soup",
        "miso soup" to "soup",
        "broth" to "soup",
        "soup" to "soup",
        "old fashioned" to "whiskey",
        "whiskey" to "whiskey",
        "whisky" to "whiskey",
        "bourbon" to "whiskey",
        "scotch" to "whiskey",
        "vodka" to "vodka",
        "margarita" to "margarita",
        "mojito" to "mojito",
        "tequila" to "spirits",
        "gin" to "spirits",
        "rum" to "spirits",
        "cocktail" to "spirits",
        "martini" to "spirits",
        "negroni" to "spirits",
        "spirits" to "spirits",
        "liquor" to "spirits",
        "red wine" to "wine",
        "white wine" to "wine",
        "prosecco" to "wine",
        "champagne" to "wine",
        "cabernet" to "wine",
        "pinot" to "wine",
        "merlot" to "wine",
        "rosé" to "wine",
        "rose" to "wine",
        "wine" to "wine",
        "pilsner" to "beer",
        "lager" to "beer",
        "stout" to "beer",
        "ipa" to "beer",
        "ale" to "beer",
        "beers" to "beer",
        "beer" to "beer",
        "tea" to "tea",
        "ice water" to "water",
        "tap water" to "water",
        "spring water" to "water",
        "waters" to "water",
        "water" to "water",
        "h2o" to "water",
        "neer" to "water"
    )

    private val defaultServingMlByDrinkId: Map<String, Double> = mapOf(
        "water" to 240.0,
        "sparkling_water" to 355.0,
        "electrolyte" to 500.0,
        "coconut_water" to 330.0,
        "energy_drink" to 355.0,
        "protein_shake" to 355.0,
        "milk" to 240.0,
        "skim_milk" to 240.0,
        "goat_milk" to 240.0,
        "oat_milk" to 240.0,
        "almond_milk" to 240.0,
        "soy_milk" to 240.0,
        "hot_chocolate" to 240.0,
        "kombucha" to 355.0,
        "tea" to 240.0,
        "herbal_tea" to 240.0,
        "chamomile_tea" to 240.0,
        "green_tea" to 240.0,
        "black_tea" to 240.0,
        "iced_tea" to 355.0,
        "bubble_tea" to 473.0,
        "coffee" to 240.0,
        "cold_brew" to 355.0,
        "espresso" to 30.0,
        "latte" to 355.0,
        "cappuccino" to 240.0,
        "juice" to 240.0,
        "lemonade" to 355.0,
        "smoothie" to 355.0,
        "milkshake" to 355.0,
        "soda" to 355.0,
        "diet_soda" to 355.0,
        "soup" to 300.0,
        "beer" to 355.0,
        "wine" to 150.0,
        "spirits" to 44.36,
        "whiskey" to 44.36,
        "vodka" to 44.36,
        "margarita" to 200.0,
        "mojito" to 240.0
    )

    private val explicitSplitRegex = Regex(
        """(?:\s+and\s+|\s*,\s*|\s*\+\s*|\s*&\s*|\s*;\s*|\s*\n+\s*|\s+then\s+|\s+also\s+|\s+plus\s+)""",
        RegexOption.IGNORE_CASE
    )

    private val numberUnitAttachedRegex = Regex(
        """(\d+(?:\.\d+)?)\s*(fl\s*oz|oz|ml|l|liters?|litres?|milliliters?|millilitres?|ounces?|cups?|glasses?|mugs?|bottles?|cans?|pints?|quarts?|shots?|tumblers?|flasks?|sips?|bowls?|tall|grande|venti|trenta)\b""",
        RegexOption.IGNORE_CASE
    )

    private val wordVolumePrefixRegex = Regex(
        """\b(?:(?:half|quarter)\s+(?:an?\s+)?(?:liter|litre|cup|glass|bottle|can|pint|quart|mug|tumbler|stanley)|(?:a|an|one|two|three|four|five|six|seven|eight|nine|ten|couple|double|triple|single)\s+(?:(?:\d+(?:\.\d+)?)\s*(?:fl\s*oz|oz|ml|l|ounces?)|(?:cups?|glasses?|mugs?|bottles?|cans?|pints?|quarts?|shots?|tumblers?|flasks?|sips?|bowls?|liters?|litres?|tall|grande|venti|trenta|stanley)))\b""",
        RegexOption.IGNORE_CASE
    )

    private val plainNumberRegex = Regex("""\b(\d+(?:\.\d+)?)\b""")

    // --- Time extraction regexes ---
    private val nowAliasRegex = Regex(
        """\b(?:right\s+now|just\s+now|r\.n\.|rn|at\s+the\s+moment|atm|currently|this\s+second|now)\b""",
        RegexOption.IGNORE_CASE
    )
    private val justVerbRegex = Regex(
        """\bjust\s+(?:had|drank|finished|chugged|sipped|got|drunk)\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeHalfHourRegex = Regex(
        """\b(?:half\s+(?:an?\s+)?hour|a\s+half\s+hour)\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeQuarterHourRegex = Regex(
        """\b(?:a\s+)?quarter\s+(?:of\s+an?\s+)?hour\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeHourHalfRegex = Regex(
        """\b(?:an?\s+)?hour\s+and\s+a\s+half\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeCoupleHoursRegex = Regex(
        """\b(?:a\s+)?couple(?:\s+of)?\s+hours?\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeFewMinsRegex = Regex(
        """\b(?:a\s+)?few\s+(?:minutes?|mins?)\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeHoursMinsAgoRegex = Regex(
        """\b(\d+(?:\.\d+)?|an?|one|two|three|four|five|six|seven|eight|nine|ten|twelve)\s*(?:hours?|hrs?|hr|h)(?:\s*(?:and\s*)?(\d+)\s*(?:minutes?|mins?|min|m))?\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val relativeMinsAgoRegex = Regex(
        """\b(\d+|a|an|one|two|three|four|five|ten|fifteen|twenty|thirty|forty|forty-five)\s*(?:minutes?|mins?|min|m)\s+ago\b""",
        RegexOption.IGNORE_CASE
    )
    private val clockAmPmRegex = Regex(
        """(?:(?:at|around|about|@)\s+)?\b(\d{1,2})(?::([0-5]\d))?\s*(a\.?m\.?|p\.?m\.?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val clock24hRegex = Regex(
        """(?:(?:at|around|about|@)\s+)?\b([01]?\d|2[0-3]):([0-5]\d)\b""",
        RegexOption.IGNORE_CASE
    )
    private val clockOClockRegex = Regex(
        """(?:(?:at|around|about|@)\s+)?\b(\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\s*o'?clock(?:\s+(?:in\s+the\s+(morning|afternoon|evening)|at\s+(night)))?\b""",
        RegexOption.IGNORE_CASE
    )
    private val atBareHourRegex = Regex(
        """\b(?:at|around|@)\s+(\d{1,2})\b(?!\s*(?:fl\s*oz|oz|ml|l|liters?|litres?|ounces?|cups?|glasses?|mugs?|bottles?|cans?|pints?|quarts?|shots?|mins?|minutes?|hours?|hrs?|h|m|%))""",
        RegexOption.IGNORE_CASE
    )
    private val namedTimeRegex = Regex(
        """(?:(?:at|around|for|during|this|last)\s+)?\b(noon|midnight|breakfast|lunchtime|lunch|dinnertime|dinner|morning|afternoon|evening|tonight|night)\b""",
        RegexOption.IGNORE_CASE
    )
    private val dayModifierRegex = Regex("""\b(yesterday|today)\b""", RegexOption.IGNORE_CASE)

    /**
     * Parses natural language text into 0..N drink items with resolved volumes and local timestamps.
     */
    fun parse(
        input: String,
        preferredUnits: UnitSystem = UnitSystem.US_OZ,
        customDrinks: List<DrinkType> = emptyList(),
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        timeZoneId: String? = null
    ): List<ParsedDrinkItem> {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return emptyList()

        val tz = if (timeZoneId != null) TimeZone.of(timeZoneId) else TimeZone.currentSystemDefault()

        // Step 1: Split on explicit connectors (",", "and", "+", "&", ";", newlines, "then", "also")
        val primarySegments = cleaned.split(explicitSplitRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Step 2: Sub-split any space-delimited multi-drink segment (e.g. "2oz water at 3pm 5oz milk 2pm")
        val clauses = primarySegments.flatMap { segment ->
            splitUnseparatedDrinks(segment, customDrinks)
        }

        // Step 3: Parse each clause (with optional shared leading time propagation, e.g. "at 3pm I had 8oz water and 6oz juice")
        val parsed = clauses.mapNotNull { clause ->
            parseClause(clause, preferredUnits, customDrinks, nowEpochMs, tz)
        }

        if (parsed.size >= 2) {
            // Check if the VERY first clause had a leading time prefix ("at 3pm 8oz water and 6oz juice")
            // and subsequent clauses had no explicit time at all
            val firstClauseLower = clauses.firstOrNull()?.lowercase().orEmpty()
            val firstStartedWithTime = startsWithTimeExpression(firstClauseLower)
            if (firstStartedWithTime && parsed.first().hasExplicitTime && parsed.drop(1).all { !it.hasExplicitTime }) {
                val sharedTs = parsed.first().timestampEpochMs
                return parsed.mapIndexed { idx, item ->
                    if (idx == 0) item else item.copy(timestampEpochMs = sharedTs, hasExplicitTime = true)
                }
            }
        }

        return parsed
    }

    private fun splitUnseparatedDrinks(segment: String, customDrinks: List<DrinkType>): List<String> {
        val lower = normalizeUnitsForMatching(segment.lowercase())
        val timeSpans = findAllTimeSpans(lower)
        val drinkMatches = findAllDrinkMatches(lower, customDrinks, timeSpans)
        if (drinkMatches.size <= 1) return listOf(segment)

        val volumeSpans = findAllVolumeSpans(lower, timeSpans)

        // Map normalized indices back safely: note normalizeUnitsForMatching only changes "fl. oz"/"fl oz",
        // so we split on `lower` (which preserves exact words/numbers/times) and trim cleanly.
        val splitIndices = mutableListOf(0)

        for (i in 0 until drinkMatches.size - 1) {
            val prevDrink = drinkMatches[i]
            val nextDrink = drinkMatches[i + 1]
            val gapStart = prevDrink.end
            val gapEnd = nextDrink.start
            if (gapStart >= gapEnd) {
                splitIndices.add(gapEnd)
                continue
            }

            val prevChunkStart = splitIndices.last()
            val prevHasVolumeBefore = volumeSpans.any { it.start >= prevChunkStart && it.end <= prevDrink.start }
            val prevHasTimeBefore = timeSpans.any { it.start >= prevChunkStart && it.end <= prevDrink.start }

            val gapVolumes = volumeSpans.filter { it.start >= gapStart && it.end <= gapEnd }
            val gapTimes = timeSpans.filter { it.start >= gapStart && it.end <= gapEnd }

            val cutPoint = when {
                // Case 1: Gap has both a time and a volume (e.g. "2oz water [at 3pm 5oz] milk 2pm")
                gapTimes.isNotEmpty() && gapVolumes.isNotEmpty() -> {
                    val firstTime = gapTimes.first()
                    val firstVol = gapVolumes.first()
                    if (firstTime.start < firstVol.start) {
                        // Time belongs to prevDrink, volume belongs to nextDrink -> split right before volume
                        firstVol.start
                    } else if (!prevHasVolumeBefore) {
                        // "water [5oz at 3pm] milk" -> both belong to prevDrink, unless there's a second volume
                        if (gapVolumes.size >= 2) gapVolumes[1].start else gapEnd
                    } else {
                        // Volume before time in gap when prevDrink already had a volume -> both belong to nextDrink
                        firstVol.start
                    }
                }
                // Case 2: Gap has volume(s) only (e.g. "2oz water [5oz] milk" OR "water [2oz] milk 5oz")
                gapVolumes.isNotEmpty() -> {
                    if (prevHasVolumeBefore) {
                        // prevDrink already got its volume -> gap volume belongs to nextDrink
                        gapVolumes.first().start
                    } else if (gapVolumes.size >= 2) {
                        // First volume belongs to prevDrink, second belongs to nextDrink
                        gapVolumes[1].start
                    } else {
                        // prevDrink had no volume -> check if there is text right after volume or if this volume belongs to prevDrink
                        // e.g. "water 2oz milk 5oz" -> "2oz" belongs to water -> split right after "2oz"
                        gapVolumes.first().end
                    }
                }
                // Case 3: Gap has time(s) only (e.g. "water [at 3pm] milk at 2pm" OR "at 3pm water [at 2pm] milk")
                gapTimes.isNotEmpty() -> {
                    if (prevHasTimeBefore) {
                        // prevDrink already had a leading time -> gap time belongs to nextDrink
                        gapTimes.first().start
                    } else if (gapTimes.size >= 2) {
                        gapTimes[1].start
                    } else {
                        // Trailing time belongs to prevDrink -> split right after it
                        gapTimes.first().end
                    }
                }
                // Case 4: Gap has bare number or leading count word before nextDrink
                else -> {
                    val gapText = lower.substring(gapStart, gapEnd)
                    val bareNumInGap = plainNumberRegex.find(gapText)
                    if (bareNumInGap != null) {
                        if (prevHasVolumeBefore) gapStart + bareNumInGap.range.first else gapStart + bareNumInGap.range.last + 1
                    } else {
                        // Check if gap ends with a count word ("a", "an", "two", "double", "half") belonging to nextDrink
                        val leadingCountWord = Regex("""\b(a|an|one|two|three|four|five|six|double|triple|half|quarter)\s*$""")
                            .find(gapText)
                        if (leadingCountWord != null) gapStart + leadingCountWord.range.first else gapEnd
                    }
                }
            }

            if (cutPoint > splitIndices.last() && cutPoint < lower.length) {
                splitIndices.add(cutPoint)
            }
        }
        splitIndices.add(lower.length)

        return splitIndices.zipWithNext { a, b ->
            lower.substring(a, b).trim()
        }.filter { it.isNotEmpty() }
    }

    private fun parseClause(
        clause: String,
        preferredUnits: UnitSystem,
        customDrinks: List<DrinkType>,
        nowEpochMs: Long,
        tz: TimeZone
    ): ParsedDrinkItem? {
        val lower = normalizeUnitsForMatching(clause.lowercase())

        // 1. Extract & strip time expression BEFORE volume parsing so "at 3pm" or "20 mins ago"
        //    never confuses numbers with drink quantities/volumes!
        val extractedTime = extractTime(lower, nowEpochMs, tz)
        val textWithoutTime = extractedTime?.cleanedText ?: lower

        val drinkType = matchDrinkType(textWithoutTime, customDrinks)
        val hasVolumeSignal = numberUnitAttachedRegex.containsMatchIn(textWithoutTime) ||
            plainNumberRegex.containsMatchIn(textWithoutTime) ||
            unitToMl.keys.any { Regex("""\b$it\b""").containsMatchIn(textWithoutTime) }

        if (drinkType == null && !hasVolumeSignal) return null

        val resolvedDrink = drinkType ?: DefaultCatalog.defaultDrinks.first()
        val (quantity, volumePerUnitMl, confidenceBoost) = extractQuantityAndVolume(
            textWithoutTime,
            resolvedDrink,
            preferredUnits
        )
        val totalVolumeMl = (quantity * volumePerUnitMl).coerceIn(10.0, 5000.0)

        val confidence = buildConfidence(drinkType != null, confidenceBoost)
        return ParsedDrinkItem(
            drinkTypeId = resolvedDrink.id,
            drinkName = resolvedDrink.name,
            volumeMl = totalVolumeMl,
            quantity = quantity,
            rawPhrase = clause.trim(),
            confidence = confidence,
            timestampEpochMs = extractedTime?.timestampEpochMs ?: nowEpochMs,
            hasExplicitTime = extractedTime != null
        )
    }

    private fun normalizeUnitsForMatching(lower: String): String {
        return lower
            .replace("fl. oz", "floz")
            .replace("fl oz", "floz")
            .replace("fluid ounces", "ounces")
            .replace("fluid ounce", "ounce")
    }

    private fun findAllTimeSpans(lower: String): List<MatchSpan> {
        val regexes = listOf(
            relativeHalfHourRegex,
            relativeQuarterHourRegex,
            relativeHourHalfRegex,
            relativeCoupleHoursRegex,
            relativeFewMinsRegex,
            relativeHoursMinsAgoRegex,
            relativeMinsAgoRegex,
            clockAmPmRegex,
            clock24hRegex,
            clockOClockRegex,
            atBareHourRegex,
            nowAliasRegex,
            justVerbRegex,
            dayModifierRegex,
            namedTimeRegex
        )
        val spans = mutableListOf<MatchSpan>()
        for (rx in regexes) {
            for (m in rx.findAll(lower)) {
                val candidate = MatchSpan(m.range.first, m.range.last + 1)
                if (spans.none { overlaps(it, candidate) }) {
                    spans.add(candidate)
                }
            }
        }
        return spans.sortedBy { it.start }
    }

    private fun findAllDrinkMatches(
        lower: String,
        customDrinks: List<DrinkType>,
        timeSpans: List<MatchSpan>
    ): List<DrinkMatch> {
        val matches = mutableListOf<DrinkMatch>()

        // Custom drinks first (longest name first)
        val sortedCustom = customDrinks
            .filter { !it.isArchived }
            .sortedByDescending { it.name.length }

        for (custom in sortedCustom) {
            val rx = Regex("""\b${Regex.escape(custom.name.lowercase())}\b""")
            for (m in rx.findAll(lower)) {
                val span = MatchSpan(m.range.first, m.range.last + 1)
                if (timeSpans.none { overlaps(it, span) } &&
                    matches.none { overlaps(MatchSpan(it.start, it.end), span) }
                ) {
                    matches.add(DrinkMatch(custom, span.start, span.end))
                }
            }
        }

        // Built-in synonyms (already ordered longest / most-specific first)
        for ((keyword, drinkId) in drinkSynonyms) {
            val rx = Regex("""\b${Regex.escape(keyword)}\b""")
            for (m in rx.findAll(lower)) {
                val span = MatchSpan(m.range.first, m.range.last + 1)
                if (timeSpans.none { overlaps(it, span) } &&
                    matches.none { overlaps(MatchSpan(it.start, it.end), span) }
                ) {
                    val drink = DefaultCatalog.findDrink(drinkId, customDrinks)
                    matches.add(DrinkMatch(drink, span.start, span.end))
                }
            }
        }

        return matches.sortedBy { it.start }
    }

    private fun findAllVolumeSpans(lower: String, timeSpans: List<MatchSpan>): List<MatchSpan> {
        val spans = mutableListOf<MatchSpan>()

        for (m in wordVolumePrefixRegex.findAll(lower)) {
            val span = MatchSpan(m.range.first, m.range.last + 1)
            if (timeSpans.none { overlaps(it, span) } && spans.none { overlaps(it, span) }) {
                spans.add(span)
            }
        }

        for (m in numberUnitAttachedRegex.findAll(lower)) {
            val span = MatchSpan(m.range.first, m.range.last + 1)
            if (timeSpans.none { overlaps(it, span) } && spans.none { overlaps(it, span) }) {
                spans.add(span)
            }
        }

        return spans.sortedBy { it.start }
    }

    private fun startsWithTimeExpression(lower: String): Boolean {
        val trimmed = lower.trimStart()
        val spans = findAllTimeSpans(trimmed)
        val first = spans.firstOrNull() ?: return false
        return first.start <= 3
    }

    private fun extractTime(lower: String, nowEpochMs: Long, tz: TimeZone): ExtractedTime? {
        val nowLocal = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(tz)
        val consumedSpans = mutableListOf<MatchSpan>()

        // Check day modifier ("yesterday" / "today")
        var dayOffsetDays = 0
        var hasDayModifier = false
        dayModifierRegex.find(lower)?.let { m ->
            hasDayModifier = true
            if (m.groupValues[1].equals("yesterday", ignoreCase = true)) {
                dayOffsetDays = -1
            }
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
        }

        // 1. Immediate "now" / "rn" / "right now" / "just now" / "atm"
        nowAliasRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(
                timestampEpochMs = nowEpochMs,
                cleanedText = stripSpans(lower, consumedSpans),
                matchedSpans = consumedSpans,
                isNowAlias = true
            )
        }

        // 2. Relative past durations ("half an hour ago", "30 mins ago", "an hour ago", "2 hrs ago")
        relativeHalfHourRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - 30L * 60_000L, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeQuarterHourRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - 15L * 60_000L, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeHourHalfRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - 90L * 60_000L, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeCoupleHoursRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - 120L * 60_000L, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeFewMinsRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - 5L * 60_000L, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeHoursMinsAgoRegex.find(lower)?.let { m ->
            val hours = parseCountToken(m.groupValues[1]) ?: 1.0
            val mins = m.groupValues[2].toDoubleOrNull() ?: 0.0
            val offsetMs = ((hours * 60.0 + mins) * 60_000.0).toLong()
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - offsetMs, stripSpans(lower, consumedSpans), consumedSpans)
        }
        relativeMinsAgoRegex.find(lower)?.let { m ->
            val mins = parseCountToken(m.groupValues[1]) ?: 1.0
            val offsetMs = (mins * 60_000.0).toLong()
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(nowEpochMs - offsetMs, stripSpans(lower, consumedSpans), consumedSpans)
        }

        // 3. Explicit 12-hour clock time ("3pm", "at 3:30 pm", "2pm", "11:15am")
        clockAmPmRegex.find(lower)?.let { m ->
            val rawHour = m.groupValues[1].toIntOrNull()
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            val meridiem = m.groupValues[3].replace(".", "").lowercase()
            if (rawHour != null && rawHour in 1..12 && minute in 0..59) {
                val hour24 = when {
                    meridiem == "am" && rawHour == 12 -> 0
                    meridiem == "pm" && rawHour < 12 -> rawHour + 12
                    else -> rawHour
                }
                consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
                val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, hour24, minute, tz)
                return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
            }
        }

        // 4. Explicit colon time ("14:30", "at 9:15", "at 3:30")
        clock24hRegex.find(lower)?.let { m ->
            val rawHour = m.groupValues[1].toIntOrNull()
            val minute = m.groupValues[2].toIntOrNull()
            if (rawHour != null && minute != null && rawHour in 0..23 && minute in 0..59) {
                val resolvedHour = if (rawHour in 1..12 && !m.groupValues[1].startsWith("0")) {
                    inferAmPmHour(rawHour, nowLocal.hour)
                } else {
                    rawHour
                }
                consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
                val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, resolvedHour, minute, tz)
                return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
            }
        }

        // 5. "o'clock" ("at 3 o'clock", "nine o'clock in the morning")
        clockOClockRegex.find(lower)?.let { m ->
            val hourToken = m.groupValues[1].lowercase()
            val rawHour = hourToken.toIntOrNull() ?: hourWords[hourToken]
            if (rawHour != null && rawHour in 1..12) {
                val period = m.groupValues[2].lowercase().ifEmpty { m.groupValues[3].lowercase() }
                val hour24 = when (period) {
                    "morning" -> if (rawHour == 12) 0 else rawHour
                    "afternoon", "evening", "night" -> if (rawHour < 12) rawHour + 12 else rawHour
                    else -> inferAmPmHour(rawHour, nowLocal.hour)
                }
                consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
                val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, hour24, 0, tz)
                return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
            }
        }

        // 6. Bare "at <hour>" ("at 3", "around 2", "@ 11")
        atBareHourRegex.find(lower)?.let { m ->
            val rawHour = m.groupValues[1].toIntOrNull()
            if (rawHour != null && rawHour in 1..23) {
                val hour24 = if (rawHour <= 12) inferAmPmHour(rawHour, nowLocal.hour) else rawHour
                consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
                val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, hour24, 0, tz)
                return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
            }
        }

        // 7. Named times of day ("noon", "midnight", "this morning", "at lunch", "at dinner", "this afternoon")
        namedTimeRegex.find(lower)?.let { m ->
            val keyword = m.groupValues[1].lowercase()
            val (hour, minute) = when (keyword) {
                "noon" -> 12 to 0
                "midnight" -> 0 to 0
                "breakfast", "morning" -> 8 to 30
                "lunch", "lunchtime" -> 12 to 30
                "afternoon" -> 15 to 0
                "dinner", "dinnertime" -> 18 to 30
                "evening" -> 19 to 0
                "tonight", "night" -> 20 to 30
                else -> nowLocal.hour to nowLocal.minute
            }
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, hour, minute, tz)
            return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
        }

        // 8. "just had / just drank / just finished" -> means right now!
        justVerbRegex.find(lower)?.let { m ->
            consumedSpans.add(MatchSpan(m.range.first, m.range.last + 1))
            return ExtractedTime(
                timestampEpochMs = nowEpochMs,
                cleanedText = stripSpans(lower, consumedSpans),
                matchedSpans = consumedSpans,
                isNowAlias = true
            )
        }

        // 9. Standalone "yesterday" / "today"
        if (hasDayModifier) {
            val ts = resolveLocalClockEpochMs(nowLocal, dayOffsetDays, nowLocal.hour, nowLocal.minute, tz)
            return ExtractedTime(ts, stripSpans(lower, consumedSpans), consumedSpans)
        }

        return null
    }

    private fun inferAmPmHour(hour12: Int, currentHour24: Int): Int {
        if (hour12 == 12) return 12
        // 1..6 without AM/PM almost always means afternoon (1 PM - 6 PM) rather than 1 AM - 6 AM
        if (hour12 in 1..6) return hour12 + 12
        // 7..11: morning unless we're already in the evening past (hour12 + 12)
        return if (currentHour24 >= hour12 + 12) hour12 + 12 else hour12
    }

    private fun resolveLocalClockEpochMs(
        nowLocal: LocalDateTime,
        dayOffsetDays: Int,
        hour: Int,
        minute: Int,
        tz: TimeZone
    ): Long {
        val baseDate = if (dayOffsetDays < 0) {
            nowLocal.date.minus(-dayOffsetDays, DateTimeUnit.DAY)
        } else {
            nowLocal.date
        }
        val target = LocalDateTime(
            year = baseDate.year,
            month = baseDate.month,
            day = baseDate.day,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            second = 0,
            nanosecond = 0
        )
        return target.toInstant(tz).toEpochMilliseconds()
    }

    private fun parseCountToken(token: String): Double? {
        val lower = token.lowercase()
        return lower.toDoubleOrNull() ?: numberWords[lower]
    }

    private fun stripSpans(text: String, spans: List<MatchSpan>): String {
        if (spans.isEmpty()) return text
        val sorted = spans.sortedBy { it.start }
        val sb = StringBuilder()
        var cursor = 0
        for (span in sorted) {
            val s = span.start.coerceAtLeast(cursor)
            val e = span.end.coerceAtLeast(s)
            if (s > cursor) {
                sb.append(text.substring(cursor, s))
            }
            sb.append(' ')
            cursor = e
        }
        if (cursor < text.length) {
            sb.append(text.substring(cursor))
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }

    private fun overlaps(a: MatchSpan, b: MatchSpan): Boolean {
        return a.start < b.end && b.start < a.end
    }

    private fun matchDrinkType(lower: String, customDrinks: List<DrinkType>): DrinkType? {
        // Check custom drinks first (longest name first to avoid partial match collisions)
        val customMatch = customDrinks
            .filter { !it.isArchived }
            .sortedByDescending { it.name.length }
            .firstOrNull { Regex("""\b${Regex.escape(it.name.lowercase())}\b""").containsMatchIn(lower) }
        if (customMatch != null) return customMatch

        for ((keyword, drinkId) in drinkSynonyms) {
            val pattern = Regex("""\b${Regex.escape(keyword)}\b""")
            if (pattern.containsMatchIn(lower)) {
                return DefaultCatalog.findDrink(drinkId, customDrinks)
            }
        }
        return null
    }

    private fun extractQuantityAndVolume(
        lower: String,
        drink: DrinkType,
        preferredUnits: UnitSystem
    ): Triple<Double, Double, Double> {
        val tokens = lower.split(Regex("""[\s\-]+""")).filter { it.isNotEmpty() }

        // Pattern 1: "two 12oz coffees" -> leading multiplier + explicit attached volume
        val attachedMatch = numberUnitAttachedRegex.find(lower)
        if (attachedMatch != null) {
            val numericAmount = attachedMatch.groupValues[1].toDoubleOrNull() ?: 1.0
            val unitKey = attachedMatch.groupValues[2].replace(" ", "").lowercase()
            val unitMl = resolveUnitMl(unitKey, drink)

            // Look for a separate leading count word/number before the attached match
            val prefix = lower.substring(0, attachedMatch.range.first).trim()
            val prefixTokens = prefix.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            val leadingCount = extractLeadingCount(prefixTokens)

            return if (leadingCount != null && leadingCount != 1.0 && !isContainerUnit(unitKey)) {
                Triple(leadingCount, numericAmount * unitMl, 0.95)
            } else if (isContainerUnit(unitKey)) {
                Triple(numericAmount, unitMl, 0.92)
            } else {
                Triple(1.0, numericAmount * unitMl, 0.96)
            }
        }

        // Pattern 2: word number + unit ("half a liter", "a pint of beer", "two mugs of coffee", "three glasses")
        var quantity = 1.0
        var matchedUnitMl: Double? = null
        var sawHalf = false

        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok == "half") {
                sawHalf = true
                quantity = 0.5
                continue
            }
            val numWord = numberWords[tok]
            if (numWord != null && !sawHalf && !(tok == "a" || tok == "an")) {
                quantity = numWord
            }
            val unitMl = unitToMl[tok]
            if (unitMl != null && matchedUnitMl == null) {
                matchedUnitMl = resolveUnitMl(tok, drink)
            }
        }

        if (matchedUnitMl != null) {
            return Triple(quantity, matchedUnitMl, 0.88)
        }

        // Pattern 3: bare number + drink ("water 500", "16 water", "2 coffees")
        val bareNum = plainNumberRegex.find(lower)?.groupValues?.get(1)?.toDoubleOrNull()
        if (bareNum != null) {
            val treatAsVolume = when (preferredUnits) {
                UnitSystem.METRIC_ML -> bareNum >= 30.0
                UnitSystem.METRIC_L, UnitSystem.US_PT -> bareNum < 5.0 && bareNum % 1.0 != 0.0
                UnitSystem.US_OZ, UnitSystem.UK_OZ -> bareNum >= 5.0
            }
            return if (treatAsVolume) {
                val volMl = HydrationCalculator.fromDisplayVolume(bareNum, preferredUnits)
                Triple(1.0, volMl, 0.80)
            } else {
                val serving = defaultServingMlByDrinkId[drink.id] ?: 240.0
                Triple(bareNum, serving, 0.82)
            }
        }

        // Pattern 4: just a drink (with optional word count like "double espresso" or "coffee")
        val defaultServing = defaultServingMlByDrinkId[drink.id] ?: 240.0
        return Triple(quantity, defaultServing, 0.72)
    }

    private fun extractLeadingCount(prefixTokens: List<String>): Double? {
        val last = prefixTokens.lastOrNull() ?: return null
        return last.toDoubleOrNull() ?: numberWords[last]
    }

    private fun isContainerUnit(unitKey: String): Boolean {
        return unitKey in setOf(
            "cup", "cups", "glass", "glasses", "mug", "mugs",
            "bottle", "bottles", "can", "cans", "pint", "pints",
            "shot", "shots", "tumbler", "tumblers", "flask", "flasks",
            "sip", "sips", "bowl", "bowls", "tall", "grande", "venti", "trenta", "stanley"
        )
    }

    private fun resolveUnitMl(unitKey: String, drink: DrinkType): Double {
        if ((unitKey == "glass" || unitKey == "glasses") && drink.id == "wine") {
            return 150.0
        }
        if ((unitKey == "shot" || unitKey == "shots") && drink.id == "espresso") {
            return 30.0
        }
        return unitToMl[unitKey] ?: 240.0
    }

    private fun buildConfidence(matchedDrink: Boolean, base: Double): Double {
        return (if (matchedDrink) base else base * 0.85).coerceIn(0.4, 0.99)
    }
}

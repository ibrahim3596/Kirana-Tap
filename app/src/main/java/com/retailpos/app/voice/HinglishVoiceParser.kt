package com.retailpos.app.voice

import java.util.Locale

enum class SlotPrecedence {
    QUANTITY_UNIT,
    PACK_MRP,
    SPEND_LOOSE,
}

enum class CheckType {
    PRICE,
    STOCK,
}

enum class CartAdjustType {
    REMOVE,
    DECREMENT,
    INCREMENT,
}

data class ParsedVoiceItem(
    val query: String,
    val quantity: Double = 1.0,
    val unit: String = "pc",
    val targetMrpInr: Double? = null,
    val spendAmountInr: Double? = null,
    val unitCostInr: Double? = null,
    val precedence: SlotPrecedence = SlotPrecedence.QUANTITY_UNIT,
)

data class CartAdjustAction(
    val query: String,
    val type: CartAdjustType,
    val quantity: Double? = null,
    val unit: String? = null,
)

/**
 * Multi-intent voice routing sealed interface.
 * Voice safety invariant: NEVER auto-calls checkout or payment commit.
 */
sealed interface VoiceIntent {
    data class UdhaarCredit(val customerHint: String, val amountInr: Double) : VoiceIntent
    data class UdhaarDebit(val customerHint: String, val amountInr: Double) : VoiceIntent
    data class StockIn(val items: List<ParsedVoiceItem>) : VoiceIntent
    data class PriceStockCheck(val query: String, val checkType: CheckType) : VoiceIntent
    data class CartAdjust(val actions: List<CartAdjustAction>) : VoiceIntent
    data class AddToBill(val items: List<ParsedVoiceItem>) : VoiceIntent
}

/**
 * Pure-Kotlin 3-pass Hinglish & regional kirana voice parser.
 *
 * Pass 1: Protected brand trie masking (numeric/conjunction brands like `5 Star`, `7 Up`, `20-20`, `Head and Shoulders`).
 * Pass 2: Cross-language conjunction splitting (`aur`, `tatha`, `mariyu`, `matrum`, `mattu`, etc.).
 * Pass 3: Slot-state boundary splitting with trailing pack-count binding (`5 wala parle g 4 packet`).
 */
object HinglishVoiceParser {

    // Sorted longest-first so more specific phrases match before substrings.
    private val PROTECTED_BRANDS: List<String> = listOf(
        "head and shoulders",
        "head & shoulders",
        "fair and lovely",
        "glow and lovely",
        "hide and seek",
        "aashirvaad atta",
        "tiger crunch",
        "fifty fifty",
        "clinic plus",
        "fortune tel",
        "marie gold",
        "krack jack",
        "dairy milk",
        "surf excel",
        "tata salt",
        "five star",
        "good day",
        "seven up",
        "parle g",
        "3 roses",
        "5 star",
        "20-20",
        "20 20",
        "50-50",
        "7 up",
    ).sortedByDescending { it.length }

    private val CONJUNCTION_REGEX = Regex(
        "\\b(?:uske\\s+baad|aur|tatha|evam|phir|ani|aani|mariyu|inka|tarvata|matrum|appuram|mattu|matte|hagu)\\b|[,;]",
        RegexOption.IGNORE_CASE,
    )

    private val NUMBER_WORDS: Map<String, Double> = mapOf(
        // English
        "zero" to 0.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0,
        "five" to 5.0, "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0,
        "ten" to 10.0, "eleven" to 11.0, "twelve" to 12.0, "thirteen" to 13.0,
        "fourteen" to 14.0, "fifteen" to 15.0, "sixteen" to 16.0, "seventeen" to 17.0,
        "eighteen" to 18.0, "nineteen" to 19.0, "twenty" to 20.0, "thirty" to 30.0,
        "forty" to 40.0, "fifty" to 50.0, "sixty" to 60.0, "seventy" to 70.0,
        "eighty" to 80.0, "ninety" to 90.0, "hundred" to 100.0, "thousand" to 1000.0,
        // Hindi / Hinglish 1-100 + irregulars
        "ek" to 1.0, "do" to 2.0, "teen" to 3.0, "tin" to 3.0, "char" to 4.0, "chaar" to 4.0,
        "paanch" to 5.0, "panch" to 5.0, "paach" to 5.0, "chhe" to 6.0, "chhah" to 6.0, "che" to 6.0,
        "saat" to 7.0, "sat" to 7.0, "aath" to 8.0, "ath" to 8.0, "nau" to 9.0, "no" to 9.0,
        "das" to 10.0, "dus" to 10.0, "gyarah" to 11.0, "barah" to 12.0, "terah" to 13.0,
        "chaudah" to 14.0, "pandrah" to 15.0, "solah" to 16.0, "satrah" to 17.0,
        "atharah" to 18.0, "unnis" to 19.0, "unees" to 19.0, "bees" to 20.0, "bis" to 20.0,
        "ikkis" to 21.0, "bais" to 22.0, "teis" to 23.0, "chaubis" to 24.0,
        "pachis" to 25.0, "pachchis" to 25.0, "chhabbis" to 26.0, "sattais" to 27.0,
        "atthais" to 28.0, "untis" to 29.0, "tis" to 30.0, "tees" to 30.0,
        "ikatis" to 31.0, "battis" to 32.0, "taintis" to 33.0, "chautis" to 34.0,
        "paintis" to 35.0, "chhattis" to 36.0, "saintis" to 37.0, "adtis" to 38.0,
        "untalis" to 39.0, "chalis" to 40.0, "chaalis" to 40.0, "iktalis" to 41.0,
        "bayalis" to 42.0, "taintalis" to 43.0, "chawalis" to 44.0, "paintalis" to 45.0,
        "chhiyalis" to 46.0, "saintalis" to 47.0, "adtalis" to 48.0, "unchas" to 49.0,
        "pachas" to 50.0, "pachaas" to 50.0, "ikyawan" to 51.0, "bawan" to 52.0,
        "tirpan" to 53.0, "chauwan" to 54.0, "pachpan" to 55.0, "chhappan" to 56.0,
        "sattawan" to 57.0, "atthawan" to 58.0, "unsath" to 59.0, "saath" to 60.0, "sath" to 60.0,
        "iksath" to 61.0, "basath" to 62.0, "tirsath" to 63.0, "chausath" to 64.0,
        "painsath" to 65.0, "chhiyasath" to 66.0, "sadsath" to 67.0, "adsath" to 68.0,
        "unhattar" to 69.0, "sattar" to 70.0, "ikhattar" to 71.0, "bahattar" to 72.0,
        "tihattar" to 73.0, "chauhattar" to 74.0, "pachhattar" to 75.0, "chhihattar" to 76.0,
        "sathattar" to 77.0, "athhattar" to 78.0, "unasi" to 79.0, "assi" to 80.0,
        "ikyasi" to 81.0, "bayasi" to 82.0, "tirasi" to 83.0, "chaurasi" to 84.0,
        "pachasi" to 85.0, "chhiyasi" to 86.0, "satasi" to 87.0, "athasi" to 88.0,
        "navasi" to 89.0, "nawasi" to 89.0, "nabbe" to 90.0, "ikyanve" to 91.0,
        "banve" to 92.0, "tiranve" to 93.0, "chauranve" to 94.0, "panchanve" to 95.0,
        "chhiyanve" to 96.0, "sattanve" to 97.0, "atthanve" to 98.0, "ninyanve" to 99.0,
        "sau" to 100.0, "so" to 100.0, "hazaar" to 1000.0, "hazar" to 1000.0,
        // Regional 1-5: Telugu, Tamil, Marathi, Kannada
        "okati" to 1.0, "rendu" to 2.0, "moodu" to 3.0, "naalugu" to 4.0, "nalugu" to 4.0, "aidu" to 5.0,
        "onru" to 1.0, "irandu" to 2.0, "moonru" to 3.0, "naanku" to 4.0, "nanku" to 4.0, "ainthu" to 5.0,
        "don" to 2.0,
        "ondu" to 1.0, "eradu" to 2.0, "mooru" to 3.0, "naalku" to 4.0,
        // Fractions
        "aadha" to 0.5, "adha" to 0.5, "half" to 0.5,
        "dedh" to 1.5, "derh" to 1.5,
        "dhai" to 2.5, "dhaai" to 2.5,
        "darjan" to 12.0, "dozen" to 12.0,
    )

    private val UNIT_CANONICAL: Map<String, String> = mapOf(
        "kg" to "kg", "kilo" to "kg", "kilogram" to "kg", "kilograms" to "kg", "kilos" to "kg",
        "g" to "g", "gm" to "g", "gms" to "g", "gram" to "g", "grams" to "g",
        "l" to "L", "lt" to "L", "ltr" to "L", "liter" to "L", "litre" to "L", "liters" to "L", "litres" to "L",
        "ml" to "ml",
        "pkt" to "pkt", "packet" to "pkt", "packets" to "pkt", "pack" to "pkt", "packs" to "pkt",
        "paiket" to "pkt", "pouch" to "pkt", "sachet" to "pkt",
        "bottle" to "bottle", "bottles" to "bottle", "botal" to "bottle",
        "box" to "box", "peti" to "box", "carton" to "box", "dibba" to "box",
        "strip" to "strip", "patta" to "strip", "patte" to "strip",
        "pc" to "pc", "pcs" to "pc", "piece" to "pc", "pieces" to "pc", "nag" to "pc", "batti" to "pc",
        "darjan" to "darjan", "dozen" to "darjan",
    )

    private val PACK_UNITS = setOf("pkt", "bottle", "box", "strip", "pc", "darjan")
    private val MEASURE_UNITS = setOf("kg", "g", "L", "ml")
    private val CURRENCY_TOKENS = setOf("rupaye", "rupye", "rupee", "rupees", "rs", "inr", "taka")
    // Note: Do NOT include "daal" here — Devanagari "दाल" transliterates to "daal"
    // and stripping it breaks every lentil SKU ("चना दाल", "तूर दाल", "मूंग दाल").
    private val NOISE_STOP_WORDS = setOf(
        "ka", "ki", "ke", "ko", "ne", "de", "do", "dena", "dijiye", "lagao", "daalo",
        "add", "mein", "me", "pe", "par", "se", "wala", "wali", "wale", "bhar", "ek",
        "please", "bhai", "ji",
    )

    private val UDHAAR_CREDIT_WORDS = setOf("jama", "vasool", "paid", "received", "clear", "diye")
    private val UDHAAR_DEBIT_NOUNS = setOf("udhaar", "udhar", "khata", "baaki", "baki")
    private val UDHAAR_DEBIT_VERBS = setOf("likho", "daal", "daalo", "add", "pe", "mein", "me")
    private val STOCK_IN_PATTERNS = listOf("stock mein", "stock me", "godown", "aaya", "aayi", "kharida", "kharidi", "utara")
    private val PRICE_CHECK_PATTERNS = listOf("kitne ka hai", "kitne ka", "rate kya", "bhao", "bhav", "price", "mrp")
    private val STOCK_CHECK_PATTERNS = listOf("kitna bacha", "kitne bache", "stock kitna", "available hai", "baki hai")

    private val BRAND_PLACEHOLDER_REGEX = Regex("__brand_(\\d+)__")

    fun parse(rawUtterance: String): VoiceIntent {
        val transliterated = IndicTransliterator.transliterate(rawUtterance)
            .lowercase(Locale.ROOT)
            .replace(Regex("[₹]"), " rs ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (transliterated.isEmpty()) return VoiceIntent.AddToBill(emptyList())

        // Pass 1: Mask protected brands before any intent/conjunction splitting.
        val (masked, brandMap) = maskProtectedBrands(transliterated)

        // Intent Routing (order: PriceStockCheck -> UdhaarCredit -> UdhaarDebit -> CartAdjust -> StockIn -> AddToBill)
        routePriceStockCheck(masked, brandMap)?.let { return it }
        routeUdhaarCredit(masked, brandMap)?.let { return it }
        routeUdhaarDebit(masked, brandMap)?.let { return it }
        routeCartAdjust(masked, brandMap)?.let { return it }
        routeStockIn(masked, brandMap)?.let { return it }

        // Default: AddToBill
        val clauses = splitClauses(masked)
        val items = clauses.mapNotNull { parseItemClause(it, brandMap) }
        return VoiceIntent.AddToBill(items)
    }

    private fun maskProtectedBrands(text: String): Pair<String, Map<String, String>> {
        var result = text
        val map = LinkedHashMap<String, String>()
        var idx = 0
        for (brand in PROTECTED_BRANDS) {
            val escaped = Regex.escape(brand).replace("\\ ", "\\s+")
            val regex = Regex("(?<![a-z0-9])$escaped(?![a-z0-9])", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(result)) {
                val token = "__brand_${idx}__"
                idx++
                map[token] = brand
                result = regex.replace(result, token)
            }
        }
        return result to map
    }

    private fun unmask(text: String, brandMap: Map<String, String>): String {
        return BRAND_PLACEHOLDER_REGEX.replace(text) { m ->
            brandMap[m.value] ?: m.value
        }.replace(Regex("\\s+"), " ").trim()
    }

    private fun splitClauses(masked: String): List<String> {
        // Pass 2: Cross-language conjunction split
        val rawSegments = CONJUNCTION_REGEX.split(masked)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Pass 3: Slot-state boundary split
        val result = ArrayList<String>(rawSegments.size)
        for (seg in rawSegments) {
            result.addAll(splitBySlotState(seg))
        }
        return result.filter { it.isNotBlank() }
    }

    private fun splitBySlotState(segment: String): List<String> {
        val tokens = segment.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size <= 2) return listOf(segment)

        val clauses = ArrayList<String>()
        val current = ArrayList<String>()
        var hasProduct = false
        var i = 0

        while (i < tokens.size) {
            val tok = tokens[i]
            val numVal = parseNumberAt(tokens, i)

            if (numVal != null && hasProduct) {
                val afterNumIdx = i + numVal.consumed
                val unitToken = tokens.getOrNull(afterNumIdx)?.let { UNIT_CANONICAL[it] }
                val hasMoreProductAfterUnit = if (unitToken != null) {
                    afterNumIdx + 1 < tokens.size && !isTrailingModifier(tokens, afterNumIdx + 1)
                } else {
                    false
                }

                // Trailing pack count binding: e.g. "5 wala parle g 4 packet"
                val isTrailingPackCount = unitToken != null && unitToken in PACK_UNITS && !hasMoreProductAfterUnit
                // Price modifier for StockIn or current item: e.g. "110 rupaye mein"
                val isCurrencyTail = afterNumIdx < tokens.size && tokens[afterNumIdx] in CURRENCY_TOKENS && !hasMoreProductAfterUnit

                if (isTrailingPackCount || isCurrencyTail) {
                    for (k in i until tokens.size) current.add(tokens[k])
                    break
                }

                // Check if this starts a new item clause (number + unit/wala/currency + product)
                val nextTok = tokens.getOrNull(afterNumIdx)
                val startsNewClause = nextTok != null && (
                    nextTok in UNIT_CANONICAL.keys ||
                        nextTok == "wala" || nextTok == "wali" || nextTok == "wale" ||
                        nextTok in CURRENCY_TOKENS ||
                        nextTok.startsWith("__brand_") ||
                        !isNoiseOrUnit(nextTok)
                    )
                if (startsNewClause) {
                    clauses.add(current.joinToString(" "))
                    current.clear()
                    hasProduct = false
                    for (k in 0 until numVal.consumed) {
                        current.add(tokens[i + k])
                    }
                    i += numVal.consumed
                    continue
                }
            }

            current.add(tok)
            if (!isNumberOrFractionWord(tok) && tok !in UNIT_CANONICAL.keys &&
                tok !in CURRENCY_TOKENS && tok != "wala" && tok != "wali" && tok != "wale" &&
                tok != "paav" && tok != "pao" && tok != "pav" &&
                tok !in NOISE_STOP_WORDS
            ) {
                hasProduct = true
            } else if ((tok == "pav" || tok == "pao" || tok == "paav") && current.size >= 2) {
                // "do packet pav" -> pav is a product
                val prev = current[current.size - 2]
                if (prev in UNIT_CANONICAL.keys || isNumberOrFractionWord(prev)) {
                    hasProduct = true
                }
            }
            i++
        }

        if (current.isNotEmpty()) {
            clauses.add(current.joinToString(" "))
        }
        return clauses
    }

    private fun isTrailingModifier(tokens: List<String>, idx: Int): Boolean {
        if (idx >= tokens.size) return true
        val tok = tokens[idx]
        return tok in setOf("ka", "ki", "ke", "mein", "me", "dena", "de", "do", "lagao", "dijiye", "aaya", "aayi", "kharida")
    }

    private fun isNoiseOrUnit(tok: String): Boolean {
        return tok in UNIT_CANONICAL.keys || tok in CURRENCY_TOKENS || tok in NOISE_STOP_WORDS
    }

    private fun isNumberOrFractionWord(tok: String): Boolean {
        return tok.toDoubleOrNull() != null || tok in NUMBER_WORDS ||
            tok in setOf("sawa", "paune", "saadhe", "sadhe", "dedh", "dhai", "aadha", "adha")
    }

    private data class NumberMatch(val value: Double, val consumed: Int)

    private fun parseNumberAt(tokens: List<String>, index: Int): NumberMatch? {
        if (index >= tokens.size) return null
        val t0 = tokens[index]
        val t1 = tokens.getOrNull(index + 1)

        // Special compound: "dhai sau" = 250, "dhai hazaar" = 2500
        if ((t0 == "dhai" || t0 == "dhaai") && (t1 == "sau" || t1 == "so")) {
            return NumberMatch(250.0, 2)
        }
        if ((t0 == "dhai" || t0 == "dhaai") && (t1 == "hazaar" || t1 == "hazar")) {
            return NumberMatch(2500.0, 2)
        }
        // "dedh sau" = 150, "dedh hazaar" = 1500
        if ((t0 == "dedh" || t0 == "derh") && (t1 == "sau" || t1 == "so")) {
            return NumberMatch(150.0, 2)
        }
        if ((t0 == "dedh" || t0 == "derh") && (t1 == "hazaar" || t1 == "hazar")) {
            return NumberMatch(1500.0, 2)
        }

        // Fractional prefixes: sawa N = N+0.25, paune N = N-0.25, saadhe N = N+0.5
        if (t0 == "sawa") {
            val next = parseBaseNumber(t1)
            return if (next != null) NumberMatch(next + 0.25, 2) else NumberMatch(1.25, 1)
        }
        if (t0 == "paune") {
            val next = parseBaseNumber(t1)
            return if (next != null) NumberMatch((next - 0.25).coerceAtLeast(0.25), 2) else NumberMatch(0.75, 1)
        }
        if (t0 == "saadhe" || t0 == "sadhe") {
            val next = parseBaseNumber(t1)
            return if (next != null) NumberMatch(next + 0.5, 2) else NumberMatch(0.5, 1)
        }

        val base = parseBaseNumber(t0) ?: return null

        // Compound multiplier: "panch sau" = 500, "do hazaar" = 2000
        if (t1 == "sau" || t1 == "so" || t1 == "hundred") {
            return NumberMatch(base * 100.0, 2)
        }
        if (t1 == "hazaar" || t1 == "hazar" || t1 == "thousand") {
            return NumberMatch(base * 1000.0, 2)
        }

        return NumberMatch(base, 1)
    }

    private fun parseBaseNumber(token: String?): Double? {
        if (token == null) return null
        token.toDoubleOrNull()?.let { return it }
        return NUMBER_WORDS[token]
    }

    private fun parseItemClause(clause: String, brandMap: Map<String, String>): ParsedVoiceItem? {
        val tokens = clause.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        var quantity: Double? = null
        var unit: String? = null
        var targetMrp: Double? = null
        var spendAmount: Double? = null
        var unitCost: Double? = null
        var hasQuantityUnit = false
        val productTokens = ArrayList<String>()

        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]

            // Context-sensitive paav/pao/pav
            if (tok == "paav" || tok == "pao" || tok == "pav") {
                val prev = tokens.getOrNull(i - 1)
                val next = tokens.getOrNull(i + 1)
                val precededByPackOrNum = prev != null && (prev in UNIT_CANONICAL.keys || parseBaseNumber(prev) != null)
                val followedByMeasureOrProduct = next != null && (next in UNIT_CANONICAL.keys || next !in NOISE_STOP_WORDS)

                if (precededByPackOrNum) {
                    // "do packet pav" -> bread SKU "pav"
                    productTokens.add("pav")
                    i++
                    continue
                } else if (followedByMeasureOrProduct) {
                    // "paav kilo toor dal" -> 0.25 kg
                    quantity = 0.25
                    val nextUnit = next?.let { UNIT_CANONICAL[it] }
                    if (nextUnit != null) {
                        unit = nextUnit
                        i += 2
                    } else {
                        unit = "kg"
                        i++
                    }
                    hasQuantityUnit = true
                    continue
                } else {
                    productTokens.add("pav")
                    i++
                    continue
                }
            }

            val num = parseNumberAt(tokens, i)
            if (num != null) {
                val afterIdx = i + num.consumed
                val nextTok = tokens.getOrNull(afterIdx)

                // PACK_MRP: "<N> wala/wali/wale"
                if (nextTok == "wala" || nextTok == "wali" || nextTok == "wale") {
                    targetMrp = num.value
                    i = afterIdx + 1
                    continue
                }

                // SPEND_LOOSE or unit cost: "<N> rupaye [mein|ka]"
                if (nextTok in CURRENCY_TOKENS) {
                    val afterCurr = tokens.getOrNull(afterIdx + 1)
                    if (afterCurr == "mein" || afterCurr == "me") {
                        unitCost = num.value
                        i = afterIdx + 2
                    } else {
                        spendAmount = num.value
                        i = afterIdx + 1
                        if (afterCurr == "ka" || afterCurr == "ki" || afterCurr == "ke") i++
                    }
                    continue
                }

                // QUANTITY_UNIT: "<N> <unit>"
                val canonicalUnit = nextTok?.let { UNIT_CANONICAL[it] }
                if (canonicalUnit != null) {
                    if (canonicalUnit == "darjan") {
                        quantity = num.value * 12.0
                        unit = "pc"
                    } else {
                        quantity = num.value
                        unit = canonicalUnit
                    }
                    hasQuantityUnit = true
                    i = afterIdx + 1
                    continue
                }

                // Bare number before product (e.g., "2 maggi", "4 parle g")
                if (quantity == null) {
                    quantity = num.value
                    i = afterIdx
                    continue
                }
            }

            // Skip standalone noise words and currency markers
            if (tok in CURRENCY_TOKENS || tok == "wala" || tok == "wali" || tok == "wale") {
                i++
                continue
            }
            if (tok in setOf("ka", "ki", "ke", "ko", "mein", "me", "dena", "de", "dijiye", "lagao", "daalo", "add", "please", "bhar", "aaya", "aayi", "kharida", "kharidi", "stock", "godown")) {
                i++
                continue
            }
            // Skip stray unit words if already captured
            if (tok in UNIT_CANONICAL.keys && unit != null) {
                i++
                continue
            }

            productTokens.add(tok)
            i++
        }

        val query = unmask(productTokens.joinToString(" "), brandMap).trim()
        if (query.isEmpty()) return null

        // Precedence: QUANTITY_UNIT -> PACK_MRP -> SPEND_LOOSE
        val precedence = when {
            hasQuantityUnit -> SlotPrecedence.QUANTITY_UNIT
            targetMrp != null -> SlotPrecedence.PACK_MRP
            spendAmount != null -> SlotPrecedence.SPEND_LOOSE
            else -> SlotPrecedence.QUANTITY_UNIT
        }

        return ParsedVoiceItem(
            query = query,
            quantity = quantity ?: 1.0,
            unit = unit ?: "pc",
            targetMrpInr = targetMrp,
            spendAmountInr = spendAmount,
            unitCostInr = unitCost,
            precedence = precedence,
        )
    }

    private fun routePriceStockCheck(masked: String, brandMap: Map<String, String>): VoiceIntent.PriceStockCheck? {
        val stockMatch = STOCK_CHECK_PATTERNS.firstOrNull { masked.contains(it) }
        if (stockMatch != null) {
            val cleaned = masked.replace(stockMatch, " ")
            val query = unmask(stripNoise(cleaned), brandMap)
            if (query.isNotBlank()) return VoiceIntent.PriceStockCheck(query, CheckType.STOCK)
        }
        val priceMatch = PRICE_CHECK_PATTERNS.firstOrNull { masked.contains(it) }
        if (priceMatch != null) {
            val cleaned = masked.replace(priceMatch, " ")
            val query = unmask(stripNoise(cleaned), brandMap)
            if (query.isNotBlank()) return VoiceIntent.PriceStockCheck(query, CheckType.PRICE)
        }
        return null
    }

    private fun routeUdhaarCredit(masked: String, brandMap: Map<String, String>): VoiceIntent.UdhaarCredit? {
        val tokens = masked.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val explicitCreditWords = setOf("jama", "vasool", "received", "clear")
        val genericCreditWords = setOf("diye", "diya", "paid")
        val personMarkers = setOf("ne", "ji", "bhai", "bhaiya")

        val hasExplicit = tokens.any { it in explicitCreditWords }
        val hasGeneric = tokens.any { it in genericCreditWords }
        if (!hasExplicit && !hasGeneric) return null

        if (!hasExplicit) {
            val hasPhysicalUnit = tokens.any { it in UNIT_CANONICAL.keys }
            val hasPersonMarker = tokens.any { it in personMarkers }
            if (hasPhysicalUnit || !hasPersonMarker) return null
        }

        val amount = extractFirstAmount(tokens) ?: return null
        val customer = extractCustomerHint(
            tokens,
            UDHAAR_CREDIT_WORDS + setOf("diya", "ne", "se", "diye", "kiye", "kiya", "kar", "do", "hai", "khata", "udhaar", "udhar"),
            brandMap,
        )
        return VoiceIntent.UdhaarCredit(customerHint = customer, amountInr = amount)
    }

    private fun routeUdhaarDebit(masked: String, brandMap: Map<String, String>): VoiceIntent.UdhaarDebit? {
        val tokens = masked.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hasNoun = tokens.any { it in UDHAAR_DEBIT_NOUNS }
        if (!hasNoun) return null
        val hasVerb = tokens.any { it in UDHAAR_DEBIT_VERBS }
        // Accept udhaar/udhar/khata/baaki with verb or with an explicit amount + customer
        val amount = extractFirstAmount(tokens) ?: return null
        if (!hasVerb && tokens.size < 3) return null
        val customer = extractCustomerHint(tokens, UDHAAR_DEBIT_NOUNS + UDHAAR_DEBIT_VERBS + setOf("ko", "ke", "ka", "ki", "naam", "likh", "karo"), brandMap)
        return VoiceIntent.UdhaarDebit(customerHint = customer, amountInr = amount)
    }

    private fun routeCartAdjust(masked: String, brandMap: Map<String, String>): VoiceIntent.CartAdjust? {
        val removeWords = listOf("hatao", "nikalo", "delete", "remove")
        val decWords = listOf("kam karo", "minus")
        val incWords = listOf("aur daalo", "aur dalo")

        val matchedRemove = removeWords.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(masked) }
        val matchedDec = decWords.any { masked.contains(it) }
        val matchedInc = incWords.any { masked.contains(it) }
        if (!matchedRemove && !matchedDec && !matchedInc) return null

        val actions = ArrayList<CartAdjustAction>()
        for (clause in splitClauses(masked)) {
            val type = when {
                removeWords.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(clause) } -> CartAdjustType.REMOVE
                decWords.any { clause.contains(it) } -> CartAdjustType.DECREMENT
                incWords.any { clause.contains(it) } -> CartAdjustType.INCREMENT
                else -> continue
            }
            var stripped = clause
            (removeWords + decWords + incWords).forEach { kw ->
                stripped = stripped.replace(Regex("\\b${Regex.escape(kw)}\\b"), " ")
            }
            val parsed = parseItemClause(stripped, brandMap)
            if (parsed != null) {
                val strippedTokens = stripped.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val hasExplicitQty = strippedTokens.indices.any { idx ->
                    val tok = strippedTokens[idx]
                    isNumberOrFractionWord(tok) || parseNumberAt(strippedTokens, idx) != null
                }
                val explicitQty = if (hasExplicitQty) parsed.quantity else null
                actions.add(
                    CartAdjustAction(
                        query = parsed.query,
                        type = type,
                        quantity = explicitQty,
                        unit = parsed.unit.takeIf { explicitQty != null },
                    )
                )
            }
        }
        return if (actions.isNotEmpty()) VoiceIntent.CartAdjust(actions) else null
    }

    private fun routeStockIn(masked: String, brandMap: Map<String, String>): VoiceIntent.StockIn? {
        if (STOCK_IN_PATTERNS.none { masked.contains(it) }) return null
        val clauses = splitClauses(masked)
        val items = clauses.mapNotNull { parseItemClause(it, brandMap) }
        return if (items.isNotEmpty()) VoiceIntent.StockIn(items) else null
    }

    private fun extractFirstAmount(tokens: List<String>): Double? {
        var i = 0
        while (i < tokens.size) {
            val num = parseNumberAt(tokens, i)
            if (num != null) return num.value
            i++
        }
        return null
    }

    private fun extractCustomerHint(
        tokens: List<String>,
        exclude: Set<String>,
        brandMap: Map<String, String>,
    ): String {
        val parts = ArrayList<String>()
        var i = 0
        while (i < tokens.size) {
            val num = parseNumberAt(tokens, i)
            if (num != null) {
                i += num.consumed
                continue
            }
            val tok = tokens[i]
            if (tok !in exclude && tok !in CURRENCY_TOKENS) {
                parts.add(tok)
            }
            i++
        }
        return unmask(parts.joinToString(" "), brandMap).trim()
    }

    private fun stripNoise(text: String): String {
        return text.split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in NOISE_STOP_WORDS && it !in CURRENCY_TOKENS }
            .joinToString(" ")
            .trim()
    }
}

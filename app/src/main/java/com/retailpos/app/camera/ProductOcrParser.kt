package com.retailpos.app.camera

import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.domain.RetailUnits

data class OcrLineBox(
    val text: String,
    val heightPx: Int = 0,
    val centerYNorm: Float = 0.5f,
)

enum class PackSide { FRONT, BACK, AMBIGUOUS }

data class PackSideScore(
    val side: PackSide,
    val frontScore: Int,
    val backScore: Int,
    val delta: Int,
)

data class WeightedFrameTokens(
    val text: String,
    val sharpness: Float,
    val confidence: Float = 0f,
)

data class UspCrossCheck(
    val unitPricePerBaseUnit: Double,
    val baseUnitLabel: String,
    val baseQty: Double,
    val isVerified: Boolean,
    val bonusWeightExcluded: Boolean,
)

data class ParsedProductSuggestion(
    val name: String,
    val brand: String,
    val packVariant: String,
    val barcode: String,
    val mrpPaise: Long?,
    val unit: String,
    val category: String = "",
    val expiryDate: String = "",
    val batchNumber: String = "",
    val confidenceLabel: String,
    val isLowConfidence: Boolean,
    val fieldConfidence: Map<String, Float> = emptyMap(),
    val eInvoiceQr: GstEInvoiceQrData? = null,
)

/**
 * Pure Kotlin heuristics for converting ML Kit OCR text lines and an optional barcode
 * from Indian kirana/FMCG packaging into editable product capture fields.
 */
object ProductOcrParser {
    private val explicitMrpRegex = Regex(
        pattern = """(?i)M\.?\s*R\.?\s*P\.?(?:\s*\([^)]*\)|\s*(?:incl\.?\s*(?:of\s*)?all\s*taxes|rs\.?|inr|₹|price))*[\s:.\-]*(\d{1,5}(?:\.\d{1,2})?)\s*(?:/-)?"""
    )
    private val mrpKeywordRegex = Regex("""(?i)\bM\.?\s*R\.?\s*P\.?\b""")
    private val mrpRegex = Regex(
        pattern = """(?i)(?:(?:\bM\.?\s*R\.?\s*P\.?|\bPRICE|\bRS\.?|\bINR)|₹)\s*[:.\-]?\s*(\d{1,5}(?:\.\d{1,2})?)\s*(?:/-)?"""
    )
    private val unitRateRegex = Regex(
        pattern = """(?i)(?:/\s*\d*\s*(?:g|gm|gms|kg|ml|l|ltr|pc|pcs|unit)\b|per\s+\d*\s*(?:g|gm|gms|kg|ml|l|ltr|pc|pcs|unit)\b)"""
    )
    private val barePriceRegex = Regex("""(?i)(?:₹|RS\.?|INR)?\s*(\d{1,5}(?:\.\d{1,2})?)\s*(?:/-)?""")
    private val packRegex = Regex(
        pattern = """(?i)\b(\d+(?:\.\d+)?)\s*(kg|g|gm|gms|ml|l|ltr|litre|litres|pcs|pc|pack)\b"""
    )
    private val packPriorityRegex = Regex(
        pattern = """(?i)\b(?:NET\s*WT\.?|NET\s*WEIGHT|NET\s*QTY\.?|NET\s*VOL\.?|WEIGHT|QTY\.?)\b"""
    )
    private val nutritionLineRegex = Regex(
        pattern = """(?i)\b(?:energy|kcal|calories?|protein|carbohydrates?|carbs?|sugar|sugars|fat|saturated|trans|sodium|fiber|fibre|cholesterol)\b"""
    )
    private val expiryRegex = Regex(
        pattern = """(?i)(?:EXP(?:IRY)?|BEST\s*BEFORE|USE\s*BY)\s*[:.\-]?\s*([A-Z0-9/\-]{4,12}(?:\s+\d{2,4})?)"""
    )
    private val batchRegex = Regex(
        pattern = """(?i)(?:BATCH(?:\s*NO\.?)?|B\.?\s*NO\.?|LOT(?:\s*NO\.?)?)\s*[:.\-]?\s*([A-Z0-9\-]{3,16})"""
    )
    private val barcodeRegex = Regex("""\b(\d{8}|\d{12,14})\b""")
    private val ignoredNoise = Regex(
        pattern = """(?i)^(?:mfg|mfd|exp|best before|use by|batch|b\.?no|lot|net wt|net weight|ingredients|fssai|customer care|packed by|marketed by|made in india).*|.*\b\d+(?:\.\d+)?\s*(?:/|per)\s*(?:kg|g|gm|gms|ml|l|ltr|pc|pcs|unit)\b.*"""
    )
    private val promoNoiseRegex = Regex(
        pattern = """(?i)^(?:new!?|free!?|100%\s*veg|veg|vegetarian|no\s+maida|no\s+added\s+sugar|save\s*₹?\d+.*|extra\s+\d+%.*|pack\s+of\s+\d+|combo\s+pack|offer\s+pack|family\s+pack|value\s+pack|estd\.?\s*\d{4}|since\s+\d{4})$"""
    )
    private val currencyTokenRegex = Regex("""(?i)(?:₹|\bRS\.?|\bINR\b)""")
    private val uspRegex = Regex(
        pattern = """(?i)(?:U\.?\s*S\.?\s*P\.?\s*[:.\-]?\s*)?(?:₹|RS\.?|INR)\s*(\d{1,4}(?:\.\d{1,3})?)\s*(?:/\s*|per\s+)(\d*)\s*(kg|g|gm|gms|ml|l|ltr|litre|litres)\b"""
    )
    private val bonusWeightPackRegex = Regex(
        pattern = """(?i)\b(\d+(?:\.\d+)?)\s*(kg|g|gm|gms|ml|l|ltr|litre|litres)\s*\+\s*(\d+(?:\.\d+)?)\s*(?:kg|g|gm|gms|ml|l|ltr|litre|litres)(?:\s*(?:free|extra|bonus))?\b"""
    )
    private val fssaiRegex = Regex("""\b[12]\d{13}\b""")
    private val lmpcAnchorRegex = Regex(
        pattern = """(?i)\b(?:M\.?\s*R\.?\s*P\.?|NET\s*WT\.?|NET\s*WEIGHT|NET\s*QTY\.?|MFD\.?|MFG\.?|BEST\s*BEFORE|USE\s*BY|CUSTOMER\s*CARE)\b"""
    )
    private val preservedAcronyms = setOf(
        "MDH", "MTR", "ITC", "HUL", "HP", "LG", "TV", "UV", "GST", "MRP", "2X", "5G", "OK"
    )

    private val knownBrands = listOf(
        "Amul", "Mother Dairy", "Britannia", "Parle", "Sunfeast", "ITC", "Aashirvaad",
        "Tata", "Nestle", "Maggi", "Nescafe", "KitKat", "HUL", "Surf Excel", "Vim",
        "Dove", "Lux", "Lifebuoy", "Dabur", "Patanjali", "Haldiram", "Bikaji",
        "Lay's", "Lays", "Kurkure", "Pepsi", "Coca-Cola", "Sprite", "Thums Up",
        "Frooti", "Maaza", "Bisleri", "Bru", "Red Label", "Taj Mahal", "Colgate",
        "Pepsodent", "Dettol", "Savlon", "Pampers", "Whisper", "Fortune", "Saffola",
        "Dhara", "MDH", "Everest", "Catch", "Kissan", "Cadbury", "Dairy Milk", "Oreo",
        "Santoor", "Medimix", "Clinic Plus", "Sunsilk", "Rin", "Tide", "Ariel",
        "Wheel", "Ghadi", "Good Knight", "All Out", "Aachi", "MTR", "Priya",
        "Freedom", "Gold Drop", "India Gate", "Daawat", "24 Mantra", "Paper Boat",
        "Real", "Tropicana", "Sting", "Milky Mist", "Heritage", "Dodla", "Nandini",
        "Hatsun", "Arokya", "Kellogg's", "Yippee", "Top Ramen", "Ching's", "Knorr",
        "Bournvita", "Horlicks", "Boost", "Glucon-D", "Vicks", "Eno", "Stayfree",
        "Sofy", "Huggies", "Vijaya", "Jersey", "Bambino", "Swastik", "Eastern",
        "Idhayam", "Arun", "Kwality Wall's", "Classmate", "Cello", "Reynolds",
        "Camlin", "Cycle", "Mangaldeep"
    )

    private val categoryKeywords = listOf(
        "Dairy & Milk" to listOf("milk", "butter", "cheese", "paneer", "curd", "dahi", "ghee", "lassi", "amul", "mother dairy"),
        "Biscuits & Snacks" to listOf("biscuit", "cookie", "chips", "namkeen", "bhujia", "rusk", "cake", "oreo", "good day", "marie", "parle", "kurkure", "lay's", "lays"),
        "Beverages" to listOf("tea", "coffee", "juice", "cola", "soda", "water", "drink", "pepsi", "sprite", "frooti", "maaza", "bisleri", "nescafe", "bru", "red label"),
        "Staples & Grains" to listOf("atta", "flour", "rice", "dal", "oil", "sugar", "salt", "besan", "sooji", "poha", "aashirvaad", "fortune", "saffola"),
        "Spices & Masalas" to listOf("masala", "mirch", "haldi", "turmeric", "jeera", "chilli", "coriander", "mdh", "everest", "catch"),
        "Instant Food" to listOf("noodle", "maggi", "pasta", "soup", "jam", "ketchup", "sauce", "oats", "cornflakes", "kissan"),
        "Personal Care" to listOf("soap", "shampoo", "toothpaste", "brush", "cream", "lotion", "oil", "facewash", "colgate", "dove", "lux", "lifebuoy", "dettol"),
        "Home & Cleaning" to listOf("detergent", "wash", "cleaner", "surf", "vim", "harpic", "lizol", "liquid"),
        "Chocolates & Sweets" to listOf("chocolate", "candy", "toffee", "dairy milk", "kitkat", "5 star", "cadbury", "perk")
    )

    fun parse(
        rawLines: List<String>,
        detectedBarcode: String? = null
    ): ParsedProductSuggestion = parseBoxes(
        boxes = rawLines.map { OcrLineBox(text = it) },
        detectedBarcode = detectedBarcode
    )

    fun normalizeProductTitle(raw: String, packVariant: String = ""): String {
        var title = raw.trim().replace(Regex("\\s+"), " ")
        if (packVariant.isNotBlank()) {
            val escapedPack = packVariant.trim()
                .split(Regex("\\s+"))
                .joinToString("\\s*") { Regex.escape(it) }
            val packPattern = Regex(
                """(?i)[\s\-·,]*\b$escapedPack\s*$"""
            )
            val stripped = title.replace(packPattern, "").trim()
            if (stripped.length >= 3) title = stripped
        }
        val letters = title.filter { it.isLetter() }
        val isMostlyUpper = letters.length >= 4 &&
            letters.count { it.isUpperCase() }.toFloat() / letters.length >= 0.70f
        if (!isMostlyUpper) return title

        return title.split(" ").joinToString(" ") { token ->
            val cleanUpper = token.trim('.', ',', '-', '(', ')', '!', '/').uppercase()
            if (cleanUpper in preservedAcronyms) {
                token.uppercase()
            } else {
                token.split("-").joinToString("-") { part ->
                    val partUpper = part.uppercase()
                    if (partUpper in preservedAcronyms) {
                        partUpper
                    } else if (part.any { it.isLetter() }) {
                        part.lowercase().replaceFirstChar { ch -> ch.titlecase() }
                    } else {
                        part
                    }
                }
            }
        }
    }

    private fun hasMinimumLetterRatio(line: String): Boolean {
        val nonSpace = line.filter { !it.isWhitespace() }
        if (nonSpace.isEmpty()) return false
        val letters = nonSpace.count { it.isLetter() }
        return letters.toFloat() / nonSpace.length >= 0.35f
    }

    fun parseBoxes(
        boxes: List<OcrLineBox>,
        detectedBarcode: String? = null
    ): ParsedProductSuggestion {
        val cleanedBoxes = boxes
            .map { box ->
                box.copy(text = box.text.trim().replace(Regex("\\s+"), " "))
            }
            .filter { it.text.length >= 2 }
        val cleanedLines = cleanedBoxes.map { it.text }

        val validDetectedBarcode = detectedBarcode?.trim()?.takeIf { RetailUnits.isValidRetailBarcode(it) }
        val textBarcode = if (validDetectedBarcode == null) {
            cleanedLines.firstNotNullOfOrNull { line ->
                barcodeRegex.find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { RetailUnits.isValidRetailBarcode(it) }
            }
        } else null
        val resolvedBarcode = validDetectedBarcode ?: textBarcode.orEmpty()

        val (mrpPaise, mrpConfidence) = extractMrp(cleanedLines)

        val nonNutritionLines = cleanedLines.filter { !nutritionLineRegex.containsMatchIn(it) }
        val packMatch = nonNutritionLines.firstNotNullOfOrNull { line ->
            if (packPriorityRegex.containsMatchIn(line)) packRegex.find(line) else null
        } ?: nonNutritionLines.firstNotNullOfOrNull { line ->
            packRegex.find(line)
        } ?: cleanedLines.firstNotNullOfOrNull { line ->
            packRegex.find(line)
        }
        val normalizedPackUnit = packMatch?.groupValues?.getOrNull(2)?.lowercase()?.let { rawUnit ->
            when (rawUnit) {
                "gm", "gms" -> "g"
                "ltr", "litre", "litres", "l" -> "L"
                "pcs", "pc", "pack" -> "pc"
                else -> rawUnit
            }
        }
        val packVariant = if (packMatch != null && normalizedPackUnit != null) {
            "${packMatch.groupValues[1]} $normalizedPackUnit"
        } else {
            ""
        }

        val expiryDate = cleanedLines.firstNotNullOfOrNull { line ->
            expiryRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
        }.orEmpty()

        val batchNumber = cleanedLines.firstNotNullOfOrNull { line ->
            batchRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
        }.orEmpty()

        val matchedBrand = cleanedLines.firstNotNullOfOrNull { line ->
            knownBrands.firstOrNull { brand ->
                Regex("""\b${Regex.escape(brand)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)
            }
        }

        val candidateIndices = cleanedBoxes.indices.filter { idx ->
            val line = cleanedBoxes[idx].text
            !ignoredNoise.matches(line) &&
                !promoNoiseRegex.matches(line) &&
                !mrpRegex.containsMatchIn(line) &&
                !expiryRegex.containsMatchIn(line) &&
                !batchRegex.containsMatchIn(line) &&
                hasMinimumLetterRatio(line) &&
                line.any { it.isLetter() } &&
                line.length in 3..48
        }

        val hasFontHeights = cleanedBoxes.any { it.heightPx > 0 }
        val brandIndices = if (matchedBrand != null) {
            val brandRegex = Regex("""\b${Regex.escape(matchedBrand)}\b""", RegexOption.IGNORE_CASE)
            cleanedBoxes.indices.filter { brandRegex.containsMatchIn(cleanedBoxes[it].text) }.toSet()
        } else emptySet()

        val rankedCandidateIndices = if (hasFontHeights) {
            candidateIndices.sortedByDescending { idx ->
                val box = cleanedBoxes[idx]
                var score = box.heightPx.toFloat()
                if (box.centerYNorm <= 0.78f) score += 20f
                if (brandIndices.any { kotlin.math.abs(it - idx) <= 1 }) score += 12f
                score
            }
        } else {
            candidateIndices
        }

        val candidateTitleLines = rankedCandidateIndices.map { cleanedBoxes[it].text }

        val rawName = candidateTitleLines
            .firstOrNull { line -> matchedBrand == null || !line.equals(matchedBrand, ignoreCase = true) }
            ?: candidateTitleLines.firstOrNull().orEmpty()
        val name = if (rawName.isNotBlank()) normalizeProductTitle(rawName, packVariant) else ""

        val brand = matchedBrand ?: candidateTitleLines
            .drop(1)
            .firstOrNull { !it.equals(rawName, ignoreCase = true) && !it.equals(name, ignoreCase = true) && it.split(' ').size <= 3 }
            .orEmpty()

        val combinedText = "$brand $name ${cleanedLines.joinToString(" ")}".lowercase()
        val category = categoryKeywords.firstOrNull { (_, keywords) ->
            keywords.any { kw -> combinedText.contains(kw) }
        }?.first.orEmpty()

        val uspCheck = parseUspCrossCheck(cleanedLines, mrpPaise)
        val boostedMrpConfidence = if (uspCheck?.isVerified == true && mrpPaise != null) {
            maxOf(mrpConfidence, 0.98f)
        } else {
            mrpConfidence
        }
        val boostedPackConfidence = if (uspCheck?.isVerified == true && packVariant.isNotBlank()) {
            0.97f
        } else {
            0.9f
        }

        val fieldConfidence = buildMap {
            if (name.length >= 4) put("name", 0.85f) else if (name.isNotBlank()) put("name", 0.45f)
            if (matchedBrand != null) put("brand", 0.95f) else if (brand.isNotBlank()) put("brand", 0.55f)
            if (packVariant.isNotBlank()) put("packVariant", boostedPackConfidence)
            if (validDetectedBarcode != null) put("barcode", 1.0f) else if (resolvedBarcode.isNotBlank()) put("barcode", 0.75f)
            if (mrpPaise != null) put("mrp", boostedMrpConfidence)
            if (category.isNotBlank()) put("category", 0.8f)
            if (expiryDate.isNotBlank()) put("expiryDate", 0.85f)
            if (batchNumber.isNotBlank()) put("batchNumber", 0.85f)
        }

        val hasStrongTitle = name.length >= 4
        val signalCount = listOf(
            hasStrongTitle,
            brand.isNotBlank(),
            packVariant.isNotBlank(),
            resolvedBarcode.isNotBlank(),
            mrpPaise != null
        ).count { it }

        val isLowConfidence = !hasStrongTitle || signalCount < 2
        val confidenceLabel = when {
            resolvedBarcode.isNotBlank() && signalCount >= 3 ->
                "High confidence · barcode & pack text detected"
            signalCount >= 2 ->
                "Medium confidence · review suggested fields"
            else ->
                "Low confidence · manual correction needed"
        }

        return ParsedProductSuggestion(
            name = if (name.isNotBlank()) name else "Possible product name",
            brand = brand,
            packVariant = packVariant,
            barcode = resolvedBarcode,
            mrpPaise = mrpPaise,
            unit = "pc",
            category = category,
            expiryDate = expiryDate,
            batchNumber = batchNumber,
            confidenceLabel = confidenceLabel,
            isLowConfidence = isLowConfidence,
            fieldConfidence = fieldConfidence
        )
    }

    private fun extractMrp(cleanedLines: List<String>): Pair<Long?, Float> {
        // Pass 1: explicit MRP on same line (reject unit-rate prices like ₹0.28/g).
        for (line in cleanedLines) {
            val match = explicitMrpRegex.find(line) ?: continue
            val after = line.substring(match.range.last + 1)
            val fullMatch = match.value + after.take(12)
            if (unitRateRegex.containsMatchIn(fullMatch)) continue
            val paise = RetailMoney.parseRupeesToPaise(match.groupValues[1])?.takeIf { it > 0L }
            if (paise != null) return paise to 0.95f
        }
        // Pass 2: 2-line split where line i contains MRP and line i+1 contains the price.
        for (i in 0 until cleanedLines.size - 1) {
            if (!mrpKeywordRegex.containsMatchIn(cleanedLines[i])) continue
            val next = cleanedLines[i + 1]
            if (unitRateRegex.containsMatchIn(next)) continue
            if (packPriorityRegex.containsMatchIn(next) ||
                packRegex.containsMatchIn(next) ||
                nutritionLineRegex.containsMatchIn(next)
            ) continue
            val match = barePriceRegex.find(next) ?: continue
            val paise = RetailMoney.parseRupeesToPaise(match.groupValues[1])?.takeIf { it > 0L }
            if (paise != null) return paise to 0.95f
        }
        // Pass 3: bare Rs./₹/PRICE hit (reject unit-rate prices, years, ₹5,000+ without MRP, and 4+ digit non-currency ints).
        for (line in cleanedLines) {
            if (unitRateRegex.containsMatchIn(line)) continue
            val match = mrpRegex.find(line) ?: continue
            val rawNum = match.groupValues[1]
            val paise = RetailMoney.parseRupeesToPaise(rawNum)?.takeIf { it > 0L } ?: continue
            val isPlainInt = !rawNum.contains('.')
            val intVal = if (isPlainInt) rawNum.toIntOrNull() else null
            if (intVal != null && intVal in 2020..2035) continue
            if (paise >= 500_000L) continue
            if (isPlainInt && rawNum.length >= 4 && !currencyTokenRegex.containsMatchIn(match.value)) continue
            return paise to 0.75f
        }
        return null to 0f
    }

    /**
     * Merges an incoming frame's parsed suggestion into the accumulated suggestion,
     * keeping the highest-confidence value for each field.
     */
    fun merge(
        existing: ParsedProductSuggestion?,
        incoming: ParsedProductSuggestion
    ): ParsedProductSuggestion {
        if (existing == null) return incoming

        fun pickString(key: String, oldVal: String, newVal: String): Pair<String, Float> {
            val oldConf = existing.fieldConfidence[key] ?: 0f
            val newConf = incoming.fieldConfidence[key] ?: 0f
            return when {
                oldVal.isBlank() && newVal.isNotBlank() -> newVal to newConf
                newVal.isBlank() -> oldVal to oldConf
                newConf > oldConf -> newVal to newConf
                else -> oldVal to oldConf
            }
        }

        val (name, nameConf) = pickString("name", existing.name.takeIf { it != "Possible product name" }.orEmpty(), incoming.name.takeIf { it != "Possible product name" }.orEmpty())
        val (brand, brandConf) = pickString("brand", existing.brand, incoming.brand)
        val (packVariant, packConf) = pickString("packVariant", existing.packVariant, incoming.packVariant)
        val (barcode, barcodeConf) = pickString("barcode", existing.barcode, incoming.barcode)
        val (category, catConf) = pickString("category", existing.category, incoming.category)
        val (expiryDate, expConf) = pickString("expiryDate", existing.expiryDate, incoming.expiryDate)
        val (batchNumber, batchConf) = pickString("batchNumber", existing.batchNumber, incoming.batchNumber)

        val oldMrpConf = existing.fieldConfidence["mrp"] ?: 0f
        val newMrpConf = incoming.fieldConfidence["mrp"] ?: 0f
        val (mrpPaise, mrpConf) = when {
            existing.mrpPaise == null && incoming.mrpPaise != null -> incoming.mrpPaise to newMrpConf
            incoming.mrpPaise == null -> existing.mrpPaise to oldMrpConf
            newMrpConf > oldMrpConf -> incoming.mrpPaise to newMrpConf
            else -> existing.mrpPaise to oldMrpConf
        }

        val mergedConfidence = buildMap {
            if (nameConf > 0f) put("name", nameConf)
            if (brandConf > 0f) put("brand", brandConf)
            if (packConf > 0f) put("packVariant", packConf)
            if (barcodeConf > 0f) put("barcode", barcodeConf)
            if (mrpConf > 0f) put("mrp", mrpConf)
            if (catConf > 0f) put("category", catConf)
            if (expConf > 0f) put("expiryDate", expConf)
            if (batchConf > 0f) put("batchNumber", batchConf)
        }

        val signalCount = listOf(
            name.length >= 4,
            brand.isNotBlank(),
            packVariant.isNotBlank(),
            barcode.isNotBlank(),
            mrpPaise != null
        ).count { it }

        return ParsedProductSuggestion(
            name = name.ifBlank { "Possible product name" },
            brand = brand,
            packVariant = packVariant,
            barcode = barcode,
            mrpPaise = mrpPaise,
            unit = existing.unit,
            category = category,
            expiryDate = expiryDate,
            batchNumber = batchNumber,
            confidenceLabel = when {
                barcode.isNotBlank() && signalCount >= 3 -> "High confidence · barcode & pack text detected"
                signalCount >= 2 -> "Medium confidence · review suggested fields"
                else -> "Low confidence · manual correction needed"
            },
            isLowConfidence = name.length < 4 || signalCount < 2,
            fieldConfidence = mergedConfidence,
            eInvoiceQr = incoming.eInvoiceQr ?: existing.eInvoiceQr
        )
    }

    /**
     * Indian LMPC Rule 6(11) Unit Sale Price (USP) cross-verification.
     * Excludes free bonus weight on `"100g + 20g FREE"` / `"500 ml + 50 ml extra"` packs
     * and checks `round_2dp(MRP / baseQty)` against declared USP within `±0.015`.
     */
    fun parseUspCrossCheck(
        lines: List<String>,
        mrpPaise: Long?,
    ): UspCrossCheck? {
        if (mrpPaise == null || mrpPaise <= 0L) return null
        val uspMatch = lines.firstNotNullOfOrNull { line -> uspRegex.find(line) } ?: return null
        val declaredUsp = uspMatch.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val divisorQty = uspMatch.groupValues[2].toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val uspUnitFamily = normalizeUnitFamily(uspMatch.groupValues[3]) ?: return null
        val uspPerSingleBaseUnit = declaredUsp / (divisorQty * uspUnitFamily.second)

        val nonNutrition = lines.filter { !nutritionLineRegex.containsMatchIn(it) }

        // Prefer bonus-weight pattern so we explicitly strip the FREE/extra portion.
        val bonusMatch = nonNutrition.firstNotNullOfOrNull { line -> bonusWeightPackRegex.find(line) }
        val (baseQtyRaw, baseUnitRaw, bonusExcluded) = if (bonusMatch != null) {
            Triple(
                bonusMatch.groupValues[1].toDoubleOrNull(),
                bonusMatch.groupValues[2],
                true
            )
        } else {
            val stdMatch = nonNutrition.firstNotNullOfOrNull { line ->
                if (packPriorityRegex.containsMatchIn(line)) packRegex.find(line) else null
            } ?: nonNutrition.firstNotNullOfOrNull { line -> packRegex.find(line) }
            Triple(
                stdMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull(),
                stdMatch?.groupValues?.getOrNull(2),
                false
            )
        }

        if (baseQtyRaw == null || baseQtyRaw <= 0.0 || baseUnitRaw.isNullOrBlank()) return null
        val packUnitFamily = normalizeUnitFamily(baseUnitRaw) ?: return null
        if (packUnitFamily.first != uspUnitFamily.first) return null

        val baseQtyInSingleUnit = baseQtyRaw * packUnitFamily.second
        if (baseQtyInSingleUnit <= 0.0) return null

        val mrpRupees = mrpPaise / 100.0
        val computedPerSingle = round2dp(mrpRupees / baseQtyInSingleUnit)
        val declaredPerSingleRounded = round2dp(uspPerSingleBaseUnit)
        val diff = kotlin.math.abs(computedPerSingle - declaredPerSingleRounded)
        val tolerance = 0.015

        return UspCrossCheck(
            unitPricePerBaseUnit = declaredPerSingleRounded,
            baseUnitLabel = if (uspUnitFamily.first == "mass") "g" else "ml",
            baseQty = baseQtyInSingleUnit,
            isVerified = diff <= tolerance,
            bonusWeightExcluded = bonusExcluded,
        )
    }

    /**
     * 360° Front-vs-Back pack side classifier for protecting front-of-pack thumbnails
     * from being overwritten when a barcode hits on the back panel.
     */
    fun classifyPackSide(
        hasBarcode: Boolean,
        lines: List<OcrLineBox>,
    ): PackSideScore {
        val nonEmpty = lines.filter { it.text.isNotBlank() }
        var backScore = 0
        var frontScore = 0

        if (hasBarcode) {
            backScore += 5
        } else {
            frontScore += 2
        }

        val hasFssai = nonEmpty.any { fssaiRegex.containsMatchIn(it.text) }
        if (hasFssai) backScore += 4

        val hasLmpcAnchor = nonEmpty.any { lmpcAnchorRegex.containsMatchIn(it.text) }
        if (hasLmpcAnchor) backScore += 2

        if (nonEmpty.size >= 8) {
            backScore += 3
        } else if (nonEmpty.size in 1..6) {
            frontScore += 2
        }

        val heights = nonEmpty.map { it.heightPx }.filter { it > 0 }.sorted()
        if (heights.size >= 2) {
            val median = heights[heights.size / 2].toFloat()
            val maxH = heights.last().toFloat()
            if (median > 0f && maxH > median * 2.5f) {
                frontScore += 3
            }
        }

        val side = when {
            frontScore > backScore -> PackSide.FRONT
            backScore > frontScore -> PackSide.BACK
            else -> PackSide.AMBIGUOUS
        }
        return PackSideScore(
            side = side,
            frontScore = frontScore,
            backScore = backScore,
            delta = kotlin.math.abs(frontScore - backScore),
        )
    }

    /**
     * Multi-frame ROVER token consensus weighting each frame by
     * `frameSharpness * confidenceFallback` (guarding `confidence == 0f` on older Play Services).
     */
    fun fuseWeightedTokens(frames: List<WeightedFrameTokens>): String {
        val tokenized = frames.mapNotNull { frame ->
            val tokens = frame.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return@mapNotNull null
            val conf = if (frame.confidence > 0f) frame.confidence else 0.5f
            val weight = (frame.sharpness.coerceAtLeast(0.01f) * conf).toDouble()
            tokens to weight
        }
        if (tokenized.isEmpty()) return ""
        val maxSlots = tokenized.maxOf { it.first.size }
        val result = ArrayList<String>(maxSlots)

        for (slot in 0 until maxSlots) {
            val weightByKey = linkedMapOf<String, Double>()
            val bestSurfaceByKey = linkedMapOf<String, Pair<String, Double>>()
            for ((tokens, weight) in tokenized) {
                if (slot >= tokens.size) continue
                val tok = tokens[slot]
                val key = tok.lowercase()
                weightByKey[key] = (weightByKey[key] ?: 0.0) + weight
                val prevBest = bestSurfaceByKey[key]
                if (prevBest == null || weight > prevBest.second) {
                    bestSurfaceByKey[key] = tok to weight
                }
            }
            val winnerKey = weightByKey.maxByOrNull { it.value }?.key ?: continue
            val winnerSurface = bestSurfaceByKey[winnerKey]?.first ?: continue
            result.add(winnerSurface)
        }
        return result.joinToString(" ")
    }

    private fun normalizeUnitFamily(rawUnit: String): Pair<String, Double>? {
        return when (rawUnit.trim().lowercase()) {
            "g", "gm", "gms" -> "mass" to 1.0
            "kg" -> "mass" to 1000.0
            "ml" -> "volume" to 1.0
            "l", "ltr", "litre", "litres" -> "volume" to 1000.0
            else -> null
        }
    }

    private fun round2dp(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0
}

/**
 * Pure-Kotlin multi-frame consensus accumulator for zero-tap continuous scanning.
 * Locks fields when 2 frames agree on the normalized value or 1 frame has confidence >= 0.92f.
 */
class CaptureAccumulator {
    var current: ParsedProductSuggestion? = null
        private set

    private val mutableVotes = linkedMapOf<String, LinkedHashMap<String, Int>>()
    private val mutableLocked = linkedSetOf<String>()

    val fieldVotes: Map<String, Map<String, Int>>
        get() = mutableVotes.mapValues { it.value.toMap() }

    val lockedFields: Set<String>
        get() = mutableLocked.toSet()

    val hasBarcodeAndCore: Boolean
        get() = "barcode" in mutableLocked && "name" in mutableLocked && "mrp" in mutableLocked

    val hasFrontPackCore: Boolean
        get() = "name" in mutableLocked && "mrp" in mutableLocked

    fun reset() {
        current = null
        mutableVotes.clear()
        mutableLocked.clear()
    }

    fun accumulate(
        incoming: ParsedProductSuggestion,
        userEditedFields: Set<String> = emptySet()
    ): ParsedProductSuggestion {
        val prev = current

        fun resolveString(
            key: String,
            oldVal: String,
            newVal: String,
            isPlaceholder: Boolean = false
        ): Pair<String, Float> {
            val oldConf = prev?.fieldConfidence?.get(key) ?: 0f
            val newConf = incoming.fieldConfidence[key] ?: 0f
            if (key in userEditedFields) return oldVal to maxOf(oldConf, 1.0f)

            val cleanNew = if (isPlaceholder) "" else newVal.trim()
            if (cleanNew.isNotBlank()) {
                val normalizedKey = cleanNew.lowercase().replace(Regex("\\s+"), " ")
                val votes = mutableVotes.getOrPut(key) { linkedMapOf() }
                val count = (votes[normalizedKey] ?: 0) + 1
                votes[normalizedKey] = count
                if (count >= 2 || newConf >= 0.92f) {
                    mutableLocked.add(key)
                }
            }

            if (key in mutableLocked && oldVal.isNotBlank()) {
                return if (newConf > oldConf && cleanNew.isNotBlank()) cleanNew to newConf else oldVal to oldConf
            }
            return when {
                oldVal.isBlank() && cleanNew.isNotBlank() -> cleanNew to newConf
                cleanNew.isBlank() -> oldVal to oldConf
                newConf > oldConf -> cleanNew to newConf
                else -> oldVal to oldConf
            }
        }

        val oldName = prev?.name?.takeIf { it != "Possible product name" }.orEmpty()
        val (name, nameConf) = resolveString("name", oldName, incoming.name, isPlaceholder = incoming.name == "Possible product name")
        val (brand, brandConf) = resolveString("brand", prev?.brand.orEmpty(), incoming.brand)
        val (packVariant, packConf) = resolveString("packVariant", prev?.packVariant.orEmpty(), incoming.packVariant)
        val (barcode, barcodeConf) = resolveString("barcode", prev?.barcode.orEmpty(), incoming.barcode)
        val (category, catConf) = resolveString("category", prev?.category.orEmpty(), incoming.category)
        val (expiryDate, expConf) = resolveString("expiryDate", prev?.expiryDate.orEmpty(), incoming.expiryDate)
        val (batchNumber, batchConf) = resolveString("batchNumber", prev?.batchNumber.orEmpty(), incoming.batchNumber)

        val oldMrp = prev?.mrpPaise
        val oldMrpConf = prev?.fieldConfidence?.get("mrp") ?: 0f
        val newMrp = incoming.mrpPaise
        val newMrpConf = incoming.fieldConfidence["mrp"] ?: 0f
        val (mrpPaise, mrpConf) = if ("mrp" in userEditedFields) {
            oldMrp to maxOf(oldMrpConf, 1.0f)
        } else {
            if (newMrp != null && newMrp > 0L) {
                val votes = mutableVotes.getOrPut("mrp") { linkedMapOf() }
                val key = newMrp.toString()
                val count = (votes[key] ?: 0) + 1
                votes[key] = count
                if (count >= 2 || newMrpConf >= 0.92f) {
                    mutableLocked.add("mrp")
                }
            }
            when {
                "mrp" in mutableLocked && oldMrp != null ->
                    if (newMrp != null && newMrpConf > oldMrpConf) newMrp to newMrpConf else oldMrp to oldMrpConf
                oldMrp == null && newMrp != null -> newMrp to newMrpConf
                newMrp == null -> oldMrp to oldMrpConf
                newMrpConf > oldMrpConf -> newMrp to newMrpConf
                else -> oldMrp to oldMrpConf
            }
        }

        val mergedConf = buildMap {
            if (nameConf > 0f) put("name", nameConf)
            if (brandConf > 0f) put("brand", brandConf)
            if (packConf > 0f) put("packVariant", packConf)
            if (barcodeConf > 0f) put("barcode", barcodeConf)
            if (mrpConf > 0f) put("mrp", mrpConf)
            if (catConf > 0f) put("category", catConf)
            if (expConf > 0f) put("expiryDate", expConf)
            if (batchConf > 0f) put("batchNumber", batchConf)
        }

        val signalCount = listOf(
            name.length >= 4,
            brand.isNotBlank(),
            packVariant.isNotBlank(),
            barcode.isNotBlank(),
            mrpPaise != null
        ).count { it }

        val updated = ParsedProductSuggestion(
            name = name.ifBlank { "Possible product name" },
            brand = brand,
            packVariant = packVariant,
            barcode = barcode,
            mrpPaise = mrpPaise,
            unit = prev?.unit ?: incoming.unit,
            category = category,
            expiryDate = expiryDate,
            batchNumber = batchNumber,
            confidenceLabel = when {
                hasBarcodeAndCore -> "Locked · barcode & pack details ready"
                barcode.isNotBlank() && signalCount >= 3 -> "High confidence · barcode & pack text detected"
                signalCount >= 2 -> "Medium confidence · review suggested fields"
                else -> "Low confidence · manual correction needed"
            },
            isLowConfidence = name.length < 4 || signalCount < 2,
            fieldConfidence = mergedConf,
            eInvoiceQr = incoming.eInvoiceQr ?: prev?.eInvoiceQr
        )
        current = updated
        return updated
    }

    fun coachingHint(hasVerifiedCatalogHit: Boolean, existingInShop: Boolean): String = when {
        existingInShop -> "Already in your shop"
        hasVerifiedCatalogHit -> "Matched in catalog · ready to save"
        hasBarcodeAndCore -> "Captured · review & save"
        hasFrontPackCore -> "Flip to barcode side"
        "barcode" in mutableLocked && "mrp" !in mutableLocked -> "Barcode locked · show MRP & name"
        "barcode" in mutableLocked -> "Barcode locked · hold front of pack"
        "name" in mutableLocked && "mrp" !in mutableLocked -> "Name locked · show MRP"
        else -> "Point at front of pack or barcode"
    }
}

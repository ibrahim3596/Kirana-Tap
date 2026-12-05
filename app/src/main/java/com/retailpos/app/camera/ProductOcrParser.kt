package com.retailpos.app.camera

import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.domain.RetailUnits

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
)

/**
 * Pure Kotlin heuristics for converting ML Kit OCR text lines and an optional barcode
 * from Indian kirana/FMCG packaging into editable product capture fields.
 */
object ProductOcrParser {
    private val mrpRegex = Regex(
        pattern = """(?i)(?:M\.?R\.?P\.?|PRICE|RS\.?|INR|₹)\s*[:.\-]?\s*(\d{1,5}(?:\.\d{1,2})?)"""
    )
    private val packRegex = Regex(
        pattern = """(?i)\b(\d+(?:\.\d+)?)\s*(kg|g|gm|gms|ml|l|ltr|litre|litres|pcs|pc|pack)\b"""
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

    private val knownBrands = listOf(
        "Amul", "Mother Dairy", "Britannia", "Parle", "Sunfeast", "ITC", "Aashirvaad",
        "Tata", "Nestle", "Maggi", "Nescafe", "KitKat", "HUL", "Surf Excel", "Vim",
        "Dove", "Lux", "Lifebuoy", "Dabur", "Patanjali", "Haldiram", "Bikaji",
        "Lay's", "Lays", "Kurkure", "Pepsi", "Coca-Cola", "Sprite", "Thums Up",
        "Frooti", "Maaza", "Bisleri", "Bru", "Red Label", "Taj Mahal", "Colgate",
        "Pepsodent", "Dettol", "Savlon", "Pampers", "Whisper", "Fortune", "Saffola",
        "Dhara", "MDH", "Everest", "Catch", "Kissan", "Cadbury", "Dairy Milk", "Oreo"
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
    ): ParsedProductSuggestion {
        val cleanedLines = rawLines
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.length >= 2 }

        val validDetectedBarcode = detectedBarcode?.trim()?.takeIf { RetailUnits.isValidRetailBarcode(it) }
        val textBarcode = if (validDetectedBarcode == null) {
            cleanedLines.firstNotNullOfOrNull { line ->
                barcodeRegex.find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { RetailUnits.isValidRetailBarcode(it) }
            }
        } else null
        val resolvedBarcode = validDetectedBarcode ?: textBarcode.orEmpty()

        val mrpPaise = cleanedLines.firstNotNullOfOrNull { line ->
            val rawNum = mrpRegex.find(line)?.groupValues?.getOrNull(1) ?: return@firstNotNullOfOrNull null
            RetailMoney.parseRupeesToPaise(rawNum)?.takeIf { it > 0L }
        }

        val packMatch = cleanedLines.firstNotNullOfOrNull { line -> packRegex.find(line) }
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

        val candidateTitleLines = cleanedLines.filter { line ->
            !ignoredNoise.matches(line) &&
                !mrpRegex.containsMatchIn(line) &&
                !expiryRegex.containsMatchIn(line) &&
                !batchRegex.containsMatchIn(line) &&
                line.any { it.isLetter() } &&
                line.length in 3..48
        }

        val name = candidateTitleLines
            .firstOrNull { line -> matchedBrand == null || !line.equals(matchedBrand, ignoreCase = true) }
            ?: candidateTitleLines.firstOrNull().orEmpty()

        val brand = matchedBrand ?: candidateTitleLines
            .drop(1)
            .firstOrNull { !it.equals(name, ignoreCase = true) && it.split(' ').size <= 3 }
            .orEmpty()

        val combinedText = "$brand $name ${cleanedLines.joinToString(" ")}".lowercase()
        val category = categoryKeywords.firstOrNull { (_, keywords) ->
            keywords.any { kw -> combinedText.contains(kw) }
        }?.first.orEmpty()

        val fieldConfidence = buildMap {
            if (name.length >= 4) put("name", 0.85f) else if (name.isNotBlank()) put("name", 0.45f)
            if (matchedBrand != null) put("brand", 0.95f) else if (brand.isNotBlank()) put("brand", 0.55f)
            if (packVariant.isNotBlank()) put("packVariant", 0.9f)
            if (validDetectedBarcode != null) put("barcode", 1.0f) else if (resolvedBarcode.isNotBlank()) put("barcode", 0.75f)
            if (mrpPaise != null) put("mrp", 0.9f)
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
            fieldConfidence = mergedConfidence
        )
    }
}

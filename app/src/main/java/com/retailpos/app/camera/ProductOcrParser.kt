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
    val confidenceLabel: String,
    val isLowConfidence: Boolean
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
    private val barcodeRegex = Regex("""\b(\d{8}|\d{12,14})\b""")
    private val ignoredNoise = Regex(
        pattern = """(?i)^(mfg|mfd|exp|best before|use by|batch|lot|net wt|net weight|ingredients|fssai|customer care|packed by|marketed by|made in india).*"""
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

        val candidateTitleLines = cleanedLines.filter { line ->
            !ignoredNoise.matches(line) &&
                !mrpRegex.containsMatchIn(line) &&
                line.any { it.isLetter() } &&
                line.length in 3..48
        }

        val name = candidateTitleLines.firstOrNull().orEmpty()
        val brand = candidateTitleLines
            .drop(1)
            .firstOrNull { !it.equals(name, ignoreCase = true) && it.split(' ').size <= 3 }
            .orEmpty()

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
            confidenceLabel = confidenceLabel,
            isLowConfidence = isLowConfidence
        )
    }
}

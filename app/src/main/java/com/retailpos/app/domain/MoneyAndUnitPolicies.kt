package com.retailpos.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object RetailMoney {
    private val unsignedDecimalPattern = Regex("""^(?:\d+(?:\.\d+)?|\.\d+)$""")
    private val inLocale: Locale = Locale.forLanguageTag("en-IN")
    private val hundred = BigDecimal(100)
    private val minLongBd = BigDecimal.valueOf(Long.MIN_VALUE)
    private val maxLongBd = BigDecimal.valueOf(Long.MAX_VALUE)

    /**
     * Parses a user-entered rupee string into integer paise using HALF_UP rounding.
     * Returns null for blank, negative, malformed, or non-finite values.
     */
    fun parseRupeesToPaise(raw: String): Long? {
        val clean = raw.trim().replace(",", "")
        if (clean.isEmpty() || !unsignedDecimalPattern.matches(clean)) return null
        return try {
            val decimal = BigDecimal(clean)
            decimal.multiply(hundred).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: ArithmeticException) {
            null
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Computes `unitPricePaise * quantity` rounded HALF_UP to integer paise. */
    fun lineTotalPaise(unitPricePaise: Long, quantity: Double): Long {
        if (!quantity.isFinite()) return 0L
        return BigDecimal.valueOf(unitPricePaise)
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(0, RoundingMode.HALF_UP)
            .coerceIn(minLongBd, maxLongBd)
            .longValueExact()
    }

    /** Computes `(unitPricePaise - unitCostPaise) * quantity` rounded HALF_UP to integer paise. */
    fun lineMarginPaise(unitPricePaise: Long, unitCostPaise: Long, quantity: Double): Long {
        if (!quantity.isFinite()) return 0L
        return BigDecimal.valueOf(unitPricePaise)
            .subtract(BigDecimal.valueOf(unitCostPaise))
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(0, RoundingMode.HALF_UP)
            .coerceIn(minLongBd, maxLongBd)
            .longValueExact()
    }

    /** Formats signed integer paise with explicit minus prefix ("−₹") and Indian grouping. */
    fun formatPaise(value: Long): String {
        val prefix = if (value < 0L) "−₹" else "₹"
        val rupees = BigDecimal.valueOf(value, 2).abs()
        val nf = java.text.NumberFormat.getNumberInstance(inLocale).apply {
            minimumFractionDigits = if (value % 100L == 0L) 0 else 2
            maximumFractionDigits = 2
        }
        return prefix + nf.format(rupees)
    }

    /** Formats paise for editable numeric input fields without thousands separators. */
    fun formatRupeesInput(paise: Long): String =
        BigDecimal.valueOf(paise, 2).toPlainString()

    /** Computes `amountPaise / sellingPricePaise` rounded HALF_UP to 3 decimal places (min 0.001). */
    fun quantityFromAmountPaise(amountPaise: Long, sellingPricePaise: Long): Double? {
        if (amountPaise <= 0L || sellingPricePaise <= 0L) return null
        val qty = BigDecimal.valueOf(amountPaise)
            .divide(BigDecimal.valueOf(sellingPricePaise), 3, RoundingMode.HALF_UP)
        val minQty = BigDecimal("0.001")
        return if (qty < minQty) 0.001 else qty.toDouble()
    }
}

object RetailUnits {
    val looseUnits: List<String> = listOf("kg", "g", "L", "ml")
    val allUnits: List<String> = listOf("pc", "kg", "g", "L", "ml")
    private val validBarcodeLengths = setOf(8, 12, 13, 14)

    fun isValidUnit(unit: String): Boolean = unit in allUnits

    fun hasValidPrecision(unit: String, quantity: Double): Boolean =
        quantity.isFinite() && (unit != "pc" || quantity % 1.0 == 0.0)

    fun formatQuantity(value: Double): String {
        if (!value.isFinite()) return "0"
        val roundedInt = value.roundToLong()
        if (abs(value - roundedInt.toDouble()) < 1e-6) {
            return if (roundedInt == 0L) "0" else roundedInt.toString()
        }
        val formatted = String.format(Locale.ROOT, "%.3f", value).trimEnd('0').trimEnd('.')
        return if (formatted == "-0") "0" else formatted
    }

    /** Adds `delta` to `current` using BigDecimal HALF_UP rounding to 3 decimals (zero float drift). */
    fun addLooseQuantity(current: Double, delta: Double): Double {
        if (!current.isFinite() || !delta.isFinite()) return if (current.isFinite()) current else 0.0
        return BigDecimal.valueOf(current)
            .add(BigDecimal.valueOf(delta))
            .setScale(3, RoundingMode.HALF_UP)
            .toDouble()
    }

    /** Computes `targetCount - currentStock` using BigDecimal HALF_UP rounding to 3 decimals. */
    fun adjustDelta(targetCount: Double, currentStock: Double): Double {
        if (!targetCount.isFinite() || !currentStock.isFinite()) return 0.0
        return BigDecimal.valueOf(targetCount)
            .subtract(BigDecimal.valueOf(currentStock))
            .setScale(3, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun isValidRetailBarcode(value: String): Boolean {
        val barcode = value.trim()
        if (barcode.length !in validBarcodeLengths || !barcode.all { it in '0'..'9' }) return false
        val digits = barcode.map { it - '0' }
        val checkDigit = digits.last()
        var sum = 0
        for (i in 0 until digits.size - 1) {
            val fromRight = digits.size - 1 - i
            val weight = if (fromRight % 2 == 1) 3 else 1
            sum += digits[i] * weight
        }
        val expectedCheck = (10 - (sum % 10)) % 10
        return checkDigit == expectedCheck
    }

    fun normalizePhone10Digits(raw: String): String? {
        val digits = raw.filter(Char::isDigit).takeLast(10)
        return digits.takeIf { it.length == 10 }
    }
}

package com.retailpos.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

object RetailCosting {
    /**
     * Calculates the moving-average unit cost (in paise) after receiving a new batch.
     * Current stock <= 0 treats prior stock valuation as zero so negative/empty counts do not distort cost.
     */
    fun movingAverageUnitCostPaise(
        currentStock: Double,
        currentUnitCostPaise: Long,
        addedQuantity: Double,
        totalBatchCostPaise: Long
    ): Long? {
        if (!currentStock.isFinite() || !addedQuantity.isFinite() || addedQuantity <= 0.0 || totalBatchCostPaise < 0L) {
            return null
        }
        val effectiveExistingStock = currentStock.coerceAtLeast(0.0)
        val newStock = effectiveExistingStock + addedQuantity
        if (!newStock.isFinite() || newStock <= 0.0) return null
        val oldStockValuePaise = if (effectiveExistingStock == 0.0) {
            0L
        } else {
            RetailMoney.lineTotalPaise(currentUnitCostPaise.coerceAtLeast(0L), effectiveExistingStock)
        }
        val combinedCost = BigDecimal.valueOf(oldStockValuePaise).add(BigDecimal.valueOf(totalBatchCostPaise))
        return try {
            combinedCost
                .divide(BigDecimal.valueOf(newStock), 0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }

    /** Allocates a proportional share of [totalAmountPaise] (`partValuePaise / wholeValuePaise`) HALF_UP. */
    fun allocateProRataSharePaise(
        totalAmountPaise: Long,
        partValuePaise: Long,
        wholeValuePaise: Long
    ): Long {
        if (totalAmountPaise <= 0L || partValuePaise <= 0L || wholeValuePaise <= 0L) return 0L
        return try {
            BigDecimal.valueOf(totalAmountPaise)
                .multiply(BigDecimal.valueOf(partValuePaise))
                .divide(BigDecimal.valueOf(wholeValuePaise), 0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: ArithmeticException) {
            0L
        }
    }

    /** Computes subtotal, clamped bill discount, payable total, known-cost profit, and cost coverage. */
    fun computeBillTotals(
        lines: List<SaleLineSnapshot>,
        requestedDiscountPaise: Long
    ): ComputedBillTotals {
        val subtotal = lines.sumOf { RetailMoney.lineTotalPaise(it.unitPricePaise, it.quantity) }
        val discount = requestedDiscountPaise.coerceIn(0L, subtotal.coerceAtLeast(0L))
        val total = (subtotal - discount).coerceAtLeast(0L)
        val knownLines = lines.filter { it.costKnown }
        val knownMargin = knownLines.sumOf { RetailMoney.lineMarginPaise(it.unitPricePaise, it.unitCostPaise, it.quantity) }
        val knownSales = knownLines.sumOf { RetailMoney.lineTotalPaise(it.unitPricePaise, it.quantity) }
        val discountShare = allocateProRataSharePaise(discount, knownSales, subtotal)
        val coverage = if (lines.isEmpty()) {
            100
        } else {
            ((knownLines.size.toDouble() / lines.size.toDouble()) * 100.0).roundToInt()
        }
        return ComputedBillTotals(
            subtotalPaise = subtotal,
            discountPaise = discount,
            totalPaise = total,
            profitPaise = knownMargin - discountShare,
            costCoveragePercent = coverage
        )
    }

    /**
     * Calculates the refund amount for returning [returnQuantity] of [targetProductId],
     * net of proportional bill discount and capped so cumulative refunds never exceed the bill total.
     */
    fun previewReturnRefundPaise(
        lines: List<SaleLineSnapshot>,
        billDiscountPaise: Long,
        targetProductId: String,
        returnQuantity: Double,
        alreadyRefundedPaise: Long = 0L,
    ): Long {
        if (!returnQuantity.isFinite() || returnQuantity <= 0.0) return 0L
        val line = lines.firstOrNull { it.productId == targetProductId } ?: return 0L
        val subtotal = lines.sumOf { RetailMoney.lineTotalPaise(it.unitPricePaise, it.quantity) }
        val clampedDiscount = billDiscountPaise.coerceIn(0L, subtotal.coerceAtLeast(0L))
        val billTotal = (subtotal - clampedDiscount).coerceAtLeast(0L)
        val maxRefundable = (billTotal - alreadyRefundedPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
        val gross = RetailMoney.lineTotalPaise(line.unitPricePaise, returnQuantity)
        val discountShare = allocateProRataSharePaise(clampedDiscount, gross, subtotal)
        return (gross - discountShare).coerceIn(0L, maxRefundable)
    }

    /** Margin reversed when [returnedQuantity] of [originalLine] is refunded at [refundPaise]. */
    fun returnedKnownMarginPaise(
        originalLine: SaleLineSnapshot?,
        returnedQuantity: Double,
        refundPaise: Long
    ): Long {
        if (originalLine == null || !originalLine.costKnown || !returnedQuantity.isFinite() || returnedQuantity <= 0.0) return 0L
        return refundPaise - RetailMoney.lineTotalPaise(originalLine.unitCostPaise, returnedQuantity)
    }
}

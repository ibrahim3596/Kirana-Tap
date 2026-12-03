package com.retailpos.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SaleLineSnapshot(
    val productId: String,
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitPricePaise: Long,
    val unitCostPaise: Long,
    val costKnown: Boolean = true
) {
    init {
        require(productId.isNotBlank()) { "productId must not be blank" }
        require(quantity.isFinite() && quantity > 0.0) { "quantity must be positive and finite" }
        require(unitPricePaise >= 0L) { "unitPricePaise must be non-negative" }
        require(unitCostPaise >= 0L) { "unitCostPaise must be non-negative" }
    }
}

data class ComputedBillTotals(
    val subtotalPaise: Long,
    val discountPaise: Long,
    val totalPaise: Long,
    val profitPaise: Long,
    val costCoveragePercent: Int
) {
    init {
        require(subtotalPaise >= 0L) { "subtotalPaise must be non-negative" }
        require(discountPaise >= 0L) { "discountPaise must be non-negative" }
        require(totalPaise >= 0L) { "totalPaise must be non-negative" }
        require(costCoveragePercent in 0..100) { "costCoveragePercent must be in 0..100" }
    }
}

enum class ReportPeriod(val label: String) {
    Today("Today"),
    Week("Week"),
    AllTime("All time");

    companion object {
        fun fromLabel(label: String): ReportPeriod {
            val trimmed = label.trim()
            return entries.firstOrNull { it.label.equals(trimmed, ignoreCase = true) } ?: AllTime
        }
    }
}

object RetailTime {
    private val DATE_FORMATTER = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun dateBucketLabel(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): String {
        val zoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val targetDate = zoned.toLocalDate()
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return when (targetDate) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> DATE_FORMATTER.format(zoned)
        }
    }

    fun timeOfDayLabel(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = TIME_FORMATTER.format(Instant.ofEpochMilli(epochMs).atZone(zoneId))

    fun dateTimeLabel(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): String = "${dateBucketLabel(epochMs, zoneId, nowEpochMs)} · ${timeOfDayLabel(epochMs, zoneId)}"

    fun isInPeriod(
        epochMs: Long,
        period: ReportPeriod,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        val targetDate = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return when (period) {
            ReportPeriod.Today -> targetDate == today
            ReportPeriod.Week -> !targetDate.isBefore(today.minusDays(6)) && !targetDate.isAfter(today)
            ReportPeriod.AllTime -> true
        }
    }

    fun startOfTodayEpochMs(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long {
        val today: LocalDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return today.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }
}

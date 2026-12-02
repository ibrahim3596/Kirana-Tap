package com.retailpos.app.domain

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

data class SaleLineSnapshot(
    val productId: String,
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitPricePaise: Long,
    val unitCostPaise: Long,
    val costKnown: Boolean = true
)

data class ComputedBillTotals(
    val subtotalPaise: Long,
    val discountPaise: Long,
    val totalPaise: Long,
    val profitPaise: Long,
    val costCoveragePercent: Int
)

enum class ReportPeriod(val label: String) {
    Today("Today"),
    Week("Week"),
    AllTime("All time");

    companion object {
        fun fromLabel(label: String): ReportPeriod = when (label) {
            "Today" -> Today
            "Week" -> Week
            else -> AllTime
        }
    }
}

object RetailTime {
    fun dateBucketLabel(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): String {
        val targetDate = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return when (targetDate) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(epochMs))
        }
    }

    fun timeOfDayLabel(epochMs: Long): String =
        SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(epochMs))

    fun dateTimeLabel(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): String = "${dateBucketLabel(epochMs, zoneId, nowEpochMs)} · ${timeOfDayLabel(epochMs)}"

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

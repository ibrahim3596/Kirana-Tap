package com.retailpos.app.domain

enum class UdhaarAgingBucket {
    Settled,
    Current,
    Overdue,
    Critical30Plus
}

data class UdhaarAgingSummary(
    val overdueDays: Int,
    val bucket: UdhaarAgingBucket,
    val label: String
)

object UdhaarAgingPolicy {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun evaluate(
        balancePaise: Long,
        oldestUnpaidEpochMs: Long?,
        nowEpochMs: Long
    ): UdhaarAgingSummary {
        if (balancePaise <= 0L) {
            return UdhaarAgingSummary(
                overdueDays = 0,
                bucket = UdhaarAgingBucket.Settled,
                label = ""
            )
        }
        if (oldestUnpaidEpochMs == null) {
            return UdhaarAgingSummary(
                overdueDays = 0,
                bucket = UdhaarAgingBucket.Current,
                label = "Due today"
            )
        }
        val days = ((nowEpochMs - oldestUnpaidEpochMs).coerceAtLeast(0L) / MILLIS_PER_DAY).toInt()
        return when {
            days <= 7 -> UdhaarAgingSummary(
                overdueDays = days,
                bucket = UdhaarAgingBucket.Current,
                label = if (days == 0) "Due today" else "Due · ${days}d"
            )
            days in 8..30 -> UdhaarAgingSummary(
                overdueDays = days,
                bucket = UdhaarAgingBucket.Overdue,
                label = "Overdue · ${days}d"
            )
            else -> UdhaarAgingSummary(
                overdueDays = days,
                bucket = UdhaarAgingBucket.Critical30Plus,
                label = "30d+ overdue · ${days}d"
            )
        }
    }
}

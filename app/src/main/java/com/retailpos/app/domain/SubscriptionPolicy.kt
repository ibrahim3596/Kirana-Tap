package com.retailpos.app.domain

enum class SubscriptionPlan(
    val code: String,
    val label: String,
    val pricePaise: Long,
    val intervalLabel: String
) {
    Trial("trial", "Free Trial", 0L, "15 days"),
    Monthly199("monthly_199", "Shop Standard", 199_00L, "/month"),
    Annual1999("annual_1999", "Shop Annual", 1999_00L, "/year · Save 16%");

    companion object {
        fun fromCode(code: String?): SubscriptionPlan =
            entries.firstOrNull { it.code == code } ?: Trial
    }
}

enum class EntitlementState {
    Trial,
    Active,
    GracePeriod,
    SoftExpired
}

data class SubscriptionSnapshot(
    val shopId: String = "",
    val planCode: String = SubscriptionPlan.Trial.code,
    val status: String = "trial",
    val currentPeriodEndEpochMs: Long? = null,
    val graceUntilEpochMs: Long? = null,
    val trialEndsAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L
)

data class SubscriptionEvaluation(
    val state: EntitlementState,
    val daysRemaining: Int,
    val canUseCloudSync: Boolean,
    val canExportCsv: Boolean,
    val canUseOfflineBilling: Boolean = true,
    val bannerText: String?
)

object SubscriptionPolicy {
    private const val MILLIS_PER_DAY = 86_400_000L
    const val DEFAULT_GRACE_MS = 7L * MILLIS_PER_DAY

    fun evaluate(snapshot: SubscriptionSnapshot?, nowEpochMs: Long): SubscriptionEvaluation {
        if (snapshot == null) {
            return SubscriptionEvaluation(
                state = EntitlementState.Trial,
                daysRemaining = 15,
                canUseCloudSync = true,
                canExportCsv = true,
                canUseOfflineBilling = true,
                bannerText = null
            )
        }

        val status = snapshot.status.lowercase()
        val periodEnd = snapshot.currentPeriodEndEpochMs
        val trialEnd = snapshot.trialEndsAtEpochMs
        val graceEnd = snapshot.graceUntilEpochMs
            ?: periodEnd?.plus(DEFAULT_GRACE_MS)
            ?: trialEnd?.plus(DEFAULT_GRACE_MS)

        return when {
            status == "active" -> {
                if (periodEnd == null || nowEpochMs <= periodEnd) {
                    val days = periodEnd?.let { daysBetweenCeil(nowEpochMs, it) } ?: 30
                    SubscriptionEvaluation(
                        state = EntitlementState.Active,
                        daysRemaining = days,
                        canUseCloudSync = true,
                        canExportCsv = true,
                        canUseOfflineBilling = true,
                        bannerText = null
                    )
                } else if (graceEnd != null && nowEpochMs <= graceEnd) {
                    val days = daysBetweenCeil(nowEpochMs, graceEnd)
                    SubscriptionEvaluation(
                        state = EntitlementState.GracePeriod,
                        daysRemaining = days,
                        canUseCloudSync = true,
                        canExportCsv = true,
                        canUseOfflineBilling = true,
                        bannerText = "Subscription renewal pending · ${days}d grace period left before cloud sync pauses."
                    )
                } else {
                    SubscriptionEvaluation(
                        state = EntitlementState.SoftExpired,
                        daysRemaining = 0,
                        canUseCloudSync = false,
                        canExportCsv = false,
                        canUseOfflineBilling = true,
                        bannerText = "Cloud sync & CSV exports paused. Offline billing & backups remain active."
                    )
                }
            }
            (status == "trial" || status == "created") -> {
                if (trialEnd == null || nowEpochMs <= trialEnd) {
                    val days = trialEnd?.let { daysBetweenCeil(nowEpochMs, it) } ?: 15
                    SubscriptionEvaluation(
                        state = EntitlementState.Trial,
                        daysRemaining = days,
                        canUseCloudSync = true,
                        canExportCsv = true,
                        canUseOfflineBilling = true,
                        bannerText = if (days <= 3) "Free trial ends in ${days}d. Renew in Settings to keep cloud sync active." else null
                    )
                } else if (graceEnd != null && nowEpochMs <= graceEnd) {
                    val days = daysBetweenCeil(nowEpochMs, graceEnd)
                    SubscriptionEvaluation(
                        state = EntitlementState.GracePeriod,
                        daysRemaining = days,
                        canUseCloudSync = true,
                        canExportCsv = true,
                        canUseOfflineBilling = true,
                        bannerText = "Trial ended · ${days}d grace period left before cloud sync pauses."
                    )
                } else {
                    SubscriptionEvaluation(
                        state = EntitlementState.SoftExpired,
                        daysRemaining = 0,
                        canUseCloudSync = false,
                        canExportCsv = false,
                        canUseOfflineBilling = true,
                        bannerText = "Cloud sync & CSV exports paused. Offline billing & backups remain active."
                    )
                }
            }
            (status == "cancelled" || status == "completed") && periodEnd != null && nowEpochMs <= periodEnd -> {
                val days = daysBetweenCeil(nowEpochMs, periodEnd)
                SubscriptionEvaluation(
                    state = EntitlementState.Active,
                    daysRemaining = days,
                    canUseCloudSync = true,
                    canExportCsv = true,
                    canUseOfflineBilling = true,
                    bannerText = null
                )
            }
            graceEnd != null && nowEpochMs <= graceEnd -> {
                val days = daysBetweenCeil(nowEpochMs, graceEnd)
                SubscriptionEvaluation(
                    state = EntitlementState.GracePeriod,
                    daysRemaining = days,
                    canUseCloudSync = true,
                    canExportCsv = true,
                    canUseOfflineBilling = true,
                    bannerText = "Renewal needed · ${days}d grace period left for cloud sync."
                )
            }
            else -> {
                SubscriptionEvaluation(
                    state = EntitlementState.SoftExpired,
                    daysRemaining = 0,
                    canUseCloudSync = false,
                    canExportCsv = false,
                    canUseOfflineBilling = true,
                    bannerText = "Cloud sync & CSV exports paused. Offline billing & backups remain active."
                )
            }
        }
    }

    private fun daysBetweenCeil(nowEpochMs: Long, targetEpochMs: Long): Int {
        val diff = (targetEpochMs - nowEpochMs).coerceAtLeast(0L)
        if (diff == 0L) return 0
        return ((diff + MILLIS_PER_DAY - 1L) / MILLIS_PER_DAY).toInt()
    }
}

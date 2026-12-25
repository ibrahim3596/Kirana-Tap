package com.retailpos.app.domain

enum class SubscriptionPlan(
    val code: String,
    val label: String,
    val pricePaise: Long,
    val intervalLabel: String,
    val isFamilyTier: Boolean,
) {
    Trial("trial", "Free Trial", 0L, "15 days", isFamilyTier = true),
    SoloMonthly99("solo_monthly_99", "Solo Pro", 99_00L, "30 days", isFamilyTier = false),
    SoloAnnual999("solo_annual_999", "Solo Pro", 999_00L, "1 year · Save ₹189", isFamilyTier = false),
    Monthly199("monthly_199", "Family Pro", 199_00L, "30 days", isFamilyTier = true),
    Annual1999("annual_1999", "Family Pro", 1999_00L, "1 year · Save ₹389", isFamilyTier = true);

    companion object {
        fun fromCode(code: String?): SubscriptionPlan =
            entries.firstOrNull { it.code == code } ?: SoloMonthly99
    }
}

enum class EntitlementState {
    Trial,
    Active,
    GracePeriod,
    SoftExpired,
}

data class SubscriptionSnapshot(
    val shopId: String = "",
    val planCode: String = SubscriptionPlan.Trial.code,
    val status: String = "trial",
    val currentPeriodEndEpochMs: Long? = null,
    val graceUntilEpochMs: Long? = null,
    val trialEndsAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = 0L,
)

data class SubscriptionEvaluation(
    val state: EntitlementState,
    val activeTier: SubscriptionPlan = SubscriptionPlan.Trial,
    val daysRemaining: Int,
    val canUseCloudSync: Boolean,
    val canExportCsv: Boolean,
    val canSharePdfBill: Boolean = canExportCsv,
    val canViewProfitAnalytics: Boolean = canExportCsv,
    val canUseSmartScan: Boolean = true,
    val canUseThermalPrinter: Boolean = canUseSmartScan,
    val canUseOfflineBilling: Boolean = true,
    val dailyBillLimit: Int? = null,
    val trialDayNumber: Int? = null,
    val bannerText: String? = null,
)

object SubscriptionPolicy {
    const val MILLIS_PER_DAY = 86_400_000L
    const val TRIAL_DAYS = 15
    const val DEFAULT_TRIAL_MS = TRIAL_DAYS * MILLIS_PER_DAY
    const val DEFAULT_GRACE_MS = 7L * MILLIS_PER_DAY
    const val SOFT_EXPIRED_DAILY_BILL_LIMIT = 15

    fun evaluate(
        snapshot: SubscriptionSnapshot?,
        nowEpochMs: Long,
        localTrialStartedAtEpochMs: Long? = null,
    ): SubscriptionEvaluation {
        val localTrialEnd = localTrialStartedAtEpochMs?.let { saturatingAdd(it, DEFAULT_TRIAL_MS) }

        if (snapshot == null) {
            val effectiveTrialEnd = localTrialEnd ?: saturatingAdd(nowEpochMs, DEFAULT_TRIAL_MS)
            return evaluateTrialWindow(
                trialEnd = effectiveTrialEnd,
                graceEnd = saturatingAdd(effectiveTrialEnd, DEFAULT_GRACE_MS),
                nowEpochMs = nowEpochMs,
            )
        }

        val effectiveNow = maxOf(nowEpochMs, snapshot.updatedAtEpochMs)
        val status = snapshot.status.lowercase()
        val plan = SubscriptionPlan.fromCode(snapshot.planCode)
        val periodEnd = snapshot.currentPeriodEndEpochMs
        val serverTrialEnd = snapshot.trialEndsAtEpochMs
        val effectiveTrialEnd = when {
            localTrialEnd != null && serverTrialEnd != null -> minOf(localTrialEnd, serverTrialEnd)
            serverTrialEnd != null -> serverTrialEnd
            else -> localTrialEnd
        }
        val graceEnd = snapshot.graceUntilEpochMs
            ?: periodEnd?.let { saturatingAdd(it, DEFAULT_GRACE_MS) }
            ?: effectiveTrialEnd?.let { saturatingAdd(it, DEFAULT_GRACE_MS) }
        val isPaidFamilyPlan = plan == SubscriptionPlan.Monthly199 || plan == SubscriptionPlan.Annual1999

        return when {
            status == "active" -> {
                if (periodEnd != null && effectiveNow <= periodEnd) {
                    val days = daysBetweenCeil(effectiveNow, periodEnd)
                    SubscriptionEvaluation(
                        state = EntitlementState.Active,
                        activeTier = plan,
                        daysRemaining = days,
                        canUseCloudSync = isPaidFamilyPlan,
                        canExportCsv = true,
                        canSharePdfBill = true,
                        canViewProfitAnalytics = true,
                        canUseSmartScan = true,
                        canUseThermalPrinter = true,
                        canUseOfflineBilling = true,
                        dailyBillLimit = null,
                        trialDayNumber = null,
                        bannerText = if (days <= 5) {
                            "${plan.label} ends in ${days}d. Renew early to stack days with no auto-debit."
                        } else {
                            null
                        },
                    )
                } else if (graceEnd != null && effectiveNow <= graceEnd) {
                    val days = daysBetweenCeil(effectiveNow, graceEnd)
                    evaluateGrace(
                        plan = plan,
                        days = days,
                        banner = "${plan.label} ended · ${days}d grace left. Exports & sync paused; unlimited billing active.",
                    )
                } else {
                    evaluateSoftExpired(plan)
                }
            }
            (status == "trial" || status == "created") -> {
                if (effectiveTrialEnd == null) {
                    SubscriptionEvaluation(
                        state = EntitlementState.Trial,
                        activeTier = SubscriptionPlan.Trial,
                        daysRemaining = TRIAL_DAYS,
                        canUseCloudSync = true,
                        canExportCsv = true,
                        canSharePdfBill = true,
                        canViewProfitAnalytics = true,
                        canUseSmartScan = true,
                        canUseThermalPrinter = true,
                        canUseOfflineBilling = true,
                        dailyBillLimit = null,
                        trialDayNumber = 1,
                        bannerText = null,
                    )
                } else {
                    evaluateTrialWindow(
                        trialEnd = effectiveTrialEnd,
                        graceEnd = graceEnd ?: saturatingAdd(effectiveTrialEnd, DEFAULT_GRACE_MS),
                        nowEpochMs = effectiveNow,
                    )
                }
            }
            (status == "cancelled" || status == "completed") && periodEnd != null && effectiveNow <= periodEnd -> {
                val days = daysBetweenCeil(effectiveNow, periodEnd)
                SubscriptionEvaluation(
                    state = EntitlementState.Active,
                    activeTier = plan,
                    daysRemaining = days,
                    canUseCloudSync = isPaidFamilyPlan,
                    canExportCsv = true,
                    canSharePdfBill = true,
                    canViewProfitAnalytics = true,
                    canUseSmartScan = true,
                    canUseThermalPrinter = true,
                    canUseOfflineBilling = true,
                    dailyBillLimit = null,
                    trialDayNumber = null,
                    bannerText = null,
                )
            }
            (status == "halted" || status == "past_due" || status == "pending" || status == "grace") &&
                graceEnd != null && effectiveNow <= graceEnd -> {
                val days = daysBetweenCeil(effectiveNow, graceEnd)
                evaluateGrace(
                    plan = plan,
                    days = days,
                    banner = "Renewal needed · ${days}d grace left. Exports & sync paused; unlimited billing active.",
                )
            }
            else -> evaluateSoftExpired(plan)
        }
    }

    private fun saturatingAdd(a: Long, b: Long): Long =
        if (b > 0L && a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b

    private fun evaluateTrialWindow(
        trialEnd: Long,
        graceEnd: Long,
        nowEpochMs: Long,
    ): SubscriptionEvaluation {
        if (nowEpochMs <= trialEnd) {
            val daysLeft = daysBetweenCeil(nowEpochMs, trialEnd).coerceIn(1, TRIAL_DAYS)
            val trialStart = trialEnd - DEFAULT_TRIAL_MS
            val elapsedDays = ((nowEpochMs - trialStart).coerceAtLeast(0L) / MILLIS_PER_DAY).toInt()
            val dayNumber = (elapsedDays + 1).coerceIn(1, TRIAL_DAYS)
            return SubscriptionEvaluation(
                state = EntitlementState.Trial,
                activeTier = SubscriptionPlan.Trial,
                daysRemaining = daysLeft,
                canUseCloudSync = true,
                canExportCsv = true,
                canSharePdfBill = true,
                canViewProfitAnalytics = true,
                canUseSmartScan = true,
                canUseThermalPrinter = true,
                canUseOfflineBilling = true,
                dailyBillLimit = null,
                trialDayNumber = dayNumber,
                bannerText = if (daysLeft <= 3) {
                    "Free trial ends in ${daysLeft}d. Activate Solo or Family Pro to keep exports & sync."
                } else {
                    null
                },
            )
        }
        if (nowEpochMs <= graceEnd) {
            val days = daysBetweenCeil(nowEpochMs, graceEnd)
            return evaluateGrace(
                plan = SubscriptionPlan.Trial,
                days = days,
                banner = "Trial ended · ${days}d grace left. Exports & sync paused; unlimited billing active.",
            )
        }
        return evaluateSoftExpired(SubscriptionPlan.Trial)
    }

    private fun evaluateGrace(
        plan: SubscriptionPlan,
        days: Int,
        banner: String,
    ): SubscriptionEvaluation = SubscriptionEvaluation(
        state = EntitlementState.GracePeriod,
        activeTier = plan,
        daysRemaining = days,
        canUseCloudSync = false,
        canExportCsv = false,
        canSharePdfBill = false,
        canViewProfitAnalytics = false,
        canUseSmartScan = true,
        canUseThermalPrinter = true,
        canUseOfflineBilling = true,
        dailyBillLimit = null,
        trialDayNumber = null,
        bannerText = banner,
    )

    private fun evaluateSoftExpired(plan: SubscriptionPlan): SubscriptionEvaluation =
        SubscriptionEvaluation(
            state = EntitlementState.SoftExpired,
            activeTier = plan,
            daysRemaining = 0,
            canUseCloudSync = false,
            canExportCsv = false,
            canSharePdfBill = false,
            canViewProfitAnalytics = false,
            canUseSmartScan = false,
            canUseThermalPrinter = false,
            canUseOfflineBilling = true,
            dailyBillLimit = SOFT_EXPIRED_DAILY_BILL_LIMIT,
            trialDayNumber = null,
            bannerText = "Free plan ($SOFT_EXPIRED_DAILY_BILL_LIMIT bills/day). Renew Solo or Family Pro for unlimited billing & sync.",
        )

    private fun daysBetweenCeil(nowEpochMs: Long, targetEpochMs: Long): Int {
        val diff = (targetEpochMs - nowEpochMs).coerceAtLeast(0L)
        if (diff == 0L) return 0
        return ((diff + MILLIS_PER_DAY - 1L) / MILLIS_PER_DAY).toInt()
    }
}

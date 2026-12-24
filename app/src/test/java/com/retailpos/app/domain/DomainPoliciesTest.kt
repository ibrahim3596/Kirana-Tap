package com.retailpos.app.domain

import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainPoliciesTest {
    @Test
    fun moneyParsingRoundsHalfUpToIntegerPaiseAndRejectsMalformedInputs() {
        assertEquals(1400L, RetailMoney.parseRupeesToPaise("14"))
        assertEquals(125050L, RetailMoney.parseRupeesToPaise("1,250.5"))
        assertEquals(1013L, RetailMoney.parseRupeesToPaise("10.125"))
        assertEquals(1012L, RetailMoney.parseRupeesToPaise("10.124"))
        assertEquals(0L, RetailMoney.parseRupeesToPaise("0"))

        assertNull(RetailMoney.parseRupeesToPaise(""))
        assertNull(RetailMoney.parseRupeesToPaise("-5"))
        assertNull(RetailMoney.parseRupeesToPaise("12.3.4"))
        assertNull(RetailMoney.parseRupeesToPaise("1e5"))
        assertNull(RetailMoney.parseRupeesToPaise("abc"))

        assertEquals("−₹49.25", RetailMoney.formatPaise(-4925L))
        assertEquals("₹1,250.50", RetailMoney.formatPaise(125050L))
        assertEquals("1250.50", RetailMoney.formatRupeesInput(125050L))
    }

    @Test
    fun unitPrecisionAndBarcodeValidationEnforceDomainRules() {
        assertTrue(RetailUnits.hasValidPrecision("pc", 3.0))
        assertFalse(RetailUnits.hasValidPrecision("pc", 1.5))
        assertTrue(RetailUnits.hasValidPrecision("kg", 1.25))
        assertFalse(RetailUnits.hasValidPrecision("kg", Double.NaN))

        assertTrue(RetailUnits.isValidRetailBarcode("8901058001235"))
        assertTrue(RetailUnits.isValidRetailBarcode("12345670"))
        assertFalse(RetailUnits.isValidRetailBarcode("8901058001234"))
        assertFalse(RetailUnits.isValidRetailBarcode("upi://pay?pa=shop@upi"))
        assertFalse(RetailUnits.isValidRetailBarcode("12345"))
        assertEquals("9876543210", RetailUnits.normalizePhone10Digits("+91 98765-43210"))
        assertNull(RetailUnits.normalizePhone10Digits("98765"))
    }

    @Test
    fun movingAverageCostUpdatesCorrectlyAndHandlesZeroPriorStock() {
        // 10 units @ ₹10.00 (1000 paise) + 10 units @ total ₹150.00 (15000 paise) = 25000 / 20 = 1250 paise
        assertEquals(
            1250L,
            RetailCosting.movingAverageUnitCostPaise(
                currentStock = 10.0,
                currentUnitCostPaise = 1000L,
                addedQuantity = 10.0,
                totalBatchCostPaise = 15000L
            )
        )
        // Fractional half-up rounding: 1 pc @ 1000 + 2 pc @ 2001 = 3001 / 3 = 1000.33 -> 1000 paise
        assertEquals(
            1000L,
            RetailCosting.movingAverageUnitCostPaise(1.0, 1000L, 2.0, 2001L)
        )
        // Zero/empty stock ignores stale valuation
        assertEquals(
            600L,
            RetailCosting.movingAverageUnitCostPaise(0.0, 9999L, 5.0, 3000L)
        )
    }

    @Test
    fun billTotalsAndReturnsAllocateDiscountsAndPreserveUnknownCostCoverage() {
        val lines = listOf(
            SaleLineSnapshot("p1", "Maggi", 2.0, "pc", 1400L, 1050L, costKnown = true),
            SaleLineSnapshot("pX", "Unknown", 1.0, "pc", 2200L, 0L, costKnown = false)
        )
        // Subtotal = 2800 + 2200 = 5000. Discount = 500 (10%).
        // Known margin = 700, known sales = 2800 -> known discount share = 280 -> known profit = 420.
        val totals = RetailCosting.computeBillTotals(lines, requestedDiscountPaise = 500L)
        assertEquals(5000L, totals.subtotalPaise)
        assertEquals(500L, totals.discountPaise)
        assertEquals(4500L, totals.totalPaise)
        assertEquals(420L, totals.profitPaise)
        assertEquals(50, totals.costCoveragePercent)

        // Returning 1 Maggi (1400 gross - 10% share 140 = 1260 refund) reverses 1260 - 1050 = 210 margin
        val refund = RetailCosting.previewReturnRefundPaise(lines, 500L, "p1", 1.0)
        assertEquals(1260L, refund)
        assertEquals(210L, RetailCosting.returnedKnownMarginPaise(lines[0], 1.0, refund))
    }

    @Test
    fun domainPackageContainsNoAndroidOrComposeImports() {
        val candidates = listOf(
            File("src/main/java/com/retailpos/app/domain"),
            File("app/src/main/java/com/retailpos/app/domain")
        )
        val domainDir = candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate domain directory from ${File(".").absolutePath}")
        val files = domainDir.listFiles { file -> file.extension == "kt" }.orEmpty()
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val forbidden = file.readLines().filter { line ->
                val trimmed = line.trim()
                trimmed.startsWith("import android.") || trimmed.startsWith("import androidx.")
            }
            assertTrue("${file.name} must not depend on Android/AndroidX: $forbidden", forbidden.isEmpty())
        }
    }

    @Test
    fun retailTimeCategorizesTodayAndWeekCorrectly() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = 1_764_650_000_000L // fixed timestamp
        val startToday = RetailTime.startOfTodayEpochMs(zone, now)
        assertEquals("Today", RetailTime.dateBucketLabel(startToday + 60_000L, zone, now))
        assertEquals("Yesterday", RetailTime.dateBucketLabel(startToday - 60_000L, zone, now))
        assertTrue(RetailTime.isInPeriod(startToday - 3 * 86_400_000L, ReportPeriod.Week, zone, now))
        assertFalse(RetailTime.isInPeriod(startToday - 10 * 86_400_000L, ReportPeriod.Week, zone, now))
        assertTrue(RetailTime.isInPeriod(startToday - 10 * 86_400_000L, ReportPeriod.AllTime, zone, now))
    }

    @Test
    fun lineTotalPaisePrecisionAvoidsIeee754Drift() {
        // 0.333 kg * ₹30.00 (3000 paise) = 999 paise
        assertEquals(999L, RetailMoney.lineTotalPaise(3000L, 0.333))
        // 0.25 kg * ₹45.50 (4550 paise) = 1137.5 -> 1138 paise (half-up)
        assertEquals(1138L, RetailMoney.lineTotalPaise(4550L, 0.25))
        // 19.99 rupees -> 1999 paise without float drift
        assertEquals(1999L, RetailMoney.parseRupeesToPaise("19.99"))
    }

    @Test
    fun udhaarAgingPolicyClassifiesSettledCurrentOverdueAndCriticalBuckets() {
        val dayMs = 86_400_000L
        val now = 1_764_650_000_000L

        val settled = UdhaarAgingPolicy.evaluate(0L, now - 40 * dayMs, now)
        assertEquals(UdhaarAgingBucket.Settled, settled.bucket)
        assertEquals(0, settled.overdueDays)
        assertEquals("", settled.label)

        val unknownEpoch = UdhaarAgingPolicy.evaluate(5000L, null, now)
        assertEquals(UdhaarAgingBucket.Current, unknownEpoch.bucket)
        assertEquals("Due today", unknownEpoch.label)

        val today = UdhaarAgingPolicy.evaluate(5000L, now - 10_000L, now)
        assertEquals(UdhaarAgingBucket.Current, today.bucket)
        assertEquals(0, today.overdueDays)
        assertEquals("Due today", today.label)

        val day7 = UdhaarAgingPolicy.evaluate(5000L, now - 7 * dayMs, now)
        assertEquals(UdhaarAgingBucket.Current, day7.bucket)
        assertEquals(7, day7.overdueDays)
        assertEquals("Due · 7d", day7.label)

        val day8 = UdhaarAgingPolicy.evaluate(5000L, now - 8 * dayMs, now)
        assertEquals(UdhaarAgingBucket.Overdue, day8.bucket)
        assertEquals(8, day8.overdueDays)
        assertEquals("Overdue · 8d", day8.label)

        val day30 = UdhaarAgingPolicy.evaluate(5000L, now - 30 * dayMs, now)
        assertEquals(UdhaarAgingBucket.Overdue, day30.bucket)
        assertEquals("Overdue · 30d", day30.label)

        val day31 = UdhaarAgingPolicy.evaluate(5000L, now - 31 * dayMs, now)
        assertEquals(UdhaarAgingBucket.Critical30Plus, day31.bucket)
        assertEquals(31, day31.overdueDays)
        assertEquals("30d+ overdue · 31d", day31.label)
    }

    @Test
    fun subscriptionPolicyEvaluatesTrialActiveGraceAndSoftExpiredWithoutBlockingOfflineBilling() {
        val dayMs = 86_400_000L
        val now = 1_764_650_000_000L

        val trialOk = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(status = "trial", trialEndsAtEpochMs = now + 10 * dayMs),
            now
        )
        assertEquals(EntitlementState.Trial, trialOk.state)
        assertTrue(trialOk.canUseCloudSync && trialOk.canExportCsv && trialOk.canSharePdfBill && trialOk.canViewProfitAnalytics)
        assertTrue(trialOk.canUseSmartScan && trialOk.canUseThermalPrinter && trialOk.canUseOfflineBilling)
        assertNull(trialOk.dailyBillLimit)
        assertNull(trialOk.bannerText)

        // Solo Pro unlocks billing, scan, thermal, CSV, PDF, analytics — keeps cloud sync false.
        val soloActive = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(
                planCode = SubscriptionPlan.SoloMonthly99.code,
                status = "active",
                currentPeriodEndEpochMs = now + 20 * dayMs
            ),
            now
        )
        assertEquals(EntitlementState.Active, soloActive.state)
        assertEquals(SubscriptionPlan.SoloMonthly99, soloActive.activeTier)
        assertFalse(soloActive.canUseCloudSync)
        assertTrue(soloActive.canExportCsv && soloActive.canSharePdfBill && soloActive.canViewProfitAnalytics)
        assertTrue(soloActive.canUseSmartScan && soloActive.canUseThermalPrinter && soloActive.canUseOfflineBilling)
        assertNull(soloActive.dailyBillLimit)

        val soloAnnual = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(
                planCode = SubscriptionPlan.SoloAnnual999.code,
                status = "active",
                currentPeriodEndEpochMs = now + 300 * dayMs
            ),
            now
        )
        assertEquals(EntitlementState.Active, soloAnnual.state)
        assertFalse(soloAnnual.canUseCloudSync)
        assertTrue(soloAnnual.canExportCsv)

        // Family Pro unlocks everything including cloud sync.
        val familyActive = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(
                planCode = SubscriptionPlan.Monthly199.code,
                status = "active",
                currentPeriodEndEpochMs = now + 20 * dayMs
            ),
            now
        )
        assertEquals(EntitlementState.Active, familyActive.state)
        assertTrue(familyActive.canUseCloudSync && familyActive.canExportCsv && familyActive.canUseOfflineBilling)
        assertNull(familyActive.bannerText)

        // Grace period pauses CSV/PDF/analytics/cloud sync, keeps unlimited billing, Smart Scan, thermal.
        val grace = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(
                planCode = SubscriptionPlan.Monthly199.code,
                status = "halted",
                currentPeriodEndEpochMs = now - 2 * dayMs,
                graceUntilEpochMs = now + 5 * dayMs
            ),
            now
        )
        assertEquals(EntitlementState.GracePeriod, grace.state)
        assertEquals(5, grace.daysRemaining)
        assertFalse(grace.canUseCloudSync)
        assertFalse(grace.canExportCsv)
        assertFalse(grace.canSharePdfBill)
        assertFalse(grace.canViewProfitAnalytics)
        assertTrue(grace.canUseSmartScan && grace.canUseThermalPrinter && grace.canUseOfflineBilling)
        assertNull(grace.dailyBillLimit)

        // SoftExpired caps at 15 bills/day and pauses Smart Scan + Thermal Print.
        val softExpired = SubscriptionPolicy.evaluate(
            SubscriptionSnapshot(
                planCode = SubscriptionPlan.Monthly199.code,
                status = "halted",
                currentPeriodEndEpochMs = now - 10 * dayMs,
                graceUntilEpochMs = now - 3 * dayMs
            ),
            now
        )
        assertEquals(EntitlementState.SoftExpired, softExpired.state)
        assertFalse(softExpired.canUseCloudSync)
        assertFalse(softExpired.canExportCsv)
        assertFalse(softExpired.canUseSmartScan)
        assertFalse(softExpired.canUseThermalPrinter)
        assertEquals(15, softExpired.dailyBillLimit)
        assertTrue(softExpired.canUseOfflineBilling)
    }

    @Test
    fun subscriptionPolicyLocalTrialCountdownAndReconciliationWorkCorrectly() {
        val dayMs = 86_400_000L
        val installTime = 1_760_000_000_000L

        // Day 1 (just installed)
        val day1 = SubscriptionPolicy.evaluate(null, installTime + 1_000L, localTrialStartedAtEpochMs = installTime)
        assertEquals(EntitlementState.Trial, day1.state)
        assertEquals(1, day1.trialDayNumber)
        assertEquals(15, day1.daysRemaining)
        assertNull(day1.bannerText)

        // Day 3 (2 full days elapsed -> 13d remaining)
        val day3 = SubscriptionPolicy.evaluate(null, installTime + 2 * dayMs + 3_600_000L, localTrialStartedAtEpochMs = installTime)
        assertEquals(EntitlementState.Trial, day3.state)
        assertEquals(3, day3.trialDayNumber)
        assertEquals(13, day3.daysRemaining)

        // Day 15 (14 full days elapsed -> 1d left, banner shown)
        val day15 = SubscriptionPolicy.evaluate(null, installTime + 14 * dayMs + 3_600_000L, localTrialStartedAtEpochMs = installTime)
        assertEquals(EntitlementState.Trial, day15.state)
        assertEquals(15, day15.trialDayNumber)
        assertEquals(1, day15.daysRemaining)
        assertTrue(day15.bannerText != null)

        // Day 16 -> Grace period (unlimited bills, CSV/Cloud paused)
        val day16 = SubscriptionPolicy.evaluate(null, installTime + 15 * dayMs + 3_600_000L, localTrialStartedAtEpochMs = installTime)
        assertEquals(EntitlementState.GracePeriod, day16.state)
        assertFalse(day16.canUseCloudSync)
        assertFalse(day16.canExportCsv)
        assertNull(day16.dailyBillLimit)
        assertTrue(day16.canUseSmartScan && day16.canUseThermalPrinter)

        // Day 23 -> SoftExpired (15-bill cap, Smart Scan/Thermal paused)
        val day23 = SubscriptionPolicy.evaluate(null, installTime + 22 * dayMs + 3_600_000L, localTrialStartedAtEpochMs = installTime)
        assertEquals(EntitlementState.SoftExpired, day23.state)
        assertEquals(15, day23.dailyBillLimit)
        assertFalse(day23.canUseSmartScan)
        assertFalse(day23.canUseThermalPrinter)

        // Reconciling local trial vs later server trial_ends_at uses the earlier timestamp
        val laterServerTrial = SubscriptionSnapshot(
            status = "trial",
            trialEndsAtEpochMs = installTime + 30 * dayMs,
        )
        val reconciled = SubscriptionPolicy.evaluate(
            laterServerTrial,
            nowEpochMs = installTime + 16 * dayMs,
            localTrialStartedAtEpochMs = installTime,
        )
        assertEquals(EntitlementState.GracePeriod, reconciled.state)
    }

    @Test
    fun moneyPoliciesAvoidLongOverflowAndDoubleFallbackAndCapPartialReturnRefunds() {
        // Extreme subtraction must not wrap negative via Long overflow
        assertEquals(Long.MAX_VALUE, RetailMoney.lineMarginPaise(Long.MAX_VALUE, -10L, 1.0))
        assertEquals(Long.MIN_VALUE, RetailMoney.lineMarginPaise(Long.MIN_VALUE, 10L, 1.0))
        // Extreme multiplication clamps cleanly to Long bounds
        assertEquals(Long.MAX_VALUE, RetailMoney.lineTotalPaise(Long.MAX_VALUE, 2.0))
        assertEquals(Long.MIN_VALUE, RetailMoney.lineTotalPaise(Long.MIN_VALUE, 2.0))
        // Exact decimal precision preserved
        assertEquals(999L, RetailMoney.lineMarginPaise(4000L, 1000L, 0.333))

        // costCoveragePercent rounds rather than truncating (2 / 3 = 66.67% -> 67)
        val threeLines = listOf(
            SaleLineSnapshot("p1", "A", 1.0, "pc", 1000L, 500L, costKnown = true),
            SaleLineSnapshot("p2", "B", 1.0, "pc", 1000L, 500L, costKnown = true),
            SaleLineSnapshot("p3", "C", 1.0, "pc", 1000L, 0L, costKnown = false),
        )
        assertEquals(67, RetailCosting.computeBillTotals(threeLines, 0L).costCoveragePercent)

        // Cumulative partial-return refund cap: bill total = 3000 - 100 = 2900
        val cappedRefund = RetailCosting.previewReturnRefundPaise(
            lines = threeLines,
            billDiscountPaise = 100L,
            targetProductId = "p3",
            returnQuantity = 1.0,
            alreadyRefundedPaise = 2000L,
        )
        assertEquals(900L, cappedRefund)
        val zeroRefund = RetailCosting.previewReturnRefundPaise(
            lines = threeLines,
            billDiscountPaise = 100L,
            targetProductId = "p3",
            returnQuantity = 1.0,
            alreadyRefundedPaise = 2900L,
        )
        assertEquals(0L, zeroRefund)
    }

    @Test
    fun activeSubscriptionPastPeriodEndTransitionsToGraceThenExpiredWithOfflineBillingEnabled() {
        val dayMs = 86_400_000L
        val periodEnd = 100L * dayMs
        val graceEnd = periodEnd + 7L * dayMs
        val snapshot = SubscriptionSnapshot(
            shopId = "shop-1",
            planCode = SubscriptionPlan.Monthly199.code,
            status = "active",
            currentPeriodEndEpochMs = periodEnd,
            graceUntilEpochMs = graceEnd,
        )

        val stillActive = SubscriptionPolicy.evaluate(snapshot, periodEnd)
        assertEquals(EntitlementState.Active, stillActive.state)
        assertTrue(stillActive.canUseCloudSync)
        assertTrue(stillActive.canExportCsv)
        assertTrue(stillActive.canUseOfflineBilling)

        val inGrace = SubscriptionPolicy.evaluate(snapshot, periodEnd + 2L * dayMs)
        assertEquals(EntitlementState.GracePeriod, inGrace.state)
        assertEquals(5, inGrace.daysRemaining)
        assertFalse(inGrace.canUseCloudSync)
        assertFalse(inGrace.canExportCsv)
        assertTrue(inGrace.canUseSmartScan)
        assertTrue(inGrace.canUseThermalPrinter)
        assertNull(inGrace.dailyBillLimit)
        assertTrue(inGrace.canUseOfflineBilling)

        val expired = SubscriptionPolicy.evaluate(snapshot, graceEnd + 1L)
        assertEquals(EntitlementState.SoftExpired, expired.state)
        assertEquals(0, expired.daysRemaining)
        assertFalse(expired.canUseCloudSync)
        assertFalse(expired.canExportCsv)
        assertFalse(expired.canUseSmartScan)
        assertFalse(expired.canUseThermalPrinter)
        assertEquals(15, expired.dailyBillLimit)
        assertTrue(expired.canUseOfflineBilling)
    }

    @Test
    fun quantityFromAmountPaiseComputesPreciseLooseQuantity() {
        // ₹50 (5000 paise) at ₹98/kg (9800 paise) = 0.510204... -> 0.510 kg
        assertEquals(0.51, RetailMoney.quantityFromAmountPaise(5000L, 9800L)!!, 0.00001)
        // ₹100 at ₹40/L = 2.5 L
        assertEquals(2.5, RetailMoney.quantityFromAmountPaise(10000L, 4000L)!!, 0.00001)
        // Minimum clamp to 0.001
        assertEquals(0.001, RetailMoney.quantityFromAmountPaise(1L, 50000L)!!, 0.00001)
        // Invalid inputs return null
        assertEquals(null, RetailMoney.quantityFromAmountPaise(0L, 9800L))
        assertEquals(null, RetailMoney.quantityFromAmountPaise(5000L, 0L))
    }

    @Test
    fun additiveLooseQuantityAndAdjustDeltaAvoidFloatDrift() {
        assertEquals(3.25, RetailUnits.addLooseQuantity(3.0, 0.25), 0.0)
        assertEquals(0.3, RetailUnits.addLooseQuantity(0.1, 0.2), 0.0)
        assertEquals(-1.0, RetailUnits.adjustDelta(3.0, 4.0), 0.0)
        assertEquals(0.25, RetailUnits.adjustDelta(1.25, 1.0), 0.0)
        assertEquals(-0.1, RetailUnits.adjustDelta(0.2, 0.3), 0.0)
    }
}

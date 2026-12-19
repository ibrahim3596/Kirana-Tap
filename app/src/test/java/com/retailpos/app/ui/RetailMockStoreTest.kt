package com.retailpos.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetailMockStoreTest {

    @Test
    fun receivingBarcodeStockUsesWeightedAverageCost() {
        val store = RetailMockStore()
        val product = requireNotNull(store.product("p2"))

        assertTrue(store.receiveStockBatch(product.id, quantity = 2.0, totalPurchaseCostPaise = 48_000L))

        val updated = requireNotNull(store.product(product.id))
        assertEquals(5.0, updated.stock, 0.0001)
        assertEquals(24_120L, updated.unitCostPaise)
        assertEquals("Stock received", store.movements.first().description)
    }

    @Test
    fun looseItemUsesTotalPurchaseCostToDeriveUnitCost() {
        val store = RetailMockStore()

        val item = requireNotNull(
            store.addLooseProduct(
                name = "Sugar",
                unit = "kg",
                quantity = 10.0,
                totalPurchaseCostPaise = 500_000L,
                sellingPricePaise = 60_000L
            )
        )

        assertTrue(item.isLoose)
        assertEquals(50_000L, item.unitCostPaise)
        assertEquals(10.0, item.stock, 0.0001)
        assertNull(store.productByBarcode(""))

    }

    @Test
    fun setCartQuantityInsertsMissingLooseItemIntoCart() {
        val store = RetailMockStore()
        val looseItem = requireNotNull(
            store.addLooseProduct(
                name = "Toor Dal Loose",
                unit = "kg",
                quantity = 0.75,
                totalPurchaseCostPaise = 7_500L,
                sellingPricePaise = 12_000L
            )
        )

        assertTrue(store.cart.none { it.productId == looseItem.id })
        assertTrue(store.setCartQuantity(looseItem.id, 0.5))
        val line = store.cart.single { it.productId == looseItem.id }
        assertEquals(0.5, line.quantity, 0.0001)
        assertEquals(6_000L, store.cartSubtotalPaise())
        assertFalse(store.setCartQuantity(looseItem.id, 1.0))
        assertEquals(0.5, store.cart.single { it.productId == looseItem.id }.quantity, 0.0001)
    }

    @Test
    fun unknownBarcodeCanBeSoldThenCompletedAndBackfillsHistoricalCost() {
        val store = RetailMockStore()
        val item = requireNotNull(
            store.createPendingBarcodeProduct(
                name = "Good Day Biscuits",
                barcode = "8900000009879",
                sellingPricePaise = 3_000L
            )
        )

        assertNull(store.productByBarcode(item.barcode))
        assertTrue(store.addToCart(item.id))
        val sale = requireNotNull(store.completeDemoSale("Cash"))
        assertFalse(sale.lines.single().costKnown)
        assertEquals(0, store.knownCostCoveragePercent(listOf(sale)))
        assertEquals(0.0, requireNotNull(store.product(item.id)).stock, 0.0001)

        val samePendingProduct = requireNotNull(store.pendingProductByBarcode(item.barcode))
        assertEquals(item.id, samePendingProduct.id)
        assertTrue(store.addToCart(samePendingProduct.id))
        val secondSale = requireNotNull(store.completeDemoSale("Cash"))
        assertEquals(item.id, secondSale.lines.single().productId)
        assertFalse(secondSale.lines.single().costKnown)
        assertEquals(1, store.pendingProducts().count { it.barcode == item.barcode })

        assertTrue(store.completePendingProduct(item.id, purchasePricePerPiecePaise = 1_700L, remainingStock = 5.0))

        val updatedSale = requireNotNull(store.bill(sale.id))
        val updatedSecondSale = requireNotNull(store.bill(secondSale.id))
        assertTrue(updatedSecondSale.lines.single().costKnown)
        assertTrue(updatedSale.lines.single().costKnown)
        assertEquals(100, store.knownCostCoveragePercent(listOf(updatedSale, updatedSecondSale)))
        assertEquals(1_700L, updatedSale.lines.single().unitCostPaise)
        assertEquals(1_300L, store.grossProfitPaise(listOf(updatedSale)))
        assertEquals(5.0, requireNotNull(store.productByBarcode(item.barcode)).stock, 0.0001)
        assertTrue(store.pendingProducts().isEmpty())
    }

    @Test
    fun paidCreditBillSettlesBalanceOnlyOnce() {
        val store = RetailMockStore()
        val customer = requireNotNull(store.customer("c1"))

        assertTrue(customer.balancePaise > 0L)
        val collectionsBefore = store.collectionsReceivedPaise("Today")
        assertTrue(store.markCreditBillPaid("b3"))
        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertEquals(collectionsBefore + 25_300L, store.collectionsReceivedPaise("Today"))
        assertFalse(store.markCreditBillPaid("b3"))
        assertTrue(store.paidCreditBillIds.contains("b3"))
        assertTrue(store.customerEntries.any { it.customerId == "c1" && it.kind == "Collection" })
    }

    @Test
    fun fullCustomerCollectionMarksOutstandingCreditOrdersPaid() {
        val store = RetailMockStore()
        val balance = requireNotNull(store.customer("c1")).balancePaise
        assertFalse("b3" in store.paidCreditBillIds)

        assertTrue(store.collectPayment("c1", 5_000L))
        assertEquals(balance - 5_000L, requireNotNull(store.customer("c1")).balancePaise)
        assertFalse("b3" in store.paidCreditBillIds)
        assertEquals(5_000L, store.collectionsReceivedPaise("Today"))

        assertTrue(store.collectPayment("c1", balance - 5_000L))
        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertTrue("b3" in store.paidCreditBillIds)
        assertEquals(balance, store.collectionsReceivedPaise("Today"))
    }
    @Test
    fun creditReturnsAreCumulativeAndReduceCustomerBalance() {
        val store = RetailMockStore()
        val product = requireNotNull(store.product("p4"))
        val originalStock = product.stock

        assertTrue(store.recordDemoReturn("b3", "p4", 0.25, "Customer returned item", "Udhaar reduction"))
        assertEquals(12_000L, store.returns.first().refundPaise)
        assertEquals(13_300L, requireNotNull(store.customer("c1")).balancePaise)
        assertEquals(originalStock + 0.25, requireNotNull(store.product("p4")).stock, 0.0001)

        assertTrue(store.recordDemoReturn("b3", "p4", 0.25, "Customer returned item", "Udhaar reduction"))
        assertFalse(store.recordDemoReturn("b3", "p4", 0.01, "Customer returned item", "Udhaar reduction"))
        assertEquals(1_300L, requireNotNull(store.customer("c1")).balancePaise)
        assertEquals(2_200L, store.grossProfitPaise(listOf(requireNotNull(store.bill("b3")))))
    }

    @Test
    fun billDiscountIsReflectedInReturnRefundNetSalesAndProfit() {
        val store = RetailMockStore()
        val product = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Test Biscuits",
                brand = "Test",
                barcode = "999000000007",
                unit = "pc",
                sellingPricePaise = 1_400L,
                unitCostPaise = 1_050L,
                stock = 10.0,
                lowStockAt = 1.0,
                image = "📦"
            )
        )
        assertTrue(store.addToCart(product.id))
        assertTrue(store.setBillDiscountPaise(200L))
        val sale = requireNotNull(store.completeDemoSale("Cash"))

        assertEquals(1_200L, sale.totalPaise)
        assertEquals(150L, store.grossProfitPaise(listOf(sale)))

        assertTrue(store.recordDemoReturn(sale.id, product.id, 0.5, "Customer returned item", "Cash"))

        assertEquals(600L, store.returns.first().refundPaise)
        assertEquals(600L, store.netSalesPaise(listOf(sale)))
        assertEquals(75L, store.grossProfitPaise(listOf(sale)))
        assertEquals(600L, store.paymentTotalPaise(listOf(sale), "Cash"))
        val expensesBefore = store.expenses.sumOf { it.amountPaise }
        assertTrue(store.addExpense("Electricity", "Utilities", 5_000L))
        val expensesAfter = store.expenses.sumOf { it.amountPaise }
        assertEquals(5_000L, expensesAfter - expensesBefore)
        assertEquals(-4_925L, store.grossProfitPaise(listOf(sale)) - (expensesAfter - expensesBefore))
        val best = store.bestSellerDetails().first { it.product.id == product.id }
        assertEquals(0.5, best.quantity, 0.0001)
        assertEquals(600L, best.revenuePaise)
        assertEquals(75L, best.profitPaise)
    }
    @Test
    fun customerCreditCanBeResolvedByMobileWithoutDuplicates() {
        val store = RetailMockStore()

        val created = requireNotNull(store.getOrCreateCustomerByPhone("+91 90000 12345", "Walk-in"))
        val countAfterCreate = store.customers.size
        val existing = requireNotNull(store.getOrCreateCustomerByPhone("9000012345", "Different name"))

        assertEquals(created.id, existing.id)
        assertEquals(countAfterCreate, store.customers.size)
        assertNull(store.getOrCreateCustomerByPhone("12345"))
    }

    @Test
    fun joiningCodeIsSixDigitsButPrototypeDoesNotGrantUnverifiedAccess() {
        val store = RetailMockStore()
        val code = store.makeJoiningCode()

        assertEquals(6, code.length)
        assertTrue(code.all(Char::isDigit))
        assertFalse(store.joinShop(code))
        assertNull(store.joinedShopCode)
        assertFalse(store.setupComplete)
        assertFalse(store.joinShop("12345"))
        assertFalse(store.joinShop("12A456"))
        assertNull(store.joinedShopCode)
        assertFalse(store.setupComplete)
    }

    @Test
    fun updatingProductSellingPriceChangesFutureBillsNotHistoricalBills() {
        val store = RetailMockStore()
        val product = requireNotNull(store.product("p1"))
        val originalPrice = product.sellingPricePaise

        assertTrue(store.addToCart(product.id))
        val previousBill = requireNotNull(store.completeDemoSale("Cash"))
        assertTrue(store.updateProductSellingPrice(product.id, 1_750L))

        assertEquals(originalPrice, requireNotNull(store.bill(previousBill.id)).lines.single().unitPricePaise)
        assertTrue(store.addToCart(product.id))
        val futureBill = requireNotNull(store.completeDemoSale("Cash"))
        assertEquals(1_750L, futureBill.lines.single().unitPricePaise)
    }
    @Test
    fun expenseKeepsSelectedPaymentMethodAndRejectsUnknownMethod() {
        val store = RetailMockStore()
        val startingCount = store.expenses.size

        assertTrue(store.addExpense("Electricity", "Utilities", 12_500L, "UPI"))
        assertEquals(startingCount + 1, store.expenses.size)
        assertEquals("UPI", store.expenses.first().paymentMethod)
        assertFalse(store.addExpense("Invalid", "Other", 500L, "Cheque"))
    }
    @Test
    fun combinedDailyShopJourneyKeepsStockCreditCollectionsAndReportsAligned() {
        val store = RetailMockStore()
        val barcodeItem = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Tea Biscuits",
                brand = "Test Brand",
                barcode = "9990001234560",
                unit = "pc",
                sellingPricePaise = 2_000L,
                unitCostPaise = 1_200L,
                stock = 10.0,
                lowStockAt = 2.0,
                image = "📦"
            )
        )
        val looseItem = requireNotNull(
            store.addLooseProduct(
                name = "Sugar",
                unit = "kg",
                quantity = 5.0,
                totalPurchaseCostPaise = 1_500L,
                sellingPricePaise = 2_000L
            )
        )

        assertTrue(store.addToCart(barcodeItem.id))
        assertTrue(store.addToCart(looseItem.id))
        assertTrue(store.setCartQuantity(looseItem.id, 1.5))
        val cashSale = requireNotNull(store.completeDemoSale("Cash"))
        assertEquals(1L, cashSale.lines.first { it.productId == barcodeItem.id }.quantity.toLong())
        assertEquals(1.5, cashSale.lines.first { it.productId == looseItem.id }.quantity, 0.0001)
        assertEquals(9.0, requireNotNull(store.product(barcodeItem.id)).stock, 0.0001)
        assertEquals(3.5, requireNotNull(store.product(looseItem.id)).stock, 0.0001)

        val customer = requireNotNull(store.getOrCreateCustomerByPhone("9000012345", "Walk-in"))
        assertTrue(store.addToCart(barcodeItem.id))
        assertTrue(store.setBillDiscountPaise(200L))
        val creditSale = requireNotNull(store.completeDemoSale("Udhaar", customer.id))
        assertEquals(1_800L, creditSale.totalPaise)
        assertEquals(1_800L, requireNotNull(store.customer(customer.id)).balancePaise)
        val collectedBefore = store.collectionsReceivedPaise("Today")
        assertTrue(store.markCreditBillPaid(creditSale.id))
        assertEquals(0L, requireNotNull(store.customer(customer.id)).balancePaise)
        assertEquals(collectedBefore + 1_800L, store.collectionsReceivedPaise("Today"))

        val periodBills = store.bills.filter { it.dateLabel == "Today" }
        assertEquals(periodBills.sumOf { it.totalPaise }, store.netSalesPaise(periodBills))
        assertEquals(100, store.knownCostCoveragePercent(periodBills))
        assertTrue(store.bestSellerDetails().any { it.product.id == barcodeItem.id && it.quantity >= 2.0 })
        assertTrue(store.bestSellerDetails().any { it.product.id == looseItem.id && it.quantity == 1.5 })
    }
    @Test
    fun scannedOutOfStockProductShowsNoticeAndDoesNotChangeCart() {
        val store = RetailMockStore()
        val product = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Out of stock tea",
                brand = "Sample",
                barcode = "9990000000005",
                unit = "pc",
                sellingPricePaise = 1_500L,
                unitCostPaise = 1_000L,
                stock = 0.0,
                lowStockAt = 1.0,
                image = "📦"
            )
        )

        assertFalse(store.addScannedProductToCart(product.id))
        assertTrue(store.cart.none { it.productId == product.id })
        assertTrue(store.sellNotice.orEmpty().contains("Not enough stock"))
        assertTrue(store.sellNotice.orEmpty().contains("0 pc"))

        assertTrue(store.addScannedProductToCart("p1"))
        assertNull(store.sellNotice)
    }
    @Test
    fun fullCreditReturnSettlesCustomerBalanceAndMarksCreditOrderPaid() {
        val store = RetailMockStore()
        val product = requireNotNull(store.product("p4"))
        assertEquals(25_300L, requireNotNull(store.customer("c1")).balancePaise)
        assertFalse("b3" in store.paidCreditBillIds)

        assertTrue(store.recordDemoReturn("b3", "p4", 0.5, "Customer returned item", "Udhaar reduction"))
        assertTrue(store.recordDemoReturn("b3", "p7", 2.0, "Customer returned item", "Udhaar reduction"))

        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertTrue("b3" in store.paidCreditBillIds)
        assertEquals(product.stock + 0.5, requireNotNull(store.product("p4")).stock, 0.0001)
    }
    @Test
    fun paidCreditBillAllowsCashOrUpiRefundWithoutChangingSettledBalance() {
        val store = RetailMockStore()
        val originalStock = requireNotNull(store.product("p4")).stock

        assertTrue(store.markCreditBillPaid("b3"))
        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertFalse(store.recordDemoReturn("b3", "p4", 0.25, "Customer returned item", "Udhaar reduction"))
        assertTrue(store.recordDemoReturn("b3", "p4", 0.25, "Customer returned item", "Cash"))

        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertEquals(originalStock + 0.25, requireNotNull(store.product("p4")).stock, 0.0001)
        assertEquals("Cash", store.returns.first().refundMethod)
    }
    @Test
    fun fractionalQuantityLineTotalsUseTheSamePaiseRoundingAsCheckout() {
        val store = RetailMockStore()
        val product = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Loose lentils",
                brand = "Loose",
                barcode = "",
                unit = "kg",
                sellingPricePaise = 1_001L,
                unitCostPaise = 500L,
                stock = 3.0,
                lowStockAt = 0.5,
                image = "⚖️"
            )
        )

        assertTrue(store.addToCart(product.id))
        assertTrue(store.setCartQuantity(product.id, 1.5))
        assertEquals(1_502L, store.cartSubtotalPaise())
    }
    @Test
    fun duplicateBarcodeCannotCreateAnotherActiveProduct() {
        val store = RetailMockStore()
        val existing = requireNotNull(store.productByBarcode("8901058001234"))

        val duplicate = store.saveProduct(
            id = null,
            name = "Duplicate noodles",
            brand = "Other",
            barcode = existing.barcode,
            unit = "pc",
            sellingPricePaise = 1_500L,
            unitCostPaise = 1_000L,
            stock = 5.0,
            lowStockAt = 1.0,
            image = "📦"
        )

        assertNull(duplicate)
        assertEquals(existing.id, store.productByBarcode(existing.barcode)?.id)
    }
    @Test
    fun orderPaidActionSettlingCustomerBalanceMarksAllCustomerCreditOrdersPaid() {
        val store = RetailMockStore()
        val product = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Credit test item",
                brand = "Sample",
                barcode = "9990000000005",
                unit = "pc",
                sellingPricePaise = 10_000L,
                unitCostPaise = 5_000L,
                stock = 5.0,
                lowStockAt = 1.0,
                image = "📦"
            )
        )
        assertTrue(store.addToCart(product.id))
        val firstSale = requireNotNull(store.completeDemoSale("Udhaar", "c1"))
        assertTrue(store.addToCart(product.id))
        val secondSale = requireNotNull(store.completeDemoSale("Udhaar", "c1"))
        assertEquals(45_300L, requireNotNull(store.customer("c1")).balancePaise)

        assertTrue(store.collectPayment("c1", 35_300L, "UPI"))
        assertEquals(10_000L, requireNotNull(store.customer("c1")).balancePaise)
        assertTrue("b3" in store.paidCreditBillIds)
        assertTrue(firstSale.id in store.paidCreditBillIds)
        assertFalse(secondSale.id in store.paidCreditBillIds)
        assertTrue(store.customerEntries.first().title.contains("UPI"))

        assertTrue(store.markCreditBillPaid(secondSale.id))

        assertEquals(0L, requireNotNull(store.customer("c1")).balancePaise)
        assertTrue(firstSale.id in store.paidCreditBillIds)
        assertTrue(secondSale.id in store.paidCreditBillIds)
        assertTrue("b3" in store.paidCreditBillIds)
    }
    @Test
    fun bestSellerDetailsCanBeScopedToTheSelectedReportPeriod() {
        val store = RetailMockStore()
        val todayBills = store.bills.filter { it.dateLabel == "Today" }

        assertTrue(store.bestSellerDetails().any { it.product.id == "p8" })
        assertFalse(store.bestSellerDetails(todayBills).any { it.product.id == "p8" })
    }

    @Test
    fun productBarcodesRejectQrAndPaymentPayloads() {
        val store = RetailMockStore()
        val paymentPayload = "upi://pay?pa=merchant@upi&pn=Sample"

        assertFalse(isValidRetailBarcode(paymentPayload))
        assertFalse(isValidRetailBarcode("1234567"))
        assertTrue(isValidRetailBarcode("8901058001235"))

        assertNull(
            store.createPendingBarcodeProduct(
                name = "Payment QR",
                barcode = paymentPayload,
                sellingPricePaise = 2_000L
            )
        )
        assertNull(
            store.saveProduct(
                id = null,
                name = "Payment QR",
                brand = "Sample",
                barcode = paymentPayload,
                unit = "pc",
                sellingPricePaise = 2_000L,
                unitCostPaise = 1_000L,
                stock = 2.0,
                lowStockAt = 1.0,
                image = "📦"
            )
        )
    }

    @Test
    fun pieceItemsRequireWholeQuantitiesWhileLooseItemsAllowDecimals() {
        val store = RetailMockStore()
        assertTrue(store.addToCart("p1"))
        assertFalse(store.setCartQuantity("p1", 1.5))
        assertTrue(store.setCartQuantity("p1", 2.0))
        assertFalse(store.receiveStockBatch("p1", 1.5, 10_000L))
        assertFalse(store.adjustStock("p1", -1.5, "Physical count correction"))

        val pending = requireNotNull(
            store.createPendingBarcodeProduct(
                name = "Pending tea",
                barcode = "8900000012343",
                sellingPricePaise = 2_000L
            )
        )
        assertFalse(store.completePendingProduct(pending.id, 1_500L, 2.5))

        assertNull(
            store.saveProduct(
                id = null,
                name = "Fractional pieces",
                brand = "Sample",
                barcode = "8900000012346",
                unit = "pc",
                sellingPricePaise = 2_000L,
                unitCostPaise = 1_000L,
                stock = 1.5,
                lowStockAt = 1.0,
                image = "📦"
            )
        )
        val loose = requireNotNull(
            store.addLooseProduct(
                name = "Loose oil",
                unit = "L",
                quantity = 1.5,
                totalPurchaseCostPaise = 15_000L,
                sellingPricePaise = 12_000L
            )
        )
        assertEquals(1.5, loose.stock, 0.0001)
    }

    @Test
    fun nonFiniteQuantitiesAreRejected() {
        val store = RetailMockStore()
        assertTrue(store.addToCart("p1"))
        assertFalse(store.setCartQuantity("p1", Double.NaN))
        assertFalse(store.receiveStockBatch("p1", Double.POSITIVE_INFINITY, 10_000L))
        assertNull(store.addLooseProduct("Invalid oil", "L", Double.NaN, 100L, 100L))
    }

    @Test
    fun productMasterRejectsZeroSellingPrice() {
        val store = RetailMockStore()

        val saved = store.saveProduct(
            id = null,
            name = "Zero price item",
            brand = "Sample",
            barcode = "9990000000003",
            unit = "pc",
            sellingPricePaise = 0L,
            unitCostPaise = 100L,
            stock = 1.0,
            lowStockAt = 1.0,
            image = "📦"
        )

        assertNull(saved)
        assertNull(store.productByBarcode("9990000000003"))
    }

    @Test
    fun negativeMoneyPaiseAndQuantityLabelsFormatCleanly() {
        assertEquals("−₹49.25", moneyPaise(-4_925L))
        assertEquals("₹49.25", moneyPaise(4_925L))
        assertEquals("2", quantityLabel(2.0))
        assertEquals("1.5", quantityLabel(1.5000000000000002))
        assertEquals("0.25", quantityLabel(0.25))
    }

    @Test
    fun productVariantAndMovementProductIdSurviveRename() {
        val store = RetailMockStore()
        val created = requireNotNull(
            store.saveProduct(
                id = null,
                name = "Cream Biscuits",
                brand = "Sunfeast",
                barcode = "9990000000012",
                unit = "pc",
                sellingPricePaise = 3_000L,
                unitCostPaise = 2_200L,
                stock = 6.0,
                lowStockAt = 2.0,
                image = "📦",
                variant = "120 g"
            )
        )
        assertEquals("120 g", created.variant)
        assertTrue(store.movements.any { it.productId == created.id && it.description == "Opening stock" })

        val renamed = requireNotNull(
            store.saveProduct(
                id = created.id,
                name = "Dark Cream Biscuits",
                brand = "Sunfeast",
                barcode = created.barcode,
                unit = created.unit,
                sellingPricePaise = 3_000L,
                unitCostPaise = 2_200L,
                stock = 6.0,
                lowStockAt = 2.0,
                image = "📦",
                variant = "150 g"
            )
        )
        assertEquals("150 g", renamed.variant)
        assertTrue(store.movements.any { it.productId == created.id })
    }

    @Test
    fun looseStockReceiptReusesExistingMatchingLooseItem() {
        val store = RetailMockStore()
        val initialCount = store.products.size
        val first = requireNotNull(store.addLooseProduct("Toor Dal", "kg", 10.0, 100_000L, 12_000L))
        val second = requireNotNull(store.addLooseProduct("toor dal", "kg", 10.0, 140_000L, 15_000L))

        assertEquals(first.id, second.id)
        assertEquals(initialCount + 1, store.products.size)
        assertEquals(20.0, second.stock, 0.0001)
        assertEquals(12_000L, second.unitCostPaise)
        assertEquals(15_000L, second.sellingPricePaise)
    }

    @Test
    fun reducingOrRemovingCartClampsBillDiscountSafely() {
        val store = RetailMockStore()
        assertTrue(store.addToCart("p1"))
        assertTrue(store.setCartQuantity("p1", 3.0))
        assertTrue(store.setBillDiscountPaise(3_500L))
        assertTrue(store.setCartQuantity("p1", 1.0))
        assertEquals(1_400L, store.billDiscountPaise)
        assertEquals(0L, store.cartTotalPaise())

        store.removeFromCart("p1")
        assertEquals(0L, store.billDiscountPaise)
    }

}

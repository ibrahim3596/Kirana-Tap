package com.retailpos.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retailpos.app.data.RetailStoreMode
import com.retailpos.app.data.RetailStoreProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetailPosJourneyTest {
    companion object {
        @JvmStatic
        @BeforeClass
        fun configureEmulatorForStableUiTests() {
            RetailStoreProvider.testOverrideMode = RetailStoreMode.PrototypeFixture
            TestDeviceWindowHelper.prepareClass()
        }

        @JvmStatic
        @AfterClass
        fun resetStoreModeOverride() {
            RetailStoreProvider.testOverrideMode = null
        }
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun prepareWindowForTest() {
        dismissSystemAnrDialogs()
    }

    private fun dismissSystemAnrDialogs(): Boolean =
        TestDeviceWindowHelper.dismissSystemAnrDialogs()

    private fun awaitNextRenderedFrame() {
        composeRule.waitForIdle()
        val decorView = composeRule.activity.window.decorView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val frameLatch = CountDownLatch(1)
            composeRule.runOnUiThread {
                val observer = decorView.viewTreeObserver
                if (observer.isAlive) {
                    observer.registerFrameCommitCallback { frameLatch.countDown() }
                    decorView.invalidate()
                } else {
                    frameLatch.countDown()
                }
            }
            frameLatch.await(1_000, TimeUnit.MILLISECONDS)
        }
        SystemClock.sleep(150)
    }

    private fun scrollShopToText(text: String, substring: Boolean = false) {
        composeRule.onNodeWithTag("shop-scroll").performScrollToNode(hasText(text, substring))
    }

    private fun scrollSellToText(text: String, substring: Boolean = false) {
        composeRule.onNodeWithTag("sell-scroll").performScrollToNode(hasText(text, substring))
    }

    private fun scrollSellToTag(tag: String) {
        composeRule.onNodeWithTag("sell-scroll").performScrollToNode(hasTestTag(tag))
    }

    private fun addProductToBill(productId: String = "p1") {
        val tag = "sell-add-$productId"
        scrollSellToTag(tag)
        dismissSystemAnrDialogs()
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun scrollReportsToText(text: String, substring: Boolean = false) {
        composeRule.onNodeWithTag("reports-scroll").performScrollToNode(hasText(text, substring))
    }

    private fun openShopAddOption(optionLabel: String) {
        composeRule.onNodeWithText("My Shop").performClick()
        composeRule.onNodeWithText("Add").performClick()
        composeRule.onNodeWithText(optionLabel).performClick()
    }

    private fun openProfile() {
        composeRule.onNodeWithTag("shop-settings-btn").performClick()
    }

    private fun captureScreen(name: String) {
        dismissSystemAnrDialogs()
        awaitNextRenderedFrame()
        if (dismissSystemAnrDialogs()) {
            awaitNextRenderedFrame()
        }
        var bitmap: Bitmap? = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        if (bitmap == null) {
            val decorView = composeRule.activity.window.decorView
            composeRule.runOnUiThread {
                val width = decorView.width
                val height = decorView.height
                check(width > 0 && height > 0) {
                    "Cannot capture $name: Activity window has no laid-out size ($width x $height)."
                }
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { target ->
                    decorView.draw(Canvas(target))
                }
            }
        }
        val captured = checkNotNull(bitmap) { "Screenshot capture did not run on the UI thread." }
        val base = composeRule.activity.filesDir
        val folder = File(base, "ui-screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { output ->
            captured.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        captured.recycle()
    }

    private fun completeOwnerOnboarding(captureOnboarding: Boolean = false) {
        composeRule.onNodeWithText("Welcome to KiranaTap").assertIsDisplayed()
        if (captureOnboarding) captureScreen("welcome-owner-auth")
        composeRule.onNodeWithText("Mobile number").performScrollTo().performTextReplacement("9876543210")
        composeRule.onNodeWithText("Create a 4-digit PIN").performScrollTo().performTextReplacement("1234")
        composeRule.onNodeWithText("Continue").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Quick shop tour").assertIsDisplayed()
        if (captureOnboarding) captureScreen("tutorial-first-step")
        composeRule.onNodeWithText("Skip tutorial").performScrollTo().performClick()
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithText("Set up your shop").fetchSemanticsNodes().isEmpty()) {
            dismissSystemAnrDialogs()
            if (composeRule.onAllNodesWithText("Skip tutorial").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithText("Skip tutorial").performScrollTo().performClick()
                composeRule.waitForIdle()
            }
        }
        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        if (captureOnboarding) captureScreen("shop-choice")
    }

    private fun composeTestRuleShopSetup(shopName: String) {
        composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement(shopName)
        composeRule.onNodeWithText("Save shop profile").performScrollTo().performClick()
    }

    @Test
    fun ownerCanSetUpShopAndNavigatePrimaryTabs() {
        composeRule.onNodeWithText("Welcome to KiranaTap").assertIsDisplayed()
        completeOwnerOnboarding(captureOnboarding = true)

        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Test Kirana")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Test Kirana").assertIsDisplayed()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
        captureScreen("my-shop")

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Bill · 0 items").assertIsDisplayed()
        captureScreen("make-bill")

        composeRule.onNodeWithText("My Sales").performClick()
        composeRule.onNodeWithText("Today Sales").assertIsDisplayed()
        captureScreen("my-sales")

        composeRule.onAllNodesWithText("Udhaar")[0].performClick()
        composeRule.onNodeWithText("Total Udhaar Receivable").assertIsDisplayed()
        captureScreen("customers-udhaar")

        composeRule.onNodeWithText("Best").performClick()
        composeRule.onNodeWithText("Maggi 2-Minute Noodles").assertIsDisplayed()
        captureScreen("best-items")
    }

    @Test
    fun ownerCanCompleteTheWalkthroughDailyShopJourney() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Walkthrough Demo")

        openShopAddOption("Stock Barcode Items")
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextInput("Dairy Milk 20g")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("12")
        captureScreen("walkthrough-barcode-stock")
        composeRule.onNodeWithText("Add to shop stock").performScrollTo().performClick()

        openShopAddOption("Stock Loose Items")
        composeRule.onNodeWithText("Item name").performScrollTo().performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performScrollTo().performTextInput("15")
        captureScreen("walkthrough-loose-stock")
        composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithContentDescription("Manual barcode").performClick()
        composeRule.onNodeWithText("Test barcode value").performScrollTo().performTextReplacement("8900000000005")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText("Cash").performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("walkthrough-known-barcode-receipt")
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()
        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        captureScreen("walkthrough-return")
        composeRule.onNodeWithText("Record return").performScrollTo().performClick()
        composeRule.onNodeWithText("Return recorded").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithContentDescription("Manual barcode").performClick()
        composeRule.onNodeWithText("Test barcode value").performScrollTo().performTextReplacement("8900000000012")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextReplacement("Chips 10g")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Add to current bill").performScrollTo().performClick()
        composeRule.onNodeWithText("Cash").performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("walkthrough-unknown-barcode-receipt")
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("My Shop").performClick()
        composeRule.onNodeWithText("Pending (", substring = true).performClick()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performScrollTo().performTextInput("3")
        composeRule.onNodeWithText("Quantity currently left in your shop").performScrollTo().performTextReplacement("5")
        captureScreen("walkthrough-pending-items")
        composeRule.onNodeWithText("Save item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()

        composeRule.onNodeWithText("Make Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("My Sales").performClick()
        scrollReportsToText("Mark Paid")
        composeRule.onAllNodesWithText("Mark Paid")[0].performScrollTo().performClick()
        scrollReportsToText("Best")
        composeRule.onNodeWithText("Best").performClick()
        composeRule.onNodeWithText("Maggi 2-Minute Noodles").assertIsDisplayed()
        captureScreen("walkthrough-best-items")

        composeRule.onNodeWithText("My Shop").performClick()
        openProfile()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        captureScreen("walkthrough-profile")
    }

    @Test
    fun cashierCanAddStockedItemCompleteCashBillAndViewReceipt() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Counter Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Bill · 0 items").assertIsDisplayed()
        addProductToBill("p1")
        composeRule.onNodeWithText("Cash").performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("cash-receipt")
        composeRule.onNodeWithText("This is a temporary demo receipt, not a saved financial record.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Share on WhatsApp").performScrollTo().performClick()
        composeRule.onNodeWithText("Share digital bill").assertIsDisplayed()
        composeRule.onNodeWithText("Send via WhatsApp").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Print").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cashierCanEditCartQuantityApplyDiscountAndClearBill() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Cart Controls Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        addProductToBill("p1")
        scrollSellToText("1 pc")
        composeRule.onNodeWithText("1 pc").performClick()
        composeRule.onNodeWithText("Quantity (pc)").performTextReplacement("1.5")
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.onNodeWithText("2 pc", substring = true) // falls through to valid update
        composeRule.onNodeWithText("Quantity (pc)").performTextReplacement("2")
        composeRule.onNodeWithText("Apply").performClick()
        scrollSellToText("Bill discount")
        composeRule.onNodeWithText("Bill discount").performClick()
        composeRule.onNodeWithText("Discount amount (₹)").performTextInput("2")
        composeRule.onNodeWithText("₹26").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNodeWithText("Bill · 0 items").assertIsDisplayed()
    }

    @Test
    fun mySalesOpensBillDetailsAndExpenses() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Dashboard Links Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        scrollReportsToText("INV-1048", substring = true)
        composeRule.onNodeWithText("INV-1048", substring = true).performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        captureScreen("dashboard-recent-bill-details")
        composeRule.onNodeWithText("‹ Back").performClick()
    }

    @Test
    fun unknownBarcodeCanBeSoldAndCompletedInPendingSegment() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Pending Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithContentDescription("Manual barcode").performClick()
        composeRule.onNodeWithText("Simulate an unknown barcode").performScrollTo().performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
        captureScreen("unknown-barcode-sale")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("25")
        composeRule.onNodeWithText("Add to current bill").performScrollTo().performClick()

        composeRule.onNodeWithText("Cash").performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("My Shop").performClick()
        composeRule.onNodeWithText("Pending (", substring = true).performClick()
        composeRule.onAllNodesWithText("New scanned item")[0].performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performScrollTo().performTextInput("17")
        composeRule.onNodeWithText("Quantity currently left in your shop").performScrollTo().performTextReplacement("5")
        composeRule.onNodeWithText("Save item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()
    }

    @Test
    fun scannerRejectsQrPaymentPayloads() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Barcode Validation Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithContentDescription("Manual barcode").performClick()
        captureScreen("barcode-scanner")
        composeRule.onNodeWithText("Test barcode value")
            .performScrollTo().performTextReplacement("upi://pay?pa=merchant@upi")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText(
            "Use an 8, 12, 13 or 14 digit retail barcode. QR/payment payloads are not product barcodes."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Scan barcode").assertIsDisplayed()
    }

    @Test
    fun barcodeAndLooseStockEntryFormsReturnToMyShop() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Stock Demo")

        openShopAddOption("Stock Barcode Items")
        captureScreen("barcode-stock-entry")
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextInput("Coke 250ml")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Add to shop stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search items, Hinglish or barcode").performTextInput("Coke 250ml")
        composeRule.onNodeWithTag("shop-scroll").performScrollToIndex(6)
        composeRule.onAllNodesWithText("Coke 250ml").onLast().assertIsDisplayed()

        openShopAddOption("Stock Loose Items")
        captureScreen("loose-stock-entry")
        composeRule.onNodeWithText("Item name").performScrollTo().performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performScrollTo().performTextInput("15")
        composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search items, Hinglish or barcode").performTextReplacement("Sugar")
        composeRule.onNodeWithTag("shop-scroll").performScrollToIndex(6)
        composeRule.onAllNodesWithText("Sugar").onLast().assertIsDisplayed()
    }

    @Test
    fun ownerCanReceiveAndAdjustExistingStock() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Inventory Demo")

        openShopAddOption("Receive Stock")
        composeRule.onNodeWithText("Receive stock").assertIsDisplayed()
        captureScreen("stock-receive")
        composeRule.onNodeWithText("Quantity purchased (pc)").performScrollTo().performTextInput("2")
        composeRule.onNodeWithText("Total amount paid (₹)").performScrollTo().performTextInput("30")
        composeRule.onNodeWithText("Add stock").performScrollTo().performClick()

        openShopAddOption("Adjust Stock")
        composeRule.onNodeWithText("Adjust stock").assertIsDisplayed()
        captureScreen("stock-adjust")
        composeRule.onNodeWithText("Physical count correction").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save adjustment").performScrollTo().performClick()
        composeRule.onNodeWithText("My Shop").assertIsDisplayed()
    }

    @Test
    fun ownerCanRecordExpenseWithPaymentMethod() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Expense Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        composeRule.onNodeWithText("＋ Expense (", substring = true).performClick()
        captureScreen("expense-entry")
        composeRule.onNodeWithText("Expense name").performScrollTo().performTextInput("Internet bill")
        composeRule.onNodeWithText("Amount (₹)").performScrollTo().performTextInput("799")
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText("Save expense").performScrollTo().performClick()
        composeRule.onAllNodesWithText("My Sales")[0].assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUdhaarSaleForAnExistingCustomer() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Credit Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("Customer: Manoj Kumar · 9423401122").assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUpiSaleViaSheet() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("UPI Preview Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText("Mark Paid").performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: UPI").assertIsDisplayed()
    }

    @Test
    fun ownerCanCreateProductAndChangeMasterPriceOutsideCheckout() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Catalogue Demo")

        openShopAddOption("Add Manually")
        captureScreen("product-editor")
        composeRule.onNodeWithText("Product name").performScrollTo().performTextInput("Test Flour")
        composeRule.onNodeWithText("Selling price (₹ / pc)").performScrollTo().performTextInput("0")
        composeRule.onNodeWithText("Purchase / unit cost (₹ / pc)").performScrollTo().performTextInput("20")
        composeRule.onNodeWithText("Current stock (pc)").performScrollTo().performTextReplacement("5")
        composeRule.onNodeWithText("Low-stock alert at (pc)").performScrollTo().performTextReplacement("2")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()
        composeRule.onNodeWithText("Selling price must be greater than zero; enter valid purchase cost and quantities.").assertIsDisplayed()
        composeRule.onNodeWithText("Selling price (₹ / pc)").performScrollTo().performTextReplacement("30")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()

        composeRule.onNodeWithText("Search items, Hinglish or barcode").performScrollTo().performTextInput("Test Flour")
        composeRule.onAllNodesWithText("Test Flour")[1].performClick()
        captureScreen("product-detail")
        composeRule.onNodeWithText("Change selling price").performScrollTo().performClick()
        captureScreen("product-price-editor")
        composeRule.onNodeWithText("New selling price (₹ / pc)").performTextReplacement("35")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Selling price").assertIsDisplayed()
        composeRule.onNodeWithText("₹35").assertIsDisplayed()

        composeRule.onNodeWithText("Edit selling price and product details").performScrollTo().performClick()
        composeRule.onNodeWithText("Archive product").performScrollTo().performClick()
        composeRule.onNodeWithText("Archive product?").assertIsDisplayed()
        composeRule.onNodeWithText("Archive").performClick()
        composeRule.onNodeWithText("My Shop").assertIsDisplayed()
    }

    @Test
    fun ownerCanAddCustomerFindByPhoneAndPreviewWhatsAppReminder() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Customer Creation Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        composeRule.onAllNodesWithText("Udhaar")[0].performClick()
        composeRule.onNodeWithText("＋ Add").performClick()
        captureScreen("customer-create")
        composeRule.onNodeWithText("Customer name").performScrollTo().performTextInput("Ayesha Rao")
        composeRule.onNodeWithText("Phone number").performScrollTo().performTextInput("9123456780")
        composeRule.onNodeWithText("Save customer").performScrollTo().performClick()

        composeRule.onAllNodesWithText("Udhaar")[0].performClick()
        scrollReportsToText("Search by name or phone")
        composeRule.onNodeWithText("Search by name or phone").performTextInput("9123456780")
        composeRule.onNodeWithText("Ayesha Rao").performScrollTo().performClick()
        captureScreen("customer-new-account")
        composeRule.onAllNodesWithText("Ayesha Rao")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Send WhatsApp reminder").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm WhatsApp reminder").assertIsDisplayed()
        composeRule.onNodeWithText("Open WhatsApp").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun customerAccountAcceptsPartialCollectionAndUpdatesBalance() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Udhaar Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        composeRule.onAllNodesWithText("Udhaar")[0].performClick()
        scrollReportsToText("Manoj Kumar")
        composeRule.onNodeWithText("Manoj Kumar").performClick()
        composeRule.onAllNodesWithText("Manoj Kumar")[0].assertIsDisplayed()
        captureScreen("customer-account")
        composeRule.onNodeWithText("Amount received (₹)").performScrollTo().performTextInput("100")
        composeRule.onNodeWithText("Record demo payment").performScrollTo().performClick()
        composeRule.onNodeWithText("Customer update").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("₹153").assertIsDisplayed()
    }

    @Test
    fun cashierCanRecordReturnAgainstOriginalReceipt() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Returns Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        scrollReportsToText("INV-1048", substring = true)
        composeRule.onNodeWithText("INV-1048", substring = true).performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()

        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("Search receipt, date or customer").performScrollTo().performTextInput("INV-1048")
        composeRule.onAllNodesWithText("INV-1048")[1].assertIsDisplayed()
        captureScreen("return-review")
        composeRule.onNodeWithText("Record return").performScrollTo().performClick()
        composeRule.onNodeWithText("Return recorded").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()

        composeRule.onAllNodesWithText("My Sales")[0].assertIsDisplayed()
    }

    @Test
    fun ownerCanCorrectLowConfidenceCaptureBeforeSaving() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Capture Demo")

        openShopAddOption("Intelligent Capture")
        composeRule.onNodeWithText("Low confidence").performScrollTo().performClick()
        captureScreen("capture-low-confidence-review")
        composeRule.onNodeWithText("Run sample recognition").performScrollTo()
        dismissSystemAnrDialogs()
        composeRule.onNodeWithText("Run sample recognition").performClick()
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(
                "Sample recognition complete. Review and correct every suggested field before saving."
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Product name").performScrollTo().performTextReplacement("Corrected biscuits")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()

        composeRule.onAllNodesWithText("Corrected biscuits")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
    }

    @Test
    fun mySalesSwitchesBetweenTodayWeekAndAllTime() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Reports Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        composeRule.onNodeWithText("Today Sales").assertIsDisplayed()

        composeRule.onAllNodesWithText("Week")[0].performClick()
        composeRule.onNodeWithText("Week Sales").assertIsDisplayed()
        captureScreen("my-sales-week")

        composeRule.onAllNodesWithText("All time")[0].performClick()
        composeRule.onNodeWithText("All time Sales").assertIsDisplayed()
        captureScreen("my-sales-all-time")
    }

    @Test
    fun profilePreferencesBackupRestoreAndTutorialReplayStayPreviewOnly() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Profile Controls Demo")

        openProfile()
        captureScreen("profile-controls")
        composeRule.onNodeWithText("Receipt & UPI QR").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt header (optional)").performTextInput("Call 9000012345")
        composeRule.onNodeWithText("Receipt footer").performTextReplacement("Thank you from Profile Demo")
        composeRule.onNodeWithText("Save receipt preferences").performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("Receipt preferences updated in temporary preview data.").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Encrypted Backup (.rpos)").performScrollTo().performClick()
        composeRule.onNodeWithText("Create backup").performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("no backup file has been created", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Encrypted Backup (.rpos)").performScrollTo().performClick()
        composeRule.onNodeWithText("Restore").performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("no file was selected", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Watch tutorial again").performScrollTo().performClick()
        composeRule.onNodeWithText("Quick shop tour").assertIsDisplayed()
        captureScreen("tutorial-replay")
        repeat(3) { composeRule.onNodeWithText("Next").performClick() }
        composeRule.onNodeWithText("Track your shop").assertIsDisplayed()
        composeRule.onNodeWithText("Finish").performClick()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()
    }

    @Test
    fun systemBackReturnsFromPrimaryTabsAndProfileToMyShop() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Back Navigation Demo")

        listOf("Make Bill", "My Sales").forEach { tab ->
            composeRule.onNodeWithText(tab).performClick()
            composeRule.waitForIdle()
            composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("My Shop").assertIsDisplayed()
        }

        openProfile()
        composeRule.waitForIdle()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("My Shop").assertIsDisplayed()
    }

    @Test
    fun joinScreenClearlyRejectsUnverifiedSixDigitCode() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Join a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Join a shop").assertIsDisplayed()
        composeRule.onNodeWithText("Joining code").performScrollTo().performTextInput("123456")
        composeRule.onNodeWithText("Join shop").performClick()

        composeRule.onNodeWithText(
            "Invitation verification is not connected yet. No shop access has been granted."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Join a shop").assertIsDisplayed()
    }

    @Test
    fun nestedOverlayBackReturnsToPreviousScreenAndShopOpensDetail() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Nested Back Demo")

        composeRule.onNodeWithText("My Sales").performClick()
        scrollReportsToText("INV-1048", substring = true)
        composeRule.onNodeWithText("INV-1048", substring = true).performClick()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()
        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("My Shop").performClick()
        scrollShopToText("Maggi 2-Minute Noodles")
        composeRule.onAllNodesWithText("Maggi 2-Minute Noodles")[0].performClick()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
        composeRule.onNodeWithText("Edit selling price and product details").performScrollTo().performClick()
        composeRule.onNodeWithText("Selling price is managed here, not in checkout").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
    }
}

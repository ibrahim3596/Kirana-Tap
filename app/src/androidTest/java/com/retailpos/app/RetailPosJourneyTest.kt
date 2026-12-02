package com.retailpos.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.retailpos.app.data.RetailStoreMode
import com.retailpos.app.data.RetailStoreProvider
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetailPosJourneyTest {
    companion object {
        private fun keepDeviceUnlockedAndAwake() {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            listOf(
                "settings put global anr_show_background 0",
                "settings put system screen_off_timeout 2147483647",
                "settings put global stay_on_while_plugged_in 7",
                "svc power stayon true",
                "locksettings set-disabled true",
                "input keyevent KEYCODE_WAKEUP",
                "wm dismiss-keyguard"
            ).forEach { cmd ->
                runCatching {
                    automation.executeShellCommand(cmd).use { descriptor ->
                        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                }
            }
        }

        @JvmStatic
        @BeforeClass
        fun configureEmulatorForStableUiTests() {
            RetailStoreProvider.testOverrideMode = RetailStoreMode.PrototypeFixture
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            keepDeviceUnlockedAndAwake()
            listOf(
                "am force-stop com.google.android.apps.wellbeing",
                "am force-stop com.google.android.as"
            ).forEach { cmd ->
                runCatching {
                    automation.executeShellCommand(cmd).use { descriptor ->
                        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                }
            }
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
        keepDeviceUnlockedAndAwake()
        dismissSystemAnrDialogs()
    }

    private fun dismissSystemAnrDialogs(): Boolean {
        var dismissedAny = false
        try {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            repeat(3) {
                if (device.findObject(By.textContains("isn't responding")) == null) {
                    if (dismissedAny) keepDeviceUnlockedAndAwake()
                    return dismissedAny
                }
                val isWellbeingAnr = device.findObject(By.textContains("Wellbeing")) != null
                val isSystemUiAnr = device.findObject(By.textContains("System UI")) != null
                val closeButton = device.findObject(By.text(Pattern.compile("close app", Pattern.CASE_INSENSITIVE)))
                val waitButton = device.findObject(By.text(Pattern.compile("wait", Pattern.CASE_INSENSITIVE)))
                val okButton = device.findObject(By.text(Pattern.compile("ok", Pattern.CASE_INSENSITIVE)))
                val target = when {
                    (isWellbeingAnr || isSystemUiAnr) && closeButton != null -> closeButton
                    waitButton != null -> waitButton
                    closeButton != null -> closeButton
                    okButton != null -> okButton
                    else -> null
                } ?: return dismissedAny
                target.click()
                dismissedAny = true
                SystemClock.sleep(300)
                if (isSystemUiAnr) {
                    keepDeviceUnlockedAndAwake()
                }
            }
        } catch (_: Throwable) {
            // Best-effort UI cleanup; ignore transient system dialog races.
        }
        if (dismissedAny) keepDeviceUnlockedAndAwake()
        return dismissedAny
    }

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

    private fun scrollHomeToText(text: String, substring: Boolean = false) {
        composeRule.onNodeWithTag("home-scroll").performScrollToNode(hasText(text, substring))
    }

    private fun scrollHomeToTag(tag: String) {
        composeRule.onNodeWithTag("home-scroll").performScrollToNode(hasTestTag(tag))
    }

    private fun clickHomeAction(text: String) {
        scrollHomeToText(text)
        dismissSystemAnrDialogs()
        composeRule.onNodeWithText(text).performClick()
    }

    private fun clickHomeActionByTag(tag: String) {
        scrollHomeToTag(tag)
        dismissSystemAnrDialogs()
        composeRule.onNodeWithTag(tag).performClick()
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

    private fun scrollStockToText(text: String, substring: Boolean = false) {
        composeRule.onNodeWithTag("stock-scroll").performScrollToNode(hasText(text, substring))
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
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        if (captureOnboarding) captureScreen("welcome-owner-auth")
        composeRule.onNodeWithText("Mobile number").performScrollTo().performTextInput("9876543210")
        composeRule.onNodeWithText("Create a 4-digit PIN").performScrollTo().performTextInput("1234")
        composeRule.onNodeWithText("Continue").performScrollTo().performClick()
        composeRule.onNodeWithText("Quick shop tour").assertIsDisplayed()
        if (captureOnboarding) captureScreen("tutorial-first-step")
        composeRule.onNodeWithText("Skip tutorial").performScrollTo().performClick()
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
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        completeOwnerOnboarding(captureOnboarding = true)

        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Test Kirana")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Test Kirana").assertIsDisplayed()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
        captureScreen("home-dashboard")
        composeRule.onNodeWithTag("home-local-only-status").assertIsDisplayed()
        captureScreen("local-only-sync-state")

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onNodeWithText("Scan barcode items or select loose goods").assertIsDisplayed()
        captureScreen("make-bill")

        composeRule.onNodeWithText("Items").performClick()
        composeRule.onNodeWithText("Your shop catalogue").assertIsDisplayed()
        captureScreen("products")

        composeRule.onNodeWithText("Stock").performClick()
        composeRule.onNodeWithText("Barcode items and loose items").assertIsDisplayed()
        captureScreen("stock")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Udhaar and collections").assertIsDisplayed()
        captureScreen("customers-udhaar")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("Track sales, credit and profit").assertIsDisplayed()
        captureScreen("my-sales")
    }

    @Test
    fun ownerCanCompleteTheWalkthroughDailyShopJourney() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Walkthrough Demo")

        clickHomeAction("Stock Barcode Items")
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextInput("Dairy Milk 20g")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("12")
        captureScreen("walkthrough-barcode-stock")
        composeRule.onNodeWithText("Add to shop stock").performScrollTo().performClick()

        scrollStockToText("Stock Loose Items")
        composeRule.onNodeWithText("Stock Loose Items").performClick()
        composeRule.onNodeWithText("Item name").performScrollTo().performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performScrollTo().performTextInput("15")
        captureScreen("walkthrough-loose-stock")
        composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()

        // Stock-entry saves land on the Stock tab; return to Home before the primary Make Bill action.
        composeRule.onNodeWithText("Home").performClick()
        // Home's Make Bill action opens the scanner directly.
        clickHomeAction("Make Bill")
        composeRule.onNodeWithText("Test barcode value").performScrollTo().performTextReplacement("8900000000000")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("walkthrough-known-barcode-receipt")
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()
        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        captureScreen("walkthrough-return")
        composeRule.onNodeWithText("Record demo return").performScrollTo().performClick()
        composeRule.onNodeWithText("Return recorded").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()

        scrollSellToText("Scan barcode")
        composeRule.onNodeWithText("Scan barcode").performClick()
        composeRule.onNodeWithText("Test barcode value").performScrollTo().performTextReplacement("8900000000001")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextReplacement("Chips 10g")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Add to current bill").performScrollTo().performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("walkthrough-unknown-barcode-receipt")
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Home").performClick()
        clickHomeAction("Review pending items")
        composeRule.onNodeWithText("Pending Items").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performScrollTo().performTextInput("3")
        composeRule.onNodeWithText("Quantity currently left in your shop").performScrollTo().performTextReplacement("5")
        captureScreen("walkthrough-pending-items")
        composeRule.onNodeWithText("Save item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Item added to stock").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performScrollTo().performClick()
        captureScreen("walkthrough-udhaar-payment")
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Home").performClick()
        clickHomeActionByTag("home-my-sales")
        // The newest Udhaar bill is first; settling it marks all of that customer's credit orders paid.
        scrollReportsToText("Paid")
        composeRule.onAllNodesWithText("Paid")[0].performScrollTo().performClick()
        scrollReportsToText("Paid")
        composeRule.onAllNodesWithText("Paid")[0].performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        clickHomeAction("Best Items")
        composeRule.onNodeWithText("Best Items").assertIsDisplayed()
        captureScreen("walkthrough-best-items")

        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()
        captureScreen("walkthrough-profile")
    }

    @Test
    fun cashierCanAddStockedItemCompleteCashBillAndViewReceipt() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Counter Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onNodeWithText("Scan barcode items or select loose goods").assertIsDisplayed()
        addProductToBill("p1")
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()

        composeRule.onNodeWithText("Collect payment").assertIsDisplayed()
        composeRule.onNodeWithText("Cash received (₹)").performScrollTo().performTextReplacement("20")
        composeRule.onNodeWithText("Change due: ₹6").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("cash-receipt")
        composeRule.onNodeWithText("This is a temporary demo receipt, not a saved financial record.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Share on WhatsApp (preview)").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("no message has been sent", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
        composeRule.onNodeWithText("Reprint bill (preview)").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("reprinting does not create another sale", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
    }

    @Test
    fun cashierCanEditCartQuantityApplyDiscountAndClearBill() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Cart Controls Demo")

        composeRule.onNodeWithText("Bill").performClick()
        addProductToBill("p1")
        scrollSellToText("Change quantity")
        composeRule.onNodeWithText("Change quantity").performClick()
        composeRule.onNodeWithText("Quantity (pc)").performTextReplacement("1.5")
        composeRule.onNodeWithText("Save quantity").performClick()
        composeRule.onNodeWithText("Piece quantities must be whole numbers.").assertIsDisplayed()
        composeRule.onNodeWithText("Quantity (pc)").performTextReplacement("2")
        composeRule.onNodeWithText("Save quantity").performClick()
        scrollSellToText("Bill discount (₹)")
        composeRule.onNodeWithText("Bill discount (₹)").performTextInput("2")
        composeRule.onNodeWithTag("sell-summary-total").performScrollTo().assertTextEquals("₹26")
        scrollSellToText("Clear bill")
        composeRule.onNodeWithText("Clear bill").performClick()
        scrollSellToText("Your bill is empty")
        composeRule.onNodeWithText("Your bill is empty").assertIsDisplayed()
        composeRule.onNodeWithText("Preview interrupted bill recovery").performScrollTo().performClick()
        composeRule.onNodeWithText("Interrupted bill recovery").assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
    }

    @Test
    fun dashboardRecentBillDetailsLowStockAndReportsLinksWork() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Dashboard Links Demo")

        scrollHomeToText("View all")
        composeRule.onNodeWithText("View all").performClick()
        scrollStockToText("Stock on hand")
        composeRule.onNodeWithText("Stock on hand").assertIsDisplayed()
        composeRule.onNodeWithText("Home").performClick()

        scrollHomeToText("INV-1048")
        composeRule.onAllNodesWithText("Details")[0].performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        captureScreen("dashboard-recent-bill-details")
        composeRule.onNodeWithText("‹ Back").performClick()

        scrollHomeToText("Recent bills")
        composeRule.onNodeWithTag("home-recent-bills-my-sales").performClick()
        composeRule.onNodeWithText("Payment mix", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dashboardUnknownBarcodeCanBeSoldAndCompletedLater() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Pending Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        clickHomeAction("Make Bill")
        composeRule.onNodeWithText("Barcode camera preview").assertIsDisplayed()
        composeRule.onNodeWithText("Simulate an unknown barcode").performScrollTo().performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
        captureScreen("unknown-barcode-sale")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("25")
        composeRule.onNodeWithText("Add to current bill").performScrollTo().performClick()

        scrollSellToText("Pending stock setup")
        composeRule.onNodeWithText("Pending stock setup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Home").performClick()
        clickHomeAction("Review pending items")
        composeRule.onNodeWithText("Pending Items").assertIsDisplayed()
        captureScreen("pending-items")
        composeRule.onAllNodesWithText("New scanned item")[0].performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performScrollTo().performTextInput("17")
        composeRule.onNodeWithText("Quantity currently left in your shop").performScrollTo().performTextReplacement("5")
        composeRule.onNodeWithText("Save item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Item added to stock").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()

        composeRule.onNodeWithText("‹ Back").performClick()
        clickHomeAction("Make Bill")
        composeRule.onNodeWithText("Test barcode value").performScrollTo().performTextReplacement("8900000000000")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        scrollSellToText("New scanned item")
        composeRule.onAllNodesWithText("New scanned item")[0].performScrollTo().assertIsDisplayed()
    }

    @Test
    fun scannerRejectsQrPaymentPayloads() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Barcode Validation Demo")

        clickHomeAction("Make Bill")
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
    fun barcodeAndLooseStockEntryFormsReturnToStockList() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Stock Demo")

        clickHomeAction("Stock Barcode Items")
        captureScreen("barcode-stock-entry")
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performScrollTo().performTextInput("Coke 250ml")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performScrollTo().performTextInput("10")
        composeRule.onNodeWithText("Add to shop stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search stock items").performScrollTo().performTextInput("Coke 250ml")
        scrollStockToText("10 pc · cost ₹6 / pc")
        composeRule.onNodeWithText("10 pc · cost ₹6 / pc").assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        clickHomeAction("Stock Loose Items")
        captureScreen("loose-stock-entry")
        composeRule.onNodeWithText("Item name").performScrollTo().performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performScrollTo().performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performScrollTo().performTextInput("15")
        composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search stock items").performScrollTo().performTextInput("Sugar")
        scrollStockToText("5 kg · cost ₹10 / kg")
        composeRule.onNodeWithText("5 kg · cost ₹10 / kg").assertIsDisplayed()
    }

    @Test
    fun ownerCanReceiveAndAdjustExistingStock() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Inventory Demo")

        composeRule.onNodeWithText("Stock").performClick()
        composeRule.onNodeWithText("Search stock items").performScrollTo().performTextInput("Maggi")
        scrollStockToText("Maggi 2-Minute Noodles")
        scrollStockToText("Receive")
        composeRule.onNodeWithText("Receive").performClick()
        composeRule.onNodeWithText("Receive stock").assertIsDisplayed()
        captureScreen("stock-receive")
        composeRule.onNodeWithText("Quantity purchased (pc)").performScrollTo().performTextInput("2")
        composeRule.onNodeWithText("Total amount paid (₹)").performScrollTo().performTextInput("30")
        composeRule.onNodeWithText("Add stock (demo)").performScrollTo().performClick()

        scrollStockToText("Adjust")
        composeRule.onNodeWithText("Adjust").performClick()
        composeRule.onNodeWithText("Adjust stock").assertIsDisplayed()
        captureScreen("stock-adjust")
        composeRule.onNodeWithText("Physical count correction").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save adjustment (demo)").performScrollTo().performClick()
        composeRule.onNodeWithText("Barcode items and loose items").assertIsDisplayed()
    }

    @Test
    fun ownerCanRecordExpenseWithPaymentMethod() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Expense Demo")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("＋ Expense").performClick()
        captureScreen("expense-entry")
        composeRule.onNodeWithText("Expense name").performScrollTo().performTextInput("Internet bill")
        composeRule.onNodeWithText("Amount (₹)").performScrollTo().performTextInput("799")
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText("Save expense (demo)").performScrollTo().performClick()

        scrollReportsToText("Internet bill")
        composeRule.onNodeWithText("Internet bill").assertIsDisplayed()
        scrollReportsToText("Utilities · UPI", true)
        composeRule.onNodeWithText("Utilities · UPI", substring = true).assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUdhaarSaleForAnExistingCustomer() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Credit Demo")

        composeRule.onNodeWithText("Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performScrollTo().performClick()
        captureScreen("udhaar-payment")
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("Customer: Manoj Kumar · 9423401122").assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUpiDemoSaleWithoutClaimingPaymentConfirmation() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("UPI Preview Demo")

        composeRule.onNodeWithText("Bill").performClick()
        addProductToBill("p1")
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText(
            "Prototype only: this preview does not open a UPI app, send a payment request or confirm money received."
        ).performScrollTo().assertIsDisplayed()
        captureScreen("upi-payment-preview")
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: UPI").assertIsDisplayed()
    }

    @Test
    fun ownerCanCreateProductAndChangeMasterPriceOutsideCheckout() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Catalogue Demo")

        composeRule.onNodeWithText("Items").performClick()
        composeRule.onNodeWithText("Add manually").performScrollTo().performClick()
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

        composeRule.onNodeWithText("Search product or barcode").performScrollTo().performTextInput("Test Flour")
        composeRule.onAllNodesWithText("Test Flour")[1].assertIsDisplayed()
        composeRule.onNodeWithText("Details").performScrollTo().performClick()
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
        composeRule.onNodeWithText("Products").assertIsDisplayed()
    }

    @Test
    fun ownerCanAddCustomerFindByPhoneAndPreviewWhatsAppReminder() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Customer Creation Demo")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("＋ Add").performScrollTo().performClick()
        captureScreen("customer-create")
        composeRule.onNodeWithText("Customer name").performScrollTo().performTextInput("Ayesha Rao")
        composeRule.onNodeWithText("Phone number").performScrollTo().performTextInput("9123456780")
        composeRule.onNodeWithText("Save customer").performScrollTo().performClick()

        composeRule.onNodeWithText("Search by customer name or phone").performScrollTo().performTextInput("9123456780")
        composeRule.onNodeWithText("Ayesha Rao").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Open account").performScrollTo().performClick()
        captureScreen("customer-new-account")
        composeRule.onAllNodesWithText("Ayesha Rao")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Preview reminder").performScrollTo().performClick()
        composeRule.onNodeWithText("Customer update").assertIsDisplayed()
        composeRule.onNodeWithText("Preview only — no WhatsApp message was sent.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
    }

    @Test
    fun customerAccountAcceptsPartialCollectionAndUpdatesBalance() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Udhaar Demo")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performScrollTo().performClick()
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

        composeRule.onNodeWithText("Sales").performClick()
        scrollReportsToText("INV-1048")
        composeRule.onAllNodesWithText("View bill")[0].assertIsDisplayed()
        composeRule.onAllNodesWithText("View bill")[0].performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()

        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("Search receipt, date or customer").performScrollTo().performTextInput("INV-1048")
        // The search query and matching bill row both expose this text; the second node is the result row.
        composeRule.onAllNodesWithText("INV-1048")[1].assertIsDisplayed()
        captureScreen("return-review")
        composeRule.onNodeWithText("Record demo return").performScrollTo().performClick()
        composeRule.onNodeWithText("Return recorded").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()

        // Saving the return closes the return overlay and returns to the My Sales tab.
        composeRule.onNodeWithText("My Sales").assertIsDisplayed()
    }

    @Test
    fun ownerCanCorrectLowConfidenceCaptureBeforeSaving() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Capture Demo")

        composeRule.onNodeWithText("Items").performClick()
        composeRule.onNodeWithText("Intelligent capture").performScrollTo().performClick()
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
        composeRule.onNodeWithText("Sample recognition complete. Review and correct every suggested field before saving.").performScrollTo().assertIsDisplayed()
        captureScreen("capture-low-confidence")
        composeRule.onNodeWithText("Product name").performScrollTo().performTextReplacement("Corrected biscuits")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()

        composeRule.onAllNodesWithText("Corrected biscuits")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
    }

    @Test
    fun dashboardOpensRankedBestItems() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Best Items Demo")

        scrollHomeToText("Best Items")
        composeRule.onNodeWithText("Best Items").performClick()
        composeRule.onNodeWithText("Best Items").assertIsDisplayed()
        composeRule.onNodeWithText("Maggi 2-Minute Noodles").assertIsDisplayed()
        captureScreen("best-items")
    }

    @Test
    fun mySalesSwitchesBetweenTodayWeekAndAllTime() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Reports Demo")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("Today sales").assertIsDisplayed()

        composeRule.onAllNodesWithText("Week")[0].performClick()
        composeRule.onNodeWithText("Week sales").assertIsDisplayed()
        captureScreen("my-sales-week")

        composeRule.onAllNodesWithText("All time")[0].performClick()
        composeRule.onNodeWithText("All time sales").assertIsDisplayed()
        captureScreen("my-sales-all-time")

        scrollReportsToText("WhatsApp")
        composeRule.onNodeWithText("WhatsApp").performClick()
        composeRule.onNodeWithText("WhatsApp reminder preview").assertIsDisplayed()
        composeRule.onNodeWithText("No WhatsApp message has been sent", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
    }

    @Test
    fun profilePreferencesBackupRestoreAndTutorialReplayStayPreviewOnly() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Profile Controls Demo")

        composeRule.onNodeWithText("Profile").performClick()
        captureScreen("profile-controls")
        composeRule.onNodeWithText("Receipt header (optional)").performScrollTo().performTextInput("Call 9000012345")
        composeRule.onNodeWithText("Receipt footer").performScrollTo().performTextReplacement("Thank you from Profile Demo")
        composeRule.onNodeWithText("Save receipt preferences").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("Receipt preferences updated in temporary preview data.").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Create backup").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("no backup file has been created", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Restore").performScrollTo().performClick()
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

        composeRule.onNodeWithText("Privacy").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy preview", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
    }

    @Test
    fun ownerCanEditShopAndReviewProfileLanguagePlansAndHelpPreviews() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Profile Options Demo")

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Edit shop profile").performScrollTo().performClick()
        composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Updated Profile Shop")
        composeRule.onNodeWithText("Save shop profile").performScrollTo().performClick()
        composeRule.onNodeWithText("Updated Profile Shop").assertIsDisplayed()

        composeRule.onNodeWithText("తెలుగు").performScrollTo().performClick()
        composeRule.onNodeWithText("Monthly plan").performScrollTo().performClick()
        composeRule.onNodeWithText("Plan selection preview only. No payment has been taken.").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Annual plan").performScrollTo().performClick()
        composeRule.onNodeWithText("Plan selection preview only. No payment has been taken.").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Configure app lock (preview)").performScrollTo().performClick()
        composeRule.onNodeWithText("No PIN has been saved in this UI prototype.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("Help").performScrollTo().performClick()
        composeRule.onNodeWithText("Help preview: product setup, billing, stock, customer balances and returns.").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
        captureScreen("profile-options")
    }

    @Test
    fun profileLabelsGeneratedJoiningCodeAsUnverifiedPreview() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Invite Preview Demo")

        composeRule.onNodeWithText("Profile").performClick()
        captureScreen("profile")
        composeRule.onNodeWithText("Generate sample joining code").performScrollTo().performClick()
        composeRule.onNodeWithText("Sample joining code · Preview").assertIsDisplayed()
        composeRule.onNodeWithText(
            "This sample code is not verified and cannot grant shop access. Real joining requires invitation verification and shared data sync."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
    }

    @Test
    fun systemBackReturnsFromPrimaryTabsAndProfileToHome() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Back Navigation Demo")

        listOf("Bill", "Items", "Stock", "Udhaar", "Sales").forEach { tab ->
            composeRule.onNodeWithText(tab).performClick()
            composeRule.waitForIdle()
            composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
        }

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.waitForIdle()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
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
    fun nestedOverlayBackReturnsToPreviousScreenAndStockOpensDetail() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Nested Back Demo")

        composeRule.onNodeWithText("Sales").performClick()
        scrollReportsToText("INV-1048")
        composeRule.onAllNodesWithText("View bill")[0].performClick()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()
        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("RECEIPT · INV-1048").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Stock").performClick()
        scrollStockToText("Maggi 2-Minute Noodles")
        composeRule.onAllNodesWithText("Maggi 2-Minute Noodles")[0].performClick()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
        composeRule.onNodeWithText("Edit selling price and product details").performScrollTo().performClick()
        composeRule.onNodeWithText("Selling price is managed here, not in checkout").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("Product information and stock history").assertIsDisplayed()
    }
}

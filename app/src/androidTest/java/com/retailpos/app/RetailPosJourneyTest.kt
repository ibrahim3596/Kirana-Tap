package com.retailpos.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import java.io.File
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetailPosJourneyTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun captureScreen(name: String) {
        composeRule.waitForIdle()
        val root = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val base = composeRule.activity.getExternalFilesDir(null) ?: composeRule.activity.filesDir
        val folder = File(base, "ui-screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { output ->
            root.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }

    private fun completeOwnerOnboarding() {
        composeRule.onNodeWithText("Mobile number").performTextInput("9876543210")
        composeRule.onNodeWithText("Create a 4-digit PIN").performTextInput("1234")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Skip tutorial").performClick()
    }

    private fun composeTestRuleShopSetup(shopName: String) {
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement(shopName)
        composeRule.onNodeWithText("Save shop profile").performClick()
    }

    @Test
    fun ownerCanSetUpShopAndNavigatePrimaryTabs() {
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        completeOwnerOnboarding()

        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement("Test Kirana")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Test Kirana").assertIsDisplayed()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
        captureScreen("home-dashboard")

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
        composeRule.onNodeWithText("Today's sales, credit and profit").assertIsDisplayed()
        captureScreen("my-sales")
    }

    @Test
    fun cashierCanAddStockedItemCompleteCashBillAndViewReceipt() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement("Counter Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onNodeWithText("Scan barcode items or select loose goods").assertIsDisplayed()
        composeRule.onAllNodesWithText("Add").onFirst().performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()

        composeRule.onNodeWithText("Collect payment").assertIsDisplayed()
        composeRule.onNodeWithText("Cash received (₹)").performTextReplacement("20")
        composeRule.onNodeWithText("Change due: ₹6").assertIsDisplayed()
        composeRule.onNodeWithText("Complete demo sale").performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("cash-receipt")
        composeRule.onNodeWithText("This is a temporary demo receipt, not a saved financial record.").assertIsDisplayed()
        composeRule.onNodeWithText("Share on WhatsApp (preview)").assertIsDisplayed()
    }

    @Test
    fun dashboardUnknownBarcodeCanBeSoldAndCompletedLater() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement("Pending Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Barcode camera preview").assertIsDisplayed()
        composeRule.onNodeWithText("Simulate an unknown barcode").performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
                composeRule.onNodeWithText("Selling price per piece (₹)").performTextInput("25")
        composeRule.onNodeWithText("Add to current bill").performClick()

        composeRule.onNodeWithText("Pending stock setup").assertIsDisplayed()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Complete demo sale").performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Review pending items").performScrollTo().performClick()
        composeRule.onNodeWithText("Pending Items").assertIsDisplayed()
        composeRule.onNodeWithText("New scanned item").assertIsDisplayed()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performTextInput("17")
        composeRule.onNodeWithText("Quantity currently left in your shop").performTextReplacement("5")
        composeRule.onNodeWithText("Save item to stock").performClick()
        composeRule.onNodeWithText("Item added to stock").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()

        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Test barcode value").performTextReplacement("8900000000000")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onNodeWithText("New scanned item").assertIsDisplayed()
    }

    @Test
    fun scannerRejectsQrPaymentPayloads() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Barcode Validation Demo")

        composeRule.onNodeWithText("Make Bill").performClick()
        captureScreen("barcode-scanner")
        composeRule.onNodeWithText("Test barcode value")
            .performTextReplacement("upi://pay?pa=merchant@upi")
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

        composeRule.onNodeWithText("Stock Barcode Items").performClick()
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performTextInput("Coke 250ml")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performTextInput("10")
        composeRule.onNodeWithText("Add to shop stock").performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Coke 250ml")
        composeRule.onNodeWithText("Coke 250ml").assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Stock Loose Items").performClick()
        composeRule.onNodeWithText("Item name").performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performTextInput("15")
        composeRule.onNodeWithText("Add loose item to stock").performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Sugar")
        composeRule.onNodeWithText("Sugar").assertIsDisplayed()
    }

    @Test
    fun ownerCanReceiveAndAdjustExistingStock() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Inventory Demo")

        composeRule.onNodeWithText("Stock").performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Maggi")
        composeRule.onNodeWithText("Receive").performClick()
        composeRule.onNodeWithText("Receive stock").assertIsDisplayed()
        captureScreen("stock-receive")
        composeRule.onNodeWithText("Quantity purchased (pc)").performTextInput("2")
        composeRule.onNodeWithText("Total amount paid (₹)").performTextInput("30")
        composeRule.onNodeWithText("Add stock (demo)").performClick()

        composeRule.onNodeWithText("Adjust").performClick()
        composeRule.onNodeWithText("Adjust stock").assertIsDisplayed()
        captureScreen("stock-adjust")
        composeRule.onNodeWithText("Save adjustment (demo)").performClick()
        composeRule.onNodeWithText("Physical count correction", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ownerCanRecordExpenseWithPaymentMethod() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Expense Demo")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("＋ Expense").performClick()
        composeRule.onNodeWithText("Expense name").performTextInput("Internet bill")
        composeRule.onNodeWithText("Amount (₹)").performTextInput("799")
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText("Save expense (demo)").performClick()

        composeRule.onNodeWithText("Internet bill").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Utilities · UPI", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUdhaarSaleForAnExistingCustomer() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Credit Demo")

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onAllNodesWithText("Add").onFirst().performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performClick()
        composeRule.onNodeWithText("Complete demo sale").performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("Customer: Manoj Kumar · 9423401122").assertIsDisplayed()
    }

    @Test
    fun ownerCanCreateProductAndChangeMasterPriceOutsideCheckout() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Catalogue Demo")

        composeRule.onNodeWithText("Items").performClick()
        composeRule.onNodeWithText("Add manually").performClick()
        composeRule.onNodeWithText("Product name").performTextInput("Test Flour")
        composeRule.onNodeWithText("Selling price (₹ / pc)").performTextInput("30")
        composeRule.onNodeWithText("Purchase / unit cost (₹ / pc)").performTextInput("20")
        composeRule.onNodeWithText("Current stock (pc)").performTextReplacement("5")
        composeRule.onNodeWithText("Low-stock alert at (pc)").performTextReplacement("2")
        composeRule.onNodeWithText("Save product").performClick()

        composeRule.onNodeWithText("Search product or barcode").performTextInput("Test Flour")
        composeRule.onNodeWithText("Test Flour").assertIsDisplayed()
        composeRule.onNodeWithText("Details").performClick()
        composeRule.onNodeWithText("Change selling price").performClick()
        composeRule.onNodeWithText("New selling price (₹ / pc)").performTextReplacement("35")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Selling price").assertIsDisplayed()
        composeRule.onNodeWithText("₹35").assertIsDisplayed()
    }

    @Test
    fun customerAccountAcceptsPartialCollectionAndUpdatesBalance() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Udhaar Demo")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onAllNodesWithText("Open account").onFirst().performClick()
        composeRule.onNodeWithText("Manoj Kumar").assertIsDisplayed()
        composeRule.onNodeWithText("Amount received (₹)").performTextInput("100")
        composeRule.onNodeWithText("Record demo payment").performClick()
        composeRule.onNodeWithText("Customer update").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        composeRule.onNodeWithText("₹153").assertIsDisplayed()
    }

    @Test
    fun cashierCanRecordReturnAgainstOriginalReceipt() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Returns Demo")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onAllNodesWithText("View bill").onFirst().performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performClick()

        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("Record demo return").performClick()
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
        composeRule.onNodeWithText("Intelligent capture").performClick()
        composeRule.onNodeWithText("Low confidence").performClick()
        composeRule.onNodeWithText("Run sample recognition").performClick()
        composeRule.onNodeWithText("Sample recognition complete. Review and correct every suggested field before saving.").assertIsDisplayed()
        captureScreen("capture-low-confidence")
        composeRule.onNodeWithText("Product name").performTextReplacement("Corrected biscuits")
        composeRule.onNodeWithText("Save product").performClick()

        composeRule.onNodeWithText("Corrected biscuits").assertIsDisplayed()
        composeRule.onNodeWithText("Product information", substring = true).assertIsDisplayed()
    }

    @Test
    fun dashboardOpensRankedBestItems() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Best Items Demo")

        composeRule.onNodeWithText("Best Items").performScrollTo().performClick()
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

        composeRule.onAllNodesWithText("Week").onFirst().performClick()
        composeRule.onNodeWithText("Week sales").assertIsDisplayed()

        composeRule.onAllNodesWithText("All time").onFirst().performClick()
        composeRule.onNodeWithText("All time sales").assertIsDisplayed()
    }

    @Test
    fun profileLabelsGeneratedJoiningCodeAsUnverifiedPreview() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Invite Preview Demo")

        composeRule.onNodeWithText("Profile").performClick()
        captureScreen("profile")
        composeRule.onNodeWithText("Generate sample joining code").performClick()
        composeRule.onNodeWithText("Sample joining code · Preview").assertIsDisplayed()
        composeRule.onNodeWithText(
            "This sample code is not verified and cannot grant shop access. Real joining requires invitation verification and shared data sync."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
    }

    @Test
    fun joinScreenClearlyRejectsUnverifiedSixDigitCode() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Join a shop").performClick()
        composeRule.onNodeWithText("Joining code").performTextInput("123456")
        composeRule.onNodeWithText("Join shop").performClick()

        composeRule.onNodeWithText(
            "Invitation verification is not connected yet. No shop access has been granted."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Join a shop").assertIsDisplayed()
    }
}

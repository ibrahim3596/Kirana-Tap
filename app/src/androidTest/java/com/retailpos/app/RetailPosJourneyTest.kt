package com.retailpos.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodes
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
        val root = composeRule.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        val base = composeRule.activity.getExternalFilesDir(null) ?: composeRule.activity.filesDir
        val folder = File(base, "ui-screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { output ->
            root.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }

    private fun completeOwnerOnboarding(captureOnboarding: Boolean = false) {
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        if (captureOnboarding) captureScreen("welcome-owner-auth")
        composeRule.onNodeWithText("Mobile number").performTextInput("9876543210")
        composeRule.onNodeWithText("Create a 4-digit PIN").performTextInput("1234")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Quick shop tour").assertIsDisplayed()
        if (captureOnboarding) captureScreen("tutorial-first-step")
        composeRule.onNodeWithText("Skip tutorial").performClick()
        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        if (captureOnboarding) captureScreen("shop-choice")
    }

    private fun composeTestRuleShopSetup(shopName: String) {
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement(shopName)
        composeRule.onNodeWithText("Save shop profile").performClick()
    }

    @Test
    fun ownerCanSetUpShopAndNavigatePrimaryTabs() {
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        completeOwnerOnboarding(captureOnboarding = true)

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
        composeRule.onNodeWithText("Track sales, credit and profit").assertIsDisplayed()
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
        composeRule.onNodeWithText("Maggi 2-Minute Noodles").performScrollTo()
        composeRule.onNodeWithText("Add").performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()

        composeRule.onNodeWithText("Collect payment").assertIsDisplayed()
        composeRule.onNodeWithText("Cash received (₹)").performTextReplacement("20")
        composeRule.onNodeWithText("Change due: ₹6").assertIsDisplayed()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        captureScreen("cash-receipt")
        composeRule.onNodeWithText("This is a temporary demo receipt, not a saved financial record.").assertIsDisplayed()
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
    fun dashboardUnknownBarcodeCanBeSoldAndCompletedLater() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextReplacement("Pending Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Barcode camera preview").assertIsDisplayed()
        composeRule.onNodeWithText("Simulate an unknown barcode").performClick()
        composeRule.onNodeWithText("Unknown barcode").assertIsDisplayed()
        captureScreen("unknown-barcode-sale")
        composeRule.onNodeWithText("Selling price per piece (₹)").performTextInput("25")
        composeRule.onNodeWithText("Add to current bill").performScrollTo().performClick()

        composeRule.onNodeWithText("Pending stock setup").assertIsDisplayed()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Back").performClick()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Review pending items").performScrollTo().performClick()
        composeRule.onNodeWithText("Pending Items").assertIsDisplayed()
        captureScreen("pending-items")
        composeRule.onAllNodesWithText("New scanned item")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Purchase price per piece (₹)").performTextInput("17")
        composeRule.onNodeWithText("Quantity currently left in your shop").performTextReplacement("5")
        composeRule.onNodeWithText("Save item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Item added to stock").assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("No pending items").assertIsDisplayed()

        composeRule.onNodeWithText("‹ Back").performClick()
        composeRule.onNodeWithText("Make Bill").performClick()
        composeRule.onNodeWithText("Test barcode value").performTextReplacement("8900000000000")
        composeRule.onNodeWithText("Resolve barcode").performClick()
        composeRule.onAllNodesWithText("New scanned item")[0].assertIsDisplayed()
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
        captureScreen("barcode-stock-entry")
        composeRule.onNodeWithText("Simulate scan · Unknown item").performClick()
        composeRule.onNodeWithText("Product name").performTextInput("Coke 250ml")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performTextInput("60")
        composeRule.onNodeWithText("Number of pieces purchased").performTextInput("10")
        composeRule.onNodeWithText("Selling price per piece (₹)").performTextInput("10")
        composeRule.onNodeWithText("Add to shop stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Coke 250ml")
        composeRule.onAllNodesWithText("Coke 250ml")[1].assertIsDisplayed()

        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Stock Loose Items").performClick()
        captureScreen("loose-stock-entry")
        composeRule.onNodeWithText("Item name").performTextInput("Sugar")
        composeRule.onNodeWithText("Total amount paid to distributor (₹)").performTextInput("50")
        composeRule.onNodeWithText("Quantity purchased (kg)").performTextInput("5")
        composeRule.onNodeWithText("Selling price per kg (₹)").performTextInput("15")
        composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Sugar")
        composeRule.onAllNodesWithText("Sugar")[1].assertIsDisplayed()
    }

    @Test
    fun ownerCanReceiveAndAdjustExistingStock() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Inventory Demo")

        composeRule.onNodeWithText("Stock").performClick()
        composeRule.onNodeWithText("Search stock items").performTextInput("Maggi")
        composeRule.onNodeWithText("Maggi 2-Minute Noodles").performScrollTo()
        composeRule.onNodeWithText("Receive").performClick()
        composeRule.onNodeWithText("Receive stock").assertIsDisplayed()
        captureScreen("stock-receive")
        composeRule.onNodeWithText("Quantity purchased (pc)").performTextInput("2")
        composeRule.onNodeWithText("Total amount paid (₹)").performTextInput("30")
        composeRule.onNodeWithText("Add stock (demo)").performScrollTo().performClick()

        composeRule.onNodeWithText("Adjust").performClick()
        composeRule.onNodeWithText("Adjust stock").assertIsDisplayed()
        captureScreen("stock-adjust")
        composeRule.onNodeWithText("Save adjustment (demo)").performScrollTo().performClick()
        composeRule.onNodeWithText("Physical count correction", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun ownerCanRecordExpenseWithPaymentMethod() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Expense Demo")

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("＋ Expense").performClick()
        captureScreen("expense-entry")
        composeRule.onNodeWithText("Expense name").performTextInput("Internet bill")
        composeRule.onNodeWithText("Amount (₹)").performTextInput("799")
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText("Save expense (demo)").performScrollTo().performClick()

        composeRule.onNodeWithText("Internet bill").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Utilities · UPI", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUdhaarSaleForAnExistingCustomer() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Credit Demo")

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onAllNodesWithText("Add")[0].performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Manoj Kumar").performClick()
        captureScreen("udhaar-payment")
        composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Payment: Udhaar").assertIsDisplayed()
        composeRule.onNodeWithText("Customer: Manoj Kumar · 9423401122").assertIsDisplayed()
    }

    @Test
    fun cashierCanCompleteUpiDemoSaleWithoutClaimingPaymentConfirmation() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("UPI Preview Demo")

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onAllNodesWithText("Add")[0].performClick()
        composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
        composeRule.onNodeWithText("UPI").performClick()
        composeRule.onNodeWithText(
            "Prototype only: this preview does not open a UPI app, send a payment request or confirm money received."
        ).assertIsDisplayed()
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
        composeRule.onNodeWithText("Add manually").performClick()
        captureScreen("product-editor")
        composeRule.onNodeWithText("Product name").performTextInput("Test Flour")
        composeRule.onNodeWithText("Selling price (₹ / pc)").performTextInput("0")
        composeRule.onNodeWithText("Purchase / unit cost (₹ / pc)").performTextInput("20")
        composeRule.onNodeWithText("Current stock (pc)").performTextReplacement("5")
        composeRule.onNodeWithText("Low-stock alert at (pc)").performTextReplacement("2")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()
        composeRule.onNodeWithText("Selling price must be greater than zero; enter valid purchase cost and quantities.").assertIsDisplayed()
        composeRule.onNodeWithText("Selling price (₹ / pc)").performTextReplacement("30")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()

        composeRule.onNodeWithText("Search product or barcode").performTextInput("Test Flour")
        composeRule.onAllNodesWithText("Test Flour")[1].assertIsDisplayed()
        composeRule.onNodeWithText("Details").performClick()
        captureScreen("product-detail")
        composeRule.onNodeWithText("Change selling price").performClick()
        captureScreen("product-price-editor")
        composeRule.onNodeWithText("New selling price (₹ / pc)").performTextReplacement("35")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Selling price").assertIsDisplayed()
        composeRule.onNodeWithText("₹35").assertIsDisplayed()
    }

    @Test
    fun ownerCanAddCustomerFindByPhoneAndPreviewWhatsAppReminder() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Customer Creation Demo")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("＋ Add").performClick()
        captureScreen("customer-create")
        composeRule.onNodeWithText("Customer name").performTextInput("Ayesha Rao")
        composeRule.onNodeWithText("Phone number").performTextInput("9123456780")
        composeRule.onNodeWithText("Save customer").performScrollTo().performClick()

        composeRule.onNodeWithText("Search by customer name or phone").performTextInput("9123456780")
        composeRule.onNodeWithText("Ayesha Rao").assertIsDisplayed()
        composeRule.onNodeWithText("Open account").performClick()
        captureScreen("customer-new-account")
        composeRule.onNodeWithText("Preview reminder").performScrollTo().performClick()
        composeRule.onNodeWithText("Preview only").assertIsDisplayed()
        composeRule.onNodeWithText("Preview only — no WhatsApp message was sent.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
    }

    @Test
    fun customerAccountAcceptsPartialCollectionAndUpdatesBalance() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Udhaar Demo")

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onAllNodesWithText("Open account")[0].performClick()
        composeRule.onAllNodesWithText("Manoj Kumar")[0].assertIsDisplayed()
        captureScreen("customer-account")
        composeRule.onNodeWithText("Amount received (₹)").performTextInput("100")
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
        composeRule.onAllNodesWithText("View bill")[0].performScrollTo().performClick()
        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("Start return").performScrollTo().performClick()

        composeRule.onNodeWithText("Process return").assertIsDisplayed()
        composeRule.onNodeWithText("Search receipt, date or customer").performTextInput("INV-1048")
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
        composeRule.onNodeWithText("Intelligent capture").performClick()
        composeRule.onNodeWithText("Low confidence").performClick()
        captureScreen("capture-low-confidence-review")
        composeRule.onNodeWithText("Run sample recognition").performClick()
        composeRule.onNodeWithText("Sample recognition complete. Review and correct every suggested field before saving.").assertIsDisplayed()
        captureScreen("capture-low-confidence")
        composeRule.onNodeWithText("Product name").performTextReplacement("Corrected biscuits")
        composeRule.onNodeWithText("Save product").performScrollTo().performClick()

        composeRule.onAllNodesWithText("Corrected biscuits")[0].assertIsDisplayed()
        composeRule.onNodeWithText("Product information", substring = true).assertIsDisplayed()
    }

    @Test
    fun dashboardOpensRankedBestItems() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Best Items Demo")

        composeRule.onNodeWithText("My Sales").performScrollTo()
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
    fun systemBackReturnsFromPrimaryTabsAndProfileToHome() {
        completeOwnerOnboarding()
        composeTestRuleShopSetup("Back Navigation Demo")

        listOf("Bill", "Items", "Stock", "Udhaar", "Sales").forEach { tab ->
            composeRule.onNodeWithText(tab).performClick()
            composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
        }

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.activity.onBackPressedDispatcher.onBackPressed()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()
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

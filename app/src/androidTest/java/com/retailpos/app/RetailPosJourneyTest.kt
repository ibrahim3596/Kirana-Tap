package com.retailpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText\nimport androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetailPosJourneyTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun completeOwnerOnboarding() {
        composeRule.onNodeWithText("Mobile number").performTextInput("9876543210")
        composeRule.onNodeWithText("Create a 4-digit PIN").performTextInput("1234")
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.onNodeWithText("Skip tutorial").performClick()
    }

    @Test
    fun ownerCanSetUpShopAndNavigatePrimaryTabs() {
        composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
        completeOwnerOnboarding()

        composeRule.onNodeWithText("Set up your shop").assertIsDisplayed()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextInput("Test Kirana")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Test Kirana").assertIsDisplayed()
        composeRule.onNodeWithText("Make Bill").assertIsDisplayed()

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onNodeWithText("Scan barcode items or select loose goods").assertIsDisplayed()

        composeRule.onNodeWithText("Items").performClick()
        composeRule.onNodeWithText("Your shop catalogue").assertIsDisplayed()

        composeRule.onNodeWithText("Stock").performClick()
        composeRule.onNodeWithText("Barcode items and loose items").assertIsDisplayed()

        composeRule.onNodeWithText("Udhaar").performClick()
        composeRule.onNodeWithText("Udhaar and collections").assertIsDisplayed()

        composeRule.onNodeWithText("Sales").performClick()
        composeRule.onNodeWithText("Today's sales, credit and profit").assertIsDisplayed()
    }

    @Test
    fun cashierCanAddStockedItemCompleteCashBillAndViewReceipt() {
        completeOwnerOnboarding()
        composeRule.onNodeWithText("Set up a shop").performClick()
        composeRule.onNodeWithText("Shop name").performTextInput("Counter Demo")
        composeRule.onNodeWithText("Save shop profile").performClick()

        composeRule.onNodeWithText("Bill").performClick()
        composeRule.onNodeWithText("Scan barcode items or select loose goods").assertIsDisplayed()
        composeRule.onAllNodesWithText("Add").onFirst().performClick()
        composeRule.onNodeWithText("Update · Create digital bill ·", substring = true).performClick()

        composeRule.onNodeWithText("Collect payment").assertIsDisplayed()
        composeRule.onNodeWithText("Update · Create digital bill").performClick()

        composeRule.onNodeWithText("Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("This is a temporary demo receipt, not a saved financial record.").assertIsDisplayed()
        composeRule.onNodeWithText("Share on WhatsApp (preview)").assertIsDisplayed()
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

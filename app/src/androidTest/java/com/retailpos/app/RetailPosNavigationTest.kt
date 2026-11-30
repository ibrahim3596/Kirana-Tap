package com.retailpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class RetailPosNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun finishFirstRunAndOpenDashboard() {
        compose.onNodeWithText("Mobile number").performTextInput("9876543210")
        compose.onNodeWithText("Create a 4-digit PIN").performTextInput("1234")
        compose.onNodeWithText("Continue").performClick()

        compose.onNodeWithText("Skip tutorial").performClick()
        compose.onNodeWithText("Set up a shop").performClick()
        compose.onNodeWithText("Shop name").performTextInput("Test Kirana")
        compose.onNodeWithText("Save shop profile").performClick()

        compose.onNodeWithText("Test Kirana").assertIsDisplayed()
        compose.onNodeWithText("Make Bill").assertIsDisplayed()
    }

    @Test
    fun ownerCanCompleteFirstRunAndReachDashboard() {
        finishFirstRunAndOpenDashboard()
    }

    @Test
    fun everyPrimaryTabOpensItsExpectedScreen() {
        finishFirstRunAndOpenDashboard()

        compose.onNodeWithText("Bill", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Make Bill").assertIsDisplayed()

        compose.onAllNodesWithText("Items", useUnmergedTree = true).onLast().performClick()
        compose.onNodeWithText("Products", useUnmergedTree = true).assertIsDisplayed()

        compose.onAllNodesWithText("Stock", useUnmergedTree = true).onLast().performClick()
        compose.onNodeWithText("Stock on hand").assertIsDisplayed()

        compose.onNodeWithText("Udhaar", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Customers").assertIsDisplayed()

        compose.onNodeWithText("Sales", useUnmergedTree = true).performClick()
        compose.onNodeWithText("My Sales").assertIsDisplayed()
    }
}

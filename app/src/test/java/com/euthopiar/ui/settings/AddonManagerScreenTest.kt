package com.euthopiar.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.euthopiar.ui.settings.pages.AddonManagerScreen
import com.euthopiar.ui.theme.EuthopiarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AddonManagerScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun addonManagerDisplaysAllFourTabsAndStoreAndInstallFlows() {
        composeTestRule.setContent {
            EuthopiarTheme {
                AddonManagerScreen(onBack = {})
            }
        }

        composeTestRule.onNodeWithText("Add-on Manager").assertIsDisplayed()
        composeTestRule.onNodeWithText("My Add-ons").assertIsDisplayed()
        composeTestRule.onNodeWithText("Store").assertIsDisplayed()
        composeTestRule.onNodeWithText("Install").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

        // Switch to Store tab
        composeTestRule.onNodeWithText("Store").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ADD-ON STORE", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Featured").assertIsDisplayed()

        // Switch to Install tab
        composeTestRule.onAllNodesWithText("Install")[0].performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Fetch & Preview Manifest").assertIsDisplayed()
    }
}

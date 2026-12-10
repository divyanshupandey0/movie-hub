package com.euthopiar.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.euthopiar.ui.settings.pages.AboutSettingsPage
import com.euthopiar.ui.theme.EuthopiarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AboutOfficialLinksTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aboutSettingsDisplaysOfficialWebsiteTelegramAndDiagnosticsToggle() {
        composeTestRule.setContent {
            EuthopiarTheme {
                AboutSettingsPage(onBack = {})
            }
        }

        composeTestRule.onNodeWithText("Official Links", ignoreCase = true).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Official Website").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Official Telegram Group").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Diagnostic Error Reporting").performScrollTo().assertIsDisplayed()
    }
}

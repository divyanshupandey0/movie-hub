package com.euthopiar.ui.splash

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.euthopiar.ui.theme.EuthopiarTheme
import com.euthopiar.ui.theme.LocalReduceMotion
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AppIgnitionSequenceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        AppLaunchCoordinator.reset()
    }

    @Test
    fun reducedMotionCompletesImmediately() {
        var finished = false
        composeTestRule.setContent {
            EuthopiarTheme {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    AppIgnitionSequence(onIgnitionFinished = { finished = true })
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 2_000L) { finished }
        assertTrue(finished)
    }

    @Test
    fun cinematicIntroRendersWordmarkLettersAndCompletesWhenHomeReady() {
        var finished = false
        AppLaunchCoordinator.notifyHomeDataReady()
        AppLaunchCoordinator.notifyDestinationMode(LaunchDestinationMode.HOME)

        composeTestRule.setContent {
            EuthopiarTheme {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    AppIgnitionSequence(onIgnitionFinished = { finished = true })
                }
            }
        }

        composeTestRule.waitForIdle()
        // Letter-by-letter glyphs for MOVIE HUB are composed
        assertTrue(composeTestRule.onAllNodesWithText("M").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeTestRule.onAllNodesWithText("H").fetchSemanticsNodes().isNotEmpty())

        composeTestRule.waitUntil(timeoutMillis = 6_000L) { finished }
        assertTrue(finished)
    }
}

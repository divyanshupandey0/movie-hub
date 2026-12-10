package com.euthopiar.ui.settings

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.euthopiar.data.profile.ProfileType
import com.euthopiar.data.profile.UserProfile
import com.euthopiar.ui.settings.models.SettingsCategory
import com.euthopiar.ui.settings.models.SettingsPage
import com.euthopiar.ui.settings.models.isVisibleFor
import com.euthopiar.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRootScreenCleanupTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testSettingsRootScreenHidesEcosystemAndPluginsAndShowsRemainingSections() {
        val navigatedRoutes = mutableListOf<String>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SettingsRootScreen(
                    onNavigateToPage = { route -> navigatedRoutes += route }
                )
            }
        }

        val forbiddenLabels = listOf(
            "Ecosystem & Plugins",
            "Integrations",
            "Plugins & Scrapers",
            "All-in-One-Nuvio",
            "FilmSnaps Providers",
            "HDHub4u Provider"
        )
        forbiddenLabels.forEach { label ->
            assertEquals(
                "Removed Settings entry '$label' must not exist in UI",
                0,
                composeTestRule.onAllNodes(hasText(label, ignoreCase = true)).fetchSemanticsNodes().size
            )
        }

        val scrollable = composeTestRule.onNode(hasScrollToNodeAction())

        // Group: GENERAL
        scrollable.performScrollToNode(hasText("General", ignoreCase = true))
        composeTestRule.onNodeWithText("General", ignoreCase = true).assertIsDisplayed()
        scrollable.performScrollToNode(hasText("Playback"))
        composeTestRule.onNodeWithText("Playback").assertIsDisplayed().performClick()
        scrollable.performScrollToNode(hasText("Appearance"))
        composeTestRule.onNodeWithText("Appearance").assertIsDisplayed()

        // Group: ADVANCED
        scrollable.performScrollToNode(hasText("Advanced", ignoreCase = true))
        composeTestRule.onNodeWithText("Advanced", ignoreCase = true).assertIsDisplayed()
        scrollable.performScrollToNode(hasText("Storage & cache"))
        composeTestRule.onNodeWithText("Storage & cache").assertIsDisplayed()

        // Group: ABOUT & Version caption
        scrollable.performScrollToNode(hasText("About", ignoreCase = true))
        composeTestRule.onNodeWithText("About", ignoreCase = true).assertIsDisplayed()
        scrollable.performScrollToNode(hasText("Application Updates"))
        composeTestRule.onNodeWithText("Application Updates").assertIsDisplayed()
        scrollable.performScrollToNode(hasText("About MOVIE HUB"))
        composeTestRule.onNodeWithText("About MOVIE HUB").assertIsDisplayed()
        scrollable.performScrollToNode(hasText("MOVIE HUB v2.1.0 (Production)"))
        composeTestRule.onNodeWithText("MOVIE HUB v2.1.0 (Production)").assertIsDisplayed()

        assertTrue(navigatedRoutes.contains(SettingsPage.Playback.route))
    }

    @Test
    fun testSettingsSearchExcludesEcosystemAndPluginsEntries() {
        val navigatedRoutes = mutableListOf<String>()

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                SettingsRootScreen(
                    onNavigateToPage = { route -> navigatedRoutes += route }
                )
            }
        }

        val searchInput = composeTestRule.onNode(hasSetTextAction())

        listOf("integrations", "plugins", "debrid", "trakt", "nuvio", "filmsnaps", "hdhub4u").forEach { query ->
            searchInput.performTextReplacement(query)
            composeTestRule.onNodeWithText("No matching settings").assertIsDisplayed()
        }

        searchInput.performTextReplacement("playback")
        composeTestRule.onNodeWithText("Default Stream Quality").assertIsDisplayed().performClick()
        assertEquals(listOf(SettingsPage.Playback.route), navigatedRoutes)
    }

    @Test
    fun testVisibilityPolicyAndUnderlyingIntegrationsAndVersion209Intact() {
        val adultProfile = UserProfile(name = "Adult", type = ProfileType.STANDARD, isKids = false)
        val kidsProfile = UserProfile(name = "Kid", type = ProfileType.KIDS, isKids = true)

        listOf(
            SettingsPage.Integrations,
            SettingsPage.Plugins,
            SettingsPage.Nuvio,
            SettingsPage.FilmSnaps,
            SettingsPage.HDHub4u
        ).forEach { hiddenPage ->
            assertFalse("${hiddenPage.name} must be hidden for adult profile", hiddenPage.isVisibleFor(adultProfile))
            assertFalse("${hiddenPage.name} must be hidden for kids profile", hiddenPage.isVisibleFor(kidsProfile))
            assertEquals(SettingsCategory.Ecosystem, hiddenPage.category)
        }

        listOf(
            SettingsPage.Playback,
            SettingsPage.Appearance,
            SettingsPage.Storage,
            SettingsPage.About
        ).forEach { visiblePage ->
            assertTrue("${visiblePage.name} must remain visible", visiblePage.isVisibleFor(adultProfile))
        }

        // Verify underlying integrations & provider implementations remain intact
        listOf(
            "com.euthopiar.core.nuvio.NuvioProvider",
            "com.euthopiar.core.filmsnaps.FilmSnapsProviderManager",
            "com.euthopiar.core.filmsnaps.FilmSnapsPenguProvider",
            "com.euthopiar.core.filmsnaps.FilmSnapsWay2MoviesProvider",
            "com.euthopiar.core.hdhub4u.HDHub4uProvider",
            "com.euthopiar.core.streams.StreamsRepository",
            "com.euthopiar.ui.settings.pages.IntegrationsSettingsPageKt",
            "com.euthopiar.ui.settings.pages.PluginsSettingsPageKt",
            "com.euthopiar.ui.settings.pages.NuvioSettingsPageKt",
            "com.euthopiar.ui.settings.pages.FilmSnapsSettingsPageKt",
            "com.euthopiar.ui.settings.pages.HDHub4uSettingsPageKt"
        ).forEach { className ->
            assertNotNull("Expected preserved class $className", Class.forName(className))
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        assertEquals("2.1.0", pkgInfo.versionName)
        @Suppress("DEPRECATION")
        assertEquals(123, pkgInfo.versionCode)
    }
}

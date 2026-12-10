package com.euthopiar.ads

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.euthopiar.data.ota.OtaConfigParser
import com.euthopiar.data.ota.OtaRemoteConfig
import com.euthopiar.data.ota.OtaValidationResult
import com.euthopiar.data.preferences.NavbarStyle
import com.euthopiar.ui.components.BannerAdLoadState
import com.euthopiar.ui.components.BottomBannerAd
import com.euthopiar.ui.navigation.FloatingNavbar
import com.euthopiar.ui.navigation.NavTab
import com.euthopiar.ui.theme.LocalReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieHubAdIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testManifestDeclaresExactAdMobAppIdAndCredentialsRemainIntact() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        val manifestAppId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")

        assertEquals("ca-app-pub-8573041393512064~3706237175", manifestAppId)
        assertEquals("ca-app-pub-8573041393512064~3706237175", MovieHubAdConfig.ADMOB_APP_ID)
        assertEquals("ca-app-pub-8573041393512064/5973307869", MovieHubAdConfig.PRODUCTION_BANNER_AD_UNIT_ID)
        assertEquals("ca-app-pub-3940256099942544/9214589741", AdMobEnvironment.BANNER_AD_UNIT_ID)
    }

    @Test
    fun testDebugUsesOfficialTestAdUnitAndReleaseUsesProductionAdUnit() {
        val debugResolved = MovieHubAdConfig.resolveBannerAdConfig(
            remoteConfig = OtaRemoteConfig.DEFAULT,
            isDebugBuild = true
        )
        assertTrue(debugResolved.adsEnabled)
        assertTrue(debugResolved.isTestMode)
        assertEquals("ca-app-pub-3940256099942544/9214589741", debugResolved.adUnitId)

        // Release builds resolve directly to the verified Production Banner Ad Unit ID
        val releaseDefault = MovieHubAdConfig.resolveBannerAdConfig(
            remoteConfig = OtaRemoteConfig.DEFAULT,
            isDebugBuild = false
        )
        assertTrue(releaseDefault.adsEnabled)
        assertFalse(releaseDefault.isTestMode)
        assertEquals(MovieHubAdConfig.PRODUCTION_BANNER_AD_UNIT_ID, releaseDefault.adUnitId)

        // Remote kill-switch for production ads disables release serving if turned off
        val releaseDisabledConfig = OtaRemoteConfig.DEFAULT.copy(
            featureFlags = OtaRemoteConfig.DEFAULT.featureFlags +
                (MovieHubAdConfig.REMOTE_FLAG_PRODUCTION_BANNER_ENABLED to false)
        )
        val releaseDisabled = MovieHubAdConfig.resolveBannerAdConfig(
            remoteConfig = releaseDisabledConfig,
            isDebugBuild = false
        )
        assertFalse(releaseDisabled.adsEnabled)
        assertNull(releaseDisabled.adUnitId)
    }

    @Test
    fun testRemoteAndLocalAdDisablementControls() {
        val disabledRemotely = OtaRemoteConfig.DEFAULT.copy(
            featureFlags = OtaRemoteConfig.DEFAULT.featureFlags +
                (MovieHubAdConfig.REMOTE_FLAG_BOTTOM_BANNER_ENABLED to false)
        )
        val fromRemoteOff = MovieHubAdConfig.resolveBannerAdConfig(
            remoteConfig = disabledRemotely,
            isDebugBuild = true
        )
        assertFalse(fromRemoteOff.adsEnabled)
        assertNull(fromRemoteOff.adUnitId)

        val fromLocalOff = MovieHubAdConfig.resolveBannerAdConfig(
            remoteConfig = OtaRemoteConfig.DEFAULT,
            isDebugBuild = true,
            localEnabledOverride = false
        )
        assertFalse(fromLocalOff.adsEnabled)
        assertNull(fromLocalOff.adUnitId)

        // Check OTA parser preserves ad feature flags cleanly
        val json = """
            {
              "config_version": 2,
              "minimum_supported_app_version": "1.0.0",
              "feature_flags": {
                "enable_bottom_banner_ads": false,
                "enable_production_banner_ads": false
              }
            }
        """.trimIndent()
        val parsed = OtaConfigParser.parseAndValidate(json, "2.0.9") as OtaValidationResult.Success
        assertFalse(parsed.config.isFeatureEnabled(MovieHubAdConfig.REMOTE_FLAG_BOTTOM_BANNER_ENABLED, true))
        assertFalse(parsed.config.isFeatureEnabled(MovieHubAdConfig.REMOTE_FLAG_PRODUCTION_BANNER_ENABLED, true))
    }

    @Test
    fun testEligibleAndExcludedRoutesAndRuntimeSuppressors() {
        val activeConfig = MovieHubAdConfig.resolveBannerAdConfig(OtaRemoteConfig.DEFAULT, isDebugBuild = true)

        // Eligible browsing screens
        assertTrue(MovieHubAdConfig.shouldMountBannerAd(NavTab.HOME.route, activeConfig, false, false, false, false))
        assertTrue(MovieHubAdConfig.shouldMountBannerAd(NavTab.SEARCH.route, activeConfig, false, false, false, false))
        assertTrue(MovieHubAdConfig.shouldMountBannerAd(NavTab.LIBRARY.route, activeConfig, false, false, false, false))
        assertTrue(MovieHubAdConfig.shouldMountBannerAd("library?filter=downloads", activeConfig, false, false, false, false))

        // Excluded screens: player, sources, details, settings, profile, auth
        val excludedRoutes = listOf(
            "player/tt123?provider=tmdb",
            "sources/tt123",
            "details/tt123",
            "profile",
            "settings",
            "settings/playback",
            "settings/updates",
            "plugin_manager",
            "downloads",
            ""
        )
        excludedRoutes.forEach { route ->
            assertFalse("Route '$route' must NOT show banner ads", MovieHubAdConfig.isRouteEligibleForBannerAd(route))
            assertFalse(MovieHubAdConfig.shouldMountBannerAd(route, activeConfig, false, false, false, false))
        }

        // Runtime suppressors (PiP, keyboard, walkthrough, dialogs)
        assertFalse(MovieHubAdConfig.shouldMountBannerAd(NavTab.HOME.route, activeConfig, isInPipMode = true, isImeVisible = false, isWalkthroughActive = false, isDialogOrOverlayActive = false))
        assertFalse(MovieHubAdConfig.shouldMountBannerAd(NavTab.SEARCH.route, activeConfig, isInPipMode = false, isImeVisible = true, isWalkthroughActive = false, isDialogOrOverlayActive = false))
        assertFalse(MovieHubAdConfig.shouldMountBannerAd(NavTab.HOME.route, activeConfig, isInPipMode = false, isImeVisible = false, isWalkthroughActive = true, isDialogOrOverlayActive = false))
        assertFalse(MovieHubAdConfig.shouldMountBannerAd(NavTab.HOME.route, activeConfig, isInPipMode = false, isImeVisible = false, isWalkthroughActive = false, isDialogOrOverlayActive = true))
    }

    @Test
    fun testAdManagerSingleInitializationAndAdaptiveSizing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = MovieHubAdManager.getInstance(context)
        manager.initializeIfEnabled(isDebugBuild = true, additionalTestDeviceIds = listOf("TEST_HASH_123"))
        manager.initializeIfEnabled(isDebugBuild = true)

        val compactSize = manager.computeAdaptiveBannerSize(context, 360)
        val tabletSize = manager.computeAdaptiveBannerSize(context, 840)
        assertTrue(compactSize.width >= 300)
        assertTrue(tabletSize.width >= compactSize.width)
    }

    @Test
    fun testBottomBannerCollapsesWhenFailedOrHiddenAndNeverOverlapsNavbar() {
        var reportedHeightDp by mutableStateOf(0.dp)
        var contentBottomPx = 0f
        var bannerTopPx = 0f
        var bannerBottomPx = 0f
        var navbarTopPx = 0f

        var simulatedState by mutableStateOf(BannerAdLoadState.FAILED)
        var hiddenByDialog by mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalReduceMotion provides true) {
                Box(modifier = Modifier.size(width = 360.dp, height = 740.dp)) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onGloballyPositioned { contentBottomPx = it.boundsInRoot().bottom },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Browsing Content")
                        }

                        BottomBannerAd(
                            adUnitId = AdMobEnvironment.BANNER_AD_UNIT_ID,
                            isSdkInitialized = true,
                            isVisuallyHidden = hiddenByDialog,
                            onLoadedHeightChanged = { reportedHeightDp = it },
                            testStateOverride = simulatedState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned {
                                    bannerTopPx = it.boundsInRoot().top
                                    bannerBottomPx = it.boundsInRoot().bottom
                                }
                        )

                        FloatingNavbar(
                            currentRoute = NavTab.HOME.route,
                            style = NavbarStyle.FLOATING,
                            onTabSelected = {},
                            isVisible = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { navbarTopPx = it.boundsInRoot().top }
                        )
                    }
                }
            }
        }

        // 1. Failed/offline ad hides empty container cleanly (0.dp reported)
        composeTestRule.waitForIdle()
        assertEquals(0.dp, reportedHeightDp)
        composeTestRule.onNodeWithTag("bottom_banner_ad_hidden").assertExists()

        // 2. Loaded ad reserves positive space cleanly between content and bottom navigation with 0 overlap
        simulatedState = BannerAdLoadState.LOADED
        composeTestRule.waitForIdle()
        assertTrue("Loaded banner must report height > 0dp", reportedHeightDp > 0.dp)
        composeTestRule.onNodeWithTag("bottom_banner_ad_visible").assertIsDisplayed()
        assertTrue("Content bottom ($contentBottomPx) must not overlap banner top ($bannerTopPx)", contentBottomPx <= bannerTopPx + 1f)
        assertTrue("Banner bottom ($bannerBottomPx) must sit above navbar top ($navbarTopPx)", bannerBottomPx <= navbarTopPx + 1f)

        // 3. Opening a critical dialog/IME hides banner smoothly back to 0.dp without destroying host
        hiddenByDialog = true
        composeTestRule.waitForIdle()
        assertEquals(0.dp, reportedHeightDp)
        composeTestRule.onNodeWithTag("bottom_banner_ad_hidden").assertExists()
    }
}

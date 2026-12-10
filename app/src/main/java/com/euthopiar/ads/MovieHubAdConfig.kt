package com.euthopiar.ads

import androidx.compose.runtime.Immutable
import com.euthopiar.data.ota.OtaRemoteConfig
import com.euthopiar.ui.navigation.NavTab

/**
 * Centralized Google AdMob configuration and routing policy for Movie Hub.
 *
 * Variant separation via [AdMobEnvironment]:
 * - Release builds use the verified production Banner Ad Unit ID and exclude test-device/demo IDs.
 * - Debug builds use Google's official adaptive banner test unit ID for safe development testing.
 */
object MovieHubAdConfig {

    /** Verified Google AdMob App ID declared in AndroidManifest.xml. */
    const val ADMOB_APP_ID = "ca-app-pub-8573041393512064~3706237175"

    /** Production Bottom Banner Ad Unit ID. */
    const val PRODUCTION_BANNER_AD_UNIT_ID = "ca-app-pub-8573041393512064/5973307869"

    /** Centralized local master switch to enable or disable bottom banner ads. */
    const val LOCAL_BANNER_ADS_ENABLED: Boolean = true

    /**
     * Production enablement gate: production ads are enabled for release builds
     * and can still be disabled remotely via [REMOTE_FLAG_PRODUCTION_BANNER_ENABLED].
     */
    const val LOCAL_PRODUCTION_ADS_VERIFIED: Boolean = true

    /** Remote OTA feature flag key for enabling/disabling bottom banner ads globally. */
    const val REMOTE_FLAG_BOTTOM_BANNER_ENABLED = "enable_bottom_banner_ads"

    /** Remote OTA feature flag key for enabling/disabling live production banner serving. */
    const val REMOTE_FLAG_PRODUCTION_BANNER_ENABLED = "enable_production_banner_ads"

    /** Variant-scoped test device IDs (empty in release builds; populated only in debug builds). */
    val DEFAULT_TEST_DEVICE_HASHED_IDS: List<String>
        get() = AdMobEnvironment.TEST_DEVICE_HASHED_IDS

    private val ELIGIBLE_BASE_ROUTES = setOf(
        NavTab.HOME.route,
        NavTab.SEARCH.route,
        NavTab.LIBRARY.route
    )

    @Immutable
    data class ResolvedBannerAdConfig(
        val adsEnabled: Boolean,
        val adUnitId: String?,
        val isTestMode: Boolean
    )

    /**
     * Resolves whether banner ads should be requested and which ad unit ID is active.
     */
    fun resolveBannerAdConfig(
        remoteConfig: OtaRemoteConfig,
        isDebugBuild: Boolean,
        localEnabledOverride: Boolean = LOCAL_BANNER_ADS_ENABLED,
        localProductionVerifiedOverride: Boolean = LOCAL_PRODUCTION_ADS_VERIFIED
    ): ResolvedBannerAdConfig {
        val remoteEnabled = remoteConfig.isFeatureEnabled(
            flagKey = REMOTE_FLAG_BOTTOM_BANNER_ENABLED,
            default = true
        )
        if (!localEnabledOverride || !remoteEnabled) {
            return ResolvedBannerAdConfig(
                adsEnabled = false,
                adUnitId = null,
                isTestMode = isDebugBuild
            )
        }

        if (isDebugBuild) {
            return ResolvedBannerAdConfig(
                adsEnabled = true,
                adUnitId = AdMobEnvironment.BANNER_AD_UNIT_ID,
                isTestMode = AdMobEnvironment.IS_TEST_MODE
            )
        }

        val remoteProdAuthorized = remoteConfig.isFeatureEnabled(
            flagKey = REMOTE_FLAG_PRODUCTION_BANNER_ENABLED,
            default = true
        )
        val productionAllowed = localProductionVerifiedOverride && remoteProdAuthorized
        return if (productionAllowed) {
            ResolvedBannerAdConfig(
                adsEnabled = true,
                adUnitId = PRODUCTION_BANNER_AD_UNIT_ID,
                isTestMode = false
            )
        } else {
            ResolvedBannerAdConfig(
                adsEnabled = false,
                adUnitId = null,
                isTestMode = false
            )
        }
    }

    /**
     * Returns true ONLY for eligible browsing routes (`home`, `search`, `library`).
     * Excludes video player, source selection, details, settings, profile, and auth flows.
     */
    fun isRouteEligibleForBannerAd(route: String?): Boolean {
        if (route.isNullOrBlank()) return false
        val base = route.substringBefore('?').trim().trim('/').lowercase()
        return base in ELIGIBLE_BASE_ROUTES
    }

    /**
     * Final runtime policy check deciding whether the bottom banner ad host can mount.
     */
    fun shouldMountBannerAd(
        route: String?,
        resolvedConfig: ResolvedBannerAdConfig,
        isInPipMode: Boolean,
        isImeVisible: Boolean,
        isWalkthroughActive: Boolean,
        isDialogOrOverlayActive: Boolean
    ): Boolean {
        if (!resolvedConfig.adsEnabled || resolvedConfig.adUnitId.isNullOrBlank()) return false
        if (!isRouteEligibleForBannerAd(route)) return false
        if (isInPipMode || isImeVisible || isWalkthroughActive || isDialogOrOverlayActive) return false
        return true
    }
}

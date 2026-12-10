package com.euthopiar.ads

import android.content.Context
import android.util.Log
import com.euthopiar.BuildConfig
import com.euthopiar.data.ota.OtaConfigManager
import com.euthopiar.data.ota.OtaRemoteConfig
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reusable process-scoped manager for Google AdMob SDK initialization,
 * test-device configuration, adaptive sizing, and remote/local enablement state.
 */
class MovieHubAdManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initializeCalled = AtomicBoolean(false)

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _localAdsEnabledOverride = MutableStateFlow(MovieHubAdConfig.LOCAL_BANNER_ADS_ENABLED)
    val localAdsEnabledOverride: StateFlow<Boolean> = _localAdsEnabledOverride.asStateFlow()

    private val _localProductionVerifiedOverride = MutableStateFlow(MovieHubAdConfig.LOCAL_PRODUCTION_ADS_VERIFIED)

    private val _extraTestDeviceIds = MutableStateFlow<List<String>>(emptyList())

    /**
     * Initializes Google Mobile Ads SDK once per application process on a background thread.
     * Configures test device IDs before initialization in debug/test builds.
     */
    fun initializeIfEnabled(
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        additionalTestDeviceIds: List<String> = emptyList()
    ) {
        if (!_localAdsEnabledOverride.value) return
        if (additionalTestDeviceIds.isNotEmpty()) {
            _extraTestDeviceIds.value = (_extraTestDeviceIds.value + additionalTestDeviceIds).distinct()
        }
        if (initializeCalled.getAndSet(true)) return

        scope.launch {
            try {
                if (isDebugBuild && AdMobEnvironment.IS_TEST_MODE) {
                    val mergedTestIds = (AdMobEnvironment.TEST_DEVICE_HASHED_IDS + _extraTestDeviceIds.value)
                        .filter { it.isNotBlank() }
                        .distinct()
                    if (mergedTestIds.isNotEmpty()) {
                        val currentConfig = MobileAds.getRequestConfiguration()
                        val existingIds = currentConfig.testDeviceIds
                        val requestConfig = currentConfig.toBuilder()
                            .setTestDeviceIds((existingIds + mergedTestIds).distinct())
                            .build()
                        MobileAds.setRequestConfiguration(requestConfig)
                    }
                }

                MobileAds.initialize(appContext) {
                    _isSdkInitialized.value = true
                    Log.d(TAG, "Google Mobile Ads SDK initialized (testMode=${isDebugBuild && AdMobEnvironment.IS_TEST_MODE})")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Google Mobile Ads initialization skipped/failed: ${t.message}")
                _isSdkInitialized.value = false
            }
        }
    }

    /**
     * Allows local runtime enabling/disabling of bottom banner ads without app restart or UI redesign.
     */
    fun setLocalBannerAdsEnabled(enabled: Boolean) {
        _localAdsEnabledOverride.value = enabled
        if (enabled && !initializeCalled.get()) {
            initializeIfEnabled()
        }
    }

    /**
     * Observes the effective banner configuration derived from OTA remote flags,
     * centralized local toggle, and debug/production build safety rules.
     */
    fun observeResolvedBannerConfig(
        otaConfigFlow: StateFlow<OtaRemoteConfig> = OtaConfigManager.getInstance(appContext).config,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): StateFlow<MovieHubAdConfig.ResolvedBannerAdConfig> {
        return combine(
            otaConfigFlow,
            _localAdsEnabledOverride,
            _localProductionVerifiedOverride
        ) { remoteConfig, localEnabled, localProdVerified ->
            MovieHubAdConfig.resolveBannerAdConfig(
                remoteConfig = remoteConfig,
                isDebugBuild = isDebugBuild,
                localEnabledOverride = localEnabled,
                localProductionVerifiedOverride = localProdVerified
            )
        }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = MovieHubAdConfig.resolveBannerAdConfig(
                remoteConfig = otaConfigFlow.value,
                isDebugBuild = isDebugBuild,
                localEnabledOverride = _localAdsEnabledOverride.value,
                localProductionVerifiedOverride = _localProductionVerifiedOverride.value
            )
        )
    }

    /**
     * Computes Google's current-orientation anchored adaptive banner size for the container width.
     */
    fun computeAdaptiveBannerSize(context: Context, availableWidthDp: Int): AdSize {
        val clampedWidthDp = availableWidthDp.coerceAtLeast(300)
        return try {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, clampedWidthDp)
        } catch (_: Throwable) {
            AdSize.BANNER
        }
    }

    companion object {
        private const val TAG = "MovieHubAdManager"

        @Volatile
        private var instance: MovieHubAdManager? = null

        fun getInstance(context: Context): MovieHubAdManager {
            return instance ?: synchronized(this) {
                instance ?: MovieHubAdManager(context.applicationContext).also { instance = it }
            }
        }
    }
}

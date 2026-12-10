package com.euthopiar.ui.components

import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.euthopiar.ads.MovieHubAdManager
import com.euthopiar.ui.theme.LocalAmoledMode
import com.euthopiar.ui.theme.LocalReduceMotion
import com.euthopiar.ui.util.findActivity
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

enum class BannerAdLoadState {
    IDLE,
    LOADING,
    LOADED,
    FAILED
}

/**
 * Reusable anchored adaptive AdMob bottom banner tailored to Movie Hub's black & red styling.
 *
 * - Keeps `0.dp` visual/layout height until an ad actually loads (hides empty space on offline/failure).
 * - Measures the underlying [AdView] at its true adaptive pixel height so AdMob never rejects due to 0-height bounds.
 * - Attaches lifecycle `resume()` / `pause()` / `destroy()` cleanly to prevent leaks.
 */
@Composable
fun BottomBannerAd(
    adUnitId: String,
    isSdkInitialized: Boolean,
    onLoadedHeightChanged: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    isVisuallyHidden: Boolean = false,
    isAmoled: Boolean = LocalAmoledMode.current,
    testStateOverride: BannerAdLoadState? = null
) {
    val context = LocalContext.current
    val activityOrContext = remember(context) { context.findActivity() ?: context }
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = LocalReduceMotion.current
    val isInPreview = LocalInspectionMode.current
    val density = LocalDensity.current
    val latestOnLoadedHeightChanged by rememberUpdatedState(onLoadedHeightChanged)

    if (isInPreview) {
        LaunchedEffect(Unit) { latestOnLoadedHeightChanged(0.dp) }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_banner_ad_host"),
        contentAlignment = Alignment.BottomCenter
    ) {
        val availableWidthDp = remember(maxWidth) {
            maxWidth.value.toInt().coerceAtLeast(300)
        }
        val adManager = remember(activityOrContext) { MovieHubAdManager.getInstance(activityOrContext) }
        val adSize = remember(activityOrContext, availableWidthDp) {
            adManager.computeAdaptiveBannerSize(activityOrContext, availableWidthDp)
        }
        val bannerHeightDp = remember(adSize, density) {
            val px = try {
                adSize.getHeightInPixels(activityOrContext)
            } catch (_: Throwable) {
                0
            }
            if (px > 0) {
                with(density) { px.toDp() }
            } else {
                adSize.height.takeIf { it > 0 }?.dp ?: 50.dp
            }
        }
        val totalContainerHeightDp = bannerHeightDp + 1.dp

        var loadState by remember(adUnitId, availableWidthDp) {
            mutableStateOf(testStateOverride ?: BannerAdLoadState.IDLE)
        }
        var hasRequestedLoad by remember(adUnitId, availableWidthDp) {
            mutableStateOf(false)
        }

        val effectiveLoadState = testStateOverride ?: loadState
        val isVisible = effectiveLoadState == BannerAdLoadState.LOADED && !isVisuallyHidden

        LaunchedEffect(isVisible, totalContainerHeightDp) {
            latestOnLoadedHeightChanged(if (isVisible) totalContainerHeightDp else 0.dp)
        }

        val animatedHeight by animateDpAsState(
            targetValue = if (isVisible) totalContainerHeightDp else 0.dp,
            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "bottomBannerHeight"
        )
        val animatedAlpha by animateFloatAsState(
            targetValue = if (isVisible) 1f else 0f,
            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180),
            label = "bottomBannerAlpha"
        )

        val surfaceColor = if (isAmoled) Color.Black else Color(0xFF070709)
        val topBorderBrush = remember {
            Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF222228),
                    Color(0xFF9E1B1B).copy(alpha = 0.45f),
                    Color(0xFF222228)
                )
            )
        }

        val adView = if (testStateOverride == null) {
            remember(activityOrContext, adUnitId, availableWidthDp) {
                try {
                    AdView(activityOrContext).apply {
                        this.adUnitId = adUnitId
                        setAdSize(adSize)
                        visibility = View.VISIBLE
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                loadState = BannerAdLoadState.LOADED
                            }

                            override fun onAdFailedToLoad(adError: LoadAdError) {
                                Log.w(TAG, "Banner failed to load (${adError.code}): ${adError.message}")
                                loadState = BannerAdLoadState.FAILED
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "AdView creation failed: ${t.message}")
                    loadState = BannerAdLoadState.FAILED
                    null
                }
            }
        } else {
            null
        }

        if (adView != null) {
            LaunchedEffect(adView, isSdkInitialized) {
                if (isSdkInitialized && !hasRequestedLoad) {
                    hasRequestedLoad = true
                    loadState = BannerAdLoadState.LOADING
                    try {
                        adView.loadAd(AdRequest.Builder().build())
                    } catch (t: Throwable) {
                        Log.w(TAG, "Banner loadAd exception: ${t.message}")
                        loadState = BannerAdLoadState.FAILED
                    }
                }
            }

            DisposableEffect(lifecycleOwner, adView) {
                val observer = LifecycleEventObserver { _, event ->
                    try {
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> adView.resume()
                            Lifecycle.Event.ON_PAUSE -> adView.pause()
                            else -> Unit
                        }
                    } catch (_: Throwable) {}
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    try {
                        adView.adListener = object : AdListener() {}
                        adView.destroy()
                        (adView.parent as? ViewGroup)?.removeView(adView)
                    } catch (_: Throwable) {}
                    latestOnLoadedHeightChanged(0.dp)
                }
            }
        } else {
            DisposableEffect(Unit) {
                onDispose {
                    latestOnLoadedHeightChanged(0.dp)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedHeight)
                .clipToBounds()
                .background(surfaceColor)
                .alpha(animatedAlpha)
                .testTag(if (isVisible) "bottom_banner_ad_visible" else "bottom_banner_ad_hidden"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(topBorderBrush)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bannerHeightDp),
                contentAlignment = Alignment.Center
            ) {
                if (adView != null) {
                    AndroidView(
                        factory = { adView },
                        modifier = Modifier
                            .width(availableWidthDp.dp)
                            .requiredHeight(bannerHeightDp)
                    )
                }
            }
        }
    }
}

private const val TAG = "BottomBannerAd"

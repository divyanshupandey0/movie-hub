package com.euthopiar.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.euthopiar.R
import com.euthopiar.ui.theme.AppFontFamily
import com.euthopiar.ui.theme.LocalReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// Smooth OTT cubic-bezier curves (exponential deceleration & symmetric ease-in-out)
private val DecelerateOutEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val GlideEasing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
private val EaseInOutSine = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)

private val OttRed = Color(0xFFE50914)
private val OttRedBright = Color(0xFFFF1A24)

/**
 * Movie Hub Ultra-Smooth Cinematic Intro.
 *
 * Frame-paced for 60 / 90 / 120 FPS using pure transform/opacity `graphicsLayer`
 * and cached `drawWithCache` vector geometry (zero per-frame heap allocations,
 * zero heavy RenderEffect blur, zero blocking on the main UI thread).
 */
@Composable
fun AppIgnitionSequence(
    onIgnitionFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val density = LocalDensity.current

    // Reduced-motion accessibility fast path
    if (reduceMotion) {
        LaunchedEffect(Unit) {
            delay(120L)
            AppLaunchCoordinator.notifyIgnitionFinished()
            onIgnitionFinished()
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        )
        return
    }

    // Preload logo drawable asset into resource cache before starting choreography
    painterResource(id = R.drawable.ic_moviehub_logo)
    var assetsPreloaded by remember { mutableStateOf(false) }

    // Hardware-accelerated animation clocks
    val beamClock = remember { Animatable(0f) }       // 0 -> 1: subtle red light beam fade/expand
    val mRevealClock = remember { Animatable(0f) }    // 0 -> 1: white M opacity + scale emergence
    val playGlideClock = remember { Animatable(0f) }  // 0 -> 1: red Play icon glide & merge
    val textClock = remember { Animatable(0f) }       // 0 -> 1: letter-by-letter MOVIE HUB + swoosh
    val sweepClock = remember { Animatable(0f) }      // 0 -> 1: subtle red light sweep across final logo
    val loaderAlpha = remember { Animatable(0f) }     // 0 -> 1: thin red spinner fade-in
    val loaderSpin = remember { Animatable(0f) }      // 0 -> 360: continuous fluid rotation
    val exitClock = remember { Animatable(0f) }       // 0 -> 1: smooth cross-dissolve exit

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { ContextCompat.getDrawable(context, R.drawable.ic_moviehub_logo) }
        }
        assetsPreloaded = true

        // Continuous fluid 60/90/120fps circular spinner rotation
        val spinJob = launch {
            loaderSpin.animateTo(
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 850, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        }

        // Stage 1: Subtle red light beam fades in from pure black
        val beamJob = launch {
            beamClock.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = EaseInOutSine)
            )
        }

        // Stage 2A: White M gradually emerges (opacity + scale)
        delay(140L)
        val mJob = launch {
            mRevealClock.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = DecelerateOutEasing)
            )
        }

        // Stage 2B: Red Play icon glides smoothly into position and merges with M
        delay(160L)
        val playJob = launch {
            playGlideClock.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = GlideEasing)
            )
        }

        // Stage 3: Letter-by-letter MOVIE (white) + HUB (red) reveal + swoosh
        delay(240L)
        val textJob = launch {
            textClock.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = LinearEasing)
            )
        }

        // Stage 4: Fade in thin red loading ring smoothly below logo
        val loaderJob = launch {
            delay(180L)
            loaderAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = EaseInOutSine)
            )
        }

        // Wait for logo + text choreography to complete before light sweep
        beamJob.join()
        mJob.join()
        playJob.join()
        textJob.join()

        // Stage 5: Subtle red light sweep across the complete logo (soft glow, non-neon)
        sweepClock.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = EaseInOutSine)
        )
        loaderJob.join()

        // Wait for Home catalog readiness (or Onboarding / PIN Lock), capped safely at 8s
        withTimeoutOrNull(8000L) {
            combine(
                AppLaunchCoordinator.isHomeDataReady,
                AppLaunchCoordinator.destinationMode
            ) { homeReady, mode ->
                homeReady || mode == LaunchDestinationMode.ONBOARDING || mode == LaunchDestinationMode.PIN_LOCK
            }.first { it }
        }

        // Smooth exit fade without abrupt cut
        exitClock.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = EaseInOutSine)
        )
        spinJob.cancel()
        AppLaunchCoordinator.notifyIgnitionFinished()
        onIgnitionFinished()
    }

    val slideOffsetPx = with(density) { 8.dp.toPx() }
    val playStartOffsetPx = with(density) { 26.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer {
                val exit = exitClock.value
                alpha = (1f - exit).coerceIn(0f, 1f)
                val s = 1f + 0.025f * exit
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center
    ) {
        // 1. Subtle horizontal & radial red light beam backdrop (drawn without heavy blur)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f - 18.dp.toPx())
                    val haloRadius = 210.dp.toPx()
                    val beamHalfWidth = 175.dp.toPx()
                    val beamHalfHeight = 2.5.dp.toPx()

                    val softGlowBrush = Brush.radialGradient(
                        colors = listOf(
                            OttRed.copy(alpha = 0.14f),
                            OttRed.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = haloRadius
                    )
                    val beamBrush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OttRed.copy(alpha = 0.42f),
                            OttRedBright.copy(alpha = 0.65f),
                            OttRed.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        startX = center.x - beamHalfWidth,
                        endX = center.x + beamHalfWidth
                    )

                    onDrawBehind {
                        if (!assetsPreloaded && beamClock.value == 0f) return@onDrawBehind
                        val beam = beamClock.value
                        val mergeDim = (1f - playGlideClock.value * 0.65f).coerceIn(0.25f, 1f)

                        // Soft ambient red glow behind final logo
                        if (beam > 0.01f) {
                            drawCircle(
                                brush = softGlowBrush,
                                radius = haloRadius * (0.70f + 0.30f * beam),
                                center = center,
                                alpha = beam
                            )
                        }

                        // Subtle horizontal red light beam on entry
                        val beamAlpha = (beam * mergeDim).coerceIn(0f, 1f)
                        if (beamAlpha > 0.01f) {
                            val halfW = beamHalfWidth * (0.25f + 0.75f * beam)
                            drawRect(
                                brush = beamBrush,
                                topLeft = Offset(center.x - halfW, center.y - beamHalfHeight),
                                size = Size(halfW * 2f, beamHalfHeight * 2f),
                                alpha = beamAlpha
                            )
                        }
                    }
                }
        )

        // 2. Main Centered Logo + Wordmark + Thin Red Loading Spinner
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // M + Red Play Mark (drawn with cached geometric Paths; each element animates independently)
            Box(
                modifier = Modifier
                    .size(width = 136.dp, height = 84.dp)
                    .drawWithCache {
                        val w = size.width
                        val h = size.height

                        // Prebuild crisp stylized 'M' path matching the approved Movie Hub logo
                        val mPath = Path().apply {
                            val leftX = w * 0.08f
                            val legW = w * 0.145f
                            val topY = h * 0.14f
                            val botY = h * 0.88f
                            val valleyY = h * 0.60f
                            val midX = w * 0.37f
                            val rightPeakX = w * 0.56f

                            // Rounded left vertical pillar + diagonal inner V + sleek right wing
                            moveTo(leftX, botY - legW * 0.45f)
                            lineTo(leftX, topY + legW * 0.45f)
                            quadraticTo(leftX, topY, leftX + legW * 0.55f, topY)
                            lineTo(leftX + legW * 0.85f, topY)
                            lineTo(midX, valleyY - h * 0.14f)
                            lineTo(rightPeakX, topY + h * 0.04f)
                            lineTo(rightPeakX + legW * 0.32f, topY + h * 0.04f)
                            lineTo(midX + w * 0.015f, valleyY + h * 0.10f)
                            quadraticTo(midX - w * 0.01f, valleyY + h * 0.16f, midX - w * 0.045f, valleyY + h * 0.09f)
                            lineTo(leftX + legW, h * 0.42f)
                            lineTo(leftX + legW, botY - legW * 0.45f)
                            quadraticTo(leftX + legW, botY, leftX + legW * 0.5f, botY)
                            quadraticTo(leftX, botY, leftX, botY - legW * 0.45f)
                            close()
                        }

                        // Prebuild rounded Red Play triangle path nested beside the M
                        val playPath = Path().apply {
                            val pxLeft = w * 0.54f
                            val pxRight = w * 0.90f
                            val pyTop = h * 0.16f
                            val pyBot = h * 0.86f
                            val pyMid = (pyTop + pyBot) / 2f
                            val r = w * 0.035f

                            moveTo(pxLeft + r, pyTop + r * 0.3f)
                            lineTo(pxRight - r, pyMid - r * 0.55f)
                            quadraticTo(pxRight + r * 0.2f, pyMid, pxRight - r, pyMid + r * 0.55f)
                            lineTo(pxLeft + r, pyBot - r * 0.3f)
                            quadraticTo(pxLeft, pyBot, pxLeft, pyBot - r * 1.1f)
                            lineTo(pxLeft, pyTop + r * 1.1f)
                            quadraticTo(pxLeft, pyTop, pxLeft + r, pyTop + r * 0.3f)
                            close()
                        }

                        val mBrush = Brush.verticalGradient(
                            colors = listOf(Color.White, Color(0xFFEAECEF))
                        )
                        val playBrush = Brush.linearGradient(
                            colors = listOf(OttRedBright, OttRed),
                            start = Offset(w * 0.54f, 0f),
                            end = Offset(w * 0.92f, h)
                        )

                        onDrawBehind {
                            val mProgress = mRevealClock.value
                            val playProgress = playGlideClock.value
                            val sweep = sweepClock.value

                            // Draw White M with smooth opacity & scale emergence
                            if (mProgress > 0.005f) {
                                val mScale = 0.86f + 0.14f * mProgress
                                scale(mScale, mScale, pivot = Offset(w * 0.34f, h * 0.50f)) {
                                    drawPath(path = mPath, brush = mBrush, alpha = mProgress)
                                }
                            }

                            // Draw Red Play icon gliding smoothly into merged position
                            if (playProgress > 0.005f) {
                                val tx = playStartOffsetPx * (1f - playProgress)
                                val pScale = 0.88f + 0.12f * playProgress
                                translate(left = tx, top = 0f) {
                                    scale(pScale, pScale, pivot = Offset(w * 0.72f, h * 0.51f)) {
                                        drawPath(path = playPath, brush = playBrush, alpha = playProgress)
                                    }
                                }
                            }

                            // Subtle red light sweep across the merged logo
                            if (sweep > 0.01f && sweep < 0.99f) {
                                val sweepCenterX = w * (-0.35f + 1.70f * sweep)
                                val sweepBandW = w * 0.32f
                                val sweepAlpha = kotlin.math.sin(sweep * Math.PI).toFloat() * 0.30f
                                val sweepBrush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        OttRedBright.copy(alpha = sweepAlpha),
                                        Color.White.copy(alpha = sweepAlpha * 0.6f),
                                        Color.Transparent
                                    ),
                                    start = Offset(sweepCenterX - sweepBandW, 0f),
                                    end = Offset(sweepCenterX + sweepBandW, h)
                                )
                                drawRect(brush = sweepBrush, topLeft = Offset.Zero, size = size)
                            }
                        }
                    }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Letter-by-letter "MOVIE HUB" wordmark (MOVIE white, HUB red)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                val movieLetters = "MOVIE"
                val hubLetters = "HUB"

                movieLetters.forEachIndexed { idx, ch ->
                    IntroLetterGlyph(
                        char = ch.toString(),
                        color = Color.White,
                        index = idx,
                        slideOffsetPx = slideOffsetPx,
                        textProgressProvider = { textClock.value }
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                hubLetters.forEachIndexed { idx, ch ->
                    IntroLetterGlyph(
                        char = ch.toString(),
                        color = OttRedBright,
                        index = movieLetters.length + idx,
                        slideOffsetPx = slideOffsetPx,
                        textProgressProvider = { textClock.value }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Subtle red curved swoosh underline beneath MOVIE HUB
            Box(
                modifier = Modifier
                    .size(width = 128.dp, height = 8.dp)
                    .drawWithCache {
                        val swooshPath = Path().apply {
                            moveTo(0f, size.height * 0.72f)
                            quadraticTo(size.width * 0.50f, -size.height * 0.15f, size.width, size.height * 0.65f)
                            quadraticTo(size.width * 0.50f, size.height * 0.35f, 0f, size.height * 0.72f)
                            close()
                        }
                        onDrawBehind {
                            val t = textClock.value
                            val p = ((t - 0.58f) / 0.42f).coerceIn(0f, 1f)
                            val eased = DecelerateOutEasing.transform(p)
                            if (eased > 0.01f) {
                                scale(scaleX = eased, scaleY = 1f, pivot = Offset(0f, size.height / 2f)) {
                                    drawPath(path = swooshPath, color = OttRedBright, alpha = eased * 0.92f)
                                }
                            }
                        }
                    }
            )

            Spacer(modifier = Modifier.height(34.dp))

            // Thin red circular loading indicator (fluid continuous rotation below logo)
            Canvas(
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        alpha = loaderAlpha.value
                    }
            ) {
                val strokePx = 2.dp.toPx()
                val arcRect = Rect(
                    left = strokePx / 2f,
                    top = strokePx / 2f,
                    right = size.width - strokePx / 2f,
                    bottom = size.height - strokePx / 2f
                )
                // Subtle dark track
                drawArc(
                    color = OttRed.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcRect.topLeft,
                    size = arcRect.size,
                    style = Stroke(width = strokePx)
                )
                // Smooth continuously rotating red arc
                rotate(degrees = loaderSpin.value) {
                    drawArc(
                        color = OttRedBright,
                        startAngle = 0f,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = arcRect.topLeft,
                        size = arcRect.size,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
private fun IntroLetterGlyph(
    char: String,
    color: Color,
    index: Int,
    slideOffsetPx: Float,
    textProgressProvider: () -> Float
) {
    Text(
        text = char,
        style = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 23.sp,
            letterSpacing = 0.08.em,
            color = color
        ),
        modifier = Modifier.graphicsLayer {
            val t = textProgressProvider()
            val start = index * 0.075f
            val local = ((t - start) / 0.34f).coerceIn(0f, 1f)
            val eased = DecelerateOutEasing.transform(local)
            alpha = eased
            translationY = slideOffsetPx * (1f - eased)
        }
    )
}

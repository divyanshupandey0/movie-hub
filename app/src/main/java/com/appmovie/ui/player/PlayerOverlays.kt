package com.appmovie.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appmovie.data.local.FavoriteEntity
import com.appmovie.data.local.HistoryEntity
import com.appmovie.data.model.Episode
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.model.StreamItem
import com.appmovie.data.model.SubtitleItem
import com.appmovie.ui.theme.*
import com.appmovie.ui.components.SupportUnlockDialog
import com.appmovie.ui.viewmodel.MovieViewModel
import com.appmovie.ui.viewmodel.ActiveDownload
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.net.Uri
import android.content.Intent
import com.appmovie.R
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.PasswordVisualTransformation
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt



fun formatPreviewTime(ms: Long): String {
    val totalSec = maxOf(0L, ms / 1000L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d:%02d", hrs, mins, secs)
}

@Composable
fun SeekPreviewPopup(
    seekMs: Long,
    fraction: Float,
    previewPlayer: androidx.media3.exoplayer.ExoPlayer? = null,
    previewSource: Any? = null,
    modifier: Modifier = Modifier
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val previewWidthDp = 136.dp
    val previewHeightDp = 76.dp
    val previewWidthPx = with(density) { previewWidthDp.toPx() }
    val timeBadgeWidthDp = 64.dp
    val timeBadgeWidthPx = with(density) { timeBadgeWidthDp.toPx() }
    var containerWidthPx by remember { mutableStateOf(0f) }

    // Live real-time seeking for preview player
    var lastSeekTriggerTime by remember { mutableStateOf(0L) }
    LaunchedEffect(seekMs, previewPlayer) {
        if (previewPlayer != null) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastSeekTriggerTime > 60L) {
                lastSeekTriggerTime = now
                previewPlayer.seekTo(seekMs)
            } else {
                kotlinx.coroutines.delay(60L)
                lastSeekTriggerTime = android.os.SystemClock.uptimeMillis()
                previewPlayer.seekTo(seekMs)
            }
        }
    }

    // Offline bitmap extraction fallback (for local File)
    val retrieverState = produceState<android.media.MediaMetadataRetriever?>(initialValue = null, key1 = previewSource) {
        value = withContext(kotlinx.coroutines.Dispatchers.IO) {
            when (previewSource) {
                is java.io.File -> {
                    if (previewSource.exists()) {
                        try {
                            val r = android.media.MediaMetadataRetriever()
                            r.setDataSource(previewSource.absolutePath)
                            r
                        } catch (_: Throwable) { null }
                    } else null
                }
                else -> null
            }
        }
    }
    val retriever = retrieverState.value

    DisposableEffect(retriever) {
        onDispose {
            try { retriever?.release() } catch (_: Throwable) {}
        }
    }

    val frameCache = remember { android.util.LruCache<Long, android.graphics.Bitmap>(30) }
    var previewBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val roundedBucket = (seekMs / 1000L) * 1000L
    LaunchedEffect(roundedBucket, retriever) {
        if (retriever != null) {
            val cached = frameCache.get(roundedBucket)
            if (cached != null) {
                previewBitmap = cached
            } else {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val timeUs = maxOf(1000L, seekMs * 1000L)
                        val bmp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                timeUs,
                                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                280,
                                158
                            )
                        } else {
                            retriever.getFrameAtTime(timeUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                        if (bmp != null) {
                            frameCache.put(roundedBucket, bmp)
                            withContext(kotlinx.coroutines.Dispatchers.Main) {
                                previewBitmap = bmp
                            }
                        }
                    } catch (_: Throwable) {}
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .onGloballyPositioned { coordinates ->
                containerWidthPx = coordinates.size.width.toFloat()
            }
    ) {
        val effectiveWidth = if (containerWidthPx > 0f) containerWidthPx else with(density) { 360.dp.toPx() }
        val thumbX = effectiveWidth * fraction.coerceIn(0f, 1f)
        val hasPreview = (previewPlayer != null || previewBitmap != null)
        val popupWidthPx = if (hasPreview) previewWidthPx else timeBadgeWidthPx
        val halfWidth = popupWidthPx / 2f
        val rawX = thumbX - halfWidth
        val clampedX = if (effectiveWidth > popupWidthPx) {
            rawX.coerceIn(0f, effectiveWidth - popupWidthPx)
        } else {
            0f
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(clampedX.roundToInt(), 0) }
        ) {
            // 1. Thumbnail Card (16:9) using TextureView preview_card_player_view
            if (hasPreview) {
                Box(
                    modifier = Modifier
                        .size(previewWidthDp, previewHeightDp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF16161A))
                        .border(1.5.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Seek Frame",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (previewPlayer != null) {
                        AndroidView(
                            factory = { ctx ->
                                val view = android.view.LayoutInflater.from(ctx)
                                    .inflate(com.appmovie.R.layout.preview_card_player_view, null) as androidx.media3.ui.PlayerView
                                view.player = previewPlayer
                                view
                            },
                            update = { view ->
                                if (view.player != previewPlayer) {
                                    view.player = previewPlayer
                                }
                            },
                            onRelease = { view ->
                                view.player = null
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // 2. Floating Time Badge Pill (YouTube/Netflix style)
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.90f), RoundedCornerShape(5.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = formatPreviewTime(seekMs),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun VideoProgressBar(
    currentPositionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinished: (Long) -> Unit,
    onSeekingChanged: ((Boolean, Long, Float) -> Unit)? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFFE50914),
    inactiveColor: Color = Color.White.copy(alpha = 0.35f),
    thumbColor: Color = Color(0xFFE50914)
) {
    val totalMs = maxOf(1L, durationMs)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }

    val currentFraction = if (isDragging) {
        dragFraction
    } else {
        (currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    }

    val currentTotalMs by rememberUpdatedState(totalMs)
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnSeekFinished by rememberUpdatedState(onSeekFinished)
    val currentOnSeekingChanged by rememberUpdatedState(onSeekingChanged)

    Box(
        modifier = modifier
            .height(32.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDragging = true
                    var fraction = (down.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    dragFraction = fraction
                    var targetMs = (fraction * currentTotalMs).toLong()
                    currentOnSeek(targetMs)
                    currentOnSeekingChanged?.invoke(true, targetMs, fraction)

                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null || !change.pressed) {
                            break
                        }
                        change.consume()
                        fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = fraction
                        targetMs = (fraction * currentTotalMs).toLong()
                        currentOnSeek(targetMs)
                        currentOnSeekingChanged?.invoke(true, targetMs, fraction)
                    }

                    isDragging = false
                    currentOnSeekingChanged?.invoke(false, targetMs, fraction)
                    currentOnSeekFinished(targetMs)
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
        ) {
            val centerY = size.height / 2f
            val trackHeight = 2.5.dp.toPx()
            val thumbRadius = if (isDragging) 6.5.dp.toPx() else 4.5.dp.toPx()
            val activeWidth = size.width * currentFraction

            // Inactive (background) Track
            drawLine(
                color = inactiveColor,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // Active (played) Track
            if (activeWidth > 0f) {
                drawLine(
                    color = if (enabled) activeColor else Color.LightGray.copy(alpha = 0.6f),
                    start = Offset(0f, centerY),
                    end = Offset(activeWidth.coerceAtMost(size.width), centerY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            // Single clean circular thumb dot
            if (enabled) {
                drawCircle(
                    color = thumbColor,
                    radius = thumbRadius,
                    center = Offset(activeWidth.coerceIn(0f, size.width), centerY)
                )
            }
        }
    }
}


@Composable
fun FullscreenQuickActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    badge: String? = null,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        } else if (badge != null) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color.White.copy(alpha = 0.18f),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

// Human readable time formatter helper (mm:ss)
@Composable
fun GestureIndicatorHud(
    gestureIndicatorType: String?,
    gestureIndicatorValue: Int,
    modifier: Modifier = Modifier
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = gestureIndicatorType != null,
        enter = fadeIn(tween(100)) + scaleIn(tween(100)),
        exit = fadeOut(tween(250)),
        modifier = modifier
    ) {
        val isVol = gestureIndicatorType == "volume"
        val isBoost = isVol && gestureIndicatorValue > 100
        val icon = if (isVol) {
            if (gestureIndicatorValue == 0) Icons.AutoMirrored.Filled.VolumeMute
            else Icons.AutoMirrored.Filled.VolumeUp
        } else {
            when {
                gestureIndicatorValue < 30 -> Icons.Filled.BrightnessLow
                gestureIndicatorValue < 70 -> Icons.Filled.BrightnessMedium
                else -> Icons.Filled.BrightnessHigh
            }
        }
        val themeColor = if (isBoost) Color(0xFFEF4444) else Color.White
        val maxRange = if (isVol) 200f else 100f
        val fillFrac = (gestureIndicatorValue / maxRange).coerceIn(0f, 1f)
        val valueText = if (isBoost) "$gestureIndicatorValue% (Boost)" else "$gestureIndicatorValue%"

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black.copy(alpha = 0.78f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = themeColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillFrac)
                            .clip(RoundedCornerShape(2.dp))
                            .background(themeColor)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = valueText,
                    color = themeColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun formatTime(milliseconds: Long): String {
    val totalSeconds = maxOf(0L, milliseconds / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format("%d:%02d:%02d", hours, minutes, seconds)
}

@Composable
fun FullscreenPlayerControlsOverlay(
    cleanPlayerTitle: String,
    episodeSubtitle: String?,
    isTvContent: Boolean,
    isPlaying: Boolean,
    showLoadingSpinner: Boolean,
    isCastConnected: Boolean,
    isHardwareDecoder: Boolean,
    selectedSpeed: Float,
    titleLogoUrl: String?,
    ageRating: String?,
    imdbRating: String?,
    isSeeking: Boolean,
    seekPositionMs: Long,
    seekFraction: Float,
    currentProgressMs: Long,
    durationMs: Long,
    previewPlayer: ExoPlayer?,
    onBack: () -> Unit,
    onPip: () -> Unit,
    onCast: () -> Unit,
    onLock: () -> Unit,
    onRewind10: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward10: () -> Unit,
    onTitleLogoError: () -> Unit,
    onOpenSpeed: () -> Unit,
    onToggleDecoder: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekFinished: (Long) -> Unit,
    onSeekingChanged: (Boolean, Long, Float) -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitle: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEpisodes: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Top Bar: Circular Back + Title | Circular PiP, Cast, Lock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .clickable(enabled = false) {}
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = cleanPlayerTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!episodeSubtitle.isNullOrBlank()) {
                        Text(
                            text = episodeSubtitle,
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable(onClick = onPip),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureInPictureAlt,
                        contentDescription = "Picture in Picture",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            1.dp,
                            if (isCastConnected) Color(0xFF10B981) else Color.White.copy(alpha = 0.28f),
                            CircleShape
                        )
                        .clickable(onClick = onCast),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCastConnected) Icons.Filled.CastConnected else Icons.Filled.Cast,
                        contentDescription = "Cast to TV",
                        tint = if (isCastConnected) Color(0xFF10B981) else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable(onClick = onLock),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = "Lock Screen",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Center Controls: -10s, Solid White Play/Pause/Spinner, +10s
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .clickable(enabled = false) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(44.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onRewind10),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay10,
                    contentDescription = "Rewind 10s",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                if (showLoadingSpinner) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        strokeWidth = 2.8.dp,
                        modifier = Modifier.size(30.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onForward10),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Forward10,
                    contentDescription = "Forward 10s",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Bottom Area: Movie Info Row + White Seekbar + Original Bottom Controls & Time
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
                .navigationBarsPadding()
                .clickable(enabled = false) {}
                .padding(bottom = 10.dp)
        ) {
            AnimatedVisibility(
                visible = isSeeking,
                enter = fadeIn(tween(120)) + scaleIn(tween(120)),
                exit = fadeOut(tween(120))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    SeekPreviewPopup(
                        seekMs = seekPositionMs,
                        fraction = seekFraction,
                        previewPlayer = previewPlayer
                    )
                }
            }

            // Movie Info Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    if (!titleLogoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = titleLogoUrl,
                            contentDescription = cleanPlayerTitle,
                            contentScale = ContentScale.Fit,
                            onError = { onTitleLogoError() },
                            modifier = Modifier
                                .heightIn(max = 34.dp)
                                .widthIn(max = 150.dp)
                        )
                    } else {
                        Text(
                            text = cleanPlayerTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 170.dp)
                        )
                    }

                    if (!ageRating.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = ageRating,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (!imdbRating.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "IMDb Rating",
                                tint = Color(0xFFF5C518),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = imdbRating,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val speedText = if (selectedSpeed == 1.0f) "Speed" else "${selectedSpeed}x"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .clickable(onClick = onOpenSpeed)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Playback Speed",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = speedText,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isHardwareDecoder) Color.White.copy(alpha = 0.08f)
                                else CinematicRed.copy(alpha = 0.35f)
                            )
                            .border(
                                1.dp,
                                if (isHardwareDecoder) Color.White.copy(alpha = 0.25f) else CinematicRed,
                                RoundedCornerShape(50)
                            )
                            .clickable(onClick = onToggleDecoder)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isHardwareDecoder) "HW" else "SW",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Full-Width White Seekbar
            VideoProgressBar(
                currentPositionMs = if (isSeeking) seekPositionMs else currentProgressMs,
                durationMs = durationMs,
                onSeek = onSeek,
                onSeekFinished = onSeekFinished,
                onSeekingChanged = onSeekingChanged,
                enabled = true,
                activeColor = Color.White,
                inactiveColor = Color.White.copy(alpha = 0.25f),
                thumbColor = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

            // Bottom Row: Movie Hub's Original Bottom Controls + Episode Selection + Time
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Icon 1: Music Note (Audio / Language Selection)
                    IconButton(onClick = onOpenAudio, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "Audio / Language",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // Icon 2: CC (Subtitle Selection)
                    IconButton(onClick = onOpenSubtitle, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Icon 3: Episode Selection (TV Series only, hidden for movies)
                    if (isTvContent) {
                        IconButton(onClick = onOpenEpisodes, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.SmartDisplay,
                                contentDescription = "Episodes",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Icon 4: Diamond (Video Quality Selection)
                    IconButton(onClick = onOpenQuality, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Diamond,
                            contentDescription = "Quality",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    // Icon 5: Settings (Playback Settings)
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Player Settings",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Text(
                    text = "${formatTime(if (isSeeking) seekPositionMs else currentProgressMs)} / ${formatTime(durationMs)}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun FloatingSkipAndZoomOverlay(
    isControllerVisible: Boolean,
    skipIntroStartSec: Int?,
    skipIntroEndSec: Int?,
    skipOutroStartSec: Int?,
    skipOutroEndSec: Int?,
    currentProgressMs: Long,
    durationMs: Long,
    pinchZoomModeLabel: String?,
    onSkipIntro: (Long) -> Unit,
    onSkipOutro: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
    val introStartMs = skipIntroStartSec?.takeIf { it >= 0 }?.let { it * 1000L }
    val introEndMs = skipIntroEndSec?.takeIf { it > 0 }?.let { it * 1000L }
    val showSkipIntro = introStartMs != null && introEndMs != null &&
        introEndMs > introStartMs && currentProgressMs in introStartMs..introEndMs

    val outroStartMs = skipOutroStartSec?.takeIf { it > 0 }?.let { it * 1000L }
    val outroEndMs = skipOutroEndSec?.takeIf { it > 0 }?.let { it * 1000L } ?: durationMs.takeIf { it > 0L }
    val showSkipOutro = !showSkipIntro && outroStartMs != null && outroEndMs != null &&
        outroEndMs >= outroStartMs && currentProgressMs in outroStartMs..outroEndMs

    val floatingBottomPad = if (isControllerVisible) 156.dp else 28.dp

    if (showSkipIntro && introEndMs != null) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 24.dp, bottom = floatingBottomPad)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                .clickable { onSkipIntro(introEndMs) }
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Skip Intro",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Skip Intro",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    } else if (showSkipOutro) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 24.dp, bottom = floatingBottomPad)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                .clickable(onClick = onSkipOutro)
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Skip Outro",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Skip Outro",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    AnimatedVisibility(
        visible = pinchZoomModeLabel != null,
        enter = fadeIn(tween(120)) + scaleIn(tween(120)),
        exit = fadeOut(tween(200)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 64.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.72f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 7.dp)
        ) {
            Text(
                text = pinchZoomModeLabel.orEmpty(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    }
}

@Composable
fun RightSideGlassPlayerDrawer(
    visible: Boolean,
    title: String,
    headerIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeText: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.12f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(260)
            ) + fadeIn(tween(220)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(220)
            ) + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val drawerShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.41f)
                    .widthIn(min = 290.dp, max = 420.dp)
                    .clip(drawerShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1A1E26).copy(alpha = 0.56f),
                                Color(0xFF101319).copy(alpha = 0.48f),
                                Color(0xFF0A0C10).copy(alpha = 0.58f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        shape = drawerShape
                    )
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.8.dp)
                Spacer(modifier = Modifier.height(12.dp))

                content()
            }
        }
    }
}

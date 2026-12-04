package com.euthopiar.ui.details

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.core.model.EpisodeItem
import com.euthopiar.core.model.MediaDetail
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamsUiState
import com.euthopiar.core.streams.deduplicated
import com.euthopiar.ui.components.tvFocusable
import com.euthopiar.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * DooFlix-style Servers Tab Content.
 * Displays all available, authorized streaming sources as individual cards with:
 * - Server name and number
 * - Audio language badges (Hindi, English, Bengali, Tamil, Multi)
 * - Stream type (HTTP, HLS, DASH, Debrid/Torrent)
 * - Storage/provider information
 * - Verified status
 * - One-click Play button for direct user-controlled playback
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServersTabContent(
    detail: MediaDetail,
    isTv: Boolean,
    selectedSeason: Int,
    selectedEpisode: EpisodeItem?,
    allEpisodes: List<EpisodeItem>,
    streamsUiState: StreamsUiState,
    onSelectEpisode: (EpisodeItem) -> Unit,
    onOpenSeasonSheet: () -> Unit,
    onRefreshServers: () -> Unit,
    onPlayServer: (StreamItem) -> Unit,
    onNavigateToAddons: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val surfaceColor = if (isAmoled) Color(0xFF0C0C0E) else Color(0xFF141418)
    val cardBorderColor = Color.White.copy(alpha = 0.08f)

    // Deduplicate and rank available streams:
    // 1. Hindi audio priority (Verified Hindi -> Hindi Multi -> Original)
    // 2. Quality priority (1080p -> 720p -> 480p -> 360p; exclude >1080p/HDR/DV from top ranks)
    // 3. Verified provider reliability & matchScore
    val availableStreams = remember(streamsUiState.groups) {
        val all = streamsUiState.groups.flatMap { it.streams }.deduplicated()
        all.filterNot { stream ->
            val q = "${stream.quality.orEmpty()} ${stream.name.orEmpty()} ${stream.title.orEmpty()}".lowercase()
            Regex("""(?i)\b(?:4k|uhd|2160p?|1440p?|2k)\b""").containsMatchIn(q)
        }.sortedWith(
            compareByDescending<StreamItem> { stream ->
                val text = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.filename.orEmpty()}".lowercase()
                val verifiedHindi = stream.verifiedAudioLanguages.any { it.equals("hi", true) || it.contains("hindi", true) || it.equals("hin", true) }
                val metaHindi = stream.audioLanguages.any { it.equals("hi", true) || it.contains("hindi", true) || it.equals("hin", true) } ||
                    Regex("""\b(?:hindi|hin)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
                val isMulti = stream.audioLanguages.size > 1 || Regex("""\b(?:multi|dual[\s._-]*audio)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
                when {
                    verifiedHindi && !isMulti -> 140
                    verifiedHindi && isMulti -> 120
                    metaHindi && !isMulti -> 100
                    metaHindi && isMulti -> 85
                    else -> 10
                }
            }.thenByDescending { stream ->
                val text = "${stream.quality.orEmpty()} ${stream.name.orEmpty()} ${stream.title.orEmpty()}".lowercase()
                if (Regex("""(?i)\b(?:hdr10\+?|hdr|dolby[\s._-]*vision|dovi|dv)\b""").containsMatchIn(text)) 0 else 1
            }.thenByDescending { stream ->
                val q = "${stream.quality.orEmpty()} ${stream.name.orEmpty()} ${stream.title.orEmpty()}".lowercase()
                when {
                    q.contains("1080") || q.contains("fhd") -> 4
                    q.contains("720") -> 3
                    q.contains("480") || Regex("""(?i)\bsd\b""").containsMatchIn(q) -> 2
                    q.contains("360") -> 1
                    else -> 3
                }
            }.thenByDescending { stream ->
                when {
                    stream.addonName.contains("Torrentio", ignoreCase = true) -> 90
                    stream.addonName.contains("Plavio", ignoreCase = true) -> 80
                    stream.addonName.contains("MediaFusion", ignoreCase = true) -> 70
                    else -> 50
                }
            }.thenByDescending { it.matchScore }
        )
    }

    val isScanning = streamsUiState.isAnyLoading || streamsUiState.groups.any { it.isLoading }

    val rotationAnim = rememberInfiniteTransition(label = "serverSpin")
    val spinAngle by rotationAnim.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinAngle"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. TV Series Episode Selector Bar
        if (isTv && allEpisodes.isNotEmpty()) {
            val seasonEpisodes = remember(allEpisodes, selectedSeason) {
                allEpisodes.filter { it.seasonNumber == selectedSeason }
                    .ifEmpty { allEpisodes }
            }
            val currentEp = selectedEpisode ?: seasonEpisodes.firstOrNull() ?: allEpisodes.first()
            val currentIndex = seasonEpisodes.indexOfFirst { it.id == currentEp.id }
            val hasPrev = currentIndex > 0
            val hasNext = currentIndex in 0 until (seasonEpisodes.size - 1)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)),
                color = surfaceColor,
                border = BorderStroke(1.dp, cardBorderColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenSeasonSheet() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = null,
                                tint = Accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Season ${currentEp.seasonNumber} • Episode ${currentEp.episodeNumber}",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            )
                            Text(
                                text = currentEp.title.ifBlank { "Episode ${currentEp.episodeNumber}" },
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (hasPrev) onSelectEpisode(seasonEpisodes[currentIndex - 1])
                            },
                            enabled = hasPrev,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Previous Episode",
                                tint = if (hasPrev) TextPrimary else TextTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (hasNext) onSelectEpisode(seasonEpisodes[currentIndex + 1])
                            },
                            enabled = hasNext,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Next Episode",
                                tint = if (hasNext) TextPrimary else TextTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Status & Refresh Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isScanning) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Scanning",
                        tint = Accent,
                        modifier = Modifier
                            .size(14.dp)
                            .rotate(if (reduceMotion) 0f else spinAngle)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (availableStreams.isEmpty()) "Scanning authorized servers..." else "Found ${availableStreams.size} servers (scanning...)",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Accent
                        )
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Success,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${availableStreams.size} Authorized Servers Ready",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary
                        )
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onRefreshServers,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Refresh",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            color = Accent
                        )
                    )
                }
                TextButton(
                    onClick = onNavigateToAddons,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = "Addons",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    )
                }
            }
        }

        // 3. Progressive Server Cards List
        if (availableStreams.isEmpty() && isScanning) {
            // Skeleton shimmer cards while scanning
            repeat(3) { idx ->
                ServerCardSkeleton(index = idx + 1)
            }
        } else if (availableStreams.isEmpty() && !isScanning) {
            // Empty State
            ServerEmptyStateCard(onNavigateToAddons = onNavigateToAddons, onRefresh = onRefreshServers)
        } else {
            availableStreams.forEachIndexed { index, stream ->
                ServerItemCard(
                    index = index + 1,
                    stream = stream,
                    onPlay = { onPlayServer(stream) }
                )
            }
        }
    }
}

/**
 * Individual Server Card displaying detailed provider, language, format, and verification info.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerItemCard(
    index: Int,
    stream: StreamItem,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val surfaceColor = if (isAmoled) Color(0xFF0D0D10) else Color(0xFF16161B)
    val borderColor = Color.White.copy(alpha = 0.08f)

    val serverTitle = remember(stream, index) {
        val provName = stream.addonName.ifBlank { stream.sourceName.orEmpty().ifBlank { "Server" } }
        val qualityStr = stream.quality?.let { " • $it" } ?: ""
        "Server $index • $provName$qualityStr"
    }

    val streamFormat = remember(stream) { resolveStreamFormat(stream) }
    val languages = remember(stream) { extractLanguages(stream) }
    val hasHindi = remember(languages) { languages.contains("Hindi") }

    val storageProviderInfo = remember(stream) {
        val parts = mutableListOf<String>()
        if (stream.isCached) {
            parts.add("Real-Debrid (Cached)")
        } else if (stream.isTorrentStream) {
            parts.add("P2P Torrent")
        } else {
            parts.add("Direct Stream")
        }
        stream.size?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        stream.seeders?.takeIf { it > 0 }?.let { parts.add("Seeds: $it") }
        parts.joinToString(" • ")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { onPlay() },
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Server Name, Number, and Verified Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Server Number Badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Accent.copy(alpha = 0.2f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "SERVER $index",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Accent
                            )
                        )
                    }

                    Text(
                        text = stream.addonName.ifBlank { "Universal" },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val streamQ = stream.quality
                    if (streamQ != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = streamQ,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            )
                        }
                    }
                }

                // Verified Status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Success.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified",
                        tint = Success,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Verified",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Success
                        )
                    )
                }
            }

            // Stream Title / Filename hint
            val displayLabel = stream.title ?: stream.name ?: stream.description
            if (!displayLabel.isNullOrBlank()) {
                Text(
                    text = displayLabel.trim(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = TextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Badges Row: Language, Stream Format, Storage/Host
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Audio Language Badges
                languages.forEach { lang ->
                    val isHindi = lang.equals("Hindi", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isHindi) Color(0xFFF59E0B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .border(
                                width = 0.5.dp,
                                color = if (isHindi) Color(0xFFF59E0B).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = lang,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isHindi) FontWeight.Bold else FontWeight.Medium,
                                color = if (isHindi) Color(0xFFFBBF24) else TextSecondary
                            )
                        )
                    }
                }

                // Stream Format Badge (HTTP, HLS, DASH, DEBRID)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = streamFormat,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                    )
                }

                // Storage / Provider Info
                if (storageProviderInfo.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = storageProviderInfo,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                color = TextTertiary
                            )
                        )
                    }
                }
            }

            // Bottom Action Row with Dedicated Play Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play Server $index",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ServerCardSkeleton(index: Int) {
    val isAmoled = LocalAmoledMode.current
    val surfaceColor = if (isAmoled) Color(0xFF0C0C0E) else Color(0xFF141418)

    val transition = rememberInfiniteTransition(label = "skelAnim")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skelAlpha"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        color = surfaceColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 110.dp, height = 18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha))
                )
                Box(
                    modifier = Modifier
                        .size(width = 65.dp, height = 18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.7f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = alpha * 0.5f))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.6f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.6f))
                )
            }
        }
    }
}

@Composable
fun ServerEmptyStateCard(
    onNavigateToAddons: () -> Unit,
    onRefresh: () -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val surfaceColor = if (isAmoled) Color(0xFF0C0C0E) else Color(0xFF141418)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        color = surfaceColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = TextTertiary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "No Streaming Servers Found",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )
            Text(
                text = "No compatible streams were returned by your active addons or providers. Check your installed addons or re-scan.",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    lineHeight = 18.sp
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Text("Re-Scan", style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp))
                }
                Button(
                    onClick = onNavigateToAddons,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
                ) {
                    Text("Configure Addons", style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

/**
 * Resolves high-level stream format name for badge display.
 */
private fun resolveStreamFormat(stream: StreamItem): String {
    val u = stream.playableDirectUrl?.lowercase() ?: stream.url?.lowercase().orEmpty()
    return when {
        stream.container == StreamContainer.HLS || u.contains(".m3u8") -> "HLS"
        stream.container == StreamContainer.DASH || u.contains(".mpd") -> "DASH"
        stream.isTorrentStream -> if (stream.isCached) "DEBRID" else "TORRENT"
        u.contains(".mp4") -> "HTTP MP4"
        u.contains(".mkv") -> "HTTP MKV"
        else -> "HTTP"
    }
}

/**
 * Normalizes and extracts audio languages including Hindi, English, Bengali, Tamil, etc.
 */
private fun extractLanguages(stream: StreamItem): List<String> {
    val result = linkedSetOf<String>()
    for (l in stream.audioLanguages + stream.verifiedAudioLanguages) {
        val clean = l.trim().lowercase()
        when {
            clean == "hi" || clean == "hin" || clean.contains("hindi") -> result.add("Hindi")
            clean == "en" || clean == "eng" || clean.contains("english") -> result.add("English")
            clean == "bn" || clean == "ben" || clean.contains("bengali") || clean.contains("bangla") -> result.add("Bengali")
            clean == "ta" || clean == "tam" || clean.contains("tamil") -> result.add("Tamil")
            clean == "te" || clean == "tel" || clean.contains("telugu") -> result.add("Telugu")
            clean.contains("multi") || clean.contains("dual") -> result.add("Multi")
            else -> result.add(l.replaceFirstChar { it.uppercase() })
        }
    }

    val text = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.description.orEmpty()}".lowercase()
    if (!result.contains("Hindi") && (text.contains("hindi") || text.contains("hin") || text.contains("bollywood"))) {
        result.add("Hindi")
    }
    if (!result.contains("English") && (text.contains("english") || text.contains("eng"))) {
        result.add("English")
    }
    if (!result.contains("Bengali") && (text.contains("bengali") || text.contains("bangla"))) {
        result.add("Bengali")
    }
    if (!result.contains("Tamil") && (text.contains("tamil") || text.contains("tam"))) {
        result.add("Tamil")
    }
    if (!result.contains("Multi") && (text.contains("multi") || text.contains("dual audio") || text.contains("dual-audio"))) {
        result.add("Multi")
    }

    if (result.isEmpty()) {
        result.add("Multi")
    }
    return result.toList()
}

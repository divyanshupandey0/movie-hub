package com.euthopiar.ui.sources

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.core.model.EpisodeItem
import com.euthopiar.core.model.MediaType
import com.euthopiar.core.model.StreamContainer
import com.euthopiar.core.streams.StreamItem
import com.euthopiar.core.streams.StreamsRepository
import com.euthopiar.core.streams.deduplicated
import com.euthopiar.ui.components.AppTabRow
import com.euthopiar.ui.theme.*

/**
 * DooFlix-Style Source Selection Screen.
 *
 * Mandatory gateway between Media Details and Video Player.
 * Flow: Movie Details -> Play Button -> Source Selection Screen -> Servers / Addons -> User selects source -> Selected source plays.
 *
 * Features:
 * - SERVERS Tab: Stream results from existing Custom APIs (4KHDHub, MoviesMod, DesiFlix, etc.)
 * - ADDONS Tab: Actual stream results from configured Stremio Addons (Torrentio, MediaFusion, PlavioHD, etc.)
 * - Built-in TV Episode selector (for TV series) with isolated streams per episode
 * - Progressive live stream emission without gating on slow providers
 * - Guaranteed exact user-selected playback (no auto-swapping, no silent substitution)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceSelectionScreen(
    mediaId: String,
    title: String? = null,
    mediaTitle: String? = null,
    type: String? = null,
    provider: String? = null,
    episodeData: String? = null,
    season: Int? = null,
    episode: Int? = null,
    initialSeason: Int? = null,
    initialEpisode: Int? = null,
    episodeTitle: String? = null,
    year: Int? = null,
    initialYear: Int? = null,
    imdbId: String? = null,
    onBack: () -> Unit,
    onSelectSource: (stream: StreamItem, season: Int?, episode: Int?, episodeTitle: String?) -> Unit,
    onNavigateToAddonManager: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val effectiveTitle = mediaTitle?.ifBlank { null } ?: title?.ifBlank { null } ?: "Media"
    val effectiveSeason = initialSeason ?: season
    val effectiveEpisode = initialEpisode ?: episode
    val effectiveYear = initialYear ?: year

    val isTv = type.equals("TV_SERIES", ignoreCase = true) ||
               type.equals("ANIME", ignoreCase = true) ||
               type.equals("tv", ignoreCase = true) ||
               (effectiveSeason != null && effectiveSeason > 0)

    val normType = if (isTv) "tv" else "movie"

    var currentSeason by remember(effectiveSeason) { mutableIntStateOf(effectiveSeason ?: 1) }
    var currentEpisode by remember(effectiveEpisode) { mutableIntStateOf(effectiveEpisode ?: 1) }
    var currentEpTitle by remember(episodeTitle) { mutableStateOf(episodeTitle.orEmpty()) }

    // Load streams on enter and when episode changes
    LaunchedEffect(mediaId, normType, currentSeason, currentEpisode, imdbId) {
        StreamsRepository.load(
            type = normType,
            videoId = mediaId,
            season = if (isTv) currentSeason else null,
            episode = if (isTv) currentEpisode else null,
            title = effectiveTitle,
            year = effectiveYear,
            imdbId = imdbId,
            forceRefresh = false
        )
    }

    val streamsUiState by StreamsRepository.uiState.collectAsState()

    val allStreams = remember(streamsUiState.groups) {
        streamsUiState.groups.flatMap { it.streams }.deduplicated()
    }

    // Direct streaming servers include:
    // Any direct server stream (HTTP, HLS, DASH from PlavioHD, Scrapers, Native APIs, or Direct URLs)
    val serverStreams = remember(allStreams) {
        val directServers = allStreams.filter { !it.isTorrentStream && !it.playableDirectUrl.isNullOrBlank() }
        sortStreamsPrioritizingHindiAndQuality(directServers)
    }

    // Addon streams include:
    // All streams originating from Stremio addons (Torrentio, MediaFusion, PlavioHD, etc.) or P2P/Torrents
    val addonStreams = remember(streamsUiState.groups) {
        val addonGroups = streamsUiState.groups.filterNot {
            it.addonId.startsWith("plugin:") || it.addonId.startsWith("native:") || it.addonId.startsWith("nuvio:")
        }
        val streams = addonGroups.flatMap { it.streams }.deduplicated()
        sortStreamsPrioritizingHindiAndQuality(streams)
    }

    val isScanning = streamsUiState.isAnyLoading || streamsUiState.groups.any { it.isLoading }

    // Separate Addon detection count vs Playable stream count metrics
    val configuredAddonsCount = streamsUiState.groups.size
    val queriedAddonsCount = streamsUiState.groups.count { !it.isLoading }
    val addonsWithStreamsCount = streamsUiState.groups.count { it.streams.isNotEmpty() }
    val totalValidStreams = allStreams.size
    val failedGroups = remember(streamsUiState.groups) {
        streamsUiState.groups.filter { !it.isLoading && it.streams.isEmpty() && !it.error.isNullOrBlank() }
    }

    val isAmoled = LocalAmoledMode.current
    val screenBg = if (isAmoled) Color.Black else Background
    val cardBg = if (isAmoled) Color(0xFF0E0E12) else Color(0xFF16161C)
    val cardBorder = Color.White.copy(alpha = 0.08f)

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabTitles = remember(serverStreams.size, addonStreams.size) {
        listOf(
            "Servers (${serverStreams.size})",
            "Addons (${addonStreams.size})"
        )
    }

    val rotationAnim = rememberInfiniteTransition(label = "sourceSpin")
    val spinAngle by rotationAnim.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinAngle"
    )

    Scaffold(
        containerColor = screenBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(screenBg)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE50914))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "SOURCE SELECTOR",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFE50914),
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                            Text(
                                text = effectiveTitle,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = if (isTv) {
                                "Season $currentSeason • Episode $currentEpisode${if (currentEpTitle.isNotBlank()) " - $currentEpTitle" else ""}"
                            } else {
                                "${effectiveYear ?: ""} • Movie".trim().removePrefix("• ")
                            }
                            Text(
                                text = subtitle,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            )
                        }
                    }

                    // Refresh Button
                    IconButton(
                        onClick = {
                            StreamsRepository.load(
                                type = normType,
                                videoId = mediaId,
                                season = if (isTv) currentSeason else null,
                                episode = if (isTv) currentEpisode else null,
                                title = effectiveTitle,
                                year = effectiveYear,
                                imdbId = imdbId,
                                forceRefresh = true
                            )
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Re-scan Sources",
                            tint = if (isScanning) Accent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.rotate(if (isScanning) spinAngle else 0f)
                        )
                    }
                }

                // TV Episode Switcher Bar
                if (isTv) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentEpisode > 1) {
                                        currentEpisode -= 1
                                        currentEpTitle = "Episode $currentEpisode"
                                    }
                                },
                                enabled = currentEpisode > 1,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous Episode",
                                    tint = if (currentEpisode > 1) Color.White else Color.White.copy(alpha = 0.3f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Tv,
                                    contentDescription = null,
                                    tint = Accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "S$currentSeason : E$currentEpisode",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }

                            IconButton(
                                onClick = {
                                    currentEpisode += 1
                                    currentEpTitle = "Episode $currentEpisode"
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Next Episode",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // DooFlix Scanning Progress & Provider Metrics Banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isScanning) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = Accent,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .rotate(spinAngle)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val scanText = if (totalValidStreams > 0) {
                                    "Found $totalValidStreams sources ($queriedAddonsCount/$configuredAddonsCount providers done)..."
                                } else if (configuredAddonsCount > 0) {
                                    "Scanning sources ($queriedAddonsCount/$configuredAddonsCount)..."
                                } else {
                                    "Initializing providers..."
                                }
                                Text(
                                    text = scanText,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Accent
                                    )
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Success,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${serverStreams.size} Servers & ${addonStreams.size} Addons ready",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Success
                                    )
                                )
                            }
                        }

                        // Status Badge
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder)
                        ) {
                            Text(
                                text = "Streams: $totalValidStreams",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (totalValidStreams > 0) Success else TextSecondary
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Detailed Provider Diagnostics & Stream Metrics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Configured: $configuredAddonsCount  •  Queried: $queriedAddonsCount/$configuredAddonsCount  •  Active: $addonsWithStreamsCount",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        )
                    }

                    // Diagnostic reason banner for failed providers
                    if (failedGroups.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF2E1515))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Failed Providers",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Failed (${failedGroups.size}): ${failedGroups.joinToString("; ") { "${it.addonName} [${it.error}]" }}",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 10.sp,
                                    color = Color(0xFFFF8A80)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // DooFlix Tab Row: SERVERS vs ADDONS
                AppTabRow(
                    tabs = tabTitles,
                    selectedTabIndex = selectedTabIndex,
                    onTabSelected = { selectedTabIndex = it },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(screenBg)
        ) {
            when (selectedTabIndex) {
                0 -> {
                    // TAB 0: SERVERS (Custom APIs & Scrapers)
                    ServersListView(
                        streams = serverStreams,
                        isScanning = isScanning,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onPlay = { stream ->
                            onSelectSource(stream, currentSeason, currentEpisode, currentEpTitle.takeIf { it.isNotBlank() })
                        },
                        onNavigateToAddons = onNavigateToAddonManager
                    )
                }
                else -> {
                    // TAB 1: ADDONS (Stremio Addons: Torrentio, MediaFusion, PlavioHD)
                    AddonsListView(
                        streams = addonStreams,
                        isScanning = isScanning,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onPlay = { stream ->
                            onSelectSource(stream, currentSeason, currentEpisode, currentEpTitle.takeIf { it.isNotBlank() })
                        },
                        onNavigateToAddons = onNavigateToAddonManager
                    )
                }
            }
        }
    }
}

/**
 * SERVERS Tab: Stream results from Custom APIs & Scrapers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServersListView(
    streams: List<StreamItem>,
    isScanning: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onPlay: (StreamItem) -> Unit,
    onNavigateToAddons: () -> Unit
) {
    if (streams.isEmpty() && isScanning) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(4) { idx ->
                SourceSkeletonCard(index = idx + 1, isAddon = false)
            }
        }
    } else if (streams.isEmpty() && !isScanning) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Dns,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = "No Direct Streaming Servers Available",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "No direct streaming servers were found for this title. Check the Addons tab for P2P/Debrid streams or tap refresh above.",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.5.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(streams, key = { idx, s -> "${s.addonId}_${s.url}_$idx" }) { index, stream ->
                ServerStreamCard(
                    index = index + 1,
                    stream = stream,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onPlay = { onPlay(stream) }
                )
            }
        }
    }
}

/**
 * Individual Server Card for Custom API / Scraper streams.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerStreamCard(
    index: Int,
    stream: StreamItem,
    cardBg: Color,
    cardBorder: Color,
    onPlay: () -> Unit
) {
    val languages = remember(stream) { extractAudioLanguages(stream) }
    val hasHindi = remember(languages) { languages.contains("Hindi") }
    val format = remember(stream) { resolveStreamFormat(stream) }
    val providerName = stream.addonName.ifBlank { stream.sourceName.orEmpty().ifBlank { "Server" } }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { onPlay() },
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Server Name, Quality, Verified Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Accent.copy(alpha = 0.18f))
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
                        text = providerName,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )

                    val q = stream.quality
                    if (!q.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = q,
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

                // Status Badge
                val status = evaluateSourceStatus(stream)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(status.color.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = when (status) {
                            SourcePlayabilityStatus.VERIFIED -> Icons.Default.CheckCircle
                            SourcePlayabilityStatus.AVAILABLE -> Icons.Default.PlayArrow
                            SourcePlayabilityStatus.SLOW -> Icons.Default.Speed
                            SourcePlayabilityStatus.FAILED -> Icons.Default.ErrorOutline
                            SourcePlayabilityStatus.EXPIRED -> Icons.Default.AccessTime
                            SourcePlayabilityStatus.CHECKING -> Icons.Default.Sync
                        },
                        contentDescription = status.label,
                        tint = status.color,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = status.label,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = status.color
                        )
                    )
                }
            }

            // Stream description / filename
            val desc = stream.title ?: stream.name ?: stream.description
            if (!desc.isNullOrBlank()) {
                Text(
                    text = desc.trim(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = TextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Badges Row: Audio Language, Format, Size
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                languages.forEach { lang ->
                    val isH = lang.equals("Hindi", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isH) Color(0xFFF59E0B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .border(0.5.dp, if (isH) Color(0xFFF59E0B).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = lang,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isH) FontWeight.Bold else FontWeight.Medium,
                                color = if (isH) Color(0xFFFBBF24) else TextSecondary
                            )
                        )
                    }
                }

                // Format
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = format,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                    )
                }

                // File Size
                stream.size?.takeIf { it.isNotBlank() }?.let { sz ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = sz,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                color = TextTertiary
                            )
                        )
                    }
                }
            }

            // Play Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Play Server $index",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    )
                }
            }
        }
    }
}

/**
 * ADDONS Tab: Actual stream results from Stremio Addons (Torrentio, MediaFusion, PlavioHD, etc.).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonsListView(
    streams: List<StreamItem>,
    isScanning: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onPlay: (StreamItem) -> Unit,
    onNavigateToAddons: () -> Unit
) {
    if (streams.isEmpty() && isScanning) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(5) { idx ->
                SourceSkeletonCard(index = idx + 1, isAddon = true)
            }
        }
    } else if (streams.isEmpty() && !isScanning) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Extension,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = "No Addon Streams Found",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "Torrentio, MediaFusion or PlavioHD returned no streams for this title. Try configuring your addons.",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.5.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                )
                Button(
                    onClick = onNavigateToAddons,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
                ) {
                    Text("Configure Addons", style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(streams, key = { idx, s -> "${s.addonName}_${s.filename}_${s.url}_$idx" }) { index, stream ->
                AddonStreamCard(
                    index = index + 1,
                    stream = stream,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onPlay = { onPlay(stream) }
                )
            }
        }
    }
}

/**
 * Individual Addon Stream Card (Torrentio, MediaFusion, PlavioHD, etc.).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonStreamCard(
    index: Int,
    stream: StreamItem,
    cardBg: Color,
    cardBorder: Color,
    onPlay: () -> Unit
) {
    val addonName = stream.addonName.ifBlank { "Stremio Addon" }
    val filename = stream.filename ?: stream.title ?: stream.name ?: "Stream $index"
    val languages = remember(stream) { extractAudioLanguages(stream) }
    val hasHindi = remember(languages) { languages.contains("Hindi") }
    val seeders = stream.seeders
    val providerInfo = remember(stream) {
        when {
            stream.isCached -> "Real-Debrid (Cached)"
            stream.isTorrentStream -> "P2P Torrent"
            stream.playableDirectUrl != null -> "Direct HTTP"
            else -> "Addon Stream"
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { onPlay() },
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header Row: Addon Badge, Provider/Host, Quality
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF8B5CF6).copy(alpha = 0.22f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = addonName.uppercase(),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFA78BFA)
                            )
                        )
                    }

                    val q = stream.quality
                    if (!q.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = q,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            )
                        }
                    }

                    if (stream.isCached) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Success.copy(alpha = 0.18f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "⚡ RD CACHED",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Success
                                )
                            )
                        }
                    }
                }

                // Seeders
                if (seeders != null && seeders > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF10B981).copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Seeds: $seeders",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF34D399)
                            )
                        )
                    }
                }

                // Playability Status
                val addonStatus = evaluateSourceStatus(stream)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(addonStatus.color.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = addonStatus.label,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = addonStatus.color
                        )
                    )
                }
            }

            // Actual file name
            Text(
                text = filename.trim(),
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Badges Row: Language, Size, Provider Info
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                languages.forEach { lang ->
                    val isH = lang.equals("Hindi", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isH) Color(0xFFF59E0B).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                            .border(0.5.dp, if (isH) Color(0xFFF59E0B).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = lang,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isH) FontWeight.Bold else FontWeight.Medium,
                                color = if (isH) Color(0xFFFBBF24) else TextSecondary
                            )
                        )
                    }
                }

                stream.size?.takeIf { it.isNotBlank() }?.let { sz ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = sz,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 10.sp,
                                color = TextTertiary
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = providerInfo,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 10.sp,
                            color = TextTertiary
                        )
                    )
                }
            }

            // Play Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Play Source",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.5.sp,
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
private fun SourceSkeletonCard(index: Int, isAddon: Boolean) {
    val transition = rememberInfiniteTransition(label = "skel")
    val alpha by transition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skelAlpha"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)),
        color = Color(0xFF141418),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 100.dp, height = 16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha))
                )
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.7f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .height(13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = alpha * 0.5f))
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 45.dp, height = 16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.6f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 45.dp, height = 16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = alpha * 0.6f))
                )
            }
        }
    }
}

/**
 * Strict automatic quality guard:
 * Excludes resolutions exceeding 1080p (1440p/2K, 2160p/4K) and HDR/Dolby Vision from automatic preference.
 */
private fun isExceeding1080p(stream: StreamItem): Boolean {
    val q = stream.quality.orEmpty().lowercase()
    val text = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.filename.orEmpty()} ${stream.description.orEmpty()}".lowercase()
    val stripped = text.replace(Regex("""(?i)\b(?:ds4k|4k\s*remaster(?:ed)?|hdrip|hdts|hdtv)\b"""), " ")
    return q.contains("4k") || q.contains("2160") || q.contains("1440") || q.contains("2k") ||
           Regex("""(?i)\b(?:4k|uhd|2160p?|1440p?|2k)\b""").containsMatchIn(stripped)
}

private fun isHdrOrDolbyVision(stream: StreamItem): Boolean {
    val text = "${stream.quality.orEmpty()} ${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.filename.orEmpty()} ${stream.description.orEmpty()}".lowercase()
    return Regex("""(?i)\b(?:hdr10\+?|hdr|dolby[\s._-]*vision|dovi|dv)\b""").containsMatchIn(text)
}

/**
 * Resolution rank for priority ordering (1080P -> 720P -> 480P -> 360P).
 */
private fun getResolutionRank(stream: StreamItem): Int {
    val q = stream.quality.orEmpty().lowercase()
    val text = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.filename.orEmpty()} ${stream.description.orEmpty()}".lowercase()
    return when {
        q.contains("1080") || text.contains("1080p") || q.contains("fhd") || text.contains("fhd") -> 4
        q.contains("720") || text.contains("720p") -> 3
        q.contains("480") || text.contains("480p") || Regex("""(?i)\bsd\b""").containsMatchIn("$q $text") -> 2
        q.contains("360") || text.contains("360p") -> 1
        else -> 3
    }
}

/**
 * Evaluates accurate source playability status without falsely claiming "Verified" before playback.
 */
enum class SourcePlayabilityStatus(val label: String, val color: Color) {
    CHECKING("Checking", Color(0xFFFFB300)),
    AVAILABLE("Available", Color(0xFF64B5F6)),
    VERIFIED("Verified", Color(0xFF4CAF50)),
    SLOW("Slow", Color(0xFFFF9800)),
    FAILED("Failed", Color(0xFFE53935)),
    EXPIRED("Expired", Color(0xFF9E9E9E))
}

private fun evaluateSourceStatus(stream: StreamItem): SourcePlayabilityStatus {
    if (stream.isTorrentStream) {
        val seeders = stream.seeders ?: 0
        return when {
            stream.isCached -> SourcePlayabilityStatus.AVAILABLE
            seeders >= 20 -> SourcePlayabilityStatus.AVAILABLE
            seeders in 1..19 -> SourcePlayabilityStatus.SLOW
            else -> SourcePlayabilityStatus.SLOW
        }
    }
    val url = stream.playableDirectUrl.orEmpty()
    if (url.isBlank()) return SourcePlayabilityStatus.FAILED
    if (stream.matchScore >= 0.90 && stream.verifiedAudioLanguages.isNotEmpty()) {
        return SourcePlayabilityStatus.VERIFIED
    }
    return SourcePlayabilityStatus.AVAILABLE
}

/**
 * Sort helper:
 * 1. Strictly excludes resolutions exceeding 1080p (4K, 2160p, 1440p) and deprioritizes HDR / Dolby Vision
 * 2. Hindi-first audio priority: Verified Hindi -> Hindi Multi-Audio -> Original/Other
 * 3. Quality priority: 1080p -> 720p -> 480p -> 360p
 * 4. Playability status and provider reliability
 */
internal fun sortStreamsPrioritizingHindiAndQuality(streams: List<StreamItem>): List<StreamItem> {
    val eligible = streams.filterNot { isExceeding1080p(it) }
    return eligible.sortedWith(
        compareByDescending<StreamItem> { stream ->
            val langs = extractAudioLanguages(stream)
            val hasVerifiedHindi = stream.verifiedAudioLanguages.any { it.equals("Hindi", ignoreCase = true) || it.equals("hi", ignoreCase = true) || it.equals("hin", ignoreCase = true) }
            val hasHindi = langs.any { it.equals("Hindi", ignoreCase = true) }
            val isMulti = langs.any { it.equals("Multi", ignoreCase = true) } || langs.size > 1
            when {
                hasVerifiedHindi && !isMulti -> 140 // Verified Pure Hindi
                hasVerifiedHindi && isMulti -> 120  // Verified Multi-Audio containing Hindi
                hasHindi && !isMulti -> 100         // Hindi audio
                hasHindi && isMulti -> 85           // Multi-Audio containing Hindi
                else -> 10                          // Original / other language when Hindi is unavailable
            }
        }.thenByDescending { stream ->
            if (isHdrOrDolbyVision(stream)) 0 else 1
        }.thenByDescending { stream ->
            getResolutionRank(stream) // 1080p (4) -> 720p (3) -> 480p (2) -> 360p (1)
        }.thenByDescending { stream ->
            when (evaluateSourceStatus(stream)) {
                SourcePlayabilityStatus.VERIFIED -> 100
                SourcePlayabilityStatus.AVAILABLE -> 80
                SourcePlayabilityStatus.SLOW -> 40
                SourcePlayabilityStatus.CHECKING -> 20
                SourcePlayabilityStatus.EXPIRED -> 10
                SourcePlayabilityStatus.FAILED -> 0
            }
        }.thenByDescending { stream ->
            if (stream.addonName.contains("Torrentio", ignoreCase = true)) 90
            else if (stream.addonName.contains("Plavio", ignoreCase = true)) 80
            else if (stream.addonName.contains("MediaFusion", ignoreCase = true)) 70
            else 50
        }.thenByDescending { it.seeders ?: 0 }
         .thenByDescending { it.matchScore }
    )
}

/**
 * Resolves stream format.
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
 * Normalizes audio languages including Hindi, English, Bengali, Tamil, etc.
 */
private fun extractAudioLanguages(stream: StreamItem): List<String> {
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

    val text = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.filename.orEmpty()} ${stream.description.orEmpty()}".lowercase()
    if (!result.contains("Hindi") && Regex("""\b(?:hindi|hin|bollywood)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("Hindi")
    }
    if (!result.contains("English") && Regex("""\b(?:english|eng)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("English")
    }
    if (!result.contains("Bengali") && Regex("""\b(?:bengali|bangla|ben)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("Bengali")
    }
    if (!result.contains("Tamil") && Regex("""\b(?:tamil|tam)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("Tamil")
    }
    if (!result.contains("Telugu") && Regex("""\b(?:telugu|tel)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("Telugu")
    }
    if (!result.contains("Multi") && Regex("""\b(?:multi|dual[\s._-]*audio)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
        result.add("Multi")
    }

    if (result.isEmpty()) {
        result.add("Original")
    }
    return result.toList()
}

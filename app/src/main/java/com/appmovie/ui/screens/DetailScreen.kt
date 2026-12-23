package com.appmovie.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.appmovie.data.model.Episode
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.network.TmdbOttService
import com.appmovie.data.network.TmdbTitleAssets
import com.appmovie.ui.components.MoviePosterCard
import com.appmovie.ui.components.UniversalDownloadSheet
import com.appmovie.ui.theme.*
import com.appmovie.ui.viewmodel.MovieViewModel
import com.appmovie.util.ImageOptimizer
import com.appmovie.util.TitleMetadataParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(viewModel: MovieViewModel) {
    val subject = viewModel.selectedSubject ?: return
    val isFav by viewModel.isFavoriteFlow(subject.id).collectAsState(false)
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var downloadOptions by remember(subject.id) { mutableStateOf<com.appmovie.download.DownloadOptions?>(null) }
    var isPreparingDownload by remember(subject.id) { mutableStateOf(false) }

    val parsedTitle = remember(subject.id, subject.name, subject.year, subject.dubs) {
        TitleMetadataParser.parse(subject)
    }

    // Official Clear Logo & TMDB enriched metadata (fetched using cleanTitle)
    var tmdbAssets by remember(subject.id) { mutableStateOf(TmdbTitleAssets()) }
    var logoLoadFailed by remember(subject.id) { mutableStateOf(false) }
    var episodeOverviews by remember(subject.id, viewModel.selectedSeason) {
        mutableStateOf<Map<Int, Pair<String, String>>>(emptyMap())
    }

    LaunchedEffect(subject.id) {
        logoLoadFailed = false
        tmdbAssets = TmdbOttService.fetchTitleAssets(
            title = parsedTitle.cleanTitle,
            year = parsedTitle.releaseYear ?: subject.year,
            isTvShow = subject.isTvShow
        )
    }

    LaunchedEffect(tmdbAssets.tmdbId, viewModel.selectedSeason, subject.isTvShow) {
        val tmdbId = tmdbAssets.tmdbId
        if (subject.isTvShow && tmdbId != null && tmdbId > 0) {
            episodeOverviews = TmdbOttService.fetchSeasonEpisodeOverviews(
                tmdbId = tmdbId,
                seasonNumber = viewModel.selectedSeason
            )
        }
    }

    var isDescriptionExpanded by remember(subject.id) { mutableStateOf(false) }
    var selectedTab by remember(subject.id, subject.isTvShow) {
        mutableIntStateOf(0)
    }
    var showSeasonMenu by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var episodeMenuTarget by remember { mutableStateOf<Episode?>(null) }

    fun openDownloadSheet(episode: Episode? = null) {
        if (isPreparingDownload) return
        isPreparingDownload = true
        scope.launch {
            val options = runCatching { viewModel.prepareDownloadOptions(subject, episode) }.getOrNull()
            isPreparingDownload = false
            if (options == null) {
                Toast.makeText(
                    context,
                    "Download options are unavailable for this title",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                downloadOptions = options
            }
        }
    }

    fun triggerPlay() {
        if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
            viewModel.showSupportDialog = true
        } else if (!subject.isTvShow) {
            viewModel.selectMovieDirect()
        } else {
            val firstEp = viewModel.episodesList.firstOrNull()
            if (firstEp != null) {
                viewModel.selectEpisode(firstEp)
            } else {
                viewModel.selectMovieDirect()
            }
        }
    }

    BackHandler {
        viewModel.selectedSubject = null
    }

    // Collapsing header trigger when scrolled past hero
    val showCollapsedHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 280
        }
    }

    val detailTabs = remember(subject.isTvShow) {
        if (subject.isTvShow) listOf("Episodes", "Details & Cast", "More like this")
        else listOf("Details & Cast", "More like this")
    }

    val effectiveLogoUrl = tmdbAssets.logoUrl?.takeIf { !logoLoadFailed && it.isNotBlank() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. HERO BANNER WITH OFFICIAL LOGO OVERLAY
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                ) {
                    val optimalBackdropUrl = remember(subject.backdrop, tmdbAssets.backdropUrl, subject.poster) {
                        val sourceUrl = subject.backdrop?.ifBlank { null }
                            ?: tmdbAssets.backdropUrl?.ifBlank { null }
                            ?: subject.poster
                        ImageOptimizer.getOptimalUrl(sourceUrl, 1080)
                    }
                    val ambientColor = remember(subject.averageHue) {
                        ImageOptimizer.parseAverageHue(subject.averageHue)
                    }
                    val placeholderPainter = remember(subject.blurHash, ambientColor) {
                        ImageOptimizer.getBlurHashPainter(subject.blurHash, 30, 20)
                            ?: androidx.compose.ui.graphics.painter.ColorPainter(ambientColor)
                    }

                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(optimalBackdropUrl)
                            .memoryCacheKey(optimalBackdropUrl)
                            .diskCacheKey(optimalBackdropUrl)
                            .precision(coil.size.Precision.EXACT)
                            .crossfade(true)
                            .build(),
                        contentDescription = subject.name,
                        contentScale = ContentScale.Crop,
                        placeholder = placeholderPainter,
                        error = placeholderPainter,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Multi-stop bottom gradient into PureBlack
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Transparent,
                                        PureBlack.copy(alpha = 0.55f),
                                        PureBlack.copy(alpha = 0.92f),
                                        PureBlack
                                    )
                                )
                            )
                    )

                    // Circular outlined Back Button at top left (no duplicate logo inside hero)
                    Box(
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(top = 14.dp, start = 16.dp)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .clickable { viewModel.selectedSubject = null }
                            .align(Alignment.TopStart)
                            .testTag("detail_close_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 2. OFFICIAL TITLE LOGO + METADATA + PLAY + 6 ACTIONS + SYNOPSIS
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    // Single Official Clear Logo in details section (or cleanTitle text fallback, never both)
                    TitleLogoOrFallback(
                        logoUrl = effectiveLogoUrl,
                        title = parsedTitle.cleanTitle,
                        maxHeight = 76.dp,
                        onError = { logoLoadFailed = true },
                        modifier = Modifier.fillMaxWidth(0.85f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Metadata line: Year • Seasons/Runtime • Genres
                    val metaSegments = buildList {
                        val yr = subject.year?.takeIf { it.isNotBlank() && it != "Not available" }
                            ?: tmdbAssets.releaseDate?.take(4)
                        if (!yr.isNullOrBlank()) add(yr)

                        if (subject.isTvShow) {
                            val seasons = maxOf(subject.totalSeasons, viewModel.seasonsList.size).coerceAtLeast(1)
                            add(if (seasons == 1) "1 Season" else "$seasons Seasons")
                        } else {
                            val dur = subject.duration?.takeIf { it.isNotBlank() && it != "Not available" }
                                ?: tmdbAssets.runtime
                            if (!dur.isNullOrBlank()) add(dur)
                        }

                        val genres = if (subject.genres.isNotEmpty()) subject.genres else tmdbAssets.genres
                        if (genres.isNotEmpty()) {
                            add(genres.take(2).joinToString(", "))
                        }
                    }
                    if (metaSegments.isNotEmpty()) {
                        Text(
                            text = metaSegments.joinToString("  •  "),
                            color = TextGrey,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Compact rounded outlined metadata badges (Age Rating, Quality, Language, IMDb)
                    val ratingVal = subject.rating?.takeIf { it.isNotBlank() && it != "Not available" && it != "0" && it != "0.0" }
                        ?: tmdbAssets.imdbRating
                    val ageBadge = tmdbAssets.ageRating ?: if (subject.isTvShow) "TV-14" else "PG-13"
                    val qualityBadge = parsedTitle.quality ?: "HD"
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetadataOutlinedBadge(text = ageBadge)
                        MetadataOutlinedBadge(text = qualityBadge)
                        if (!parsedTitle.language.isNullOrBlank()) {
                            MetadataOutlinedBadge(text = parsedTitle.language)
                        }
                        if (!ratingVal.isNullOrBlank()) {
                            MetadataOutlinedBadge(text = "IMDb $ratingVal")
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Large full-width white rounded Play button
                    val playInteraction = remember { MutableInteractionSource() }
                    val playPressed by playInteraction.collectIsPressedAsState()
                    val playScale by animateFloatAsState(
                        targetValue = if (playPressed) 0.98f else 1f,
                        animationSpec = tween(100),
                        label = "detail_play_scale"
                    )

                    Button(
                        onClick = { triggerPlay() },
                        interactionSource = playInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .scale(playScale)
                            .testTag("play_movie_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play",
                            color = Color.Black,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 6 Equally Spaced Action Buttons: Watchlist, Playlist, Download, Share, TV, Trailer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DetailActionButton(
                            icon = if (isFav) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            label = "Watchlist",
                            isActive = isFav,
                            onClick = { viewModel.toggleFavorite(subject) },
                            modifier = Modifier.weight(1f)
                        )
                        DetailActionButton(
                            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            label = "Playlist",
                            onClick = { showPlaylistSheet = true },
                            modifier = Modifier.weight(1f)
                        )
                        DetailActionButton(
                            icon = Icons.Outlined.Download,
                            label = if (isPreparingDownload) "Wait..." else "Download",
                            onClick = {
                                if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                    viewModel.showSupportDialog = true
                                } else {
                                    val ep = if (subject.isTvShow) viewModel.episodesList.firstOrNull() else null
                                    openDownloadSheet(ep)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("download_movie_button")
                        )
                        DetailActionButton(
                            icon = Icons.Outlined.Share,
                            label = "Share",
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Watch ${subject.name} on Movie Hub!")
                                }
                                context.startActivity(Intent.createChooser(send, "Share ${subject.name}"))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DetailActionButton(
                            icon = Icons.Outlined.Tv,
                            label = "TV",
                            onClick = {
                                Toast.makeText(context, "Start playback to Cast to TV", Toast.LENGTH_SHORT).show()
                                triggerPlay()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DetailActionButton(
                            icon = Icons.Outlined.Movie,
                            label = "Trailer",
                            onClick = {
                                val key = tmdbAssets.trailerKey
                                val url = if (!key.isNullOrBlank()) {
                                    "https://www.youtube.com/watch?v=$key"
                                } else {
                                    "https://www.youtube.com/results?search_query=${Uri.encode("${subject.name} official trailer")}"
                                }
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Synopsis with More / Less toggle (max 3 lines initially)
                    val synopsis = subject.description.ifBlank { "No description available for this title." }
                    Text(
                        text = synopsis,
                        color = Color(0xFFB8B8BE),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (synopsis.length > 110) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isDescriptionExpanded) "Less" else "More",
                            color = TextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                                .padding(vertical = 2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // 3. DETAILS TABS: Episodes | Details & Cast | More like this
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    detailTabs.forEachIndexed { index, title ->
                        val isSelected = selectedTab == index
                        Column(
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { selectedTab = index }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = title,
                                color = if (isSelected) TextWhite else TextGrey,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (isSelected) 54.dp else 0.dp)
                                    .height(2.5.dp)
                                    .background(if (isSelected) TextWhite else Color.Transparent)
                            )
                        }
                    }
                }
                HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)
            }

            // 4. TAB CONTENT
            val activeTabName = detailTabs.getOrElse(selectedTab) { detailTabs.first() }

            when (activeTabName) {
                "Episodes" -> {
                    // Season selector + episode count + Download Episodes button
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CardDark)
                                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                            .clickable { showSeasonMenu = true }
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Season ${viewModel.selectedSeason}",
                                            color = TextWhite,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = "Select season",
                                            tint = TextWhite,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showSeasonMenu,
                                        onDismissRequest = { showSeasonMenu = false },
                                        containerColor = CardDark
                                    ) {
                                        val seasons = viewModel.seasonsList.ifEmpty { listOf(viewModel.selectedSeason) }
                                        seasons.forEach { s ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Season $s",
                                                        color = if (s == viewModel.selectedSeason) AccentRed else TextWhite,
                                                        fontWeight = if (s == viewModel.selectedSeason) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    showSeasonMenu = false
                                                    viewModel.loadEpisodesForSeason(s)
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = "${viewModel.episodesList.size} eps",
                                    color = TextGrey,
                                    fontSize = 13.sp
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CardDark)
                                    .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        val firstEp = viewModel.episodesList.firstOrNull()
                                        if (firstEp != null) {
                                            if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                                viewModel.showSupportDialog = true
                                            } else {
                                                openDownloadSheet(firstEp)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = "Download Episodes",
                                    tint = TextWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Download Episodes",
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (viewModel.isLoadingEpisodes) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = AccentRed, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                            }
                        }
                    } else if (viewModel.episodesList.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No episodes available for this season", color = TextGrey, fontSize = 14.sp)
                            }
                        }
                    } else {
                        items(viewModel.episodesList, key = { "${it.seasonNumber}_${it.episodeNumber}_${it.episodeId}" }) { ep ->
                            val tmdbEp = episodeOverviews[ep.episodeNumber]
                            val thumbUrl = ep.stillPath.ifBlank { tmdbEp?.second.orEmpty() }.ifBlank { subject.poster }
                            val epDesc = tmdbEp?.first?.takeIf { it.isNotBlank() }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                            viewModel.showSupportDialog = true
                                        } else {
                                            viewModel.selectEpisode(ep)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Landscape thumbnail
                                AsyncImage(
                                    model = ImageOptimizer.getOptimalUrl(thumbUrl, 400),
                                    contentDescription = ep.title,
                                    contentScale = ContentScale.Crop,
                                    placeholder = androidx.compose.ui.graphics.painter.ColorPainter(CardDark),
                                    error = androidx.compose.ui.graphics.painter.ColorPainter(CardDark),
                                    modifier = Modifier
                                        .size(width = 112.dp, height = 64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardDark)
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    val displayTitle = ep.title.ifBlank { "Episode ${ep.episodeNumber}" }
                                    val formattedTitle = if (displayTitle.startsWith("${ep.episodeNumber}.")) {
                                        displayTitle
                                    } else {
                                        "${ep.episodeNumber}. $displayTitle"
                                    }
                                    Text(
                                        text = formattedTitle,
                                        color = TextWhite,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!epDesc.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = epDesc,
                                            color = TextGrey,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (ep.duration.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = ep.duration,
                                            color = TextGrey,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Outlined rounded square download button
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CardDark)
                                        .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            if ((viewModel.isCastle || viewModel.isAniFam) && !viewModel.refreshPremiumUnlockStatus()) {
                                                viewModel.showSupportDialog = true
                                            } else {
                                                openDownloadSheet(ep)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = "Download Episode",
                                        tint = TextWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                // 3-dot overflow menu
                                Box {
                                    IconButton(
                                        onClick = { episodeMenuTarget = ep },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = "More options",
                                            tint = TextGrey,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = episodeMenuTarget == ep,
                                        onDismissRequest = { episodeMenuTarget = null },
                                        containerColor = CardDark
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Play Episode", color = TextWhite) },
                                            onClick = {
                                                episodeMenuTarget = null
                                                viewModel.selectEpisode(ep)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Download Episode", color = TextWhite) },
                                            onClick = {
                                                episodeMenuTarget = null
                                                openDownloadSheet(ep)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share", color = TextWhite) },
                                            onClick = {
                                                episodeMenuTarget = null
                                                val send = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, "Watching ${subject.name} S${ep.seasonNumber}E${ep.episodeNumber} on Movie Hub!")
                                                }
                                                context.startActivity(Intent.createChooser(send, "Share Episode"))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                "Details & Cast" -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Synopsis",
                                color = TextWhite,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subject.description.ifBlank { "No synopsis available." },
                                color = Color(0xFFB8B8BE),
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )

                            HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)

                            val genresStr = (if (subject.genres.isNotEmpty()) subject.genres else tmdbAssets.genres).joinToString(", ")
                            if (genresStr.isNotBlank()) DetailInfoRow("Genres", genresStr)

                            val releaseStr = tmdbAssets.releaseDate ?: subject.year
                            if (!releaseStr.isNullOrBlank()) DetailInfoRow("Release Date", releaseStr)

                            val runtimeStr = subject.duration?.takeIf { it.isNotBlank() && it != "Not available" } ?: tmdbAssets.runtime
                            if (!runtimeStr.isNullOrBlank()) DetailInfoRow("Runtime", runtimeStr)

                            val langStr = when {
                                subject.dubs.isNotEmpty() -> subject.dubs.joinToString(", ")
                                !tmdbAssets.language.isNullOrBlank() -> tmdbAssets.language!!
                                else -> null
                            }
                            if (!langStr.isNullOrBlank()) DetailInfoRow("Language", langStr)

                            if (!tmdbAssets.director.isNullOrBlank()) DetailInfoRow("Director / Creator", tmdbAssets.director!!)

                            val ratingStr = subject.rating?.takeIf { it.isNotBlank() && it != "Not available" && it != "0" } ?: tmdbAssets.imdbRating
                            if (!ratingStr.isNullOrBlank()) DetailInfoRow("IMDb Rating", "$ratingStr / 10")

                            val castList = if (subject.cast.isNotEmpty()) subject.cast else tmdbAssets.cast
                            if (castList.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (viewModel.isAniFam) "Characters" else "Cast",
                                    color = TextWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(castList) { actor ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(76.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(62.dp)
                                                    .clip(CircleShape)
                                                    .background(CardDark)
                                                    .border(1.dp, CardBorder, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (actor.avatar.isNotBlank()) {
                                                    AsyncImage(
                                                        model = actor.avatar,
                                                        contentDescription = actor.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                                    )
                                                } else {
                                                    Icon(Icons.Filled.Person, contentDescription = null, tint = TextGrey, modifier = Modifier.size(28.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = actor.name,
                                                color = TextWhite,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                            if (actor.role.isNotBlank()) {
                                                Text(
                                                    text = actor.role,
                                                    color = TextGrey,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "More like this" -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp)
                        ) {
                            if (viewModel.detailRecommendations.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No similar titles found", color = TextGrey, fontSize = 14.sp)
                                }
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(viewModel.detailRecommendations) { movie ->
                                        MoviePosterCard(
                                            movie = movie,
                                            onClick = { viewModel.selectSubject(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.navigationBarsPadding().height(36.dp))
            }
        }

        // 5. COLLAPSING STICKY TOP TOOLBAR
        AnimatedVisibility(
            visible = showCollapsedHeader,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xEB09090C))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF141418))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable { viewModel.selectedSubject = null },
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

                TitleLogoOrFallback(
                    logoUrl = effectiveLogoUrl,
                    title = parsedTitle.cleanTitle,
                    maxHeight = 30.dp,
                    fallbackFontSize = 18.sp,
                    onError = { logoLoadFailed = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Universal Download Sheet
        downloadOptions?.let { options ->
            UniversalDownloadSheet(
                options = options,
                resolveVariant = { opts, resId, ep -> viewModel.resolveDownloadVariant(opts, resId, ep) },
                onDismiss = { downloadOptions = null },
                onConfirm = { choice ->
                    downloadOptions = null
                    viewModel.downloadWithChoice(context, options.subject, choice)
                }
            )
        }

        // Add to Playlist Bottom Sheet
        if (showPlaylistSheet) {
            var playlists by remember { mutableStateOf(PlaylistLocalStore.load(context)) }
            ModalBottomSheet(
                onDismissRequest = { showPlaylistSheet = false },
                containerColor = CardDark,
                contentColor = TextWhite
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text("Save to Playlist", color = TextWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newPlaylistTitle,
                            onValueChange = { newPlaylistTitle = it },
                            placeholder = { Text("New playlist name", color = TextGrey) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextWhite,
                                unfocusedTextColor = TextWhite,
                                focusedBorderColor = AccentRed,
                                unfocusedBorderColor = CardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val title = newPlaylistTitle.trim()
                                if (title.isNotEmpty()) {
                                    val newItem = UserPlaylistItem(subject.id, subject.name, subject.poster, subject.isTvShow)
                                    val newPl = UserPlaylist("pl_${System.currentTimeMillis()}", title, listOf(newItem))
                                    val updated = listOf(newPl) + playlists
                                    playlists = updated
                                    PlaylistLocalStore.save(context, updated)
                                    newPlaylistTitle = ""
                                    showPlaylistSheet = false
                                    Toast.makeText(context, "Added to \"$title\"", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                        ) {
                            Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    playlists.forEach { pl ->
                        val alreadyIn = pl.items.any { it.id == subject.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val updated = playlists.map { existing ->
                                        if (existing.id == pl.id) {
                                            val newItems = if (alreadyIn) {
                                                existing.items.filterNot { it.id == subject.id }
                                            } else {
                                                existing.items + UserPlaylistItem(subject.id, subject.name, subject.poster, subject.isTvShow)
                                            }
                                            existing.copy(items = newItems)
                                        } else existing
                                    }
                                    playlists = updated
                                    PlaylistLocalStore.save(context, updated)
                                    Toast.makeText(
                                        context,
                                        if (alreadyIn) "Removed from ${pl.title}" else "Added to ${pl.title}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showPlaylistSheet = false
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(pl.title, color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text("${pl.items.size} titles", color = TextGrey, fontSize = 12.sp)
                            }
                            Icon(
                                imageVector = if (alreadyIn) Icons.Filled.CheckCircle else Icons.Outlined.AddCircleOutline,
                                contentDescription = null,
                                tint = if (alreadyIn) AccentRed else TextGrey
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TitleLogoOrFallback(
    logoUrl: String?,
    title: String,
    maxHeight: Dp,
    fallbackFontSize: androidx.compose.ui.unit.TextUnit = 30.sp,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!logoUrl.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(logoUrl)
                .memoryCacheKey(logoUrl)
                .diskCacheKey(logoUrl)
                .crossfade(true)
                .build(),
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            onError = { onError() },
            modifier = modifier.heightIn(max = maxHeight)
        )
    } else {
        Text(
            text = title.uppercase(),
            color = TextWhite,
            fontSize = fallbackFontSize,
            lineHeight = (fallbackFontSize.value + 4).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    }
}

@Composable
private fun MetadataOutlinedBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0D0D10))
            .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = TextWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DetailActionButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isActive) AccentRed.copy(alpha = 0.16f) else Color(0xFF0E0E12))
                .border(1.dp, if (isActive) AccentRed else CardBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) AccentRed else TextWhite,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            color = if (isActive) TextWhite else TextGrey,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = TextGrey,
            fontSize = 13.sp,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            color = TextWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

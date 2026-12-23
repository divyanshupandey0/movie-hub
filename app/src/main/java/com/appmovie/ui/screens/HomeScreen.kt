package com.appmovie.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WifiOff
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.appmovie.data.network.HomeCuratedFeeds
import com.appmovie.data.network.OttPlatform
import com.appmovie.data.network.TmdbOttService
import com.appmovie.data.model.CategorySection
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.model.RankingCategory
import com.appmovie.ui.components.DashboardShimmerScreen
import com.appmovie.ui.components.MovieGridItem
import com.appmovie.ui.theme.*
import com.appmovie.ui.viewmodel.MovieViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    viewModel: MovieViewModel,
    onNavigateToLiveTv: () -> Unit = {},
    onNavigateToTvShows: () -> Unit = {}
) {
    val context = LocalContext.current
    val trending by viewModel.trendingMovies.collectAsState()
    val categoryMovies by viewModel.categoryMovies.collectAsState()
    val categorySections by viewModel.categorySections.collectAsState()
    val favorites by viewModel.favoritesList.collectAsState()
    val history by viewModel.historyList.collectAsState()

    val continueWatchingItems = remember(history) {
        history.groupBy { it.subjectId }.map { it.value.first() }
    }

    var curatedFeeds by remember {
        mutableStateOf(TmdbOttService.getCachedHomeFeedsSync(context) ?: HomeCuratedFeeds())
    }
    var isFetchingTmdb by remember { mutableStateOf(!curatedFeeds.isReady) }
    var tmdbRefreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tmdbRefreshTick) {
        if (!curatedFeeds.isReady) isFetchingTmdb = true
        val fresh = TmdbOttService.fetchHomeCuratedFeeds(context)
        if (fresh.isReady && fresh != curatedFeeds) {
            curatedFeeds = fresh
        }
        isFetchingTmdb = false
    }

    var selectedCatalogSection by remember { mutableStateOf<CategorySection?>(null) }
    var filterSheetConfig by remember { mutableStateOf<Triple<Int, String, String>?>(null) }
    var selectedCollectionItem by remember { mutableStateOf<Pair<CategorySection, MovieSubject>?>(null) }
    var selectedStaffItem by remember { mutableStateOf<MovieSubject?>(null) }
    var selectedOttPlatform by remember { mutableStateOf<OttPlatform?>(null) }

    val validSections = remember(categorySections) {
        categorySections.filter { sec ->
            sec.items.isNotEmpty() &&
            !sec.type.contains("BANNER", ignoreCase = true) &&
            !sec.title.contains("Banner", ignoreCase = true) &&
            !sec.type.contains("SPOTLIGHT", ignoreCase = true) &&
            !sec.title.contains("Spotlight", ignoreCase = true) &&
            !sec.title.contains("Short", ignoreCase = true) &&
            !sec.title.contains("Join Us", ignoreCase = true) &&
            !sec.title.contains("Watch on TV", ignoreCase = true) &&
            !sec.title.contains("Get Free Premium", ignoreCase = true) &&
            !sec.title.contains("Diwali", ignoreCase = true) &&
            !sec.title.contains("Offer", ignoreCase = true) &&
            !sec.type.contains("SINGLE_IMAGE", ignoreCase = true)
        }
    }

    val bannerMovies = remember(categorySections, categoryMovies, validSections) {
        val bannerSec = categorySections.firstOrNull { 
            it.type.contains("BANNER", ignoreCase = true) || it.title.contains("Banner", ignoreCase = true) ||
            it.type.contains("SPOTLIGHT", ignoreCase = true) || it.title.contains("Spotlight", ignoreCase = true)
        }
        val filteredBannerItems = bannerSec?.items?.filter { b ->
            b.id.isNotBlank() && b.id != "0" &&
            !b.name.contains("Diwali", ignoreCase = true) &&
            !b.name.contains("Offer", ignoreCase = true) &&
            !b.name.contains("Premium", ignoreCase = true) &&
            !b.name.contains("TV", ignoreCase = true) &&
            !b.name.contains("Join", ignoreCase = true)
        } ?: emptyList()

        if (filteredBannerItems.isNotEmpty()) {
            filteredBannerItems
        } else if (categoryMovies.isNotEmpty()) {
            categoryMovies.take(5)
        } else if (validSections.isNotEmpty()) {
            validSections.first().items.take(5)
        } else {
            emptyList()
        }
    }

    val effectiveBannerMovies = remember(curatedFeeds.top10Today, curatedFeeds.trendingNow, bannerMovies, viewModel.isAniFam) {
        if (!viewModel.isAniFam) {
            curatedFeeds.top10Today
                .ifEmpty { curatedFeeds.trendingNow }
                .filter { TmdbOttService.isReleased(it) }
                .take(6)
        } else {
            bannerMovies
        }
    }

    if (selectedCatalogSection != null) {
        AllCatalogScreen(
            section = selectedCatalogSection,
            viewModel = viewModel,
            onBack = { selectedCatalogSection = null }
        )
    } else if (selectedOttPlatform != null) {
        OttHubScreen(
            platform = selectedOttPlatform!!,
            viewModel = viewModel,
            onBack = { selectedOttPlatform = null }
        )
    } else if ((!viewModel.isAniFam && !curatedFeeds.isReady && isFetchingTmdb) ||
        (viewModel.isAniFam && (viewModel.isDashboardLoading || (viewModel.isCategoryLoading && bannerMovies.isEmpty() && validSections.isEmpty() && categoryMovies.isEmpty())))
    ) {
        DashboardShimmerScreen()
    } else {
        val listState = rememberLazyListState()
        var isTopBarVisible by remember { mutableStateOf(true) }
        var selectedHomeCategoryId by remember { mutableIntStateOf(0) } // 0=All, 1=Movies, 2=TV Shows, 3=Anime

        // Smart scroll direction detection with threshold to prevent flickering
        LaunchedEffect(listState) {
            var prevIndex = 0
            var prevOffset = 0
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (index, offset) ->
                    if (index == 0 && offset < 24) {
                        isTopBarVisible = true
                    } else if (index > prevIndex) {
                        isTopBarVisible = false
                    } else if (index < prevIndex) {
                        isTopBarVisible = true
                    } else {
                        val delta = offset - prevOffset
                        if (delta > 14) {
                            isTopBarVisible = false
                        } else if (delta < -14) {
                            isTopBarVisible = true
                        }
                    }
                    prevIndex = index
                    prevOffset = offset
                }
        }

        val topBarAlpha by animateFloatAsState(
            targetValue = if (isTopBarVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 220),
            label = "home_topbar_alpha"
        )
        val topBarTranslationY by animateFloatAsState(
            targetValue = if (isTopBarVisible) 0f else -64f,
            animationSpec = tween(durationMillis = 220),
            label = "home_topbar_y"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(PureBlack)
            ) {
                // 1. Hero Banner (starts cleanly right below the pure black status bar)
                if (effectiveBannerMovies.isNotEmpty()) {
                    item(key = "hero_banner") {
                        com.appmovie.ui.components.FeaturedHeroSection(
                            movies = effectiveBannerMovies,
                            isFavorite = { heroMovie ->
                                favorites.any {
                                    it.id == heroMovie.id || it.id == "moviebox_${heroMovie.id}" ||
                                        it.id.removePrefix("moviebox_") == heroMovie.id.removePrefix("moviebox_")
                                }
                            },
                            onPlayClick = { heroMovie -> viewModel.selectSubject(heroMovie) },
                            onDetailsClick = { heroMovie -> viewModel.selectSubject(heroMovie) },
                            onToggleWatchlist = { heroMovie -> viewModel.toggleFavorite(heroMovie) },
                            onLiveTvClick = onNavigateToLiveTv,
                            showTopBar = false
                        )
                    }
                }

                // 2. Category Selector (All, Movies, TV Shows, Anime)
                item(key = "category_selector") {
                    val categoryTabs = remember {
                        listOf(0 to "All", 1 to "Movies", 2 to "TV Shows", 3 to "Anime")
                    }
                    com.appmovie.ui.components.MovieCategoryTabs(
                        categories = categoryTabs,
                        selectedId = selectedHomeCategoryId,
                        onSelectCategory = { catId ->
                            if (catId == 2) {
                                onNavigateToTvShows()
                            } else {
                                selectedHomeCategoryId = catId
                            }
                        }
                    )
                }

                // 3. Continue Watching (16:9 landscape cards)
                if (continueWatchingItems.isNotEmpty()) {
                    item(key = "continue_watching") {
                        com.appmovie.ui.components.ContinueWatchingSection(
                            historyItems = continueWatchingItems,
                            onItemClick = { item ->
                                val subject = MovieSubject(
                                    id = item.subjectId,
                                    name = item.name,
                                    poster = item.poster,
                                    isTvShow = item.isTvShow
                                )
                                viewModel.selectSubject(subject)
                            },
                            onClearClick = {
                                continueWatchingItems.forEach { item ->
                                    viewModel.deleteHistoryForSubject(
                                        item.subjectId,
                                        history.filter { it.subjectId == item.subjectId }
                                    )
                                }
                            }
                        )
                    }
                }

                // Prepare TMDB-authoritative lists (never flash stale provider metadata before TMDB)
                val trendingNowList = if (viewModel.isAniFam) {
                    trending.take(15)
                } else {
                    when (selectedHomeCategoryId) {
                        1 -> curatedFeeds.trendingMovies
                        3 -> curatedFeeds.popularAnime
                        else -> curatedFeeds.trendingNow.ifEmpty { curatedFeeds.trendingMovies }
                    }
                }
                val top10List = if (viewModel.isAniFam) {
                    trending.take(10)
                } else {
                    when (selectedHomeCategoryId) {
                        1 -> curatedFeeds.trendingMovies.take(10)
                        3 -> curatedFeeds.popularAnime.take(10)
                        else -> curatedFeeds.top10Today.take(10)
                    }
                }
                val recommendedList = if (viewModel.isAniFam) {
                    (categoryMovies + trending).distinctBy { it.id }.take(15)
                } else {
                    when (selectedHomeCategoryId) {
                        1 -> curatedFeeds.topRatedMovies
                        3 -> curatedFeeds.popularAnime
                        else -> curatedFeeds.recommendedForYou.ifEmpty { curatedFeeds.topRatedMovies }
                    }
                }

                // 3. Trending Now
                if (trendingNowList.isNotEmpty()) {
                    item(key = "trending_now") {
                        com.appmovie.ui.components.HorizontalMovieCarousel(
                            title = "Trending Now",
                            subtitle = "Most popular titles right now.",
                            items = trendingNowList,
                            onItemClick = { viewModel.selectSubject(it) }
                        )
                    }
                }

                // 4. Top 10 Today
                if (top10List.isNotEmpty()) {
                    item(key = "top_10_today") {
                        com.appmovie.ui.components.Top10TodaySection(
                            movies = top10List,
                            onMovieClick = { viewModel.selectSubject(it) }
                        )
                    }
                }

                // 5. Recommended For You
                if (recommendedList.isNotEmpty()) {
                    item(key = "recommended_for_you") {
                        com.appmovie.ui.components.HorizontalMovieCarousel(
                            title = "Recommended For You",
                            subtitle = "Curated picks tailored for you.",
                            items = recommendedList,
                            onItemClick = { viewModel.selectSubject(it) }
                        )
                    }
                }

                if (!viewModel.isAniFam && selectedHomeCategoryId == 0) {
                    // 6. Upcoming Movies (strictly future release_date)
                    if (curatedFeeds.upcomingMovies.isNotEmpty()) {
                        item(key = "upcoming_movies") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Upcoming Movies",
                                subtitle = "Coming soon to theatres.",
                                items = curatedFeeds.upcomingMovies,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }

                    // 7. Popular Franchises
                    if (curatedFeeds.popularFranchises.isNotEmpty()) {
                        item(key = "popular_franchises") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Popular Franchises",
                                subtitle = "Blockbuster sagas and film series.",
                                items = curatedFeeds.popularFranchises,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }

                    // 8. Top Rated Movies & Series
                    if (curatedFeeds.topRatedMixed.isNotEmpty()) {
                        item(key = "top_rated_mixed") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Top Rated Movies & Series",
                                subtitle = "Highest-rated cinema and television.",
                                items = curatedFeeds.topRatedMixed,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }

                    // 9. Popular Movies
                    if (curatedFeeds.popularMovies.isNotEmpty()) {
                        item(key = "popular_movies") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Popular Movies",
                                subtitle = "Audiences are watching these films.",
                                items = curatedFeeds.popularMovies,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }

                    // 10. Popular TV Shows
                    if (curatedFeeds.popularTvShows.isNotEmpty()) {
                        item(key = "popular_tv_shows") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Popular TV Shows",
                                subtitle = "Trending series worldwide.",
                                items = curatedFeeds.popularTvShows,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }

                    // 11. Upcoming TV Shows (strictly future first_air_date)
                    if (curatedFeeds.upcomingTvShows.isNotEmpty()) {
                        item(key = "upcoming_tv_shows") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Upcoming TV Shows",
                                subtitle = "Upcoming series premieres.",
                                items = curatedFeeds.upcomingTvShows,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }
                } else if (!viewModel.isAniFam && selectedHomeCategoryId == 1) {
                    if (curatedFeeds.popularMovies.isNotEmpty()) {
                        item(key = "movies_popular") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Popular Movies",
                                subtitle = "Audiences are watching these films.",
                                items = curatedFeeds.popularMovies,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }
                    if (curatedFeeds.upcomingMovies.isNotEmpty()) {
                        item(key = "movies_upcoming") {
                            com.appmovie.ui.components.HorizontalMovieCarousel(
                                title = "Upcoming Movies",
                                subtitle = "Coming soon to theatres.",
                                items = curatedFeeds.upcomingMovies,
                                onItemClick = { viewModel.selectSubject(it) }
                            )
                        }
                    }
                }

                if (effectiveBannerMovies.isEmpty() && top10List.isEmpty() && trendingNowList.isEmpty()) {
                if (isFetchingTmdb || (viewModel.isAniFam && viewModel.isCategoryLoading)) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = TextWhite,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                } else {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 80.dp, bottom = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WifiOff,
                                    contentDescription = "Connection issue",
                                    tint = TextGrey,
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Unable to load feed",
                                    color = TextWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Check network or switch provider in Settings",
                                    color = TextGrey,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        tmdbRefreshTick++
                                        viewModel.refreshAllTabs(forceNetwork = true)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TextWhite,
                                        contentColor = PureBlack
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Retry", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom space padding for floating glass bottom navigation
            item {
                Spacer(modifier = Modifier.height(104.dp))
            }
        }

            // Smart-scroll Movie Hub Logo Bar (fades & translates smoothly on scroll)
            if (topBarAlpha > 0.01f) {
                com.appmovie.ui.components.MovieHubTopBar(
                    onLiveTvClick = onNavigateToLiveTv,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer {
                            alpha = topBarAlpha
                            translationY = topBarTranslationY
                        }
                )
            }
        }
    }

    filterSheetConfig?.let { (chId, genre, country) ->
        MovieBoxFilterSheet(
            initialChannelId = chId,
            initialGenre = genre,
            initialCountry = country,
            viewModel = viewModel,
            onSelectSubject = {
                filterSheetConfig = null
                viewModel.selectSubject(it)
            },
            onDismiss = { filterSheetConfig = null }
        )
    }

    selectedCollectionItem?.let { (sec, item) ->
        val rawId = Regex("""[?&](?:id|opId|playlistId|rankingListId|categoryType)=([^&]+)""")
            .find(item.deepLink)?.groupValues?.getOrNull(1)
            ?: item.id.ifBlank { sec.rankingListId }
        val kind = when {
            item.deepLink.contains("ranking", ignoreCase = true) || sec.cardShape == "RANKED" -> "RANKING"
            item.deepLink.contains("playlist", ignoreCase = true) -> "PLAYLIST"
            item.deepLink.contains("/home/category", ignoreCase = true) || item.deepLink.contains("categoryType=", ignoreCase = true) -> "CATEGORY"
            else -> "COLLECTION"
        }
        MovieBoxCollectionSheet(
            id = rawId,
            kind = kind,
            title = item.name.ifBlank { sec.title },
            fallbackBanner = item.backdrop ?: item.poster,
            viewModel = viewModel,
            onSelectSubject = {
                selectedCollectionItem = null
                viewModel.selectSubject(it)
            },
            onDismiss = { selectedCollectionItem = null }
        )
    }

    selectedStaffItem?.let { staff ->
        MovieBoxStaffSheet(
            staffId = staff.id,
            fallbackName = staff.name,
            fallbackAvatar = staff.poster,
            viewModel = viewModel,
            onSelectSubject = {
                selectedStaffItem = null
                viewModel.selectSubject(it)
            },
            onDismiss = { selectedStaffItem = null }
        )
    }
}

/**
 * Sleek OTT Platform Row placed directly below Hero Banner
 */
@Composable
fun OttPlatformRow(
    platforms: List<OttPlatform>,
    onPlatformClick: (OttPlatform) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(platforms, key = { it.id }) { platform ->
                Surface(
                    onClick = { onPlatformClick(platform) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    Image(
                        painter = painterResource(id = platform.iconRes),
                        contentDescription = platform.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}



@Composable
fun AllCatalogScreen(
    section: CategorySection? = null,
    viewModel: MovieViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val coroutineScope = rememberCoroutineScope()
    var catalogItems by remember(section) { mutableStateOf<List<com.appmovie.data.model.MovieSubject>>(emptyList()) }
    var rankingCategories by remember(section) { mutableStateOf<List<RankingCategory>>(emptyList()) }
    var selectedRankingCatType by remember(section) {
        val dl = section?.deepLink ?: ""
        val initial = when {
            dl.contains("category=") -> dl.substringAfter("category=").substringBefore("&")
            dl.contains("categoryType=") -> dl.substringAfter("categoryType=").substringBefore("&")
            else -> null
        }
        mutableStateOf(initial)
    }
    var isLoadingCatalog by remember(section) { mutableStateOf(false) }
    var isAppendingPage by remember(section) { mutableStateOf(false) }
    var currentPage by remember(section) { mutableStateOf(1) }
    var canLoadMore by remember(section) { mutableStateOf(true) }

    val isAniFamBrowse = remember(section, viewModel.isAniFam) {
        viewModel.isAniFam && section?.deepLink?.startsWith("anifam://browse") == true
    }

    val isMovieBoxPlaylist = remember(section, viewModel.isAniFam) {
        section != null && !viewModel.isAniFam && (
            section.deepLink.contains("playlist", ignoreCase = true) ||
            section.deepLink.contains("label=", ignoreCase = true) ||
            section.deepLink.contains("recType=", ignoreCase = true)
        )
    }

    val isMovieBoxGenreTop = remember(section, viewModel.isAniFam, isMovieBoxPlaylist) {
        section != null && !viewModel.isAniFam && !isMovieBoxPlaylist && (
            section.deepLink.contains("/home/category", ignoreCase = true) ||
            section.deepLink.contains("categoryType=", ignoreCase = true)
        )
    }

    val isMovieBoxRanking = remember(section, viewModel.isAniFam, isMovieBoxGenreTop, isMovieBoxPlaylist) {
        section != null && !viewModel.isAniFam && !isMovieBoxGenreTop && !isMovieBoxPlaylist && (
            section.deepLink.contains("/rank/all", ignoreCase = true) ||
            section.deepLink.contains("rank_all", ignoreCase = true) ||
            section.type.equals("RANKING", ignoreCase = true) ||
            section.type.equals("RANKING_LIST_MULTI_TAB", ignoreCase = true)
        )
    }

    LaunchedEffect(section) {
        currentPage = 1
        canLoadMore = true
        if (isAniFamBrowse && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getAniFamBrowseForSection(section, page = 1)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                    if (fullList.size < 10) {
                        canLoadMore = false
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxPlaylist && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getPlaylistContentForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxGenreTop && section != null) {
            isLoadingCatalog = true
            try {
                val fullList = viewModel.getGenreTopForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        } else if (isMovieBoxRanking && section != null) {
            isLoadingCatalog = true
            try {
                val (fullList, cats) = viewModel.getRankingListWithCategoriesForSection(section)
                if (fullList.isNotEmpty()) {
                    catalogItems = fullList
                }
                if (cats.isNotEmpty()) {
                    rankingCategories = cats
                    if (selectedRankingCatType.isNullOrBlank() || cats.none { it.type == selectedRankingCatType }) {
                        selectedRankingCatType = cats.first().type
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                isLoadingCatalog = false
            }
        }
    }

    val displayList = remember(section, catalogItems) {
        if (catalogItems.isNotEmpty()) {
            catalogItems.distinctBy { it.id }
        } else {
            section?.items?.distinctBy { it.id } ?: emptyList()
        }
    }

    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    // Smooth, reliable infinite scroll trigger using snapshotFlow without cancellation loops
    LaunchedEffect(gridState, isAniFamBrowse, section) {
        if (!isAniFamBrowse || section == null) return@LaunchedEffect

        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 6
        }
        .distinctUntilChanged()
        .collect { shouldLoad ->
            if (shouldLoad && canLoadMore && !isAppendingPage && !isLoadingCatalog) {
                isAppendingPage = true
                try {
                    val nextPage = currentPage + 1
                    val moreItems = viewModel.getAniFamBrowseForSection(section, page = nextPage)
                    if (moreItems.isNotEmpty()) {
                        currentPage = nextPage
                        val currentList = if (catalogItems.isNotEmpty()) catalogItems else (section.items ?: emptyList())
                        catalogItems = (currentList + moreItems).distinctBy { it.id }
                        if (moreItems.size < 10) {
                            canLoadMore = false
                        }
                    } else {
                        canLoadMore = false
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    canLoadMore = false
                } finally {
                    isAppendingPage = false
                }
            }
        }
    }

    val screenTitle = section?.title?.ifBlank { "All Content" } ?: "All Content"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDark)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = screenTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isLoadingCatalog || isAppendingPage) {
                Spacer(modifier = Modifier.width(10.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = CinematicRed,
                    strokeWidth = 2.dp
                )
            }
        }

        // MovieBox-style Ranking split layout when categories are present, otherwise 3-column grid
        if (rankingCategories.isNotEmpty() && section != null) {
            val activeCatName = rankingCategories.firstOrNull { it.type == selectedRankingCatType }?.name ?: screenTitle
            Row(modifier = Modifier.fillMaxSize()) {
                // Left category sidebar
                LazyColumn(
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF141418)),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(rankingCategories, key = { it.type }) { cat ->
                        val isSelected = cat.type == selectedRankingCatType
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) ObsidianDark else Color.Transparent)
                                .clickable {
                                    if (cat.type != selectedRankingCatType) {
                                        selectedRankingCatType = cat.type
                                        coroutineScope.launch {
                                            isLoadingCatalog = true
                                            try {
                                                val (items, _) = viewModel.getRankingListWithCategoriesForSection(section, cat.type)
                                                catalogItems = items
                                            } finally {
                                                isLoadingCatalog = false
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .background(
                                        if (isSelected) Color(0xFF10B981) else Color.Transparent,
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cat.name,
                                color = if (isSelected) Color(0xFF10B981) else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Right ranked cards list
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = activeCatName,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    if (isLoadingCatalog && displayList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CinematicRed)
                        }
                    } else if (displayList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No items found", color = TextSecondary, fontSize = 14.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 80.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(displayList, key = { _, m -> m.id }) { idx, movie ->
                                val rankNum = (idx + 1).toString().padStart(2, '0')
                                val badgeColor = when (idx) {
                                    0 -> Color(0xFFEC4899)
                                    1 -> Color(0xFFEA580C)
                                    2 -> Color(0xFFF59E0B)
                                    else -> Color(0xFF2563EB)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectSubject(movie) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ObsidianCard)
                                    ) {
                                        AsyncImage(
                                            model = com.appmovie.util.ImageOptimizer.getOptimalUrl(movie.poster, 360),
                                            contentDescription = movie.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .background(
                                                    badgeColor,
                                                    RoundedCornerShape(bottomEnd = 8.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = if (idx < 3) "TOP\n$rankNum" else rankNum,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                lineHeight = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(120.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = movie.name,
                                            color = TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!movie.rating.isNullOrBlank() && movie.rating != "0" && movie.rating != "0.0") {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = null,
                                                        tint = AccentAmber,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = movie.rating,
                                                        color = AccentAmber,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(1.dp))
                                            }
                                            Button(
                                                onClick = { viewModel.selectSubject(movie) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = Color(0xFF10B981)
                                                ),
                                                shape = RoundedCornerShape(6.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                                modifier = Modifier.height(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = "Play",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Play",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if ((isMovieBoxGenreTop || isMovieBoxPlaylist) && displayList.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        AsyncImage(
                            model = com.appmovie.util.ImageOptimizer.getOptimalUrl(displayList.first().poster, 720),
                            contentDescription = screenTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.2f), ObsidianDark)
                                    )
                                )
                        )
                        Text(
                            text = screenTitle,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 16.dp)
                        )
                    }
                }
                itemsIndexed(displayList, key = { _, m -> m.id }) { idx, movie ->
                    val rankNum = (idx + 1).toString().padStart(2, '0')
                    val badgeColor = when (idx) {
                        0 -> Color(0xFFEC4899)
                        1 -> Color(0xFFEA580C)
                        2 -> Color(0xFFF59E0B)
                        else -> Color(0xFF2563EB)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectSubject(movie) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(130.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianCard)
                        ) {
                            AsyncImage(
                                model = com.appmovie.util.ImageOptimizer.getOptimalUrl(movie.poster, 360),
                                contentDescription = movie.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .background(badgeColor, RoundedCornerShape(bottomEnd = 8.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (idx < 3) "TOP\n$rankNum" else rankNum,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = movie.name,
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!movie.rating.isNullOrBlank() && movie.rating != "0" && movie.rating != "0.0") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = AccentAmber,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = movie.rating,
                                            color = AccentAmber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (movie.description.isNotBlank()) {
                                Text(
                                    text = movie.description,
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { viewModel.selectSubject(movie) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Play",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else if (displayList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 100.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                if (isLoadingCatalog) {
                    CircularProgressIndicator(color = CinematicRed)
                } else {
                    Text("No anime found", color = TextSecondary, fontSize = 14.sp)
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 80.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = displayList,
                    key = { it.id }
                ) { movie ->
                    MovieGridItem(movie = movie, modifier = Modifier.fillMaxWidth()) {
                        viewModel.selectSubject(movie)
                    }
                }

                if ((isLoadingCatalog || isAppendingPage) && displayList.isNotEmpty()) {
                    item(
                        key = "anifam_catalog_loading_indicator",
                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(3) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = CinematicRed,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }
}




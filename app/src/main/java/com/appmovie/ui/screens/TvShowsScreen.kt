package com.appmovie.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TvOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.network.TmdbOttService
import com.appmovie.data.network.TvShowsHubData
import com.appmovie.ui.components.FeaturedHeroSection
import com.appmovie.ui.components.HorizontalMovieCarousel
import com.appmovie.ui.components.LiquidGlassTopBar
import com.appmovie.ui.components.MovieHubSearchBar
import com.appmovie.ui.components.MoviePosterCard
import com.appmovie.ui.components.liquidGlass
import com.appmovie.ui.theme.GlassSoftGrey
import com.appmovie.ui.theme.PureBlack
import com.appmovie.ui.theme.TextGrey
import com.appmovie.ui.theme.TextWhite
import com.appmovie.ui.viewmodel.MovieViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TvShowsScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit
) {
    val favorites by viewModel.favoritesList.collectAsState()
    val scope = rememberCoroutineScope()

    var hubData by remember { mutableStateOf<TvShowsHubData?>(null) }
    var isLoadingHub by remember { mutableStateOf(true) }
    var hubError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("All") }
    var selectedBrowseCategory by remember { mutableStateOf("Hub") }

    var pagedResults by remember { mutableStateOf<List<MovieSubject>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var isPagingLoading by remember { mutableStateOf(false) }
    var hasMorePages by remember { mutableStateOf(true) }

    val tvGenres = remember {
        listOf("All", "Action", "Animation", "Comedy", "Crime", "Drama", "Mystery", "Sci-Fi", "Family", "Documentary")
    }
    val browseCategories = remember {
        listOf("Hub", "Trending", "Popular", "Top Rated", "Airing Today", "On The Air", "Recently Added")
    }

    val isGridMode = searchQuery.isNotBlank() || selectedGenre != "All" || selectedBrowseCategory != "Hub"

    LaunchedEffect(retryTick) {
        isLoadingHub = true
        hubError = null
        try {
            val data = TmdbOttService.fetchTvShowsHub()
            hubData = data
            if (data.featured.isEmpty() && data.popular.isEmpty()) {
                hubError = "Unable to load TV Shows from TMDB."
            }
        } catch (_: Exception) {
            hubError = "Unable to load TV Shows from TMDB."
        } finally {
            isLoadingHub = false
        }
    }

    LaunchedEffect(searchQuery, selectedGenre, selectedBrowseCategory) {
        if (!isGridMode) {
            pagedResults = emptyList()
            currentPage = 1
            hasMorePages = true
            return@LaunchedEffect
        }
        if (searchQuery.isNotBlank()) {
            delay(320L)
        }
        isPagingLoading = true
        currentPage = 1
        val items = TmdbOttService.fetchTvShowsPage(
            category = selectedBrowseCategory,
            genre = selectedGenre,
            query = searchQuery,
            page = 1
        )
        pagedResults = items
        hasMorePages = items.size >= 15
        isPagingLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        LiquidGlassTopBar(
            title = "TV Shows",
            subtitle = "TMDB Catalogue • Safe Filtered",
            onBack = onBack
        )

        // Search Bar
        MovieHubSearchBar(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search TV shows...",
            onClear = { searchQuery = "" },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        // Browse Category Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(browseCategories) { cat ->
                val isSelected = selectedBrowseCategory == cat
                Box(
                    modifier = Modifier
                        .liquidGlass(
                            shape = RoundedCornerShape(20.dp),
                            highlight = isSelected
                        )
                        .clickable { selectedBrowseCategory = cat }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = cat,
                        color = if (isSelected) TextWhite else GlassSoftGrey,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Genre Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tvGenres) { genre ->
                val isSelected = selectedGenre == genre
                Box(
                    modifier = Modifier
                        .liquidGlass(
                            shape = RoundedCornerShape(16.dp),
                            highlight = isSelected
                        )
                        .clickable { selectedGenre = genre }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = genre,
                        color = if (isSelected) TextWhite else GlassSoftGrey,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        if (isGridMode) {
            when {
                isPagingLoading && pagedResults.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TextWhite)
                    }
                }
                pagedResults.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.TvOff, contentDescription = null, tint = GlassSoftGrey, modifier = Modifier.size(44.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("No TV shows found", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Try another search term or genre", color = TextGrey, fontSize = 13.sp)
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pagedResults, key = { it.id }) { show ->
                            MoviePosterCard(
                                movie = show,
                                onClick = { viewModel.selectSubject(show) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (hasMorePages) {
                            item(span = { GridItemSpan(3) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isPagingLoading) {
                                        CircularProgressIndicator(color = TextWhite, modifier = Modifier.size(26.dp))
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    isPagingLoading = true
                                                    val nextPage = currentPage + 1
                                                    val more = TmdbOttService.fetchTvShowsPage(
                                                        category = selectedBrowseCategory,
                                                        genre = selectedGenre,
                                                        query = searchQuery,
                                                        page = nextPage
                                                    )
                                                    if (more.isNotEmpty()) {
                                                        pagedResults = (pagedResults + more).distinctBy { it.id }
                                                        currentPage = nextPage
                                                    }
                                                    hasMorePages = more.size >= 15
                                                    isPagingLoading = false
                                                }
                                            },
                                            shape = RoundedCornerShape(20.dp)
                                        ) {
                                            Text("Load More", color = TextWhite, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Hub Mode
            when {
                isLoadingHub -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TextWhite)
                    }
                }
                hubError != null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.TvOff, contentDescription = null, tint = GlassSoftGrey, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(hubError.orEmpty(), color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { retryTick++ },
                                colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                else -> {
                    val data = hubData ?: TvShowsHubData()
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 108.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (data.featured.isNotEmpty()) {
                            item(key = "tv_featured") {
                                FeaturedHeroSection(
                                    movies = data.featured,
                                    isFavorite = { show -> favorites.any { it.id == show.id } },
                                    onPlayClick = { viewModel.selectSubject(it) },
                                    onDetailsClick = { viewModel.selectSubject(it) },
                                    onToggleWatchlist = { viewModel.toggleFavorite(it) },
                                    showTopBar = false
                                )
                            }
                        }
                        if (data.trending.isNotEmpty()) {
                            item(key = "tv_trending") {
                                HorizontalMovieCarousel(
                                    title = "Trending TV Shows",
                                    subtitle = "Most talked-about series this week",
                                    items = data.trending,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                        if (data.popular.isNotEmpty()) {
                            item(key = "tv_popular") {
                                HorizontalMovieCarousel(
                                    title = "Popular TV Shows",
                                    subtitle = "Fan-favourite series worldwide",
                                    items = data.popular,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                        if (data.topRated.isNotEmpty()) {
                            item(key = "tv_top_rated") {
                                HorizontalMovieCarousel(
                                    title = "Top Rated TV Shows",
                                    subtitle = "Critically acclaimed series",
                                    items = data.topRated,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                        if (data.airingToday.isNotEmpty()) {
                            item(key = "tv_airing_today") {
                                HorizontalMovieCarousel(
                                    title = "Airing Today",
                                    subtitle = "New episodes airing today",
                                    items = data.airingToday,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                        if (data.onTheAir.isNotEmpty()) {
                            item(key = "tv_on_the_air") {
                                HorizontalMovieCarousel(
                                    title = "On The Air",
                                    subtitle = "Currently airing TV series",
                                    items = data.onTheAir,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                        if (data.recentlyAdded.isNotEmpty()) {
                            item(key = "tv_recently_added") {
                                HorizontalMovieCarousel(
                                    title = "Recently Added",
                                    subtitle = "Latest TV series releases",
                                    items = data.recentlyAdded,
                                    onItemClick = { viewModel.selectSubject(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

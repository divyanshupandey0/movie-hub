package com.appmovie.ui.screens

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


import com.appmovie.ui.player.*

@Composable
fun MovieGridItem(
    movie: MovieSubject,
    modifier: Modifier = Modifier.width(110.dp),
    showRating: Boolean = false,
    titleMaxLines: Int = 1,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
        ) {
            val optimalPosterUrl = androidx.compose.runtime.remember(movie.poster) {
                com.appmovie.util.ImageOptimizer.getOptimalUrl(movie.poster, 360)
            }
            val placeholderColor = androidx.compose.runtime.remember(movie.averageHue) {
                com.appmovie.util.ImageOptimizer.parseAverageHue(movie.averageHue)
            }
            val placeholderPainter = androidx.compose.runtime.remember(movie.blurHash, placeholderColor) {
                com.appmovie.util.ImageOptimizer.getBlurHashPainter(movie.blurHash, 20, 20)
                    ?: androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor)
            }

            AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(optimalPosterUrl)
                    .memoryCacheKey(optimalPosterUrl)
                    .diskCacheKey(optimalPosterUrl)
                    .size(width = 330, height = 480) // Decode at exact 110dp x 160dp card resolution (~3x density) like Vega
                    .precision(coil.size.Precision.INEXACT) // Fast decoding without full uncompressed bitmap in RAM
                    .crossfade(false)
                    .build(),
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                placeholder = placeholderPainter,
                error = placeholderPainter,
                modifier = Modifier.fillMaxSize()
            )
        }
        val gridParsed = remember(movie.id, movie.name) {
            com.appmovie.util.TitleMetadataParser.parse(movie)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = gridParsed.cleanTitle,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (!movie.year.isNullOrBlank() && movie.year != "Not available") {
            Text(
                text = movie.year,
                fontSize = 11.sp,
                color = TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(viewModel: MovieViewModel) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val results by viewModel.searchResults.collectAsState()
    val trendingMovies by viewModel.trendingMovies.collectAsState()
    val categoryMovies by viewModel.categoryMovies.collectAsState()
    val suggestions by viewModel.searchSuggestions.collectAsState()

    var searchInput by remember { mutableStateOf(viewModel.searchQuery) }
    var isSearchSubmitted by remember { mutableStateOf(viewModel.searchQuery.isNotBlank()) }
    var selectedType by remember { mutableStateOf("All types") }
    var selectedGenre by remember { mutableStateOf("Genre") }
    var selectedYear by remember { mutableStateOf("Year") }
    var activeFilterMenu by remember { mutableStateOf<String?>(null) }

    val searchListState = rememberLazyListState()

    LaunchedEffect(viewModel.customCountryIso) {
        viewModel.loadSearchSuggestions()
    }

    // Debounced real-time search
    LaunchedEffect(searchInput) {
        val trimmed = searchInput.trim()
        if (trimmed.isNotEmpty()) {
            delay(350L)
            isSearchSubmitted = true
            viewModel.searchMovies(trimmed, immediate = false)
        } else {
            isSearchSubmitted = false
            viewModel.searchMovies("")
        }
    }

    // Auto-load more results when scrolling near the bottom of search results
    val shouldLoadMore = remember {
        derivedStateOf {
            val totalItems = searchListState.layoutInfo.totalItemsCount
            val lastVisible = searchListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 4
        }
    }
    LaunchedEffect(shouldLoadMore.value) {
        if (shouldLoadMore.value && viewModel.canSearchLoadMore && !viewModel.isSearchLoadingMore) {
            viewModel.loadMoreSearchResults()
        }
    }

    BackHandler(enabled = searchInput.isNotEmpty() || selectedType != "All types" || selectedGenre != "Genre" || selectedYear != "Year") {
        searchInput = ""
        isSearchSubmitted = false
        selectedType = "All types"
        selectedGenre = "Genre"
        selectedYear = "Year"
        viewModel.searchMovies("")
        focusManager.clearFocus()
    }

    val typeOptions = remember { listOf("All types", "Movies", "TV Shows", "Anime") }
    val genreOptions = remember {
        listOf("Genre", "Action", "Adventure", "Animation", "Comedy", "Crime", "Drama", "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller")
    }
    val yearOptions = remember {
        listOf("Year", "2026", "2025", "2024", "2023", "2022", "2021", "2020", "2010s", "Classic")
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val hasActiveFilter = selectedType != "All types" || selectedGenre != "Genre" || selectedYear != "Year"

    var tmdbTrending by remember(viewModel.isAniFam) {
        mutableStateOf(
            if (!viewModel.isAniFam) {
                com.appmovie.data.network.TmdbOttService.getCachedHomeFeedsSync(context)?.top10Today.orEmpty()
            } else {
                emptyList()
            }
        )
    }
    var isLoadingTrending by remember(viewModel.isAniFam) {
        mutableStateOf(!viewModel.isAniFam && tmdbTrending.isEmpty())
    }
    var tmdbFiltered by remember { mutableStateOf<List<MovieSubject>>(emptyList()) }
    var isLoadingFiltered by remember { mutableStateOf(false) }
    var discoverRequestId by remember { mutableIntStateOf(0) }

    LaunchedEffect(viewModel.isAniFam) {
        if (!viewModel.isAniFam) {
            if (tmdbTrending.isEmpty()) isLoadingTrending = true
            val fresh = com.appmovie.data.network.TmdbOttService.fetchHomeCuratedFeeds(context).top10Today
            if (fresh.isNotEmpty()) {
                tmdbTrending = fresh
            }
            isLoadingTrending = false
        } else {
            isLoadingTrending = false
        }
    }

    LaunchedEffect(hasActiveFilter, isSearchSubmitted, selectedType, selectedGenre, selectedYear, viewModel.isAniFam) {
        if (hasActiveFilter && !isSearchSubmitted && !viewModel.isAniFam) {
            val reqId = ++discoverRequestId
            isLoadingFiltered = true
            val fetched = com.appmovie.data.network.TmdbOttService.discoverFiltered(
                type = selectedType,
                genre = selectedGenre,
                year = selectedYear,
                page = 1
            )
            if (reqId == discoverRequestId) {
                tmdbFiltered = fetched
                isLoadingFiltered = false
            }
        } else {
            discoverRequestId++
            tmdbFiltered = emptyList()
            isLoadingFiltered = false
        }
    }

    val trendingList = remember(tmdbTrending, trendingMovies, categoryMovies, viewModel.isAniFam) {
        if (!viewModel.isAniFam) {
            tmdbTrending
        } else if (trendingMovies.isNotEmpty()) {
            trendingMovies
        } else {
            categoryMovies
        }
    }

    val filteredSource = remember(results, tmdbFiltered, trendingList, isSearchSubmitted, hasActiveFilter, selectedType, selectedGenre, selectedYear) {
        val base = when {
            isSearchSubmitted -> results
            hasActiveFilter && tmdbFiltered.isNotEmpty() -> return@remember tmdbFiltered
            else -> trendingList
        }
        base.filter { movie ->
            val typeMatch = when (selectedType) {
                "Movies" -> !movie.isTvShow
                "TV Shows" -> movie.isTvShow
                "Anime" -> movie.genres.any { it.contains("Anime", ignoreCase = true) || it.contains("Animation", ignoreCase = true) }
                else -> true
            }
            val genreMatch = if (selectedGenre == "Genre") true else {
                movie.genres.any { it.equals(selectedGenre, ignoreCase = true) || it.contains(selectedGenre, ignoreCase = true) }
            }
            val yearMatch = when (selectedYear) {
                "Year" -> true
                "2010s" -> (movie.year?.toIntOrNull() ?: 0) in 2010..2019
                "Classic" -> (movie.year?.toIntOrNull() ?: 9999) in 1900..2009
                else -> movie.year?.contains(selectedYear) == true
            }
            typeMatch && genreMatch && yearMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Large two-line heading matching Screenshot 2
        Text(
            text = "Find\nsomething.",
            color = TextWhite,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Full-width rounded search field
        com.appmovie.ui.components.MovieHubSearchBar(
            value = searchInput,
            onValueChange = {
                searchInput = it
                if (it.isNotBlank()) {
                    viewModel.loadSearchSuggestions(it)
                }
            },
            placeholder = "Movies, series, anime",
            onSearchSubmit = {
                if (searchInput.isNotBlank()) {
                    isSearchSubmitted = true
                    viewModel.searchMovies(searchInput, immediate = true)
                    focusManager.clearFocus()
                }
            },
            onClear = {
                searchInput = ""
                isSearchSubmitted = false
                viewModel.searchMovies("")
            },
            modifier = Modifier.testTag("search_text_input")
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Three horizontally arranged dropdown filters
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            com.appmovie.ui.components.FilterDropdown(
                label = selectedType,
                isActive = selectedType != "All types",
                onClick = { activeFilterMenu = "type" },
                modifier = Modifier.weight(1f)
            )
            com.appmovie.ui.components.FilterDropdown(
                label = selectedGenre,
                isActive = selectedGenre != "Genre",
                onClick = { activeFilterMenu = "genre" },
                modifier = Modifier.weight(1f)
            )
            com.appmovie.ui.components.FilterDropdown(
                label = selectedYear,
                isActive = selectedYear != "Year",
                onClick = { activeFilterMenu = "year" },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (viewModel.isSearching || (isLoadingTrending && !isSearchSubmitted && !hasActiveFilter && trendingList.isEmpty()) || (isLoadingFiltered && hasActiveFilter && !isSearchSubmitted)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TextWhite)
            }
        } else if (!isSearchSubmitted && !hasActiveFilter) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(0.dp),
                contentPadding = PaddingValues(bottom = 104.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "Trending today",
                        color = TextGrey,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (trendingList.isNotEmpty()) {
                    itemsIndexed(trendingList.take(20), key = { idx, item -> "${item.id}_$idx" }) { index, movie ->
                        com.appmovie.ui.components.TrendingMovieItem(
                            rank = index + 1,
                            movie = movie,
                            onClick = {
                                focusManager.clearFocus()
                                viewModel.selectSubject(movie)
                            }
                        )
                    }
                } else if (suggestions.isNotEmpty()) {
                    itemsIndexed(suggestions) { index, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    searchInput = suggestion
                                    isSearchSubmitted = true
                                    viewModel.searchMovies(suggestion, immediate = true)
                                    focusManager.clearFocus()
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (index + 1).toString().padStart(2, '0'),
                                color = TextWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                modifier = Modifier.width(44.dp)
                            )
                            Text(
                                text = suggestion,
                                color = TextWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)
                    }
                }
            }
        } else if (filteredSource.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 100.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.SearchOff, contentDescription = "No Results", tint = TextGrey, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (searchInput.isNotBlank()) "No results found for \"$searchInput\"" else "No matching titles found",
                        color = TextGrey,
                        fontSize = 15.sp
                    )
                }
            }
        } else {
            LazyColumn(
                state = searchListState,
                contentPadding = PaddingValues(bottom = 104.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = if (isSearchSubmitted) "Results (${filteredSource.size})" else "Filtered titles",
                        color = TextGrey,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                itemsIndexed(filteredSource, key = { idx, item -> "${item.id}_$idx" }) { index, movie ->
                    com.appmovie.ui.components.TrendingMovieItem(
                        rank = index + 1,
                        movie = movie,
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.selectSubject(movie)
                        }
                    )
                }

                if (viewModel.isSearchLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = TextWhite,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }
        }
    }

    // Filter dropdown bottom sheet
    if (activeFilterMenu != null) {
        val (sheetTitle, options, currentSelection) = when (activeFilterMenu) {
            "type" -> Triple("Content Type", typeOptions, selectedType)
            "genre" -> Triple("Genre", genreOptions, selectedGenre)
            else -> Triple("Release Year", yearOptions, selectedYear)
        }
        ModalBottomSheet(
            onDismissRequest = { activeFilterMenu = null },
            containerColor = CardDark,
            contentColor = TextWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = sheetTitle,
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    items(options) { option ->
                        val isSelected = option == currentSelection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                .clickable {
                                    when (activeFilterMenu) {
                                        "type" -> selectedType = option
                                        "genre" -> selectedGenre = option
                                        "year" -> selectedYear = option
                                    }
                                    activeFilterMenu = null
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option,
                                color = if (isSelected) TextWhite else TextGrey,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = TextWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

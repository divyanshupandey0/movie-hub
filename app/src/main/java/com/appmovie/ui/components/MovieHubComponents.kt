package com.appmovie.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appmovie.R
import com.appmovie.data.local.HistoryEntity
import com.appmovie.data.model.MovieSubject
import com.appmovie.data.network.TmdbOttService
import com.appmovie.data.network.TmdbTitleAssets
import com.appmovie.ui.theme.*
import com.appmovie.util.ImageOptimizer
import com.appmovie.util.TitleMetadataParser
import kotlinx.coroutines.delay

// ==========================================
// 1. FLOATING GLASS BOTTOM NAVIGATION
// ==========================================

@Composable
fun FloatingBottomNavigation(
    activeTab: String,
    avatarUrl: String?,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val navItems = remember {
        listOf(
            Triple("home", "Home", Icons.Filled.Home to Icons.Outlined.Home),
            Triple("search", "Search", Icons.Filled.Search to Icons.Outlined.Search),
            Triple("library", "Library", Icons.Filled.VideoLibrary to Icons.Outlined.VideoLibrary)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(32.dp),
                    topAlpha = 0.66f,
                    bottomAlpha = 0.48f,
                    borderAlphaTop = 0.28f,
                    borderAlphaBottom = 0.08f
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                navItems.forEach { (route, label, icons) ->
                    val isSelected = activeTab == route
                    val bgColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                        animationSpec = tween(200),
                        label = "nav_bg_$route"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) TextWhite else TextGrey,
                        animationSpec = tween(200),
                        label = "nav_fg_$route"
                    )
                    val itemScale by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0.96f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_scale_$route"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .scale(itemScale)
                            .clip(RoundedCornerShape(26.dp))
                            .background(bgColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectTab(route) }
                            .testTag("nav_$route"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) icons.first else icons.second,
                            contentDescription = label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                // 4th Item: Profile Avatar
                val isProfileSelected = activeTab == "settings" || activeTab == "profile"
                val profileBg by animateColorAsState(
                    targetValue = if (isProfileSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                    animationSpec = tween(200),
                    label = "nav_bg_profile"
                )
                val ringColor by animateColorAsState(
                    targetValue = if (isProfileSelected) TextWhite else Color.White.copy(alpha = 0.28f),
                    animationSpec = tween(200),
                    label = "nav_ring_profile"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(profileBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab("settings") }
                        .testTag("nav_settings"),
                    contentAlignment = Alignment.Center
                ) {
                    val selectedAvatarRes = com.appmovie.util.AvatarManager.getSelectedAvatarRes(LocalContext.current)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, ringColor, CircleShape)
                            .padding(2.dp)
                            .clip(CircleShape)
                    ) {
                        if (!avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "Profile",
                                contentScale = ContentScale.Crop,
                                error = painterResource(id = selectedAvatarRes),
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = selectedAvatarRes),
                                contentDescription = "Profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. HOME SCREEN REUSABLE COMPONENTS
// ==========================================

@Composable
fun MovieHubTopBar(
    onLiveTvClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        GlassCharcoal.copy(alpha = 0.72f),
                        Color(0xFF0E0E0E).copy(alpha = 0.54f),
                        Color.Transparent
                    )
                )
            )
            .border(
                width = 0.5.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.12f)
                    )
                ),
                shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .liquidGlass(shape = RoundedCornerShape(14.dp), topAlpha = 0.62f, bottomAlpha = 0.44f)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextWhite)) {
                        append("MOVIE ")
                    }
                    withStyle(SpanStyle(color = TextWhite.copy(alpha = 0.72f))) {
                        append("HUB")
                    }
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.2.sp
            )
        }

        if (onLiveTvClick != null) {
            Row(
                modifier = Modifier
                    .liquidGlass(shape = RoundedCornerShape(20.dp), topAlpha = 0.64f, bottomAlpha = 0.46f)
                    .clickable { onLiveTvClick() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = "Live TV",
                    tint = TextWhite,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "LIVE TV",
                    color = TextWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
fun MovieMetadataBadges(
    movie: MovieSubject,
    modifier: Modifier = Modifier
) {
    val parsed = remember(movie.id, movie.name, movie.year, movie.dubs) {
        TitleMetadataParser.parse(movie)
    }
    val badges = buildList {
        if (!parsed.releaseYear.isNullOrBlank()) {
            add(Triple(Icons.Outlined.DateRange, parsed.releaseYear, TextWhite))
        }
        add(
            Triple(
                if (movie.isTvShow) Icons.Outlined.Tv else Icons.Outlined.Movie,
                parsed.contentType,
                TextWhite
            )
        )
        if (!parsed.quality.isNullOrBlank()) {
            add(Triple(Icons.Outlined.HighQuality, parsed.quality, TextWhite))
        }
        if (!parsed.language.isNullOrBlank()) {
            add(Triple(Icons.Outlined.Translate, parsed.language, TextWhite))
        }
        if (!movie.rating.isNullOrBlank() && movie.rating != "Not available") {
            val formatted = if (movie.rating.contains("/")) movie.rating else "${movie.rating}/10"
            add(Triple(Icons.Filled.Star, "IMDb $formatted", TextWhite))
        }
        if (movie.genres.isNotEmpty()) {
            add(Triple(Icons.Outlined.LocalOffer, movie.genres.first(), TextWhite))
        }
    }

    if (badges.isEmpty()) return

    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(badges) { (icon, text, tint) ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xB3141418))
                    .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = text,
                    color = TextWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun HeroActionButtons(
    isInWatchlist: Boolean,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Play - Large white pill-shaped button with black play icon
        Button(
            onClick = onPlayClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play",
                tint = Color.Black,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Play",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        // 2. Details - Transparent dark button with white border
        OutlinedButton(
            onClick = onDetailsClick,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0x66101010),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(0.9f)
                .height(46.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Details",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Details",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }

        // 3. Add to Watchlist - Circular plus button
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (isInWatchlist) Color.White.copy(alpha = 0.22f) else GlassCharcoal.copy(alpha = 0.55f))
                .border(
                    1.dp,
                    if (isInWatchlist) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                    CircleShape
                )
                .clickable { onToggleWatchlist() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isInWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                contentDescription = if (isInWatchlist) "In Watchlist" else "Add to Watchlist",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun FeaturedHeroSection(
    movies: List<MovieSubject>,
    isFavorite: (MovieSubject) -> Boolean,
    onPlayClick: (MovieSubject) -> Unit,
    onDetailsClick: (MovieSubject) -> Unit,
    onToggleWatchlist: (MovieSubject) -> Unit,
    onLiveTvClick: (() -> Unit)? = null,
    showTopBar: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (movies.isEmpty()) return

    var currentPage by remember(movies.size) { mutableIntStateOf(0) }
    var isUserInteracting by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isLifecycleResumed by remember { mutableStateOf(true) }
    val context = LocalContext.current

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                isLifecycleResumed = true
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                isLifecycleResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Preload next & previous hero backdrops so transitions never flash blank
    LaunchedEffect(currentPage, movies) {
        if (movies.size > 1) {
            val nextIdx = (currentPage + 1) % movies.size
            val nextMovie = movies[nextIdx]
            val nextUrl = (nextMovie.backdrop?.ifBlank { null } ?: nextMovie.poster)
                .replace("/t/p/w500", "/t/p/w1280")
                .replace("/t/p/w780", "/t/p/w1280")
            if (nextUrl.isNotBlank()) {
                coil.Coil.imageLoader(context).enqueue(
                    coil.request.ImageRequest.Builder(context)
                        .data(nextUrl)
                        .precision(coil.size.Precision.EXACT)
                        .build()
                )
            }
        }
    }

    // Auto-rotate featured content every 6s when visible and not interacting
    LaunchedEffect(currentPage, movies.size, isUserInteracting, isLifecycleResumed) {
        if (movies.size > 1 && !isUserInteracting && isLifecycleResumed) {
            delay(6000L)
            if (!isUserInteracting && isLifecycleResumed) {
                currentPage = (currentPage + 1) % movies.size
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 460.dp)
                .pointerInput(movies.size) {
                    if (movies.size <= 1) return@pointerInput
                    var accumulatedDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isUserInteracting = true
                            accumulatedDrag = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            accumulatedDrag += dragAmount
                        },
                        onDragEnd = {
                            if (accumulatedDrag < -65f) {
                                currentPage = (currentPage + 1) % movies.size
                            } else if (accumulatedDrag > 65f) {
                                currentPage = if (currentPage - 1 < 0) movies.size - 1 else currentPage - 1
                            }
                            isUserInteracting = false
                        },
                        onDragCancel = {
                            isUserInteracting = false
                        }
                    )
                }
        ) {
            AnimatedContent(
                targetState = currentPage.coerceIn(0, (movies.size - 1).coerceAtLeast(0)),
                transitionSpec = {
                    (fadeIn(tween(750)) + scaleIn(initialScale = 1.06f, animationSpec = tween(900))) togetherWith
                        (fadeOut(tween(650)) + scaleOut(targetScale = 0.98f, animationSpec = tween(700)))
                },
                label = "hero_banner_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { page ->
                    val movie = movies[page]
                    val parsedHero = remember(movie.id, movie.name, movie.year) {
                        TitleMetadataParser.parse(movie)
                    }
                    var heroAssets by remember(movie.id) { mutableStateOf(TmdbTitleAssets()) }
                    var heroLogoFailed by remember(movie.id) { mutableStateOf(false) }

                    LaunchedEffect(movie.id) {
                        heroLogoFailed = false
                        heroAssets = TmdbOttService.fetchTitleAssets(
                            title = parsedHero.cleanTitle,
                            year = parsedHero.releaseYear ?: movie.year,
                            isTvShow = movie.isTvShow
                        )
                    }

                    val optimalHeroUrl = remember(movie.backdrop, heroAssets.backdropUrl, movie.poster) {
                        val rawBackdrop = movie.backdrop?.ifBlank { null }
                            ?: heroAssets.backdropUrl?.ifBlank { null }
                        val highResBackdrop = rawBackdrop?.replace("/t/p/w500", "/t/p/w1280")?.replace("/t/p/w780", "/t/p/w1280")
                        highResBackdrop ?: ImageOptimizer.getOptimalUrl(movie.poster, 1280)
                    }
                    val heroAmbient = remember(movie.averageHue) {
                        ImageOptimizer.parseAverageHue(movie.averageHue)
                    }
                    val heroPlaceholder = remember(movie.blurHash, heroAmbient) {
                        ImageOptimizer.getBlurHashPainter(movie.blurHash, 30, 20)
                            ?: androidx.compose.ui.graphics.painter.ColorPainter(heroAmbient)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onDetailsClick(movie) }
                    ) {
                        AsyncImage(
                            model = coil.request.ImageRequest.Builder(LocalContext.current)
                                .data(optimalHeroUrl)
                                .precision(coil.size.Precision.EXACT)
                                .crossfade(450)
                                .build(),
                            contentDescription = movie.name,
                            placeholder = heroPlaceholder,
                            error = heroPlaceholder,
                            contentScale = ContentScale.Crop,
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top vignette + bottom pure black gradient overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.55f),
                                            Color.Transparent,
                                            Color.Transparent,
                                            PureBlack.copy(alpha = 0.55f),
                                            PureBlack.copy(alpha = 0.88f),
                                            PureBlack
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            val heroLogoUrl = heroAssets.logoUrl?.takeIf { !heroLogoFailed && it.isNotBlank() }
                            if (heroLogoUrl != null) {
                                AsyncImage(
                                    model = coil.request.ImageRequest.Builder(LocalContext.current)
                                        .data(heroLogoUrl)
                                        .memoryCacheKey(heroLogoUrl)
                                        .diskCacheKey(heroLogoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = parsedHero.cleanTitle,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    onError = { heroLogoFailed = true },
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .heightIn(max = 68.dp)
                                )
                            } else {
                                Text(
                                    text = parsedHero.cleanTitle,
                                    fontSize = 28.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextWhite,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            MovieMetadataBadges(movie = movie)

                            Spacer(modifier = Modifier.height(14.dp))

                            HeroActionButtons(
                                isInWatchlist = isFavorite(movie),
                                onPlayClick = { onPlayClick(movie) },
                                onDetailsClick = { onDetailsClick(movie) },
                                onToggleWatchlist = { onToggleWatchlist(movie) }
                            )
                        }
                    }
            }

            // Movie Hub branding overlaid at top (optional when managed externally for scroll-hide)
            if (showTopBar) {
                MovieHubTopBar(
                    onLiveTvClick = onLiveTvClick,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }
        }

        // Dash page indicator dots below hero
        if (movies.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(movies.size) { index ->
                    val isSelected = currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 20.dp else 12.dp,
                        animationSpec = tween(200),
                        label = "dot_w_$index"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .width(width)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) TextWhite else CardBorder)
                    )
                }
            }
        }
    }
}

@Composable
fun MovieCategoryTabs(
    categories: List<Pair<Int, String>>,
    selectedId: Int,
    onSelectCategory: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (categories.isEmpty()) return

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = if (categories.size <= 4) Arrangement.SpaceEvenly else Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(categories) { (id, label) ->
            val isSelected = selectedId == id
            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectCategory(id) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    color = if (isSelected) TextWhite else TextGrey,
                    fontSize = if (isSelected) 18.sp else 15.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 5.dp else 0.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) TextWhite else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun rememberResponsivePosterWidth(): Dp {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return remember(screenWidthDp) {
        ((screenWidthDp - 48) / 2.65f).dp.coerceIn(130.dp, 152.dp)
    }
}

@Composable
fun IMDbRatingBadge(
    rating: String?,
    modifier: Modifier = Modifier
) {
    val cleaned = remember(rating) {
        rating?.trim()?.takeIf {
            it.isNotBlank() && it != "Not available" && it != "0" && it != "0.0"
        }
    } ?: return

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .border(0.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = "IMDb",
                color = TextWhite,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = cleaned,
            color = TextGrey,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun CinemaStatusBadge(
    text: String,
    isAccent: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isAccent) GlassDarkGrey.copy(alpha = 0.90f) else GlassCharcoal.copy(alpha = 0.72f))
            .border(
                0.5.dp,
                if (isAccent) Color.White.copy(alpha = 0.40f) else Color.White.copy(alpha = 0.20f),
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun PlaybackProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Color.White.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                .fillMaxHeight()
                .background(TextWhite)
        )
    }
}

@Composable
fun HomeSectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TextWhite)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = TextGrey,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 13.dp)
                )
            }
        }

        if (!actionText.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionText,
                color = TextGrey,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onActionClick() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
fun MovieHubSectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) = HomeSectionHeader(title = title, actionText = actionText, onActionClick = onActionClick, modifier = modifier)

@Composable
fun ContinueWatchingSection(
    historyItems: List<HistoryEntity>,
    onItemClick: (HistoryEntity) -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (historyItems.isEmpty()) return
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val cardWidth = remember(screenWidthDp) {
        ((screenWidthDp - 44) * 0.48f).dp.coerceIn(168.dp, 224.dp)
    }

    Column(modifier = modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)) {
        HomeSectionHeader(
            title = "Continue Watching",
            actionText = "Clear",
            onActionClick = onClearClick
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(historyItems.take(15), key = { it.id }) { item ->
                val progress = if (item.totalTime > 0L) {
                    (item.seeTime.toFloat() / item.totalTime.toFloat()).coerceIn(0.03f, 1f)
                } else 0.15f

                val cwParsed = remember(item.id, item.name) {
                    TitleMetadataParser.parseRaw(item.name, isTvShow = item.isTvShow)
                }
                var cwAssets by remember(item.subjectId) { mutableStateOf(TmdbTitleAssets()) }
                var cwLogoFailed by remember(item.subjectId) { mutableStateOf(false) }

                LaunchedEffect(item.subjectId) {
                    cwLogoFailed = false
                    cwAssets = TmdbOttService.fetchTitleAssets(
                        title = cwParsed.cleanTitle,
                        year = cwParsed.releaseYear,
                        isTvShow = item.isTvShow
                    )
                }

                val remainingLabel = remember(item.seeTime, item.totalTime) {
                    if (item.totalTime > 0L) {
                        val remMin = ((item.totalTime - item.seeTime).coerceAtLeast(0L) / 60_000L).toInt()
                        when {
                            remMin >= 60 -> {
                                val h = remMin / 60
                                val m = remMin % 60
                                if (m > 0) "${h}h ${m}m" else "${h}h"
                            }
                            remMin > 0 -> "${remMin}m"
                            else -> "1m"
                        }
                    } else null
                }

                val bottomLabel = remember(item.isTvShow, item.season, item.episode, remainingLabel) {
                    if (item.isTvShow && item.season > 0 && item.episode > 0) {
                        val epPart = "S${item.season}, E${item.episode}"
                        if (remainingLabel != null) "$epPart • $remainingLabel" else epPart
                    } else if (item.isTvShow) {
                        remainingLabel?.let { "Series • $it" } ?: "Series"
                    } else {
                        remainingLabel?.let { "$it left" } ?: "Resume"
                    }
                }

                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CardDark)
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .clickable { onItemClick(item) }
                ) {
                    val thumb = remember(cwAssets.backdropUrl, item.poster) {
                        val raw = cwAssets.backdropUrl?.takeIf { it.isNotBlank() } ?: item.poster
                        ImageOptimizer.getOptimalUrl(raw, 640)
                    }
                    AsyncImage(
                        model = coil.request.ImageRequest.Builder(LocalContext.current)
                            .data(thumb)
                            .memoryCacheKey(thumb)
                            .diskCacheKey(thumb)
                            .size(width = 640, height = 360)
                            .precision(coil.size.Precision.INEXACT)
                            .crossfade(false)
                            .build(),
                        contentDescription = cwParsed.cleanTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle cinematic dark vignette for title & bottom info readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.12f),
                                        Color.Black.copy(alpha = 0.30f),
                                        Color.Black.copy(alpha = 0.84f)
                                    )
                                )
                            )
                    )

                    // Title artwork (or clean uppercase title fallback) centered inside the card
                    val cwLogoUrl = cwAssets.logoUrl?.takeIf { !cwLogoFailed && it.isNotBlank() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (cwLogoUrl != null) {
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(LocalContext.current)
                                    .data(cwLogoUrl)
                                    .memoryCacheKey(cwLogoUrl)
                                    .diskCacheKey(cwLogoUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = cwParsed.cleanTitle,
                                contentScale = ContentScale.Fit,
                                onError = { cwLogoFailed = true },
                                modifier = Modifier
                                    .fillMaxWidth(0.78f)
                                    .heightIn(max = 34.dp)
                            )
                        } else {
                            Text(
                                text = cwParsed.cleanTitle.uppercase(),
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Bottom metadata + thin playback progress bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = TextWhite,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = bottomLabel,
                                color = TextWhite.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        PlaybackProgressIndicator(
                            progress = progress,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Top10TodaySection(
    movies: List<MovieSubject>,
    onMovieClick: (MovieSubject) -> Unit,
    modifier: Modifier = Modifier
) {
    if (movies.isEmpty()) return
    val posterWidth = rememberResponsivePosterWidth()

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "TOP 10 TODAY",
                color = GlassSoftGrey,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TextWhite)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Top 10 Today",
                    color = TextWhite,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            itemsIndexed(movies.take(10), key = { idx, m -> "top10_${m.id}_$idx" }) { index, movie ->
                val rankStr = (index + 1).toString()
                val topParsed = remember(movie.id, movie.name) {
                    TitleMetadataParser.parse(movie)
                }
                Column(
                    modifier = Modifier
                        .width(posterWidth + 32.dp)
                        .clickable { onMovieClick(movie) }
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Oversized Netflix-style ranking number behind/beside left edge of poster
                        Text(
                            text = rankStr,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = if (index == 9) 76.sp else 92.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-4).sp,
                            style = TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = androidx.compose.ui.geometry.Offset(4f, 6f),
                                    blurRadius = 12f
                                )
                            ),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(bottom = 0.dp)
                        )

                        Box(
                            modifier = Modifier
                                .padding(start = 32.dp)
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(15.dp))
                                .background(CardDark)
                                .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(15.dp))
                        ) {
                            val optimalPosterUrl = remember(movie.poster) {
                                ImageOptimizer.getOptimalUrl(movie.poster, 420)
                            }
                            AsyncImage(
                                model = coil.request.ImageRequest.Builder(LocalContext.current)
                                    .data(optimalPosterUrl)
                                    .memoryCacheKey(optimalPosterUrl)
                                    .diskCacheKey(optimalPosterUrl)
                                    .size(width = 420, height = 630)
                                    .precision(coil.size.Precision.INEXACT)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = topParsed.cleanTitle,
                                contentScale = ContentScale.Crop,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = topParsed.cleanTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 32.dp)
                    )

                    if (!movie.rating.isNullOrBlank() && movie.rating != "0" && movie.rating != "0.0") {
                        Spacer(modifier = Modifier.height(4.dp))
                        IMDbRatingBadge(
                            rating = movie.rating,
                            modifier = Modifier.padding(start = 32.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MoviePosterCard(
    movie: MovieSubject,
    onClick: () -> Unit,
    badgeText: String? = null,
    modifier: Modifier = Modifier.width(rememberResponsivePosterWidth())
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(120),
        label = "poster_scale"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(15.dp))
                .background(CardDark)
        ) {
            val optimalPosterUrl = remember(movie.poster) {
                ImageOptimizer.getOptimalUrl(movie.poster, 360)
            }
            val placeholderColor = remember(movie.averageHue) {
                ImageOptimizer.parseAverageHue(movie.averageHue)
            }
            val placeholderPainter = remember(movie.blurHash, placeholderColor) {
                ImageOptimizer.getBlurHashPainter(movie.blurHash, 20, 20)
                    ?: androidx.compose.ui.graphics.painter.ColorPainter(placeholderColor)
            }

            AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(optimalPosterUrl)
                    .memoryCacheKey(optimalPosterUrl)
                    .diskCacheKey(optimalPosterUrl)
                    .size(width = 360, height = 540)
                    .precision(coil.size.Precision.INEXACT)
                    .crossfade(false)
                    .build(),
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                placeholder = placeholderPainter,
                error = placeholderPainter,
                modifier = Modifier.fillMaxSize()
            )

            val cardParsed = remember(movie.id, movie.name, movie.year, movie.dubs) {
                TitleMetadataParser.parse(movie)
            }
            val effectiveBadge = badgeText ?: cardParsed.quality
            if (!effectiveBadge.isNullOrBlank()) {
                CinemaStatusBadge(
                    text = effectiveBadge,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val cardTitleParsed = remember(movie.id, movie.name) {
            TitleMetadataParser.parse(movie)
        }
        Text(
            text = cardTitleParsed.cleanTitle,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val hasRating = !movie.rating.isNullOrBlank() && movie.rating != "Not available" && movie.rating != "0" && movie.rating != "0.0"
        val hasYear = !movie.year.isNullOrBlank() && movie.year != "Not available"
        if (hasRating || hasYear) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasRating) {
                    IMDbRatingBadge(rating = movie.rating)
                }
                if (hasYear && !hasRating) {
                    Text(
                        text = movie.year!!,
                        color = TextGrey,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SeriesPosterCard(
    series: MovieSubject,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(rememberResponsivePosterWidth())
) {
    val seasonBadge = if (series.totalSeasons > 1) "${series.totalSeasons} Seasons" else null
    MoviePosterCard(
        movie = series,
        onClick = onClick,
        badgeText = seasonBadge,
        modifier = modifier
    )
}

@Composable
fun HorizontalMovieCarousel(
    title: String,
    subtitle: String? = null,
    items: List<MovieSubject>,
    onItemClick: (MovieSubject) -> Unit,
    isSeriesSection: Boolean = false,
    badgeForItem: ((MovieSubject) -> String?)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        HomeSectionHeader(title = title, subtitle = subtitle)

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                if (isSeriesSection) {
                    SeriesPosterCard(
                        series = item,
                        onClick = { onItemClick(item) }
                    )
                } else {
                    MoviePosterCard(
                        movie = item,
                        onClick = { onItemClick(item) },
                        badgeText = badgeForItem?.invoke(item)
                    )
                }
            }
        }
    }
}

// ==========================================
// 3. SEARCH SCREEN REUSABLE COMPONENTS
// ==========================================

@Composable
fun MovieHubSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearchSubmit: () -> Unit = {},
    onClear: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardDark)
            .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = "Search",
            tint = TextGrey,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = TextGrey,
                    fontSize = 15.sp
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(TextWhite),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Clear",
                    tint = TextGrey,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun FilterDropdown(
    label: String,
    isActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .liquidGlass(shape = RoundedCornerShape(10.dp), highlight = isActive)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = if (isActive) TextWhite else TextGrey,
            fontSize = 13.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = if (isActive) TextWhite else TextGrey,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun TrendingMovieItem(
    rank: Int,
    movie: MovieSubject,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = rank.toString().padStart(2, '0'),
                color = TextWhite,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(44.dp)
            )

            val thumbUrl = remember(movie.poster) {
                ImageOptimizer.getOptimalUrl(movie.poster, 180)
            }
            AsyncImage(
                model = thumbUrl,
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                placeholder = androidx.compose.ui.graphics.painter.ColorPainter(
                    ImageOptimizer.parseAverageHue(movie.averageHue, CardDark)
                ),
                error = androidx.compose.ui.graphics.painter.ColorPainter(CardDark),
                modifier = Modifier
                    .size(width = 50.dp, height = 72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardDark)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                val itemParsed = remember(movie.id, movie.name, movie.year, movie.dubs) {
                    TitleMetadataParser.parse(movie)
                }
                Text(
                    text = itemParsed.cleanTitle,
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val metaParts = buildList {
                    add(itemParsed.contentType)
                    if (!itemParsed.releaseYear.isNullOrBlank()) {
                        add(itemParsed.releaseYear)
                    }
                    if (!itemParsed.language.isNullOrBlank()) {
                        add(itemParsed.language)
                    }
                    if (!itemParsed.quality.isNullOrBlank()) {
                        add(itemParsed.quality)
                    } else if (!movie.rating.isNullOrBlank() && movie.rating != "Not available") {
                        add("★ ${movie.rating}")
                    } else {
                        add("HD")
                    }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    color = TextGrey,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)
    }
}

// ==========================================
// 4. LIBRARY SCREEN REUSABLE COMPONENTS
// ==========================================

@Composable
fun LibraryTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, title ->
            val isSelected = selectedIndex == index
            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectTab(index) }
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
                        .width(if (isSelected) 48.dp else 0.dp)
                        .height(2.5.dp)
                        .background(if (isSelected) TextWhite else Color.Transparent)
                )
            }
        }
    }
}

@Composable
fun EmptyLibraryState(
    icon: ImageVector = Icons.Outlined.BookmarkBorder,
    title: String = "Your library is empty",
    subtitle: String = "Save movies and series to build your collection.",
    buttonText: String = "Explore titles",
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CardDark)
                .border(1.dp, CardBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextWhite,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = title,
            color = TextWhite,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = subtitle,
            color = TextGrey,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        OutlinedButton(
            onClick = onActionClick,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, CardBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CardDark,
                contentColor = TextWhite
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
        ) {
            Text(
                text = buttonText,
                color = TextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ==========================================
// 5. SETTINGS / PROFILE REUSABLE COMPONENTS
// ==========================================

@Composable
fun ProfileAccountCard(
    name: String,
    badge: String,
    subtitle: String,
    avatarUrl: String?,
    buttonLabel: String = "Switch",
    onSwitchClick: () -> Unit,
    onCardClick: () -> Unit = onSwitchClick,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(18.dp), topAlpha = 0.72f, bottomAlpha = 0.56f)
            .clickable { onCardClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val selectedAvatarRes = com.appmovie.util.AvatarManager.getSelectedAvatarRes(LocalContext.current)
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .border(1.dp, CardBorder, CircleShape)
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    error = painterResource(id = selectedAvatarRes),
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            } else {
                Image(
                    painter = painterResource(id = selectedAvatarRes),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    color = TextWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1A1A1E))
                        .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        color = TextWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = TextGrey,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        OutlinedButton(
            onClick = onSwitchClick,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, CardBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0xFF16161A),
                contentColor = TextWhite
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = buttonLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SettingsCategory(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = TextGrey,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(shape = RoundedCornerShape(18.dp), topAlpha = 0.68f, bottomAlpha = 0.52f),
            content = content
        )
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    trailingBadge: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFF18181C))
                    .border(1.dp, Color(0xFF2A2A30), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = TextWhite,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextGrey,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!trailingBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1C1C22))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = trailingBadge,
                        color = TextWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = TextGrey,
                modifier = Modifier.size(18.dp)
            )
        }

        if (showDivider) {
            HorizontalDivider(
                color = SubtleDivider,
                thickness = 0.8.dp,
                modifier = Modifier.padding(start = 68.dp, end = 14.dp)
            )
        }
    }
}

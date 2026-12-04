package com.euthopiar.ui.settings.pages

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.core.nuvio.NuvioDiagnostics
import com.euthopiar.core.nuvio.NuvioProvider
import com.euthopiar.core.nuvio.NuvioScraperMeta
import com.euthopiar.core.nuvio.NuvioScraperStatus
import com.euthopiar.ui.settings.components.*
import com.euthopiar.ui.theme.AppFontFamily
import com.euthopiar.ui.theme.LocalAmoledMode
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AccentRed = Color(0xFFE50914)
private val DarkCardBg = Color(0xFF141418)
private val BorderStroke = Color.White.copy(alpha = 0.12f)

enum class NuvioFilter(val label: String) {
    ALL("All"),
    HINDI("Hindi \uD83C\uDDE8\uD83C\uDDF3"),
    MOVIES("Movies"),
    SERIES("TV Shows"),
    ACTIVE("Active")
}

@Composable
fun NuvioSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    val provider = remember { NuvioProvider.getInstance(context) }

    val isNuvioEnabled by provider.isNuvioEnabled.collectAsState()
    val manifest by provider.manifestFlow.collectAsState()
    val scrapers by provider.scrapersFlow.collectAsState()
    val diagnosticsMap by provider.diagnosticsFlow.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(NuvioFilter.ALL) }
    var isRefreshing by remember { mutableStateOf(false) }
    var testingScraperId by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val filteredScrapers = remember(scrapers, searchQuery, selectedFilter, isNuvioEnabled) {
        scrapers.filter { scraper ->
            val matchesSearch = if (searchQuery.isBlank()) true else {
                val q = searchQuery.trim().lowercase()
                scraper.name.lowercase().contains(q) ||
                scraper.id.lowercase().contains(q) ||
                scraper.contentLanguage.any { it.lowercase().contains(q) } ||
                scraper.formats.any { it.lowercase().contains(q) }
            }

            val matchesFilter = when (selectedFilter) {
                NuvioFilter.ALL -> true
                NuvioFilter.HINDI -> scraper.isHindiSupported
                NuvioFilter.MOVIES -> scraper.supportsType("movie")
                NuvioFilter.SERIES -> scraper.supportsType("tv")
                NuvioFilter.ACTIVE -> provider.isScraperEnabled(scraper.id)
            }

            matchesSearch && matchesFilter
        }
    }

    val totalScrapers = scrapers.size
    val enabledCount = scrapers.count { provider.isScraperEnabled(it.id) }
    val playableVerifiedCount = diagnosticsMap.values.sumOf { it.playableSourceCount }

    val pageBg = if (isAmoled) Color.Black else Color(0xFF0A0A0E)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            // Top Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "All-in-One-Nuvio",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "Source Provider Collection & Scrapers",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        )
                    }

                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = AccentRed,
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            }

            // Master Switch
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkCardBg)
                            .border(1.dp, BorderStroke, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable All-in-One-Nuvio",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    color = Color.White
                                )
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isNuvioEnabled) "Active · Discovers direct streams from 66+ scrapers" else "Disabled · Scrapers will not be queried",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.55f)
                                )
                            )
                        }
                        Switch(
                            checked = isNuvioEnabled,
                            onCheckedChange = { provider.setNuvioEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentRed,
                                uncheckedThumbColor = Color.White.copy(alpha = 0.6f),
                                uncheckedTrackColor = Color.White.copy(alpha = 0.15f)
                            )
                        )
                    }
                }
            }

            // Summary Stats Cards
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "TOTAL",
                        value = "$totalScrapers",
                        subtitle = "Scrapers found",
                        accentColor = Color.White
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "ENABLED",
                        value = "$enabledCount",
                        subtitle = "Active in search",
                        accentColor = AccentRed
                    )
                    StatCard(
                        modifier = Modifier.weight(1f),
                        title = "PLAYABLE",
                        value = "$playableVerifiedCount",
                        subtitle = "Verified streams",
                        accentColor = Color(0xFF4CAF50)
                    )
                }
            }

            // Action Buttons
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Refresh Button
                    Button(
                        onClick = {
                            scope.launch {
                                isRefreshing = true
                                val res = provider.refreshManifest(forceRemote = true)
                                isRefreshing = false
                                feedbackMessage = if (res.isSuccess) {
                                    "Manifest refreshed: ${res.getOrThrow().scrapers.size} scrapers updated"
                                } else {
                                    "Refresh error: ${res.exceptionOrNull()?.message}"
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.10f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Refresh",
                            style = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        )
                    }

                    // Test All Button
                    Button(
                        onClick = {
                            scope.launch {
                                feedbackMessage = "Testing enabled scrapers on sample title..."
                                val enabled = scrapers.filter { provider.isScraperEnabled(it.id) }.take(6)
                                enabled.forEach { sc ->
                                    testingScraperId = sc.id
                                    provider.testScraper(sc.id)
                                }
                                testingScraperId = null
                                feedbackMessage = "Completed testing sample scrapers"
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentRed.copy(alpha = 0.85f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Test Providers",
                            style = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        )
                    }
                }
            }

            // Feedback Message Bar
            if (!feedbackMessage.isNullOrBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = AccentRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = feedbackMessage.orEmpty(),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { feedbackMessage = null },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss",
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(DarkCardBg)
                            .border(1.dp, BorderStroke, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search",
                            tint = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 13.sp,
                                color = Color.White
                            ),
                            cursorBrush = SolidColor(AccentRed),
                            singleLine = true,
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search by scraper name, format, or language...",
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 13.sp,
                                            color = Color.White.copy(alpha = 0.35f)
                                        )
                                    )
                                }
                                innerTextField()
                            }
                        )
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear",
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Filter Chips Row
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NuvioFilter.entries.forEach { filter ->
                            val isSelected = selectedFilter == filter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) AccentRed else Color.White.copy(alpha = 0.08f))
                                    .clickable { selectedFilter = filter }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 12.sp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Scrapers Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SCRAPERS (${filteredScrapers.size})",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.1.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    )
                    Text(
                        text = "Manifest v${manifest?.version ?: "1.0.0"}",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.4f)
                        )
                    )
                }
            }

            // Scraper Cards List
            if (filteredScrapers.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotEmpty()) "No scrapers matching \"$searchQuery\"" else "No scrapers available",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.45f)
                            )
                        )
                    }
                }
            } else {
                items(filteredScrapers, key = { it.id }) { scraper ->
                    val isEnabled = isNuvioEnabled && provider.isScraperEnabled(scraper.id)
                    val diag = diagnosticsMap[scraper.id]
                    val isTestingThis = testingScraperId == scraper.id

                    ScraperCard(
                        scraper = scraper,
                        isEnabled = isEnabled,
                        diagnostics = diag,
                        isTesting = isTestingThis,
                        onToggle = { enable ->
                            provider.setScraperEnabled(scraper.id, enable)
                        },
                        onTest = {
                            scope.launch {
                                testingScraperId = scraper.id
                                provider.testScraper(scraper.id)
                                testingScraperId = null
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(DarkCardBg)
            .border(1.dp, BorderStroke, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = Color.White.copy(alpha = 0.45f)
            )
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = accentColor
            )
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.5f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScraperCard(
    scraper: NuvioScraperMeta,
    isEnabled: Boolean,
    diagnostics: NuvioDiagnostics?,
    isTesting: Boolean,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit
) {
    var expandedDetails by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DarkCardBg)
            .border(1.dp, BorderStroke, RoundedCornerShape(14.dp))
            .clickable { expandedDetails = !expandedDetails }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Letter avatar / logo
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (scraper.isHindiSupported) AccentRed.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = scraper.name.firstOrNull()?.uppercase() ?: "S",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = if (scraper.isHindiSupported) AccentRed else Color.White
                    )
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = scraper.name,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "v${scraper.version}",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.4f)
                        )
                    )
                }

                if (!scraper.description.isNullOrBlank()) {
                    Text(
                        text = scraper.description.orEmpty(),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AccentRed,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.6f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.15f)
                )
            )
        }

        // Badges: Languages & Formats
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Types badge
            TextBadge(
                text = scraper.supportedTypes.joinToString("/").uppercase(),
                bgColor = Color.White.copy(alpha = 0.08f),
                textColor = Color.White.copy(alpha = 0.7f)
            )

            // Languages badge
            if (scraper.contentLanguage.isNotEmpty()) {
                val hasHindi = scraper.isHindiSupported
                TextBadge(
                    text = scraper.contentLanguage.take(3).joinToString(", ").uppercase(),
                    bgColor = if (hasHindi) AccentRed.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                    textColor = if (hasHindi) AccentRed else Color.White.copy(alpha = 0.7f)
                )
            }

            // Formats badge
            if (scraper.formats.isNotEmpty()) {
                TextBadge(
                    text = scraper.formats.take(2).joinToString(", ").uppercase(),
                    bgColor = Color.White.copy(alpha = 0.06f),
                    textColor = Color.White.copy(alpha = 0.6f)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Status Pill
            val statusColor = when (diagnostics?.status) {
                NuvioScraperStatus.SUCCESS -> Color(0xFF4CAF50)
                NuvioScraperStatus.EXTRACTING -> Color(0xFFFFB300)
                NuvioScraperStatus.ERROR -> Color(0xFFE53935)
                NuvioScraperStatus.DISABLED -> Color.White.copy(alpha = 0.35f)
                else -> Color(0xFF2196F3)
            }

            TextBadge(
                text = diagnostics?.requestStatus ?: "Ready",
                bgColor = statusColor.copy(alpha = 0.18f),
                textColor = statusColor
            )
        }

        // Diagnostics Details Box
        if (diagnostics != null && (diagnostics.requestCount > 0 || expandedDetails)) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Sources: ${diagnostics.actualSourceCount} raw · ${diagnostics.playableSourceCount} playable",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
                    )
                    if (diagnostics.responseTimeMs > 0) {
                        Text(
                            text = "${diagnostics.responseTimeMs} ms",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f))
                        )
                    }
                }

                if (!diagnostics.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Error: ${diagnostics.errorMessage}",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color(0xFFEF5350))
                    )
                }
            }
        }

        // Test Provider Button
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onTest,
                enabled = !isTesting && isEnabled,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                        color = AccentRed
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (isTesting) "Testing..." else "Test Live",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isEnabled) AccentRed else Color.White.copy(alpha = 0.3f)
                    )
                )
            }
        }
    }
}

@Composable
private fun TextBadge(
    text: String,
    bgColor: Color,
    textColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                color = textColor
            )
        )
    }
}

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
import com.euthopiar.core.filmsnaps.FilmSnapsAuditStatus
import com.euthopiar.core.filmsnaps.FilmSnapsProviderAuditInfo
import com.euthopiar.core.filmsnaps.FilmSnapsProviderManager
import com.euthopiar.ui.theme.AppFontFamily
import com.euthopiar.ui.theme.LocalAmoledMode
import kotlinx.coroutines.launch

private val AccentGreen = Color(0xFF00E676)
private val AccentAmber = Color(0xFFFFB300)
private val AccentRed = Color(0xFFFF5252)
private val AccentBlue = Color(0xFF2979FF)
private val DarkCardBg = Color(0xFF141418)
private val BorderStroke = Color.White.copy(alpha = 0.12f)

enum class FilmSnapsFilter(val label: String) {
    ALL("All (20)"),
    DIRECT("Direct HLS"),
    HINDI("Hindi Audio"),
    EMBED("Embeds"),
    UNAVAILABLE("Offline / Dead")
}

@Composable
fun FilmSnapsSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    val manager = remember { FilmSnapsProviderManager.getInstance(context) }

    val providers by manager.auditStateFlow.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(FilmSnapsFilter.ALL) }
    var isCheckingAll by remember { mutableStateOf(false) }
    var testingProviderId by remember { mutableStateOf<String?>(null) }
    var showTokenConfig by remember { mutableStateOf(false) }
    var authTokenText by remember { mutableStateOf(manager.penguProvider.getAuthToken()) }

    val filteredProviders = remember(providers, searchQuery, selectedFilter) {
        providers.filter { p ->
            val matchesSearch = if (searchQuery.isBlank()) true else {
                val q = searchQuery.trim().lowercase()
                p.name.lowercase().contains(q) ||
                p.displayName.lowercase().contains(q) ||
                p.id.lowercase().contains(q) ||
                p.baseUrl.lowercase().contains(q)
            }

            val matchesFilter = when (selectedFilter) {
                FilmSnapsFilter.ALL -> true
                FilmSnapsFilter.DIRECT -> p.id in listOf("filmsnaps_moviebox", "filmsnaps_way2movies") || p.status == FilmSnapsAuditStatus.COMPATIBLE
                FilmSnapsFilter.HINDI -> p.hindiAudioSupported
                FilmSnapsFilter.EMBED -> p.status == FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE
                FilmSnapsFilter.UNAVAILABLE -> p.status == FilmSnapsAuditStatus.UNAVAILABLE || p.status == FilmSnapsAuditStatus.CONFIGURATION_ONLY_MISSING_IMPLEMENTATION
            }

            matchesSearch && matchesFilter
        }
    }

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

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FilmSnaps Provider Audit",
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = Color.White
                        )
                        Text(
                            text = "20-Provider analysis & native Media3 integration",
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }

                    // Test all health button
                    IconButton(
                        onClick = {
                            if (!isCheckingAll) {
                                isCheckingAll = true
                                scope.launch {
                                    manager.checkAllProvidersHealth()
                                    isCheckingAll = false
                                }
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        if (isCheckingAll) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = AccentGreen
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Check Health",
                                tint = AccentGreen
                            )
                        }
                    }
                }
            }

            // Summary Stats Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCardBg)
                        .border(1.dp, BorderStroke, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Architecture Verification Status",
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentGreen.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Media3 Protected",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(label = "Audited", value = "20", color = Color.White, modifier = Modifier.weight(1f))
                        StatTile(label = "Direct Ready", value = "1", color = AccentGreen, modifier = Modifier.weight(1f))
                        StatTile(label = "Degraded", value = "1", color = AccentAmber, modifier = Modifier.weight(1f))
                        StatTile(label = "Embeds", value = "10", color = AccentBlue, modifier = Modifier.weight(1f))
                        StatTile(label = "Dead/Offline", value = "8", color = AccentRed, modifier = Modifier.weight(1f))
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "• Note: HTTP 200 reachability indicates that an embed web page loaded, NOT that direct video streams are playable in Media3.\n• PenguPlay (MovieBox) is fully verified for direct Media3 playback with Hindi audio.\n• NetMirror (Way2Movies) is disabled by default due to upstream CORS 403 & connection resets.\n• Embeds are isolated to prevent player disruption.",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // PenguPlay Token Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .clickable { showTokenConfig = !showTokenConfig }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = AccentGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "PenguPlay Authentication Token",
                                fontSize = 12.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(
                            imageVector = if (showTokenConfig) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f)
                        )
                    }

                    AnimatedVisibility(visible = showTokenConfig) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            BasicTextField(
                                value = authTokenText,
                                onValueChange = {
                                    authTokenText = it
                                    manager.penguProvider.setAuthToken(it)
                                },
                                textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                                cursorBrush = SolidColor(AccentGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black)
                                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                decorationBox = { inner ->
                                    if (authTokenText.isBlank()) {
                                        Text(text = "Enter optional personal auth token...", color = Color.Gray, fontSize = 12.sp)
                                    }
                                    inner()
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Token is securely saved in local SharedPreferences and survives app restarts.",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(AccentGreen),
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search provider name, ID or domain...",
                                        fontSize = 14.sp,
                                        color = Color.White.copy(alpha = 0.4f)
                                    )
                                }
                                innerTextField()
                            }
                        )
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear",
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { searchQuery = "" }
                            )
                        }
                    }
                }
            }

            // Filter Tabs
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilmSnapsFilter.values().forEach { filter ->
                        val isSelected = filter == selectedFilter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) AccentGreen.copy(alpha = 0.2f)
                                    else Color.White.copy(alpha = 0.05f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) AccentGreen.copy(alpha = 0.6f) else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedFilter = filter }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = filter.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) AccentGreen else Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            // Providers List
            items(filteredProviders, key = { it.id }) { provider ->
                FilmSnapsProviderCard(
                    provider = provider,
                    isTesting = testingProviderId == provider.id,
                    onToggleEnabled = { enabled ->
                        manager.setProviderEnabled(provider.id, enabled)
                    },
                    onTestHealth = {
                        testingProviderId = provider.id
                        scope.launch {
                            manager.checkProviderHealth(provider.id)
                            testingProviderId = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun FilmSnapsProviderCard(
    provider: FilmSnapsProviderAuditInfo,
    isTesting: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTestHealth: () -> Unit
) {
    val statusColor = when (provider.status) {
        FilmSnapsAuditStatus.COMPATIBLE -> AccentGreen
        FilmSnapsAuditStatus.PARTIALLY_COMPATIBLE -> AccentAmber
        FilmSnapsAuditStatus.UNAVAILABLE -> AccentRed
        FilmSnapsAuditStatus.CONFIGURATION_ONLY_MISSING_IMPLEMENTATION -> Color.Gray
        FilmSnapsAuditStatus.REQUIRES_CREDENTIALS -> AccentBlue
        FilmSnapsAuditStatus.NOT_AUTHORIZED -> AccentRed
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DarkCardBg)
            .border(1.dp, BorderStroke, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = provider.name,
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${provider.displayName})",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }
                Text(
                    text = provider.baseUrl,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = provider.isEnabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AccentGreen,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.6f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.15f)
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Status badge row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(statusColor.copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = provider.status.title,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }

            if (provider.hindiAudioSupported) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(AccentAmber.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Hindi Audio \uD83C\uDDE8\uD83C\uDDF3",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentAmber
                    )
                }
            }

            if (provider.movieSupport && provider.tvSupport) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Movie + TV",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Latency / Ping indicator
            if (provider.lastCheckedMs > 0L) {
                Text(
                    text = if (provider.isHealthy) "Host: ${provider.healthLatencyMs}ms" else "Host Offline",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (provider.isHealthy) AccentGreen else AccentRed
                )
            }

            IconButton(
                onClick = onTestHealth,
                modifier = Modifier.size(24.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.5.dp,
                        color = AccentGreen
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = "Test Ping",
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Technical Notes & API details
        Text(
            text = "API: ${provider.apiAvailability} • Player: ${provider.playerCompatibility}",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.6f)
        )
        Text(
            text = provider.technicalNotes,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.4f),
            lineHeight = 14.sp
        )
    }
}

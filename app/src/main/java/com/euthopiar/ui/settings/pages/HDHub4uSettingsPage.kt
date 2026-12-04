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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.euthopiar.core.hdhub4u.HDHub4uProvider
import com.euthopiar.core.model.MediaItem
import com.euthopiar.core.provider.ProviderHealth
import com.euthopiar.core.provider.ProviderStatus
import com.euthopiar.ui.theme.AppFontFamily
import com.euthopiar.ui.theme.LocalAmoledMode
import kotlinx.coroutines.launch

private val AccentGreen = Color(0xFF00E676)
private val AccentAmber = Color(0xFFFFB300)
private val AccentRed = Color(0xFFFF5252)
private val DarkCardBg = Color(0xFF141418)
private val BorderStroke = Color.White.copy(alpha = 0.12f)

@Composable
fun HDHub4uSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current
    val provider = remember { HDHub4uProvider.getInstance(context) }

    var isEnabled by remember { mutableStateOf(provider.isEnabled) }
    var healthStatus by remember { mutableStateOf<ProviderHealth?>(null) }
    var isCheckingHealth by remember { mutableStateOf(false) }

    // Live search testing
    var searchQuery by rememberSaveable { mutableStateOf("Inception") }
    var searchResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isCheckingHealth = true
        healthStatus = provider.checkHealth()
        isCheckingHealth = false

        // Run initial test query
        if (searchQuery.isNotBlank()) {
            isSearching = true
            searchResults = provider.search(searchQuery)
            isSearching = false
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header with Back Button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 8.dp),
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

                    Column {
                        Text(
                            text = "HDHub4u Provider",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "Investigation, Search & Security Audit",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }

            // Overview Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCardBg)
                        .border(1.dp, BorderStroke, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Provider Status",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    color = Color.White
                                )
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "ID: hdhub4u • https://new17.hdhub4u.cl",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            )
                        }

                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                isEnabled = checked
                                provider.setEnabled(checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentAmber,
                                uncheckedThumbColor = Color.White.copy(alpha = 0.6f),
                                uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Health / Status Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (healthStatus?.status) {
                                            ProviderStatus.CATALOG_SEARCH_AVAILABLE -> AccentAmber
                                            ProviderStatus.PLAYBACK_SUPPORTED, ProviderStatus.ACTIVE -> AccentGreen
                                            ProviderStatus.PROVIDER_BLOCKED, ProviderStatus.PLAYBACK_UNAVAILABLE -> AccentRed
                                            else -> AccentRed
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when (healthStatus?.status) {
                                    ProviderStatus.CATALOG_SEARCH_AVAILABLE -> "Catalog Search Only · Playback Blocked"
                                    ProviderStatus.PLAYBACK_SUPPORTED -> "Playback Available"
                                    ProviderStatus.PROVIDER_BLOCKED -> "Provider Blocked"
                                    ProviderStatus.PLAYBACK_UNAVAILABLE -> "Playback Unavailable"
                                    ProviderStatus.PROVIDER_ERROR -> "Provider Error"
                                    ProviderStatus.AUTHORIZATION_REQUIRED -> "Authorization Required"
                                    ProviderStatus.ACTIVE -> "Active"
                                    ProviderStatus.DEGRADED -> "Degraded"
                                    null -> "Checking..."
                                    else -> "Offline"
                                },
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = when (healthStatus?.status) {
                                        ProviderStatus.CATALOG_SEARCH_AVAILABLE -> AccentAmber
                                        ProviderStatus.PLAYBACK_SUPPORTED, ProviderStatus.ACTIVE -> AccentGreen
                                        else -> AccentRed
                                    }
                                )
                            )
                        }

                        TextButton(
                            onClick = {
                                scope.launch {
                                    isCheckingHealth = true
                                    healthStatus = provider.checkHealth()
                                    isCheckingHealth = false
                                }
                            },
                            enabled = !isCheckingHealth
                        ) {
                            Text(
                                text = if (isCheckingHealth) "Pinging..." else "Ping Cluster",
                                style = TextStyle(fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                            )
                        }
                    }

                    if (healthStatus?.latencyMs != null && healthStatus!!.latencyMs > 0) {
                        Text(
                            text = "Pingora Search Latency: ${healthStatus!!.latencyMs} ms",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                        )
                    }
                }
            }

            // Security & Legal Audit Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1C1313))
                        .border(1.dp, AccentRed.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = AccentRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Security & Authorization Audit Findings",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = AccentRed
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "• Official API: WordPress REST API (/wp-json/wp/v2/posts) is disabled for guests (HTTP 403).\n" +
                                "• Direct HTML Search: Intercepted by Cloudflare/LiteSpeed 302 anti-bot challenge (/?t=1).\n" +
                                "• Search Cluster: Client-side search uses external Typesense cluster (search.pingora.fyi).\n" +
                                "• Playback Authorization: NO official streaming API or HLS manifests exist.\n" +
                                "• Outbound Download Gates: Stream links route through commercial ad-shorteners and obfuscated redirect gates (greenmotors.club, hubcdn.wiki, inventoryidea.com).\n" +
                                "• Policy Enforcement: In strict compliance with application security guidelines, direct playback is marked BLOCKED. Stream queries return 0 streams to prevent security risks.",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            lineHeight = 18.sp
                        )
                    )
                }
            }

            // Live Catalog Search Tester Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkCardBg)
                        .border(1.dp, BorderStroke, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Typesense Catalog Search Test",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    )
                    Text(
                        text = "Queries HDHub4u's index on search.pingora.fyi with Hindi & dual-audio detection",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = Color.White),
                            cursorBrush = SolidColor(Color.White),
                            singleLine = true,
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search movie or show...",
                                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f))
                                    )
                                }
                                innerTextField()
                            }
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = {
                                scope.launch {
                                    isSearching = true
                                    searchResults = provider.search(searchQuery)
                                    isSearching = false
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f))
                        ) {
                            Text(
                                text = if (isSearching) "Searching..." else "Search",
                                style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = Color.White)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Results: ${searchResults.size} items found",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                    )
                }
            }

            // Results List
            items(searchResults) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(width = 44.dp, height = 64.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = Color.White
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.rating != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(AccentGreen.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = item.rating!!,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = AccentGreen
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            Text(
                                text = "IMDb: ${item.id}",
                                style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.euthopiar.ui.settings.pages

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.euthopiar.core.addons.AddonInstallPreview
import com.euthopiar.core.addons.AddonInstallationManager
import com.euthopiar.core.addons.ManagedAddon
import com.euthopiar.ui.settings.components.OpenSettingsRow
import com.euthopiar.ui.settings.components.OpenSettingsSectionHeader
import com.euthopiar.ui.settings.components.OpenSettingsToggleRow
import com.euthopiar.ui.settings.components.SettingsScaffold
import com.euthopiar.ui.settings.components.SettingsTokens
import com.euthopiar.ui.theme.AppFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MovieHubRed = Color(0xFFE50914)
private val MovieHubRedBright = Color(0xFFFF1A24)
private val CardSurface = Color(0xFF111216)
private val CardBorder = Color.White.copy(alpha = 0.10f)

private enum class AddonManagerTab(val label: String) {
    MY_ADDONS("My Add-ons"),
    STORE("Store"),
    INSTALL("Install"),
    SETTINGS("Settings")
}

@Composable
fun AddonManagerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddonManagerViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val filteredStoreItems by viewModel.filteredStoreItems.collectAsState()
    val storeSearchQuery by viewModel.storeSearchQuery.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val selectedQuickFilter by viewModel.selectedQuickFilter.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val preview by viewModel.preview.collectAsState()
    val isPreviewLoading by viewModel.isPreviewLoading.collectAsState()
    val previewError by viewModel.previewError.collectAsState()
    val actionMessage by viewModel.actionMessage.collectAsState()
    val healthReports by viewModel.healthReports.collectAsState()
    val isCheckingHealth by viewModel.isCheckingHealth.collectAsState()
    val cacheCount by viewModel.cacheCount.collectAsState()

    var selectedTab by remember { mutableStateOf(AddonManagerTab.MY_ADDONS) }
    var detailAddon by remember { mutableStateOf<ManagedAddon?>(null) }
    var uninstallCandidate by remember { mutableStateOf<ManagedAddon?>(null) }
    var manifestInput by remember { mutableStateOf("") }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearActionMessage()
        }
    }

    SettingsScaffold(
        title = "Add-on Manager",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->
        // Compact segmented tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CardSurface)
                .border(0.5.dp, CardBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AddonManagerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) MovieHubRed else Color.Transparent)
                        .clickable {
                            selectedTab = tab
                            if (tab == AddonManagerTab.SETTINGS) viewModel.refreshCacheCount()
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) Color.White else SettingsTokens.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "addon_tab_content"
        ) { tab ->
            when (tab) {
                AddonManagerTab.MY_ADDONS -> {
                    MyAddonsSection(
                        addons = uiState.addons.sortedByDescending { it.priority },
                        healthReports = healthReports,
                        isCheckingHealth = isCheckingHealth,
                        onCheckAllHealth = { viewModel.checkAllHealth() },
                        onToggle = { addon, enabled -> viewModel.toggleAddon(addon.manifestUrl, enabled) },
                        onRefresh = { addon -> viewModel.refreshAddon(addon.manifestUrl) },
                        onDetails = { addon -> detailAddon = addon },
                        onPriorityDelta = { addon, delta -> viewModel.adjustPriority(addon, delta) },
                        onUninstall = { addon -> uninstallCandidate = addon }
                    )
                }

                AddonManagerTab.STORE -> {
                    AddonStoreSection(
                        storeItems = filteredStoreItems,
                        totalStoreCount = viewModel.storeItems.size,
                        installedAddons = uiState.addons,
                        searchQuery = storeSearchQuery,
                        onSearchQueryChange = { viewModel.setStoreSearchQuery(it) },
                        selectedQuickFilter = selectedQuickFilter,
                        onQuickFilterChange = { viewModel.setSelectedQuickFilter(it) },
                        selectedCategory = selectedCategory,
                        onCategoryChange = { viewModel.setSelectedCategory(it) },
                        onInstallStoreItem = { item ->
                            manifestInput = item.manifestUrl
                            selectedTab = AddonManagerTab.INSTALL
                            viewModel.previewManifestUrl(item.manifestUrl)
                        }
                    )
                }

                AddonManagerTab.INSTALL -> {
                    InstallAddonSection(
                        manifestInput = manifestInput,
                        onManifestInputChange = { manifestInput = it },
                        isLoading = isPreviewLoading,
                        error = previewError,
                        preview = preview,
                        onFetchPreview = { viewModel.previewManifestUrl(manifestInput) },
                        onConfirmInstall = { p -> viewModel.confirmInstall(p) },
                        onCancelPreview = { viewModel.clearPreview() }
                    )
                }

                AddonManagerTab.SETTINGS -> {
                    AddonSettingsSection(
                        settings = settings,
                        cacheCount = cacheCount,
                        hazeState = hazeState,
                        onToggleResource = { res, enabled -> viewModel.setGlobalResourceEnabled(res, enabled) },
                        onTimeoutSelected = { ms -> viewModel.setConnectionTimeoutMs(ms) },
                        onToggleAutoRefresh = { enabled -> viewModel.setAutoStreamRefresh(enabled) },
                        onToggleHindiSubtitles = { enabled -> viewModel.setPreferHindiSubtitles(enabled) },
                        onClearCache = { viewModel.clearAddonCache() }
                    )
                }
            }
        }
    }

    // Addon Details Dialog
    detailAddon?.let { currentAddon ->
        val latest = uiState.addons.firstOrNull { it.manifestUrl == currentAddon.manifestUrl } ?: currentAddon
        AddonDetailsDialog(
            addon = latest,
            onDismiss = { detailAddon = null },
            onToggleResource = { resource -> viewModel.toggleAddonResource(latest, resource) }
        )
    }

    // Uninstall Confirmation Dialog
    uninstallCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { uninstallCandidate = null },
            containerColor = Color(0xFF141519),
            title = {
                Text(
                    text = "Uninstall ${target.displayTitle}?",
                    style = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.SemiBold, color = Color.White)
                )
            },
            text = {
                Text(
                    text = "Removing this addon disables its catalogs, metadata, streams, and subtitles.",
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = SettingsTokens.TextWhite72)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.uninstallAddon(target.manifestUrl)
                        uninstallCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MovieHubRed)
                ) {
                    Text("Uninstall", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { uninstallCandidate = null }) {
                    Text("Cancel", color = SettingsTokens.TextWhite72)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyAddonsSection(
    addons: List<ManagedAddon>,
    healthReports: Map<String, com.euthopiar.core.addons.AddonHealthReport>,
    isCheckingHealth: Boolean,
    onCheckAllHealth: () -> Unit,
    onToggle: (ManagedAddon, Boolean) -> Unit,
    onRefresh: (ManagedAddon) -> Unit,
    onDetails: (ManagedAddon) -> Unit,
    onPriorityDelta: (ManagedAddon, Int) -> Unit,
    onUninstall: (ManagedAddon) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "MY ADD-ONS (${addons.size})",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = SettingsTokens.TextWhite54
                )
            )
            OutlinedButton(
                onClick = onCheckAllHealth,
                enabled = !isCheckingHealth,
                shape = RoundedCornerShape(8.dp)
            ) {
                if (isCheckingHealth) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = MovieHubRedBright)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Check Health", fontSize = 12.sp, color = Color.White)
            }
        }

        if (addons.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(0.5.dp, CardBorder, RoundedCornerShape(14.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No addons installed yet. Visit Store or Install to add a manifest URL.",
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = SettingsTokens.TextWhite54)
                )
            }
            return@Column
        }

        addons.forEach { addon ->
            val verified = addon.isVerified || AddonInstallationManager.isVerifiedManifestUrl(addon.manifestUrl)
            val report = healthReports[addon.manifestUrl]
            val lastOk = addon.lastSuccessfulConnectionMs?.let { formatTimestamp(it) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(
                        width = 0.75.dp,
                        color = if (addon.errorMessage != null) MovieHubRed.copy(alpha = 0.45f) else CardBorder,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = addon.displayTitle,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            AddonTrustBadge(isVerified = verified)
                        }
                        Text(
                            text = "v${addon.manifest?.version ?: "1.0.0"} \u00B7 Priority ${addon.priority}",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.5.sp, color = SettingsTokens.TextWhite54)
                        )
                    }
                    Switch(
                        checked = addon.enabled,
                        onCheckedChange = { onToggle(addon, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MovieHubRed
                        )
                    )
                }

                addon.manifest?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        text = desc,
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = SettingsTokens.TextWhite72),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val resourceNames = addon.manifest?.resources?.map { it.name }?.distinct().orEmpty()
                if (resourceNames.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        resourceNames.forEach { res ->
                            AddonFeaturePill(text = res.replaceFirstChar { it.uppercase() })
                        }
                    }
                }

                if (lastOk != null || report != null) {
                    val statusText = buildString {
                        if (report != null) {
                            append(if (report.isOnline) "Online (${report.latencyMs} ms)" else "Unavailable")
                        }
                        if (lastOk != null) {
                            if (isNotEmpty()) append(" \u00B7 ")
                            append("Last connected: $lastOk")
                        }
                    }
                    Text(
                        text = statusText,
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = SettingsTokens.TextWhite54)
                    )
                }

                if (!addon.errorMessage.isNullOrBlank()) {
                    Text(
                        text = "Error: ${addon.errorMessage}",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.5.sp, color = MovieHubRedBright)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { onPriorityDelta(addon, 10) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.ArrowUpward, contentDescription = "Increase priority", tint = SettingsTokens.TextWhite72, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { onPriorityDelta(addon, -10) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.ArrowDownward, contentDescription = "Decrease priority", tint = SettingsTokens.TextWhite72, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { onRefresh(addon) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh manifest", tint = SettingsTokens.TextWhite72, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { onDetails(addon) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.Info, contentDescription = "Addon details", tint = SettingsTokens.TextWhite72, modifier = Modifier.size(17.dp))
                        }
                    }
                    TextButton(onClick = { onUninstall(addon) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MovieHubRedBright, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Uninstall", fontSize = 12.sp, color = MovieHubRedBright)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonStoreSection(
    storeItems: List<com.euthopiar.core.addons.VerifiedAddonStoreItem>,
    totalStoreCount: Int,
    installedAddons: List<ManagedAddon>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedQuickFilter: StoreQuickFilter,
    onQuickFilterChange: (StoreQuickFilter) -> Unit,
    selectedCategory: com.euthopiar.core.addons.AddonStoreCategory?,
    onCategoryChange: (com.euthopiar.core.addons.AddonStoreCategory?) -> Unit,
    onInstallStoreItem: (com.euthopiar.core.addons.VerifiedAddonStoreItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "ADD-ON STORE ($totalStoreCount VERIFIED ADD-ONS)",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = SettingsTokens.TextWhite54
            )
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search add-ons, developers, or features...", color = SettingsTokens.TextWhite54, fontSize = 13.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = MovieHubRed,
                unfocusedBorderColor = CardBorder,
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface
            ),
            shape = RoundedCornerShape(12.dp)
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StoreQuickFilter.entries.forEach { filter ->
                val selected = selectedQuickFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onQuickFilterChange(filter) },
                    label = { Text(filter.label, fontSize = 11.5.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MovieHubRed.copy(alpha = 0.24f),
                        selectedLabelColor = Color.White,
                        containerColor = CardSurface,
                        labelColor = SettingsTokens.TextWhite72
                    )
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onCategoryChange(null) },
                label = { Text("All Categories", fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color.White.copy(alpha = 0.14f),
                    selectedLabelColor = Color.White,
                    containerColor = CardSurface,
                    labelColor = SettingsTokens.TextWhite54
                )
            )
            com.euthopiar.core.addons.AddonStoreCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { onCategoryChange(if (selected) null else category) },
                    label = { Text(category.displayName, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color.White.copy(alpha = 0.14f),
                        selectedLabelColor = Color.White,
                        containerColor = CardSurface,
                        labelColor = SettingsTokens.TextWhite54
                    )
                )
            }
        }

        if (storeItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(0.75.dp, CardBorder, RoundedCornerShape(14.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("No matching add-ons", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Try clearing your search or selecting another category.", color = SettingsTokens.TextWhite54, fontSize = 12.sp)
            }
        }

        storeItems.forEach { item ->
            val isInstalled = installedAddons.any {
                it.manifest?.id == item.id ||
                    it.manifestUrl.equals(item.manifestUrl, ignoreCase = true)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CardSurface)
                    .border(0.75.dp, if (item.isFeatured) MovieHubRed.copy(alpha = 0.45f) else CardBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MovieHubRed.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Extension, contentDescription = null, tint = MovieHubRedBright, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.name, style = TextStyle(fontFamily = AppFontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
                                AddonTrustBadge(isVerified = item.isVerified)
                            }
                            Text(
                                "v${item.version} · ${item.developer} · ${item.category.displayName}",
                                style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.5.sp, color = SettingsTokens.TextWhite54)
                            )
                        }
                    }
                    if (isInstalled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(14.dp))
                            Text("Installed", fontSize = 12.sp, color = Color.White)
                        }
                    } else {
                        Button(
                            onClick = { onInstallStoreItem(item) },
                            colors = ButtonDefaults.buttonColors(containerColor = MovieHubRed),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Install", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
                Text(item.description, style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = SettingsTokens.TextWhite72))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.supportedFeatures.forEach { feat -> AddonFeaturePill(text = feat) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstallAddonSection(
    manifestInput: String,
    onManifestInputChange: (String) -> Unit,
    isLoading: Boolean,
    error: String?,
    preview: AddonInstallPreview?,
    onFetchPreview: () -> Unit,
    onConfirmInstall: (AddonInstallPreview) -> Unit,
    onCancelPreview: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "INSTALL ADD-ON BY MANIFEST URL",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = SettingsTokens.TextWhite54
            )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CardSurface)
                .border(0.75.dp, CardBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Paste an HTTPS or stremio:// manifest.json URL. Movie Hub validates the manifest before installation.",
                style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = SettingsTokens.TextWhite72)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF090A0D))
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                if (manifestInput.isEmpty()) {
                    Text(
                        text = "https://example.com/manifest.json",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = SettingsTokens.TextWhite42)
                    )
                }
                BasicTextField(
                    value = manifestInput,
                    onValueChange = onManifestInputChange,
                    textStyle = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = Color.White),
                    cursorBrush = SolidColor(MovieHubRedBright),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = onFetchPreview,
                enabled = !isLoading && manifestInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MovieHubRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Validating Manifest...", color = Color.White)
                } else {
                    Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fetch & Preview Manifest", color = Color.White)
                }
            }

            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = MovieHubRedBright)
                )
            }
        }

        if (preview != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF15161C))
                    .border(1.dp, MovieHubRed.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = preview.manifest.name,
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    )
                    AddonTrustBadge(isVerified = preview.isVerified)
                }
                Text(
                    text = "ID: ${preview.manifest.id} \u00B7 Version ${preview.manifest.version}",
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.5.sp, color = SettingsTokens.TextWhite54)
                )
                if (preview.manifest.description.isNotBlank()) {
                    Text(
                        text = preview.manifest.description,
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.5.sp, color = SettingsTokens.TextWhite72)
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    preview.manifest.resources.map { it.name }.distinct().forEach { res ->
                        AddonFeaturePill(text = "Resource: $res")
                    }
                    preview.manifest.types.forEach { t ->
                        AddonFeaturePill(text = "Type: $t")
                    }
                }
                preview.warnings.forEach { warn ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                        Text(warn, style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.5.sp, color = Color(0xFFFDE68A)))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCancelPreview, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                        Text("Cancel", color = SettingsTokens.TextWhite72)
                    }
                    Button(
                        onClick = { onConfirmInstall(preview) },
                        enabled = !preview.alreadyInstalled,
                        colors = ButtonDefaults.buttonColors(containerColor = MovieHubRed),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(if (preview.alreadyInstalled) "Already Installed" else "Confirm & Install", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonSettingsSection(
    settings: com.euthopiar.core.addons.AddonEcosystemSettings,
    cacheCount: Int,
    hazeState: dev.chrisbanes.haze.HazeState,
    onToggleResource: (String, Boolean) -> Unit,
    onTimeoutSelected: (Long) -> Unit,
    onToggleAutoRefresh: (Boolean) -> Unit,
    onToggleHindiSubtitles: (Boolean) -> Unit,
    onClearCache: () -> Unit
) {
    Column {
        OpenSettingsSectionHeader(title = "Supported Resource Types")
        listOf(
            "catalog" to "Catalogs (Home & discovery rails)",
            "meta" to "Metadata (Details, seasons & episodes)",
            "stream" to "Streams (Playable movie & episode sources)",
            "subtitles" to "Subtitles (Hindi, English & multi-language)"
        ).forEach { (key, desc) ->
            OpenSettingsToggleRow(
                title = key.replaceFirstChar { it.uppercase() },
                subtitle = desc,
                checked = settings.isGlobalResourceEnabled(key),
                onCheckedChange = { onToggleResource(key, it) },
                hazeState = hazeState
            )
        }

        OpenSettingsSectionHeader(title = "Network & Playback")
        OpenSettingsToggleRow(
            title = "Automatic Stream Refresh",
            subtitle = "Automatically refresh expired or stale addon stream responses",
            checked = settings.autoStreamRefresh,
            onCheckedChange = onToggleAutoRefresh,
            hazeState = hazeState
        )
        OpenSettingsToggleRow(
            title = "Prioritize Hindi Subtitles",
            subtitle = "Rank Hindi subtitles ahead of English when discovering addon subtitles",
            checked = settings.preferHindiSubtitles,
            onCheckedChange = onToggleHindiSubtitles,
            hazeState = hazeState
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Connection Timeout (${settings.connectionTimeoutMs / 1000}s)",
            style = TextStyle(fontFamily = AppFontFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(4_000L, 8_000L, 12_000L, 16_000L).forEach { ms ->
                val selected = settings.connectionTimeoutMs == ms
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MovieHubRed else CardSurface)
                        .border(0.75.dp, if (selected) MovieHubRedBright else CardBorder, RoundedCornerShape(8.dp))
                        .clickable { onTimeoutSelected(ms) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("${ms / 1000}s", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }

        OpenSettingsSectionHeader(title = "Storage")
        OpenSettingsRow(
            title = "Clear Add-on Cache",
            subtitle = "$cacheCount cached catalog, metadata & subtitle entries",
            onClick = onClearCache
        )
    }
}

@Composable
private fun AddonDetailsDialog(
    addon: ManagedAddon,
    onDismiss: () -> Unit,
    onToggleResource: (String) -> Unit
) {
    val resources = addon.manifest?.resources?.map { it.name.lowercase() }?.distinct().orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141519),
        title = {
            Text(addon.displayTitle, style = TextStyle(fontFamily = AppFontFamily, fontWeight = FontWeight.SemiBold, color = Color.White))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ID: ${addon.manifest?.id ?: "Unknown"}", fontSize = 12.sp, color = SettingsTokens.TextWhite72)
                Text("Version: ${addon.manifest?.version ?: "Unknown"}", fontSize = 12.sp, color = SettingsTokens.TextWhite72)
                Text("URL: ${addon.manifestUrl}", fontSize = 11.sp, color = SettingsTokens.TextWhite54, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (resources.isNotEmpty()) {
                    Text("Per-Addon Resources:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    resources.forEach { res ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(res.replaceFirstChar { it.uppercase() }, fontSize = 12.5.sp, color = Color.White)
                            Switch(
                                checked = addon.isResourceEnabled(res),
                                onCheckedChange = { onToggleResource(res) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MovieHubRed)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MovieHubRedBright)
            }
        }
    )
}

@Composable
private fun AddonTrustBadge(isVerified: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (isVerified) Color(0xFF16A34A).copy(alpha = 0.18f) else Color(0xFFF59E0B).copy(alpha = 0.18f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = if (isVerified) Icons.Outlined.Verified else Icons.Outlined.Shield,
            contentDescription = null,
            tint = if (isVerified) Color(0xFF4ADE80) else Color(0xFFFBBF24),
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = if (isVerified) "Verified" else "Third-Party",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (isVerified) Color(0xFF86EFAC) else Color(0xFFFDE68A)
            )
        )
    }
}

@Composable
private fun AddonFeaturePill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(fontFamily = AppFontFamily, fontSize = 10.5.sp, color = SettingsTokens.TextWhite72)
        )
    }
}

private fun formatTimestamp(ms: Long): String {
    return runCatching {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(ms))
    }.getOrDefault("Recently")
}

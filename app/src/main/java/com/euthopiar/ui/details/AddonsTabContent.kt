package com.euthopiar.ui.details

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euthopiar.core.addons.AddonRepository
import com.euthopiar.core.addons.ManagedAddon
import com.euthopiar.core.addons.addonTransportBaseUrl
import com.euthopiar.core.js.JsPluginStorage
import com.euthopiar.core.provider.StreamingSourceManager
import com.euthopiar.ui.components.AppAsyncImage
import com.euthopiar.ui.theme.*
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * DooFlix-style Addons Tab Content.
 * Features:
 * - Display configured Stremio-compatible addons with logo, version, resources, and status.
 * - Add new addon via manifest URL (e.g. https://.../manifest.json) with auto-fetching & parsing.
 * - Enable/disable individual addons with immediate persistence.
 * - Configure and remove addons.
 * - Display authorized custom API and native providers alongside Stremio addons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddonsTabContent(
    onAddonStateChanged: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val isAmoled = LocalAmoledMode.current

    val addonRepository = remember { AddonRepository.getInstance(context) }
    val addonsUiState by addonRepository.uiState.collectAsState()

    val jsStorage = remember { JsPluginStorage.getInstanceOrNull() }
    val installedScrapers by (jsStorage?.scrapersFlow ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())).collectAsState()

    var manifestUrlInput by remember { mutableStateOf("") }
    var isInstalling by remember { mutableStateOf(false) }
    var installError by remember { mutableStateOf<String?>(null) }
    var installSuccess by remember { mutableStateOf<String?>(null) }

    var addonToDelete by remember { mutableStateOf<ManagedAddon?>(null) }

    val surfaceColor = if (isAmoled) Color(0xFF0C0C0E) else Color(0xFF141418)
    val cardBorderColor = Color.White.copy(alpha = 0.08f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Add Addon Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp)),
            color = surfaceColor,
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddCircleOutline,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Add Stremio Addon",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )
                }

                Text(
                    text = "Enter or paste the manifest URL of any Stremio-compatible streaming addon (e.g., https://.../manifest.json).",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 16.sp
                    )
                )

                // Input + Paste + Install Action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manifestUrlInput,
                        onValueChange = {
                            manifestUrlInput = it
                            installError = null
                            installSuccess = null
                        },
                        placeholder = {
                            Text(
                                "https://.../manifest.json",
                                style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = TextTertiary)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                            }
                        ),
                        trailingIcon = {
                            if (manifestUrlInput.isNotBlank()) {
                                IconButton(
                                    onClick = { manifestUrlInput = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val clipText = clipboardManager.getText()?.text
                                        if (!clipText.isNullOrBlank()) {
                                            manifestUrlInput = clipText.trim()
                                        }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = "Paste",
                                        tint = Accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )

                    Button(
                        onClick = {
                            val url = manifestUrlInput.trim()
                            if (url.isBlank()) return@Button
                            focusManager.clearFocus()
                            isInstalling = true
                            installError = null
                            installSuccess = null
                            scope.launch {
                                val result = addonRepository.installAddon(url)
                                isInstalling = false
                                if (result.isSuccess) {
                                    val addon = result.getOrNull()
                                    installSuccess = "Successfully installed ${addon?.displayTitle ?: "Addon"}!"
                                    manifestUrlInput = ""
                                    onAddonStateChanged()
                                } else {
                                    installError = result.exceptionOrNull()?.message ?: "Failed to parse manifest."
                                }
                            }
                        },
                        enabled = !isInstalling && manifestUrlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (isInstalling) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                "Install",
                                style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Status Message Feedback
                AnimatedVisibility(visible = installSuccess != null) {
                    Text(
                        text = installSuccess.orEmpty(),
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = Success, fontWeight = FontWeight.Medium)
                    )
                }
                AnimatedVisibility(visible = installError != null) {
                    Text(
                        text = installError.orEmpty(),
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 12.sp, color = Error, fontWeight = FontWeight.Medium)
                    )
                }
            }
        }

        // 2. Configured Stremio Addons Section
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Configured Stremio Addons (${addonsUiState.addons.size})",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )

                Text(
                    text = "${addonsUiState.addons.count { it.enabled }} Active",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = Success,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            if (addonsUiState.addons.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                    color = surfaceColor,
                    border = BorderStroke(1.dp, cardBorderColor)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No Stremio addons installed yet.",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = TextTertiary)
                        )
                    }
                }
            } else {
                addonsUiState.addons.forEach { addon ->
                    StremioAddonCard(
                        addon = addon,
                        onToggle = { enabled ->
                            scope.launch {
                                addonRepository.toggleAddon(addon.manifestUrl, enabled)
                                onAddonStateChanged()
                            }
                        },
                        onConfigure = {
                            val base = addonTransportBaseUrl(addon.manifestUrl)
                            val configUrl = if (addon.manifestUrl.contains("/configure")) {
                                addon.manifestUrl
                            } else {
                                "$base/configure"
                            }
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(configUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {}
                        },
                        onDelete = {
                            addonToDelete = addon
                        }
                    )
                }
            }
        }

        // 3. Authorized Custom API & Scraper Providers Section
        if (installedScrapers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Authorized Custom API Providers (${installedScrapers.size})",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )

                installedScrapers.forEach { scraper ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)),
                        color = surfaceColor,
                        border = BorderStroke(1.dp, cardBorderColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = scraper.name,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                )
                                Text(
                                    text = scraper.description.ifBlank { "Custom scraper provider" },
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = scraper.enabled,
                                onCheckedChange = { isChecked ->
                                    scope.launch {
                                        jsStorage?.toggleScraper(scraper.id, isChecked)
                                        onAddonStateChanged()
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = Accent,
                                    uncheckedThumbColor = TextTertiary,
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation Alert for Addon Removal
    addonToDelete?.let { addon ->
        AlertDialog(
            onDismissRequest = { addonToDelete = null },
            title = {
                Text(
                    text = "Remove Addon?",
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to remove ${addon.displayTitle}? This will remove its streaming servers from Movie Hub.",
                    style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = TextSecondary)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = addonToDelete
                        addonToDelete = null
                        if (target != null) {
                            scope.launch {
                                addonRepository.removeAddon(target.manifestUrl)
                                onAddonStateChanged()
                            }
                        }
                    }
                ) {
                    Text("Remove", style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = Error, fontWeight = FontWeight.Bold))
                }
            },
            dismissButton = {
                TextButton(onClick = { addonToDelete = null }) {
                    Text("Cancel", style = TextStyle(fontFamily = AppFontFamily, fontSize = 13.sp, color = TextSecondary))
                }
            },
            containerColor = if (isAmoled) Color(0xFF101012) else Color(0xFF1A1A20),
            shape = RoundedCornerShape(16.dp)
        )
    }
}

/**
 * Individual Stremio Addon Card in the Addons Tab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StremioAddonCard(
    addon: ManagedAddon,
    onToggle: (Boolean) -> Unit,
    onConfigure: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val surfaceColor = if (isAmoled) Color(0xFF0C0C0E) else Color(0xFF141418)
    val borderColor = Color.White.copy(alpha = 0.08f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp)),
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Logo, Name, Version, Toggle Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Addon Icon / Logo
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val logoUrl = addon.manifest?.logoUrl
                        if (!logoUrl.isNullOrBlank()) {
                            AppAsyncImage(
                                model = logoUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = Accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = addon.displayTitle,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            addon.manifest?.version?.let { ver ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.White.copy(alpha = 0.1f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "v$ver",
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 9.sp,
                                            color = TextSecondary
                                        )
                                    )
                                }
                            }
                        }

                        val desc = addon.manifest?.description?.ifBlank { "Stremio streaming addon" } ?: "Stremio streaming addon"
                        Text(
                            text = desc,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Switch
                Switch(
                    checked = addon.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = Accent,
                        uncheckedThumbColor = TextTertiary,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                    )
                )
            }

            // Supported Resources Tags (Streams, Movies, Series, Subtitles)
            val resources = remember(addon.manifest) {
                val res = addon.manifest?.resources?.map { it.name.replaceFirstChar { c -> c.uppercase() } } ?: emptyList()
                val types = addon.manifest?.types?.map { it.replaceFirstChar { c -> c.uppercase() } } ?: emptyList()
                (res + types).distinct()
            }

            if (resources.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    resources.forEach { r ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = r,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 10.sp,
                                    color = TextTertiary
                                )
                            )
                        }
                    }
                }
            }

            // Bottom Actions: Configure & Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isConfigurable = addon.manifest?.behaviorHints?.configurable == true ||
                        addon.manifestUrl.contains("/configure") ||
                        addon.manifestUrl.contains("strem.fun") ||
                        addon.manifestUrl.contains("elfhosted")

                if (isConfigurable) {
                    TextButton(
                        onClick = onConfigure,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Configure",
                            tint = Accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Configure",
                            style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Accent)
                        )
                    }
                }

                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Remove",
                        tint = Error.copy(alpha = 0.8f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Remove",
                        style = TextStyle(fontFamily = AppFontFamily, fontSize = 11.sp, color = Error.copy(alpha = 0.8f))
                    )
                }
            }
        }
    }
}

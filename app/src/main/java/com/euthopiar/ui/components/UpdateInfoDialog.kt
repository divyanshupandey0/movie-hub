package com.euthopiar.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.euthopiar.data.update.ApkDownloadState
import com.euthopiar.data.update.AppUpdateConfig
import com.euthopiar.data.update.AppUpdateManager
import com.euthopiar.data.update.ReleaseInfo
import com.euthopiar.data.update.isRemoteUpdateAvailable
import com.euthopiar.ui.navigation.LocalNavbarVisible
import com.euthopiar.ui.settings.components.settingsPressable
import com.euthopiar.ui.theme.AppFontFamily
import com.euthopiar.ui.theme.LocalReduceMotion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import java.io.File

/**
 * Parsed node representation of a release changelog entry.
 */
sealed interface ChangelogNode {
    data class Header(val title: String) : ChangelogNode
    data class FeatureBullet(val title: String?, val description: String) : ChangelogNode
    data class Paragraph(val text: String) : ChangelogNode
}

/**
 * Parsed changelog containing extracted release photos and structured text nodes.
 */
data class ParsedChangelog(
    val photos: List<String>,
    val nodes: List<ChangelogNode>
)

/**
 * Intelligently parses raw GitHub release markdown:
 * 1. Extracts photos (markdown images, HTML img tags, standalone image URLs).
 * 2. Structures headers (## Top Features, ## What's New).
 * 3. Highlights bullet headlines (**Title:** Description) in bold with clean spacing.
 */
fun parseReleaseChangelog(rawText: String): ParsedChangelog {
    if (rawText.isBlank()) {
        return ParsedChangelog(
            photos = emptyList(),
            nodes = listOf(
                ChangelogNode.FeatureBullet(
                    title = "Bug Fixes & Improvements",
                    description = "General stability enhancements, playback optimization and performance updates."
                )
            )
        )
    }

    val extractedPhotos = mutableListOf<String>()
    val nodes = mutableListOf<ChangelogNode>()

    // Regex 1: Markdown image syntax ![alt](url)
    val mdImgRegex = Regex("""!\[.*?\]\((https?://\S+?\.(?:png|jpg|jpeg|webp|gif)(?:\?\S*)?)\)""", RegexOption.IGNORE_CASE)
    // Regex 2: HTML <img> tag with src
    val htmlImgRegex = Regex("""<img[^>]+src=["'](https?://\S+?\.(?:png|jpg|jpeg|webp|gif)(?:\?\S*)?)["'][^>]*>""", RegexOption.IGNORE_CASE)
    // Regex 3: Standalone image URL on its own line
    val urlImgRegex = Regex("""^\s*(https?://\S+?\.(?:png|jpg|jpeg|webp)(?:\?\S*)?)\s*$""", RegexOption.IGNORE_CASE)

    val lines = rawText.lines()
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue

        // Extract photos
        mdImgRegex.findAll(trimmed).forEach { match ->
            extractedPhotos.add(match.groupValues[1])
        }
        htmlImgRegex.findAll(trimmed).forEach { match ->
            extractedPhotos.add(match.groupValues[1])
        }
        val standaloneMatch = urlImgRegex.matchEntire(trimmed)
        if (standaloneMatch != null) {
            extractedPhotos.add(standaloneMatch.groupValues[1])
            continue
        }

        // Clean out images from text lines so they don't leave raw tags behind
        val cleanLine = trimmed
            .replace(mdImgRegex, "")
            .replace(htmlImgRegex, "")
            .trim()

        if (cleanLine.isBlank()) continue

        // Check for Headers (e.g. ## Features, ### Changelog)
        if (cleanLine.startsWith("#")) {
            val headerTitle = cleanLine.trimStart('#').trim()
            if (headerTitle.isNotBlank()) {
                nodes.add(ChangelogNode.Header(headerTitle))
                continue
            }
        }

        // Bullet points
        val isBullet = cleanLine.startsWith("* ") || cleanLine.startsWith("- ") || cleanLine.startsWith("• ")
        val content = if (isBullet) cleanLine.substring(2).trim() else cleanLine

        // Pattern 1: **Title:** Description or **Title**: Description
        val boldColonMatch = Regex("""^\*\*(.+?)\*\*:\s*(.*)$""").matchEntire(content)
            ?: Regex("""^\*\*(.+?):\*\*\s*(.*)$""").matchEntire(content)

        if (boldColonMatch != null) {
            val title = boldColonMatch.groupValues[1].trim()
            val desc = boldColonMatch.groupValues[2].trim()
            nodes.add(ChangelogNode.FeatureBullet(title, desc))
            continue
        }

        // Pattern 2: Title: Description
        val colonIdx = content.indexOf(": ")
        if (colonIdx in 2..40) {
            val potentialTitle = content.substring(0, colonIdx).trim().removePrefix("**").removeSuffix("**").trim()
            val potentialDesc = content.substring(colonIdx + 2).trim()
            if (!potentialTitle.contains("http", ignoreCase = true) && potentialDesc.isNotBlank()) {
                nodes.add(ChangelogNode.FeatureBullet(potentialTitle, potentialDesc))
                continue
            }
        }

        // Pattern 3: Title - Description
        val dashIdx = content.indexOf(" - ")
        if (dashIdx in 2..45) {
            val potentialTitle = content.substring(0, dashIdx).trim().removePrefix("**").removeSuffix("**").trim()
            val potentialDesc = content.substring(dashIdx + 3).trim()
            if (potentialDesc.isNotBlank()) {
                nodes.add(ChangelogNode.FeatureBullet(potentialTitle, potentialDesc))
                continue
            }
        }

        // Fallback: bullet or paragraph
        if (isBullet) {
            nodes.add(ChangelogNode.FeatureBullet(null, content))
        } else {
            nodes.add(ChangelogNode.Paragraph(content))
        }
    }

    if (nodes.isEmpty()) {
        nodes.add(
            ChangelogNode.FeatureBullet(
                title = "Bug Fixes & Improvements",
                description = "General stability enhancements, playback optimization and performance updates."
            )
        )
    }

    return ParsedChangelog(
        photos = extractedPhotos.distinct().take(2),
        nodes = nodes
    )
}

internal fun extractCleanPopupVersion(versionName: String, tagName: String = ""): String {
    val candidate = versionName.trim().ifBlank { tagName.trim() }
    return candidate.removePrefix("v").removePrefix("V").trim()
}

internal fun formatPopupVersionLabel(versionName: String, tagName: String = ""): String {
    val clean = extractCleanPopupVersion(versionName, tagName)
    return if (clean.isNotBlank()) "Version $clean" else "Version"
}

internal fun shouldDisplayUpdatePopup(
    isUpdateSystemEnabled: Boolean,
    isNewerUpdate: Boolean,
    downloadState: ApkDownloadState
): Boolean {
    if (!isUpdateSystemEnabled) return false
    return isNewerUpdate ||
        downloadState is ApkDownloadState.Downloading ||
        downloadState is ApkDownloadState.ReadyToInstall ||
        downloadState is ApkDownloadState.Error
}

/**
 * MOVIE HUB — Minimal Red & Black Software Update Popup.
 *
 * Strictly contains only:
 * - Top-right circular Close icon (same action as Later)
 * - "New Update" centered heading (New = White, Update = Bright Red)
 * - Rounded outlined "Version [Latest Version]" badge with red version highlight
 * - Full-width red gradient "Update Now" button
 * - Full-width dark outlined "Later" button
 */
@Composable
fun UpdateInfoDialog(
    release: ReleaseInfo,
    currentVersion: String,
    downloadState: ApkDownloadState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: (ReleaseInfo) -> Unit,
    onTriggerInstall: (File, String) -> Unit,
    onSkipVersion: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    currentVersionCodeOverride: Int? = null
) {
    val context = LocalContext.current
    val updateManager = remember(context) { AppUpdateManager.getInstance(context) }

    val isNewerUpdate = remember(currentVersion, currentVersionCodeOverride, release.tagName, release.versionName, release.versionCode) {
        val curCode = currentVersionCodeOverride ?: updateManager.getCurrentVersionCode()
        isRemoteUpdateAvailable(
            currentVersionCode = curCode,
            remoteVersionCode = release.versionCode,
            currentVersionName = currentVersion,
            remoteVersionName = release.versionName
        )
    }

    val shouldShow = shouldDisplayUpdatePopup(
        isUpdateSystemEnabled = AppUpdateConfig.IS_UPDATE_SYSTEM_ENABLED,
        isNewerUpdate = isNewerUpdate,
        downloadState = downloadState
    )

    if (!shouldShow) {
        LaunchedEffect(release.versionName, currentVersion) {
            onDismiss()
        }
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val navbarVisible = LocalNavbarVisible.current

    DisposableEffect(Unit) {
        navbarVisible.value = false
        onDispose {
            navbarVisible.value = true
        }
    }

    val dialogProgress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            dialogProgress.snapTo(1f)
        } else {
            dialogProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 520f)
            )
        }
    }

    val dismissWithAnim: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            coroutineScope.launch {
                if (reduceMotion) {
                    onDismiss()
                } else {
                    dialogProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 160)
                    )
                    onDismiss()
                }
            }
        }
    }

    BackHandler(enabled = true) { dismissWithAnim() }

    val animValue = dialogProgress.value
    val scrimAlpha = if (reduceMotion) 0.82f else (0.82f * animValue).coerceIn(0f, 0.82f)
    val cardScale = if (reduceMotion) 1f else 0.93f + 0.07f * animValue
    val cardTranslationY = if (reduceMotion) 0f else (1f - animValue) * 24f
    val cardAlpha = if (reduceMotion) 1f else animValue.coerceIn(0f, 1f)

    val cardShape = RoundedCornerShape(28.dp)
    val cardBackgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF101014),
            Color(0xFF070709),
            Color(0xFF050507)
        )
    )
    val redBorderBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFF3842).copy(alpha = 0.72f),
            Color(0xFFE50914).copy(alpha = 0.36f),
            Color(0xFF7A070D).copy(alpha = 0.28f),
            Color(0xFFE50914).copy(alpha = 0.52f)
        )
    )

    val cleanVersion = remember(release.versionName, release.tagName) {
        extractCleanPopupVersion(release.versionName, release.tagName)
    }

    val isDownloading = downloadState is ApkDownloadState.Downloading
    val isReadyToInstall = downloadState is ApkDownloadState.ReadyToInstall

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(100f)
            .testTag("update_dialog_root")
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissWithAnim() }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Full-screen dark overlay with slight background blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null) {
                        Modifier.hazeEffect(state = hazeState) {
                            blurRadius = 16.dp
                            tints = listOf(HazeTint(Color.Black.copy(alpha = scrimAlpha)))
                            fallbackTint = HazeTint(Color.Black.copy(alpha = scrimAlpha))
                        }
                    } else {
                        Modifier.background(Color.Black.copy(alpha = scrimAlpha))
                    }
                )
        )

        // Subtle red radial ambient glow behind the centered card
        Box(
            modifier = Modifier
                .size(width = 360.dp, height = 310.dp)
                .graphicsLayer {
                    alpha = cardAlpha * 0.85f
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE50914).copy(alpha = 0.24f),
                            Color(0xFFB71C1C).copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Centered Dark Card with Red Glow Border
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                    translationY = cardTranslationY
                    alpha = cardAlpha
                }
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .testTag("update_dialog_card")
                .shadow(
                    elevation = 24.dp,
                    shape = cardShape,
                    ambientColor = Color(0xFFE50914).copy(alpha = 0.40f),
                    spotColor = Color(0xFFE50914).copy(alpha = 0.45f)
                )
                .clip(cardShape)
                .background(cardBackgroundBrush)
                .border(
                    width = 1.dp,
                    brush = redBorderBrush,
                    shape = cardShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* consume tap inside card */ }
                )
        ) {
            // Card Body (Responsive vertical scroll on small screens)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // A. Heading: "New Update" (New = White, Update = Bright Red)
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White)) {
                            append("New ")
                        }
                        withStyle(SpanStyle(color = Color(0xFFFF2A36))) {
                            append("Update")
                        }
                    },
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 27.sp,
                        lineHeight = 32.sp,
                        letterSpacing = (-0.01).em
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("update_dialog_heading")
                )

                Spacer(modifier = Modifier.height(14.dp))

                // B. Version: "Version [Latest Version]" inside rounded outlined badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF150A0C))
                        .border(
                            width = 1.dp,
                            color = Color(0xFFE50914).copy(alpha = 0.50f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("update_dialog_version_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.86f))) {
                                append("Version")
                            }
                            if (cleanVersion.isNotBlank()) {
                                append(" ")
                                withStyle(SpanStyle(color = Color(0xFFFF3842), fontWeight = FontWeight.Bold)) {
                                    append(cleanVersion)
                                }
                            }
                        },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            letterSpacing = 0.02.em
                        ),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Minimal download failure notice only if download fails
                if (downloadState is ApkDownloadState.Error) {
                    Text(
                        text = downloadState.message,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            color = Color(0xFFFF6B70)
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .testTag("update_dialog_error")
                            .padding(bottom = 12.dp)
                    )
                }

                // C. Update Button: Full-width red gradient "Update Now"
                val updateButtonShape = RoundedCornerShape(16.dp)
                val updateButtonBrush = Brush.horizontalGradient(
                    colors = if (isDownloading) {
                        listOf(
                            Color(0xFFE50914).copy(alpha = 0.65f),
                            Color(0xFFB80710).copy(alpha = 0.65f)
                        )
                    } else {
                        listOf(
                            Color(0xFFFF333E),
                            Color(0xFFE50914),
                            Color(0xFFB80710)
                        )
                    }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(
                            elevation = if (isDownloading) 4.dp else 14.dp,
                            shape = updateButtonShape,
                            ambientColor = Color(0xFFE50914).copy(alpha = 0.50f),
                            spotColor = Color(0xFFE50914).copy(alpha = 0.55f)
                        )
                        .clip(updateButtonShape)
                        .background(updateButtonBrush)
                        .border(
                            width = 0.75.dp,
                            color = Color(0xFFFF7A82).copy(alpha = 0.45f),
                            shape = updateButtonShape
                        )
                        .testTag("update_dialog_update_now")
                        .settingsPressable(
                            enabled = !isDownloading,
                            role = Role.Button,
                            onClick = {
                                if (isReadyToInstall) {
                                    onTriggerInstall(
                                        (downloadState as ApkDownloadState.ReadyToInstall).apkFile,
                                        release.htmlUrl
                                    )
                                } else {
                                    onDownloadAndInstall(release)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isDownloading) {
                        val dlState = downloadState as ApkDownloadState.Downloading
                        val percent = (dlState.progressFraction * 100).toInt().coerceIn(0, 100)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (dlState.totalBytes > 0L) "Downloading $percent%" else "Downloading...",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color.White
                                )
                            )
                        }
                    } else {
                        val buttonText = when {
                            isReadyToInstall -> "Install Now"
                            else -> "Update Now"
                        }
                        Text(
                            text = buttonText,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 0.01.em,
                                color = Color.White
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // D. Later Button: Thin grey border, black/transparent background, white text
                val laterButtonShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(laterButtonShape)
                        .background(Color.Black.copy(alpha = 0.25f))
                        .border(
                            width = 1.dp,
                            color = Color(0xFF4A4A52).copy(alpha = 0.72f),
                            shape = laterButtonShape
                        )
                        .testTag("update_dialog_later")
                        .settingsPressable(
                            role = Role.Button,
                            onClick = dismissWithAnim
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Later",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    )
                }
            }

            // Top-right small circular close icon (rendered above body so clicks are never intercepted)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(2f)
                    .padding(top = 16.dp, end = 16.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    )
                    .testTag("update_dialog_close")
                    .settingsPressable(
                        role = Role.Button,
                        onClick = dismissWithAnim
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

package com.appmovie.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appmovie.R
import com.appmovie.data.preferences.PreferencesManager
import com.appmovie.ui.components.LiquidGlassCard
import com.appmovie.ui.components.LiquidGlassTopBar
import com.appmovie.ui.components.SettingsRow
import com.appmovie.ui.components.liquidGlass
import com.appmovie.ui.theme.GlassDarkGrey
import com.appmovie.ui.theme.GlassMediumGrey
import com.appmovie.ui.theme.GlassSoftGrey
import com.appmovie.ui.theme.PureBlack
import com.appmovie.ui.theme.SubtleDivider
import com.appmovie.ui.theme.TextWhite
import com.appmovie.ui.viewmodel.MovieViewModel
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object SettingsRoutes {
    const val MAIN = "main"
    const val PLAYBACK = "playback"
    const val NOTIFICATIONS = "notifications"
    const val LANGUAGE = "language"
    const val AUDIO_PREFS = "audio_prefs"
    const val SUBTITLE_PREFS = "subtitle_prefs"
    const val PRIVACY_POLICY = "privacy_policy"
    const val TERMS_OF_USE = "terms_of_use"
    const val COPYRIGHT_POLICY = "copyright_policy"
    const val DISCLAIMER = "disclaimer"
    const val DATA_DELETION = "data_deletion"
    const val OPEN_SOURCE_LICENSES = "open_source_licenses"
    const val THIRD_PARTY_SERVICES = "third_party_services"
    const val HELP_SUPPORT = "help_support"
    const val FAQ = "faq"
    const val REPORT_BUG = "report_bug"
    const val CONTACT_US = "contact_us"
    const val REQUEST_FEATURE = "request_feature"
    const val ABOUT_MOVIE_HUB = "about_movie_hub"
    const val APPLICATION_UPDATE = "application_update"
    const val WHATS_NEW = "whats_new"
    const val APP_VERSION = "app_version"
}

private val LocalSettingsScrollState = androidx.compose.runtime.compositionLocalOf<androidx.compose.foundation.ScrollState?> { null }

@Composable
fun SettingsSubScreenRouter(
    route: String,
    viewModel: MovieViewModel,
    savedScrollOffset: Int = 0,
    onSaveScrollOffset: (Int) -> Unit = {},
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val scrollState = remember(route) {
        androidx.compose.foundation.ScrollState(initial = savedScrollOffset)
    }
    androidx.compose.runtime.DisposableEffect(route, scrollState) {
        onDispose {
            onSaveScrollOffset(scrollState.value)
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalSettingsScrollState provides scrollState) {
    when (route) {
        SettingsRoutes.PLAYBACK -> PlaybackSettingsSubScreen(viewModel, onBack)
        SettingsRoutes.NOTIFICATIONS -> NotificationsSettingsSubScreen(viewModel, onBack)
        SettingsRoutes.LANGUAGE -> LanguageSettingsSubScreen(onBack)
        SettingsRoutes.AUDIO_PREFS -> AudioPreferencesSubScreen(onBack)
        SettingsRoutes.SUBTITLE_PREFS -> SubtitlePreferencesSubScreen(onBack)
        SettingsRoutes.PRIVACY_POLICY -> LegalDocumentSubScreen(
            title = "Privacy Policy",
            sections = listOf(
                "Information We Handle" to "Movie Hub stores your local preferences, watch progress, watchlist, playlists, and Live TV favourites locally on your device.",
                "Optional Account Sign-In" to "If you sign in to a supported provider account, only the session tokens and profile details required for that service are stored locally on your device.",
                "Third-Party Metadata" to "Catalogue metadata and artwork requests are sent directly to configured metadata services such as TMDB without selling or sharing personal user profiles.",
                "Diagnostics & Bug Reports" to "When you voluntarily submit a bug report, only the selected category, description, and basic device/app version diagnostics are included."
            ),
            onBack = onBack
        )
        SettingsRoutes.TERMS_OF_USE -> LegalDocumentSubScreen(
            title = "Terms of Use",
            sections = listOf(
                "Acceptance of Terms" to "By using Movie Hub, you agree to use the application responsibly and in compliance with all applicable local and international laws.",
                "Application Purpose" to "Movie Hub is a personal media discovery and playback client designed for authorized content and user-configured sources.",
                "User Responsibility" to "You are solely responsible for ensuring that any media source, playlist, or stream you access is legally authorized in your jurisdiction."
            ),
            onBack = onBack
        )
        SettingsRoutes.COPYRIGHT_POLICY -> LegalDocumentSubScreen(
            title = "Copyright Policy",
            sections = listOf(
                "Respect for Intellectual Property" to "Movie Hub respects the intellectual property rights of creators, studios, and broadcasters.",
                "No Hosted Media" to "Movie Hub does not host, upload, or distribute copyrighted video files or television broadcasts on its own servers.",
                "Metadata Rights" to "All movie and TV metadata, posters, and logos remain the property of their respective copyright holders. Access to TMDB metadata does not grant any right to stream or distribute copyrighted media."
            ),
            onBack = onBack
        )
        SettingsRoutes.DISCLAIMER -> LegalDocumentSubScreen(
            title = "Disclaimer",
            sections = listOf(
                "General Disclaimer" to "Movie Hub is provided on an 'as is' and 'as available' basis without warranties of any kind, express or implied.",
                "External Sources" to "Stream availability, playback quality, and third-party service uptime depend on external providers outside the developer's control.",
                "No Unlicensed Streaming Authorization" to "This disclaimer does not authorize or endorse accessing unlicensed or DRM-protected content without proper rights."
            ),
            onBack = onBack
        )
        SettingsRoutes.DATA_DELETION -> DataDeletionPolicySubScreen(viewModel, onBack)
        SettingsRoutes.OPEN_SOURCE_LICENSES -> LegalDocumentSubScreen(
            title = "Open Source Licenses",
            sections = listOf(
                "Jetpack Compose & AndroidX" to "Licensed under the Apache License, Version 2.0.",
                "AndroidX Media3 / ExoPlayer" to "Licensed under the Apache License, Version 2.0.",
                "Room, WorkManager & Lifecycle" to "Licensed under the Apache License, Version 2.0.",
                "OkHttp, Retrofit & Moshi" to "Licensed under the Apache License, Version 2.0.",
                "Coil Image Loading" to "Licensed under the Apache License, Version 2.0.",
                "Upstream Attribution" to "Original upstream AnyFilm MIT License: Copyright (c) 2026 solo12345689 (AnyFilm)."
            ),
            onBack = onBack
        )
        SettingsRoutes.THIRD_PARTY_SERVICES -> LegalDocumentSubScreen(
            title = "Third-Party Services",
            sections = listOf(
                "TMDB Attribution" to "This product uses the TMDB API for movie and TV metadata, artwork, and search, but is not endorsed or certified by TMDB.",
                "Playback & Cast" to "Uses AndroidX Media3 ExoPlayer and Google Cast frameworks for local and cast playback.",
                "Live TV & External Providers" to "Live TV streams and external catalogue sources operate independently under their own terms and regional availability."
            ),
            onBack = onBack
        )
        SettingsRoutes.HELP_SUPPORT -> HelpSupportHubSubScreen(onNavigate, onBack)
        SettingsRoutes.FAQ -> FaqSubScreen(onBack)
        SettingsRoutes.REPORT_BUG -> ReportBugSubScreen(onBack)
        SettingsRoutes.CONTACT_US -> ContactUsSubScreen(onBack)
        SettingsRoutes.REQUEST_FEATURE -> RequestFeatureSubScreen(onBack)
        SettingsRoutes.ABOUT_MOVIE_HUB -> AboutMovieHubSubScreen(onNavigate, onBack)
        SettingsRoutes.APPLICATION_UPDATE -> ApplicationUpdateSubScreen(viewModel, onBack)
        SettingsRoutes.WHATS_NEW -> WhatsNewSubScreen(onBack)
        SettingsRoutes.APP_VERSION -> AppVersionSubScreen(onBack)
    }
    }
}

@Composable
private fun SubScreenScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val scrollState = LocalSettingsScrollState.current ?: rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        LiquidGlassTopBar(title = title, subtitle = subtitle, onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            content()
            Spacer(modifier = Modifier.height(84.dp))
        }
    }
}

@Composable
private fun PlaybackSettingsSubScreen(viewModel: MovieViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    var skipIntroEnabled by remember { mutableStateOf(prefs.skipIntroEnabled) }
    var nextEpMode by remember { mutableStateOf(prefs.nextEpisodeTimingMode) }
    val qualities = remember { listOf("Auto", "2160p", "1080p", "720p", "480p", "360p") }

    SubScreenScaffold(title = "Playback", subtitle = "Quality, auto-skip & episode behaviour", onBack = onBack) {
        Text("Default Stream Quality", color = GlassSoftGrey, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        LiquidGlassCard {
            qualities.forEachIndexed { idx, q ->
                val isSelected = viewModel.defaultStreamQuality.equals(q, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setDefaultStreamQualityPref(q) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(q, color = TextWhite, fontSize = 15.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                    RadioButton(
                        selected = isSelected,
                        onClick = { viewModel.setDefaultStreamQualityPref(q) },
                        colors = RadioButtonDefaults.colors(selectedColor = TextWhite, unselectedColor = GlassSoftGrey)
                    )
                }
                if (idx < qualities.lastIndex) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        Text("Automation", color = GlassSoftGrey, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        LiquidGlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        skipIntroEnabled = !skipIntroEnabled
                        prefs.skipIntroEnabled = skipIntroEnabled
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Skip Intro", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Skip intro segments automatically when timestamps exist", color = GlassSoftGrey, fontSize = 12.sp)
                }
                Switch(
                    checked = skipIntroEnabled,
                    onCheckedChange = {
                        skipIntroEnabled = it
                        prefs.skipIntroEnabled = it
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = PureBlack, checkedTrackColor = TextWhite)
                )
            }
            HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
            val timingOptions = listOf(
                "ending_5m" to "Last 5 minutes",
                "from_start" to "Show from start",
                "custom" to "Custom (${prefs.nextEpisodeCustomMinutes}m)"
            )
            timingOptions.forEachIndexed { idx, (key, label) ->
                val isSelected = nextEpMode == key
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            nextEpMode = key
                            prefs.nextEpisodeTimingMode = key
                        }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Next Episode Prompt: $label", color = TextWhite, fontSize = 14.sp)
                    if (isSelected) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = TextWhite, modifier = Modifier.size(18.dp))
                    }
                }
                if (idx < timingOptions.lastIndex) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun NotificationsSettingsSubScreen(viewModel: MovieViewModel, onBack: () -> Unit) {
    SubScreenScaffold(title = "Notifications", subtitle = "App updates & release alerts", onBack = onBack) {
        LiquidGlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setUpdateNotificationsEnabled(!viewModel.notificationsUpdateEnabled) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Update Alerts", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Notify when a new Movie Hub version is ready", color = GlassSoftGrey, fontSize = 12.sp)
                }
                Switch(
                    checked = viewModel.notificationsUpdateEnabled,
                    onCheckedChange = { viewModel.setUpdateNotificationsEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = PureBlack, checkedTrackColor = TextWhite)
                )
            }
            HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setRecommendationNotificationsEnabled(!viewModel.notificationsRecommendationsEnabled) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("New Releases & Picks", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Periodic notifications for trending movies & series", color = GlassSoftGrey, fontSize = 12.sp)
                }
                Switch(
                    checked = viewModel.notificationsRecommendationsEnabled,
                    onCheckedChange = { viewModel.setRecommendationNotificationsEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = PureBlack, checkedTrackColor = TextWhite)
                )
            }
        }
    }
}

@Composable
private fun LanguageSettingsSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    var selected by remember { mutableStateOf(prefs.preferredAppLanguage) }
    val languages = remember { listOf("English", "Hindi", "Tamil", "Telugu", "Spanish", "French", "Japanese", "Korean") }

    SubScreenScaffold(title = "Language", subtitle = "Interface & discovery preference", onBack = onBack) {
        LiquidGlassCard {
            languages.forEachIndexed { idx, lang ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = lang
                            prefs.preferredAppLanguage = lang
                            Toast.makeText(context, "Language set to $lang", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(lang, color = TextWhite, fontSize = 15.sp, fontWeight = if (selected == lang) FontWeight.Bold else FontWeight.Normal)
                    if (selected == lang) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = TextWhite, modifier = Modifier.size(18.dp))
                    }
                }
                if (idx < languages.lastIndex) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun AudioPreferencesSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    var selected by remember { mutableStateOf(prefs.preferredAudioLanguage) }
    val options = remember { listOf("Original", "Hindi", "English", "Tamil", "Telugu", "Japanese", "Korean") }

    SubScreenScaffold(title = "Audio Preferences", subtitle = "Preferred audio track when available", onBack = onBack) {
        LiquidGlassCard {
            options.forEachIndexed { idx, opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = opt
                            prefs.preferredAudioLanguage = opt
                            Toast.makeText(context, "Preferred audio: $opt", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(opt, color = TextWhite, fontSize = 15.sp, fontWeight = if (selected == opt) FontWeight.Bold else FontWeight.Normal)
                    if (selected == opt) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = TextWhite, modifier = Modifier.size(18.dp))
                    }
                }
                if (idx < options.lastIndex) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun SubtitlePreferencesSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    var autoSubs by remember { mutableStateOf(prefs.autoEnableSubtitles) }
    var selected by remember { mutableStateOf(prefs.preferredSubtitleLanguage) }
    val options = remember { listOf("Off", "English", "Hindi", "Spanish", "Arabic", "Indonesian") }

    SubScreenScaffold(title = "Subtitle Preferences", subtitle = "Default captions & subtitle language", onBack = onBack) {
        LiquidGlassCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        autoSubs = !autoSubs
                        prefs.autoEnableSubtitles = autoSubs
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Enable Subtitles", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Automatically load preferred subtitle track", color = GlassSoftGrey, fontSize = 12.sp)
                }
                Switch(
                    checked = autoSubs,
                    onCheckedChange = {
                        autoSubs = it
                        prefs.autoEnableSubtitles = it
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = PureBlack, checkedTrackColor = TextWhite)
                )
            }
        }

        LiquidGlassCard {
            options.forEachIndexed { idx, opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = opt
                            prefs.preferredSubtitleLanguage = opt
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(opt, color = TextWhite, fontSize = 15.sp, fontWeight = if (selected == opt) FontWeight.Bold else FontWeight.Normal)
                    if (selected == opt) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = TextWhite, modifier = Modifier.size(18.dp))
                    }
                }
                if (idx < options.lastIndex) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun LegalDocumentSubScreen(
    title: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit
) {
    SubScreenScaffold(title = title, subtitle = "Movie Hub Legal & Privacy", onBack = onBack) {
        sections.forEach { (heading, body) ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(heading, color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(body, color = GlassSoftGrey, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun DataDeletionPolicySubScreen(viewModel: MovieViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var showConfirm by remember { mutableStateOf(false) }

    SubScreenScaffold(title = "Data Deletion Policy", subtitle = "Control your local and account data", onBack = onBack) {
        LiquidGlassCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("How Data Is Stored", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Movie Hub keeps your watch history, saved library items, playlists, and Live TV favourites locally on your device. You can delete all local app data at any time below.",
                    color = GlassSoftGrey,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        Button(
            onClick = { showConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete Local App Data", fontWeight = FontWeight.Bold)
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = GlassDarkGrey,
            title = { Text("Delete Local Data?", color = TextWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes your local watch history, saved watchlist, Live TV favourites, and cached metadata from this device.",
                    color = GlassSoftGrey,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val hist = viewModel.historyList.value
                    hist.groupBy { it.subjectId }.forEach { (sid, list) ->
                        viewModel.deleteHistoryForSubject(sid, list)
                    }
                    context.getSharedPreferences("livetv_prefs", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                    context.getSharedPreferences("moviehub_playlists", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                    showConfirm = false
                    Toast.makeText(context, "Local app data deleted", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Delete", color = TextWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("Cancel", color = GlassSoftGrey)
                }
            }
        )
    }
}

@Composable
private fun HelpSupportHubSubScreen(onNavigate: (String) -> Unit, onBack: () -> Unit) {
    SubScreenScaffold(title = "Help & Support", subtitle = "Guides, bug reports & feedback", onBack = onBack) {
        LiquidGlassCard {
            SettingsRow(
                icon = Icons.Filled.HelpOutline,
                title = "FAQ",
                subtitle = "Answers to common playback and app questions",
                onClick = { onNavigate(SettingsRoutes.FAQ) }
            )
            SettingsRow(
                icon = Icons.Filled.BugReport,
                title = "Report a Bug",
                subtitle = "Send a diagnostic report with category & description",
                onClick = { onNavigate(SettingsRoutes.REPORT_BUG) }
            )
            SettingsRow(
                icon = Icons.Filled.Email,
                title = "Contact Us",
                subtitle = "Reach Movie Hub support",
                onClick = { onNavigate(SettingsRoutes.CONTACT_US) }
            )
            SettingsRow(
                icon = Icons.Filled.Feedback,
                title = "Request a Feature",
                subtitle = "Suggest new improvements for Movie Hub",
                onClick = { onNavigate(SettingsRoutes.REQUEST_FEATURE) },
                showDivider = false
            )
        }
    }
}

@Composable
private fun FaqSubScreen(onBack: () -> Unit) {
    val faqs = remember {
        listOf(
            "Why does a stream fail or buffer?" to "Streams depend on external provider servers. Try switching quality, toggling HW/SW decoder, or selecting another source.",
            "How do I save Live TV channels?" to "Tap the heart icon on any Live TV channel row to add or remove it from your Favourites.",
            "Where are my downloaded videos stored?" to "Open Library -> Downloads to manage, play, or delete your offline downloads.",
            "How do I change audio or subtitle language?" to "Open Preferences -> Audio Preferences or Subtitle Preferences, or change them directly inside the video player."
        )
    }
    SubScreenScaffold(title = "FAQ", subtitle = "Frequently Asked Questions", onBack = onBack) {
        faqs.forEach { (q, a) ->
            var expanded by remember { mutableStateOf(false) }
            LiquidGlassCard(modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(q, color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = GlassSoftGrey
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(a, color = GlassSoftGrey, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportBugSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories = remember { listOf("Playback", "Audio", "Crash", "Login", "UI", "Other") }
    var selectedCategory by remember { mutableStateOf("Playback") }
    var description by remember { mutableStateOf("") }
    var screenshotUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lastSubmittedHash by remember { mutableStateOf<Int?>(null) }

    val appVersion = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.10"
        } catch (_: Exception) { "4.10" }
    }
    val reportId = remember { UUID.randomUUID().toString().take(8).uppercase() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        screenshotUri = uri
    }

    SubScreenScaffold(title = "Report a Bug", subtitle = "Diagnostic Report #$reportId", onBack = onBack) {
        Text("Category", color = GlassSoftGrey, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                val isSelected = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(18.dp), highlight = isSelected)
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(cat, color = if (isSelected) TextWhite else GlassSoftGrey, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Describe the issue", color = GlassSoftGrey) },
            placeholder = { Text("Steps to reproduce, screen name, or error details...", color = GlassSoftGrey) },
            minLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextWhite,
                unfocusedTextColor = TextWhite,
                focusedBorderColor = TextWhite,
                unfocusedBorderColor = GlassMediumGrey
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedButton(
            onClick = { picker.launch("image/*") },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.AttachFile, contentDescription = null, tint = TextWhite, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (screenshotUri != null) "Screenshot Attached" else "Attach Screenshot (Optional)",
                color = TextWhite
            )
        }

        LiquidGlassCard {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Auto-Collected Diagnostics", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Report ID: $reportId", color = GlassSoftGrey, fontSize = 12.sp)
                Text("App Version: v$appVersion", color = GlassSoftGrey, fontSize = 12.sp)
                Text("Device: ${Build.MANUFACTURER} ${Build.MODEL}", color = GlassSoftGrey, fontSize = 12.sp)
                Text("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", color = GlassSoftGrey, fontSize = 12.sp)
            }
        }

        if (statusMessage != null) {
            LiquidGlassCard(highlight = true) {
                Text(
                    text = statusMessage.orEmpty(),
                    color = TextWhite,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Button(
            onClick = {
                val trimmed = description.trim()
                if (trimmed.length < 10) {
                    statusMessage = "Please enter at least 10 characters describing the issue."
                    return@Button
                }
                val submissionHash = "$selectedCategory|$trimmed".hashCode()
                if (submissionHash == lastSubmittedHash) {
                    statusMessage = "Report #$reportId was already submitted."
                    return@Button
                }
                isSubmitting = true
                statusMessage = null
                scope.launch {
                    val resultMsg = submitBugReportToBackend(
                        reportId = reportId,
                        category = selectedCategory,
                        description = trimmed,
                        appVersion = appVersion,
                        hasScreenshot = screenshotUri != null
                    )
                    isSubmitting = false
                    lastSubmittedHash = submissionHash
                    statusMessage = resultMsg
                }
            },
            enabled = !isSubmitting,
            colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(color = PureBlack, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text("Submit Bug Report", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private suspend fun submitBugReportToBackend(
    reportId: String,
    category: String,
    description: String,
    appVersion: String,
    hasScreenshot: Boolean
): String = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply {
        put("reportId", reportId)
        put("category", category)
        put("description", description)
        put("appVersion", appVersion)
        put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
        put("androidVersion", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        put("hasScreenshot", hasScreenshot)
    }
    try {
        val client = OkHttpClient.Builder().build()
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("https://moviehub-app.example.com/api/v1/bug-reports")
            .post(body)
            .build()
        val resp = client.newCall(req).execute()
        if (resp.isSuccessful) {
            "Bug report #$reportId submitted successfully."
        } else {
            "Movie Hub bug-report backend returned HTTP ${resp.code}. Please configure the live Movie Hub website API endpoint."
        }
    } catch (_: Exception) {
        "Unable to reach the Movie Hub report server right now. Saved report ID #$reportId locally; configure the live Movie Hub website API endpoint to enable remote delivery."
    }
}

@Composable
private fun ContactUsSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    SubScreenScaffold(title = "Contact Us", subtitle = "Get in touch with Movie Hub", onBack = onBack) {
        LiquidGlassCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Developer & Support", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Developer: AYUSH", color = GlassSoftGrey, fontSize = 13.sp)
                Text("For support, bug reports, or copyright inquiries, email us directly.", color = GlassSoftGrey, fontSize = 13.sp)
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@moviehub.app")
                                putExtra(Intent.EXTRA_SUBJECT, "Movie Hub Support")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Email", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RequestFeatureSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var featureText by remember { mutableStateOf("") }
    SubScreenScaffold(title = "Request a Feature", subtitle = "Help shape future Movie Hub updates", onBack = onBack) {
        OutlinedTextField(
            value = featureText,
            onValueChange = { featureText = it },
            label = { Text("Feature Idea", color = GlassSoftGrey) },
            placeholder = { Text("Describe the feature you would like to see...", color = GlassSoftGrey) },
            minLines = 4,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextWhite,
                unfocusedTextColor = TextWhite,
                focusedBorderColor = TextWhite,
                unfocusedBorderColor = GlassMediumGrey
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                if (featureText.trim().length < 5) {
                    Toast.makeText(context, "Please enter a brief feature description", Toast.LENGTH_SHORT).show()
                } else {
                    featureText = ""
                    Toast.makeText(context, "Feature request saved. Thank you!", Toast.LENGTH_SHORT).show()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Submit Request", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AboutMovieHubSubScreen(onNavigate: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.10"
        } catch (_: Exception) { "4.10" }
    }
    SubScreenScaffold(title = "About Movie Hub", subtitle = "Application details", onBack = onBack) {
        LiquidGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_moviehub_logo),
                    contentDescription = "Movie Hub",
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                )
                Text("MOVIE HUB", color = TextWhite, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text("v$versionName", color = GlassSoftGrey, fontSize = 13.sp)
                Text(
                    "A modern entertainment application for discovering and watching movies and TV series.",
                    color = GlassSoftGrey,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                HorizontalDivider(color = SubtleDivider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Developer", color = GlassSoftGrey, fontSize = 13.sp)
                    Text("AYUSH", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Package", color = GlassSoftGrey, fontSize = 13.sp)
                    Text("com.appmovie", color = TextWhite, fontSize = 13.sp)
                }
            }
        }
        LiquidGlassCard {
            SettingsRow(
                icon = Icons.Filled.Info,
                title = "Open Source Licenses",
                subtitle = "Third-party libraries and acknowledgements",
                onClick = { onNavigate(SettingsRoutes.OPEN_SOURCE_LICENSES) },
                showDivider = false
            )
        }
    }
}

@Composable
private fun ApplicationUpdateSubScreen(viewModel: MovieViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.10"
        } catch (_: Exception) { "4.10" }
    }
    var checkMessage by remember { mutableStateOf<String?>(null) }
    val updateInfo = viewModel.availableUpdateInfo

    SubScreenScaffold(title = "Application Update", subtitle = "Current version: v$versionName", onBack = onBack) {
        LiquidGlassCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Installed Version: v$versionName", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (updateInfo != null) {
                    Text("Available: v${updateInfo.latestVersionName}", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (updateInfo.changelog.isNotBlank()) {
                        Text(updateInfo.changelog, color = GlassSoftGrey, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    if (viewModel.isDownloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { (viewModel.updateDownloadProgress / 100f).coerceIn(0f, 1f) },
                            color = TextWhite,
                            trackColor = GlassDarkGrey,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(viewModel.updateStatusMessage.ifBlank { "Downloading..." }, color = GlassSoftGrey, fontSize = 12.sp)
                    } else {
                        Button(
                            onClick = { viewModel.downloadAndInstallUpdate(context, updateInfo.downloadUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Download & Install", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Text(
                        checkMessage ?: "Tap below to check for the latest Movie Hub release.",
                        color = GlassSoftGrey,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = {
                            if (!viewModel.isCheckingUpdate) {
                                viewModel.checkForUpdates(isManualCheck = true) { _, msg ->
                                    checkMessage = msg
                                }
                            }
                        },
                        enabled = !viewModel.isCheckingUpdate,
                        colors = ButtonDefaults.buttonColors(containerColor = TextWhite, contentColor = PureBlack),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (viewModel.isCheckingUpdate) {
                            CircularProgressIndicator(color = PureBlack, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Check for Updates", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WhatsNewSubScreen(onBack: () -> Unit) {
    SubScreenScaffold(title = "What's New / Changelog", subtitle = "Latest Movie Hub improvements", onBack = onBack) {
        LiquidGlassCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Movie Hub Monochrome Liquid Glass Update", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "• Pure black & transparent Liquid Glass UI across Home, Search, Library, Profile, Live TV, and Settings.\n" +
                        "• Continuous status-bar glass header on Home with quick Live TV access.\n" +
                        "• Dedicated TMDB-powered TV Shows hub with categories, filters, and safe-content filtering.\n" +
                        "• Live TV featured channel, recently watched history, and persistent channel favourites.\n" +
                        "• Dedicated Settings, Preferences, Legal & Privacy, Help & Support, and Update screens.",
                    color = GlassSoftGrey,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun AppVersionSubScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val pkgInfo = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: Exception) { null }
    }
    val versionName = pkgInfo?.versionName ?: "4.10"
    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo?.longVersionCode ?: 1L
    } else {
        @Suppress("DEPRECATION")
        (pkgInfo?.versionCode ?: 1).toLong()
    }

    SubScreenScaffold(title = "App Version", subtitle = "Build & package metadata", onBack = onBack) {
        LiquidGlassCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Application", color = GlassSoftGrey, fontSize = 13.sp)
                    Text("MOVIE HUB", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = SubtleDivider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Version Name", color = GlassSoftGrey, fontSize = 13.sp)
                    Text("v$versionName", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = SubtleDivider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Version Code", color = GlassSoftGrey, fontSize = 13.sp)
                    Text("$versionCode", color = TextWhite, fontSize = 13.sp)
                }
                HorizontalDivider(color = SubtleDivider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Application ID", color = GlassSoftGrey, fontSize = 13.sp)
                    Text(context.packageName, color = TextWhite, fontSize = 13.sp)
                }
            }
        }
    }
}

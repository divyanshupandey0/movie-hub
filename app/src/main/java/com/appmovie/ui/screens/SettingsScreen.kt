package com.appmovie.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.appmovie.R
import com.appmovie.ui.theme.*
import com.appmovie.ui.viewmodel.MovieViewModel
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MovieViewModel,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToWatchlist: () -> Unit = {},
    onNavigateToManageCategories: () -> Unit = {}
) {
    var showLoginForm by remember { mutableStateOf(false) }
    var showMxNoLoginDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val history by viewModel.historyList.collectAsState()
    val favorites by viewModel.favoritesList.collectAsState()

    val groupedHistory = remember(history) {
        history.groupBy { it.subjectId }.map { it.value.first() }
    }

    LaunchedEffect(viewModel.isLoggedIn, viewModel.isAniFam) {
        if (viewModel.isLoggedIn) {
            viewModel.checkUserSession()
            showLoginForm = false
            if (viewModel.isAniFam) {
                viewModel.syncAniFamHistory()
            }
        }
    }

    BackHandler(enabled = showLoginForm) {
        showLoginForm = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        if (viewModel.isLoggedIn || !showLoginForm) {
            val user = viewModel.currentUserProfile
            var showEditNicknameDialog by remember { mutableStateOf(false) }
            var editNickname by remember { mutableStateOf(user?.nickname ?: "") }
            val mainScrollState = rememberScrollState()
            val subScreenScrollPositions = remember { mutableStateMapOf<String, Int>() }
            var settingsBackStack by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(listOf(SettingsRoutes.MAIN))
            }
            val currentSettingsRoute = settingsBackStack.lastOrNull() ?: SettingsRoutes.MAIN

            if (currentSettingsRoute != SettingsRoutes.MAIN) {
                SettingsSubScreenRouter(
                    route = currentSettingsRoute,
                    viewModel = viewModel,
                    savedScrollOffset = subScreenScrollPositions[currentSettingsRoute] ?: 0,
                    onSaveScrollOffset = { offset ->
                        subScreenScrollPositions[currentSettingsRoute] = offset
                    },
                    onNavigate = { nextRoute ->
                        settingsBackStack = settingsBackStack + nextRoute
                    },
                    onBack = {
                        subScreenScrollPositions.remove(currentSettingsRoute)
                        settingsBackStack = if (settingsBackStack.size > 1) {
                            settingsBackStack.dropLast(1)
                        } else {
                            listOf(SettingsRoutes.MAIN)
                        }
                    }
                )
                return
            }

            val photoPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
            ) { uri: android.net.Uri? ->
                if (uri != null) {
                    try {
                        val inputStream = context.contentResolver.openInputStream(uri)
                        val bytes = inputStream?.readBytes()
                        if (bytes != null) {
                            viewModel.uploadAvatarAndModifyProfile(
                                nickname = user?.nickname ?: "",
                                imageBytes = bytes,
                                onSuccess = {
                                    Toast.makeText(context, "Avatar updated", Toast.LENGTH_SHORT).show()
                                },
                                onError = { err ->
                                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Failed to load image: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            if (showMxNoLoginDialog) {
                AlertDialog(
                    onDismissRequest = { showMxNoLoginDialog = false },
                    containerColor = ObsidianCard,
                    title = {
                        Text(
                            text = "Not Supported",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Image(
                            painter = painterResource(id = R.drawable.img_mx_cat_1),
                            contentDescription = "Not Supported",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = { showMxNoLoginDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = CinematicRed)
                        ) {
                            Text("Got It", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (showEditNicknameDialog) {
                var tempAvatarId by remember(showEditNicknameDialog) {
                    mutableStateOf(com.appmovie.util.AvatarManager.getSelectedAvatarId(context))
                }
                AlertDialog(
                    onDismissRequest = { showEditNicknameDialog = false },
                    title = {
                        Text("Edit Profile", color = TextWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Selected Avatar Preview
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, TextWhite, CircleShape)
                            ) {
                                Image(
                                    painter = painterResource(
                                        id = com.appmovie.util.AvatarManager.getAvatarResById(tempAvatarId)
                                    ),
                                    contentDescription = "Selected Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = editNickname,
                                onValueChange = { editNickname = it },
                                label = { Text("Nickname") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextWhite,
                                    unfocusedTextColor = TextWhite,
                                    focusedBorderColor = TextWhite,
                                    unfocusedBorderColor = CardBorder
                                )
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "Choose Avatar (Male)",
                                color = TextGrey,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            )

                            com.appmovie.util.AvatarManager.maleAvatars.chunked(5).forEach { rowAvatars ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowAvatars.forEach { avatar ->
                                        val isSelected = tempAvatarId == avatar.id
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) AccentRed else Color.Transparent,
                                                    shape = CircleShape
                                                )
                                                .clickable { tempAvatarId = avatar.id }
                                                .padding(2.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = avatar.resId),
                                                contentDescription = avatar.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                                            )
                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .align(Alignment.BottomEnd)
                                                        .clip(CircleShape)
                                                        .background(AccentRed),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Choose Avatar (Female)",
                                color = TextGrey,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            )

                            com.appmovie.util.AvatarManager.femaleAvatars.chunked(5).forEach { rowAvatars ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowAvatars.forEach { avatar ->
                                        val isSelected = tempAvatarId == avatar.id
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) AccentRed else Color.Transparent,
                                                    shape = CircleShape
                                                )
                                                .clickable { tempAvatarId = avatar.id }
                                                .padding(2.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = avatar.resId),
                                                contentDescription = avatar.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                                            )
                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .align(Alignment.BottomEnd)
                                                        .clip(CircleShape)
                                                        .background(AccentRed),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                com.appmovie.util.AvatarManager.setSelectedAvatarId(context, tempAvatarId)
                                com.appmovie.util.AvatarManager.setLocalNickname(context, editNickname)
                                if (viewModel.isLoggedIn) {
                                    viewModel.updateProfile(
                                        nickname = editNickname,
                                        avatar = user?.avatar ?: "",
                                        onSuccess = {
                                            Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                                            showEditNicknameDialog = false
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                            showEditNicknameDialog = false
                                        }
                                    )
                                } else {
                                    Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                                    showEditNicknameDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                        ) {
                            Text("Save", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEditNicknameDialog = false }) {
                            Text("Cancel", color = TextGrey)
                        }
                    },
                    containerColor = CardDark
                )
            }

            var showLocationDialog by remember { mutableStateOf(false) }
            var showProviderDialog by remember { mutableStateOf(false) }
            val downloadPrefs = remember { com.appmovie.data.preferences.PreferencesManager(context) }
            var showDownloadPrefsDialog by remember { mutableStateOf(false) }
            var downloadStorageMode by remember { mutableStateOf(downloadPrefs.downloadStorageMode) }
            val sdCardDir = remember {
                val extDirs = context.getExternalFilesDirs(android.os.Environment.DIRECTORY_MOVIES)
                if (extDirs != null && extDirs.size > 1) {
                    (1 until extDirs.size).mapNotNull { extDirs[it] }.firstOrNull {
                        android.os.Environment.getExternalStorageState(it) == android.os.Environment.MEDIA_MOUNTED
                    }
                } else null
            }
            val storageLabel = if (downloadStorageMode == "sdcard" && sdCardDir != null) "SD Card" else "Phone Storage"
            var showPlayerPrefsDialog by remember { mutableStateOf(false) }
            var skipIntroEnabled by remember { mutableStateOf(downloadPrefs.skipIntroEnabled) }
            var nextEpTimingMode by remember { mutableStateOf(downloadPrefs.nextEpisodeTimingMode) }
            var nextEpCustomMins by remember { mutableStateOf(downloadPrefs.nextEpisodeCustomMinutes) }
            val nextEpSummary = when (nextEpTimingMode) {
                "from_start" -> "Next Ep: From Start"
                "custom" -> "Next Ep: Last ${nextEpCustomMins}m"
                else -> "Next Ep: Last 5m"
            }
            val prefs = remember { com.appmovie.data.preferences.PreferencesManager(context) }
            var selectedDohId by remember { mutableStateOf(prefs.dohProvider) }
            var customDohInput by remember { mutableStateOf(prefs.dohCustomUrl) }
            var showDohDialog by remember { mutableStateOf(false) }
            var showAboutDialog by remember { mutableStateOf(false) }
            var showLicensesDialog by remember { mutableStateOf(false) }
            var settingsSearchQuery by remember { mutableStateOf("") }

            val activeProviderLabel = when {
                viewModel.isMusic -> "Music"
                viewModel.isMxPlayer -> "MX Player"
                viewModel.isCastle -> "Castle"
                viewModel.isAniFam -> "AniFam"
                else -> "Standard"
            }
            val appVersion = remember {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.10"
                } catch (_: Exception) { "4.10" }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(mainScrollState),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Top
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Header
                Text(
                    text = "Settings",
                    color = TextWhite,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Settings Search
                com.appmovie.ui.components.MovieHubSearchBar(
                    value = settingsSearchQuery,
                    onValueChange = { settingsSearchQuery = it },
                    placeholder = "Search settings",
                    onClear = { settingsSearchQuery = "" }
                )

                Spacer(modifier = Modifier.height(16.dp))

                val query = settingsSearchQuery.trim()
                val matchesQuery: (String, String) -> Boolean = { title, subtitle ->
                    query.isEmpty() || title.contains(query, ignoreCase = true) || subtitle.contains(query, ignoreCase = true)
                }

                if (query.isEmpty()) {
                    val localAvatarPath = remember(user?.avatar, viewModel.isAniFam) {
                        val file = if (viewModel.isAniFam) {
                            java.io.File(context.filesDir, "anifam_avatar.jpg")
                        } else {
                            val primary = java.io.File(context.filesDir, "moviebox_avatar.jpg")
                            if (primary.exists()) primary else java.io.File(context.filesDir, "avatar.jpg")
                        }
                        if (file.exists() && file.length() > 0) file.absolutePath else user?.avatar
                    }

                    // Profile Card
                    val localNick = com.appmovie.util.AvatarManager.getLocalNickname(context)
                    com.appmovie.ui.components.ProfileAccountCard(
                        name = if (viewModel.isLoggedIn && !user?.nickname.isNullOrEmpty()) user!!.nickname else localNick,
                        badge = activeProviderLabel,
                        subtitle = if (viewModel.isLoggedIn) "ID: ${user?.userId ?: "Active"} • Tap to edit profile" else "Tap to edit avatar & profile",
                        avatarUrl = localAvatarPath,
                        buttonLabel = "Switch",
                        onSwitchClick = {
                            if (viewModel.isMxPlayer) {
                                showMxNoLoginDialog = true
                            } else {
                                showLoginForm = true
                            }
                        },
                        onCardClick = {
                            editNickname = if (viewModel.isLoggedIn && !user?.nickname.isNullOrEmpty()) user!!.nickname else localNick
                            showEditNicknameDialog = true
                        }
                    )

                    Spacer(modifier = Modifier.height(22.dp))
                }

                // 1. GENERAL
                val showPlayback = matchesQuery("Playback", "Quality, auto-skip, buffer and captions")
                val showNotifications = matchesQuery("Notifications", "Update and new release alerts")
                if (showPlayback || showNotifications) {
                    com.appmovie.ui.components.SettingsCategory(title = "GENERAL") {
                        if (showPlayback) {
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.PlayArrow,
                                title = "Playback",
                                subtitle = "Quality, auto-skip, buffer and captions",
                                onClick = { settingsBackStack = settingsBackStack + SettingsRoutes.PLAYBACK },
                                showDivider = showNotifications
                            )
                        }
                        if (showNotifications) {
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.Notifications,
                                title = "Notifications",
                                subtitle = "Update and recommendation alerts",
                                onClick = { settingsBackStack = settingsBackStack + SettingsRoutes.NOTIFICATIONS },
                                showDivider = false
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // 2. PREFERENCES
                val showLang = matchesQuery("Language", "Interface and discovery language")
                val showAudio = matchesQuery("Audio Preferences", "Preferred audio track language")
                val showSubs = matchesQuery("Subtitle Preferences", "Default captions and subtitle language")
                if (showLang || showAudio || showSubs) {
                    com.appmovie.ui.components.SettingsCategory(title = "PREFERENCES") {
                        if (showLang) {
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.Language,
                                title = "Language",
                                subtitle = "Interface and discovery language",
                                onClick = { settingsBackStack = settingsBackStack + SettingsRoutes.LANGUAGE },
                                showDivider = showAudio || showSubs
                            )
                        }
                        if (showAudio) {
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.GraphicEq,
                                title = "Audio Preferences",
                                subtitle = "Preferred audio track language",
                                onClick = { settingsBackStack = settingsBackStack + SettingsRoutes.AUDIO_PREFS },
                                showDivider = showSubs
                            )
                        }
                        if (showSubs) {
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.Subtitles,
                                title = "Subtitle Preferences",
                                subtitle = "Default captions and subtitle language",
                                onClick = { settingsBackStack = settingsBackStack + SettingsRoutes.SUBTITLE_PREFS },
                                showDivider = false
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // 3. LEGAL & PRIVACY
                val legalItems = listOf(
                    Triple("Privacy Policy", "How local & account data is handled", SettingsRoutes.PRIVACY_POLICY),
                    Triple("Terms of Use", "Usage terms and responsibilities", SettingsRoutes.TERMS_OF_USE),
                    Triple("Copyright Policy", "Intellectual property and DMCA notice", SettingsRoutes.COPYRIGHT_POLICY),
                    Triple("Disclaimer", "Service availability & external sources", SettingsRoutes.DISCLAIMER),
                    Triple("Data Deletion Policy", "Delete local history, watchlist & cache", SettingsRoutes.DATA_DELETION),
                    Triple("Open Source Licenses", "Third-party libraries and upstream notices", SettingsRoutes.OPEN_SOURCE_LICENSES),
                    Triple("Third-Party Services", "TMDB attribution and external integrations", SettingsRoutes.THIRD_PARTY_SERVICES)
                ).filter { matchesQuery(it.first, it.second) }

                if (legalItems.isNotEmpty()) {
                    com.appmovie.ui.components.SettingsCategory(title = "LEGAL & PRIVACY") {
                        legalItems.forEachIndexed { idx, (title, sub, route) ->
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.Policy,
                                title = title,
                                subtitle = sub,
                                onClick = { settingsBackStack = settingsBackStack + route },
                                showDivider = idx < legalItems.lastIndex
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // 4. HELP & SUPPORT
                val supportItems = listOf(
                    Triple("Help & Support", "Support hub and troubleshooting", SettingsRoutes.HELP_SUPPORT),
                    Triple("FAQ", "Frequently asked questions", SettingsRoutes.FAQ),
                    Triple("Report a Bug", "Send diagnostic report with screenshot", SettingsRoutes.REPORT_BUG),
                    Triple("Contact Us", "Reach Movie Hub support", SettingsRoutes.CONTACT_US),
                    Triple("Request a Feature", "Suggest improvements", SettingsRoutes.REQUEST_FEATURE)
                ).filter { matchesQuery(it.first, it.second) }

                if (supportItems.isNotEmpty()) {
                    com.appmovie.ui.components.SettingsCategory(title = "HELP & SUPPORT") {
                        supportItems.forEachIndexed { idx, (title, sub, route) ->
                            com.appmovie.ui.components.SettingsRow(
                                icon = Icons.Filled.HelpOutline,
                                title = title,
                                subtitle = sub,
                                onClick = { settingsBackStack = settingsBackStack + route },
                                showDivider = idx < supportItems.lastIndex
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // 5. ABOUT
                val aboutItems = listOf(
                    Triple("About Movie Hub", "Developer: AYUSH • com.appmovie", SettingsRoutes.ABOUT_MOVIE_HUB),
                    Triple("Application Update", "Current: v$appVersion • Check for updates", SettingsRoutes.APPLICATION_UPDATE),
                    Triple("What's New / Changelog", "Latest improvements and fixes", SettingsRoutes.WHATS_NEW),
                    Triple("App Version", "Version v$appVersion", SettingsRoutes.APP_VERSION)
                ).filter { matchesQuery(it.first, it.second) }

                if (aboutItems.isNotEmpty()) {
                    com.appmovie.ui.components.SettingsCategory(title = "ABOUT") {
                        aboutItems.forEachIndexed { idx, (title, sub, route) ->
                            com.appmovie.ui.components.SettingsRow(
                                icon = if (route == SettingsRoutes.APPLICATION_UPDATE) Icons.Filled.SystemUpdate else Icons.Filled.Info,
                                title = title,
                                subtitle = sub,
                                onClick = { settingsBackStack = settingsBackStack + route },
                                showDivider = idx < aboutItems.lastIndex
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(104.dp))

                if (false) {
                // Legacy sections preserved only for reference; active dialogs remain below
                // Section 1: Hero Profile Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (viewModel.isLoggedIn) {
                                editNickname = user?.nickname ?: ""
                                showEditNicknameDialog = true
                            } else if (viewModel.isMxPlayer) {
                                showMxNoLoginDialog = true
                            } else {
                                showLoginForm = true
                            }
                        },
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Avatar Circle
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222538))
                                .clickable {
                                    if (viewModel.isLoggedIn) {
                                        photoPickerLauncher.launch("image/*")
                                    } else if (viewModel.isMxPlayer) {
                                        showMxNoLoginDialog = true
                                    } else {
                                        showLoginForm = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val localAvatar = remember(user?.avatar, viewModel.isAniFam) {
                                if (viewModel.isAniFam) {
                                    val file = java.io.File(context.filesDir, "anifam_avatar.jpg")
                                    if (file.exists() && file.length() > 0) file else user?.avatar
                                } else {
                                    val file = java.io.File(context.filesDir, "moviebox_avatar.jpg")
                                    val legacy = java.io.File(context.filesDir, "avatar.jpg")
                                    if (file.exists() && file.length() > 0) file 
                                    else if (legacy.exists() && legacy.length() > 0) legacy 
                                    else user?.avatar
                                }
                            }
                            if (viewModel.isLoggedIn && (!user?.avatar.isNullOrEmpty() || (localAvatar is java.io.File && localAvatar.exists()))) {
                                AsyncImage(
                                    model = localAvatar,
                                    contentDescription = "Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = com.appmovie.util.AvatarManager.getSelectedAvatarRes(context)),
                                    contentDescription = "Default Avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        // Nickname and status
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (viewModel.isLoggedIn && !user?.nickname.isNullOrEmpty()) user!!.nickname else "Log in to your account",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            if (viewModel.isLoggedIn) {
                                Text(
                                    text = "ID: ${if (!user?.userId.isNullOrEmpty()) user!!.userId else "00000000"}",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            } else {
                                Text(
                                    text = "Sync history, favorites & settings",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        if (!viewModel.isLoggedIn) {
                            Button(
                                onClick = {
                                    if (viewModel.isMxPlayer) {
                                        showMxNoLoginDialog = true
                                    } else {
                                        showLoginForm = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Log In", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit Profile",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: MEDIA LIBRARY
                Text(
                    text = "MEDIA LIBRARY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                // Group 1: Media Library Card (Watch History + Watchlist)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Watch History Row
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToHistory() }
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = "Watch History",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Watch History",
                                                fontSize = 15.sp,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (groupedHistory.isNotEmpty()) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "${groupedHistory.size}",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (groupedHistory.isNotEmpty()) "${groupedHistory.size} recently watched" else "View your watch history and progress",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // History Posters Carousel
                            if (groupedHistory.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(groupedHistory.take(5)) { item ->
                                        Box(
                                            modifier = Modifier
                                                .width(96.dp)
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF222538))
                                                .clickable { onNavigateToHistory() }
                                        ) {
                                            AsyncImage(
                                                model = item.poster,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                                                            startY = 25f
                                                        )
                                                    )
                                            )
                                            Text(
                                                text = item.name,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // My Watchlist Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToWatchlist() }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = "My Watchlist",
                                    tint = CinematicRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "My Watchlist",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (favorites.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(CinematicRed.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "${favorites.size}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CinematicRed
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (favorites.isNotEmpty()) "${favorites.size} saved" else "View your saved movies & series",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: PREFERENCES
                Text(
                    text = "PREFERENCES",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )

                } // end legacy if (false)

                // Group 2: Content & Feed Preferences (Location + Manage Categories + Manage Providers)

                if (false) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Manage Providers Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showProviderDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(
                                        id = when {
                                            viewModel.isMusic -> R.drawable.ic_provider_music
                                            viewModel.isMxPlayer -> R.drawable.ic_ott_mxplayer
                                            viewModel.isCastle -> R.drawable.ic_provider_castle
                                            viewModel.isAniFam -> R.drawable.ic_provider_anifam
                                            else -> R.drawable.ic_provider_moviebox
                                        }
                                    ),
                                    contentDescription = "Active Provider",
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Manage Providers",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = when {
                                            viewModel.isMusic -> "Music"
                                            viewModel.isMxPlayer -> "MX Player"
                                            viewModel.isCastle -> "Castle"
                                            viewModel.isAniFam -> "AniFam"
                                            else -> "MovieBox"
                                        },
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (!viewModel.isMxPlayer) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        // Preferences: Watch Together (W2G) for AniFam, Location for MovieBox
                        if (viewModel.isAniFam) {
                            var showW2GScreen by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.loadPublicW2GRooms()
                                        showW2GScreen = true
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = "Watch Together",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Watch Together (W2G)",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Browse live rooms & join party",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            if (showW2GScreen) {
                                WatchTogetherHubDialog(
                                    viewModel = viewModel,
                                    onDismiss = { showW2GScreen = false }
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        } else if (false && viewModel.isMovieBox) {
                            // Location Selection Row (MovieBox only - hidden while MovieBox enforces IP-based region)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLocationDialog = true }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = "Location",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Location",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = when (viewModel.customCountryIso.lowercase()) {
                                                "us" -> "United States"
                                                "au" -> "Australia"
                                                "de" -> "Germany"
                                                "nl" -> "Netherlands"
                                                "fr" -> "France"
                                                "it" -> "Italy"
                                                "mx" -> "Mexico"
                                                "id" -> "Indonesia"
                                                "ph" -> "Philippines"
                                                "my" -> "Malaysia"
                                                "br" -> "Brazil"
                                                "ru" -> "Russia"
                                                "ke" -> "Kenya"
                                                "ng" -> "Nigeria"
                                                "ci" -> "Cote D'Ivoire"
                                                "dz" -> "Algeria"
                                                "pk" -> "Pakistan"
                                                "bd" -> "Bangladesh"
                                                else -> "India"
                                            },
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        if (!viewModel.isMxPlayer) {
                            // Manage Categories Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToManageCategories() }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.List,
                                        contentDescription = "Manage Categories",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Manage Categories",
                                            fontSize = 15.sp,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Add or remove Home Feed tabs",
                                            fontSize = 12.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Navigate",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.06f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }

                        // Download Preferences Row inside PREFERENCES
                        if (false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDownloadPrefsDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Download",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${viewModel.maxParallelDownloads} parallel • $storageLabel",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        }
                    }
                }
                } // end legacy Card before DownloadPrefsDialog

                        if (showDownloadPrefsDialog) {
                            fun formatFreeGb(dir: java.io.File?): String {
                                if (dir == null) return ""
                                return try {
                                    val stat = android.os.StatFs(dir.absolutePath)
                                    val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
                                    String.format("%.1f GB free", freeGb)
                                } catch (_: Exception) {
                                    ""
                                }
                            }
                            val internalDir = remember {
                                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                                    ?: context.filesDir
                            }
                            val internalFree = remember { formatFreeGb(internalDir) }
                            val sdFree = remember(sdCardDir) { formatFreeGb(sdCardDir) }

                            AlertDialog(
                                onDismissRequest = { showDownloadPrefsDialog = false },
                                containerColor = ObsidianCard,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Text(
                                        text = "Download Preferences",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        // Parallel Downloads
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CallSplit,
                                                contentDescription = "Parallel downloads",
                                                tint = TextPrimary,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .rotate(180f)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Parallel downloads",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Items downloaded in parallel",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Slider(
                                                value = viewModel.maxParallelDownloads.toFloat(),
                                                onValueChange = { viewModel.setParallelDownloads(it.toInt()) },
                                                valueRange = 1f..10f,
                                                steps = 8,
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = CinematicRed,
                                                    activeTrackColor = CinematicRed,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    activeTickColor = Color.White.copy(alpha = 0.5f),
                                                    inactiveTickColor = Color.White.copy(alpha = 0.2f)
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CinematicRed.copy(alpha = 0.16f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${viewModel.maxParallelDownloads}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )

                                        // Concurrent Connections
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MergeType,
                                                contentDescription = "Concurrent connections",
                                                tint = TextPrimary,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .rotate(180f)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = "Concurrent connections",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Connections per download",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Slider(
                                                value = viewModel.maxConcurrentConnections.toFloat(),
                                                onValueChange = { viewModel.setConcurrentConnections(it.toInt()) },
                                                valueRange = 1f..32f,
                                                steps = 30,
                                                modifier = Modifier.weight(1f),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = CinematicRed,
                                                    activeTrackColor = CinematicRed,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    activeTickColor = Color.White.copy(alpha = 0.4f),
                                                    inactiveTickColor = Color.White.copy(alpha = 0.15f)
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CinematicRed.copy(alpha = 0.16f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${viewModel.maxConcurrentConnections}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TextPrimary
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 8.dp)
                                        )

                                        // Download Location
                                        Text(
                                            text = "Download Location",
                                            fontSize = 13.sp,
                                            color = TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )

                                        val isPhoneSelected = downloadStorageMode != "sdcard" || sdCardDir == null
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isPhoneSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                .clickable {
                                                    downloadStorageMode = "internal"
                                                    downloadPrefs.downloadStorageMode = "internal"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isPhoneSelected,
                                                onClick = {
                                                    downloadStorageMode = "internal"
                                                    downloadPrefs.downloadStorageMode = "internal"
                                                },
                                                colors = RadioButtonDefaults.colors(
                                                    selectedColor = CinematicRed,
                                                    unselectedColor = TextSecondary
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    text = "Phone Storage",
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isPhoneSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                val sub = if (internalFree.isNotEmpty()) "Movies/MovieHub ($internalFree)" else "Movies/MovieHub"
                                                Text(sub, color = TextSecondary, fontSize = 11.sp)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))

                                        val isSdSelected = downloadStorageMode == "sdcard" && sdCardDir != null
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSdSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                .clickable(enabled = sdCardDir != null) {
                                                    downloadStorageMode = "sdcard"
                                                    downloadPrefs.downloadStorageMode = "sdcard"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = isSdSelected,
                                                enabled = sdCardDir != null,
                                                onClick = {
                                                    if (sdCardDir != null) {
                                                        downloadStorageMode = "sdcard"
                                                        downloadPrefs.downloadStorageMode = "sdcard"
                                                    }
                                                },
                                                colors = RadioButtonDefaults.colors(
                                                    selectedColor = CinematicRed,
                                                    unselectedColor = TextSecondary
                                                )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(
                                                    text = if (sdCardDir != null) "SD Card" else "SD Card (Not detected)",
                                                    color = if (sdCardDir != null) TextPrimary else TextSecondary.copy(alpha = 0.5f),
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSdSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                Text(
                                                    text = if (sdCardDir != null) {
                                                        if (sdFree.isNotEmpty()) "External SD ($sdFree)" else "External SD Storage"
                                                    } else {
                                                        "Insert an SD card to store downloads externally"
                                                    },
                                                    color = TextSecondary.copy(alpha = if (sdCardDir != null) 1f else 0.6f),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showDownloadPrefsDialog = false }) {
                                        Text("Done", color = CinematicRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            )
                        }

                        if (false) {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Player Preferences Row inside PREFERENCES
                        if (false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPlayerPrefsDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Player",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Player",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Skip Intro: ${if (skipIntroEnabled) "On" else "Off"} • $nextEpSummary",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        }
                        } // end legacy divider before PlayerPrefsDialog

                        if (showPlayerPrefsDialog) {
                            AlertDialog(
                                onDismissRequest = { showPlayerPrefsDialog = false },
                                containerColor = ObsidianCard,
                                shape = RoundedCornerShape(20.dp),
                                title = {
                                    Text(
                                        text = "Player Preferences",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        // Skip Intro Toggle
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (skipIntroEnabled) CinematicRed.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f))
                                                .clickable {
                                                    skipIntroEnabled = !skipIntroEnabled
                                                    downloadPrefs.skipIntroEnabled = skipIntroEnabled
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                                Text(
                                                    text = "Skip Intro Button",
                                                    fontSize = 14.sp,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Show Skip Intro on supported episodes",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                            Switch(
                                                checked = skipIntroEnabled,
                                                onCheckedChange = {
                                                    skipIntroEnabled = it
                                                    downloadPrefs.skipIntroEnabled = it
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.White,
                                                    checkedTrackColor = CinematicRed
                                                )
                                            )
                                        }

                                        HorizontalDivider(
                                            color = Color.White.copy(alpha = 0.08f),
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )

                                        Text(
                                            text = "Next Episode Button Timing",
                                            fontSize = 13.sp,
                                            color = TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )

                                        val timingOptions = listOf(
                                            Triple("ending_5m", "Ending 5 min", "Show during the last 5 minutes"),
                                            Triple("from_start", "From start", "Always show from the start of episode"),
                                            Triple("custom", "Custom", "Choose custom minutes before end")
                                        )

                                        timingOptions.forEach { (modeId, title, desc) ->
                                            val isSelected = nextEpTimingMode == modeId
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                                    .clickable {
                                                        nextEpTimingMode = modeId
                                                        downloadPrefs.nextEpisodeTimingMode = modeId
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(
                                                    selected = isSelected,
                                                    onClick = {
                                                        nextEpTimingMode = modeId
                                                        downloadPrefs.nextEpisodeTimingMode = modeId
                                                    },
                                                    colors = RadioButtonDefaults.colors(
                                                        selectedColor = CinematicRed,
                                                        unselectedColor = TextSecondary
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column {
                                                    Text(
                                                        text = title,
                                                        color = TextPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                    Text(desc, color = TextSecondary, fontSize = 11.sp)
                                                }
                                            }
                                        }

                                        if (nextEpTimingMode == "custom") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp, start = 8.dp, end = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Slider(
                                                    value = nextEpCustomMins.toFloat(),
                                                    onValueChange = {
                                                        val v = it.toInt()
                                                        nextEpCustomMins = v
                                                        downloadPrefs.nextEpisodeCustomMinutes = v
                                                    },
                                                    valueRange = 1f..15f,
                                                    steps = 13,
                                                    modifier = Modifier.weight(1f),
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = CinematicRed,
                                                        activeTrackColor = CinematicRed,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                                                    )
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(CinematicRed.copy(alpha = 0.16f))
                                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${nextEpCustomMins}m",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showPlayerPrefsDialog = false }) {
                                        Text("Done", color = CinematicRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            )
                        }

                if (false) {
                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: NETWORK
                Text(
                    text = "NETWORK",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )
                }

                val currentDohOption = com.appmovie.data.network.DohProviderOption.fromId(selectedDohId)
                val currentDohLabel = if (currentDohOption == com.appmovie.data.network.DohProviderOption.CUSTOM && customDohInput.isNotBlank()) {
                    "Custom (${customDohInput.removePrefix("https://").substringBefore("/")})"
                } else {
                    currentDohOption.displayName
                }

                if (showDohDialog) {
                    var tempSelectedId by remember { mutableStateOf(selectedDohId) }
                    var tempCustomUrl by remember { mutableStateOf(customDohInput) }
                    var isTestingDns by remember { mutableStateOf(false) }
                    var dnsSpeedResults by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
                    val dnsScope = rememberCoroutineScope()
                    val fastestDohId = remember(dnsSpeedResults) {
                        dnsSpeedResults
                            .filter { it.key != com.appmovie.data.preferences.PreferencesManager.DOH_OFF && it.value != null }
                            .minByOrNull { it.value!! }
                            ?.key
                    }

                    AlertDialog(
                        onDismissRequest = { showDohDialog = false },
                        containerColor = ObsidianCard,
                        shape = RoundedCornerShape(20.dp),
                        title = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "DNS over HTTPS",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                TextButton(
                                    enabled = !isTestingDns,
                                    onClick = {
                                        isTestingDns = true
                                        dnsScope.launch {
                                            val results = com.appmovie.data.network.AppDohDns.benchmarkProviders(tempCustomUrl)
                                            dnsSpeedResults = results
                                            val best = results
                                                .filter { it.key != com.appmovie.data.preferences.PreferencesManager.DOH_OFF && it.value != null }
                                                .minByOrNull { it.value!! }
                                                ?.key
                                            if (best != null) {
                                                tempSelectedId = best
                                            }
                                            isTestingDns = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    if (isTestingDns) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            color = CinematicRed,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Testing...", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Speed,
                                            contentDescription = "Test DNS Speed",
                                            tint = CinematicRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Test Speed", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Encrypts DNS queries for posters, metadata & streams.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                com.appmovie.data.network.DohProviderOption.entries.forEach { option ->
                                    val isSelected = tempSelectedId == option.id
                                    val hasResult = dnsSpeedResults.containsKey(option.id)
                                    val latencyMs = dnsSpeedResults[option.id]
                                    val isFastest = fastestDohId == option.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) CinematicRed.copy(alpha = 0.14f) else Color.Transparent)
                                            .clickable { tempSelectedId = option.id }
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { tempSelectedId = option.id },
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = CinematicRed,
                                                unselectedColor = TextSecondary
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = option.displayName,
                                                    color = TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                                if (isFastest) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "FASTEST",
                                                        color = Color(0xFF4CAF50),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .background(Color(0xFF4CAF50).copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = option.subtitle,
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (hasResult && !(option == com.appmovie.data.network.DohProviderOption.CUSTOM && tempCustomUrl.isBlank() && latencyMs == null)) {
                                            val badgeColor = when {
                                                latencyMs == null -> Color(0xFFEF5350)
                                                latencyMs <= 80L -> Color(0xFF4CAF50)
                                                latencyMs <= 180L -> Color(0xFFFFB74D)
                                                else -> Color(0xFFEF5350)
                                            }
                                            val badgeText = if (latencyMs != null) "${latencyMs} ms" else "Failed"
                                            Text(
                                                text = badgeText,
                                                color = badgeColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .background(badgeColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (tempSelectedId == com.appmovie.data.preferences.PreferencesManager.DOH_CUSTOM) {
                                    OutlinedTextField(
                                        value = tempCustomUrl,
                                        onValueChange = { tempCustomUrl = it },
                                        label = { Text("Custom DoH URL", color = TextSecondary, fontSize = 12.sp) },
                                        placeholder = { Text("https://dns.example.com/dns-query", color = TextSecondary.copy(alpha = 0.5f), fontSize = 12.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = CinematicRed,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                            cursorColor = CinematicRed
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val trimmedUrl = tempCustomUrl.trim()
                                    if (tempSelectedId == com.appmovie.data.preferences.PreferencesManager.DOH_CUSTOM && !trimmedUrl.startsWith("https://", ignoreCase = true)) {
                                        android.widget.Toast.makeText(context, "Enter a valid https:// DoH URL", android.widget.Toast.LENGTH_SHORT).show()
                                        return@TextButton
                                    }
                                    prefs.dohProvider = tempSelectedId
                                    prefs.dohCustomUrl = trimmedUrl
                                    com.appmovie.data.network.AppDohDns.reload(prefs)
                                    selectedDohId = tempSelectedId
                                    customDohInput = trimmedUrl
                                    showDohDialog = false
                                }
                            ) {
                                Text("Save", color = CinematicRed, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDohDialog = false }) {
                                Text("Cancel", color = TextSecondary)
                            }
                        }
                    )
                }

                if (false) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDohDialog = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dns,
                            contentDescription = "DNS over HTTPS",
                            tint = CinematicRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DNS over HTTPS (DoH)",
                                fontSize = 15.sp,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = currentDohLabel,
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Select DNS",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section Label: ABOUT
                Text(
                    text = "ABOUT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary.copy(alpha = 0.8f),
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                )
                }

                if (showAboutDialog) {
                    val aboutVersion = remember {
                        try {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.10"
                        } catch (_: Exception) { "4.10" }
                    }
                    AlertDialog(
                        onDismissRequest = { showAboutDialog = false },
                        containerColor = ObsidianCard,
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_moviehub_logo),
                                    contentDescription = "Movie Hub",
                                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Movie Hub", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Text("v$aboutVersion", color = CinematicRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "A modern entertainment application for discovering and watching movies and TV series.",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Developer", color = TextSecondary, fontSize = 13.sp)
                                    Text("AYUSH", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Package", color = TextSecondary, fontSize = 13.sp)
                                    Text("com.appmovie", color = TextPrimary, fontSize = 12.sp)
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showAboutDialog = false }) {
                                Text("Close", color = CinematicRed, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showAboutDialog = false
                                showLicensesDialog = true
                            }) {
                                Text("Acknowledgements", color = TextSecondary)
                            }
                        }
                    )
                }

                if (showLicensesDialog) {
                    AlertDialog(
                        onDismissRequest = { showLicensesDialog = false },
                        containerColor = ObsidianCard,
                        title = {
                            Text("Open-Source Acknowledgements", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Movie Hub is built with open-source libraries and upstream components:",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "• Jetpack Compose & Material 3 (Apache 2.0)\n" +
                                        "• AndroidX Media3 / ExoPlayer (Apache 2.0)\n" +
                                        "• AndroidX Room & WorkManager (Apache 2.0)\n" +
                                        "• Retrofit, OkHttp & Moshi (Apache 2.0)\n" +
                                        "• Coil Image Loading (Apache 2.0)\n" +
                                        "• Original upstream AnyFilm MIT License: Copyright (c) 2026 solo12345689 (AnyFilm)",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showLicensesDialog = false }) {
                                Text("OK", color = CinematicRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                if (false) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {

                        // About Movie Hub Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAboutDialog = true }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = "About Movie Hub",
                                    tint = CinematicRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "About Movie Hub",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Developer: AYUSH • Open-source credits",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Navigate",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.06f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )

                        // Check for Updates Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !viewModel.isCheckingUpdate) {
                                    viewModel.checkForUpdates(isManualCheck = true) { hasUpdate, message ->
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = "Check for Updates",
                                    tint = CinematicRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Check for Updates",
                                        fontSize = 15.sp,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val appVersion = remember {
                                        try {
                                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "4.8"
                                        } catch (e: Exception) { "4.8" }
                                    }
                                    Text(
                                        text = if (viewModel.isCheckingUpdate) "Checking latest version..." else "Current: v$appVersion",
                                        fontSize = 12.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                            if (viewModel.isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = CinematicRed,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Check",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                } // end legacy About if (false)
                if (showProviderDialog) {
                    AlertDialog(
                        onDismissRequest = { showProviderDialog = false },
                        title = { Text("Select Provider", color = TextPrimary, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                val providers = listOf(
                                    Triple(com.appmovie.data.preferences.PreferencesManager.PROVIDER_MOVIEBOX, "MovieBox", R.drawable.ic_provider_moviebox),
                                    Triple(com.appmovie.data.preferences.PreferencesManager.PROVIDER_ANIFAM, "AniFam", R.drawable.ic_provider_anifam),
                                    Triple(com.appmovie.data.preferences.PreferencesManager.PROVIDER_CASTLE, "Castle", R.drawable.ic_provider_castle),
                                    Triple(com.appmovie.data.preferences.PreferencesManager.PROVIDER_MUSIC, "Music", R.drawable.ic_provider_music)
                                )
                                providers.forEach { prov ->
                                    val isSelected = viewModel.activeProvider == prov.first
                                    val isMovieBox = prov.first == com.appmovie.data.preferences.PreferencesManager.PROVIDER_MOVIEBOX
                                    val isUnlocked = isMovieBox || viewModel.refreshPremiumUnlockStatus()

                                    val onSelect = {
                                        if (isUnlocked) {
                                            viewModel.switchProvider(prov.first)
                                            showProviderDialog = false
                                        } else {
                                            viewModel.pendingProviderSwitch = prov.first
                                            viewModel.showSupportDialog = true
                                            showProviderDialog = false
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) CinematicRed.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.04f))
                                            .clickable { onSelect() }
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Image(
                                                painter = painterResource(id = prov.third),
                                                contentDescription = prov.second,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column {
                                                Text(
                                                    text = prov.second,
                                                    color = TextPrimary,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (!isMovieBox && viewModel.remoteAdsEnabled) {
                                                    if (isUnlocked) {
                                                        Text(
                                                            text = "Unlocked (${viewModel.getRemainingUnlockTimeFormatted()})",
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF4CAF50),
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    } else {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Lock,
                                                                contentDescription = "Locked",
                                                                tint = TextSecondary,
                                                                modifier = Modifier.size(11.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(3.dp))
                                                            Text(
                                                                text = "12h Pass (Free)",
                                                                fontSize = 11.sp,
                                                                color = TextSecondary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { onSelect() },
                                            colors = RadioButtonDefaults.colors(selectedColor = CinematicRed)
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {},
                        containerColor = ObsidianCard
                    )
                }

                if (showLocationDialog) {
                    AlertDialog(
                        onDismissRequest = { showLocationDialog = false },
                        title = { Text("Select Region", color = TextPrimary, fontWeight = FontWeight.Bold) },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                val regions = listOf(
                                    Triple("40401", "in", "India"),
                                    Triple("90101", "us", "United States"),
                                    Triple("50501", "au", "Australia"),
                                    Triple("26201", "de", "Germany"),
                                    Triple("20408", "nl", "Netherlands"),
                                    Triple("20801", "fr", "France"),
                                    Triple("22201", "it", "Italy"),
                                    Triple("334020", "mx", "Mexico"),
                                    Triple("51010", "id", "Indonesia"),
                                    Triple("51502", "ph", "Philippines"),
                                    Triple("50212", "my", "Malaysia"),
                                    Triple("72402", "br", "Brazil"),
                                    Triple("25001", "ru", "Russia"),
                                    Triple("63902", "ke", "Kenya"),
                                    Triple("62120", "ng", "Nigeria"),
                                    Triple("61203", "ci", "Cote D'Ivoire"),
                                    Triple("60301", "dz", "Algeria"),
                                    Triple("41001", "pk", "Pakistan"),
                                    Triple("47001", "bd", "Bangladesh")
                                )
                                regions.forEach { reg ->
                                    val isSelected = viewModel.customMcc == reg.first && viewModel.customCountryIso == reg.second
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.applyCustomSandbox(reg.first, reg.second)
                                                showLocationDialog = false
                                            }
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = {
                                                viewModel.applyCustomSandbox(reg.first, reg.second)
                                                showLocationDialog = false
                                            },
                                            colors = RadioButtonDefaults.colors(selectedColor = CinematicRed)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(reg.third, color = TextPrimary, fontSize = 16.sp)
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showLocationDialog = false }) {
                                Text("Close", color = TextSecondary)
                            }
                        },
                        containerColor = ObsidianCard
                    )
                }


                Spacer(modifier = Modifier.height(28.dp))

                // Sign Out Button (if logged in)
                if (viewModel.isLoggedIn) {
                    Button(
                        onClick = {
                            viewModel.logoutUser {
                                Toast.makeText(context, "Logged out successfully", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .align(Alignment.CenterHorizontally)
                            .height(48.dp)
                            .testTag("logout_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Filled.ExitToApp, contentDescription = "Log Out")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                Spacer(modifier = Modifier.height(80.dp))
            }
        } else {
            AuthSheet(viewModel = viewModel, onDismiss = { showLoginForm = false })
        }
    }
}

@Composable
fun WatchTogetherHubDialog(
    viewModel: MovieViewModel,
    onDismiss: () -> Unit
) {
    var showJoinCodeDialog by remember { mutableStateOf(false) }
    var showAuthSheet by remember { mutableStateOf(false) }
    var inputCode by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf<String?>(null) }
    var isJoining by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(viewModel.isLoggedIn) {
        if (viewModel.isLoggedIn) {
            showAuthSheet = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ObsidianDark
        ) {
            Scaffold(
                containerColor = ObsidianDark,
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Watch Together",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Live anime parties",
                                    fontSize = 12.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        // '+' Button requested by user to enter room code!
                        IconButton(
                            onClick = {
                                if (!viewModel.isLoggedIn) {
                                    showAuthSheet = true
                                    return@IconButton
                                }
                                inputCode = ""
                                joinError = null
                                showJoinCodeDialog = true
                            },
                            modifier = Modifier
                                .background(CinematicRed, CircleShape)
                                .size(40.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add Room Code", tint = Color.White)
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    if (viewModel.isLoadingW2GRooms) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CinematicRed)
                        }
                    } else if (viewModel.w2gPublicRooms.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.Groups,
                                contentDescription = null,
                                tint = TextSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No Public Rooms Streaming",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tap the + button above to join with a code, or create your own room from the watch page!",
                                fontSize = 13.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Text(
                                    text = "PUBLIC LIVE ROOMS (${viewModel.w2gPublicRooms.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary.copy(alpha = 0.8f),
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            items(viewModel.w2gPublicRooms, key = { it.public_id }) { room ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!viewModel.isLoggedIn) {
                                                showAuthSheet = true
                                                return@clickable
                                            }
                                            viewModel.joinW2GRoomByCode(
                                                code = room.public_id,
                                                onSuccess = { onDismiss() },
                                                onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
                                            )
                                        },
                                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val posterUrl = room.anime?.fullPosterUrl ?: ""
                                        AsyncImage(
                                            model = posterUrl,
                                            contentDescription = room.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 60.dp, height = 85.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )

                                        Spacer(modifier = Modifier.width(14.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = room.anime?.displayName ?: room.name ?: "Anime Room",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Spacer(modifier = Modifier.height(4.dp))

                                            Text(
                                                text = "Episode ${room.episode?.episodeNumber ?: 1} • Host: ${room.host?.name ?: "Host"}",
                                                fontSize = 12.sp,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Spacer(modifier = Modifier.height(8.dp))

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    color = CinematicRed.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "🔴 LIVE",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = CinematicRed,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Surface(
                                                    color = Color.White.copy(alpha = 0.1f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = (room.track ?: "SUB").uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextPrimary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "👥 ${room.members ?: 1}",
                                                    fontSize = 11.sp,
                                                    color = TextSecondary
                                                )
                                            }
                                        }

                                        Icon(
                                            Icons.Filled.ChevronRight,
                                            contentDescription = "Join",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showJoinCodeDialog) {
                        AlertDialog(
                            onDismissRequest = { showJoinCodeDialog = false },
                            containerColor = ObsidianCard,
                            title = {
                                Text(
                                    text = "Join Watch Party",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                            },
                            text = {
                                Column {
                                    Text(
                                        text = "Enter your friend's 12-character room code:",
                                        color = TextSecondary,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = inputCode,
                                        onValueChange = { inputCode = it },
                                        placeholder = { Text("e.g. xnqlrpw9x1aa", color = TextSecondary.copy(alpha = 0.5f)) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = CinematicRed,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (joinError != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(text = joinError!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val code = inputCode.trim()
                                        if (code.isEmpty()) {
                                            joinError = "Please enter room code"
                                            return@Button
                                        }
                                        isJoining = true
                                        viewModel.joinW2GRoomByCode(
                                            code = code,
                                            onSuccess = {
                                                isJoining = false
                                                showJoinCodeDialog = false
                                                onDismiss()
                                            },
                                            onError = { err ->
                                                isJoining = false
                                                joinError = err
                                            }
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinematicRed),
                                    enabled = !isJoining
                                ) {
                                    if (isJoining) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                                    } else {
                                        Text("Join", fontWeight = FontWeight.Bold)
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showJoinCodeDialog = false }) {
                                    Text("Cancel", color = TextSecondary)
                                }
                            }
                        )
                    }

                    if (showAuthSheet) {
                        Dialog(
                            onDismissRequest = { showAuthSheet = false },
                            properties = DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = ObsidianDark
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(16.dp)
                                ) {
                                    AuthSheet(
                                        viewModel = viewModel,
                                        onDismiss = { showAuthSheet = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

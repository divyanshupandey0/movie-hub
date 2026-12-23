package com.appmovie.ui.screens

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appmovie.data.model.MovieSubject
import com.appmovie.ui.components.EmptyLibraryState
import com.appmovie.ui.components.LibraryTabRow
import com.appmovie.ui.components.MoviePosterCard
import com.appmovie.ui.theme.*
import com.appmovie.ui.viewmodel.MovieViewModel
import org.json.JSONArray
import org.json.JSONObject

data class UserPlaylistItem(
    val id: String,
    val name: String,
    val poster: String,
    val isTvShow: Boolean
)

data class UserPlaylist(
    val id: String,
    val title: String,
    val items: List<UserPlaylistItem>
)

internal object PlaylistLocalStore {
    private const val PREFS = "moviehub_playlists_prefs"
    private const val KEY = "playlists_json"

    fun load(context: Context): List<UserPlaylist> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = (0 until itemsArr.length()).map { j ->
                    val itObj = itemsArr.getJSONObject(j)
                    UserPlaylistItem(
                        id = itObj.optString("id"),
                        name = itObj.optString("name"),
                        poster = itObj.optString("poster"),
                        isTvShow = itObj.optBoolean("isTvShow", false)
                    )
                }
                UserPlaylist(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    items = items
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val obj = JSONObject()
            obj.put("id", pl.id)
            obj.put("title", pl.title)
            val itemsArr = JSONArray()
            pl.items.forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("name", item.name)
                        put("poster", item.poster)
                        put("isTvShow", item.isTvShow)
                    }
                )
            }
            obj.put("items", itemsArr)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, arr.toString())
            .apply()
    }
}

@Composable
fun LibraryHubScreen(
    viewModel: MovieViewModel,
    initialTab: Int = 1,
    onExploreTitles: () -> Unit
) {
    val context = LocalContext.current
    val favorites by viewModel.favoritesList.collectAsState()
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = remember { listOf("Downloads", "Saved", "Playlists") }

    var playlists by remember { mutableStateOf(PlaylistLocalStore.load(context)) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshWatchlist()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
    ) {
        // Header
        Text(
            text = "Library",
            color = TextWhite,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
        )

        // Tab Navigation: Downloads | Saved | Playlists
        LibraryTabRow(
            tabs = tabs,
            selectedIndex = selectedTab,
            onSelectTab = { selectedTab = it }
        )

        HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)

        Crossfade(
            targetState = selectedTab,
            modifier = Modifier.fillMaxSize(),
            label = "library_tab_crossfade"
        ) { tabIndex ->
            when (tabIndex) {
                // Tab 0: Downloads (reuses existing full DownloadScreen)
                0 -> {
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp)) {
                        DownloadScreen(viewModel = viewModel)
                    }
                }

                // Tab 1: Saved (Watchlist)
                1 -> {
                    if (favorites.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyLibraryState(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "Your library is empty",
                                subtitle = "Save movies and series to build your collection.",
                                buttonText = "Explore titles",
                                onActionClick = onExploreTitles
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(favorites, key = { it.id }) { movie ->
                                val subjectId = if (viewModel.isAniFam) {
                                    if (movie.id.startsWith("anifam_")) movie.id else "anifam_${movie.id}"
                                } else {
                                    movie.id
                                }
                                val subject = MovieSubject(
                                    id = subjectId,
                                    name = movie.name,
                                    poster = movie.poster,
                                    isTvShow = movie.isTvShow,
                                    rating = movie.rating,
                                    year = movie.year
                                )
                                MoviePosterCard(
                                    movie = subject,
                                    onClick = { viewModel.selectSubject(subject) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Tab 2: Playlists
                else -> {
                    val openedPlaylist = playlists.firstOrNull { it.id == openedPlaylistId }
                    if (openedPlaylist != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { openedPlaylistId = null }) {
                                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextWhite)
                                    }
                                    Text(
                                        text = openedPlaylist.title,
                                        color = TextWhite,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(onClick = {
                                    val updated = playlists.filterNot { it.id == openedPlaylist.id }
                                    playlists = updated
                                    PlaylistLocalStore.save(context, updated)
                                    openedPlaylistId = null
                                }) {
                                    Text("Delete", color = TextWhite.copy(alpha = 0.78f), fontSize = 13.sp)
                                }
                            }

                            if (openedPlaylist.items.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(bottom = 100.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyLibraryState(
                                        icon = Icons.Outlined.PlaylistPlay,
                                        title = "Playlist is empty",
                                        subtitle = "Explore titles and add your favorites here.",
                                        buttonText = "Explore titles",
                                        onActionClick = onExploreTitles
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = 104.dp)
                                ) {
                                    items(openedPlaylist.items, key = { it.id }) { item ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(CardDark)
                                                .border(1.dp, SubtleDivider, RoundedCornerShape(12.dp))
                                                .clickable {
                                                    viewModel.selectSubject(
                                                        MovieSubject(
                                                            id = item.id,
                                                            name = item.name,
                                                            poster = item.poster,
                                                            isTvShow = item.isTvShow
                                                        )
                                                    )
                                                }
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = item.poster,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(width = 48.dp, height = 68.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = item.name,
                                                color = TextWhite,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(onClick = {
                                                val updated = playlists.map { pl ->
                                                    if (pl.id == openedPlaylist.id) {
                                                        pl.copy(items = pl.items.filterNot { it.id == item.id })
                                                    } else pl
                                                }
                                                playlists = updated
                                                PlaylistLocalStore.save(context, updated)
                                            }) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove", tint = TextGrey)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    newPlaylistName = ""
                                    showCreatePlaylistDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CardDark,
                                    contentColor = TextWhite
                                ),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Create playlist", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            if (playlists.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(bottom = 100.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmptyLibraryState(
                                        icon = Icons.Outlined.PlaylistPlay,
                                        title = "No playlists yet",
                                        subtitle = "Group your favorite movies and series into custom playlists.",
                                        buttonText = "Create playlist",
                                        onActionClick = { showCreatePlaylistDialog = true }
                                    )
                                }
                            } else {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(bottom = 104.dp)
                                ) {
                                    items(playlists, key = { it.id }) { pl ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(CardDark)
                                                .border(1.dp, SubtleDivider, RoundedCornerShape(14.dp))
                                                .clickable { openedPlaylistId = pl.id }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF18181D)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                val art = pl.items.firstOrNull()?.poster
                                                if (!art.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = art,
                                                        contentDescription = pl.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PlaylistPlay,
                                                        contentDescription = null,
                                                        tint = TextWhite,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pl.title,
                                                    color = TextWhite,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = "${pl.items.size} saved titles",
                                                    color = TextGrey,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Filled.ChevronRight,
                                                contentDescription = null,
                                                tint = TextGrey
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
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = CardDark,
            title = { Text("New Playlist", color = TextWhite, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("e.g. Weekend Watch", color = TextGrey) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite,
                        focusedBorderColor = TextWhite,
                        unfocusedBorderColor = CardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = newPlaylistName.trim()
                        if (title.isNotEmpty()) {
                            val newPl = UserPlaylist(
                                id = "pl_${System.currentTimeMillis()}",
                                title = title,
                                items = favorites.take(3).map {
                                    UserPlaylistItem(it.id, it.name, it.poster, it.isTvShow)
                                }
                            )
                            val updated = listOf(newPl) + playlists
                            playlists = updated
                            PlaylistLocalStore.save(context, updated)
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TextWhite,
                        contentColor = PureBlack
                    )
                ) {
                    Text("Create", color = PureBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = TextGrey)
                }
            }
        )
    }
}

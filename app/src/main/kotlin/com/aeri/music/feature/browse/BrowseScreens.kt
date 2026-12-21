package com.aeri.music.feature.browse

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.aeri.music.DetailUiState
import com.aeri.music.ExploreUiState
import com.aeri.music.HomeUiState
import com.aeri.music.LibraryUiState
import com.aeri.music.SearchUiState
import com.aeri.music.core.database.DownloadedTrack
import com.aeri.music.core.database.ListeningStats
import com.aeri.music.core.designsystem.DanzyBrandLogo
import com.aeri.music.core.designsystem.DanzyHeroBanner
import com.aeri.music.core.designsystem.LocalAeriVisuals
import com.aeri.music.core.designsystem.LocalDanzyStrings
import com.aeri.music.core.downloads.DownloadTaskState
import com.aeri.music.core.model.GoogleSession
import java.io.File
import com.aeri.music.core.model.ShelfKind
import com.aeri.music.core.model.Target
import com.aeri.music.core.model.Track
import com.aeri.music.core.vault.UserSettings
import com.aeri.music.feature.components.ErrorRetryBox
import com.aeri.music.feature.components.MusicCardItem
import com.aeri.music.feature.components.ShelfSection
import com.aeri.music.feature.components.TrackRowItem

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    settings: UserSettings,
    currentTrack: Track?,
    downloadsCount: Int,
    onSelectChip: (String?) -> Unit,
    onRefresh: () -> Unit,
    onOpenThemes: () -> Unit,
    onCustomizeBanner: () -> Unit,
    onOpenOfflineLibrary: () -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onOpenTarget: (Target) -> Unit,
    onPlayTrackFromShelf: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
    val currentTrackId = currentTrack?.id

    val filteredShelves = if (settings.hideExplicit) {
        uiState.page.shelves.mapNotNull { shelf ->
            when (val k = shelf.kind) {
                is ShelfKind.Songs -> {
                    val kept = k.tracks.filterNot { it.explicit }
                    if (kept.isEmpty()) null else shelf.copy(kind = k.copy(tracks = kept))
                }
                is ShelfKind.Cards -> shelf
            }
        }
    } else uiState.page.shelves

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header brand bar with custom Danzy / YouTube Music logo
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DanzyBrandLogo(
                        style = settings.logoStyle,
                        size = 36.dp,
                        accent = visuals.accent,
                    )
                    Column {
                        Text("D'Music", color = visuals.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${visuals.preset.name}", color = visuals.textDim, fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onOpenThemes) {
                        Icon(Icons.Rounded.Palette, "Themes", tint = visuals.text)
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, "Refresh", tint = visuals.text)
                    }
                }
            }
        }

        // Customizable Hero Banner
        item(key = "hero_banner") {
            DanzyHeroBanner(
                style = settings.bannerStyle,
                customImagePath = settings.customBannerPath,
                artworkUrl = currentTrack?.bestThumbUrl(720),
                title = currentTrack?.title ?: "D'Music",
                subtitle = currentTrack?.artistLine ?: "${strings.karaokeMode} • 30 Themes • $downloadsCount Offline",
                onCustomizeClick = onCustomizeBanner,
            )
        }

        // Offline Mode Quick Banner
        if (settings.offlineMode) {
            item(key = "offline_banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = visuals.accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.CloudOff, null, tint = visuals.accent)
                            Column {
                                Text(strings.offlineMode, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("$downloadsCount ${strings.offlineDownloads.lowercase()}", color = visuals.textDim, fontSize = 11.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = onOpenOfflineLibrary,
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(strings.library, color = Color.White, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onToggleOfflineMode(false) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("Online", color = visuals.text, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Mood chips row
        if (uiState.page.chips.isNotEmpty()) {
            item(key = "chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uiState.page.chips, key = { it.title }) { chip ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (chip.selected) visuals.accent else visuals.surfaceElevated.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectChip(chip.params) },
                        ) {
                            Text(
                                text = chip.title,
                                color = if (chip.selected) Color.White else visuals.text,
                                fontSize = 13.sp,
                                fontWeight = if (chip.selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        if (uiState.loading && filteredShelves.isEmpty()) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = visuals.accent)
                }
            }
        } else if (uiState.error != null && filteredShelves.isEmpty()) {
            item(key = "error") {
                ErrorRetryBox(uiState.error, onRetry = onRefresh)
            }
        } else {
            itemsIndexed(
                items = filteredShelves,
                key = { idx, s -> "${idx}_${s.title}" },
                contentType = { _, _ -> "shelf" },
            ) { _, shelf ->
                ShelfSection(
                    shelf = shelf,
                    currentTrackId = currentTrackId,
                    onOpenTarget = onOpenTarget,
                    onPlayTrackFromShelf = onPlayTrackFromShelf,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onDownloadTrack = onDownloadTrack,
                )
            }
        }
    }
}

@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    currentTrackId: String?,
    onRefresh: () -> Unit,
    onOpenTarget: (Target) -> Unit,
    onPlayTrackFromList: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(key = "title") {
            Text(
                text = strings.explore,
                color = visuals.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        if (uiState.loading && uiState.newAlbums.isEmpty() && uiState.charts.topSongs.isEmpty()) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = visuals.accent)
                }
            }
        } else if (uiState.error != null && uiState.newAlbums.isEmpty() && uiState.charts.topSongs.isEmpty()) {
            item(key = "error") {
                ErrorRetryBox(uiState.error, onRetry = onRefresh)
            }
        }

        if (uiState.newAlbums.isNotEmpty()) {
            item(key = "new_albums") {
                Column {
                    Text(
                        "New Albums & Singles",
                        color = visuals.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.newAlbums, key = { "${it.title}_${it.target.hashCode()}" }) { card ->
                            MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                        }
                    }
                }
            }
        }

        if (uiState.charts.topSongs.isNotEmpty()) {
            item(key = "top_songs_hdr") {
                Text(
                    "Top Songs",
                    color = visuals.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            itemsIndexed(
                items = uiState.charts.topSongs.take(15),
                key = { idx, t -> "chart_${idx}_${t.id}" },
            ) { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    indexNumber = idx + 1,
                    onClick = { onPlayTrackFromList(track, uiState.charts.topSongs) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onDownload = { onDownloadTrack(track) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }

        if (uiState.charts.playlists.isNotEmpty()) {
            item(key = "chart_playlists") {
                Column {
                    Text(
                        "Chart Playlists",
                        color = visuals.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(uiState.charts.playlists, key = { "${it.title}_${it.target.hashCode()}" }) { card ->
                            MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    searchHistory: List<String> = emptyList(),
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onDeleteHistoryItem: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onOpenTarget: (Target) -> Unit,
    onPlayTrackFromList: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text(strings.searchHint, color = visuals.textDim) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim) },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, "Clear", tint = visuals.textDim)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(visuals.preset.searchRadiusDp.coerceIn(10f, 28f).dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = visuals.surfaceElevated,
                unfocusedContainerColor = visuals.surface,
                focusedBorderColor = visuals.accent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = visuals.text,
                unfocusedTextColor = visuals.text,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                dismissKeyboard()
                onSubmitSearch(uiState.query)
            }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 20.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.loading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = visuals.accent)
                    }
                }
            }

            // Recent Search History when search bar is empty
            if (uiState.query.isBlank() && uiState.songs.isEmpty() && searchHistory.isNotEmpty()) {
                item(key = "search_history_hdr") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Riwayat pencarian",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Hapus semua",
                            color = visuals.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearHistory)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                items(searchHistory, key = { "hist_$it" }) { pastQuery ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                dismissKeyboard()
                                onSubmitSearch(pastQuery)
                            }
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.History, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = pastQuery,
                            color = visuals.text,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onDeleteHistoryItem(pastQuery) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textFaint, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (uiState.songs.isEmpty() && uiState.suggestions.isNotEmpty()) {
                items(uiState.suggestions, key = { it.text }) { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                dismissKeyboard()
                                onSubmitSearch(sug.text)
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                        Text(sug.text, color = visuals.text, fontSize = 14.sp)
                    }
                }
            }

            uiState.lead.top?.let { top ->
                item(key = "top_result") {
                    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                        Text("Top Result", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = visuals.surfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    dismissKeyboard()
                                    onOpenTarget(top.target)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = top.bestThumbUrl(240),
                                    contentDescription = top.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(if (top.round) CircleShape else RoundedCornerShape(10.dp)),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(top.title, color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(top.subtitle, color = visuals.textDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.songs.isNotEmpty()) {
                item(key = "songs_hdr") {
                    Text(
                        "Songs",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                items(uiState.songs, key = { "song_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        onClick = {
                            dismissKeyboard()
                            onPlayTrackFromList(track, uiState.songs)
                        },
                        onPlayNext = {
                            dismissKeyboard()
                            onPlayNext(track)
                        },
                        onAddToQueue = {
                            dismissKeyboard()
                            onAddToQueue(track)
                        },
                        onDownload = {
                            dismissKeyboard()
                            onDownloadTrack(track)
                        },
                    )
                }
            }

            if (uiState.albums.isNotEmpty()) {
                item(key = "albums_row") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text("Albums", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            items(uiState.albums, key = { "alb_${it.title}_${it.target.hashCode()}" }) { card ->
                                MusicCardItem(card = card, onClick = {
                                    dismissKeyboard()
                                    onOpenTarget(card.target)
                                })
                            }
                        }
                    }
                }
            }

            if (uiState.artists.isNotEmpty()) {
                item(key = "artists_row") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text("Artists", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            items(uiState.artists, key = { "art_${it.title}_${it.target.hashCode()}" }) { card ->
                                MusicCardItem(card = card, onClick = {
                                    dismissKeyboard()
                                    onOpenTarget(card.target)
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class OfflineSort(val label: String) {
    Recent("Terbaru"),
    Title("Judul A-Z"),
    Artist("Artis"),
    Size("Ukuran"),
}

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    session: GoogleSession?,
    downloads: List<DownloadedTrack>,
    activeDownloads: Map<String, DownloadTaskState>,
    syncingOfflineLyrics: Boolean,
    stats: ListeningStats,
    offlineMode: Boolean,
    currentTrackId: String?,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSyncOfflineLyrics: (String?) -> Unit,
    onDismissDownloadTask: (String) -> Unit,
    onDeleteAllDownloads: () -> Unit,
    onOpenSignIn: () -> Unit,
    onRefresh: () -> Unit,
    onOpenTarget: (Target) -> Unit,
    onPlayOfflineTrack: (Track, List<Track>) -> Unit,
    onDeleteDownload: (String) -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
    var offlineQuery by remember { mutableStateOf("") }
    var offlineSort by remember { mutableStateOf(OfflineSort.Recent) }
    var confirmDeleteAll by remember { mutableStateOf(false) }

    val totalMb = remember(downloads) { downloads.sumOf { it.sizeBytes } / (1024f * 1024f) }
    val withLyricsCount = remember(downloads) {
        downloads.count { it.lyricsPath?.let { p -> File(p).exists() } == true }
    }
    val visibleDownloads = remember(downloads, offlineQuery, offlineSort) {
        val q = offlineQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) downloads else downloads.filter {
            it.track.title.lowercase().contains(q) || it.track.artistLine.lowercase().contains(q)
        }
        when (offlineSort) {
            OfflineSort.Recent -> filtered.sortedByDescending { it.downloadedAtMs }
            OfflineSort.Title -> filtered.sortedBy { it.track.title.lowercase() }
            OfflineSort.Artist -> filtered.sortedBy { it.track.artistLine.lowercase() }
            OfflineSort.Size -> filtered.sortedByDescending { it.sizeBytes }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "title") {
            Text(strings.library, color = visuals.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        // Complete Offline Music Manager Control Card
        item(key = "offline_mode_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (offlineMode) visuals.accent.copy(alpha = 0.16f) else visuals.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.CloudOff, null, tint = visuals.accent, modifier = Modifier.size(22.dp))
                            Column {
                                Text(strings.offlineMode, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${downloads.size} lagu • ${"%.1f".format(totalMb)} MB • $withLyricsCount lirik offline",
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Switch(
                            checked = offlineMode,
                            onCheckedChange = onToggleOfflineMode,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                        )
                    }
                    if (downloads.isNotEmpty()) {
                        val allOffline = visibleDownloads.map { it.track }.ifEmpty { downloads.map { it.track } }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onPlayOfflineTrack(allOffline.first(), allOffline) },
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${strings.playAll} Offline", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shuf = allOffline.shuffled()
                                    onPlayOfflineTrack(shuf.first(), shuf)
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = visuals.text, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.shuffle, color = visuals.text, fontSize = 12.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onSyncOfflineLyrics(null) },
                                enabled = !syncingOfflineLyrics && !offlineMode,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                if (syncingOfflineLyrics) {
                                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Rounded.Sync, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (syncingOfflineLyrics) "Menyinkronkan..." else "Sync Lirik Offline",
                                    color = visuals.text,
                                    fontSize = 11.sp,
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmDeleteAll = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, null, tint = Color(0xFFFF6B7A), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus Semua", color = Color(0xFFFF6B7A), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // Active Download Tasks Queue
        if (activeDownloads.isNotEmpty()) {
            item(key = "active_downloads") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = visuals.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Sedang Mengunduh (${activeDownloads.size})", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        activeDownloads.values.forEach { task ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(task.title, color = visuals.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (task.failed) {
                                        TextButton(onClick = { onDismissDownloadTask(task.videoId) }) {
                                            Text("Tutup", color = Color(0xFFFF6B7A), fontSize = 11.sp)
                                        }
                                    } else {
                                        Text("${(task.progress * 100).toInt()}%", color = visuals.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (task.failed) {
                                    Text(task.error ?: "Unduhan gagal", color = Color(0xFFFF8A80), fontSize = 11.sp)
                                } else {
                                    LinearProgressIndicator(
                                        progress = { task.progress },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                        color = visuals.accent,
                                        trackColor = visuals.surfaceElevated,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Listening Stats Summary Card (100% local SQLite)
        item(key = "stats_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = visuals.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BarChart, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                        Text(strings.listeningStats, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("${stats.totalPlays}", color = visuals.accent, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Played tracks", color = visuals.textDim, fontSize = 11.sp)
                        }
                        Column {
                            val mins = stats.totalHeardMs / 60_000L
                            val timeStr = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
                            Text(timeStr, color = visuals.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Time listened", color = visuals.textDim, fontSize = 11.sp)
                        }
                        Column {
                            Text("${downloads.size}", color = Color(0xFF69F0AE), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Offline songs", color = visuals.textDim, fontSize = 11.sp)
                        }
                    }
                    if (stats.topSongs.isNotEmpty()) {
                        Text("Top Songs", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        stats.topSongs.take(5).forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { s.track?.let { t -> onPlayOfflineTrack(t, stats.topSongs.mapNotNull { it.track }) } }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${idx + 1}.", color = visuals.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.subtitle, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${s.playCount}×", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (stats.recent.isNotEmpty()) {
                        val uniqueRecent = remember(stats.recent) { stats.recent.distinctBy { it.track.id }.take(5) }
                        Text("Terakhir Diputar", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        uniqueRecent.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPlayOfflineTrack(entry.track, uniqueRecent.map { it.track }) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.History, null, tint = visuals.textFaint, modifier = Modifier.size(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.track.title, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.track.artistLine, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                val heardSec = (entry.heardMs / 1000L).toInt()
                                Text(
                                    text = if (heardSec >= 60) "${heardSec / 60}m" else "${heardSec}d",
                                    color = visuals.textFaint,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Offline Downloads section (plays 100% offline with word-synced karaoke lyrics!)
        item(key = "downloads_hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.DownloadDone, null, tint = Color(0xFF69F0AE), modifier = Modifier.size(20.dp))
                    Text("${strings.offlineDownloads} (${downloads.size})", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                if (downloads.size > 1) {
                    OutlinedTextField(
                        value = offlineQuery,
                        onValueChange = { offlineQuery = it },
                        placeholder = { Text("Cari musik offline...", color = visuals.textDim, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (offlineQuery.isNotEmpty()) {
                                IconButton(onClick = { offlineQuery = "" }) {
                                    Icon(Icons.Rounded.Close, "Clear", tint = visuals.textDim, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OfflineSort.entries, key = { it.name }) { s ->
                            val active = offlineSort == s
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) visuals.accent else visuals.surfaceElevated,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { offlineSort = s },
                            ) {
                                Text(
                                    s.label,
                                    color = if (active) Color.White else visuals.text,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (downloads.isEmpty()) {
            item(key = "downloads_empty") {
                Text(
                    "Belum ada lagu offline. Ketuk ikon Unduh di Now Playing, Album/Playlist, atau menu lagu untuk menyimpan audio + cover + lirik karaoke offline.",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                )
            }
        } else {
            items(visibleDownloads, key = { "dl_${it.track.id}" }) { item ->
                val allOffline = visibleDownloads.map { it.track }
                val hasOfflineLyrics = item.lyricsPath?.let { File(it).exists() } == true
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = visuals.surface.copy(alpha = 0.90f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPlayOfflineTrack(item.track, allOffline) },
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = item.thumbPath?.takeIf { File(it).exists() } ?: item.track.bestThumbUrl(160),
                            contentDescription = item.track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.track.title,
                                color = if (item.track.id == currentTrackId) visuals.accent else visuals.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val mb = "%.1f MB".format(item.sizeBytes / (1024f * 1024f))
                            Text(
                                "${item.track.artistLine} • ${item.format} ${item.bitrateKbps}k • $mb",
                                color = visuals.textDim,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (hasOfflineLyrics) Color(0xFF69F0AE).copy(alpha = 0.16f) else visuals.surfaceElevated,
                                ) {
                                    Text(
                                        text = if (hasOfflineLyrics) "Lirik Offline ✓" else "Belum ada lirik",
                                        color = if (hasOfflineLyrics) Color(0xFF69F0AE) else visuals.textDim,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        if (!hasOfflineLyrics && !offlineMode) {
                            IconButton(onClick = { onSyncOfflineLyrics(item.track.id) }) {
                                Icon(Icons.Rounded.Lyrics, "Unduh lirik offline", tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { onDeleteDownload(item.track.id) }) {
                            Icon(Icons.Rounded.Delete, "Delete download", tint = visuals.textDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (!offlineMode) {
            if (session == null) {
                item(key = "signed_out") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = visuals.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Sign in to view your cloud library", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Access your Liked Songs, playlists, saved albums, and 256 kbps YouTube Premium audio.",
                                color = visuals.textDim,
                                fontSize = 13.sp,
                            )
                            Button(
                                onClick = onOpenSignIn,
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            ) {
                                Text(strings.signInGoogle, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                item(key = "liked_tile") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = visuals.accent.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenTarget(Target.Playlist("LM")) },
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(visuals.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Favorite, null, tint = Color.White)
                            }
                            Column {
                                Text("Liked Music", color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Your liked tracks on YouTube Music", color = visuals.textDim, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (uiState.loading && uiState.playlists.isEmpty() && uiState.albums.isEmpty()) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = visuals.accent)
                        }
                    }
                } else if (uiState.error != null) {
                    item(key = "err") { ErrorRetryBox(uiState.error, onRetry = onRefresh) }
                }

                if (uiState.playlists.isNotEmpty()) {
                    item(key = "playlists") {
                        Column {
                            Text("Playlists", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(uiState.playlists, key = { "pl_${it.title}_${it.target.hashCode()}" }) { card ->
                                    MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                                }
                            }
                        }
                    }
                }

                if (uiState.albums.isNotEmpty()) {
                    item(key = "albums") {
                        Column {
                            Text("Saved Albums", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(uiState.albums, key = { "al_${it.title}_${it.target.hashCode()}" }) { card ->
                                    MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Hapus Semua Musik Offline?") },
            text = { Text("Semua ${downloads.size} file audio, cover, dan lirik offline di D'Music akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    onDeleteAllDownloads()
                }) {
                    Text("Hapus Semua", color = Color(0xFFFF6B7A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
fun DetailScreen(
    uiState: DetailUiState,
    currentTrackId: String?,
    onBack: () -> Unit,
    onOpenTarget: (Target) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onDownloadAll: (List<Track>) -> Unit = {},
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item(key = "back") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = visuals.text)
                }
                Text(
                    text = uiState.collection?.title ?: uiState.artist?.name ?: "",
                    color = visuals.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (uiState.loading) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = visuals.accent)
                }
            }
            return@LazyColumn
        }

        uiState.collection?.let { col ->
            item(key = "col_hdr") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = col.bestThumbUrl(544),
                        contentDescription = col.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(visuals.surfaceElevated),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(col.title, color = visuals.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (col.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(col.subtitle, color = visuals.textDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { if (col.tracks.isNotEmpty()) onPlayTracks(col.tracks, 0) },
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.playAll, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (col.tracks.isNotEmpty()) {
                                    val shuffled = col.tracks.shuffled()
                                    onPlayTracks(shuffled, 0)
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = visuals.text)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.shuffle, color = visuals.text)
                        }
                        if (col.tracks.isNotEmpty()) {
                            IconButton(onClick = { onDownloadAll(col.tracks) }) {
                                Icon(Icons.Rounded.Download, strings.downloadOffline, tint = visuals.accent)
                            }
                        }
                    }
                }
            }

            itemsIndexed(col.tracks, key = { idx, t -> "col_${idx}_${t.id}" }) { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    indexNumber = idx + 1,
                    onClick = { onPlayTracks(col.tracks, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onDownload = { onDownloadTrack(track) },
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }

        uiState.artist?.let { art ->
            item(key = "art_hdr") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = art.bestThumbUrl(544),
                        contentDescription = art.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(160.dp)
                            .clip(CircleShape)
                            .background(visuals.surfaceElevated),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(art.name, color = visuals.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    art.subscribers?.let {
                        Text(it, color = visuals.textDim, fontSize = 13.sp)
                    }
                }
            }
            if (art.topSongs.isNotEmpty()) {
                item(key = "art_songs_hdr") {
                    Text(
                        "Top Songs",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(art.topSongs, key = { idx, t -> "arts_${idx}_${t.id}" }) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        onClick = { onPlayTracks(art.topSongs, idx) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onDownload = { onDownloadTrack(track) },
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
            }
            itemsIndexed(art.shelves, key = { idx, s -> "artshelf_${idx}_${s.title}" }) { _, shelf ->
                Spacer(Modifier.height(16.dp))
                ShelfSection(
                    shelf = shelf,
                    currentTrackId = currentTrackId,
                    onOpenTarget = onOpenTarget,
                    onPlayTrackFromShelf = { track, list ->
                        onPlayTracks(list, list.indexOfFirst { it.id == track.id }.coerceAtLeast(0))
                    },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onDownloadTrack = onDownloadTrack,
                )
            }
        }
    }
}

package com.dmusic.app.feature.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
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
import com.dmusic.app.DetailUiState
import com.dmusic.app.ExploreUiState
import com.dmusic.app.HomeUiState
import com.dmusic.app.LibraryUiState
import com.dmusic.app.SearchUiState
import com.dmusic.app.core.database.DownloadedTrack
import com.dmusic.app.core.database.ListeningStats
import com.dmusic.app.core.designsystem.AppBrandLogo
import com.dmusic.app.core.designsystem.HomeHeroBanner
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.downloads.DownloadTaskState
import com.dmusic.app.core.model.GoogleSession
import java.io.File
import com.dmusic.app.core.model.ShelfKind
import com.dmusic.app.core.model.SpellingCorrection
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.feature.components.ErrorRetryBox
import com.dmusic.app.feature.components.MusicCardItem
import com.dmusic.app.feature.components.ShelfSection
import com.dmusic.app.feature.components.TrackRowItem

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
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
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
        // Clean, quiet brand header (no duplicated "D'Music / D'Music" label)
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppBrandLogo(
                        style = settings.logoStyle,
                        size = 34.dp,
                        accent = visuals.accent,
                    )
                    Column {
                        Text("D'Music", color = visuals.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        val subLabel = when {
                            settings.offlineMode -> strings.offlineMode
                            visuals.preset.name != "D'Music" -> visuals.preset.name
                            else -> null
                        }
                        if (subLabel != null) {
                            Text(subLabel, color = visuals.textDim, fontSize = 11.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onOpenThemes) {
                        Icon(Icons.Rounded.Palette, "Tema", tint = visuals.textDim)
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, "Muat ulang", tint = visuals.textDim)
                    }
                }
            }
        }

        // Customizable Hero Banner (quiet contextual info, zero marketing slop)
        item(key = "hero_banner") {
            HomeHeroBanner(
                style = settings.bannerStyle,
                customImagePath = settings.customBannerPath,
                artworkUrl = currentTrack?.bestThumbUrl(544),
                title = currentTrack?.title ?: "D'Music",
                subtitle = currentTrack?.artistLine ?: if (downloadsCount > 0) {
                    "$downloadsCount lagu tersimpan offline"
                } else {
                    "Siap memutar musik"
                },
                onCustomizeClick = onCustomizeBanner,
            )
        }

        // Offline Mode Quick Banner
        if (settings.offlineMode) {
            item(key = "offline_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = visuals.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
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
                                Text(strings.offlineMode, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("$downloadsCount ${strings.offlineDownloads.lowercase()}", color = visuals.textDim, fontSize = 12.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenOfflineLibrary,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(strings.library, color = Color.White, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onToggleOfflineMode(false) },
                                shape = RoundedCornerShape(10.dp),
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
                    itemsIndexed(uiState.page.chips, key = { idx, c -> "chip_${idx}_${c.title}" }) { _, chip ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (chip.selected) visuals.accent else visuals.surfaceElevated.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectChip(chip.params) },
                        ) {
                            Text(
                                text = chip.title,
                                color = if (chip.selected) Color.White else visuals.text,
                                fontSize = 13.sp,
                                fontWeight = if (chip.selected) FontWeight.SemiBold else FontWeight.Medium,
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
            if (uiState.loading) {
                item(key = "refresh_bar") {
                    LinearProgressIndicator(
                        color = visuals.accent,
                        trackColor = visuals.text.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(2.5.dp)
                            .clip(CircleShape),
                    )
                }
            }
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
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(key = "title") {
            Text(
                text = strings.explore,
                color = visuals.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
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
                        "Album & rilis baru",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(uiState.newAlbums, key = { idx, c -> "newalb_${idx}_${c.title}" }) { _, card ->
                            MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                        }
                    }
                }
            }
        }

        if (uiState.charts.topSongs.isNotEmpty()) {
            item(key = "top_songs_hdr") {
                Text(
                    "Lagu terpopuler",
                    color = visuals.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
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
                        "Playlist tangga lagu",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(uiState.charts.playlists, key = { idx, c -> "chartpl_${idx}_${c.title}" }) { _, card ->
                            MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                        }
                    }
                }
            }
        }
    }
}

private enum class SearchTab(val label: String) {
    All("Semua"),
    Songs("Lagu"),
    Videos("Video"),
    Albums("Album"),
    Artists("Artis"),
    Playlists("Playlist"),
}

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    searchHistory: List<String> = emptyList(),
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSongRecognition: () -> Unit = {},
    onLoadMoreSongs: () -> Unit = {},
    onDeleteHistoryItem: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onOpenTarget: (Target) -> Unit,
    onPlaySearchTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onOpenArtistForTrack: ((Track) -> Unit)? = null,
) {
    val visuals = LocalAppVisuals.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var activeTab by remember(uiState.query) { mutableStateOf(SearchTab.All) }
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }
    val hasResults = uiState.songs.isNotEmpty() || uiState.videos.isNotEmpty() ||
        uiState.albums.isNotEmpty() || uiState.artists.isNotEmpty() || uiState.playlists.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text("Cari lagu, lirik, artis, atau link", color = visuals.textDim, fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textDim)
                        }
                    }
                    IconButton(onClick = {
                        dismissKeyboard()
                        onOpenSongRecognition()
                    }) {
                        Icon(Icons.Rounded.Mic, "Kenali Lagu", tint = visuals.accent)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = visuals.surfaceElevated,
                unfocusedContainerColor = visuals.surface,
                focusedBorderColor = visuals.accent,
                unfocusedBorderColor = visuals.text.copy(alpha = 0.08f),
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

        // Category tabs when search results are visible
        if (hasResults && !uiState.loading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchTab.entries.forEach { tab ->
                    val available = when (tab) {
                        SearchTab.All -> true
                        SearchTab.Songs -> uiState.songs.isNotEmpty()
                        SearchTab.Videos -> uiState.videos.isNotEmpty()
                        SearchTab.Albums -> uiState.albums.isNotEmpty()
                        SearchTab.Artists -> uiState.artists.isNotEmpty()
                        SearchTab.Playlists -> uiState.playlists.isNotEmpty()
                    }
                    if (available) {
                        val picked = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (picked) visuals.accent else visuals.surfaceElevated.copy(alpha = 0.85f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeTab = tab },
                        ) {
                            Text(
                                text = tab.label,
                                color = if (picked) Color.White else visuals.text,
                                fontSize = 12.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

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

            if (uiState.error != null && !uiState.loading) {
                item(key = "search_err") {
                    ErrorRetryBox(uiState.error, onRetry = { onSubmitSearch(uiState.query) })
                }
            }

            // Recent Search History when search bar is empty
            if (uiState.query.isBlank() && !hasResults && searchHistory.isNotEmpty()) {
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
                            fontWeight = FontWeight.Medium,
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
                itemsIndexed(searchHistory, key = { idx, q -> "hist_${idx}_$q" }) { _, pastQuery ->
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

            // Instant YTM Recommendation Cards while typing (tap to play official song immediately!)
            if (!hasResults && !uiState.loading && uiState.suggestionCards.isNotEmpty()) {
                item(key = "sug_cards_hdr") {
                    Text(
                        text = "Rekomendasi cepat",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                itemsIndexed(uiState.suggestionCards.take(4), key = { idx, c -> "sugc_${idx}_${c.title}" }) { _, card ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(visuals.surface)
                            .clickable {
                                dismissKeyboard()
                                when (val tgt = card.target) {
                                    is Target.Song -> onPlaySearchTrack(tgt.track)
                                    else -> onOpenTarget(tgt)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = card.bestThumbUrl(160),
                            contentDescription = card.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(if (card.round) CircleShape else RoundedCornerShape(8.dp))
                                .background(visuals.surfaceElevated),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(card.title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (card.subtitle.isNotBlank()) {
                                Text(card.subtitle, color = visuals.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (card.target is Target.Song) {
                            Icon(Icons.Rounded.PlayArrow, "Putar", tint = visuals.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Autocomplete text suggestions while typing
            if (!hasResults && !uiState.loading && uiState.suggestions.isNotEmpty()) {
                itemsIndexed(uiState.suggestions, key = { idx, sug -> "sug_${idx}_${sug.text}" }) { _, sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                dismissKeyboard()
                                onSubmitSearch(sug.text)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                        Text(sug.text, color = visuals.text, fontSize = 14.sp)
                    }
                }
            }

            // Spelling correction notice (Did you mean / Showing results for)
            uiState.spelling?.let { sp ->
                item(key = "spelling") {
                    val (prefix, corrected) = when (sp) {
                        is SpellingCorrection.ShowingFor -> "Menampilkan hasil untuk " to sp.query
                        is SpellingCorrection.DidYouMean -> "Mungkin maksud Anda: " to sp.query
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                dismissKeyboard()
                                onSubmitSearch(corrected)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(prefix, color = visuals.textDim, fontSize = 13.sp)
                        Text(corrected, color = visuals.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Top Result (on All tab)
            if (activeTab == SearchTab.All) {
                uiState.lead.top?.let { top ->
                    item(key = "top_result") {
                        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                            Text("Hasil teratas", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = visuals.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        dismissKeyboard()
                                        when (val tgt = top.target) {
                                            is Target.Song -> onPlaySearchTrack(tgt.track)
                                            else -> onOpenTarget(tgt)
                                        }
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
                                            .size(60.dp)
                                            .clip(if (top.round) CircleShape else RoundedCornerShape(8.dp)),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(top.title, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(top.subtitle, color = visuals.textDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (top.target is Target.Song) {
                                        Surface(
                                            shape = CircleShape,
                                            color = visuals.accent,
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.PlayArrow, "Putar", tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Songs section
            if ((activeTab == SearchTab.All || activeTab == SearchTab.Songs) && uiState.songs.isNotEmpty()) {
                item(key = "songs_hdr") {
                    Text(
                        "Lagu",
                        color = visuals.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                val visibleSongs = if (activeTab == SearchTab.All) uiState.songs.take(10) else uiState.songs
                itemsIndexed(visibleSongs, key = { idx, t -> "song_${idx}_${t.id}" }) { _, track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        extraNote = if (track.id in uiState.lyricMatchedIds) "Cocok lirik" else null,
                        onClick = {
                            dismissKeyboard()
                            onPlaySearchTrack(track)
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
                        onAddToPlaylist = onAddToPlaylist?.let { cb -> { dismissKeyboard(); cb(track) } },
                        onOpenArtist = onOpenArtistForTrack?.let { cb -> { dismissKeyboard(); cb(track) } },
                    )
                }
                if (activeTab == SearchTab.All && uiState.songs.size > 10) {
                    item(key = "see_all_songs") {
                        TextButton(
                            onClick = { activeTab = SearchTab.Songs },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Lihat semua lagu (${uiState.songs.size})", color = visuals.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                } else if (activeTab == SearchTab.Songs && uiState.songsContinuation != null) {
                    item(key = "load_more_songs") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            if (uiState.loadingMore) {
                                CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            } else {
                                OutlinedButton(
                                    onClick = onLoadMoreSongs,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Muat lebih banyak", color = visuals.text, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Videos section
            if (activeTab == SearchTab.Videos && uiState.videos.isNotEmpty()) {
                item(key = "videos_hdr") {
                    Text(
                        "Video",
                        color = visuals.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                itemsIndexed(uiState.videos, key = { idx, t -> "vid_${idx}_${t.id}" }) { _, track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        onClick = {
                            dismissKeyboard()
                            onPlaySearchTrack(track)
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

            // Albums section
            if ((activeTab == SearchTab.All || activeTab == SearchTab.Albums) && uiState.albums.isNotEmpty()) {
                item(key = "albums_row") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text("Album", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            itemsIndexed(uiState.albums, key = { idx, c -> "alb_${idx}_${c.title}" }) { _, card ->
                                MusicCardItem(card = card, onClick = {
                                    dismissKeyboard()
                                    onOpenTarget(card.target)
                                })
                            }
                        }
                    }
                }
            }

            // Artists section
            if ((activeTab == SearchTab.All || activeTab == SearchTab.Artists) && uiState.artists.isNotEmpty()) {
                item(key = "artists_row") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text("Artis", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            itemsIndexed(uiState.artists, key = { idx, c -> "art_${idx}_${c.title}" }) { _, card ->
                                MusicCardItem(card = card, onClick = {
                                    dismissKeyboard()
                                    onOpenTarget(card.target)
                                })
                            }
                        }
                    }
                }
            }

            // Playlists section
            if ((activeTab == SearchTab.All || activeTab == SearchTab.Playlists) && uiState.playlists.isNotEmpty()) {
                item(key = "playlists_row") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text("Playlist", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                            itemsIndexed(uiState.playlists, key = { idx, c -> "pl_${idx}_${c.title}" }) { _, card ->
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
    onScanLocalMusic: () -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onOpenTarget: (Target) -> Unit,
    onPlayOfflineTrack: (Track, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onDeleteDownload: (String) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    var offlineQuery by remember { mutableStateOf("") }
    var offlineSort by remember { mutableStateOf(OfflineSort.Recent) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.library, color = visuals.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    if (uiState.refreshing) {
                        CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (session != null && !offlineMode) {
                        IconButton(onClick = { showCreatePlaylist = true }) {
                            Icon(Icons.Rounded.Add, "Buat Playlist", tint = visuals.accent)
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, "Muat Ulang", tint = visuals.textDim)
                        }
                    }
                }
            }
        }

        // Complete Offline Music Manager Control Card
        item(key = "offline_mode_card") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = visuals.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            Icon(Icons.Rounded.CloudOff, null, tint = if (offlineMode) visuals.accent else visuals.textDim, modifier = Modifier.size(20.dp))
                            Column {
                                Text(strings.offlineMode, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${downloads.size} lagu · ${"%.1f".format(totalMb)} MB · $withLyricsCount lirik offline",
                                    color = visuals.textDim,
                                    fontSize = 12.sp,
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
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${strings.playAll} Offline", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shuf = allOffline.shuffled()
                                    onPlayOfflineTrack(shuf.first(), shuf)
                                },
                                shape = RoundedCornerShape(10.dp),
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
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                if (syncingOfflineLyrics) {
                                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Rounded.Sync, null, tint = visuals.textDim, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (syncingOfflineLyrics) "Menyinkronkan..." else "Sync Lirik Offline",
                                    color = visuals.text,
                                    fontSize = 12.sp,
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmDeleteAll = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, null, tint = Color(0xFFE06C75), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus", color = Color(0xFFE06C75), fontSize = 12.sp)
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

        // Listening Stats Summary Card (clean neutral surface, single accent, tabular numbers)
        item(key = "stats_card") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = visuals.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BarChart, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                        Text(strings.listeningStats, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(
                                "${stats.totalPlays}",
                                color = visuals.accent,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Text("Diputar", color = visuals.textDim, fontSize = 12.sp)
                        }
                        Column {
                            val mins = stats.totalHeardMs / 60_000L
                            val timeStr = if (mins >= 60) "${mins / 60}j ${mins % 60}m" else "${mins}m"
                            Text(
                                timeStr,
                                color = visuals.text,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Text("Waktu dengar", color = visuals.textDim, fontSize = 12.sp)
                        }
                        Column {
                            Text(
                                "${downloads.size}",
                                color = visuals.text,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Text("Tersimpan", color = visuals.textDim, fontSize = 12.sp)
                        }
                    }
                    if (stats.topSongs.isNotEmpty()) {
                        Text("Lagu teratas", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        stats.topSongs.take(5).forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { s.track?.let { t -> onPlayOfflineTrack(t, stats.topSongs.mapNotNull { it.track }) } }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${idx + 1}.",
                                    color = visuals.textFaint,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    modifier = Modifier.width(24.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.subtitle, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    "${s.playCount}×",
                                    color = visuals.textDim,
                                    fontSize = 12.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                    if (stats.recent.isNotEmpty()) {
                        val uniqueRecent = remember(stats.recent) { stats.recent.distinctBy { it.track.id }.take(5) }
                        Text("Terakhir diputar", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        uniqueRecent.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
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
                                    style = TextStyle(fontFeatureSettings = "tnum"),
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
                    Icon(Icons.Rounded.DownloadDone, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    Text("${strings.offlineDownloads} (${downloads.size})", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                if (downloads.size > 1) {
                    OutlinedTextField(
                        value = offlineQuery,
                        onValueChange = { offlineQuery = it },
                        placeholder = { Text("Cari musik offline", color = visuals.textDim, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (offlineQuery.isNotEmpty()) {
                                IconButton(onClick = { offlineQuery = "" }) {
                                    Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textDim, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OfflineSort.entries, key = { it.name }) { s ->
                            val active = offlineSort == s
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) visuals.accent else visuals.surfaceElevated,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { offlineSort = s },
                            ) {
                                Text(
                                    s.label,
                                    color = if (active) Color.White else visuals.text,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                    "Belum ada lagu offline. Ketuk ikon Unduh di Now Playing, Album/Playlist, atau menu lagu untuk menyimpan audio, sampul, dan lirik karaoke offline.",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                )
            }
        } else {
            itemsIndexed(visibleDownloads, key = { idx, it -> "dl_${idx}_${it.track.id}" }) { _, item ->
                val allOffline = visibleDownloads.map { it.track }
                val hasOfflineLyrics = item.lyricsPath?.let { File(it).exists() } == true
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = visuals.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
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
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                item.track.title,
                                color = if (item.track.id == currentTrackId) visuals.accent else visuals.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val mb = "%.1f MB".format(item.sizeBytes / (1024f * 1024f))
                            Text(
                                listOfNotNull(
                                    item.track.artistLine,
                                    "${item.format} ${item.bitrateKbps}k · $mb",
                                    if (hasOfflineLyrics) "Lirik offline" else null,
                                ).joinToString(" · "),
                                color = visuals.textDim,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!hasOfflineLyrics && !offlineMode) {
                            IconButton(onClick = { onSyncOfflineLyrics(item.track.id) }) {
                                Icon(Icons.Rounded.Lyrics, "Unduh lirik offline", tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { onDeleteDownload(item.track.id) }) {
                            Icon(Icons.Rounded.Delete, "Hapus unduhan", tint = visuals.textDim, modifier = Modifier.size(18.dp))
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
                            Text("Playlist", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(uiState.playlists, key = { idx, c -> "libpl_${idx}_${c.title}" }) { _, card ->
                                    MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                                }
                            }
                        }
                    }
                }

                if (uiState.albums.isNotEmpty()) {
                    item(key = "albums") {
                        Column {
                            Text("Album tersimpan", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(uiState.albums, key = { idx, c -> "libal_${idx}_${c.title}" }) { _, card ->
                                    MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                                }
                            }
                        }
                    }
                }

                // YouTube Music Uploads (`FEmusic_library_privately_owned_tracks`)
                if (uiState.uploads.isNotEmpty()) {
                    item(key = "uploads_hdr") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CloudUpload, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                            Text("Upload YouTube Music (${uiState.uploads.size})", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    itemsIndexed(uiState.uploads.take(25), key = { idx, t -> "up_${idx}_${t.id}" }) { _, track ->
                        TrackRowItem(
                            track = track,
                            isPlaying = track.id == currentTrackId,
                            onClick = { onPlayOfflineTrack(track, uiState.uploads) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                        )
                    }
                }
            }
        }

        // Device Local Music (MediaStore Audio)
        item(key = "local_music_hdr") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Folder, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    Text("Musik Perangkat (${uiState.localTracks.size})", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onScanLocalMusic,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(if (uiState.localTracks.isEmpty()) "Pindai" else "Pindai Ulang", color = visuals.text, fontSize = 12.sp)
                }
            }
        }
        if (uiState.localTracks.isEmpty()) {
            item(key = "local_empty") {
                Text(
                    "Ketuk Pindai untuk memutar berkas MP3/FLAC/M4A yang tersimpan langsung di penyimpanan HP Anda.",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                )
            }
        } else {
            itemsIndexed(uiState.localTracks.take(40), key = { idx, t -> "loc_${idx}_${t.id}" }) { _, track ->
                TrackRowItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    extraNote = "Lokal",
                    onClick = { onPlayOfflineTrack(track, uiState.localTracks) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                )
            }
        }
    }

    if (showCreatePlaylist) {
        CreateOrEditPlaylistDialog(
            isEdit = false,
            onConfirm = { title, _ -> onCreatePlaylist(title) },
            onDismiss = { showCreatePlaylist = false },
        )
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
    onRetry: () -> Unit = {},
    onOpenTarget: (Target) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onDownloadAll: (List<Track>) -> Unit = {},
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onOpenArtistForTrack: ((Track) -> Unit)? = null,
    onEditPlaylist: ((playlistId: String, title: String, description: String) -> Unit)? = null,
    onDeletePlaylist: ((playlistId: String) -> Unit)? = null,
    onRemoveFromPlaylist: ((playlistId: String, track: Track) -> Unit)? = null,
    onToggleAutoSyncPlaylist: ((com.dmusic.app.core.model.CollectionDetail) -> Unit)? = null,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    var filterQuery by remember(uiState.target) { mutableStateOf("") }
    var showEditPlaylist by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }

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
                    modifier = Modifier.weight(1f),
                )
                val col = uiState.collection
                if (col != null && !col.isAlbum && col.isEditable) {
                    IconButton(onClick = { showEditPlaylist = true }) {
                        Icon(Icons.Rounded.Edit, "Ubah Playlist", tint = visuals.textDim)
                    }
                    IconButton(onClick = { confirmDeletePlaylist = true }) {
                        Icon(Icons.Rounded.Delete, "Hapus Playlist", tint = Color(0xFFE06C75))
                    }
                }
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

        if (uiState.error != null && uiState.collection == null && uiState.artist == null) {
            item(key = "detail_error") {
                ErrorRetryBox(uiState.error, onRetry = onRetry)
            }
            return@LazyColumn
        }

        uiState.collection?.let { col ->
            val visibleTracks = if (filterQuery.isBlank()) col.tracks else {
                val q = filterQuery.trim().lowercase()
                col.tracks.filter { it.title.lowercase().contains(q) || it.artistLine.lowercase().contains(q) }
            }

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
                            onClick = { if (visibleTracks.isNotEmpty()) onPlayTracks(visibleTracks, 0) },
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.playAll, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (visibleTracks.isNotEmpty()) {
                                    val shuffled = visibleTracks.shuffled()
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

                    // Auto-sync offline playlist toggle
                    if (!col.isAlbum && onToggleAutoSyncPlaylist != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (uiState.isAutoSynced) visuals.accent.copy(alpha = 0.16f) else visuals.surface,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.8.dp, if (uiState.isAutoSynced) visuals.accent.copy(alpha = 0.45f) else visuals.text.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .clickable { onToggleAutoSyncPlaylist(col) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Sync, null, tint = if (uiState.isAutoSynced) visuals.accent else visuals.textDim, modifier = Modifier.size(16.dp))
                                Text(
                                    if (uiState.isAutoSynced) "Sinkronisasi Offline Aktif" else "Sinkronkan Offline Otomatis",
                                    color = if (uiState.isAutoSynced) visuals.accent else visuals.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    // Find-in-list filter bar
                    if (col.tracks.size > 3) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            placeholder = { Text("Cari lagu dalam daftar ini...", color = visuals.textDim, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (filterQuery.isNotEmpty()) {
                                    IconButton(onClick = { filterQuery = "" }) {
                                        Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textDim, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            itemsIndexed(visibleTracks, key = { idx, t -> "col_${idx}_${t.id}" }) { idx, track ->
                TrackRowItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    indexNumber = idx + 1,
                    onClick = { onPlayTracks(visibleTracks, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onDownload = { onDownloadTrack(track) },
                    onAddToPlaylist = onAddToPlaylist?.let { cb -> { cb(track) } },
                    onOpenArtist = onOpenArtistForTrack?.let { cb -> { cb(track) } },
                    onRemoveFromPlaylist = if (!col.isAlbum && col.isEditable && onRemoveFromPlaylist != null) {
                        { onRemoveFromPlaylist(col.id, track) }
                    } else null,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }

        uiState.artist?.let { art ->
            val visibleTopSongs = if (filterQuery.isBlank()) art.topSongs else {
                val q = filterQuery.trim().lowercase()
                art.topSongs.filter { it.title.lowercase().contains(q) || it.artistLine.lowercase().contains(q) }
            }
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
                    if (art.topSongs.size > 3) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            placeholder = { Text("Filter lagu artis ini...", color = visuals.textDim, fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (filterQuery.isNotEmpty()) {
                                    IconButton(onClick = { filterQuery = "" }) {
                                        Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textDim, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (visibleTopSongs.isNotEmpty()) {
                item(key = "art_songs_hdr") {
                    Text(
                        "Lagu Teratas",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(visibleTopSongs, key = { idx, t -> "arts_${idx}_${t.id}" }) { idx, track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = track.id == currentTrackId,
                        onClick = { onPlayTracks(visibleTopSongs, idx) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onDownload = { onDownloadTrack(track) },
                        onAddToPlaylist = onAddToPlaylist?.let { cb -> { cb(track) } },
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
                    onAddToPlaylist = onAddToPlaylist,
                )
            }
        }
    }

    val col = uiState.collection
    if (showEditPlaylist && col != null && onEditPlaylist != null) {
        CreateOrEditPlaylistDialog(
            initialTitle = col.title,
            initialDescription = col.description.orEmpty(),
            isEdit = true,
            onConfirm = { newTitle, newDesc -> onEditPlaylist(col.id, newTitle, newDesc) },
            onDismiss = { showEditPlaylist = false },
        )
    }

    if (confirmDeletePlaylist && col != null && onDeletePlaylist != null) {
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = false },
            title = { Text("Hapus Playlist \"${col.title}\"?") },
            text = { Text("Playlist ini akan dihapus dari akun YouTube Music Anda.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeletePlaylist = false
                    onDeletePlaylist(col.id)
                }) {
                    Text("Hapus", color = Color(0xFFE06C75), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlaylist = false }) { Text("Batal") }
            },
        )
    }
}

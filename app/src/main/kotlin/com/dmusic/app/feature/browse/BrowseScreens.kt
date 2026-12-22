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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dmusic.app.feature.settings.DMusicPrimaryButton
import com.dmusic.app.feature.settings.DMusicSecondaryButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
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
import com.dmusic.app.core.database.LocalPlaylistRecord
import com.dmusic.app.core.database.MonthlyCapsuleData
import com.dmusic.app.core.database.OfflinePlaylistRecord
import com.dmusic.app.core.database.SearchHistoryEntry
import com.dmusic.app.core.database.SearchHistoryKind
import com.dmusic.app.core.designsystem.AppBrandLogo
import com.dmusic.app.core.designsystem.AppLocalization
import com.dmusic.app.core.designsystem.HomeHeroBanner
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.downloads.DownloadStatus
import com.dmusic.app.core.downloads.DownloadTaskState
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.CollectionDetail
import com.dmusic.app.core.model.GoogleSession
import java.io.File
import java.util.Calendar
import com.dmusic.app.core.model.ShelfKind
import com.dmusic.app.core.model.SpellingCorrection
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.feature.components.ErrorRetryBox
import com.dmusic.app.feature.components.MonthlyCapsuleBannerCard
import com.dmusic.app.feature.components.MusicCardItem
import com.dmusic.app.feature.components.ShelfSection
import com.dmusic.app.feature.components.TrackRowItem
import com.dmusic.app.feature.settings.DMusicToggle

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    settings: UserSettings,
    session: GoogleSession? = null,
    stats: ListeningStats = ListeningStats(),
    currentTrack: Track?,
    isPlaying: Boolean = false,
    downloadsCount: Int,
    homeCapsuleHighlight: MonthlyCapsuleData? = null,
    onOpenCapsule: (MonthlyCapsuleData) -> Unit = {},
    onDismissCapsule: (String) -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    onOpenLibraryStats: () -> Unit = {},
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
    var currentHour by remember { androidx.compose.runtime.mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            kotlinx.coroutines.delay(30_000L)
        }
    }
    val greeting = remember(currentHour, settings.appLanguage, session?.accountName) {
        val base = AppLocalization.timeGreeting(currentHour, settings.appLanguage)
        val firstName = session?.accountName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
        if (firstName != null) "$base, $firstName" else base
    }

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
        contentPadding = PaddingValues(top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Editorial brand header with time-of-day greeting & Google profile avatar
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppBrandLogo(
                            style = settings.logoStyle,
                            size = 32.dp,
                            accent = visuals.accent,
                        )
                        Column {
                            Text("D'Music", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = onOpenThemes) {
                            Icon(Icons.Rounded.Palette, "Tema", tint = visuals.textDim)
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, "Muat ulang", tint = visuals.textDim)
                        }
                        if (session != null) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(visuals.text.copy(alpha = 0.10f))
                                    .border(0.8.dp, visuals.text.copy(alpha = 0.18f), CircleShape)
                                    .clickable(onClick = onOpenAccount),
                                contentAlignment = Alignment.Center,
                            ) {
                                val avatar = session.avatarUrl
                                if (!avatar.isNullOrBlank()) {
                                    AsyncImage(
                                        model = avatar,
                                        contentDescription = session.accountName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(
                                        text = session.accountName?.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                                        color = visuals.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = greeting,
                        color = visuals.text,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stats.totalHeardMs >= 60_000L || stats.totalPlays > 0) {
                        val totalTimeStr = formatListeningDurationLong(stats.totalHeardMs)
                        val todayMin = (stats.todayHeardMs / 60_000L).toInt()
                        val summaryLine = buildString {
                            if (todayMin >= 1) append("Hari ini ${formatListeningDurationLong(stats.todayHeardMs)} · ")
                            append("Total $totalTimeStr")
                            if (stats.totalPlays > 0) append(" · ${stats.totalPlays} putar")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenLibraryStats)
                                .padding(vertical = 2.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = visuals.accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = summaryLine,
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Start-of-month Monthly Recap Capsule banner (like Spotify Sound Capsule)
        if (homeCapsuleHighlight != null) {
            item(key = "home_capsule_banner") {
                MonthlyCapsuleBannerCard(
                    capsule = homeCapsuleHighlight,
                    isStartOfMonthHighlight = true,
                    onOpen = { onOpenCapsule(homeCapsuleHighlight) },
                    onDismiss = { onDismissCapsule(homeCapsuleHighlight.yearMonthKey) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // Theme-reactive Hero Banner (pencil opens Banner settings directly!)
        if (settings.bannerStyle != com.dmusic.app.core.vault.BannerStyle.Hidden) {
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
                    isPlaying = isPlaying,
                    onBannerClick = { if (currentTrack != null) onOpenNowPlaying() },
                    onCustomizeClick = onCustomizeBanner,
                )
            }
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
                            shape = RoundedCornerShape(12.dp),
                            color = if (chip.selected) {
                                visuals.accent
                            } else if (visuals.isLight) {
                                visuals.surface.copy(alpha = 0.88f)
                            } else {
                                visuals.surfaceElevated.copy(alpha = 0.78f)
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 0.8.dp,
                                    color = if (chip.selected) Color.Transparent else visuals.text.copy(alpha = if (visuals.isLight) 0.10f else 0.10f),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { onSelectChip(chip.params) },
                        ) {
                            Text(
                                text = chip.title,
                                color = if (chip.selected) visuals.onAccent else visuals.text,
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
        contentPadding = PaddingValues(top = 12.dp, bottom = 108.dp),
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
    searchHistoryEntries: List<SearchHistoryEntry> = emptyList(),
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSongRecognition: () -> Unit = {},
    onLoadMoreSongs: () -> Unit = {},
    onDeleteHistoryEntry: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onRecordHistoryTrack: (Track) -> Unit = {},
    onRecordHistoryCard: (Card) -> Unit = {},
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
            contentPadding = PaddingValues(bottom = 108.dp, start = 12.dp, end = 12.dp),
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

            // Rich Recent Search History (both tapped songs/artists/albums/playlists AND text queries!)
            if (uiState.query.isBlank() && !hasResults && searchHistoryEntries.isNotEmpty()) {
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
                itemsIndexed(searchHistoryEntries, key = { idx, e -> "hist_${idx}_${e.key}" }) { _, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                dismissKeyboard()
                                when (entry.kind) {
                                    SearchHistoryKind.Query -> onSubmitSearch(entry.title)
                                    SearchHistoryKind.Song -> {
                                        val tr = entry.track
                                        if (tr != null) {
                                            onRecordHistoryTrack(tr)
                                            onPlaySearchTrack(tr)
                                        } else {
                                            onSubmitSearch(entry.title)
                                        }
                                    }
                                    SearchHistoryKind.Artist -> entry.targetId?.let { onOpenTarget(Target.Artist(it)) } ?: onSubmitSearch(entry.title)
                                    SearchHistoryKind.Album -> entry.targetId?.let { onOpenTarget(Target.Album(it)) } ?: onSubmitSearch(entry.title)
                                    SearchHistoryKind.Playlist -> entry.targetId?.let { onOpenTarget(Target.Playlist(it)) } ?: onSubmitSearch(entry.title)
                                }
                            }
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (entry.kind == SearchHistoryKind.Query) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.06f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.History, null, tint = visuals.textDim, modifier = Modifier.size(19.dp))
                            }
                        } else {
                            val artShape = if (entry.kind == SearchHistoryKind.Artist) CircleShape else RoundedCornerShape(8.dp)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(artShape)
                                    .background(visuals.surfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!entry.thumbUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = entry.thumbUrl,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Rounded.MusicNote, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = entry.title,
                                color = visuals.text,
                                fontSize = 14.sp,
                                fontWeight = if (entry.kind == SearchHistoryKind.Query) FontWeight.Normal else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val metaLine = when (entry.kind) {
                                SearchHistoryKind.Query -> null
                                SearchHistoryKind.Song -> if (entry.subtitle.isNotBlank()) "Lagu · ${entry.subtitle}" else "Lagu"
                                SearchHistoryKind.Artist -> "Artis"
                                SearchHistoryKind.Album -> if (entry.subtitle.isNotBlank()) "Album · ${entry.subtitle}" else "Album"
                                SearchHistoryKind.Playlist -> if (entry.subtitle.isNotBlank()) "Playlist · ${entry.subtitle}" else "Playlist"
                            }
                            if (!metaLine.isNullOrBlank()) {
                                Text(
                                    text = metaLine,
                                    color = visuals.textDim,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteHistoryEntry(entry.key) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "Hapus", tint = visuals.textFaint, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Instant YTM Recommendation Cards while typing (tap saves directly into search history & plays!)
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
                            .background(visuals.surface.copy(alpha = if (visuals.isLight) 0.9f else 0.55f))
                            .clickable {
                                dismissKeyboard()
                                onRecordHistoryCard(card)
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
                                        onRecordHistoryCard(top)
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
                            onRecordHistoryTrack(track)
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
                            onRecordHistoryTrack(track)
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
                                    onRecordHistoryCard(card)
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
                                    onRecordHistoryCard(card)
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
                                    onRecordHistoryCard(card)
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
    offlinePlaylists: List<OfflinePlaylistRecord> = emptyList(),
    localPlaylists: List<LocalPlaylistRecord> = emptyList(),
    activeDownloads: Map<String, DownloadTaskState>,
    syncingOfflineLyrics: Boolean,
    stats: ListeningStats,
    monthlyCapsules: List<MonthlyCapsuleData> = emptyList(),
    offlineMode: Boolean,
    localMusicEnabled: Boolean = true,
    localMusicFolders: Set<String> = emptySet(),
    currentTrackId: String?,
    onToggleOfflineMode: (Boolean) -> Unit,
    onToggleLocalMusicEnabled: (Boolean) -> Unit = {},
    onOpenLocalFolderPicker: () -> Unit = {},
    onOpenAllOfflinePlaylist: () -> Unit = {},
    onOpenOfflinePlaylist: (OfflinePlaylistRecord) -> Unit = {},
    onOpenLocalPlaylist: (LocalPlaylistRecord) -> Unit = {},
    onCreateLocalPlaylist: (String) -> Unit = {},
    onImportLocalPlaylist: () -> Unit = {},
    onOpenMonthlyCapsule: (Int) -> Unit = {},
    onSyncOfflineLyrics: (String?) -> Unit,
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String, Boolean) -> Unit = { _, _ -> },
    onRetryDownload: (String) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onPauseAllDownloads: () -> Unit = {},
    onResumeAllDownloads: (Boolean) -> Unit = {},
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
    var showCreateLocalPlaylist by remember { mutableStateOf(false) }

    val glassSurface = if (visuals.isLight) visuals.surface.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.06f)
    val glassBorder = if (visuals.isLight) visuals.text.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.11f)
    val downloadedGreen = if (visuals.isLight) Color(0xFF15803D) else Color(0xFF1ED760)

    val totalMb = remember(downloads) { downloads.sumOf { it.sizeBytes } / (1024f * 1024f) }
    val withLyricsCount = remember(downloads) {
        downloads.count { !it.lyricsPath.isNullOrBlank() }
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
        contentPadding = PaddingValues(top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Quiet translucent header matching Beranda
        item(key = "title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.library, color = visuals.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    if (uiState.refreshing) {
                        CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Rounded.Add, "Buat Playlist", tint = visuals.accent)
                    }
                    IconButton(onClick = onImportLocalPlaylist) {
                        Icon(Icons.Rounded.FileUpload, "Impor Playlist", tint = visuals.textDim)
                    }
                    if (session != null && !offlineMode) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, "Muat Ulang", tint = visuals.textDim)
                        }
                    }
                }
            }
        }

        // Translucent glass Offline control strip (zero heavy opaque box!)
        item(key = "offline_mode_strip") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassSurface)
                    .border(0.8.dp, glassBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                        Icon(
                            Icons.Rounded.CloudOff,
                            null,
                            tint = if (offlineMode) visuals.accent else visuals.textDim,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(strings.offlineMode, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${downloads.size} lagu · ${"%.1f".format(totalMb)} MB · $withLyricsCount lirik offline",
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                    DMusicToggle(
                        checked = offlineMode,
                        onCheckedChange = onToggleOfflineMode,
                    )
                }

                if (downloads.isNotEmpty()) {
                    val allOffline = visibleDownloads.map { it.track }.ifEmpty { downloads.map { it.track } }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.accent)
                                .clickable { onPlayOfflineTrack(allOffline.first(), allOffline) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = visuals.onAccent, modifier = Modifier.size(16.dp))
                            Text("Putar Offline", color = visuals.onAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.text.copy(alpha = 0.08f))
                                .clickable {
                                    val shuf = allOffline.shuffled()
                                    onPlayOfflineTrack(shuf.first(), shuf)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = visuals.text, modifier = Modifier.size(15.dp))
                            Text(strings.shuffle, color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        if (!offlineMode) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.08f))
                                    .clickable(enabled = !syncingOfflineLyrics) { onSyncOfflineLyrics(null) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (syncingOfflineLyrics) {
                                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 1.8.dp, modifier = Modifier.size(13.dp))
                                } else {
                                    Icon(Icons.Rounded.Sync, null, tint = visuals.textDim, modifier = Modifier.size(15.dp))
                                }
                                Text(
                                    if (syncingOfflineLyrics) "Sync..." else "Sync Lirik",
                                    color = visuals.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.danger.copy(alpha = 0.14f))
                                .clickable { confirmDeleteAll = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Delete, null, tint = visuals.danger, modifier = Modifier.size(15.dp))
                            Text("Hapus", color = visuals.danger, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // Interactive Download Queue Manager (Pause / Resume / Wi-Fi Wait / Retry / Cancel per track!)
        if (activeDownloads.isNotEmpty()) {
            item(key = "active_downloads") {
                val tasks = activeDownloads.values.toList()
                val hasRunning = tasks.any { it.status == DownloadStatus.Downloading || it.status == DownloadStatus.Queued }
                val hasPausedOrWaiting = tasks.any {
                    it.status == DownloadStatus.Paused || it.status == DownloadStatus.WaitingWifi || it.status == DownloadStatus.Failed
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(glassSurface)
                        .border(0.8.dp, glassBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Antrean unduhan (${tasks.size})",
                            color = visuals.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (tasks.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (hasRunning) {
                                    Text(
                                        "Jeda semua",
                                        color = visuals.textDim,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onPauseAllDownloads)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                if (hasPausedOrWaiting) {
                                    Text(
                                        "Lanjut semua",
                                        color = visuals.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onResumeAllDownloads(false) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    tasks.forEach { task ->
                        val statusLabel = when (task.status) {
                            DownloadStatus.Queued -> "Dalam antrean"
                            DownloadStatus.Downloading -> "Mengunduh ${(task.progress * 100).toInt()}%"
                            DownloadStatus.Paused -> "Dijeda · ${(task.progress * 100).toInt()}%"
                            DownloadStatus.WaitingWifi -> "Menunggu Wi-Fi"
                            DownloadStatus.Failed -> task.error ?: "Unduhan gagal"
                        }
                        val statusColor = when (task.status) {
                            DownloadStatus.Downloading -> visuals.accent
                            DownloadStatus.WaitingWifi -> Color(0xFFFFB74D)
                            DownloadStatus.Failed -> visuals.danger
                            else -> visuals.textDim
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        task.title,
                                        color = visuals.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        statusLabel,
                                        color = statusColor,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                                when (task.status) {
                                    DownloadStatus.Downloading, DownloadStatus.Queued -> {
                                        IconButton(onClick = { onPauseDownload(task.videoId) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Pause, "Jeda", tint = visuals.text, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    DownloadStatus.Paused -> {
                                        IconButton(onClick = { onResumeDownload(task.videoId, false) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.PlayArrow, "Lanjutkan", tint = visuals.accent, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                    DownloadStatus.WaitingWifi -> {
                                        IconButton(onClick = { onResumeDownload(task.videoId, true) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Wifi, "Unduh sekarang pakai data", tint = visuals.accent, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                    DownloadStatus.Failed -> {
                                        IconButton(onClick = { onRetryDownload(task.videoId) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Refresh, "Coba lagi", tint = visuals.accent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onCancelDownload(task.videoId)
                                        onDismissDownloadTask(task.videoId)
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.Close, "Batalkan", tint = visuals.textDim, modifier = Modifier.size(17.dp))
                                }
                            }
                            if (task.status != DownloadStatus.Failed) {
                                LinearProgressIndicator(
                                    progress = { task.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape),
                                    color = if (task.status == DownloadStatus.Paused || task.status == DownloadStatus.WaitingWifi) {
                                        visuals.textDim.copy(alpha = 0.55f)
                                    } else {
                                        visuals.accent
                                    },
                                    trackColor = visuals.text.copy(alpha = 0.12f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Local Offline Playlists Section (100% offline — works without Google Sign-In!)
        item(key = "local_playlists_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Playlist Lokal Offline",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Impor",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onImportLocalPlaylist)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                        Text(
                            text = "+ Buat",
                            color = visuals.accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showCreateLocalPlaylist = true }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
                if (localPlaylists.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(glassSurface)
                            .border(0.8.dp, glassBorder, RoundedCornerShape(14.dp))
                            .clickable { showCreateLocalPlaylist = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = visuals.accent, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Buat playlist lokal tanpa login", color = visuals.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Text("Atur urutan lagu, simpan antrean, atau ekspor ke .m3u8 / .json", color = visuals.textDim, fontSize = 11.5.sp)
                        }
                        Icon(Icons.Rounded.Add, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(localPlaylists, key = { "locpl_${it.id}" }) { rec ->
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenLocalPlaylist(rec) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(142.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(visuals.accent.copy(alpha = 0.30f), visuals.surfaceElevated)
                                            )
                                        )
                                        .border(0.8.dp, glassBorder, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val thumb = rec.thumbUrl
                                    if (!thumb.isNullOrBlank()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = rec.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = visuals.accent, modifier = Modifier.size(36.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text("LOKAL", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(rec.title, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${rec.tracks.size} lagu",
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Offline Playlists Carousel (Built-in "Offline" playlist + every downloaded Playlist/Album!)
        if (downloads.isNotEmpty() || offlinePlaylists.isNotEmpty()) {
            item(key = "offline_playlists_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Playlist Offline",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Built-in "Offline" master playlist containing all single/general downloads
                        if (downloads.isNotEmpty()) {
                            item(key = "offline_pl_master") {
                                val firstThumb = downloads.firstOrNull()?.let { dl ->
                                    dl.thumbPath?.takeIf { File(it).exists() } ?: dl.track.bestThumbUrl(300)
                                }
                                Column(
                                    modifier = Modifier
                                        .width(142.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(onClick = onOpenAllOfflinePlaylist),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(142.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(visuals.accent.copy(alpha = 0.45f), visuals.surfaceElevated)
                                                )
                                            )
                                            .border(0.8.dp, glassBorder, RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (firstThumb != null) {
                                            AsyncImage(
                                                model = firstThumb,
                                                contentDescription = "Offline",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            listOf(
                                                                Color.Transparent,
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.42f),
                                                            )
                                                        )
                                                    ),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.DownloadDone, null, tint = Color.White, modifier = Modifier.size(36.dp))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.62f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.ArrowCircleDown, null, tint = downloadedGreen, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Text("Offline", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${downloads.size} lagu · ${"%.1f".format(totalMb)} MB",
                                        color = visuals.textDim,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // Downloaded Playlists / Albums saved as their own Offline Playlists
                        items(offlinePlaylists, key = { "offpl_${it.id}" }) { record ->
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenOfflinePlaylist(record) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(142.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(glassSurface)
                                        .border(0.8.dp, glassBorder, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!record.thumbUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = record.thumbUrl,
                                            contentDescription = record.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, null, tint = visuals.textFaint, modifier = Modifier.size(32.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.62f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.ArrowCircleDown, null, tint = downloadedGreen, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(record.title, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${if (record.isAlbum) "Album" else "Playlist"} · ${record.tracks.size} lagu",
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monthly Listening Recap Capsule Card (Spotify-style)
        if (monthlyCapsules.isNotEmpty()) {
            item(key = "library_monthly_capsule") {
                MonthlyCapsuleBannerCard(
                    capsule = monthlyCapsules.first(),
                    isStartOfMonthHighlight = false,
                    onOpen = { onOpenMonthlyCapsule(0) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        // Translucent Listening Stats Section with REAL Album Cover Art on Top Songs & Recently Played!
        item(key = "stats_section") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassSurface)
                    .border(0.8.dp, glassBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.BarChart, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                        Text(strings.listeningStats, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (monthlyCapsules.isNotEmpty()) {
                        Text(
                            text = "Kapsul →",
                            color = visuals.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenMonthlyCapsule(0) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(
                            "${stats.totalPlays}",
                            color = visuals.accent,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text("Diputar", color = visuals.textDim, fontSize = 12.sp)
                    }
                    Column {
                        val mins = stats.totalHeardMs / 60_000L
                        val timeStr = if (mins >= 60) "${mins / 60}j ${mins % 60}m" else "${mins}m"
                        val todayMins = stats.todayHeardMs / 60_000L
                        Text(
                            timeStr,
                            color = visuals.text,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            text = if (todayMins >= 1) "Total · Hari ini ${todayMins}m" else "Total waktu dengar",
                            color = visuals.textDim,
                            fontSize = 11.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Column {
                        Text(
                            "${downloads.size}",
                            color = visuals.text,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text("Tersimpan", color = visuals.textDim, fontSize = 12.sp)
                    }
                }

                if (stats.topSongs.isNotEmpty()) {
                    HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))
                    Text("Lagu teratas", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.topSongs.take(5).forEachIndexed { idx, s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { s.track?.let { t -> onPlayOfflineTrack(t, stats.topSongs.mapNotNull { it.track }) } }
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    "${idx + 1}",
                                    color = if (idx == 0) visuals.accent else visuals.textFaint,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    modifier = Modifier.width(18.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(visuals.text.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val cover = s.thumbUrl
                                    if (!cover.isNullOrBlank()) {
                                        AsyncImage(
                                            model = cover,
                                            contentDescription = s.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(s.name, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.subtitle, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    "${s.playCount}×",
                                    color = visuals.textDim,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                }

                if (stats.recent.isNotEmpty()) {
                    HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))
                    val uniqueRecent = remember(stats.recent) { stats.recent.distinctBy { it.track.id }.take(5) }
                    Text("Terakhir diputar", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uniqueRecent.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPlayOfflineTrack(entry.track, uniqueRecent.map { it.track }) }
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val cover = entry.track.bestThumbUrl(160)
                                    ?: if (entry.track.localUri == null && entry.track.id.length == 11) {
                                        "https://i.ytimg.com/vi/${entry.track.id}/hqdefault.jpg"
                                    } else null
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(visuals.text.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!cover.isNullOrBlank()) {
                                        AsyncImage(
                                            model = cover,
                                            contentDescription = entry.track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.History, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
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

        // Offline Downloads track list (floating cleanly on translucent backdrop)
        item(key = "downloads_hdr") {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ArrowCircleDown, null, tint = downloadedGreen, modifier = Modifier.size(19.dp))
                        Text("${strings.offlineDownloads} (${downloads.size})", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = glassSurface,
                            unfocusedContainerColor = glassSurface,
                            focusedBorderColor = visuals.accent,
                            unfocusedBorderColor = glassBorder,
                            focusedTextColor = visuals.text,
                            unfocusedTextColor = visuals.text,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(OfflineSort.entries, key = { it.name }) { s ->
                            val active = offlineSort == s
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) visuals.accent else glassSurface)
                                    .border(0.8.dp, if (active) Color.Transparent else glassBorder, RoundedCornerShape(10.dp))
                                    .clickable { offlineSort = s }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    s.label,
                                    color = if (active) Color.White else visuals.text,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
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
                    "Belum ada lagu offline. Unduh lagu atau playlist untuk memutar langsung dari penyimpanan lokal kapan saja.",
                    color = visuals.textDim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        } else if (visibleDownloads.isEmpty()) {
            item(key = "downloads_filter_empty") {
                Text(
                    "Tidak ada lagu offline yang cocok dengan \"$offlineQuery\".",
                    color = visuals.textDim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        } else {
            itemsIndexed(visibleDownloads, key = { idx, it -> "dl_${idx}_${it.track.id}" }) { _, item ->
                val allOffline = visibleDownloads.map { it.track }
                val hasOfflineLyrics = !item.lyricsPath.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (item.track.id == currentTrackId) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onPlayOfflineTrack(item.track, allOffline) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = item.thumbPath?.takeIf { it.isNotBlank() } ?: item.track.bestThumbUrl(160),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowCircleDown, null, tint = downloadedGreen, modifier = Modifier.size(13.dp))
                            Text(
                                listOfNotNull(
                                    item.track.artistLine,
                                    "${item.format} ${item.bitrateKbps}k · $mb",
                                    if (hasOfflineLyrics) "Lirik" else null,
                                ).joinToString(" · "),
                                color = visuals.textDim,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!hasOfflineLyrics && !offlineMode) {
                        IconButton(onClick = { onSyncOfflineLyrics(item.track.id) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Lyrics, "Unduh lirik offline", tint = visuals.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { onDeleteDownload(item.track.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Delete, "Hapus unduhan", tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (!offlineMode) {
            if (session == null) {
                item(key = "signed_out") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(glassSurface)
                            .border(0.8.dp, glassBorder, RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Masuk untuk sinkronisasi koleksi cloud", color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Akses Lagu Disukai, playlist YouTube Music, album tersimpan, dan audio 256 kbps Premium.",
                            color = visuals.textDim,
                            fontSize = 13.sp,
                        )
                        Button(
                            onClick = onOpenSignIn,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        ) {
                            Text(strings.signInGoogle, color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                item(key = "liked_tile") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(visuals.accent.copy(alpha = 0.28f), glassSurface)
                                )
                            )
                            .border(0.8.dp, visuals.accent.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                            .clickable { onOpenTarget(Target.Playlist("LM")) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(visuals.accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column {
                            Text("Lagu Disukai", color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Koleksi lagu favorit YouTube Music Anda", color = visuals.textDim, fontSize = 12.sp)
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
                            Text(
                                "Playlist Cloud",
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
                            Text(
                                "Album tersimpan",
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
                                itemsIndexed(uiState.albums, key = { idx, c -> "libal_${idx}_${c.title}" }) { _, card ->
                                    MusicCardItem(card = card, onClick = { onOpenTarget(card.target) })
                                }
                            }
                        }
                    }
                }

                // YouTube Music Uploads
                if (uiState.uploads.isNotEmpty()) {
                    item(key = "uploads_hdr") {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.CloudUpload, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                            Text("Upload YouTube Music (${uiState.uploads.size})", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    itemsIndexed(uiState.uploads, key = { idx, t -> "up_${idx}_${t.id}" }) { _, track ->
                        TrackRowItem(
                            track = track,
                            isPlaying = track.id == currentTrackId,
                            onClick = { onPlayOfflineTrack(track, uiState.uploads) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }

        // External Device Local Music with ON/OFF Toggle + Folder Selector (blocks WhatsApp Voice Notes!)
        item(key = "local_music_hdr") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(glassSurface)
                    .border(0.8.dp, glassBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = if (localMusicEnabled) visuals.accent else visuals.textDim, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = if (localMusicEnabled) "Musik Perangkat (${uiState.localTracks.size})" else "Musik Perangkat",
                                color = visuals.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    !localMusicEnabled -> "Nonaktif — berkas audio di luar D'Music disembunyikan"
                                    localMusicFolders.isEmpty() -> "Filter otomatis (abaikan voice note WhatsApp)"
                                    else -> "${localMusicFolders.size} folder khusus dipilih"
                                },
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    DMusicToggle(
                        checked = localMusicEnabled,
                        onCheckedChange = onToggleLocalMusicEnabled,
                    )
                }

                if (localMusicEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.text.copy(alpha = 0.08f))
                                .clickable(onClick = onOpenLocalFolderPicker)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                            Text("Pilih Folder", color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(visuals.text.copy(alpha = 0.08f))
                                .clickable(onClick = onScanLocalMusic)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = visuals.textDim, modifier = Modifier.size(15.dp))
                            Text(if (uiState.localTracks.isEmpty()) "Pindai" else "Pindai Ulang", color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (localMusicEnabled && uiState.localTracks.isNotEmpty()) {
            itemsIndexed(uiState.localTracks, key = { idx, t -> "loc_${idx}_${t.id}" }) { _, track ->
                TrackRowItem(
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    extraNote = "Lokal",
                    onClick = { onPlayOfflineTrack(track, uiState.localTracks) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (showCreateLocalPlaylist) {
        CreateOrEditPlaylistDialog(
            isEdit = false,
            onConfirm = { title, _ -> onCreateLocalPlaylist(title) },
            onDismiss = { showCreateLocalPlaylist = false },
        )
    }

    if (showCreatePlaylist) {
        CreateOrEditPlaylistDialog(
            isEdit = false,
            onConfirm = { title, _ -> onCreatePlaylist(title) },
            onDismiss = { showCreatePlaylist = false },
        )
    }

    if (confirmDeleteAll) {
        ConfirmActionDialog(
            title = "Hapus Semua Musik Offline?",
            message = "Semua ${downloads.size} file audio, cover, dan lirik offline di D'Music akan dihapus permanen.",
            confirmLabel = "Hapus Semua",
            destructive = true,
            onConfirm = {
                confirmDeleteAll = false
                onDeleteAllDownloads()
            },
            onDismiss = { confirmDeleteAll = false },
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
    onDownloadAll: (List<Track>, CollectionDetail) -> Unit = { _, _ -> },
    onAddToPlaylist: ((Track) -> Unit)? = null,
    onOpenArtistForTrack: ((Track) -> Unit)? = null,
    onEditPlaylist: ((playlistId: String, title: String, description: String) -> Unit)? = null,
    onDeletePlaylist: ((playlistId: String) -> Unit)? = null,
    onRemoveFromPlaylist: ((playlistId: String, track: Track) -> Unit)? = null,
    onMoveLocalPlaylistTrack: ((playlistId: String, fromIndex: Int, toIndex: Int) -> Unit)? = null,
    onExportLocalPlaylist: ((playlistId: String, title: String, asM3u8: Boolean) -> Unit)? = null,
    onToggleAutoSyncPlaylist: ((com.dmusic.app.core.model.CollectionDetail) -> Unit)? = null,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    var filterQuery by remember(uiState.target) { mutableStateOf("") }
    var showEditPlaylist by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    var reorderLocalMode by remember(uiState.target) { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 108.dp),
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
                    val isLocalPl = col.id.startsWith("local:")
                    if (isLocalPl && col.tracks.size > 1 && onMoveLocalPlaylistTrack != null) {
                        IconButton(onClick = {
                            reorderLocalMode = !reorderLocalMode
                            if (reorderLocalMode) filterQuery = ""
                        }) {
                            Icon(
                                if (reorderLocalMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                "Atur urutan",
                                tint = if (reorderLocalMode) visuals.accent else visuals.textDim,
                            )
                        }
                    }
                    if (isLocalPl && onExportLocalPlaylist != null) {
                        IconButton(onClick = { showExportDialog = true }) {
                            Icon(Icons.Rounded.FileUpload, "Ekspor playlist", tint = visuals.textDim)
                        }
                    }
                    IconButton(onClick = { showEditPlaylist = true }) {
                        Icon(Icons.Rounded.Edit, "Ubah Playlist", tint = visuals.textDim)
                    }
                    IconButton(onClick = { confirmDeletePlaylist = true }) {
                        Icon(Icons.Rounded.Delete, "Hapus Playlist", tint = visuals.danger)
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
                        if (col.tracks.isNotEmpty() && !col.id.startsWith("offline:")) {
                            IconButton(onClick = { onDownloadAll(col.tracks, col) }) {
                                Icon(Icons.Rounded.Download, strings.downloadOffline, tint = visuals.accent)
                            }
                        }
                    }

                    // Auto-sync offline playlist toggle (only for online YouTube Music playlists)
                    if (!col.isAlbum && !col.id.startsWith("offline:") && !col.id.startsWith("local:") && onToggleAutoSyncPlaylist != null) {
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
                val isLocalReorder = reorderLocalMode && col.id.startsWith("local:") && onMoveLocalPlaylistTrack != null
                if (isLocalReorder) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(visuals.text.copy(alpha = 0.05f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${idx + 1}",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            modifier = Modifier.width(22.dp),
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artistLine, color = visuals.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = { if (idx > 0) onMoveLocalPlaylistTrack(col.id, idx, idx - 1) },
                            enabled = idx > 0,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, "Pindah ke atas", tint = if (idx > 0) visuals.text else visuals.textFaint, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { if (idx < visibleTracks.lastIndex) onMoveLocalPlaylistTrack(col.id, idx, idx + 1) },
                            enabled = idx < visibleTracks.lastIndex,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, "Pindah ke bawah", tint = if (idx < visibleTracks.lastIndex) visuals.text else visuals.textFaint, modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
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
        val isLocalPl = col.id.startsWith("local:")
        ConfirmActionDialog(
            title = "Hapus Playlist \"${col.title}\"?",
            message = if (isLocalPl) {
                "Playlist lokal ini akan dihapus dari perangkat Anda. Lagu unduhan offline tidak ikut terhapus."
            } else {
                "Playlist ini akan dihapus dari akun YouTube Music Anda."
            },
            confirmLabel = "Hapus",
            destructive = true,
            onConfirm = {
                confirmDeletePlaylist = false
                onDeletePlaylist(col.id)
            },
            onDismiss = { confirmDeletePlaylist = false },
        )
    }

    if (showExportDialog && col != null && onExportLocalPlaylist != null) {
        Dialog(
            onDismissRequest = { showExportDialog = false },
            properties = DialogProperties(dismissOnClickOutside = false),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = visuals.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ekspor Playlist Lokal", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { showExportDialog = false }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        "Pilih format ekspor untuk \"${col.title}\" (${col.tracks.size} lagu):",
                        color = visuals.textDim,
                        fontSize = 13.sp,
                    )
                    DMusicPrimaryButton(
                        text = "Ekspor .m3u8 (Universal · VLC / Poweramp)",
                        onClick = {
                            showExportDialog = false
                            onExportLocalPlaylist(col.id, col.title, true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DMusicSecondaryButton(
                        text = "Ekspor .json (Penuh · D'Music)",
                        onClick = {
                            showExportDialog = false
                            onExportLocalPlaylist(col.id, col.title, false)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        color = visuals.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = message,
                    color = visuals.textDim,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DMusicSecondaryButton(
                        text = "Batal",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    DMusicPrimaryButton(
                        text = confirmLabel,
                        containerColor = if (destructive) visuals.danger else visuals.accent,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun formatListeningDurationLong(ms: Long): String {
    val totalMin = (ms / 60_000L).toInt().coerceAtLeast(0)
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "$h jam $m mnt"
        h > 0 -> "$h jam"
        totalMin > 0 -> "$m mnt"
        else -> "< 1 mnt"
    }
}

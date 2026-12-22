package com.dmusic.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dmusic.app.core.database.ListeningStats
import com.dmusic.app.core.database.LocalPlaylistRecord
import com.dmusic.app.core.database.MonthlyCapsuleData
import com.dmusic.app.core.database.OfflinePlaylistRecord
import com.dmusic.app.core.database.SearchHistoryEntry
import com.dmusic.app.core.designsystem.CommunityThemeCard
import com.dmusic.app.core.designsystem.ThemePreset
import com.dmusic.app.core.local.LocalAudioFolder
import com.dmusic.app.core.local.LocalMusicScanner
import com.dmusic.app.core.model.AccountChannel
import com.dmusic.app.core.model.ArtistDetail
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Charts
import com.dmusic.app.core.model.CollectionDetail
import com.dmusic.app.core.model.HomePage
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.SearchLead
import com.dmusic.app.core.model.Shelf
import com.dmusic.app.core.model.SpellingCorrection
import com.dmusic.app.core.model.Suggestion
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.TrackComment
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.ProxyMode
import com.dmusic.app.core.network.SearchFilter
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.health.AppHealthManager
import com.dmusic.app.core.player.AudioDiskCacheManager
import com.dmusic.app.core.player.AudioOutputDevice
import com.dmusic.app.core.player.DeviceEqProfile
import com.dmusic.app.core.recognize.MelodyContour
import com.dmusic.app.core.transfer.SpotifyTransferResult
import com.dmusic.app.core.vault.AppFontChoice
import com.dmusic.app.core.vault.AppLanguage
import com.dmusic.app.core.vault.AudioQualityTier
import com.dmusic.app.core.vault.BannerStyle
import com.dmusic.app.core.vault.DynamicIslandCameraMode
import com.dmusic.app.core.vault.DynamicIslandSize
import com.dmusic.app.core.vault.DynamicIslandStyle
import com.dmusic.app.core.vault.DynamicIslandSurface
import com.dmusic.app.core.vault.LogoStyle
import com.dmusic.app.core.vault.LyricAlignChoice
import com.dmusic.app.core.vault.LyricDisplayMode
import com.dmusic.app.core.vault.LyricWeightChoice
import com.dmusic.app.core.vault.NotificationActionChoice
import com.dmusic.app.core.vault.NotificationArtStyle
import com.dmusic.app.core.vault.NotificationSubtitleMode
import com.dmusic.app.core.vault.SeekbarWaveStyle
import com.dmusic.app.core.vault.ThemeAppearanceMode
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.VisualizerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import android.util.Log
import java.io.File

data class HomeUiState(
    val page: HomePage = HomePage(),
    val loading: Boolean = true,
    val error: String? = null,
)

data class ExploreUiState(
    val newAlbums: List<Card> = emptyList(),
    val charts: Charts = Charts(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class SearchUiState(
    val query: String = "",
    val suggestions: List<Suggestion> = emptyList(),
    val suggestionCards: List<Card> = emptyList(),
    val lead: SearchLead = SearchLead(),
    val spelling: SpellingCorrection? = null,
    val songs: List<Track> = emptyList(),
    val videos: List<Track> = emptyList(),
    val albums: List<Card> = emptyList(),
    val artists: List<Card> = emptyList(),
    val playlists: List<Card> = emptyList(),
    val lyricMatchedIds: Set<String> = emptySet(),
    val songsContinuation: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
)

data class LibraryUiState(
    val playlists: List<Card> = emptyList(),
    val albums: List<Card> = emptyList(),
    val uploads: List<Track> = emptyList(),
    val localTracks: List<Track> = emptyList(),
    val syncedPlaylistIds: Set<String> = emptySet(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
)

data class ActionToast(
    val id: Long,
    val message: String,
    val isError: Boolean = false,
    val undoLabel: String? = null,
    val onUndo: (() -> Unit)? = null,
)

data class DetailUiState(
    val target: Target? = null,
    val collection: CollectionDetail? = null,
    val artist: ArtistDetail? = null,
    val isAutoSynced: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
)

data class RelatedUiState(
    val videoId: String? = null,
    val shelves: List<Shelf> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class CommentsUiState(
    val videoId: String? = null,
    val comments: List<TrackComment> = emptyList(),
    val repliesByCommentId: Map<String, List<TrackComment>> = emptyMap(),
    val loadingRepliesIds: Set<String> = emptySet(),
    val countText: String = "",
    val createParams: String? = null,
    val nextToken: String? = null,
    val sortTopToken: String? = null,
    val sortNewestToken: String? = null,
    val sortNewest: Boolean = false,
    val commentsDisabled: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val sending: Boolean = false,
    val error: String? = null,
)

data class SpotifyTransferUiState(
    val running: Boolean = false,
    val statusText: String = "",
    val doneCount: Int = 0,
    val totalCount: Int = 0,
    val result: SpotifyTransferResult? = null,
    val savingPlaylist: Boolean = false,
    val error: String? = null,
)

data class CommunityThemesUiState(
    val items: List<CommunityThemeCard> = emptyList(),
    val installedIds: Set<String> = emptySet(),
    val installingSlug: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class MusicAppViewModel(val container: AppContainer) : ViewModel() {
    val settings: StateFlow<UserSettings> = container.preferences.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserSettings(),
    )
    val playbackState = container.playerController.state
    val playbackPositionMs = container.playerController.positionMs
    val networkStatus = container.networkMonitor.status
    val session = container.musicApi.session
    val jamState = container.jamClient.state
    val discordState = container.discordRpc.state
    val downloads = container.downloadManager.downloads
    val offlinePlaylists = container.downloadManager.offlinePlaylists
    val activeDownloads = container.downloadManager.activeTasks
    val syncingOfflineLyrics = container.downloadManager.syncingLyrics
    val updateState = container.updater.state
    val recognizePhase = container.songRecognizer.phase
    val humPhase = container.humPitchRecognizer.phase
    val healthSnapshot = container.healthManager.snapshot
    val themesFlow: StateFlow<List<ThemePreset>> = container.themesFlow
    val activeAudioDevice: StateFlow<AudioOutputDevice> = container.bluetoothEqManager.activeDevice

    private val _restartPromptReason = MutableStateFlow<String?>(null)
    val restartPromptReason: StateFlow<String?> = _restartPromptReason.asStateFlow()
    fun dismissRestartPrompt() { _restartPromptReason.value = null }

    private val _trackPlaySummary = MutableStateFlow(0 to 0L)
    val trackPlaySummary: StateFlow<Pair<Int, Long>> = _trackPlaySummary.asStateFlow()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _channels = MutableStateFlow<List<AccountChannel>>(emptyList())
    val channels: StateFlow<List<AccountChannel>> = _channels.asStateFlow()

    private val _stats = MutableStateFlow(ListeningStats())
    val stats: StateFlow<ListeningStats> = _stats.asStateFlow()

    private val _monthlyCapsules = MutableStateFlow<List<MonthlyCapsuleData>>(emptyList())
    val monthlyCapsules: StateFlow<List<MonthlyCapsuleData>> = _monthlyCapsules.asStateFlow()

    private val _localAudioFolders = MutableStateFlow<List<LocalAudioFolder>>(emptyList())
    val localAudioFolders: StateFlow<List<LocalAudioFolder>> = _localAudioFolders.asStateFlow()

    private val _home = MutableStateFlow(HomeUiState())
    val home: StateFlow<HomeUiState> = _home.asStateFlow()

    private val _explore = MutableStateFlow(ExploreUiState())
    val explore: StateFlow<ExploreUiState> = _explore.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _library = MutableStateFlow(LibraryUiState())
    val library: StateFlow<LibraryUiState> = _library.asStateFlow()

    private val _detail = MutableStateFlow<DetailUiState?>(null)
    val detail: StateFlow<DetailUiState?> = _detail.asStateFlow()

    private val _related = MutableStateFlow(RelatedUiState())
    val related: StateFlow<RelatedUiState> = _related.asStateFlow()

    private val _comments = MutableStateFlow(CommentsUiState())
    val comments: StateFlow<CommentsUiState> = _comments.asStateFlow()

    private val _spotifyTransfer = MutableStateFlow(SpotifyTransferUiState())
    val spotifyTransfer: StateFlow<SpotifyTransferUiState> = _spotifyTransfer.asStateFlow()

    private val _communityThemes = MutableStateFlow(CommunityThemesUiState())
    val communityThemes: StateFlow<CommunityThemesUiState> = _communityThemes.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _searchHistoryEntries = MutableStateFlow<List<SearchHistoryEntry>>(emptyList())
    val searchHistoryEntries: StateFlow<List<SearchHistoryEntry>> = _searchHistoryEntries.asStateFlow()

    private val _localPlaylists = MutableStateFlow<List<LocalPlaylistRecord>>(emptyList())
    val localPlaylists: StateFlow<List<LocalPlaylistRecord>> = _localPlaylists.asStateFlow()

    private val _toast = MutableStateFlow<ActionToast?>(null)
    val toast: StateFlow<ActionToast?> = _toast.asStateFlow()
    private var toastJob: Job? = null

    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var searchGen: Long = 0L
    private var homeJob: Job? = null
    private var detailJob: Job? = null
    private var libraryJob: Job? = null
    private var relatedJob: Job? = null
    private var commentsJob: Job? = null
    private var recognizeJob: Job? = null
    private var humRecognizeJob: Job? = null
    private var transferJob: Job? = null
    private val _splashShown = MutableStateFlow(false)
    val splashShown: StateFlow<Boolean> = _splashShown.asStateFlow()
    fun markSplashShown() { _splashShown.value = true }

    private var lastLibraryFetchMs: Long = 0L
    private var lastStatsFetchMs: Long = 0L

    init {
        // Ensure themes state flow is populated right away
        container.reloadThemes()
        // Restore last playback queue & position cleanly on cold start (paused, ready to resume)
        container.playerController.restoreSessionIfSaved()

        viewModelScope.launch {
            // Await persisted DataStore settings FIRST so cold-start loadHome() honors Offline Mode, Custom Proxy & Language!
            val initial = runCatching { container.preferences.settings.first() }.getOrDefault(UserSettings())
            container.proxyController.update(initial.proxyMode, initial.proxyCustomUrl)
            container.audioDiskCache.updateQuotaMb(initial.audioCacheLimitMb)
            container.downloadManager.setWifiOnlyPolicy(
                wifiOnly = initial.downloadWifiOnly,
                isOnline = container.networkMonitor.isOnline,
                isMetered = container.networkMonitor.isMetered,
            )
            container.playerController.updateSettings(initial)
            container.discordRpc.updateSettings(initial)
            container.musicApi.setLocale(initial.appLanguage.code, initial.appLanguage.gl)
            if (!initial.offlineMode) {
                loadHome()
            } else {
                _home.update { it.copy(loading = false, error = null) }
            }

            settings.collect { s ->
                container.proxyController.update(s.proxyMode, s.proxyCustomUrl)
                container.audioDiskCache.updateQuotaMb(s.audioCacheLimitMb)
                container.downloadManager.setWifiOnlyPolicy(
                    wifiOnly = s.downloadWifiOnly,
                    isOnline = container.networkMonitor.isOnline,
                    isMetered = container.networkMonitor.isMetered,
                )
                container.playerController.updateSettings(s)
                container.discordRpc.updateSettings(s)
                container.musicApi.setLocale(s.appLanguage.code, s.appLanguage.gl)
            }
        }
        viewModelScope.launch {
            container.downloadManager.events.collect { (msg, isErr) -> showToast(msg, isErr) }
        }
        viewModelScope.launch {
            container.playerController.events.collect { (msg, isErr) -> showToast(msg, isErr) }
        }
        viewModelScope.launch {
            var prevOnline = container.networkMonitor.isOnline
            container.networkMonitor.status.collect { st ->
                if (prevOnline && !st.isOnline) {
                    if (!settings.value.offlineMode) {
                        val pb = playbackState.value
                        val recovering = pb.isPlaying || pb.isBuffering || pb.isWaitingForNetwork
                        container.networkMonitor.showOfflineSystemNotification(
                            isRecoveringPlayback = recovering,
                            trackTitle = pb.currentTrack?.title,
                        )
                        showToast(
                            if (recovering) "Tidak tersambung internet — menunggu sambungan ulang"
                            else "Tidak tersambung internet · Lagu offline tetap tersedia",
                            isError = true,
                        )
                    }
                } else if (!prevOnline && st.isOnline) {
                    container.networkMonitor.dismissOfflineSystemNotification()
                    showToast("Kembali tersambung ke internet")
                    if (!settings.value.offlineMode) {
                        if (_home.value.error != null || _home.value.page.shelves.isEmpty()) loadHome()
                        if (_explore.value.error != null) loadExplore()
                    }
                }
                prevOnline = st.isOnline
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _searchHistory.value = container.database.listSearchHistory()
            _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
            _localPlaylists.value = container.database.listLocalPlaylists()
            _library.update { it.copy(syncedPlaylistIds = container.database.listSyncedPlaylistIds()) }
            container.database.restoreBackupIfEmpty()
            _stats.value = container.database.getListeningStats()
            _monthlyCapsules.value = container.database.getMonthlyCapsules()
            lastStatsFetchMs = System.currentTimeMillis()
        }
        viewModelScope.launch(Dispatchers.IO) {
            container.database.historyVersion.collect {
                val now = System.currentTimeMillis()
                if (now - lastStatsFetchMs > 8_000L) {
                    lastStatsFetchMs = now
                    _stats.value = container.database.getListeningStats()
                    _monthlyCapsules.value = container.database.getMonthlyCapsules()
                }
                playbackState.value.currentTrack?.id?.let { vid ->
                    _trackPlaySummary.value = container.database.getTrackListeningSummary(vid)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            playbackState.map { it.currentTrack?.id }.distinctUntilChanged().collect { vid ->
                _trackPlaySummary.value = if (vid.isNullOrBlank()) 0 to 0L
                else container.database.getTrackListeningSummary(vid)
            }
        }
        viewModelScope.launch {
            delay(500L)
            applyBluetoothEqForDevice(container.bluetoothEqManager.activeDevice.value, notifyUser = false)
        }
        viewModelScope.launch {
            runCatching { container.musicApi.rotateCookiesIfNeeded() }
            if (session.value != null) {
                runCatching { container.musicRepository.refreshAccountProfile() }
            }
            container.musicRepository.warmPremiumSolver()
        }
        viewModelScope.launch {
            delay(2500)
            if (settings.value.autoCheckUpdates && !settings.value.offlineMode) {
                container.updater.checkForUpdate(manual = false)
            }
        }
    }

    fun loadHome(params: String? = null) {
        if (settings.value.offlineMode) {
            _home.update { it.copy(loading = false, error = null) }
            return
        }
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _home.update { it.copy(loading = true, error = null) }
            runCatching { container.musicRepository.home(params) }
                .onSuccess { page -> _home.value = HomeUiState(page = page, loading = false) }
                .onFailure { e -> _home.update { it.copy(loading = false, error = friendlyNetworkError(e, "Gagal memuat Beranda")) } }
        }
    }

    fun loadExplore() {
        if (_explore.value.loading || settings.value.offlineMode) return
        viewModelScope.launch {
            _explore.update { it.copy(loading = true, error = null) }
            val albumsDef = async { runCatching { container.musicRepository.newAlbums() }.getOrDefault(emptyList()) }
            val chartsDef = async { runCatching { container.musicRepository.charts() }.getOrDefault(Charts()) }
            val albums = albumsDef.await()
            val charts = chartsDef.await()
            _explore.value = ExploreUiState(
                newAlbums = albums,
                charts = charts,
                loading = false,
                error = if (albums.isEmpty() && charts.topSongs.isEmpty()) "Gagal memuat halaman Jelajah. Coba lagi." else null,
            )
        }
    }

    /**
     * Instant Stale-While-Revalidate Library loader:
     * - Never flashes a blocking loading spinner if playlists/albums are already cached!
     * - Silently refreshes in background only if cache is older than 2 minutes or `force = true`.
     */
    fun loadLibrary(force: Boolean = false) {
        refreshStats(force = force)
        if (session.value == null || settings.value.offlineMode) return
        val now = System.currentTimeMillis()
        val cur = _library.value
        val hasCached = cur.playlists.isNotEmpty() || cur.albums.isNotEmpty() || cur.uploads.isNotEmpty()
        if (!force && hasCached && now - lastLibraryFetchMs < 120_000L) return
        if (libraryJob?.isActive == true && !force) return

        libraryJob?.cancel()
        libraryJob = viewModelScope.launch {
            _library.update {
                it.copy(
                    loading = !hasCached,
                    refreshing = hasCached,
                    error = null,
                    syncedPlaylistIds = container.database.listSyncedPlaylistIds(),
                )
            }
            val plDef = async { runCatching { container.musicRepository.savedPlaylists() }.getOrNull() }
            val alDef = async { runCatching { container.musicRepository.savedAlbums() }.getOrNull() }
            val upDef = async { runCatching { container.musicRepository.uploads() }.getOrNull() }
            val playlists = plDef.await()
            val albums = alDef.await()
            val uploads = upDef.await()
            lastLibraryFetchMs = System.currentTimeMillis()
            _library.update { prev ->
                prev.copy(
                    playlists = playlists ?: prev.playlists,
                    albums = albums ?: prev.albums,
                    uploads = uploads ?: prev.uploads,
                    loading = false,
                    refreshing = false,
                    error = if (playlists == null && albums == null && prev.playlists.isEmpty() && prev.albums.isEmpty()) {
                        "Gagal memuat koleksi cloud. Ketuk Muat Ulang."
                    } else null,
                )
            }
        }
    }

    fun scanLocalMusic(showFeedback: Boolean = true) {
        val s = settings.value
        if (!s.localMusicEnabled) {
            _library.update { it.copy(localTracks = emptyList()) }
            return
        }
        viewModelScope.launch {
            val found = LocalMusicScanner.scanDeviceMusic(container.appContext, s.localMusicFolders)
            _library.update { it.copy(localTracks = found) }
            if (showFeedback && found.isNotEmpty()) {
                showToast("Ditemukan ${found.size} lagu lokal di perangkat")
            }
        }
    }

    fun discoverLocalAudioFolders() {
        viewModelScope.launch {
            _localAudioFolders.value = LocalMusicScanner.discoverAudioFolders(container.appContext)
        }
    }

    fun setLocalMusicEnabled(on: Boolean) {
        viewModelScope.launch {
            container.preferences.setLocalMusicEnabled(on)
            if (!on) {
                _library.update { it.copy(localTracks = emptyList()) }
                showToast("Pemindaian musik lokal eksternal dimatikan")
            } else {
                val found = LocalMusicScanner.scanDeviceMusic(container.appContext, settings.value.localMusicFolders)
                _library.update { it.copy(localTracks = found) }
                showToast("Musik lokal eksternal diaktifkan (${found.size} lagu)")
            }
        }
    }

    fun setLocalMusicFolders(folders: Set<String>) {
        viewModelScope.launch {
            container.preferences.setLocalMusicFolders(folders)
            if (settings.value.localMusicEnabled) {
                val found = LocalMusicScanner.scanDeviceMusic(container.appContext, folders)
                _library.update { it.copy(localTracks = found) }
                showToast(
                    if (folders.isEmpty()) "Filter otomatis aktif (${found.size} lagu)"
                    else "${folders.size} folder dipilih (${found.size} lagu)"
                )
            }
        }
    }

    fun dismissCapsuleForMonth(monthKey: String) {
        viewModelScope.launch {
            container.preferences.setDismissedCapsuleMonth(monthKey)
        }
    }

    fun openOfflinePlaylistDetail(record: OfflinePlaylistRecord) {
        val tracks = record.tracks.map { it.track }
        val col = CollectionDetail(
            id = "offline:${record.id}",
            title = record.title,
            subtitle = "${tracks.size} lagu tersimpan offline",
            thumbs = record.thumbUrl?.let { listOf(com.dmusic.app.core.model.Thumb(it, 544, 544)) }.orEmpty(),
            tracks = tracks,
            isAlbum = record.isAlbum,
            isEditable = false,
        )
        detailJob?.cancel()
        _detail.value = DetailUiState(
            target = Target.Playlist(col.id),
            collection = col,
            isAutoSynced = false,
            loading = false,
        )
    }

    fun openAllOfflinePlaylist() {
        val dls = downloads.value
        val tracks = dls.map { it.track }
        val firstThumb = dls.firstOrNull()?.let { dl ->
            dl.thumbPath?.takeIf { File(it).exists() }?.let { "file://$it" } ?: dl.track.bestThumbUrl(544)
        }
        val col = CollectionDetail(
            id = "offline:all",
            title = "Offline",
            subtitle = "${tracks.size} lagu unduhan",
            thumbs = firstThumb?.let { listOf(com.dmusic.app.core.model.Thumb(it, 544, 544)) }.orEmpty(),
            tracks = tracks,
            isAlbum = false,
            isEditable = false,
        )
        detailJob?.cancel()
        _detail.value = DetailUiState(
            target = Target.Playlist(col.id),
            collection = col,
            isAutoSynced = false,
            loading = false,
        )
    }

    fun deleteOfflinePlaylist(playlistId: String) {
        container.downloadManager.deleteOfflinePlaylist(playlistId)
    }

    fun refreshStats(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastStatsFetchMs < 10_000L && _stats.value.totalPlays > 0) return
        viewModelScope.launch(Dispatchers.IO) {
            lastStatsFetchMs = System.currentTimeMillis()
            _stats.value = container.database.getListeningStats()
            _monthlyCapsules.value = container.database.getMonthlyCapsules()
        }
    }

    fun showToast(
        message: String,
        isError: Boolean = false,
        undoLabel: String? = null,
        onUndo: (() -> Unit)? = null,
    ) {
        if (message.isBlank()) return
        val item = ActionToast(
            id = System.nanoTime(),
            message = message,
            isError = isError,
            undoLabel = undoLabel,
            onUndo = onUndo,
        )
        _toast.value = item
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(if (onUndo != null) 4200L else 2500L)
            if (_toast.value?.id == item.id) {
                _toast.value = null
            }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _toast.value = null
    }

    fun removeFromQueueWithUndo(index: Int) {
        val removed = container.playerController.removeFromQueue(index) ?: return
        showToast(
            message = "Dihapus dari antrean: ${removed.title}",
            undoLabel = "Urungkan",
            onUndo = {
                container.playerController.restoreQueueItem(index, removed)
                dismissToast()
            },
        )
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        container.playerController.moveQueueItem(fromIndex, toIndex)
    }

    fun selectVideoQuality(option: StreamResolverClient.VideoQualityOption) {
        container.playerController.selectVideoQuality(option)
        viewModelScope.launch {
            container.preferences.setPreferredVideoHeight(if (option.isAuto) 0 else option.height)
        }
        showToast("Resolusi video: ${option.label}")
    }

    fun adjustCurrentSongLyricOffset(deltaMs: Int) {
        val next = container.playerController.adjustSongLyricOffset(deltaMs, settings.value.lyricOffsetMs)
        showToast("Offset lirik lagu ini: ${if (next >= 0) "+$next" else "$next"} ms")
    }

    // ------------------------------------------------------------------ Related & Comments Tabs

    fun loadRelatedForCurrent() {
        val videoId = playbackState.value.currentTrack?.id ?: return
        if (settings.value.offlineMode || playbackState.value.currentTrack?.localUri != null) return
        if (_related.value.videoId == videoId && (_related.value.shelves.isNotEmpty() || _related.value.loading)) return
        relatedJob?.cancel()
        relatedJob = viewModelScope.launch {
            _related.value = RelatedUiState(videoId = videoId, loading = true)
            runCatching { container.musicRepository.relatedShelves(videoId) }
                .onSuccess { shelves ->
                    _related.value = RelatedUiState(videoId = videoId, shelves = shelves, loading = false)
                }
                .onFailure { e ->
                    _related.value = RelatedUiState(
                        videoId = videoId,
                        loading = false,
                        error = friendlyNetworkError(e, "Gagal memuat lagu terkait"),
                    )
                }
        }
    }

    fun loadCommentsForCurrent(force: Boolean = false) {
        val videoId = playbackState.value.currentTrack?.id ?: return
        if (settings.value.offlineMode || playbackState.value.currentTrack?.localUri != null) return
        if (!force && _comments.value.videoId == videoId && (_comments.value.comments.isNotEmpty() || _comments.value.loading || _comments.value.commentsDisabled)) return
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            _comments.value = CommentsUiState(videoId = videoId, loading = true)
            runCatching { container.musicRepository.comments(videoId) }
                .onSuccess { page ->
                    if (_comments.value.videoId != videoId) return@onSuccess
                    _comments.value = CommentsUiState(
                        videoId = videoId,
                        comments = page.comments.distinctBy { it.id },
                        countText = page.countText,
                        createParams = page.createParams,
                        nextToken = page.nextToken,
                        sortTopToken = page.sortTopToken,
                        sortNewestToken = page.sortNewestToken,
                        commentsDisabled = page.commentsDisabled,
                        loading = false,
                    )
                }
                .onFailure { e ->
                    if (_comments.value.videoId != videoId) return@onFailure
                    _comments.value = CommentsUiState(
                        videoId = videoId,
                        loading = false,
                        error = friendlyNetworkError(e, "Gagal memuat komentar"),
                    )
                }
        }
    }

    fun sortComments(newest: Boolean) {
        val cur = _comments.value
        val targetVid = cur.videoId
        val token = if (newest) cur.sortNewestToken else cur.sortTopToken
        if (token.isNullOrBlank()) return
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            _comments.update { it.copy(loading = true, sortNewest = newest, error = null) }
            runCatching { container.musicRepository.commentsPage(token, depth = 0) }
                .onSuccess { page ->
                    _comments.update { st ->
                        if (st.videoId != targetVid) return@update st
                        st.copy(
                            comments = page.comments.distinctBy { it.id },
                            repliesByCommentId = emptyMap(),
                            nextToken = page.nextToken,
                            loading = false,
                        )
                    }
                }
                .onFailure { e ->
                    _comments.update { st ->
                        if (st.videoId != targetVid) return@update st
                        st.copy(loading = false, error = friendlyNetworkError(e, "Gagal mengurutkan komentar"))
                    }
                }
        }
    }

    fun loadMoreComments() {
        val cur = _comments.value
        val targetVid = cur.videoId
        val token = cur.nextToken ?: return
        if (cur.loadingMore || cur.loading) return
        viewModelScope.launch {
            _comments.update { it.copy(loadingMore = true) }
            runCatching { container.musicRepository.commentsPage(token, depth = 0) }
                .onSuccess { page ->
                    _comments.update { st ->
                        if (st.videoId != targetVid) return@update st
                        val existingIds = st.comments.map { it.id }.toSet()
                        st.copy(
                            comments = st.comments + page.comments.distinctBy { it.id }.filter { it.id !in existingIds },
                            nextToken = page.nextToken,
                            loadingMore = false,
                        )
                    }
                }
                .onFailure {
                    _comments.update { st -> if (st.videoId == targetVid) st.copy(loadingMore = false) else st }
                }
        }
    }

    fun loadCommentReplies(comment: TrackComment) {
        val targetVid = _comments.value.videoId
        val token = comment.repliesToken ?: return
        if (comment.id in _comments.value.loadingRepliesIds) return
        viewModelScope.launch {
            _comments.update { it.copy(loadingRepliesIds = it.loadingRepliesIds + comment.id) }
            runCatching { container.musicRepository.commentsPage(token, depth = 1) }
                .onSuccess { page ->
                    _comments.update { st ->
                        if (st.videoId != targetVid) return@update st
                        st.copy(
                            repliesByCommentId = st.repliesByCommentId + (comment.id to page.comments.distinctBy { it.id }),
                            loadingRepliesIds = st.loadingRepliesIds - comment.id,
                        )
                    }
                }
                .onFailure {
                    _comments.update { st -> if (st.videoId == targetVid) st.copy(loadingRepliesIds = st.loadingRepliesIds - comment.id) else st }
                    showToast("Gagal memuat balasan komentar", isError = true)
                }
        }
    }

    fun postComment(text: String) {
        val targetVid = _comments.value.videoId
        val params = _comments.value.createParams ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _comments.update { it.copy(sending = true) }
            runCatching { container.musicRepository.postComment(params, clean) }
                .onSuccess {
                    val accName = session.value?.accountName ?: "Anda"
                    val localComment = TrackComment(
                        id = "local_${System.nanoTime()}",
                        author = accName,
                        avatarUrl = session.value?.avatarUrl.orEmpty(),
                        publishedTime = "Baru saja",
                        text = clean,
                    )
                    _comments.update { st ->
                        if (st.videoId != targetVid) return@update st
                        st.copy(comments = listOf(localComment) + st.comments, sending = false)
                    }
                    showToast("Komentar terkirim")
                }
                .onFailure { e ->
                    _comments.update { st -> if (st.videoId == targetVid) st.copy(sending = false) else st }
                    showToast("Gagal mengirim komentar: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun postCommentReply(parent: TrackComment, text: String) {
        val params = parent.replyParams ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _comments.update { it.copy(sending = true) }
            runCatching { container.musicRepository.postCommentReply(params, clean) }
                .onSuccess {
                    val accName = session.value?.accountName ?: "Anda"
                    val localReply = TrackComment(
                        id = "local_reply_${System.nanoTime()}",
                        author = accName,
                        avatarUrl = session.value?.avatarUrl.orEmpty(),
                        publishedTime = "Baru saja",
                        text = clean,
                        depth = 1,
                    )
                    _comments.update { st ->
                        val prev = st.repliesByCommentId[parent.id].orEmpty()
                        st.copy(
                            repliesByCommentId = st.repliesByCommentId + (parent.id to (prev + localReply)),
                            sending = false,
                        )
                    }
                    showToast("Balasan terkirim")
                }
                .onFailure { e ->
                    _comments.update { it.copy(sending = false) }
                    showToast("Gagal membalas: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun toggleLikeComment(comment: TrackComment) {
        val action = if (comment.isLiked) comment.unlikeAction else comment.likeAction
        if (action.isNullOrBlank()) {
            showToast("Masuk akun Google untuk menyukai komentar")
            return
        }
        val toggled = comment.copy(isLiked = !comment.isLiked)
        _comments.update { st ->
            st.copy(
                comments = st.comments.map { if (it.id == comment.id) toggled else it },
                repliesByCommentId = st.repliesByCommentId.mapValues { (_, list) ->
                    list.map { if (it.id == comment.id) toggled else it }
                },
            )
        }
        viewModelScope.launch {
            runCatching { container.musicRepository.performCommentAction(action) }
        }
    }

    // ------------------------------------------------------------------ Playlist Management (Local Offline + YouTube Music) & Auto-Sync

    private fun localPlaylistToCollection(rec: LocalPlaylistRecord): CollectionDetail = CollectionDetail(
        id = rec.id,
        title = rec.title,
        subtitle = buildString {
            append("${rec.tracks.size} lagu · Playlist Lokal Offline")
            if (rec.description.isNotBlank()) append(" · ${rec.description}")
        },
        description = rec.description,
        thumbs = rec.thumbUrl?.let { listOf(com.dmusic.app.core.model.Thumb(it, 544, 544)) }.orEmpty(),
        tracks = rec.tracks,
        isAlbum = false,
        isEditable = true,
    )

    fun refreshLocalPlaylists() {
        viewModelScope.launch(Dispatchers.IO) {
            _localPlaylists.value = container.database.listLocalPlaylists()
        }
    }

    fun createLocalPlaylist(
        title: String,
        description: String = "",
        initialTracks: List<Track> = emptyList(),
        openAfter: Boolean = false,
    ) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val created = container.database.createLocalPlaylist(clean, description, initialTracks)
            _localPlaylists.value = container.database.listLocalPlaylists()
            if (openAfter) {
                openLocalPlaylistDetail(created)
            }
            showToast(
                if (initialTracks.isEmpty()) "Playlist lokal \"$clean\" dibuat"
                else "Playlist lokal \"$clean\" disimpan (${initialTracks.size} lagu)"
            )
        }
    }

    fun saveCurrentQueueAsLocalPlaylist(title: String) {
        val queue = playbackState.value.queue
        if (queue.isEmpty()) {
            showToast("Antrean kosong", isError = true)
            return
        }
        val clean = title.trim().ifBlank { "Antrean · ${queue.first().title}" }
        createLocalPlaylist(
            title = clean,
            description = "Disimpan dari antrean putar",
            initialTracks = queue,
            openAfter = false,
        )
    }

    fun openLocalPlaylistDetail(record: LocalPlaylistRecord) {
        detailJob?.cancel()
        val col = localPlaylistToCollection(record)
        _detail.value = DetailUiState(
            target = Target.Playlist(record.id),
            collection = col,
            isAutoSynced = false,
            loading = false,
        )
    }

    fun moveLocalPlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) {
        if (!playlistId.startsWith("local:")) return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = container.database.moveLocalPlaylistTrack(playlistId, fromIndex, toIndex)
            val all = container.database.listLocalPlaylists()
            _localPlaylists.value = all
            val rec = all.firstOrNull { it.id == playlistId }
            _detail.update { cur ->
                if (cur?.collection?.id == playlistId && rec != null) {
                    cur.copy(collection = localPlaylistToCollection(rec))
                } else cur?.copy(collection = cur.collection?.copy(tracks = updated))
            }
        }
    }

    fun exportLocalPlaylistToUri(playlistId: String, uri: Uri, asM3u8: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val rec = container.database.getLocalPlaylist(playlistId)
                    ?: error("Playlist lokal tidak ditemukan")
                val dlMap = container.downloadManager.downloads.value.associateBy { it.track.id }
                val text = if (asM3u8) {
                    com.dmusic.app.core.database.MusicDatabase.exportLocalPlaylistM3u8(rec, dlMap)
                } else {
                    com.dmusic.app.core.database.MusicDatabase.exportLocalPlaylistJson(rec)
                }
                container.appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                } ?: error("Gagal menulis berkas ekspor")
                rec.title
            }.onSuccess { name ->
                val ext = if (asM3u8) ".m3u8" else ".json"
                showToast("Playlist \"$name\" diekspor ($ext)")
            }.onFailure { e ->
                showToast("Gagal mengekspor playlist: ${e.message ?: "coba lagi"}", isError = true)
            }
        }
    }

    fun importLocalPlaylistFromUri(uri: Uri, fallbackName: String = "Playlist Impor") {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = container.appContext.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("Tidak dapat membaca berkas playlist")
                val (title, tracks) = com.dmusic.app.core.database.MusicDatabase.parseImportedPlaylist(fallbackName, raw)
                if (tracks.isEmpty()) error("Tidak ada lagu yang ditemukan di dalam berkas")
                val created = container.database.createLocalPlaylist(
                    title = title,
                    description = "Diimpor secara lokal",
                    initialTracks = tracks,
                )
                _localPlaylists.value = container.database.listLocalPlaylists()
                created
            }.onSuccess { created ->
                openLocalPlaylistDetail(created)
                showToast("Playlist \"${created.title}\" diimpor (${created.tracks.size} lagu)")
            }.onFailure { e ->
                showToast("Gagal mengimpor playlist: ${e.message ?: "format tidak dikenali"}", isError = true)
            }
        }
    }

    fun createPlaylist(title: String, initialTrack: Track? = null) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        if (session.value == null || settings.value.offlineMode) {
            createLocalPlaylist(clean, initialTracks = listOfNotNull(initialTrack))
            return
        }
        viewModelScope.launch {
            runCatching {
                container.musicRepository.createPlaylist(clean, listOfNotNull(initialTrack?.id))
            }.onSuccess {
                showToast("Playlist \"$clean\" dibuat")
                loadLibrary(force = true)
            }.onFailure { e ->
                showToast("Gagal membuat playlist: ${e.message ?: "periksa login"}", isError = true)
            }
        }
    }

    fun editCurrentPlaylist(playlistId: String, newTitle: String, newDescription: String) {
        if (playlistId.startsWith("local:")) {
            viewModelScope.launch(Dispatchers.IO) {
                container.database.renameLocalPlaylist(playlistId, newTitle, newDescription)
                val all = container.database.listLocalPlaylists()
                _localPlaylists.value = all
                val rec = all.firstOrNull { it.id == playlistId }
                if (rec != null) {
                    _detail.update { cur ->
                        if (cur?.collection?.id == playlistId) cur.copy(collection = localPlaylistToCollection(rec)) else cur
                    }
                }
                showToast("Playlist lokal diperbarui")
            }
            return
        }
        viewModelScope.launch {
            runCatching { container.musicRepository.editPlaylist(playlistId, newTitle, newDescription) }
                .onSuccess {
                    _detail.update { cur ->
                        cur?.copy(collection = cur.collection?.copy(title = newTitle.trim(), description = newDescription.trim()))
                    }
                    showToast("Playlist diperbarui")
                    loadLibrary(force = true)
                }
                .onFailure { e ->
                    showToast("Gagal mengubah playlist: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun deletePlaylist(playlistId: String) {
        if (playlistId.startsWith("local:")) {
            viewModelScope.launch(Dispatchers.IO) {
                container.database.deleteLocalPlaylist(playlistId)
                _localPlaylists.value = container.database.listLocalPlaylists()
                closeDetail()
                showToast("Playlist lokal dihapus")
            }
            return
        }
        viewModelScope.launch {
            runCatching { container.musicRepository.deletePlaylist(playlistId) }
                .onSuccess {
                    closeDetail()
                    showToast("Playlist dihapus")
                    loadLibrary(force = true)
                }
                .onFailure { e ->
                    showToast("Gagal menghapus playlist: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun addTrackToPlaylist(playlistId: String, playlistTitle: String, track: Track) {
        if (playlistId.startsWith("local:")) {
            viewModelScope.launch(Dispatchers.IO) {
                val added = container.database.addTrackToLocalPlaylist(playlistId, track)
                val all = container.database.listLocalPlaylists()
                _localPlaylists.value = all
                val rec = all.firstOrNull { it.id == playlistId }
                if (rec != null) {
                    _detail.update { cur ->
                        if (cur?.collection?.id == playlistId) cur.copy(collection = localPlaylistToCollection(rec)) else cur
                    }
                }
                showToast(
                    if (added) "Disimpan ke \"$playlistTitle\" (Lokal)"
                    else "\"${track.title}\" sudah ada di \"$playlistTitle\""
                )
            }
            return
        }
        viewModelScope.launch {
            runCatching { container.musicRepository.addTracksToPlaylist(playlistId, listOf(track.id)) }
                .onSuccess {
                    showToast("Disimpan ke \"$playlistTitle\"")
                }
                .onFailure { e ->
                    showToast("Gagal menyimpan ke playlist: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, track: Track) {
        if (playlistId.startsWith("local:")) {
            viewModelScope.launch(Dispatchers.IO) {
                container.database.removeTrackFromLocalPlaylist(playlistId, track.id)
                val all = container.database.listLocalPlaylists()
                _localPlaylists.value = all
                val rec = all.firstOrNull { it.id == playlistId }
                if (rec != null) {
                    _detail.update { cur ->
                        if (cur?.collection?.id == playlistId) cur.copy(collection = localPlaylistToCollection(rec)) else cur
                    }
                }
                showToast("Dihapus dari playlist: ${track.title}")
            }
            return
        }
        viewModelScope.launch {
            runCatching { container.musicRepository.removeTrackFromPlaylist(playlistId, track.id, track.setVideoId) }
                .onSuccess {
                    _detail.update { cur ->
                        cur?.copy(
                            collection = cur.collection?.copy(
                                tracks = cur.collection.tracks.filterNot { it.id == track.id && (track.setVideoId == null || it.setVideoId == track.setVideoId) }
                            )
                        )
                    }
                    showToast("Dihapus dari playlist: ${track.title}")
                }
                .onFailure { e ->
                    showToast("Gagal menghapus dari playlist: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun toggleAutoSyncPlaylist(col: CollectionDetail) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentlySynced = container.database.isPlaylistAutoSynced(col.id)
            val next = !currentlySynced
            container.database.setPlaylistAutoSync(col.id, col.title, next)
            val updatedIds = container.database.listSyncedPlaylistIds()
            _library.update { it.copy(syncedPlaylistIds = updatedIds) }
            _detail.update { cur -> if (cur?.collection?.id == col.id) cur.copy(isAutoSynced = next) else cur }
            if (next) {
                container.downloadManager.registerOfflinePlaylist(col)
                val missing = col.tracks.filterNot { container.downloadManager.isDownloaded(it.id) }
                showToast(
                    if (missing.isEmpty()) "Sinkronisasi offline aktif (semua lagu sudah tersimpan)"
                    else "Sinkronisasi aktif — mengunduh ${missing.size} lagu baru"
                )
                missing.forEach { downloadTrack(it) }
            } else {
                showToast("Sinkronisasi offline otomatis dimatikan")
            }
        }
    }

    // ------------------------------------------------------------------ Song Recognition (Shazam)

    fun startSongRecognition() {
        if (settings.value.offlineMode) {
            showToast("Matikan Mode Offline untuk mengenali lagu", isError = true)
            return
        }
        recognizeJob?.cancel()
        if (playbackState.value.isPlaying) {
            container.playerController.togglePlayPause()
        }
        recognizeJob = viewModelScope.launch {
            container.songRecognizer.startListening()
        }
    }

    fun cancelSongRecognition() {
        recognizeJob?.cancel()
        container.songRecognizer.cancel()
    }

    fun resetSongRecognition() {
        recognizeJob?.cancel()
        container.songRecognizer.reset()
    }

    // ------------------------------------------------------------------ Acoustic Hum-to-Search (YIN Pitch Contour)

    fun startHumPitchRecognition() {
        humRecognizeJob?.cancel()
        recognizeJob?.cancel()
        container.songRecognizer.cancel()
        if (playbackState.value.isPlaying) {
            container.playerController.togglePlayPause()
        }
        humRecognizeJob = viewModelScope.launch {
            container.humPitchRecognizer.startHummingCapture()
        }
    }

    fun cancelHumPitchRecognition() {
        humRecognizeJob?.cancel()
        container.humPitchRecognizer.cancel()
    }

    fun resetHumPitchRecognition() {
        humRecognizeJob?.cancel()
        container.humPitchRecognizer.reset()
    }

    fun saveHumContourForCurrentTrack(contour: MelodyContour) {
        val track = playbackState.value.currentTrack
        if (track == null) {
            showToast("Putar lagu terlebih dahulu untuk menyimpan pola melodinya", isError = true)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = container.humPitchRecognizer.saveLastContourForTrack(track, contour)
            if (ok) {
                showToast("Pola melodi disimpan offline untuk \"${track.title}\"")
            } else {
                showToast("Kontur melodi terlalu pendek untuk disimpan", isError = true)
            }
        }
    }

    // ------------------------------------------------------------------ Managed Audio Cache & Health Diagnostics

    fun setSmoothAudioDucking(on: Boolean) = viewModelScope.launch {
        container.preferences.setSmoothAudioDucking(on)
        showToast(if (on) "Audio Focus Ducking halus diaktifkan" else "Audio Focus Ducking standar")
    }

    fun setAudioCacheLimitMb(mb: Int) = viewModelScope.launch {
        container.preferences.setAudioCacheLimitMb(mb)
        container.audioDiskCache.updateQuotaMb(mb)
        container.healthManager.refreshSnapshot()
        showToast("Batas cache audio disk: ${AudioDiskCacheManager.formatQuotaLabel(mb)}")
    }

    fun refreshAppHealth() = viewModelScope.launch {
        container.healthManager.refreshSnapshot()
    }

    fun clearAudioDiskCache() = viewModelScope.launch {
        val freed = container.healthManager.clearAudioCache()
        showToast("Cache audio dibersihkan (${AppHealthManager.formatBytes(freed)})")
    }

    fun clearImageDiskCache() = viewModelScope.launch {
        val freed = container.healthManager.clearImageCache()
        showToast("Cache sampul dibersihkan (${AppHealthManager.formatBytes(freed)})")
    }

    fun clearLyricsDiskCache() = viewModelScope.launch {
        val freed = container.healthManager.clearLyricsCache()
        showToast("Cache lirik dibersihkan (${AppHealthManager.formatBytes(freed)})")
    }

    fun clearOkHttpDiskCache() = viewModelScope.launch {
        val freed = container.healthManager.clearOkHttpCache()
        showToast("Cache jaringan OkHttp dibersihkan (${AppHealthManager.formatBytes(freed)})")
    }

    fun optimizeAppHealthNow() = viewModelScope.launch {
        val freed = container.healthManager.optimizeNow()
        showToast("Memori & jaringan dioptimalkan (${AppHealthManager.formatBytes(freed)} dibebaskan)")
    }

    // ------------------------------------------------------------------ Spotify Transfer

    fun startSpotifyTransfer(rawUrl: String) {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return
        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _spotifyTransfer.value = SpotifyTransferUiState(
                running = true,
                statusText = "Membaca daftar lagu dari Spotify...",
            )
            runCatching {
                val (name, tracks) = container.spotifyTransfer.fetchSpotifyTracks(clean)
                _spotifyTransfer.update {
                    it.copy(statusText = "Mencocokkan ${tracks.size} lagu ke YouTube Music...", totalCount = tracks.size)
                }
                container.spotifyTransfer.matchOnYouTubeMusic(name, tracks) { done, total ->
                    _spotifyTransfer.update {
                        it.copy(doneCount = done, totalCount = total, statusText = "Mencocokkan $done / $total lagu...")
                    }
                }
            }.onSuccess { res ->
                _spotifyTransfer.value = SpotifyTransferUiState(
                    running = false,
                    statusText = "Berhasil mencocokkan ${res.matchedTracks.size} dari ${res.sourceTracks.size} lagu",
                    doneCount = res.sourceTracks.size,
                    totalCount = res.sourceTracks.size,
                    result = res,
                )
            }.onFailure { e ->
                _spotifyTransfer.value = SpotifyTransferUiState(
                    running = false,
                    error = e.message ?: "Gagal membaca tautan Spotify",
                )
            }
        }
    }

    fun saveTransferredPlaylistToYtm() {
        val res = _spotifyTransfer.value.result ?: return
        if (res.matchedTracks.isEmpty()) return
        if (session.value == null) {
            showToast("Masuk akun Google terlebih dahulu untuk menyimpan playlist", isError = true)
            return
        }
        viewModelScope.launch {
            _spotifyTransfer.update { it.copy(savingPlaylist = true) }
            runCatching {
                val ids = res.matchedTracks.map { it.id }
                val firstBatch = ids.take(100)
                val newId = container.musicRepository.createPlaylist(res.playlistName, firstBatch)
                ids.drop(100).chunked(100).forEach { chunk ->
                    container.musicRepository.addTracksToPlaylist(newId, chunk)
                }
                newId
            }.onSuccess {
                _spotifyTransfer.update { it.copy(savingPlaylist = false) }
                showToast("Playlist \"${res.playlistName}\" disimpan ke YouTube Music!")
                loadLibrary(force = true)
            }.onFailure { e ->
                _spotifyTransfer.update { it.copy(savingPlaylist = false) }
                showToast("Gagal menyimpan playlist: ${e.message ?: "coba lagi"}", isError = true)
            }
        }
    }

    fun clearSpotifyTransfer() {
        transferJob?.cancel()
        _spotifyTransfer.value = SpotifyTransferUiState()
    }

    // ------------------------------------------------------------------ Community Theme Marketplace & Import

    fun loadCommunityThemes() {
        if (_communityThemes.value.loading) return
        viewModelScope.launch {
            _communityThemes.update {
                it.copy(
                    loading = true,
                    error = null,
                    installedIds = container.themeMarketplace.installedCustomIds(),
                )
            }
            runCatching { container.themeMarketplace.fetchPopularThemes() }
                .onSuccess { list ->
                    _communityThemes.update {
                        it.copy(
                            items = list,
                            installedIds = container.themeMarketplace.installedCustomIds(),
                            loading = false,
                        )
                    }
                }
                .onFailure { e ->
                    _communityThemes.update {
                        it.copy(
                            loading = false,
                            error = friendlyNetworkError(e, "Gagal memuat Tema Komunitas"),
                        )
                    }
                }
        }
    }

    fun installCommunityTheme(slug: String) {
        viewModelScope.launch {
            _communityThemes.update { it.copy(installingSlug = slug) }
            runCatching { container.themeMarketplace.installFromMarketplace(slug) }
                .onSuccess { preset ->
                    container.reloadThemes()
                    setTheme(preset.id)
                    _communityThemes.update {
                        it.copy(
                            installingSlug = null,
                            installedIds = container.themeMarketplace.installedCustomIds(),
                        )
                    }
                }
                .onFailure { e ->
                    _communityThemes.update { it.copy(installingSlug = null) }
                    showToast("Gagal memasang tema: ${e.message ?: "coba lagi"}", isError = true)
                }
        }
    }

    fun importThemeJsonUri(uri: Uri) {
        viewModelScope.launch {
            runCatching { container.themeMarketplace.importFromUri(uri) }
                .onSuccess { preset ->
                    container.reloadThemes()
                    setTheme(preset.id)
                    _communityThemes.update { it.copy(installedIds = container.themeMarketplace.installedCustomIds()) }
                }
                .onFailure { e ->
                    showToast("Berkas tema tidak valid: ${e.message ?: "periksa format JSON"}", isError = true)
                }
        }
    }

    fun deleteCustomTheme(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (container.themeMarketplace.deleteCustomTheme(id)) {
                container.reloadThemes()
                if (settings.value.themeId == id) {
                    container.preferences.setThemeId("aeri")
                }
                _communityThemes.update { it.copy(installedIds = container.themeMarketplace.installedCustomIds()) }
                showToast("Tema kustom dihapus")
            }
        }
    }

    // ------------------------------------------------------------------ Multi-Channel Switcher

    fun loadAccountChannels() {
        if (session.value == null) return
        viewModelScope.launch {
            runCatching { container.musicRepository.channels() }
                .onSuccess { list -> _channels.value = list }
                .onFailure { showToast("Gagal memuat daftar channel", isError = true) }
        }
    }

    fun selectAccountChannel(channel: AccountChannel) {
        container.musicApi.switchChannel(channel.pageId, channel.name, channel.handle)
        _channels.update { list -> list.map { it.copy(isSelected = it.pageId == channel.pageId) } }
        showToast("Beralih ke channel ${channel.name}")
        loadHome()
        loadLibrary(force = true)
    }

    // ------------------------------------------------------------------ Clickable Artist / Album from Now Playing

    fun openArtistFromTrack(
        track: Track,
        link: Link? = track.artists.firstOrNull(),
        onSwitchToSearch: () -> Unit = {},
        onOpened: () -> Unit = {},
    ) {
        val targetLink = link ?: track.artists.firstOrNull() ?: return
        if (!targetLink.id.isNullOrBlank()) {
            openTarget(Target.Artist(targetLink.id))
            onOpened()
            return
        }
        val cleanName = targetLink.name.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
        if (cleanName.isBlank() || cleanName.equals("Unknown Artist", true)) return
        showToast("Membuka artis $cleanName...")
        viewModelScope.launch {
            val foundArtist = withTimeoutOrNull(5_000L) {
                runCatching {
                    container.musicRepository.searchCards(cleanName, SearchFilter.Artists)
                        .firstOrNull { it.target is Target.Artist }
                }.getOrNull()
            }
            val artistTarget = foundArtist?.target as? Target.Artist
            if (artistTarget != null) {
                openTarget(artistTarget)
                onOpened()
            } else {
                onSwitchToSearch()
                submitSearch(cleanName)
                onOpened()
            }
        }
    }

    fun openAlbumFromTrack(
        track: Track,
        onSwitchToSearch: () -> Unit = {},
        onOpened: () -> Unit = {},
    ) {
        val alb = track.album ?: return
        if (!alb.id.isNullOrBlank()) {
            openTarget(Target.Album(alb.id))
            onOpened()
            return
        }
        val query = "${alb.name} ${track.artists.firstOrNull()?.name.orEmpty()}".trim()
        showToast("Membuka album ${alb.name}...")
        viewModelScope.launch {
            val found = withTimeoutOrNull(5_000L) {
                runCatching {
                    container.musicRepository.searchCards(query, SearchFilter.Albums)
                        .firstOrNull { it.target is Target.Album }
                }.getOrNull()
            }
            val target = found?.target as? Target.Album
            if (target != null) {
                openTarget(target)
                onOpened()
            } else {
                onSwitchToSearch()
                submitSearch(query)
                onOpened()
            }
        }
    }

    // ------------------------------------------------------------------ Existing History, Downloads & Search

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.clearHistory()
            _stats.value = container.database.getListeningStats()
            _monthlyCapsules.value = emptyList()
            showToast("Riwayat & statistik putar dihapus")
        }
    }

    fun recordSearchHistoryTrack(track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.addSearchHistoryTrack(track)
            _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
        }
    }

    fun recordSearchHistoryCard(card: Card) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.addSearchHistoryCard(card)
            _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.deleteSearchHistoryItem(query)
            _searchHistory.value = container.database.listSearchHistory()
            _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
        }
    }

    fun deleteSearchHistoryEntry(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.deleteSearchHistoryEntry(key)
            _searchHistory.value = container.database.listSearchHistory()
            _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.clearSearchHistory()
            _searchHistory.value = emptyList()
            _searchHistoryEntries.value = emptyList()
            showToast("Riwayat pencarian dihapus")
        }
    }

    fun downloadTrack(track: Track, allowMeteredOverride: Boolean = false) {
        val s = settings.value
        container.downloadManager.downloadTrack(
            track = track,
            preferOpus = s.downloadOpus,
            exportToMusicFolder = true,
            customFolderUri = s.downloadFolderUri,
            folderLabel = s.downloadFolderLabel,
            wantRomanization = true,
            wantTranslation = true,
            translationTargetLang = s.translationTargetLang,
            wifiOnly = s.downloadWifiOnly,
            isCurrentlyMetered = container.networkMonitor.isMetered,
            allowMeteredOverride = allowMeteredOverride,
        )
    }

    fun pauseDownload(videoId: String) = container.downloadManager.pauseDownload(videoId)
    fun resumeDownload(videoId: String, allowMeteredOverride: Boolean = false) =
        container.downloadManager.resumeDownload(videoId, allowMeteredOverride = allowMeteredOverride)
    fun retryDownload(videoId: String) = container.downloadManager.retryDownload(videoId)
    fun cancelDownload(videoId: String) = container.downloadManager.cancelDownload(videoId)
    fun pauseAllDownloads() = container.downloadManager.pauseAllDownloads()
    fun resumeAllDownloads(allowMeteredOverride: Boolean = false) =
        container.downloadManager.resumeAllDownloads(allowMeteredOverride = allowMeteredOverride)

    fun saveDownloadFolderFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
                val rawDocId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
                val cleanLabel = rawDocId
                    .substringAfter(':', rawDocId)
                    .trim('/')
                    .ifBlank { "Folder Kustom" }
                container.preferences.setDownloadFolder(uri.toString(), cleanLabel)
                showToast("Folder unduhan: $cleanLabel")
            }.onFailure {
                showToast("Gagal memilih folder unduhan", isError = true)
            }
        }
    }

    fun resetDownloadFolder() {
        viewModelScope.launch {
            container.preferences.setDownloadFolder("", "Music/D'Music")
            showToast("Folder unduhan dikembalikan ke Music/D'Music")
        }
    }

    fun downloadAll(tracks: List<Track>, collection: CollectionDetail? = null) {
        if (collection != null) {
            container.downloadManager.registerOfflinePlaylist(collection)
        }
        tracks.forEach { downloadTrack(it) }
    }

    fun syncOfflineLyrics(onlyVideoId: String? = null) {
        val s = settings.value
        container.downloadManager.syncMissingOfflineLyrics(
            targetLang = s.translationTargetLang,
            wantRomanization = true,
            wantTranslation = true,
            onlyVideoId = onlyVideoId,
        )
    }

    fun dismissDownloadTask(videoId: String) = container.downloadManager.dismissTask(videoId)

    fun deleteDownload(videoId: String) {
        container.downloadManager.deleteDownload(videoId, settings.value.downloadFolderUri)
    }

    fun deleteAllDownloads() {
        container.downloadManager.deleteAllDownloads(settings.value.downloadFolderUri)
    }

    fun saveCustomBannerFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val outFile = File(context.filesDir, "custom_banner_${System.currentTimeMillis()}.jpg")
                context.filesDir.listFiles { f -> f.name.startsWith("custom_banner_") }?.forEach { it.delete() }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (outFile.exists() && outFile.length() > 0L) {
                    container.preferences.setCustomBannerPath(outFile.absolutePath)
                    container.preferences.setBannerStyle(BannerStyle.CustomImage)
                }
            }
        }
    }

    fun onSearchQueryChange(q: String) {
        _search.update { it.copy(query = q, error = null) }
        suggestJob?.cancel()
        if (q.isBlank()) {
            searchJob?.cancel()
            _search.value = SearchUiState()
            return
        }
        if (settings.value.offlineMode) return
        suggestJob = viewModelScope.launch {
            delay(200)
            runCatching { container.musicRepository.suggestions(q) }
                .onSuccess { (sugs, cards) ->
                    _search.update { it.copy(suggestions = sugs, suggestionCards = cards) }
                }
        }
    }

    fun submitSearch(query: String, onDirectSongOpened: (() -> Unit)? = null) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        suggestJob?.cancel()
        searchJob?.cancel()
        val gen = ++searchGen

        if (settings.value.offlineMode) {
            val localMatches = (downloads.value.map { it.track } + _library.value.localTracks).filter {
                it.title.contains(trimmed, ignoreCase = true) || it.artistLine.contains(trimmed, ignoreCase = true)
            }
            _search.value = SearchUiState(query = trimmed, songs = localMatches)
            return
        }

        searchJob = viewModelScope.launch {
            val directTarget = runCatching { container.musicRepository.resolveDirectLink(trimmed) }.getOrNull()
            if (gen != searchGen) return@launch
            if (directTarget != null) {
                openTarget(directTarget)
                if (directTarget is Target.Song) {
                    onDirectSongOpened?.invoke()
                }
                showToast("Tautan dibuka")
                return@launch
            }

            launch(Dispatchers.IO) {
                container.database.addSearchHistory(trimmed)
                _searchHistory.value = container.database.listSearchHistory()
                _searchHistoryEntries.value = container.database.listSearchHistoryEntries()
            }

            // Clear stale results from previous query right away so loading state is crisp & accurate
            _search.value = SearchUiState(
                query = trimmed,
                loading = true,
                error = null,
            )

            val wordCount = MusicRepository.normalizeSearchText(trimmed).split(' ').count { it.isNotBlank() }
            val startMs = System.currentTimeMillis()

            // Stage 1 (CRITICAL PATH — bounded 9s): Lead + Songs render IMMEDIATELY (~350-900ms)
            // without ever waiting on Videos, Albums, Artists, Playlists, or LRCLib!
            val leadDef = async {
                withTimeoutOrNull(8_500L) {
                    runCatching { container.musicRepository.searchLead(trimmed) }
                        .onFailure { e -> runCatching { Log.w("DMusicSearch", "searchLead failed: ${e.message}") } }
                        .getOrNull()
                }
            }
            val songsPageDef = async {
                withTimeoutOrNull(8_500L) {
                    runCatching { container.musicRepository.searchSongsRaw(trimmed) }
                        .onFailure { e -> runCatching { Log.w("DMusicSearch", "searchSongsRaw failed: ${e.message}") } }
                        .getOrNull()
                }
            }

            // Launch secondary category enrichment in background (completely non-blocking!)
            val videosDef = async {
                withTimeoutOrNull(7_000L) {
                    runCatching { container.musicRepository.searchVideos(trimmed).tracks }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val albumsDef = async {
                withTimeoutOrNull(7_000L) {
                    runCatching { container.musicRepository.searchCards(trimmed, SearchFilter.Albums) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val artistsDef = async {
                withTimeoutOrNull(7_000L) {
                    runCatching { container.musicRepository.searchCards(trimmed, SearchFilter.Artists) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val playlistsDef = async {
                withTimeoutOrNull(7_000L) {
                    runCatching { container.musicRepository.searchCards(trimmed, SearchFilter.Playlists) }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val lyricCandidatesDef = async {
                if (wordCount >= 3) {
                    withTimeoutOrNull(4_500L) {
                        runCatching { container.musicRepository.searchLyricsCandidates(trimmed, limit = 2) }.getOrDefault(emptyList())
                    }.orEmpty()
                } else emptyList()
            }

            val rawLeadRes = leadDef.await()
            val rawSongsPage = songsPageDef.await()
            if (gen != searchGen) return@launch

            val rawLead = rawLeadRes ?: SearchLead()
            val rawSongs = rawSongsPage?.tracks.orEmpty()
            val topRawSong = (rawLead.top?.target as? Target.Song)?.track

            val hideExp = settings.value.hideExplicit
            val initialSongs = MusicRepository.rankSearchSongs(
                query = trimmed,
                tracks = rawSongs,
                topCardSong = topRawSong,
                leadSongs = rawLead.leadSongs,
            ).let { list -> if (hideExp) list.filterNot { it.explicit } else list }

            val upgradedLead = MusicRepository.upgradeTopCardToOfficialAudio(rawLead, initialSongs, query = trimmed)

            val primarySucceeded = rawLeadRes != null || rawSongsPage != null
            val hasPrimaryAny = initialSongs.isNotEmpty() || upgradedLead.top != null ||
                rawLead.albums.isNotEmpty() || rawLead.artists.isNotEmpty() || rawLead.playlists.isNotEmpty()

            runCatching {
                Log.d("DMusicSearch", "Stage1 '$trimmed' done in ${System.currentTimeMillis() - startMs}ms: songs=${initialSongs.size}, top=${upgradedLead.top?.title}")
            }

            // IMMEDIATELY show Songs + Top Result & dismiss spinner!
            _search.update {
                it.copy(
                    lead = upgradedLead,
                    spelling = upgradedLead.spelling,
                    songs = initialSongs,
                    albums = rawLead.albums.distinctBy { c -> (c.target as? Target.Album)?.id ?: c.title },
                    artists = rawLead.artists.distinctBy { c -> (c.target as? Target.Artist)?.id ?: c.title },
                    playlists = rawLead.playlists.distinctBy { c -> (c.target as? Target.Playlist)?.id ?: c.title },
                    songsContinuation = rawSongsPage?.continuation,
                    loading = false,
                    error = if (!primarySucceeded && !hasPrimaryAny) {
                        "Pencarian gagal dimuat karena gangguan jaringan sementara. Ketuk Coba Lagi."
                    } else null,
                )
            }

            // Stage 2: Merge Videos, Albums, Artists, Playlists progressively as they arrive
            launch {
                val videos = videosDef.await().distinctBy { v -> v.id }
                val albums = albumsDef.await().ifEmpty { rawLead.albums }.distinctBy { c -> (c.target as? Target.Album)?.id ?: c.title }
                val artists = artistsDef.await().ifEmpty { rawLead.artists }.distinctBy { c -> (c.target as? Target.Artist)?.id ?: c.title }
                val playlists = playlistsDef.await().ifEmpty { rawLead.playlists }.distinctBy { c -> (c.target as? Target.Playlist)?.id ?: c.title }
                if (gen != searchGen) return@launch
                _search.update { cur ->
                    val anyNow = cur.songs.isNotEmpty() || videos.isNotEmpty() || albums.isNotEmpty() || artists.isNotEmpty() || playlists.isNotEmpty()
                    cur.copy(
                        videos = videos,
                        albums = albums,
                        artists = artists,
                        playlists = playlists,
                        error = if (anyNow) null else cur.error,
                    )
                }
            }

            // Stage 3: Merge LRCLib lyric-phrase matches in background without ever blocking Stage 1!
            if (wordCount >= 3) {
                launch {
                    val lyricCandidates = lyricCandidatesDef.await()
                    if (lyricCandidates.isEmpty() || gen != searchGen) return@launch
                    val lyricMatchedIds = HashSet<String>()
                    val lyricExtraTracks = mutableListOf<Track>()
                    for ((lTrack, lArtist) in lyricCandidates) {
                        val lTitleNorm = MusicRepository.baseTitleNorm(lTrack)
                        val lArtistNorm = MusicRepository.normalizeSearchText(lArtist)
                        val existing = rawSongs.firstOrNull { t ->
                            MusicRepository.baseTitleNorm(t.title) == lTitleNorm &&
                                MusicRepository.normalizeSearchText(t.artistLine).contains(lArtistNorm.substringBefore(' '))
                        }
                        if (existing != null) {
                            lyricMatchedIds.add(existing.id)
                        } else {
                            val resolved = withTimeoutOrNull(4_000L) {
                                runCatching {
                                    container.musicRepository.searchSongsRaw("$lTrack $lArtist").tracks.firstOrNull { !it.video }
                                }.getOrNull()
                            }
                            if (resolved != null) {
                                lyricMatchedIds.add(resolved.id)
                                lyricExtraTracks.add(resolved)
                            }
                        }
                    }
                    if (lyricMatchedIds.isEmpty() || gen != searchGen) return@launch
                    val reRanked = MusicRepository.rankSearchSongs(
                        query = trimmed,
                        tracks = (rawSongs + lyricExtraTracks).distinctBy { it.id },
                        topCardSong = (rawLead.top?.target as? Target.Song)?.track,
                        leadSongs = rawLead.leadSongs,
                        lyricMatchedIds = lyricMatchedIds,
                    ).let { list -> if (hideExp) list.filterNot { it.explicit } else list }
                    val nextLead = MusicRepository.upgradeTopCardToOfficialAudio(rawLead, reRanked, query = trimmed)
                    _search.update { cur ->
                        cur.copy(
                            lead = nextLead,
                            songs = reRanked,
                            lyricMatchedIds = lyricMatchedIds,
                            error = null,
                        )
                    }
                }
            }
        }
    }

    fun loadMoreSearchSongs() {
        val st = _search.value
        val token = st.songsContinuation ?: return
        if (st.loadingMore || st.loading) return
        val gen = searchGen
        viewModelScope.launch {
            _search.update { it.copy(loadingMore = true) }
            runCatching { container.musicRepository.searchMore(token) }
                .onSuccess { page ->
                    if (gen != searchGen) return@onSuccess
                    _search.update { cur ->
                        val existingIds = cur.songs.map { it.id }.toSet()
                        val added = page.tracks.filter { it.id !in existingIds }
                            .let { list -> if (settings.value.hideExplicit) list.filterNot { it.explicit } else list }
                        cur.copy(
                            songs = cur.songs + added,
                            songsContinuation = page.continuation,
                            loadingMore = false,
                        )
                    }
                }
                .onFailure {
                    if (gen == searchGen) _search.update { it.copy(loadingMore = false) }
                }
        }
    }

    fun openTarget(target: Target) {
        when (target) {
            is Target.Song -> container.playerController.playTrackWithSmartRadio(target.track)
            is Target.Album -> loadDetail(target)
            is Target.Playlist -> loadDetail(target)
            is Target.Artist -> loadDetail(target)
        }
    }

    fun closeDetail() {
        detailJob?.cancel()
        _detail.value = null
    }

    fun retryDetail() {
        _detail.value?.target?.let(::loadDetail)
    }

    private fun loadDetail(target: Target) {
        detailJob?.cancel()
        _detail.value = DetailUiState(target = target, loading = true)
        detailJob = viewModelScope.launch {
            when (target) {
                is Target.Album -> runCatching { container.musicRepository.album(target.id) }
                    .onSuccess { col -> _detail.value = DetailUiState(target = target, collection = col) }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = friendlyNetworkError(e, "Gagal membuka album")) }
                is Target.Playlist -> runCatching { container.musicRepository.playlist(target.id) }
                    .onSuccess { col ->
                        val synced = container.database.isPlaylistAutoSynced(col.id)
                        _detail.value = DetailUiState(target = target, collection = col, isAutoSynced = synced)
                        if (col.id.equals("LM", ignoreCase = true) || col.id.equals("VLLM", ignoreCase = true)) {
                            container.playerController.mergePersistedLikes(col.tracks.map { it.id })
                        }
                        if (synced && !settings.value.offlineMode) {
                            col.tracks.filterNot { container.downloadManager.isDownloaded(it.id) }
                                .forEach { downloadTrack(it) }
                        }
                    }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = friendlyNetworkError(e, "Gagal membuka playlist")) }
                is Target.Artist -> runCatching { container.musicRepository.artist(target.id) }
                    .onSuccess { art -> _detail.value = DetailUiState(target = target, artist = art) }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = friendlyNetworkError(e, "Gagal membuka artis")) }
                is Target.Song -> Unit
            }
        }
    }

    fun completeGoogleSignIn(cookie: String) {
        _authMessage.value = "Menyimpan sesi Google..."
        viewModelScope.launch {
            runCatching { container.musicRepository.completeSignIn(cookie) }
                .onSuccess { s ->
                    _authMessage.value = "Berhasil masuk sebagai ${s.accountName ?: "Akun Google"}"
                    loadHome()
                    loadLibrary(force = true)
                    loadAccountChannels()
                    container.musicRepository.warmPremiumSolver()
                }
                .onFailure { e ->
                    _authMessage.value = "Gagal masuk: ${e.message ?: "Coba lagi"}"
                }
        }
    }

    fun signOut() {
        container.musicApi.signOut()
        _authMessage.value = null
        _channels.value = emptyList()
        _library.update { LibraryUiState(localTracks = it.localTracks) }
        lastLibraryFetchMs = 0L
        loadHome()
    }

    // Settings mutators
    fun setTheme(id: String) = viewModelScope.launch {
        container.preferences.setThemeId(id)
        if (settings.value.appearanceMode == ThemeAppearanceMode.SongDynamic &&
            id != "aeri" && id != "dynamic-background"
        ) {
            container.preferences.setAppearanceMode(ThemeAppearanceMode.Dark)
        }
        val name = container.themes.firstOrNull { it.id == id }?.name ?: id
        showToast("Tema $name diterapkan")
    }
    fun setAppearanceMode(mode: ThemeAppearanceMode) = viewModelScope.launch { container.preferences.setAppearanceMode(mode) }
    fun setAppLanguage(lang: AppLanguage) = viewModelScope.launch {
        val prev = settings.value.appLanguage
        container.preferences.setAppLanguage(lang)
        container.musicApi.setLocale(lang.code, lang.gl)
        if (!settings.value.offlineMode) loadHome()
        if (prev != lang) {
            _restartPromptReason.value =
                "Bahasa aplikasi diubah ke ${lang.label}. Mulai ulang aplikasi agar seluruh menu, notifikasi, dan katalog tampil segar."
        }
    }
    fun setLogoStyle(style: LogoStyle) = viewModelScope.launch { container.preferences.setLogoStyle(style) }
    fun setBannerStyle(style: BannerStyle) = viewModelScope.launch { container.preferences.setBannerStyle(style) }
    fun setAppFontChoice(font: AppFontChoice) = viewModelScope.launch { container.preferences.setAppFontChoice(font) }
    fun setLyricFontChoice(font: AppFontChoice) = viewModelScope.launch { container.preferences.setLyricFontChoice(font) }
    fun cycleLyricFontChoice() {
        val entries = AppFontChoice.entries
        val next = entries[(entries.indexOf(settings.value.lyricFontChoice) + 1) % entries.size]
        setLyricFontChoice(next)
    }
    fun setLyricAlignChoice(align: LyricAlignChoice) = viewModelScope.launch { container.preferences.setLyricAlignChoice(align) }
    fun setLyricWeightChoice(weight: LyricWeightChoice) = viewModelScope.launch { container.preferences.setLyricWeightChoice(weight) }
    fun setSeekbarStyle(style: SeekbarWaveStyle) = viewModelScope.launch { container.preferences.setSeekbarStyle(style) }
    fun cycleSeekbarStyle() {
        val entries = SeekbarWaveStyle.entries
        val next = entries[(entries.indexOf(settings.value.seekbarStyle) + 1) % entries.size]
        setSeekbarStyle(next)
    }
    fun setVisualizerStyle(style: VisualizerStyle) = viewModelScope.launch { container.preferences.setVisualizerStyle(style) }
    fun cycleVisualizerStyle() {
        val entries = VisualizerStyle.entries
        val next = entries[(entries.indexOf(settings.value.visualizerStyle) + 1) % entries.size]
        setVisualizerStyle(next)
    }
    fun setDynamicAccent(on: Boolean) = viewModelScope.launch { container.preferences.setDynamicAccent(on) }
    fun setAnimatedBackdrop(on: Boolean) = viewModelScope.launch { container.preferences.setAnimatedBackdrop(on) }
    fun setKeepScreenOn(on: Boolean) = viewModelScope.launch { container.preferences.setKeepScreenOn(on) }
    fun setOfflineMode(on: Boolean) = viewModelScope.launch {
        container.preferences.setOfflineMode(on)
        if (!on && _home.value.page.shelves.isEmpty()) loadHome()
    }
    fun setHideExplicit(on: Boolean) = viewModelScope.launch { container.preferences.setHideExplicit(on) }
    fun setAutoplayRadio(on: Boolean) = viewModelScope.launch { container.preferences.setAutoplayRadio(on) }
    fun setStopOnAppClose(on: Boolean) = viewModelScope.launch { container.preferences.setStopOnAppClose(on) }
    fun setAutoCheckUpdates(on: Boolean) = viewModelScope.launch { container.preferences.setAutoCheckUpdates(on) }
    fun setHifiEnhancer(on: Boolean) = viewModelScope.launch { container.preferences.setHifiEnhancer(on) }
    fun setPreferStudioAudio(on: Boolean) = viewModelScope.launch { container.preferences.setPreferStudioAudio(on) }
    fun setShowSeekbarHeatmap(on: Boolean) = viewModelScope.launch { container.preferences.setShowSeekbarHeatmap(on) }
    fun setProxy(mode: ProxyMode, customUrl: String) = viewModelScope.launch {
        container.preferences.setProxy(mode, customUrl)
        container.proxyController.update(mode, customUrl)
        showToast("Pengaturan proxy disimpan")
    }
    fun setBackupStreamHls(on: Boolean) = viewModelScope.launch {
        container.preferences.setBackupStreamHls(on)
        showToast(if (on) "Mode Backup Stream (HLS) aktif" else "Mode Backup Stream dimatikan")
    }
    fun checkForUpdate(manual: Boolean = true) = viewModelScope.launch { container.updater.checkForUpdate(manual) }
    fun checkForUpdateIfDue() = viewModelScope.launch {
        if (settings.value.autoCheckUpdates && !settings.value.offlineMode) {
            container.updater.checkForUpdateIfDue()
        }
    }
    fun downloadUpdate() = viewModelScope.launch {
        container.updater.state.value.available?.let { container.updater.downloadAndInstall(it) }
    }
    fun downloadUpdateInBackground() {
        val rel = container.updater.state.value.available ?: return
        container.updater.startBackgroundDownload(rel, dismissDialog = true)
        showToast("Mengunduh D'Music ${rel.tagName} di latar belakang — pantau di notifikasi")
    }
    fun openUninstallCurrentApp() = container.updater.openUninstallCurrentApp()
    fun dismissUpdatePrompt() = container.updater.dismissPrompt()
    fun dismissPlaybackError() = container.playerController.dismissError()

    fun setDynamicIslandLyricsEnabled(on: Boolean) = viewModelScope.launch {
        container.preferences.setDynamicIslandLyricsEnabled(on)
        val hasPerm = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
            android.provider.Settings.canDrawOverlays(container.appContext)
        if (on && !hasPerm) {
            showToast("Aktifkan izin 'Tampil di atas aplikasi lain' di Setelan > Widget & Notifikasi")
        } else {
            showToast(if (on) "Dynamic Island diaktifkan" else "Dynamic Island dimatikan")
        }
    }

    fun setDynamicIslandStyle(style: DynamicIslandStyle) = viewModelScope.launch {
        container.preferences.setDynamicIslandStyle(style)
    }

    fun setDynamicIslandSurface(surface: DynamicIslandSurface) = viewModelScope.launch {
        container.preferences.setDynamicIslandSurface(surface)
    }

    fun setDynamicIslandSize(size: DynamicIslandSize) = viewModelScope.launch {
        container.preferences.setDynamicIslandSize(size)
    }

    fun setDynamicIslandCameraMode(mode: DynamicIslandCameraMode) = viewModelScope.launch {
        container.preferences.setDynamicIslandCameraMode(mode)
    }

    fun setDynamicIslandCutoutGapDp(gapDp: Int) = viewModelScope.launch {
        container.preferences.setDynamicIslandCutoutGapDp(gapDp)
    }

    fun setDynamicIslandCompactHeightDp(heightDp: Int) = viewModelScope.launch {
        container.preferences.setDynamicIslandCompactHeightDp(heightDp)
    }

    fun autoCalibrateDynamicIslandCutout(context: Context) = viewModelScope.launch {
        val cal = com.dmusic.app.core.player.DynamicIslandLyricsOverlay.detectDeviceCutout(context)
        container.preferences.applyDynamicIslandCutoutCalibration(
            cameraMode = cal.cameraMode,
            cutoutGapDp = cal.cutoutGapDp,
            compactHeightDp = cal.compactHeightDp,
            offsetX = cal.offsetXdp,
            offsetY = cal.offsetYdp,
        )
        showToast("Kalibrasi otomatis: ${cal.summaryLabel}")
    }

    fun setWifiAudioQuality(tier: AudioQualityTier) = viewModelScope.launch {
        container.preferences.setWifiAudioQuality(tier)
        showToast("Kualitas audio Wi-Fi: ${tier.label}")
    }

    fun setCellularAudioQuality(tier: AudioQualityTier) = viewModelScope.launch {
        container.preferences.setCellularAudioQuality(tier)
        showToast("Kualitas audio Data Seluler: ${tier.label}")
    }

    fun setDownloadWifiOnly(on: Boolean) = viewModelScope.launch {
        container.preferences.setDownloadWifiOnly(on)
        showToast(if (on) "Unduhan hanya berjalan saat tersambung Wi-Fi" else "Unduhan diizinkan lewat Wi-Fi & data seluler")
    }

    fun setDynamicIslandShowWaveform(on: Boolean) = viewModelScope.launch {
        container.preferences.setDynamicIslandShowWaveform(on)
    }

    fun setDynamicIslandHideInApp(on: Boolean) = viewModelScope.launch {
        container.preferences.setDynamicIslandHideInApp(on)
    }

    fun setDynamicIslandHideWhenPaused(on: Boolean) = viewModelScope.launch {
        container.preferences.setDynamicIslandHideWhenPaused(on)
    }

    fun setDynamicIslandOffset(offsetX: Int, offsetY: Int) = viewModelScope.launch {
        container.preferences.setDynamicIslandOffset(offsetX, offsetY)
    }

    fun setAutoResumeAfterMedia(on: Boolean) = viewModelScope.launch {
        container.preferences.setAutoResumeAfterMedia(on)
    }

    fun setMonoAudio(on: Boolean) = viewModelScope.launch {
        container.preferences.setMonoAudio(on)
    }

    fun setAudioBalance(balance: Float) = viewModelScope.launch {
        container.preferences.setAudioBalance(balance)
    }

    /**
     * Handles incoming Android Deep Links (`ACTION_VIEW`) and Share Sheet URLs (`ACTION_SEND`):
     * - YouTube / YouTube Music tracks, albums, playlists, artists
     * - Spotify track / playlist / album URLs (matched automatically on YouTube Music)
     * - Listen Together (Jam) room invite links (`?c=CODE`)
     */
    fun handleSharedOrDeepLink(rawInput: String, onOpenNowPlaying: () -> Unit = {}) {
        val url = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE).find(rawInput)?.value?.trim()
            ?: rawInput.trim()
        if (url.isBlank()) return

        // 1. Listen Together (Jam) room code link
        val jamMatch = Regex("""(?:/jam/?\?.*?c=|dmusic://jam/)([A-Za-z0-9_-]{4,12})""", RegexOption.IGNORE_CASE).find(url)
        if (jamMatch != null) {
            val code = jamMatch.groupValues[1].uppercase()
            val guestName = session.value?.accountName?.takeIf { it.isNotBlank() } ?: "Pendengar"
            container.jamClient.joinRoom(settings.value.jamServerUrl, code, guestName)
            showToast("Bergabung ke Room Jam $code...")
            return
        }

        // 2. Spotify track/playlist/album link -> resolve & play immediately!
        if (url.contains("spotify.com/", ignoreCase = true) || url.contains("spotify.link/", ignoreCase = true)) {
            viewModelScope.launch {
                showToast("Membuka tautan Spotify di D'Music...")
                runCatching {
                    val (name, tracks) = container.spotifyTransfer.fetchSpotifyTracks(url)
                    if (tracks.isEmpty()) throw IllegalStateException("Lagu Spotify tidak ditemukan")
                    val res = container.spotifyTransfer.matchOnYouTubeMusic(name, tracks.take(25)) { _, _ -> }
                    if (res.matchedTracks.isNotEmpty()) {
                        container.playerController.playTrack(res.matchedTracks.first(), res.matchedTracks)
                        onOpenNowPlaying()
                        showToast("Memutar dari Spotify: ${res.matchedTracks.first().title}")
                    } else {
                        showToast("Tidak menemukan kecocokan lagu Spotify tersebut", isError = true)
                    }
                }.onFailure { err ->
                    showToast("Gagal membuka tautan Spotify: ${err.message ?: "periksa koneksi"}", isError = true)
                }
            }
            return
        }

        // 3. YouTube / YouTube Music direct link
        viewModelScope.launch {
            val target = runCatching { container.musicRepository.resolveDirectLink(url) }.getOrNull()
            if (target != null) {
                openTarget(target)
                if (target is Target.Song) onOpenNowPlaying()
                showToast("Membuka tautan di D'Music...")
            } else {
                showToast("Tautan musik tidak dikenali", isError = true)
            }
        }
    }

    fun setBtAutoEqEnabled(on: Boolean) = viewModelScope.launch {
        container.preferences.setBtAutoEqEnabled(on)
        if (on) {
            applyBluetoothEqForDevice(container.bluetoothEqManager.activeDevice.value, notifyUser = true)
        } else {
            showToast("Auto-EQ perangkat Bluetooth dimatikan")
        }
    }

    fun saveEqProfileForActiveDevice(
        eqEnabled: Boolean = settings.value.eqEnabled,
        presetName: String = settings.value.eqPresetName,
        bandsDb: List<Float> = settings.value.eqBandsDb,
    ) = viewModelScope.launch {
        val dev = container.bluetoothEqManager.activeDevice.value
        val s = settings.value
        val cleanBands = List(10) { idx -> bandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f) }
        val currentMap = container.bluetoothEqManager.parseProfiles(s.btDeviceEqProfilesJson).toMutableMap()
        currentMap[dev.key] = DeviceEqProfile(
            deviceKey = dev.key,
            deviceName = dev.name,
            kindName = dev.kind.name,
            enabled = eqEnabled,
            presetName = presetName,
            bandsDb = cleanBands,
        )
        val serialized = container.bluetoothEqManager.serializeProfiles(currentMap)
        container.preferences.setBtDeviceEqProfilesJson(serialized)
        showToast("Profil EQ ($presetName) disimpan untuk ${dev.name}")
    }

    fun deleteBtEqProfile(deviceKey: String) = viewModelScope.launch {
        val s = settings.value
        val currentMap = container.bluetoothEqManager.parseProfiles(s.btDeviceEqProfilesJson).toMutableMap()
        val removed = currentMap.remove(deviceKey) ?: return@launch
        container.preferences.setBtDeviceEqProfilesJson(container.bluetoothEqManager.serializeProfiles(currentMap))
        showToast("Profil EQ untuk ${removed.deviceName} dihapus")
    }

    private fun applyBluetoothEqForDevice(device: AudioOutputDevice, notifyUser: Boolean) {
        val s = settings.value
        if (!s.btAutoEqEnabled) return
        val profiles = container.bluetoothEqManager.parseProfiles(s.btDeviceEqProfilesJson)
        val matched = profiles[device.key] ?: return
        viewModelScope.launch {
            container.playerController.previewEq(matched.enabled, matched.bandsDb)
            container.preferences.setEqEnabled(matched.enabled)
            container.preferences.setEqBands(matched.presetName, matched.bandsDb)
            if (notifyUser) {
                showToast("EQ otomatis: ${matched.presetName} (${device.name})")
            }
        }
    }

    fun exportBackupToUri(uri: Uri) = viewModelScope.launch {
        runCatching { container.backupManager.exportToUri(uri) }
            .onSuccess { bytes ->
                val kb = (bytes / 1024f).coerceAtLeast(1f)
                showToast("Cadangan berhasil diekspor (${"%.1f".format(kb)} KB)")
            }
            .onFailure { e ->
                showToast("Gagal mengekspor cadangan: ${e.message ?: "coba lagi"}", isError = true)
            }
    }

    fun importBackupFromUri(uri: Uri) = viewModelScope.launch {
        runCatching { container.backupManager.importFromUri(uri) }
            .onSuccess { summary ->
                refreshStats(force = true)
                _restartPromptReason.value =
                    "Cadangan dipulihkan (${summary.historyRestored} riwayat, ${summary.playlistsRestored} playlist). Mulai ulang aplikasi agar seluruh tampilan & tema tersinkronisasi sempurna."
            }
            .onFailure { e ->
                showToast("Berkas cadangan tidak valid: ${e.message ?: "periksa format JSON"}", isError = true)
            }
    }
    fun setNotifArtStyle(style: NotificationArtStyle) = viewModelScope.launch { container.preferences.setNotifArtStyle(style) }
    fun setNotifActionLeft(action: NotificationActionChoice) = viewModelScope.launch { container.preferences.setNotifActionLeft(action) }
    fun setNotifActionRight(action: NotificationActionChoice) = viewModelScope.launch { container.preferences.setNotifActionRight(action) }
    fun setNotifSubtitleMode(mode: NotificationSubtitleMode) = viewModelScope.launch { container.preferences.setNotifSubtitleMode(mode) }
    fun setWidgetStylePreset(style: com.dmusic.app.core.vault.WidgetStylePreset) = viewModelScope.launch { container.preferences.setWidgetStylePreset(style) }
    fun setWidgetSurfaceMode(mode: com.dmusic.app.core.vault.WidgetSurfaceMode) = viewModelScope.launch { container.preferences.setWidgetSurfaceMode(mode) }
    fun setWidgetCornerStyle(corner: com.dmusic.app.core.vault.WidgetCornerStyle) = viewModelScope.launch { container.preferences.setWidgetCornerStyle(corner) }
    fun setWidgetShowFavorite(show: Boolean) = viewModelScope.launch { container.preferences.setWidgetShowFavorite(show) }
    fun pinHomeWidget(context: Context, style: com.dmusic.app.core.vault.WidgetStylePreset) {
        val requested = com.dmusic.app.widget.MusicWidgetUpdater.requestPinWidget(context, style)
        if (requested) {
            showToast("Konfirmasi pemasangan widget ${style.label} di layar utama")
        } else {
            showToast("Tahan layar utama lalu pilih Widget > D'Music (${style.sizeHint})")
        }
    }
    fun setLyricMode(mode: LyricDisplayMode) = viewModelScope.launch { container.preferences.setLyricDisplayMode(mode) }
    fun setLyricFontScale(scale: Float) = viewModelScope.launch { container.preferences.setLyricFontScale(scale) }
    fun setLyricOffsetMs(ms: Int) = viewModelScope.launch { container.preferences.setLyricOffsetMs(ms) }
    fun setShowRomanization(on: Boolean) = viewModelScope.launch { container.preferences.setShowRomanization(on) }
    fun setKaraokeRomanization(on: Boolean) = viewModelScope.launch { container.preferences.setKaraokeRomanization(on) }
    fun setShowTranslation(on: Boolean) = viewModelScope.launch { container.preferences.setShowTranslation(on) }
    fun setTranslationLang(lang: String) = viewModelScope.launch { container.preferences.setTranslationLang(lang) }
    fun setShowMiniLyricsOnPlayer(on: Boolean) = viewModelScope.launch { container.preferences.setShowMiniLyricsOnPlayer(on) }
    fun setMiniLyricsOptions(showOriginal: Boolean, showRoman: Boolean, showTrans: Boolean) = viewModelScope.launch {
        container.preferences.setMiniLyricsOptions(showOriginal, showRoman, showTrans)
    }
    fun setMiniLyricsFontSp(sp: Int) = viewModelScope.launch { container.preferences.setMiniLyricsFontSp(sp) }
    fun setLockscreenEnabled(on: Boolean) = viewModelScope.launch {
        container.preferences.setLockscreenEnabled(on)
        showToast(if (on) "Layar Kunci D'Music diaktifkan" else "Layar Kunci D'Music dinonaktifkan")
    }
    fun setLockscreenStyle(style: com.dmusic.app.core.vault.LockscreenStyle) = viewModelScope.launch { container.preferences.setLockscreenStyle(style) }
    fun setLockscreenClockStyle(style: com.dmusic.app.core.vault.LockscreenClockStyle) = viewModelScope.launch { container.preferences.setLockscreenClockStyle(style) }
    fun setLockscreenLyricMode(mode: com.dmusic.app.core.vault.LockscreenLyricMode) = viewModelScope.launch { container.preferences.setLockscreenLyricMode(mode) }
    fun setLockscreenLyricExtras(showRoman: Boolean, showTrans: Boolean) = viewModelScope.launch {
        container.preferences.setLockscreenLyricExtras(showRoman, showTrans)
    }
    fun identifySongFromLyricsPhrase(phrase: String) {
        recognizeJob?.cancel()
        recognizeJob = viewModelScope.launch {
            container.songRecognizer.identifyFromLyricsPhrase(phrase)
        }
    }
    fun identifySongFromLyricsHypotheses(hypotheses: List<String>) {
        recognizeJob?.cancel()
        recognizeJob = viewModelScope.launch {
            container.songRecognizer.identifyFromLyricsHypotheses(hypotheses)
        }
    }
    fun setHighQuality(on: Boolean) = viewModelScope.launch { container.preferences.setHighQualityPremium(on) }
    fun setNormalization(on: Boolean) = viewModelScope.launch { container.preferences.setVolumeNormalization(on) }
    fun setSkipSilence(on: Boolean) = viewModelScope.launch { container.preferences.setSkipSilence(on) }
    fun setSponsorBlock(on: Boolean) = viewModelScope.launch { container.preferences.setSponsorBlock(on) }
    fun setEqEnabled(on: Boolean) = viewModelScope.launch {
        container.playerController.previewEq(on, settings.value.eqBandsDb)
        container.preferences.setEqEnabled(on)
    }
    fun previewEqBands(enabled: Boolean, bands: List<Float>) {
        container.playerController.previewEq(enabled, bands)
    }
    fun setEqBands(preset: String, bands: List<Float>) = viewModelScope.launch {
        val activeEnabled = if (preset == "Flat") settings.value.eqEnabled else true
        container.playerController.previewEq(activeEnabled, bands)
        if (activeEnabled && !settings.value.eqEnabled) {
            container.preferences.setEqEnabled(true)
        }
        container.preferences.setEqBands(preset, bands)
    }
    fun setDiscordRpc(enabled: Boolean, appName: String, showWhenPaused: Boolean, showButtons: Boolean) = viewModelScope.launch {
        container.preferences.setDiscordRpc(enabled, appName, showWhenPaused, showButtons)
    }
    suspend fun verifyDiscordToken(rawToken: String): com.dmusic.app.core.integrations.DiscordTokenVerification =
        container.discordRpc.verifyToken(rawToken)
    fun saveDiscordToken(token: String) {
        val saved = container.discordRpc.saveToken(token)
        if (!saved) {
            showToast("Token Discord tidak valid (minimal 20 karakter)", isError = true)
            return
        }
        if (!settings.value.discordRpcEnabled) {
            val s = settings.value
            viewModelScope.launch {
                container.preferences.setDiscordRpc(true, s.discordAppName, s.discordShowWhenPaused, s.discordShowButtons)
            }
        }
        showToast("Token Discord tersimpan, menghubungkan...")
    }
    fun clearDiscordToken() {
        container.discordRpc.clearToken()
        val s = settings.value
        viewModelScope.launch {
            container.preferences.setDiscordRpc(false, s.discordAppName, s.discordShowWhenPaused, s.discordShowButtons)
        }
        showToast("Koneksi Discord diputus")
    }
    fun reconnectDiscordRpc() {
        container.discordRpc.reconnectNow()
        showToast("Menghubungkan ulang Discord...")
    }
    fun setCrossfadeSec(sec: Int) = viewModelScope.launch { container.preferences.setCrossfadeSec(sec) }
    fun setDownloadOpus(on: Boolean) = viewModelScope.launch { container.preferences.setDownloadOpus(on) }
    fun saveJamServerUrl(url: String) = viewModelScope.launch { container.preferences.setJamServerUrl(url) }
    fun saveListenBrainz(token: String, server: String) = viewModelScope.launch {
        container.preferences.setListenBrainz(token, server)
        showToast(if (token.isNotBlank()) "ListenBrainz disimpan" else "ListenBrainz dinonaktifkan")
    }
    fun saveLastFm(key: String, secret: String, sk: String) = viewModelScope.launch {
        container.preferences.setLastFm(key, secret, sk)
        showToast(if (sk.isNotBlank()) "Last.fm disimpan" else "Last.fm dinonaktifkan")
    }

    private fun friendlyNetworkError(e: Throwable, fallback: String): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("Unable to resolve host", ignoreCase = true) -> "Server tidak terjangkau sementara (DNS). Ketuk Coba Lagi."
            msg.contains("timeout", ignoreCase = true) -> "Koneksi melambat. Ketuk Coba Lagi."
            else -> fallback
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MusicAppViewModel(container) as T
    }
}

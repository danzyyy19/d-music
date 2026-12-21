package com.aeri.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aeri.music.core.database.ListeningStats
import com.aeri.music.core.innertube.SearchFilter
import com.aeri.music.core.model.ArtistDetail
import com.aeri.music.core.model.Card
import com.aeri.music.core.model.Charts
import com.aeri.music.core.model.CollectionDetail
import com.aeri.music.core.model.HomePage
import com.aeri.music.core.model.SearchLead
import com.aeri.music.core.model.Suggestion
import com.aeri.music.core.model.Target
import com.aeri.music.core.model.Track
import com.aeri.music.core.vault.AppFontChoice
import com.aeri.music.core.vault.AppLanguage
import com.aeri.music.core.vault.BannerStyle
import com.aeri.music.core.vault.LogoStyle
import com.aeri.music.core.vault.LyricAlignChoice
import com.aeri.music.core.vault.LyricDisplayMode
import com.aeri.music.core.vault.LyricWeightChoice
import com.aeri.music.core.vault.NotificationActionChoice
import com.aeri.music.core.vault.NotificationArtStyle
import com.aeri.music.core.vault.NotificationSubtitleMode
import com.aeri.music.core.vault.SeekbarWaveStyle
import com.aeri.music.core.vault.ThemeAppearanceMode
import com.aeri.music.core.vault.UserSettings
import com.aeri.music.core.vault.VisualizerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val lead: SearchLead = SearchLead(),
    val songs: List<Track> = emptyList(),
    val albums: List<Card> = emptyList(),
    val artists: List<Card> = emptyList(),
    val loading: Boolean = false,
)

data class LibraryUiState(
    val playlists: List<Card> = emptyList(),
    val albums: List<Card> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

data class ActionToast(
    val id: Long,
    val message: String,
    val isError: Boolean = false,
)

data class DetailUiState(
    val target: Target? = null,
    val collection: CollectionDetail? = null,
    val artist: ArtistDetail? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class AeriAppViewModel(val container: AppContainer) : ViewModel() {
    val settings: StateFlow<UserSettings> = container.preferences.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserSettings(),
    )
    val playbackState = container.playerController.state
    val playbackPositionMs = container.playerController.positionMs
    val session = container.ytmApi.session
    val jamState = container.jamClient.state
    val downloads = container.downloadManager.downloads
    val activeDownloads = container.downloadManager.activeTasks
    val syncingOfflineLyrics = container.downloadManager.syncingLyrics
    val updateState = container.updater.state

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _stats = MutableStateFlow(ListeningStats())
    val stats: StateFlow<ListeningStats> = _stats.asStateFlow()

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

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _toast = MutableStateFlow<ActionToast?>(null)
    val toast: StateFlow<ActionToast?> = _toast.asStateFlow()
    private var toastJob: Job? = null

    private var suggestJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collect { s ->
                container.playerController.updateSettings(s)
                container.ytmApi.setLocale(s.appLanguage.code, s.appLanguage.gl)
            }
        }
        viewModelScope.launch {
            container.downloadManager.events.collect { (msg, isErr) -> showToast(msg, isErr) }
        }
        viewModelScope.launch {
            container.playerController.events.collect { (msg, isErr) -> showToast(msg, isErr) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _searchHistory.value = container.database.listSearchHistory()
            container.database.restoreBackupIfEmpty()
            _stats.value = container.database.getListeningStats()
        }
        viewModelScope.launch(Dispatchers.IO) {
            container.database.historyVersion.collect {
                _stats.value = container.database.getListeningStats()
            }
        }
        viewModelScope.launch {
            runCatching { container.ytmApi.rotateCookiesIfNeeded() }
            container.ytmRepository.warmPremiumSolver()
        }
        viewModelScope.launch {
            delay(2500)
            if (settings.value.autoCheckUpdates && !settings.value.offlineMode) {
                container.updater.checkForUpdate(manual = false)
            }
        }
        loadHome()
    }

    fun loadHome(params: String? = null) {
        if (settings.value.offlineMode) {
            _home.update { it.copy(loading = false, error = null) }
            return
        }
        viewModelScope.launch {
            _home.update { it.copy(loading = true, error = null) }
            runCatching { container.ytmRepository.home(params) }
                .onSuccess { page -> _home.value = HomeUiState(page = page, loading = false) }
                .onFailure { e -> _home.update { it.copy(loading = false, error = e.message ?: "Failed to load Home") } }
        }
    }

    fun loadExplore() {
        if (_explore.value.loading || settings.value.offlineMode) return
        viewModelScope.launch {
            _explore.update { it.copy(loading = true, error = null) }
            val albumsDef = async { runCatching { container.ytmRepository.newAlbums() }.getOrDefault(emptyList()) }
            val chartsDef = async { runCatching { container.ytmRepository.charts() }.getOrDefault(Charts()) }
            val albums = albumsDef.await()
            val charts = chartsDef.await()
            _explore.value = ExploreUiState(
                newAlbums = albums,
                charts = charts,
                loading = false,
                error = if (albums.isEmpty() && charts.topSongs.isEmpty()) "Could not load Explore" else null,
            )
        }
    }

    fun loadLibrary() {
        refreshStats()
        if (session.value == null || settings.value.offlineMode) return
        viewModelScope.launch {
            _library.update { it.copy(loading = true, error = null) }
            val plDef = async { runCatching { container.ytmRepository.savedPlaylists() }.getOrDefault(emptyList()) }
            val alDef = async { runCatching { container.ytmRepository.savedAlbums() }.getOrDefault(emptyList()) }
            _library.value = LibraryUiState(playlists = plDef.await(), albums = alDef.await(), loading = false)
        }
    }

    fun refreshStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _stats.value = container.database.getListeningStats()
        }
    }

    fun showToast(message: String, isError: Boolean = false) {
        if (message.isBlank()) return
        val item = ActionToast(id = System.nanoTime(), message = message, isError = isError)
        _toast.value = item
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(2500L)
            if (_toast.value?.id == item.id) {
                _toast.value = null
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.clearHistory()
            _stats.value = container.database.getListeningStats()
            showToast("Riwayat & statistik putar dihapus")
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.deleteSearchHistoryItem(query)
            _searchHistory.value = container.database.listSearchHistory()
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.clearSearchHistory()
            _searchHistory.value = emptyList()
            showToast("Riwayat pencarian dihapus")
        }
    }

    fun downloadTrack(track: Track) {
        val s = settings.value
        // ALWAYS download & embed BOTH Romanization and Translation in user's selected language
        // so offline playback of Japanese/Korean/Russian songs has full Romaji + Translation ready!
        container.downloadManager.downloadTrack(
            track = track,
            preferOpus = s.downloadOpus,
            exportToMusicFolder = true,
            customFolderUri = s.downloadFolderUri,
            folderLabel = s.downloadFolderLabel,
            wantRomanization = true,
            wantTranslation = true,
            translationTargetLang = s.translationTargetLang,
        )
    }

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

    fun downloadAll(tracks: List<Track>) {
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
                // Clean up older custom banners to avoid file accumulation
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
        _search.update { it.copy(query = q) }
        suggestJob?.cancel()
        if (q.isBlank()) {
            _search.update { it.copy(suggestions = emptyList(), songs = emptyList(), albums = emptyList(), artists = emptyList(), lead = SearchLead()) }
            return
        }
        if (settings.value.offlineMode) return
        suggestJob = viewModelScope.launch {
            delay(220)
            runCatching { container.ytmRepository.suggestions(q) }
                .onSuccess { (sugs, _) -> _search.update { it.copy(suggestions = sugs) } }
        }
    }

    fun submitSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        suggestJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            container.database.addSearchHistory(trimmed)
            _searchHistory.value = container.database.listSearchHistory()
        }
        if (settings.value.offlineMode) {
            val localMatches = downloads.value.map { it.track }.filter {
                it.title.contains(trimmed, ignoreCase = true) || it.artistLine.contains(trimmed, ignoreCase = true)
            }
            _search.update { it.copy(query = trimmed, songs = localMatches, albums = emptyList(), artists = emptyList(), lead = SearchLead(), loading = false) }
            return
        }
        viewModelScope.launch {
            _search.update { it.copy(query = trimmed, loading = true) }
            val leadDef = async { runCatching { container.ytmRepository.searchLead(trimmed) }.getOrDefault(SearchLead()) }
            val rawSongsDef = async { runCatching { container.ytmRepository.searchSongs(trimmed).tracks }.getOrDefault(emptyList()) }
            val albumsDef = async { runCatching { container.ytmRepository.searchCards(trimmed, SearchFilter.Albums) }.getOrDefault(emptyList()) }
            val artistsDef = async { runCatching { container.ytmRepository.searchCards(trimmed, SearchFilter.Artists) }.getOrDefault(emptyList()) }
            val leadRes = leadDef.await()
            val topSong = (leadRes.top?.target as? Target.Song)?.track
            val rankedSongs = com.aeri.music.core.innertube.YtmRepository.rankSearchSongs(trimmed, rawSongsDef.await(), topSong)
            _search.update {
                it.copy(
                    lead = leadRes,
                    songs = rankedSongs,
                    albums = albumsDef.await(),
                    artists = artistsDef.await(),
                    loading = false,
                )
            }
        }
    }

    fun openTarget(target: Target) {
        when (target) {
            is Target.Song -> container.playerController.playTrack(target.track)
            is Target.Album -> loadDetail(target)
            is Target.Playlist -> loadDetail(target)
            is Target.Artist -> loadDetail(target)
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    private fun loadDetail(target: Target) {
        _detail.value = DetailUiState(target = target, loading = true)
        viewModelScope.launch {
            when (target) {
                is Target.Album -> runCatching { container.ytmRepository.album(target.id) }
                    .onSuccess { col -> _detail.value = DetailUiState(target = target, collection = col) }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = e.message) }
                is Target.Playlist -> runCatching { container.ytmRepository.playlist(target.id) }
                    .onSuccess { col -> _detail.value = DetailUiState(target = target, collection = col) }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = e.message) }
                is Target.Artist -> runCatching { container.ytmRepository.artist(target.id) }
                    .onSuccess { art -> _detail.value = DetailUiState(target = target, artist = art) }
                    .onFailure { e -> _detail.value = DetailUiState(target = target, error = e.message) }
                is Target.Song -> Unit
            }
        }
    }

    fun completeGoogleSignIn(cookie: String) {
        _authMessage.value = "Menyimpan sesi Google..."
        viewModelScope.launch {
            runCatching { container.ytmRepository.completeSignIn(cookie) }
                .onSuccess { s ->
                    _authMessage.value = "Berhasil masuk sebagai ${s.accountName ?: "Akun Google"}"
                    loadHome()
                    loadLibrary()
                    container.ytmRepository.warmPremiumSolver()
                }
                .onFailure { e ->
                    _authMessage.value = "Gagal masuk: ${e.message ?: "Coba lagi"}"
                }
        }
    }

    fun signOut() {
        container.ytmApi.signOut()
        _authMessage.value = null
        _library.value = LibraryUiState()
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
        container.preferences.setAppLanguage(lang)
        container.ytmApi.setLocale(lang.code, lang.gl)
        if (!settings.value.offlineMode) loadHome()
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
    fun checkForUpdate(manual: Boolean = true) = viewModelScope.launch { container.updater.checkForUpdate(manual) }
    fun checkForUpdateIfDue() = viewModelScope.launch {
        if (settings.value.autoCheckUpdates && !settings.value.offlineMode) {
            container.updater.checkForUpdateIfDue()
        }
    }
    fun downloadUpdate() = viewModelScope.launch {
        container.updater.state.value.available?.let { container.updater.downloadAndInstall(it) }
    }
    fun openUninstallCurrentApp() = container.updater.openUninstallCurrentApp()
    fun dismissUpdatePrompt() = container.updater.dismissPrompt()
    fun setNotifArtStyle(style: NotificationArtStyle) = viewModelScope.launch { container.preferences.setNotifArtStyle(style) }
    fun setNotifActionLeft(action: NotificationActionChoice) = viewModelScope.launch { container.preferences.setNotifActionLeft(action) }
    fun setNotifActionRight(action: NotificationActionChoice) = viewModelScope.launch { container.preferences.setNotifActionRight(action) }
    fun setNotifSubtitleMode(mode: NotificationSubtitleMode) = viewModelScope.launch { container.preferences.setNotifSubtitleMode(mode) }
    fun setLyricMode(mode: LyricDisplayMode) = viewModelScope.launch { container.preferences.setLyricDisplayMode(mode) }
    fun setLyricFontScale(scale: Float) = viewModelScope.launch { container.preferences.setLyricFontScale(scale) }
    fun setLyricOffsetMs(ms: Int) = viewModelScope.launch { container.preferences.setLyricOffsetMs(ms) }
    fun setShowRomanization(on: Boolean) = viewModelScope.launch { container.preferences.setShowRomanization(on) }
    fun setKaraokeRomanization(on: Boolean) = viewModelScope.launch { container.preferences.setKaraokeRomanization(on) }
    fun setShowTranslation(on: Boolean) = viewModelScope.launch { container.preferences.setShowTranslation(on) }
    fun setTranslationLang(lang: String) = viewModelScope.launch { container.preferences.setTranslationLang(lang) }
    fun setHighQuality(on: Boolean) = viewModelScope.launch { container.preferences.setHighQualityPremium(on) }
    fun setNormalization(on: Boolean) = viewModelScope.launch { container.preferences.setVolumeNormalization(on) }
    fun setSkipSilence(on: Boolean) = viewModelScope.launch { container.preferences.setSkipSilence(on) }
    fun setSponsorBlock(on: Boolean) = viewModelScope.launch { container.preferences.setSponsorBlock(on) }
    fun setEqEnabled(on: Boolean) = viewModelScope.launch { container.preferences.setEqEnabled(on) }
    fun setEqBands(preset: String, bands: List<Float>) = viewModelScope.launch { container.preferences.setEqBands(preset, bands) }
    fun setCrossfadeSec(sec: Int) = viewModelScope.launch { container.preferences.setCrossfadeSec(sec) }
    fun setDownloadOpus(on: Boolean) = viewModelScope.launch { container.preferences.setDownloadOpus(on) }
    fun saveJamServerUrl(url: String) = viewModelScope.launch { container.preferences.setJamServerUrl(url) }
    fun saveListenBrainz(token: String, server: String) = viewModelScope.launch { container.preferences.setListenBrainz(token, server) }
    fun saveLastFm(key: String, secret: String, sk: String) = viewModelScope.launch { container.preferences.setLastFm(key, secret, sk) }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AeriAppViewModel(container) as T
    }
}

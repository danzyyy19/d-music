package com.aeri.music

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aeri.music.core.designsystem.AeriAnimatedBackdrop
import com.aeri.music.core.designsystem.AeriTheme
import com.aeri.music.core.designsystem.LocalAeriVisuals
import com.aeri.music.core.designsystem.LocalDanzyStrings
import com.aeri.music.core.designsystem.rememberAlbumColors
import com.aeri.music.feature.browse.DetailScreen
import com.aeri.music.feature.browse.ExploreScreen
import com.aeri.music.feature.browse.HomeScreen
import com.aeri.music.feature.browse.LibraryScreen
import com.aeri.music.feature.browse.SearchScreen
import com.aeri.music.feature.player.FloatingMiniPlayer
import com.aeri.music.feature.player.NowPlayingScreen
import com.aeri.music.feature.settings.FullThemeGalleryDialog
import com.aeri.music.feature.settings.GoogleSignInDialog
import com.aeri.music.feature.settings.SettingsAndThemesScreen
import com.aeri.music.feature.settings.UpdateAvailableDialog

private enum class RootTab(val icon: ImageVector) {
    Home(Icons.Rounded.Home),
    Explore(Icons.Rounded.Explore),
    Search(Icons.Rounded.Search),
    Library(Icons.Rounded.LibraryMusic),
    Settings(Icons.Rounded.Tune),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as AeriApplication).container
        setContent {
            val vm: AeriAppViewModel = viewModel(factory = AeriAppViewModel.Factory(container))
            AeriMusicRoot(vm)
        }
    }
}

@Composable
private fun AeriMusicRoot(vm: AeriAppViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = view.context as? Activity
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val settings by vm.settings.collectAsStateWithLifecycle()
    val playback by vm.playbackState.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val authMessage by vm.authMessage.collectAsStateWithLifecycle()
    val jam by vm.jamState.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val activeDownloads by vm.activeDownloads.collectAsStateWithLifecycle()
    val syncingOfflineLyrics by vm.syncingOfflineLyrics.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val homeState by vm.home.collectAsStateWithLifecycle()
    val exploreState by vm.explore.collectAsStateWithLifecycle()
    val searchState by vm.search.collectAsStateWithLifecycle()
    val searchHistory by vm.searchHistory.collectAsStateWithLifecycle()
    val toastState by vm.toast.collectAsStateWithLifecycle()
    val libraryState by vm.library.collectAsStateWithLifecycle()
    val detailState by vm.detail.collectAsStateWithLifecycle()

    val themes = vm.container.themes
    val activePreset = remember(themes, settings.themeId) {
        themes.firstOrNull { it.id == settings.themeId } ?: themes.first()
    }
    val albumColors = rememberAlbumColors(playback.currentTrack?.bestThumbUrl(240))

    var selectedTab by remember { mutableStateOf(RootTab.Home) }
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var themeGalleryOpen by remember { mutableStateOf(false) }
    var signInOpen by remember { mutableStateOf(false) }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            vm.saveCustomBannerFromUri(context, uri)
        }
    }

    val downloadFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            vm.saveDownloadFolderFromUri(context, uri)
        }
    }

    LaunchedEffect(selectedTab) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (selectedTab == RootTab.Explore && exploreState.newAlbums.isEmpty() && exploreState.charts.topSongs.isEmpty()) {
            vm.loadExplore()
        } else if (selectedTab == RootTab.Library) {
            vm.loadLibrary()
        }
    }

    // Clear text field focus & dismiss keyboard immediately whenever Now Playing or Detail opens!
    // Fixes Search cursor teardrop floating over Now Playing / Full-Screen Lyrics (Bug #1).
    LaunchedEffect(nowPlayingOpen, detailState) {
        if (nowPlayingOpen || detailState != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // Auto-check GitHub Releases whenever app comes to foreground (ON_RESUME, throttled every 3 min)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, settings.autoCheckUpdates, settings.offlineMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && settings.autoCheckUpdates && !settings.offlineMode) {
                vm.checkForUpdateIfDue()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep screen awake during Now Playing / Karaoke when enabled in Settings
    DisposableEffect(settings.keepScreenOn, playback.isPlaying, nowPlayingOpen, activity) {
        val window = activity?.window
        val shouldKeep = settings.keepScreenOn && (nowPlayingOpen || playback.isPlaying)
        if (shouldKeep) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler(enabled = nowPlayingOpen || detailState != null) {
        when {
            nowPlayingOpen -> nowPlayingOpen = false
            detailState != null -> vm.closeDetail()
        }
    }

    AeriTheme(
        preset = activePreset,
        appearanceMode = settings.appearanceMode,
        appLanguage = settings.appLanguage,
        appFontChoice = settings.appFontChoice,
        lyricFontChoice = settings.lyricFontChoice,
        dynamicAlbumAccent = settings.dynamicAlbumAccent,
        albumColors = albumColors,
    ) {
        val visuals = LocalAeriVisuals.current
        val strings = LocalDanzyStrings.current

        // Sync system status bar & navigation bar icon contrast cleanly (fixes black icons on dark UI!)
        SideEffect {
            val window = activity?.window ?: return@SideEffect
            val useDarkIcons = visuals.isLight && !nowPlayingOpen
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = useDarkIcons
            controller.isAppearanceLightNavigationBars = useDarkIcons
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle themed backdrop behind all pages in dark / match-song mode
            if (!visuals.isLight) {
                AeriAnimatedBackdrop(
                    preset = visuals.preset,
                    albumColors = albumColors,
                    artworkUrl = playback.currentTrack?.bestThumbUrl(400),
                    animate = false,
                    isNowPlaying = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Scaffold(
                containerColor = if (visuals.isLight) visuals.background else Color.Transparent,
                bottomBar = {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        if (playback.currentTrack != null && !nowPlayingOpen) {
                            FloatingMiniPlayer(
                                state = playback,
                                positionMsFlow = vm.playbackPositionMs,
                                onOpenNowPlaying = { nowPlayingOpen = true },
                                onTogglePlayPause = vm.container.playerController::togglePlayPause,
                                onSkipNext = vm.container.playerController::skipNext,
                            )
                        }
                        NavigationBar(
                            containerColor = visuals.surface.copy(alpha = 0.95f),
                            contentColor = visuals.text,
                        ) {
                            RootTab.entries.forEach { tab ->
                                val selected = selectedTab == tab && detailState == null
                                val label = when (tab) {
                                    RootTab.Home -> strings.home
                                    RootTab.Explore -> strings.explore
                                    RootTab.Search -> strings.search
                                    RootTab.Library -> strings.library
                                    RootTab.Settings -> strings.settings
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        vm.closeDetail()
                                        selectedTab = tab
                                    },
                                    icon = { Icon(tab.icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 10.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = visuals.accent,
                                        selectedTextColor = visuals.accent,
                                        unselectedIconColor = visuals.textDim,
                                        unselectedTextColor = visuals.textDim,
                                        indicatorColor = visuals.accent.copy(alpha = 0.16f),
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    val activeDetail = detailState
                    if (activeDetail != null) {
                        DetailScreen(
                            uiState = activeDetail,
                            currentTrackId = playback.currentTrack?.id,
                            onBack = vm::closeDetail,
                            onOpenTarget = vm::openTarget,
                            onPlayTracks = { list, idx ->
                                list.getOrNull(idx)?.let { track ->
                                    vm.container.playerController.playTrack(track, list, idx)
                                    nowPlayingOpen = true
                                }
                            },
                            onPlayNext = vm.container.playerController::playNext,
                            onAddToQueue = vm.container.playerController::addToQueue,
                            onDownloadTrack = vm::downloadTrack,
                            onDownloadAll = vm::downloadAll,
                        )
                    } else {
                        when (selectedTab) {
                            RootTab.Home -> HomeScreen(
                                uiState = homeState,
                                settings = settings,
                                currentTrack = playback.currentTrack,
                                downloadsCount = downloads.size,
                                onSelectChip = { params -> vm.loadHome(params) },
                                onRefresh = { vm.loadHome() },
                                onOpenThemes = { themeGalleryOpen = true },
                                onCustomizeBanner = { selectedTab = RootTab.Settings },
                                onOpenOfflineLibrary = { selectedTab = RootTab.Library },
                                onToggleOfflineMode = vm::setOfflineMode,
                                onOpenTarget = vm::openTarget,
                                onPlayTrackFromShelf = { track, list ->
                                    vm.container.playerController.playTrack(track, list)
                                    nowPlayingOpen = true
                                },
                                onPlayNext = vm.container.playerController::playNext,
                                onAddToQueue = vm.container.playerController::addToQueue,
                                onDownloadTrack = vm::downloadTrack,
                            )
                            RootTab.Explore -> ExploreScreen(
                                uiState = exploreState,
                                currentTrackId = playback.currentTrack?.id,
                                onRefresh = vm::loadExplore,
                                onOpenTarget = vm::openTarget,
                                onPlayTrackFromList = { track, list ->
                                    vm.container.playerController.playTrack(track, list)
                                    nowPlayingOpen = true
                                },
                                onPlayNext = vm.container.playerController::playNext,
                                onAddToQueue = vm.container.playerController::addToQueue,
                                onDownloadTrack = vm::downloadTrack,
                            )
                            RootTab.Search -> SearchScreen(
                                uiState = searchState,
                                searchHistory = searchHistory,
                                currentTrackId = playback.currentTrack?.id,
                                onQueryChange = vm::onSearchQueryChange,
                                onSubmitSearch = vm::submitSearch,
                                onDeleteHistoryItem = vm::deleteSearchHistoryItem,
                                onClearHistory = vm::clearSearchHistory,
                                onOpenTarget = vm::openTarget,
                                onPlayTrackFromList = { track, list ->
                                    vm.container.playerController.playTrack(track, list)
                                    nowPlayingOpen = true
                                },
                                onPlayNext = vm.container.playerController::playNext,
                                onAddToQueue = vm.container.playerController::addToQueue,
                                onDownloadTrack = vm::downloadTrack,
                            )
                            RootTab.Library -> LibraryScreen(
                                uiState = libraryState,
                                session = session,
                                downloads = downloads,
                                activeDownloads = activeDownloads,
                                syncingOfflineLyrics = syncingOfflineLyrics,
                                stats = stats,
                                offlineMode = settings.offlineMode,
                                currentTrackId = playback.currentTrack?.id,
                                onToggleOfflineMode = vm::setOfflineMode,
                                onSyncOfflineLyrics = vm::syncOfflineLyrics,
                                onDismissDownloadTask = vm::dismissDownloadTask,
                                onDeleteAllDownloads = vm::deleteAllDownloads,
                                onOpenSignIn = { signInOpen = true },
                                onRefresh = vm::loadLibrary,
                                onOpenTarget = vm::openTarget,
                                onPlayOfflineTrack = { track, list ->
                                    vm.container.playerController.playTrack(track, list)
                                    nowPlayingOpen = true
                                },
                                onDeleteDownload = vm::deleteDownload,
                            )
                            RootTab.Settings -> SettingsAndThemesScreen(
                                themes = themes,
                                settings = settings,
                                session = session,
                                authMessage = authMessage,
                                jamState = jam,
                                downloads = downloads,
                                updateState = updateState,
                                currentVersion = vm.container.updater.currentVersion,
                                onOpenThemeGallery = { themeGalleryOpen = true },
                                onSelectTheme = vm::setTheme,
                                onSetAppearanceMode = vm::setAppearanceMode,
                                onSetAppLanguage = vm::setAppLanguage,
                                onSetLogoStyle = vm::setLogoStyle,
                                onSetBannerStyle = vm::setBannerStyle,
                                onPickCustomBannerPhoto = { bannerPickerLauncher.launch("image/*") },
                                onSetAppFont = vm::setAppFontChoice,
                                onSetLyricFont = vm::setLyricFontChoice,
                                onSetLyricAlign = vm::setLyricAlignChoice,
                                onSetLyricWeight = vm::setLyricWeightChoice,
                                onSetSeekbarStyle = vm::setSeekbarStyle,
                                onSetVisualizerStyle = vm::setVisualizerStyle,
                                onSetDynamicAccent = vm::setDynamicAccent,
                                onSetAnimatedBackdrop = vm::setAnimatedBackdrop,
                                onSetKeepScreenOn = vm::setKeepScreenOn,
                                onSetOfflineMode = vm::setOfflineMode,
                                onSetHideExplicit = vm::setHideExplicit,
                                onSetAutoplayRadio = vm::setAutoplayRadio,
                                onSetStopOnAppClose = vm::setStopOnAppClose,
                                onSetAutoCheckUpdates = vm::setAutoCheckUpdates,
                                onSetHifiEnhancer = vm::setHifiEnhancer,
                                onCheckForUpdate = { vm.checkForUpdate(manual = true) },
                                onDownloadUpdate = vm::downloadUpdate,
                                onSetLyricMode = vm::setLyricMode,
                                onSetLyricFontScale = vm::setLyricFontScale,
                                onSetLyricOffsetMs = vm::setLyricOffsetMs,
                                onSetShowRomanization = vm::setShowRomanization,
                                onSetKaraokeRomanization = vm::setKaraokeRomanization,
                                onSetShowTranslation = vm::setShowTranslation,
                                onSetTranslationLang = vm::setTranslationLang,
                                onSetHighQuality = vm::setHighQuality,
                                onSetNormalization = vm::setNormalization,
                                onSetSkipSilence = vm::setSkipSilence,
                                onSetSponsorBlock = vm::setSponsorBlock,
                                onSetEqEnabled = vm::setEqEnabled,
                                onSetEqBands = vm::setEqBands,
                                onSetCrossfadeSec = vm::setCrossfadeSec,
                                onSetDownloadOpus = vm::setDownloadOpus,
                                onPickDownloadFolder = { downloadFolderLauncher.launch(null) },
                                onResetDownloadFolder = vm::resetDownloadFolder,
                                onSetNotifArtStyle = vm::setNotifArtStyle,
                                onSetNotifActionLeft = vm::setNotifActionLeft,
                                onSetNotifActionRight = vm::setNotifActionRight,
                                onSetNotifSubtitleMode = vm::setNotifSubtitleMode,
                                onClearHistory = vm::clearHistory,
                                onSaveJamServerUrl = vm::saveJamServerUrl,
                                onSaveListenBrainz = vm::saveListenBrainz,
                                onSaveLastFm = vm::saveLastFm,
                                onOpenGoogleSignIn = { signInOpen = true },
                                onSignOut = vm::signOut,
                                onCreateJam = { name -> vm.container.jamClient.createRoom(settings.jamServerUrl, name) },
                                onJoinJam = { code, name -> vm.container.jamClient.joinRoom(settings.jamServerUrl, code, name) },
                                onLeaveJam = vm.container.jamClient::leave,
                            )
                        }
                    }
                }
            }

            // Full-screen Now Playing overlay with Kawarp backdrop & Karaoke lyrics
            AnimatedVisibility(
                visible = nowPlayingOpen && playback.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val curId = playback.currentTrack?.id
                NowPlayingScreen(
                    state = playback,
                    positionMsFlow = vm.playbackPositionMs,
                    settings = settings,
                    exoPlayer = vm.container.playerController.getExoPlayer(),
                    isDownloaded = curId != null && downloads.any { it.track.id == curId },
                    downloadTask = curId?.let { activeDownloads[it] },
                    onClose = { nowPlayingOpen = false },
                    onOpenThemePicker = { themeGalleryOpen = true },
                    onTogglePlayPause = vm.container.playerController::togglePlayPause,
                    onSkipNext = vm.container.playerController::skipNext,
                    onSkipPrev = vm.container.playerController::skipPrevious,
                    onSeekTo = vm.container.playerController::seekTo,
                    onToggleShuffle = vm.container.playerController::toggleShuffle,
                    onCycleRepeat = vm.container.playerController::cycleRepeatMode,
                    onToggleLike = vm.container.playerController::toggleLikeCurrent,
                    onSetSpeed = vm.container.playerController::setPlaybackSpeed,
                    onToggleVideoMode = vm.container.playerController::toggleVideoMode,
                    onDownloadCurrent = { playback.currentTrack?.let(vm::downloadTrack) },
                    onTapAbLoop = vm.container.playerController::tapAbLoop,
                    onSetSleepDuration = vm.container.playerController::setSleepTimerDuration,
                    onSetSleepUntilClock = vm.container.playerController::setSleepTimerUntilClock,
                    onSetSleepEndOfTrack = vm.container.playerController::setSleepEndOfTrack,
                    onCancelSleep = vm.container.playerController::cancelSleepTimer,
                    onSetEqEnabled = vm::setEqEnabled,
                    onSetEqBands = vm::setEqBands,
                    onCycleSeekbarStyle = vm::cycleSeekbarStyle,
                    onCycleVisualizerStyle = vm::cycleVisualizerStyle,
                    onPlayQueueIndex = vm.container.playerController::playQueueIndex,
                    onRemoveQueueIndex = vm.container.playerController::removeFromQueue,
                    onClearUpcomingQueue = vm.container.playerController::clearUpcomingQueue,
                    onSelectLyricSource = vm.container.playerController::selectLyricSource,
                    onChangeLyricMode = vm::setLyricMode,
                    onToggleRomanization = { vm.setShowRomanization(!settings.showRomanization) },
                    onToggleTranslation = { vm.setShowTranslation(!settings.showTranslation) },
                    onSelectTranslationLang = vm::setTranslationLang,
                    onCycleLyricFont = vm::cycleLyricFontChoice,
                    onAdjustLyricOffset = vm::setLyricOffsetMs,
                )
            }

            if (themeGalleryOpen) {
                FullThemeGalleryDialog(
                    themes = themes,
                    activeThemeId = settings.themeId,
                    appearanceMode = settings.appearanceMode,
                    onSelectTheme = vm::setTheme,
                    onSetAppearanceMode = vm::setAppearanceMode,
                    onDismiss = { themeGalleryOpen = false },
                )
            }

            if (signInOpen) {
                GoogleSignInDialog(
                    onCookieCaptured = { cookie ->
                        signInOpen = false
                        vm.completeGoogleSignIn(cookie)
                    },
                    onDismiss = { signInOpen = false },
                )
            }

            val availRelease = updateState.available
            if (availRelease != null && !updateState.dismissed) {
                UpdateAvailableDialog(
                    release = availRelease,
                    downloading = updateState.downloading,
                    alreadyDownloaded = updateState.alreadyDownloaded,
                    downloadedLabel = updateState.downloadedLabel,
                    signatureMismatch = updateState.signatureMismatch,
                    progress = updateState.downloadProgress,
                    statusMessage = updateState.statusMessage,
                    onDownload = vm::downloadUpdate,
                    onUninstallOld = vm::openUninstallCurrentApp,
                    onDismiss = vm::dismissUpdatePrompt,
                )
            }

            // Sleek, quiet Apple/Spotify-grade floating feedback pill for every action (zero AI slop)
            AnimatedVisibility(
                visible = toastState != null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        bottom = if (nowPlayingOpen) 28.dp else if (playback.currentTrack != null) 152.dp else 88.dp,
                        start = 20.dp,
                        end = 20.dp,
                    ),
            ) {
                toastState?.let { t ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF1A191F).copy(alpha = 0.96f),
                        shadowElevation = 10.dp,
                        modifier = Modifier.border(
                            width = 0.8.dp,
                            color = if (t.isError) Color(0xFFFF6B6B).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (t.isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (t.isError) Color(0xFFFF7B7B) else visuals.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = t.message,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

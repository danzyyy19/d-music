package com.dmusic.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.IconButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dmusic.app.core.designsystem.AnimatedBackdrop
import com.dmusic.app.core.designsystem.AppTheme
import com.dmusic.app.core.designsystem.DMusicLaunchSplash
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.rememberAlbumColors
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.player.AppForegroundTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.dmusic.app.feature.browse.ChannelSwitcherDialog
import com.dmusic.app.feature.browse.DetailScreen
import com.dmusic.app.feature.browse.ExploreScreen
import com.dmusic.app.feature.browse.HomeScreen
import com.dmusic.app.feature.browse.LibraryScreen
import com.dmusic.app.feature.browse.LocalMusicFolderDialog
import com.dmusic.app.feature.browse.ProxySettingsDialog
import com.dmusic.app.feature.browse.SearchScreen
import com.dmusic.app.feature.browse.SongRecognitionDialog
import com.dmusic.app.feature.browse.SpotifyTransferDialog
import com.dmusic.app.feature.components.DMusicGlassBottomNavBar
import com.dmusic.app.feature.components.LocalDownloadedIds
import com.dmusic.app.feature.components.MonthlyCapsuleDialog
import com.dmusic.app.feature.components.NavBarTabItem
import com.dmusic.app.feature.player.AddToPlaylistDialog
import com.dmusic.app.feature.player.CarModeScreen
import com.dmusic.app.feature.player.FloatingMiniPlayer
import com.dmusic.app.feature.player.NowPlayingScreen
import com.dmusic.app.feature.settings.BannerPickerDialog
import com.dmusic.app.feature.settings.DMusicPrimaryButton
import com.dmusic.app.feature.settings.DMusicSecondaryButton
import com.dmusic.app.feature.settings.FullThemeGalleryDialog
import com.dmusic.app.feature.settings.GoogleSignInDialog
import com.dmusic.app.feature.settings.SettingsAndThemesScreen
import com.dmusic.app.feature.settings.UpdateAvailableDialog
import java.util.Calendar
import java.util.Locale

private enum class RootTab(val icon: ImageVector) {
    Home(Icons.Rounded.Home),
    Explore(Icons.Rounded.Explore),
    Search(Icons.Rounded.Search),
    Library(Icons.Rounded.LibraryMusic),
    Settings(Icons.Rounded.Tune),
}

class MainActivity : ComponentActivity() {
    private val _pendingDeepLink = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        extractLinkFromIntent(intent)?.let { _pendingDeepLink.value = it }
        val container = (application as MusicApplication).container
        setContent {
            val vm: MusicAppViewModel = viewModel(factory = MusicAppViewModel.Factory(container))
            MusicAppRoot(
                vm = vm,
                pendingDeepLinkFlow = _pendingDeepLink.asStateFlow(),
                onConsumeDeepLink = { _pendingDeepLink.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractLinkFromIntent(intent)?.let { _pendingDeepLink.value = it }
    }

    override fun onResume() {
        super.onResume()
        AppForegroundTracker.isAppInForeground = true
    }

    override fun onPause() {
        AppForegroundTracker.isAppInForeground = false
        super.onPause()
    }

    private fun extractLinkFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.takeIf { it.isNotBlank() }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}

@Composable
private fun MusicAppRoot(
    vm: MusicAppViewModel,
    pendingDeepLinkFlow: StateFlow<String?>,
    onConsumeDeepLink: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = view.context as? Activity
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val settings by vm.settings.collectAsStateWithLifecycle()
    val playback by vm.playbackState.collectAsStateWithLifecycle()
    val networkStatus by vm.networkStatus.collectAsStateWithLifecycle()
    val exoPlayer by vm.container.playerController.exoPlayerFlow.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val authMessage by vm.authMessage.collectAsStateWithLifecycle()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val jam by vm.jamState.collectAsStateWithLifecycle()
    val discordState by vm.discordState.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val offlinePlaylists by vm.offlinePlaylists.collectAsStateWithLifecycle()
    val activeDownloads by vm.activeDownloads.collectAsStateWithLifecycle()
    val syncingOfflineLyrics by vm.syncingOfflineLyrics.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val monthlyCapsules by vm.monthlyCapsules.collectAsStateWithLifecycle()
    val localAudioFolders by vm.localAudioFolders.collectAsStateWithLifecycle()
    val homeState by vm.home.collectAsStateWithLifecycle()
    val exploreState by vm.explore.collectAsStateWithLifecycle()
    val searchState by vm.search.collectAsStateWithLifecycle()
    val searchHistoryEntries by vm.searchHistoryEntries.collectAsStateWithLifecycle()
    val localPlaylists by vm.localPlaylists.collectAsStateWithLifecycle()
    val toastState by vm.toast.collectAsStateWithLifecycle()
    val libraryState by vm.library.collectAsStateWithLifecycle()
    val detailState by vm.detail.collectAsStateWithLifecycle()
    val relatedState by vm.related.collectAsStateWithLifecycle()
    val commentsState by vm.comments.collectAsStateWithLifecycle()
    val recognizePhase by vm.recognizePhase.collectAsStateWithLifecycle()
    val humPhase by vm.humPhase.collectAsStateWithLifecycle()
    val healthSnapshot by vm.healthSnapshot.collectAsStateWithLifecycle()
    val spotifyTransferState by vm.spotifyTransfer.collectAsStateWithLifecycle()
    val communityThemesState by vm.communityThemes.collectAsStateWithLifecycle()
    val themesFromFlow by vm.themesFlow.collectAsStateWithLifecycle()
    val activeAudioDevice by vm.activeAudioDevice.collectAsStateWithLifecycle()
    val restartPromptReason by vm.restartPromptReason.collectAsStateWithLifecycle()
    val trackPlaySummary by vm.trackPlaySummary.collectAsStateWithLifecycle()

    val savedBtEqProfiles = remember(settings.btDeviceEqProfilesJson) {
        vm.container.bluetoothEqManager.parseProfiles(settings.btDeviceEqProfilesJson).values
            .sortedBy { it.deviceName.lowercase() }
    }

    val themes = remember(themesFromFlow) { themesFromFlow.ifEmpty { vm.container.themes } }
    val activePreset = remember(themes, settings.themeId) {
        themes.firstOrNull { it.id == settings.themeId } ?: themes.first()
    }
    val albumColors = rememberAlbumColors(playback.currentTrack?.bestThumbUrl(544))
    val downloadedIds = remember(downloads) { downloads.map { it.track.id }.toSet() }

    // Determine whether a start-of-month Monthly Capsule banner should be shown on Home
    val homeCapsuleHighlight = remember(monthlyCapsules, settings.dismissedCapsuleMonthKey) {
        val now = Calendar.getInstance()
        val dayOfMonth = now.get(Calendar.DAY_OF_MONTH)
        if (dayOfMonth <= 10) {
            val prev = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
            val prevKey = String.format(Locale.US, "%04d-%02d", prev.get(Calendar.YEAR), prev.get(Calendar.MONTH) + 1)
            monthlyCapsules.firstOrNull { it.yearMonthKey == prevKey }
                ?.takeIf { settings.dismissedCapsuleMonthKey != it.yearMonthKey }
        } else null
    }

    val splashShown by vm.splashShown.collectAsStateWithLifecycle()
    val pendingDeepLink by pendingDeepLinkFlow.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(RootTab.Home) }
    var nowPlayingOpen by remember { mutableStateOf(false) }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        onConsumeDeepLink()
        vm.handleSharedOrDeepLink(link) {
            nowPlayingOpen = true
        }
    }
    var carModeOpen by remember { mutableStateOf(false) }
    var karaokeLaunchToken by remember { mutableStateOf(0) }
    var lyricsOrVideoWakeActive by remember { mutableStateOf(false) }
    var themeGalleryOpen by remember { mutableStateOf(false) }
    var bannerPickerOpen by remember { mutableStateOf(false) }
    var localFolderPickerOpen by remember { mutableStateOf(false) }
    var capsuleDialogIndex by remember { mutableStateOf<Int?>(null) }
    var signInOpen by remember { mutableStateOf(false) }
    var recognizeOpen by remember { mutableStateOf(false) }
    var spotifyTransferOpen by remember { mutableStateOf(false) }
    var proxyDialogOpen by remember { mutableStateOf(false) }
    var channelDialogOpen by remember { mutableStateOf(false) }
    var playlistPickerTrack by remember { mutableStateOf<Track?>(null) }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) vm.saveCustomBannerFromUri(context, uri)
    }

    val downloadFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) vm.saveDownloadFolderFromUri(context, uri)
    }

    val themeFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importThemeJsonUri(uri)
    }

    var pendingExportPlaylist by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    val exportLocalPlaylistM3u8Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val req = pendingExportPlaylist
        pendingExportPlaylist = null
        if (uri != null && req != null) {
            vm.exportLocalPlaylistToUri(req.first, uri, asM3u8 = true)
        }
    }
    val exportLocalPlaylistJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val req = pendingExportPlaylist
        pendingExportPlaylist = null
        if (uri != null && req != null) {
            vm.exportLocalPlaylistToUri(req.first, uri, asM3u8 = false)
        }
    }
    val importLocalPlaylistLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            vm.importLocalPlaylistFromUri(uri, fallbackName = "Playlist Impor")
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.exportBackupToUri(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importBackupFromUri(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            recognizeOpen = true
            vm.startSongRecognition()
        } else {
            vm.showToast("Izin mikrofon diperlukan untuk mengenali lagu", isError = true)
        }
    }

    val localAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var pendingOpenLocalFolders by remember { mutableStateOf(false) }
    val audioStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (pendingOpenLocalFolders) {
                pendingOpenLocalFolders = false
                vm.discoverLocalAudioFolders()
                localFolderPickerOpen = true
            }
            vm.scanLocalMusic()
        } else {
            pendingOpenLocalFolders = false
            vm.showToast("Izin penyimpanan audio diperlukan untuk memindai musik lokal", isError = true)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Media3 playback notification appears automatically once granted */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                val prefs = context.getSharedPreferences("dmusic_runtime_perms", android.content.Context.MODE_PRIVATE)
                if (!prefs.getBoolean("asked_post_notifications", false)) {
                    prefs.edit().putBoolean("asked_post_notifications", true).apply()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    val triggerSongRecognition: () -> Unit = {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            recognizeOpen = true
            vm.startSongRecognition()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val triggerLocalMusicScan: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(context, localAudioPermission) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            vm.scanLocalMusic()
        } else {
            audioStoragePermissionLauncher.launch(localAudioPermission)
        }
    }

    val triggerLocalFolderPicker: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(context, localAudioPermission) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            vm.discoverLocalAudioFolders()
            localFolderPickerOpen = true
        } else {
            pendingOpenLocalFolders = true
            audioStoragePermissionLauncher.launch(localAudioPermission)
        }
    }

    val openPlaylistPicker: (Track) -> Unit = { track ->
        playlistPickerTrack = track
        if (session != null && libraryState.playlists.isEmpty()) {
            vm.loadLibrary(force = false)
        }
    }

    LaunchedEffect(selectedTab, settings.localMusicEnabled) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (selectedTab == RootTab.Explore && exploreState.newAlbums.isEmpty() && exploreState.charts.topSongs.isEmpty()) {
            vm.loadExplore()
        } else if (selectedTab == RootTab.Library) {
            vm.loadLibrary(force = false)
            if (settings.localMusicEnabled &&
                libraryState.localTracks.isEmpty() &&
                ContextCompat.checkSelfPermission(context, localAudioPermission) == PackageManager.PERMISSION_GRANTED
            ) {
                vm.scanLocalMusic(showFeedback = false)
            }
        }
    }

    LaunchedEffect(nowPlayingOpen, detailState) {
        if (nowPlayingOpen || detailState != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
        if (!nowPlayingOpen) {
            lyricsOrVideoWakeActive = false
        }
    }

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

    // Keep screen awake ONLY when viewing Lyrics/Music Video OR in Car Mode!
    // Everywhere else in the app follows the phone's system screen sleep timeout.
    DisposableEffect(settings.keepScreenOn, nowPlayingOpen, lyricsOrVideoWakeActive, carModeOpen, activity) {
        val window = activity?.window
        val shouldKeep = carModeOpen || (settings.keepScreenOn && nowPlayingOpen && lyricsOrVideoWakeActive)
        if (shouldKeep) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler(enabled = carModeOpen || nowPlayingOpen || detailState != null) {
        when {
            carModeOpen -> carModeOpen = false
            nowPlayingOpen -> nowPlayingOpen = false
            detailState != null -> vm.closeDetail()
        }
    }

    AppTheme(
        preset = activePreset,
        appearanceMode = settings.appearanceMode,
        appLanguage = settings.appLanguage,
        appFontChoice = settings.appFontChoice,
        lyricFontChoice = settings.lyricFontChoice,
        dynamicAlbumAccent = settings.dynamicAlbumAccent,
        albumColors = albumColors,
    ) {
        val visuals = LocalAppVisuals.current
        val strings = LocalAppStrings.current

        SideEffect {
            val window = activity?.window ?: return@SideEffect
            val useDarkIcons = visuals.isLight && !nowPlayingOpen && !carModeOpen
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = useDarkIcons
            controller.isAppearanceLightNavigationBars = useDarkIcons
        }

        CompositionLocalProvider(LocalDownloadedIds provides downloadedIds) {
            val config = LocalConfiguration.current
            val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenWidthDp >= 560
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(visuals.background),
            ) {
                // Full Light & Dark mode ambient backdrop (never exposes dark windowBackground in Light Mode!)
                AnimatedBackdrop(
                    preset = visuals.preset,
                    albumColors = albumColors,
                    artworkUrl = playback.currentTrack?.bestThumbUrl(544),
                    animate = false,
                    isNowPlaying = false,
                    modifier = Modifier.fillMaxSize(),
                )

                // Full-bleed content layer scrolling cleanly behind the translucent glass dock!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier),
                ) {
                    val activeDetail = detailState
                    val extraMiniPadding = when {
                        isLandscape -> 0.dp
                        playback.currentTrack != null && !nowPlayingOpen -> 78.dp
                        else -> 0.dp
                    }
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = extraMiniPadding)) {
                        if (activeDetail != null) {
                            DetailScreen(
                                uiState = activeDetail,
                                currentTrackId = playback.currentTrack?.id,
                                onBack = vm::closeDetail,
                                onRetry = vm::retryDetail,
                                onOpenTarget = { target ->
                                    vm.openTarget(target)
                                    if (target is Target.Song) nowPlayingOpen = true
                                },
                                onPlayTracks = { list, idx ->
                                    list.getOrNull(idx)?.let { track ->
                                        vm.container.playerController.playTrack(track, list, idx)
                                        nowPlayingOpen = true
                                    }
                                },
                                onPlayNext = vm.container.playerController::playNext,
                                onAddToQueue = vm.container.playerController::addToQueue,
                                onDownloadTrack = vm::downloadTrack,
                                onDownloadAll = { tracks, col -> vm.downloadAll(tracks, col) },
                                onAddToPlaylist = openPlaylistPicker,
                                onOpenArtistForTrack = { track ->
                                    vm.openArtistFromTrack(
                                        track = track,
                                        onSwitchToSearch = {
                                            vm.closeDetail()
                                            selectedTab = RootTab.Search
                                        },
                                    )
                                },
                                onEditPlaylist = vm::editCurrentPlaylist,
                                onDeletePlaylist = vm::deletePlaylist,
                                onRemoveFromPlaylist = vm::removeTrackFromPlaylist,
                                onMoveLocalPlaylistTrack = vm::moveLocalPlaylistTrack,
                                onExportLocalPlaylist = { plId, plTitle, asM3u8 ->
                                    val safe = plTitle.replace(Regex("""[\\/:*?"<>|]"""), "_").take(40).ifBlank { "playlist" }
                                    pendingExportPlaylist = Triple(plId, plTitle, asM3u8)
                                    if (asM3u8) {
                                        exportLocalPlaylistM3u8Launcher.launch("$safe.m3u8")
                                    } else {
                                        exportLocalPlaylistJsonLauncher.launch("$safe.json")
                                    }
                                },
                                onToggleAutoSyncPlaylist = vm::toggleAutoSyncPlaylist,
                            )
                        } else {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                    (fadeIn(tween(220, easing = ease)) +
                                        slideInHorizontally(tween(240, easing = ease)) { fullW -> dir * (fullW / 24) }) togetherWith
                                        (fadeOut(tween(130, easing = ease)) +
                                            slideOutHorizontally(tween(140, easing = ease)) { fullW -> -dir * (fullW / 32) })
                                },
                                label = "root_tab_transition",
                            ) { tab ->
                                when (tab) {
                                    RootTab.Home -> HomeScreen(
                                        uiState = homeState,
                                        settings = settings,
                                        session = session,
                                        stats = stats,
                                        currentTrack = playback.currentTrack,
                                        isPlaying = playback.isPlaying,
                                        downloadsCount = downloads.size,
                                        homeCapsuleHighlight = homeCapsuleHighlight,
                                        onOpenCapsule = { cap ->
                                            val idx = monthlyCapsules.indexOfFirst { it.yearMonthKey == cap.yearMonthKey }.coerceAtLeast(0)
                                            capsuleDialogIndex = idx
                                        },
                                        onDismissCapsule = vm::dismissCapsuleForMonth,
                                        onOpenNowPlaying = { nowPlayingOpen = true },
                                        onOpenAccount = { selectedTab = RootTab.Settings },
                                        onOpenLibraryStats = { selectedTab = RootTab.Library },
                                        onSelectChip = { params -> vm.loadHome(params) },
                                        onRefresh = { vm.loadHome() },
                                        onOpenThemes = { themeGalleryOpen = true },
                                        onCustomizeBanner = { bannerPickerOpen = true },
                                        onOpenOfflineLibrary = { selectedTab = RootTab.Library },
                                        onToggleOfflineMode = vm::setOfflineMode,
                                        onOpenTarget = { target ->
                                            vm.openTarget(target)
                                            if (target is Target.Song) nowPlayingOpen = true
                                        },
                                        onPlayTrackFromShelf = { track, _ ->
                                            vm.container.playerController.playTrackWithSmartRadio(track)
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
                                        onOpenTarget = { target ->
                                            vm.openTarget(target)
                                            if (target is Target.Song) nowPlayingOpen = true
                                        },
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
                                        searchHistoryEntries = searchHistoryEntries,
                                        currentTrackId = playback.currentTrack?.id,
                                        onQueryChange = vm::onSearchQueryChange,
                                        onSubmitSearch = { q ->
                                            vm.submitSearch(q, onDirectSongOpened = { nowPlayingOpen = true })
                                        },
                                        onOpenSongRecognition = triggerSongRecognition,
                                        onLoadMoreSongs = vm::loadMoreSearchSongs,
                                        onDeleteHistoryEntry = vm::deleteSearchHistoryEntry,
                                        onClearHistory = vm::clearSearchHistory,
                                        onRecordHistoryTrack = vm::recordSearchHistoryTrack,
                                        onRecordHistoryCard = vm::recordSearchHistoryCard,
                                        onOpenTarget = { target ->
                                            vm.openTarget(target)
                                            if (target is Target.Song) nowPlayingOpen = true
                                        },
                                        onPlaySearchTrack = { track ->
                                            vm.container.playerController.playTrackWithSmartRadio(track)
                                            nowPlayingOpen = true
                                        },
                                        onPlayNext = vm.container.playerController::playNext,
                                        onAddToQueue = vm.container.playerController::addToQueue,
                                        onDownloadTrack = vm::downloadTrack,
                                        onAddToPlaylist = openPlaylistPicker,
                                        onOpenArtistForTrack = { track ->
                                            vm.openArtistFromTrack(
                                                track = track,
                                                onSwitchToSearch = { selectedTab = RootTab.Search },
                                            )
                                        },
                                    )
                                    RootTab.Library -> LibraryScreen(
                                        uiState = libraryState,
                                        session = session,
                                        downloads = downloads,
                                        offlinePlaylists = offlinePlaylists,
                                        localPlaylists = localPlaylists,
                                        activeDownloads = activeDownloads,
                                        syncingOfflineLyrics = syncingOfflineLyrics,
                                        stats = stats,
                                        monthlyCapsules = monthlyCapsules,
                                        offlineMode = settings.offlineMode,
                                        localMusicEnabled = settings.localMusicEnabled,
                                        localMusicFolders = settings.localMusicFolders,
                                        currentTrackId = playback.currentTrack?.id,
                                        onToggleOfflineMode = vm::setOfflineMode,
                                        onToggleLocalMusicEnabled = vm::setLocalMusicEnabled,
                                        onOpenLocalFolderPicker = triggerLocalFolderPicker,
                                        onOpenAllOfflinePlaylist = vm::openAllOfflinePlaylist,
                                        onOpenOfflinePlaylist = vm::openOfflinePlaylistDetail,
                                        onOpenLocalPlaylist = vm::openLocalPlaylistDetail,
                                        onCreateLocalPlaylist = { title -> vm.createLocalPlaylist(title) },
                                        onImportLocalPlaylist = {
                                            importLocalPlaylistLauncher.launch(arrayOf("application/json", "audio/x-mpegurl", "text/plain", "*/*"))
                                        },
                                        onOpenMonthlyCapsule = { idx -> capsuleDialogIndex = idx },
                                        onSyncOfflineLyrics = vm::syncOfflineLyrics,
                                        onPauseDownload = vm::pauseDownload,
                                        onResumeDownload = vm::resumeDownload,
                                        onRetryDownload = vm::retryDownload,
                                        onCancelDownload = vm::cancelDownload,
                                        onPauseAllDownloads = vm::pauseAllDownloads,
                                        onResumeAllDownloads = vm::resumeAllDownloads,
                                        onDismissDownloadTask = vm::dismissDownloadTask,
                                        onDeleteAllDownloads = vm::deleteAllDownloads,
                                        onOpenSignIn = { signInOpen = true },
                                        onRefresh = { vm.loadLibrary(force = true) },
                                        onScanLocalMusic = triggerLocalMusicScan,
                                        onCreatePlaylist = { title -> vm.createPlaylist(title) },
                                        onOpenTarget = { target ->
                                            vm.openTarget(target)
                                            if (target is Target.Song) nowPlayingOpen = true
                                        },
                                        onPlayOfflineTrack = { track, list ->
                                            vm.container.playerController.playTrack(track, list)
                                            nowPlayingOpen = true
                                        },
                                        onPlayNext = vm.container.playerController::playNext,
                                        onAddToQueue = vm.container.playerController::addToQueue,
                                        onDeleteDownload = vm::deleteDownload,
                                    )
                                    RootTab.Settings -> SettingsAndThemesScreen(
                                        themes = themes,
                                        settings = settings,
                                        session = session,
                                        authMessage = authMessage,
                                        jamState = jam,
                                        discordState = discordState,
                                        currentTrack = playback.currentTrack,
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
                                        onSetPreferStudioAudio = vm::setPreferStudioAudio,
                                        onSetShowSeekbarHeatmap = vm::setShowSeekbarHeatmap,
                                        onSetBackupStreamHls = vm::setBackupStreamHls,
                                        onOpenProxySettings = { proxyDialogOpen = true },
                                        onOpenChannelSwitcher = {
                                            vm.loadAccountChannels()
                                            channelDialogOpen = true
                                        },
                                        onOpenSpotifyTransfer = { spotifyTransferOpen = true },
                                        onOpenSongRecognition = triggerSongRecognition,
                                        onSetEqEnabled = vm::setEqEnabled,
                                        onPreviewEqBands = vm::previewEqBands,
                                        onSetEqBands = vm::setEqBands,
                                        onSetDiscordRpc = vm::setDiscordRpc,
                                        onVerifyDiscordToken = vm::verifyDiscordToken,
                                        onSaveDiscordToken = vm::saveDiscordToken,
                                        onClearDiscordToken = vm::clearDiscordToken,
                                        onReconnectDiscordRpc = vm::reconnectDiscordRpc,
                                        onSetCrossfadeSec = vm::setCrossfadeSec,
                                        onSetDownloadOpus = vm::setDownloadOpus,
                                        onPickDownloadFolder = { downloadFolderLauncher.launch(null) },
                                        onResetDownloadFolder = vm::resetDownloadFolder,
                                        onSetLocalMusicEnabled = vm::setLocalMusicEnabled,
                                        onOpenLocalFolderPicker = triggerLocalFolderPicker,
                                        onSetNotifArtStyle = vm::setNotifArtStyle,
                                        onSetNotifActionLeft = vm::setNotifActionLeft,
                                        onSetNotifActionRight = vm::setNotifActionRight,
                                        onSetNotifSubtitleMode = vm::setNotifSubtitleMode,
                                        onSetShowMiniLyricsOnPlayer = vm::setShowMiniLyricsOnPlayer,
                                        onSetMiniLyricsOptions = vm::setMiniLyricsOptions,
                                        onSetMiniLyricsFontSp = vm::setMiniLyricsFontSp,
                                        onSetLockscreenEnabled = vm::setLockscreenEnabled,
                                        onSetLockscreenStyle = vm::setLockscreenStyle,
                                        onSetLockscreenClockStyle = vm::setLockscreenClockStyle,
                                        onSetLockscreenLyricMode = vm::setLockscreenLyricMode,
                                        onSetLockscreenLyricExtras = vm::setLockscreenLyricExtras,
                                        onPreviewLockscreen = {
                                            runCatching {
                                                context.startActivity(LockScreenActivity.createIntent(context, preview = true))
                                            }
                                        },
                                        onStartJamKaraoke = {
                                            if (!playback.singEnabled) vm.container.playerController.toggleSingMode()
                                            vm.container.jamClient.setKaraokeMode(true)
                                            if (playback.currentTrack != null) {
                                                nowPlayingOpen = true
                                                karaokeLaunchToken++
                                            } else {
                                                vm.showToast("Putar lagu terlebih dahulu untuk memulai Karaoke Bersama")
                                            }
                                        },
                                        onSetWidgetStylePreset = vm::setWidgetStylePreset,
                                        onSetWidgetSurfaceMode = vm::setWidgetSurfaceMode,
                                        onSetWidgetCornerStyle = vm::setWidgetCornerStyle,
                                        onSetWidgetShowFavorite = vm::setWidgetShowFavorite,
                                        onPinHomeWidget = { style -> vm.pinHomeWidget(context, style) },
                                        onClearHistory = vm::clearHistory,
                                        onSaveJamServerUrl = vm::saveJamServerUrl,
                                        onSaveListenBrainz = vm::saveListenBrainz,
                                        onSaveLastFm = vm::saveLastFm,
                                        onOpenGoogleSignIn = { signInOpen = true },
                                        onSignOut = vm::signOut,
                                        onCreateJam = { name -> vm.container.jamClient.createRoom(settings.jamServerUrl, name) },
                                        onJoinJam = { code, name -> vm.container.jamClient.joinRoom(settings.jamServerUrl, code, name) },
                                        onLeaveJam = vm.container.jamClient::leave,
                                        onEndJam = vm.container.jamClient::endRoom,
                                        onSetJamPermissions = vm.container.jamClient::setGuestPermissions,
                                        activeAudioDevice = activeAudioDevice,
                                        savedBtEqProfiles = savedBtEqProfiles,
                                        isNetworkMetered = networkStatus.isMetered,
                                        backHandlerEnabled = !nowPlayingOpen && !carModeOpen && detailState == null,
                                        onSetDynamicIslandLyrics = vm::setDynamicIslandLyricsEnabled,
                                        onSetDynamicIslandStyle = vm::setDynamicIslandStyle,
                                        onSetDynamicIslandSurface = vm::setDynamicIslandSurface,
                                        onSetDynamicIslandSize = vm::setDynamicIslandSize,
                                        onSetDynamicIslandCameraMode = vm::setDynamicIslandCameraMode,
                                        onSetDynamicIslandCutoutGapDp = vm::setDynamicIslandCutoutGapDp,
                                        onSetDynamicIslandCompactHeightDp = vm::setDynamicIslandCompactHeightDp,
                                        onAutoCalibrateDynamicIslandCutout = { vm.autoCalibrateDynamicIslandCutout(context) },
                                        onSetDynamicIslandShowWaveform = vm::setDynamicIslandShowWaveform,
                                        onSetDynamicIslandHideInApp = vm::setDynamicIslandHideInApp,
                                        onSetDynamicIslandHideWhenPaused = vm::setDynamicIslandHideWhenPaused,
                                        onSetDynamicIslandOffset = vm::setDynamicIslandOffset,
                                        onSetWifiAudioQuality = vm::setWifiAudioQuality,
                                        onSetCellularAudioQuality = vm::setCellularAudioQuality,
                                        onSetDownloadWifiOnly = vm::setDownloadWifiOnly,
                                        onSetBtAutoEqEnabled = vm::setBtAutoEqEnabled,
                                        onSaveEqProfileForDevice = { en, pr, b -> vm.saveEqProfileForActiveDevice(en, pr, b) },
                                        onDeleteBtEqProfile = vm::deleteBtEqProfile,
                                        onExportBackup = {
                                            val stamp = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date())
                                            exportBackupLauncher.launch("dmusic-backup-$stamp.json")
                                        },
                                        onImportBackup = {
                                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        onOpenCarMode = { carModeOpen = true },
                                        healthSnapshot = healthSnapshot,
                                        onRefreshHealth = vm::refreshAppHealth,
                                        onSetSmoothAudioDucking = vm::setSmoothAudioDucking,
                                        onSetAutoResumeAfterMedia = vm::setAutoResumeAfterMedia,
                                        onSetMonoAudio = vm::setMonoAudio,
                                        onSetAudioBalance = vm::setAudioBalance,
                                        onSetAudioCacheLimitMb = vm::setAudioCacheLimitMb,
                                        onClearAudioCache = vm::clearAudioDiskCache,
                                        onClearImageCache = vm::clearImageDiskCache,
                                        onClearLyricsCache = vm::clearLyricsDiskCache,
                                        onClearOkHttpCache = vm::clearOkHttpDiskCache,
                                        onOptimizeHealthNow = vm::optimizeAppHealthNow,
                                    )
                                }
                            }
                        }
                    }

                    // Adaptive Bottom Bar:
                    // - Portrait: stacked frosted Mini-Player + Liquid-Glass NavBar
                    // - Landscape: single unified horizontal strip (Mini-Player left + NavBar right) saving vertical space!
                    val navItems = remember(strings) {
                        RootTab.entries.map { tab ->
                            val label = when (tab) {
                                RootTab.Home -> strings.home
                                RootTab.Explore -> strings.explore
                                RootTab.Search -> strings.search
                                RootTab.Library -> strings.library
                                RootTab.Settings -> strings.settings
                            }
                            NavBarTabItem(id = tab.name, label = label, icon = tab.icon)
                        }
                    }
                    val bottomScrim = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            visuals.background.copy(alpha = if (visuals.isLight) 0.88f else 0.84f),
                            visuals.background.copy(alpha = if (visuals.isLight) 0.98f else 0.96f),
                        )
                    )
                    if (isLandscape) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(bottomScrim)
                                .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (playback.currentTrack != null && !nowPlayingOpen) {
                                Box(modifier = Modifier.weight(0.42f)) {
                                    FloatingMiniPlayer(
                                        state = playback,
                                        positionMsFlow = vm.playbackPositionMs,
                                        onOpenNowPlaying = { nowPlayingOpen = true },
                                        onTogglePlayPause = vm.container.playerController::togglePlayPause,
                                        onSkipNext = vm.container.playerController::skipNext,
                                        onSkipPrev = vm.container.playerController::skipPrevious,
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(if (playback.currentTrack != null && !nowPlayingOpen) 0.58f else 1f)) {
                                DMusicGlassBottomNavBar(
                                    items = navItems,
                                    selectedIndex = RootTab.entries.indexOf(selectedTab),
                                    onSelect = { idx ->
                                        vm.closeDetail()
                                        selectedTab = RootTab.entries[idx]
                                    },
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(bottomScrim)
                                .padding(top = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AnimatedVisibility(
                                visible = playback.currentTrack != null && !nowPlayingOpen,
                                enter = slideInVertically(
                                    initialOffsetY = { it / 2 },
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                                ) + fadeIn(tween(180)),
                                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(140)),
                            ) {
                                FloatingMiniPlayer(
                                    state = playback,
                                    positionMsFlow = vm.playbackPositionMs,
                                    onOpenNowPlaying = { nowPlayingOpen = true },
                                    onTogglePlayPause = vm.container.playerController::togglePlayPause,
                                    onSkipNext = vm.container.playerController::skipNext,
                                    onSkipPrev = vm.container.playerController::skipPrevious,
                                )
                            }

                            DMusicGlassBottomNavBar(
                                items = navItems,
                                selectedIndex = RootTab.entries.indexOf(selectedTab),
                                onSelect = { idx ->
                                    vm.closeDetail()
                                    selectedTab = RootTab.entries[idx]
                                },
                            )
                        }
                    }
                }

                // Full-screen Now Playing overlay with smooth spring motion
                AnimatedVisibility(
                    visible = nowPlayingOpen && playback.currentTrack != null,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                    ) + fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    val curId = playback.currentTrack?.id
                    NowPlayingScreen(
                        state = playback,
                        positionMsFlow = vm.playbackPositionMs,
                        settings = settings,
                        exoPlayer = exoPlayer,
                        isDownloaded = curId != null && curId in downloadedIds,
                        downloadTask = curId?.let { activeDownloads[it] },
                        relatedState = relatedState,
                        commentsState = commentsState,
                        signedIn = session != null,
                        onClose = { nowPlayingOpen = false },
                        onOpenThemePicker = { themeGalleryOpen = true },
                        onTogglePlayPause = vm.container.playerController::togglePlayPause,
                        onSkipNext = vm.container.playerController::skipNext,
                        onSkipPrev = vm.container.playerController::skipPrevious,
                        onSeekTo = vm.container.playerController::seekTo,
                        onRetryPlayback = vm.container.playerController::retryCurrentTrack,
                        onToggleShuffle = vm.container.playerController::toggleShuffle,
                        onCycleRepeat = vm.container.playerController::cycleRepeatMode,
                        onToggleLike = vm.container.playerController::toggleLikeCurrent,
                        onSetSpeed = vm.container.playerController::setPlaybackSpeed,
                        onSetPitchSemitones = vm.container.playerController::setPitchSemitones,
                        onSetLinkPitchToSpeed = vm.container.playerController::setLinkPitchToSpeed,
                        onResetPacePitch = vm.container.playerController::resetSpeedAndPitch,
                        onToggleSing = vm.container.playerController::toggleSingMode,
                        onSetSingVocalLevel = vm.container.playerController::setSingVocalLevel,
                        onToggleVideoMode = vm.container.playerController::toggleVideoMode,
                        onSelectVideoQuality = vm::selectVideoQuality,
                        onDownloadCurrent = { playback.currentTrack?.let(vm::downloadTrack) },
                        onDownloadTrack = vm::downloadTrack,
                        onTapAbLoop = vm.container.playerController::tapAbLoop,
                        onSetSleepDuration = vm.container.playerController::setSleepTimerDuration,
                        onSetSleepUntilClock = vm.container.playerController::setSleepTimerUntilClock,
                        onSetSleepEndOfTrack = vm.container.playerController::setSleepEndOfTrack,
                        onCancelSleep = vm.container.playerController::cancelSleepTimer,
                        onSetEqEnabled = vm::setEqEnabled,
                        onPreviewEqBands = vm::previewEqBands,
                        onSetEqBands = vm::setEqBands,
                        onCycleSeekbarStyle = vm::cycleSeekbarStyle,
                        onCycleVisualizerStyle = vm::cycleVisualizerStyle,
                        onPlayQueueIndex = vm.container.playerController::playQueueIndex,
                        onMoveQueueIndex = vm::moveQueueItem,
                        onRemoveQueueIndex = vm::removeFromQueueWithUndo,
                        onClearUpcomingQueue = vm.container.playerController::clearUpcomingQueue,
                        onSaveQueueAsPlaylist = vm::saveCurrentQueueAsLocalPlaylist,
                        onSelectLyricSource = vm.container.playerController::selectLyricSource,
                        onChangeLyricMode = vm::setLyricMode,
                        onToggleRomanization = { vm.setShowRomanization(!settings.showRomanization) },
                        onToggleTranslation = { vm.setShowTranslation(!settings.showTranslation) },
                        onSelectTranslationLang = vm::setTranslationLang,
                        onCycleLyricFont = vm::cycleLyricFontChoice,
                        onAdjustLyricOffset = { targetMs ->
                            val cur = playback.songLyricOffsetMs ?: settings.lyricOffsetMs
                            vm.adjustCurrentSongLyricOffset(targetMs - cur)
                        },
                        onResetSongLyricOffset = vm.container.playerController::resetSongLyricOffset,
                        onRetryLyrics = vm.container.playerController::retryLyrics,
                        onLoadRelated = vm::loadRelatedForCurrent,
                        onLoadComments = { vm.loadCommentsForCurrent(force = false) },
                        onSortComments = vm::sortComments,
                        onLoadMoreComments = vm::loadMoreComments,
                        onLoadCommentReplies = vm::loadCommentReplies,
                        onToggleLikeComment = vm::toggleLikeComment,
                        onPostComment = vm::postComment,
                        onPostCommentReply = vm::postCommentReply,
                        onOpenTarget = { target ->
                            if (target !is Target.Song) nowPlayingOpen = false
                            vm.openTarget(target)
                        },
                        onPlayRelatedTrack = { track ->
                            vm.container.playerController.playTrackWithSmartRadio(track)
                        },
                        onPlayNext = vm.container.playerController::playNext,
                        onAddToQueue = vm.container.playerController::addToQueue,
                        onAddToPlaylist = openPlaylistPicker,
                        onOpenArtist = { track, link ->
                            vm.openArtistFromTrack(
                                track = track,
                                link = link,
                                onSwitchToSearch = {
                                    vm.closeDetail()
                                    selectedTab = RootTab.Search
                                },
                                onOpened = {
                                    nowPlayingOpen = false
                                },
                            )
                        },
                        onOpenAlbum = { track ->
                            vm.openAlbumFromTrack(
                                track = track,
                                onSwitchToSearch = {
                                    vm.closeDetail()
                                    selectedTab = RootTab.Search
                                },
                                onOpened = {
                                    nowPlayingOpen = false
                                },
                            )
                        },
                        onToggleMiniLyrics = vm::setShowMiniLyricsOnPlayer,
                        onSetMiniLyricsOptions = vm::setMiniLyricsOptions,
                        onSetMiniLyricsFontSp = vm::setMiniLyricsFontSp,
                        jamState = jam,
                        karaokeLaunchToken = karaokeLaunchToken,
                        onKeepScreenActiveChange = { keep -> lyricsOrVideoWakeActive = keep },
                        activeAudioDevice = activeAudioDevice,
                        hasSavedDeviceEqProfile = savedBtEqProfiles.any { it.deviceKey == activeAudioDevice.key },
                        trackPlaySummary = trackPlaySummary,
                        onDismissError = vm::dismissPlaybackError,
                        onToggleBtAutoEq = vm::setBtAutoEqEnabled,
                        onSaveEqProfileForDevice = { en, pr, b -> vm.saveEqProfileForActiveDevice(en, pr, b) },
                        onDeleteEqProfileForDevice = { vm.deleteBtEqProfile(activeAudioDevice.key) },
                        onToggleDynamicIsland = vm::setDynamicIslandLyricsEnabled,
                        onOpenCarMode = { carModeOpen = true },
                        onShowToast = { msg -> vm.showToast(msg) },
                    )
                }

                // Full-screen High-Contrast Car Mode / Driver Cockpit overlay
                AnimatedVisibility(
                    visible = carModeOpen,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(180)),
                ) {
                    CarModeScreen(
                        state = playback,
                        positionMsFlow = vm.playbackPositionMs,
                        activeAudioDevice = activeAudioDevice,
                        isOnline = networkStatus.isOnline,
                        globalLyricOffsetMs = settings.lyricOffsetMs,
                        onTogglePlayPause = vm.container.playerController::togglePlayPause,
                        onSkipNext = vm.container.playerController::skipNext,
                        onSkipPrev = vm.container.playerController::skipPrevious,
                        onToggleLike = vm.container.playerController::toggleLikeCurrent,
                        onClose = { carModeOpen = false },
                    )
                }

                // Direct Banner Customizer Dialog (triggered right from Home pencil icon!)
                if (bannerPickerOpen) {
                    BannerPickerDialog(
                        selected = settings.bannerStyle,
                        hasCustomPhoto = settings.customBannerPath.isNotBlank(),
                        onSelect = {
                            vm.setBannerStyle(it)
                            bannerPickerOpen = false
                        },
                        onPickPhoto = {
                            bannerPickerOpen = false
                            bannerPickerLauncher.launch("image/*")
                        },
                        onOpenThemeGallery = {
                            bannerPickerOpen = false
                            themeGalleryOpen = true
                        },
                        onDismiss = { bannerPickerOpen = false },
                    )
                }

                // Local External Music Folder Selector Dialog
                if (localFolderPickerOpen) {
                    LocalMusicFolderDialog(
                        folders = localAudioFolders,
                        selectedFolders = settings.localMusicFolders,
                        onSave = { picked -> vm.setLocalMusicFolders(picked) },
                        onDismiss = { localFolderPickerOpen = false },
                    )
                }

                // Monthly Listening Recap Capsule Viewer
                capsuleDialogIndex?.let { startIdx ->
                    if (monthlyCapsules.isNotEmpty()) {
                        MonthlyCapsuleDialog(
                            capsules = monthlyCapsules,
                            initialIndex = startIdx,
                            onPlayTracks = { tracks ->
                                if (tracks.isNotEmpty()) {
                                    vm.container.playerController.playTrack(tracks.first(), tracks, 0)
                                    nowPlayingOpen = true
                                }
                            },
                            onDismiss = { capsuleDialogIndex = null },
                        )
                    } else {
                        capsuleDialogIndex = null
                    }
                }

                if (themeGalleryOpen) {
                    FullThemeGalleryDialog(
                        themes = themes,
                        activeThemeId = settings.themeId,
                        appearanceMode = settings.appearanceMode,
                        communityState = communityThemesState,
                        onSelectTheme = vm::setTheme,
                        onSetAppearanceMode = vm::setAppearanceMode,
                        onLoadCommunityThemes = vm::loadCommunityThemes,
                        onInstallCommunityTheme = vm::installCommunityTheme,
                        onImportThemeJson = { themeFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onDeleteCustomTheme = vm::deleteCustomTheme,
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

                playlistPickerTrack?.let { targetTrack ->
                    AddToPlaylistDialog(
                        track = targetTrack,
                        playlists = libraryState.playlists,
                        localPlaylists = localPlaylists,
                        signedIn = session != null,
                        onSelectPlaylist = { plId, plTitle -> vm.addTrackToPlaylist(plId, plTitle, targetTrack) },
                        onCreateLocalPlaylist = { newTitle ->
                            vm.createLocalPlaylist(newTitle, initialTracks = listOf(targetTrack))
                        },
                        onCreateNewPlaylist = { newTitle -> vm.createPlaylist(newTitle, initialTrack = targetTrack) },
                        onOpenSignIn = { signInOpen = true },
                        onDismiss = { playlistPickerTrack = null },
                    )
                }

                if (recognizeOpen) {
                    SongRecognitionDialog(
                        phase = recognizePhase,
                        humPhase = humPhase,
                        currentTrack = playback.currentTrack,
                        onStartAgain = vm::startSongRecognition,
                        onStartHumPitch = vm::startHumPitchRecognition,
                        onCancelHumPitch = vm::cancelHumPitchRecognition,
                        onSaveContourForCurrent = vm::saveHumContourForCurrentTrack,
                        onIdentifyLyricsPhrase = vm::identifySongFromLyricsPhrase,
                        onIdentifyLyricsHypotheses = vm::identifySongFromLyricsHypotheses,
                        onCancel = vm::cancelSongRecognition,
                        onPlayTrack = { track ->
                            vm.resetSongRecognition()
                            vm.resetHumPitchRecognition()
                            vm.container.playerController.playTrackWithSmartRadio(track)
                            nowPlayingOpen = true
                        },
                        onSearchQuery = { q ->
                            vm.resetSongRecognition()
                            vm.resetHumPitchRecognition()
                            selectedTab = RootTab.Search
                            vm.submitSearch(q)
                        },
                        onDismiss = {
                            vm.cancelSongRecognition()
                            vm.cancelHumPitchRecognition()
                            recognizeOpen = false
                        },
                    )
                }

                if (spotifyTransferOpen) {
                    SpotifyTransferDialog(
                        uiState = spotifyTransferState,
                        signedIn = session != null,
                        onStartTransfer = vm::startSpotifyTransfer,
                        onPlayMatched = { tracks ->
                            if (tracks.isNotEmpty()) {
                                vm.container.playerController.playTrack(tracks.first(), tracks, 0)
                                nowPlayingOpen = true
                            }
                        },
                        onSaveToPlaylist = vm::saveTransferredPlaylistToYtm,
                        onReset = vm::clearSpotifyTransfer,
                        onDismiss = { spotifyTransferOpen = false },
                    )
                }

                if (proxyDialogOpen) {
                    ProxySettingsDialog(
                        mode = settings.proxyMode,
                        customUrl = settings.proxyCustomUrl,
                        onSave = vm::setProxy,
                        onDismiss = { proxyDialogOpen = false },
                    )
                }

                if (channelDialogOpen) {
                    ChannelSwitcherDialog(
                        channels = channels,
                        onSelect = vm::selectAccountChannel,
                        onDismiss = { channelDialogOpen = false },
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
                        onDownloadBackground = vm::downloadUpdateInBackground,
                        onUninstallOld = vm::openUninstallCurrentApp,
                        onDismiss = vm::dismissUpdatePrompt,
                    )
                }

                // App Restart Prompt for restart-sensitive changes (language switch, backup restore)
                restartPromptReason?.let { reason ->
                    AppRestartDialog(
                        message = reason,
                        onRestartNow = {
                            vm.dismissRestartPrompt()
                            val relaunch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            }
                            if (relaunch != null) {
                                context.startActivity(relaunch)
                            }
                            activity?.finishAffinity()
                        },
                        onDismiss = vm::dismissRestartPrompt,
                    )
                }

                // Clear top floating notification banner whenever device loses internet connectivity
                AnimatedVisibility(
                    visible = !networkStatus.isOnline && splashShown,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(200)),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 6.dp, start = 16.dp, end = 16.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF2B1318).copy(alpha = 0.94f),
                        shadowElevation = 8.dp,
                        modifier = Modifier.border(
                            0.9.dp,
                            Color(0xFFFF7B7B).copy(alpha = 0.45f),
                            RoundedCornerShape(14.dp),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = "Offline",
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (playback.isWaitingForNetwork) {
                                    "Tidak ada internet · Menunggu sambungan ulang..."
                                } else {
                                    "Tidak tersambung internet · Lagu offline tetap tersedia"
                                },
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (!nowPlayingOpen && downloads.isNotEmpty()) {
                                Text(
                                    text = "Offline",
                                    color = Color(0xFFFFB4AB),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable {
                                            vm.closeDetail()
                                            selectedTab = RootTab.Library
                                            vm.openAllOfflinePlaylist()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                // Quiet floating feedback pill with optional Undo action (Light & Dark aware)
                AnimatedVisibility(
                    visible = toastState != null,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (nowPlayingOpen) 28.dp else if (playback.currentTrack != null) 156.dp else 90.dp,
                            start = 20.dp,
                            end = 20.dp,
                        ),
                ) {
                    toastState?.let { t ->
                        val toastBg = if (visuals.isLight) Color(0xFF1A191F).copy(alpha = 0.94f) else Color(0xFF1A191F).copy(alpha = 0.96f)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = toastBg,
                            shadowElevation = 10.dp,
                            modifier = Modifier.border(
                                width = 0.8.dp,
                                color = if (t.isError) Color(0xFFE06C75).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (t.undoLabel != null && t.onUndo != null) {
                                    Text(
                                        text = t.undoLabel,
                                        color = visuals.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { t.onUndo.invoke() }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Branded animated D'Music launch splash overlay (runs ONCE per process, never replays on rotation!)
                if (!splashShown) {
                    DMusicLaunchSplash(
                        logoStyle = settings.logoStyle,
                        onFinished = vm::markSplashShown,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppRestartDialog(
    message: String,
    onRestartNow: () -> Unit,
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Refresh, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                        Text("Mulai Ulang D'Music", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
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
                        text = "Nanti",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    DMusicPrimaryButton(
                        text = "Mulai Ulang",
                        icon = Icons.Rounded.Refresh,
                        onClick = onRestartNow,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

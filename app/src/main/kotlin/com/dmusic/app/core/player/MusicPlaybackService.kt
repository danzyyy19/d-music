package com.dmusic.app.core.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.dmusic.app.MainActivity
import com.dmusic.app.MusicApplication
import com.dmusic.app.R
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.vault.NotificationActionChoice
import com.dmusic.app.core.vault.UserSettings
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Full Android Auto `MediaLibraryService` & Dual-Deck Background Audio Engine:
 * - Browsable Android Auto & Google Assistant media tree (Terakhir Diputar, Offline, Playlist, Sering Diputar + Voice Search)
 * - Dual ExoPlayer Decks (Deck A + Deck B) sharing `AudioDiskCacheManager` (`SimpleCache`) and synced 10-Band EQ
 *   for true equal-power seamless crossfade with 0ms discontinuity via `MediaLibrarySession.setPlayer(...)`
 * - Smooth cosine Audio Focus Ducking managed by `SmoothAudioFocusManager`
 * - Custom Media Notification buttons, styled 2:1 Samsung One UI artwork, Lockscreen Player, & Dynamic Island Lyrics
 */
class MusicPlaybackService : MediaLibraryService() {
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var activePlayer: ExoPlayer? = null
    private var secondaryPlayer: ExoPlayer? = null
    private var activeSessionWrapper: Player? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val autoTree = AndroidAutoLibraryTree()

    @Volatile
    private var latestStyledMeta: MediaMetadata? = null
    @Volatile
    private var lockscreenEnabledFlag: Boolean = false
    @Volatile
    private var globalLyricOffsetMs: Int = 0
    private var screenOffReceiver: BroadcastReceiver? = null
    private var dynamicIslandOverlay: DynamicIslandLyricsOverlay? = null
    private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()

    @OptIn(UnstableApi::class)
    private fun buildExoDeck(
        eqProc: TenBandEqAudioProcessor,
        app: MusicApplication,
    ): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(eqProc))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val upstreamFactory = ChunkedStreamDataSource.Factory(
            httpClient = app.container.httpClient,
            userAgent = StreamResolverClient.VISIONOS_UA,
        )
        val cachedDataSourceFactory = app.container.audioDiskCache.wrapDataSourceFactory(upstreamFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 60_000,
                /* maxBufferMs = */ 300_000,
                /* bufferForPlaybackMs = */ 350,
                /* bufferForPlaybackAfterRebufferMs = */ 1_200,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(cachedDataSourceFactory)
            .setLoadErrorHandlingPolicy(createLoadErrorHandlingPolicy())

        // handleAudioFocus = false -> delegated cleanly to SmoothAudioFocusManager for velvety cosine ducking!
        return ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun wrapDeckForSession(deck: ExoPlayer, controller: PlayerController): ForwardingPlayer {
        return object : ForwardingPlayer(deck) {
            override fun addListener(listener: Player.Listener) {
                sessionListeners.add(listener)
                super.addListener(listener)
            }

            override fun removeListener(listener: Player.Listener) {
                sessionListeners.remove(listener)
                super.removeListener(listener)
            }

            override fun getMediaMetadata(): MediaMetadata {
                return latestStyledMeta ?: super.getMediaMetadata()
            }

            override fun getCurrentMediaItem(): MediaItem? {
                val base = super.getCurrentMediaItem() ?: return null
                val styled = latestStyledMeta ?: return base
                return base.buildUpon().setMediaMetadata(styled).build()
            }

            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .addAll(
                        COMMAND_SEEK_TO_NEXT,
                        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        COMMAND_SEEK_TO_PREVIOUS,
                        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    )
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    COMMAND_SEEK_TO_NEXT,
                    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    COMMAND_SEEK_TO_PREVIOUS,
                    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = true
            override fun hasPreviousMediaItem(): Boolean = true

            // Route external Play/Pause (Notification, Bluetooth, Lockscreen, Android Auto) through PlayerController
            // so SmoothAudioFocusManager and call/video auto-resume ALWAYS stay 100% synchronized!
            override fun play() = controller.playFromExternalControl()
            override fun pause() = controller.pauseFromExternalControl()
            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) controller.playFromExternalControl()
                else controller.pauseFromExternalControl()
            }

            // Guard against Media3 empty-list wipes after out-of-band Android Auto / Bluetooth resumption handoffs!
            override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
                if (mediaItems.isEmpty()) return
                super.setMediaItems(mediaItems, resetPosition)
            }

            override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
                if (mediaItems.isEmpty()) return
                super.setMediaItems(mediaItems, startIndex, startPositionMs)
            }

            override fun seekToNext() = controller.skipNext()
            override fun seekToNextMediaItem() = controller.skipNext()
            override fun seekToPrevious() = controller.skipPrevious()
            override fun seekToPreviousMediaItem() = controller.skipPrevious()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as MusicApplication
        val controller = app.container.playerController
        val preferences = app.container.preferences
        val database = app.container.database
        val downloadManager = app.container.downloadManager
        val musicRepo = app.container.musicRepository

        val deckA = buildExoDeck(app.container.eqProcessor, app)
        val deckB = buildExoDeck(app.container.eqProcessorSecondary, app)
        activePlayer = deckA
        secondaryPlayer = deckB

        val initialWrapper = wrapDeckForSession(deckA, controller)
        activeSessionWrapper = initialWrapper

        val libraryCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controllerInfo)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(SessionCommand(CMD_LIKE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(CMD_REWIND_10, Bundle.EMPTY))
                    .add(SessionCommand(CMD_FORWARD_10, Bundle.EMPTY))
                    .add(SessionCommand(CMD_STOP_CLOSE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_LIKE -> controller.toggleLikeCurrent()
                    CMD_SHUFFLE -> controller.toggleShuffle()
                    CMD_REPEAT -> controller.cycleRepeatMode()
                    CMD_REWIND_10 -> controller.seekTo((controller.positionMs.value - 10_000L).coerceAtLeast(0L))
                    CMD_FORWARD_10 -> controller.seekTo(controller.positionMs.value + 10_000L)
                    CMD_STOP_CLOSE -> {
                        controller.onStoppedFromNotification()
                        activePlayer?.apply {
                            pause()
                            stop()
                            clearMediaItems()
                        }
                        secondaryPlayer?.apply {
                            pause()
                            stop()
                            clearMediaItems()
                        }
                        @Suppress("DEPRECATION")
                        stopForeground(true)
                        stopSelf()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                controller.resumeFromColdStart()
                val cur = activePlayer?.currentMediaItem
                val items = if (cur != null) listOf(cur) else emptyList()
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(items, 0, activePlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L)
                )
            }

            // -------------------------------------------------- Android Auto Browsable Media Tree

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<MediaItem>> {
                return Futures.immediateFuture(LibraryResult.ofItem(autoTree.rootItem(), params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
                val allItems = withContext(Dispatchers.IO) {
                    val stats = runCatching { database.getListeningStats() }.getOrDefault(com.dmusic.app.core.database.ListeningStats())
                    val locals = runCatching { database.listLocalPlaylists() }.getOrDefault(emptyList())
                    autoTree.childrenFor(
                        parentId = parentId,
                        stats = stats,
                        downloads = downloadManager.downloads.value,
                        offlinePlaylists = downloadManager.offlinePlaylists.value,
                        localPlaylists = locals,
                    )
                }
                val paged = AndroidAutoLibraryTree.paginate(allItems, page, pageSize.coerceIn(1, 100))
                LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String,
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val ctx = autoTree.lookupTrackContext(mediaId)
                return if (ctx != null) {
                    Futures.immediateFuture(LibraryResult.ofItem(autoTree.playableItem(ctx.track, ctx.queue), null))
                } else {
                    Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                }
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
                val clean = query.trim()
                if (clean.isEmpty()) {
                    return@future LibraryResult.ofVoid(params)
                }
                val found = withContext(Dispatchers.IO) {
                    val localMatches = downloadManager.downloads.value
                        .map { it.track }
                        .filter { it.title.contains(clean, true) || it.artistLine.contains(clean, true) }
                    val remoteMatches = if (app.container.networkMonitor.isOnline) {
                        runCatching { musicRepo.searchSongsRaw(clean).tracks.take(15) }.getOrDefault(emptyList())
                    } else emptyList()
                    (localMatches + remoteMatches).distinctBy { it.id }.take(20)
                }
                val items = autoTree.registerSearchResults(clean, found)
                session.notifySearchResultChanged(browser, clean, items.size, params)
                LibraryResult.ofVoid(params)
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val all = autoTree.getSearchResults(query)
                val paged = AndroidAutoLibraryTree.paginate(all, page, pageSize.coerceIn(1, 50))
                return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val picked = mediaItems.getOrNull(startIndex.coerceAtLeast(0)) ?: mediaItems.firstOrNull()
                if (picked != null) {
                    val ctx = autoTree.lookupTrackContext(picked.mediaId)
                    if (ctx != null) {
                        controller.playTrack(ctx.track, ctx.queue)
                        return Futures.immediateFuture(
                            MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                        )
                    }
                    // Voice assistant query ("Ok Google, play ... on D'Music")
                    val voiceQuery = picked.requestMetadata.searchQuery
                        ?.takeIf { it.isNotBlank() }
                        ?: picked.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
                    if (!voiceQuery.isNullOrBlank()) {
                        serviceScope.launch {
                            val match = withContext(Dispatchers.IO) {
                                downloadManager.downloads.value.firstOrNull {
                                    it.track.title.contains(voiceQuery, true) || it.track.artistLine.contains(voiceQuery, true)
                                }?.track ?: runCatching {
                                    musicRepo.searchSongsRaw(voiceQuery).tracks.firstOrNull()
                                }.getOrNull()
                            }
                            if (match != null) {
                                controller.playTrackWithSmartRadio(match)
                            }
                        }
                        return Futures.immediateFuture(
                            MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                        )
                    }
                }
                return super.onSetMediaItems(mediaSession, controllerInfo, mediaItems, startIndex, startPositionMs)
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
            ): ListenableFuture<MutableList<MediaItem>> {
                val first = mediaItems.firstOrNull()
                if (first != null) {
                    val ctx = autoTree.lookupTrackContext(first.mediaId)
                    if (ctx != null) {
                        controller.playTrack(ctx.track, ctx.queue)
                        return Futures.immediateFuture(mutableListOf())
                    }
                }
                return Futures.immediateFuture(mediaItems)
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val session = MediaLibrarySession.Builder(this, initialWrapper, libraryCallback)
            .setSessionActivity(sessionActivity)
            .build()
        mediaLibrarySession = session

        // Attach Dual Decks (A + B) and live session player swap handler for zero-glitch equal-power crossfade!
        controller.attachPlayer(
            player = deckA,
            secondary = deckB,
            onSwapActiveDeck = { newPrimary ->
                val oldPrimary = activePlayer
                activePlayer = newPrimary
                if (oldPrimary != null && oldPrimary !== newPrimary) {
                    secondaryPlayer = oldPrimary
                }
                val nextWrapper = wrapDeckForSession(newPrimary, controller)
                activeSessionWrapper = nextWrapper
                runCatching { session.setPlayer(nextWrapper) }
                runCatching {
                    onUpdateNotification(session, /* startInForegroundRequired = */ controller.shouldStayInForeground())
                }
            },
        )

        // Hydrate ALL user settings directly in Service so headless cold starts (Widget / Bluetooth / Android Auto)
        // immediately honor EQ, crossfade, audio cache quota, proxy, offline mode, and audio focus preferences!
        serviceScope.launch {
            preferences.settings.collect { s ->
                lockscreenEnabledFlag = s.lockscreenEnabled
                globalLyricOffsetMs = s.lyricOffsetMs
                app.container.proxyController.update(s.proxyMode, s.proxyCustomUrl)
                downloadManager.setWifiOnlyPolicy(
                    wifiOnly = s.downloadWifiOnly,
                    isOnline = app.container.networkMonitor.isOnline,
                    isMetered = app.container.networkMonitor.isMetered,
                )
                controller.updateSettings(s)
                app.container.discordRpc.updateSettings(s)
            }
        }

        // iPhone-style fluid Dynamic Island overlay (live customizable, smart auto-hide in-app & on pause!)
        val island = DynamicIslandLyricsOverlay(
            context = this,
            onTogglePlayPause = controller::togglePlayPause,
            onSkipPrev = controller::skipPrevious,
            onSkipNext = controller::skipNext,
            onToggleLike = controller::toggleLikeCurrent,
            onSeekTo = controller::seekTo,
            onPositionChanged = { xDp, yDp ->
                serviceScope.launch { preferences.setDynamicIslandOffset(xDp, yDp) }
            },
            onDisableOverlay = {
                serviceScope.launch { preferences.setDynamicIslandLyricsEnabled(false) }
            },
        )
        dynamicIslandOverlay = island
        serviceScope.launch {
            preferences.settings
                .map {
                    DynamicIslandConfig(
                        style = it.dynamicIslandStyle,
                        surface = it.dynamicIslandSurface,
                        size = it.dynamicIslandSize,
                        cameraMode = it.dynamicIslandCameraMode,
                        cutoutGapDp = it.dynamicIslandCutoutGapDp,
                        compactHeightDp = it.dynamicIslandCompactHeightDp,
                        showWaveform = it.dynamicIslandShowWaveform,
                        offsetXdp = it.dynamicIslandOffsetX,
                        offsetYdp = it.dynamicIslandOffsetY,
                    )
                }
                .distinctUntilChanged()
                .collect { cfg -> island.updateConfig(cfg) }
        }
        serviceScope.launch {
            var tickerJob: kotlinx.coroutines.Job? = null
            preferences.settings
                .map { Triple(it.dynamicIslandLyricsEnabled, it.dynamicIslandHideInApp, it.dynamicIslandHideWhenPaused) }
                .distinctUntilChanged()
                .collect { (enabled, hideInApp, hideWhenPaused) ->
                    tickerJob?.cancel()
                    if (!enabled) {
                        island.hide()
                    } else {
                        tickerJob = launch {
                            var pausedSinceMs = 0L
                            while (isActive) {
                                val st = controller.state.value
                                val curTrack = st.currentTrack
                                val blockedByForeground = (hideInApp && AppForegroundTracker.isAppInForeground) ||
                                    AppForegroundTracker.isLockscreenVisible
                                val nowMs = android.os.SystemClock.elapsedRealtime()
                                if (st.isPlaying) {
                                    pausedSinceMs = 0L
                                } else if (pausedSinceMs == 0L) {
                                    pausedSinceMs = nowMs
                                }
                                val pausedTooLong = hideWhenPaused && !st.isPlaying && (nowMs - pausedSinceMs) >= 3_500L

                                if (curTrack == null || !island.canDraw() || blockedByForeground || pausedTooLong) {
                                    island.hide()
                                    delay(700L)
                                    continue
                                }
                                island.show()
                                val lyricData = st.activeLyrics
                                val effOffset = st.songLyricOffsetMs ?: globalLyricOffsetMs
                                val posMs = (controller.positionMs.value + 140L + effOffset -
                                    if (st.videoMode) st.videoOffsetMs else 0L).coerceAtLeast(0L)
                                // Guard against LyricSync.None (plain lyrics have startMs=0L on every line -> never freeze on final line!)
                                val activeLine = if (lyricData != null &&
                                    lyricData.sync != com.dmusic.app.core.model.LyricSync.None &&
                                    lyricData.lines.isNotEmpty()
                                ) {
                                    lyricData.lines.lastOrNull { !it.isInstrumental && it.startMs <= posMs }
                                } else null
                                island.updateContent(
                                    title = curTrack.title,
                                    artist = curTrack.artistLine,
                                    lyricLine = activeLine?.text,
                                    subLine = activeLine?.translation ?: activeLine?.romanization,
                                    artUrl = curTrack.bestThumbUrl(240),
                                    isPlaying = st.isPlaying,
                                    isLiked = curTrack.id in st.likedIds,
                                    positionMs = controller.positionMs.value,
                                    durationMs = st.durationMs,
                                )
                                delay(if (st.isPlaying) 250L else 600L)
                            }
                        }
                    }
                }
        }

        val screenRecv = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_SCREEN_OFF) return
                if (!lockscreenEnabledFlag) return
                val st = controller.state.value
                if (st.currentTrack == null || !st.isPlaying) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(this@MusicPlaybackService)) {
                    return
                }
                runCatching {
                    startActivity(com.dmusic.app.LockScreenActivity.createIntent(this@MusicPlaybackService, preview = false))
                }.onFailure { err ->
                    runCatching { Log.w("DMusicLock", "Could not launch lockscreen: ${err.message}") }
                }
            }
        }
        screenOffReceiver = screenRecv
        val lockFilter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenRecv, lockFilter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenRecv, lockFilter)
        }

        // Observe ONLY notification button inputs (distinctUntilChanged!) to avoid spamming SystemUI Binder IPC!
        serviceScope.launch {
            combine(controller.state, preferences.settings) { pb, prefs ->
                listOf(
                    pb.currentTrack?.id?.let { it in pb.likedIds } == true,
                    pb.shuffle,
                    pb.repeatMode,
                    prefs.notifActionLeft,
                    prefs.notifActionRight,
                ) to (pb to prefs)
            }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .map { it.second }
                .collect { (pb, prefs) ->
                    val buttons = buildCustomButtons(pb, prefs)
                    runCatching { session.setMediaButtonPreferences(buttons) }
                    runCatching { session.setCustomLayout(buttons) }
                }
        }

        // Keep Foreground Service actively promoted while playing, transitioning, or recovering from a signal drop
        serviceScope.launch {
            controller.state
                .map { Triple(it.isPlaying, it.isBuffering, it.isWaitingForNetwork) }
                .distinctUntilChanged()
                .collect {
                    if (controller.shouldStayInForeground()) {
                        runCatching { onUpdateNotification(session, /* startInForegroundRequired = */ true) }
                    }
                }
        }

        // Observe styled notification metadata (album art style + subtitle mode) and refresh Android/One UI notification live!
        serviceScope.launch {
            controller.notificationMetadata.collect { meta ->
                latestStyledMeta = meta
                if (meta != null) {
                    val expectedTrackId = controller.state.value.currentTrack?.id
                    val liveExo = activePlayer
                    runCatching {
                        val curItem = liveExo?.currentMediaItem
                        if (liveExo != null &&
                            curItem != null &&
                            liveExo.mediaItemCount > 0 &&
                            !controller.state.value.videoMode &&
                            (expectedTrackId == null || curItem.mediaId == expectedTrackId)
                        ) {
                            val idx = liveExo.currentMediaItemIndex.coerceIn(0, liveExo.mediaItemCount - 1)
                            liveExo.replaceMediaItem(idx, curItem.buildUpon().setMediaMetadata(meta).build())
                        }
                    }.onFailure {
                        runCatching { Log.w("DMusicNotif", "replaceMediaItem skipped: ${it.message}") }
                    }

                    val wrapper = activeSessionWrapper
                    if (wrapper != null) {
                        val events = Player.Events(
                            FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build()
                        )
                        sessionListeners.forEach { listener ->
                            runCatching {
                                listener.onMediaMetadataChanged(meta)
                                listener.onEvents(wrapper, events)
                            }
                        }
                    }
                    runCatching {
                        onUpdateNotification(session, /* startInForegroundRequired = */ controller.shouldStayInForeground())
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildCustomButtons(pb: PlaybackUiState, prefs: UserSettings): List<CommandButton> {
        val list = mutableListOf<CommandButton>()
        val isLiked = pb.currentTrack?.id?.let { it in pb.likedIds } == true

        fun makeButton(choice: NotificationActionChoice, slot: Int): CommandButton? {
            val iconRes: Int
            val displayName: String
            val cmd: String
            when (choice) {
                NotificationActionChoice.None -> return null
                NotificationActionChoice.Like -> {
                    displayName = if (isLiked) "Batal Favorit" else "Favorit"
                    iconRes = if (isLiked) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart_outline
                    cmd = CMD_LIKE
                }
                NotificationActionChoice.Shuffle -> {
                    displayName = if (pb.shuffle) "Acak Aktif" else "Acak"
                    iconRes = R.drawable.ic_notif_shuffle
                    cmd = CMD_SHUFFLE
                }
                NotificationActionChoice.Repeat -> {
                    displayName = when (pb.repeatMode) {
                        RepeatMode.One -> "Ulangi 1"
                        RepeatMode.All -> "Ulangi Semua"
                        RepeatMode.Off -> "Ulangi"
                    }
                    iconRes = if (pb.repeatMode == RepeatMode.One) R.drawable.ic_notif_repeat_one else R.drawable.ic_notif_repeat
                    cmd = CMD_REPEAT
                }
                NotificationActionChoice.Rewind10 -> {
                    displayName = "Mundur 10d"
                    iconRes = R.drawable.ic_notif_rewind_10
                    cmd = CMD_REWIND_10
                }
                NotificationActionChoice.Forward10 -> {
                    displayName = "Maju 10d"
                    iconRes = R.drawable.ic_notif_forward_10
                    cmd = CMD_FORWARD_10
                }
                NotificationActionChoice.Stop -> {
                    displayName = "Tutup"
                    iconRes = R.drawable.ic_notif_close
                    cmd = CMD_STOP_CLOSE
                }
            }
            return CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                .setCustomIconResId(iconRes)
                .setDisplayName(displayName)
                .setSessionCommand(SessionCommand(cmd, Bundle.EMPTY))
                .setSlots(slot)
                .build()
        }

        makeButton(prefs.notifActionLeft, CommandButton.SLOT_BACK_SECONDARY)?.let { list.add(it) }
        if (prefs.notifActionRight != prefs.notifActionLeft) {
            makeButton(prefs.notifActionRight, CommandButton.SLOT_FORWARD_SECONDARY)?.let { list.add(it) }
        }
        return list
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaLibrarySession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val keepFg = startInForegroundRequired ||
            ((application as? MusicApplication)?.container?.playerController?.shouldStayInForeground() == true)
        super.onUpdateNotification(session, keepFg)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as? MusicApplication
        val pc = app?.container?.playerController
        pc?.flushHistoryNow()
        val shouldStop = pc?.shouldStopOnTaskRemoved() ?: false
        val keepAlive = pc?.shouldStayInForeground() == true
        val p = activePlayer
        if (shouldStop || (!keepAlive && (p == null || !p.playWhenReady || p.mediaItemCount == 0))) {
            p?.run {
                pause()
                stop()
                clearMediaItems()
            }
            secondaryPlayer?.run {
                pause()
                stop()
                clearMediaItems()
            }
            @Suppress("DEPRECATION")
            stopForeground(true)
            stopSelf()
        }
    }

    override fun onDestroy() {
        screenOffReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenOffReceiver = null
        dynamicIslandOverlay?.destroy()
        dynamicIslandOverlay = null
        serviceScope.cancel()
        (application as? MusicApplication)?.container?.playerController?.detachPlayer()
        mediaLibrarySession?.release()
        activePlayer?.release()
        secondaryPlayer?.release()
        mediaLibrarySession = null
        activePlayer = null
        secondaryPlayer = null
        activeSessionWrapper = null
        super.onDestroy()
    }

    companion object {
        private const val CMD_LIKE = "com.danzy.music.ACTION_LIKE"
        private const val CMD_SHUFFLE = "com.danzy.music.ACTION_SHUFFLE"
        private const val CMD_REPEAT = "com.danzy.music.ACTION_REPEAT"
        private const val CMD_REWIND_10 = "com.danzy.music.ACTION_REWIND_10"
        private const val CMD_FORWARD_10 = "com.danzy.music.ACTION_FORWARD_10"
        private const val CMD_STOP_CLOSE = "com.danzy.music.ACTION_STOP_CLOSE"

        @OptIn(UnstableApi::class)
        internal fun createLoadErrorHandlingPolicy(): LoadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy(3) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val err = loadErrorInfo.exception
                if (err is StreamExpiredHttpException) return C.TIME_UNSET
                if (err is HttpDataSource.InvalidResponseCodeException &&
                    (err.responseCode == 403 || err.responseCode == 410 || err.responseCode == 404)
                ) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo).coerceAtMost(3_000L)
            }
        }
    }
}

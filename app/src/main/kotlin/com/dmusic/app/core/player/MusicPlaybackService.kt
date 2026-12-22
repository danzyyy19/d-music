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
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.dmusic.app.MusicApplication
import com.dmusic.app.MainActivity
import com.dmusic.app.R
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.vault.NotificationActionChoice
import com.dmusic.app.core.vault.UserSettings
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Foreground background-playback service powered by Jetpack Media3 (`MediaSessionService` + `ExoPlayer`),
 * with:
 * - Custom 10-band Peaking Biquad Equalizer (`TenBandEqAudioProcessor`)
 * - Customizable Android Media Notification buttons (Like, Shuffle, Repeat, -10s, +10s, Stop)
 * - Live customized Notification Album Art styles & subtitle modes without interrupting playback!
 */
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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
    override fun onCreate() {
        super.onCreate()
        val app = application as MusicApplication
        val eqProcessor = app.container.eqProcessor
        val controller = app.container.playerController
        val preferences = app.container.preferences

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(eqProcessor))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val dataSourceFactory = ChunkedStreamDataSource.Factory(
            httpClient = app.container.httpClient,
            userAgent = StreamResolverClient.VISIONOS_UA,
        )

        // Full-song resilient buffer: starts in just 350ms, then caches up to 5 minutes ahead (~4 MB Opus)
        // so driving through tunnels or brief cellular dead zones NEVER interrupts the active song!
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 60_000,
                /* maxBufferMs = */ 300_000,
                /* bufferForPlaybackMs = */ 350,
                /* bufferForPlaybackAfterRebufferMs = */ 1_200,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // Fast fail-over policy for expired/IP-bound YouTube 403/410 URLs (0ms wasted -> immediate fresh URL re-resolve)
        // while keeping bounded retries on transient socket blips!
        val loadErrorPolicy = createLoadErrorHandlingPolicy()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(loadErrorPolicy)

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // Wrap ExoPlayer so Android System Media Notification ALWAYS shows Previous + Play/Pause + Next
        // AND reflects live styled notification metadata without restarting playback!
        val sessionPlayer = object : ForwardingPlayer(exo) {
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

            override fun seekToNext() = controller.skipNext()
            override fun seekToNextMediaItem() = controller.skipNext()
            override fun seekToPrevious() = controller.skipPrevious()
            override fun seekToPreviousMediaItem() = controller.skipPrevious()
        }

        val callback = object : MediaSession.Callback {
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
                        exo.pause()
                        exo.stop()
                        exo.clearMediaItems()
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
                val cur = exo.currentMediaItem
                val items = if (cur != null) listOf(cur) else emptyList()
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(items, 0, exo.currentPosition.coerceAtLeast(0L))
                )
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

        player = exo
        val session = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .build()
        mediaSession = session
        controller.attachPlayer(exo)

        // Track Lockscreen Player preference and global lyric offset
        serviceScope.launch {
            preferences.settings
                .map { it.lockscreenEnabled to it.lyricOffsetMs }
                .distinctUntilChanged()
                .collect { (enabled, offsetMs) ->
                    lockscreenEnabledFlag = enabled
                    globalLyricOffsetMs = offsetMs
                }
        }

        // Dynamic Island floating synced lyrics pill (runs lightweight 300ms ticker ONLY while enabled & playing!)
        val island = DynamicIslandLyricsOverlay(
            context = this,
            onTogglePlayPause = controller::togglePlayPause,
            onSkipPrev = controller::skipPrevious,
            onSkipNext = controller::skipNext,
            onDisableOverlay = {
                serviceScope.launch { preferences.setDynamicIslandLyricsEnabled(false) }
            },
        )
        dynamicIslandOverlay = island
        serviceScope.launch {
            var tickerJob: kotlinx.coroutines.Job? = null
            preferences.settings
                .map { it.dynamicIslandLyricsEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    tickerJob?.cancel()
                    if (!enabled) {
                        island.hide()
                    } else {
                        tickerJob = launch {
                            while (isActive) {
                                val st = controller.state.value
                                val curTrack = st.currentTrack
                                if (curTrack == null || !island.canDraw()) {
                                    island.hide()
                                    delay(1200L)
                                    continue
                                }
                                island.show()
                                val lyricData = st.activeLyrics
                                val effOffset = st.songLyricOffsetMs ?: globalLyricOffsetMs
                                val posMs = (controller.positionMs.value + 140L + effOffset -
                                    if (st.videoMode) st.videoOffsetMs else 0L).coerceAtLeast(0L)
                                val lines = lyricData?.lines.orEmpty()
                                val activeLine = if (lines.isNotEmpty()) {
                                    lines.lastOrNull { !it.isInstrumental && it.startMs <= posMs }
                                } else null
                                island.updateContent(
                                    title = curTrack.title,
                                    artist = curTrack.artistLine,
                                    lyricLine = activeLine?.text,
                                    subLine = activeLine?.translation ?: activeLine?.romanization,
                                    artUrl = curTrack.bestThumbUrl(160),
                                    isPlaying = st.isPlaying,
                                )
                                delay(if (st.isPlaying) 300L else 900L)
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
                    // 1. Update ExoPlayer's live MediaItem metadata in-place (seamless, zero audio interruption)
                    //    GUARDED by matching mediaId so async artwork renders NEVER corrupt a gaplessly advanced next track!
                    runCatching {
                        val curItem = exo.currentMediaItem
                        if (curItem != null &&
                            exo.mediaItemCount > 0 &&
                            !controller.state.value.videoMode &&
                            (expectedTrackId == null || curItem.mediaId == expectedTrackId)
                        ) {
                            val idx = exo.currentMediaItemIndex.coerceIn(0, exo.mediaItemCount - 1)
                            exo.replaceMediaItem(idx, curItem.buildUpon().setMediaMetadata(meta).build())
                        }
                    }.onFailure {
                        runCatching { Log.w("DMusicNotif", "replaceMediaItem skipped: ${it.message}") }
                    }

                    // 2. Also fire BOTH onMediaMetadataChanged AND onEvents(EVENT_MEDIA_METADATA_CHANGED)
                    //    (Media3 1.5/1.6 MediaSessionImpl listens to onEvents!) + request notification refresh.
                    val events = Player.Events(
                        FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build()
                    )
                    sessionListeners.forEach { listener ->
                        runCatching {
                            listener.onMediaMetadataChanged(meta)
                            listener.onEvents(sessionPlayer, events)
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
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
        val p = player
        if (shouldStop || (!keepAlive && (p == null || !p.playWhenReady || p.mediaItemCount == 0))) {
            p?.run {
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
        mediaSession?.release()
        player?.release()
        mediaSession = null
        player = null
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

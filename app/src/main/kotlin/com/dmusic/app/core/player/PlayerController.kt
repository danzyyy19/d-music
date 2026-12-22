package com.dmusic.app.core.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.database.TasteProfile
import com.dmusic.app.core.downloads.OfflineDownloadManager
import com.dmusic.app.core.integrations.DiscordPresenceSnapshot
import com.dmusic.app.core.integrations.DiscordRpcClient
import com.dmusic.app.core.integrations.Scrobbler
import com.dmusic.app.core.lyrics.LyricsRepository
import com.dmusic.app.core.model.AudioCodec
import com.dmusic.app.core.model.LyricsBundle
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.model.ResolvedStream
import com.dmusic.app.core.model.StreamOrigin
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.PlayerRefusedException
import com.dmusic.app.core.network.SponsorSegment
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.network.TrackHeatmap
import com.dmusic.app.core.vault.NotificationArtStyle
import com.dmusic.app.core.vault.NotificationSubtitleMode
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.widget.MusicWidgetUpdater
import com.dmusic.app.widget.WidgetSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.pow

enum class RepeatMode { Off, All, One }

enum class ShuffleMode { Off, Shuffle, SmartShuffle }

@Serializable
private data class ResumeSessionSnapshot(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val savedAtMs: Long = 0L,
)

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleMode: ShuffleMode = ShuffleMode.Off,
    val smartRecommendedIds: Set<String> = emptySet(),
    val repeatMode: RepeatMode = RepeatMode.Off,
    val playbackSpeed: Float = 1.0f,
    val pitchSemitones: Int = 0,
    val linkPitchToSpeed: Boolean = false,
    val singEnabled: Boolean = false,
    val singVocalLevel: Float = 0.25f,
    val streamInfo: ResolvedStream? = null,
    val error: String? = null,
    val lyricsBundle: LyricsBundle = LyricsBundle(),
    val selectedLyricIndex: Int = 0,
    val songLyricOffsetMs: Int? = null,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val heatmap: TrackHeatmap? = null,
    val likedIds: Set<String> = emptySet(),
    val isRadioQueue: Boolean = false,
    val radioLoading: Boolean = false,
    // Video playback & live quality selector
    val videoMode: Boolean = false,
    val videoLoading: Boolean = false,
    val videoAspectRatio: Float = 16f / 9f,
    val videoOffsetMs: Long = 0L,
    val videoQualities: List<StreamResolverClient.VideoQualityOption> = emptyList(),
    val selectedVideoQuality: StreamResolverClient.VideoQualityOption? = null,
    // A-B loop & Sleep timer
    val loopAMs: Long? = null,
    val loopBMs: Long? = null,
    val sleepTimerEndMs: Long? = null,
    val sleepEndOfTrack: Boolean = false,
    val sleepRemainingSec: Int? = null,
) {
    val shuffle: Boolean
        get() = shuffleMode != ShuffleMode.Off

    val activeLyrics: LyricsData?
        get() = lyricsBundle.sources.getOrNull(selectedLyricIndex) ?: lyricsBundle.sources.firstOrNull()
}

class PlayerController(
    private val context: Context,
    private val http: OkHttpClient,
    private val ytm: MusicRepository,
    private val lyricsRepo: LyricsRepository,
    private val db: MusicDatabase,
    private val downloadManager: OfflineDownloadManager,
    private val scrobbler: Scrobbler,
    private val discordRpc: DiscordRpcClient,
    private val eqProcessor: TenBandEqAudioProcessor,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exoPlayer: ExoPlayer? = null
    private val _exoPlayerFlow = MutableStateFlow<ExoPlayer?>(null)
    val exoPlayerFlow: StateFlow<ExoPlayer?> = _exoPlayerFlow.asStateFlow()
    private var controller: MediaController? = null
    private var serviceConnectJob: Job? = null
    private var playJob: Job? = null
    private var videoJob: Job? = null
    private var lyricsJob: Job? = null
    private var lyricsExtrasJob: Job? = null
    private var heatmapJob: Job? = null
    private var tickerJob: Job? = null
    private var smartShuffleJob: Job? = null

    // Generation guard & loading lock: guarantees previous-track callbacks NEVER leak into next-track state!
    @Volatile
    private var playbackGeneration: Long = 0L
    @Volatile
    private var isLoadingNewTrack: Boolean = false

    private val resumeFile = File(context.filesDir, "resume_session.json")
    private val resumeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var lastResumeSaveMs: Long = 0L
    private var lastJamTickMs: Long = 0L
    private var jamStateSender: ((List<Track>, Int, String, Long, Boolean) -> Unit)? = null
    private var jamTickSender: ((String, Long, Boolean) -> Unit)? = null
    private var jamGuestCommandSender: ((kind: String, posMs: Long?, index: Int?) -> Boolean)? = null
    @Volatile private var isApplyingJamSync: Boolean = false
    @Volatile private var pendingJamVideoId: String? = null
    @Volatile private var pendingJamSeekMs: Long? = null
    @Volatile private var pendingJamPlaying: Boolean? = null
    @Volatile private var pendingJamAtWallMs: Long = 0L

    fun attachJamHostBridge(
        onStateChange: (List<Track>, Int, String, Long, Boolean) -> Unit,
        onTick: (String, Long, Boolean) -> Unit,
        onGuestCommand: (kind: String, posMs: Long?, index: Int?) -> Boolean = { _, _, _ -> false },
    ) {
        jamStateSender = onStateChange
        jamTickSender = onTick
        jamGuestCommandSender = onGuestCommand
    }

    fun forceBroadcastJamState() {
        val st = _state.value
        val cur = st.currentTrack ?: return
        val pos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        jamStateSender?.invoke(st.queue, st.currentIndex, cur.id, pos, st.isPlaying)
    }

    /**
     * Authoritative Guest sync handler for Listen Together (Jam):
     * - Syncs real song title, artists, cover art, and full queue from Host
     * - Compensates for stream-load latency so Guest lands on the exact same millisecond on STATE_READY
     * - Matches Host play/pause state directly without toggle races or feedback loops
     */
    fun syncFromJam(sync: com.dmusic.app.core.jam.JamRemoteSync) {
        scope.launch {
            isApplyingJamSync = true
            try {
                val st = _state.value
                val cur = st.currentTrack
                val nowWall = System.currentTimeMillis()
                pendingJamVideoId = sync.videoId
                pendingJamSeekMs = sync.positionMs
                pendingJamPlaying = sync.playing
                pendingJamAtWallMs = nowWall

                // Merge Host's full queue metadata if provided
                val incomingQueue = sync.queue?.takeIf { it.isNotEmpty() }
                if (incomingQueue != null && cur?.id == sync.videoId) {
                    val newIdx = incomingQueue.indexOfFirst { it.id == sync.videoId }
                        .takeIf { it >= 0 } ?: (sync.index ?: st.currentIndex).coerceIn(0, incomingQueue.lastIndex)
                    _state.update { it.copy(queue = incomingQueue, currentIndex = newIdx, currentTrack = incomingQueue[newIdx]) }
                }

                if (cur?.id == sync.videoId) {
                    if (awaitingFirstResumePlay && st.currentIndex in _state.value.queue.indices) {
                        awaitingFirstResumePlay = false
                        playTrackAt(_state.value.currentIndex, startAtMs = sync.positionMs, autoPlay = sync.playing)
                        return@launch
                    }
                    if (isLoadingNewTrack) {
                        // Pending fields above will apply the instant ExoPlayer enters STATE_READY!
                        return@launch
                    }
                    val p = exoPlayer
                    if (p != null && p.mediaItemCount > 0) {
                        val curPos = p.currentPosition.coerceAtLeast(0L)
                        if (kotlin.math.abs(curPos - sync.positionMs) > 900L) {
                            val dur = p.duration.takeIf { it > 0L } ?: _state.value.durationMs.coerceAtLeast(sync.positionMs)
                            val clamped = sync.positionMs.coerceIn(0L, dur.coerceAtLeast(sync.positionMs))
                            p.seekTo(clamped)
                            _positionMs.value = clamped
                        }
                        if (p.playWhenReady != sync.playing) {
                            p.playWhenReady = sync.playing
                        }
                        pendingJamVideoId = null
                        pendingJamSeekMs = null
                        pendingJamPlaying = null
                    } else if (_state.value.currentIndex in _state.value.queue.indices) {
                        playTrackAt(_state.value.currentIndex, startAtMs = sync.positionMs, autoPlay = sync.playing)
                    }
                } else {
                    // Host switched tracks -> resolve real track metadata & start at exact synced playhead!
                    val targetQueue = incomingQueue ?: st.queue
                    val inIdx = targetQueue.indexOfFirst { it.id == sync.videoId }
                    if (inIdx >= 0) {
                        _state.update { it.copy(queue = targetQueue, currentIndex = inIdx) }
                        playTrackAt(inIdx, startAtMs = sync.positionMs, autoPlay = sync.playing)
                    } else {
                        // Fetch real metadata quickly in IO (fallback to valid YouTube thumb immediately)
                        val placeholder = Track(
                            id = sync.videoId,
                            title = "Menyinkronkan lagu...",
                            thumbs = listOf(com.dmusic.app.core.model.Thumb("https://i.ytimg.com/vi/${sync.videoId}/hqdefault.jpg", 480, 360)),
                        )
                        val resolved = withContext(Dispatchers.IO) {
                            runCatching { ytm.radio(sync.videoId, limit = 1).firstOrNull { it.id == sync.videoId } }.getOrNull()
                        } ?: placeholder
                        val newQ = listOf(resolved)
                        _state.update { it.copy(queue = newQ, currentIndex = 0) }
                        playTrackAt(0, startAtMs = sync.positionMs, autoPlay = sync.playing)
                    }
                }
            } finally {
                isApplyingJamSync = false
            }
        }
    }

    /** Executes an authorized Guest request on the Host and immediately broadcasts the new state. */
    fun handleJamGuestRequest(req: com.dmusic.app.core.jam.JamGuestRequest) {
        when (req.kind) {
            "toggle" -> togglePlayPause()
            "skip" -> skipNext()
            "prev" -> skipPrevious()
            "seek" -> req.posMs?.let { seekTo(it) }
            "jump" -> req.index?.let { idx -> if (idx in _state.value.queue.indices) playQueueIndex(idx) }
            "add" -> req.track?.let { addToQueue(it) }
            "next" -> req.track?.let { playNext(it) }
        }
        forceBroadcastJamState()
    }

    /** Real-time 0ms EQ preview while user drags sliders (before DataStore commits on release). */
    fun previewEq(enabled: Boolean, bandsDb: List<Float>) {
        eqProcessor.update(
            isEnabled = enabled,
            bandsDb = bandsDb,
            isHifiEnhancer = currentSettings.hifiEnhancer,
            isVocalRemover = _state.value.singEnabled,
            vocalKeepLevel = _state.value.singVocalLevel,
        )
    }

    private fun preloadTrackArtwork(track: Track?) {
        val url = track?.bestThumbUrl(544) ?: return
        runCatching {
            val req = ImageRequest.Builder(context)
                .data(url)
                .memoryCacheKey(url)
                .diskCacheKey(url)
                .build()
            SingletonImageLoader.get(context).enqueue(req)
        }
    }

    private fun pushDiscordAndJamState() {
        val st = _state.value
        val cur = st.currentTrack
        val pos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: st.durationMs
        if (cur != null) {
            discordRpc.updatePresence(
                DiscordPresenceSnapshot(
                    track = cur,
                    isPlaying = st.isPlaying,
                    positionMs = pos,
                    durationMs = dur,
                )
            )
            if (!isApplyingJamSync) {
                jamStateSender?.invoke(st.queue, st.currentIndex, cur.id, pos, st.isPlaying)
            }
        } else {
            discordRpc.updatePresence(null)
        }
        pushWidgetSnapshot()
    }

    private fun pushWidgetSnapshot(immediate: Boolean = false) {
        val st = _state.value
        val cur = st.currentTrack
        val pos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: st.durationMs
        val progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
        val snap = if (cur != null) {
            WidgetSnapshot(
                trackId = cur.id,
                title = cur.title,
                artist = cur.artistLine.ifBlank { "D'Music" },
                album = cur.album?.name.orEmpty(),
                thumbUrl = cur.bestThumbUrl(544),
                isPlaying = st.isPlaying,
                isLiked = cur.id in st.likedIds,
                progressFrac = progress,
            )
        } else {
            WidgetSnapshot()
        }
        MusicWidgetUpdater.requestUpdate(context, snapshot = snap, immediate = immediate)
    }

    @Volatile
    private var currentSettings: UserSettings = UserSettings()
    private var baseGain: Float = 1.0f

    // Listening history & scrobble tracking for active track
    private var trackStartedWallMs: Long = 0L
    private var trackHeardMs: Long = 0L
    private var lastTickWallMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var lastTickPlayerPosMs: Long = 0L
    private var isPlayerCurrentlyPlaying: Boolean = false
    private var currentHistoryRowId: Long? = null
    private var lastHistoryCheckpointMs: Long = 0L
    private var scrobbledCurrent: Boolean = false
    private var crossfadeTriggered: Boolean = false
    private var nextPrefetchRefreshed: Boolean = false
    private var trackRetryCount: Int = 0
    private var consecutiveAutoSkipFailures: Int = 0
    @Volatile
    private var pendingResumeStartMs: Long = 0L
    @Volatile
    private var awaitingFirstResumePlay: Boolean = false

    // WakeLock + WifiLock held ONLY across track transitions so locked-screen (Doze) auto-next NEVER stalls!
    private val transitionLockGuard = Any()
    private val transitionWakeLock: PowerManager.WakeLock? by lazy {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DMusic:TrackTransition")?.apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }
    @Suppress("DEPRECATION")
    private val transitionWifiLock: WifiManager.WifiLock? by lazy {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wm?.createWifiLock(mode, "DMusic:TrackTransitionWifi")?.apply {
                setReferenceCounted(false)
            }
        }.getOrNull()
    }

    private fun acquireTransitionLocks() {
        synchronized(transitionLockGuard) {
            runCatching {
                transitionWakeLock?.acquire(35_000L)
            }
            runCatching {
                if (transitionWifiLock?.isHeld == false) {
                    transitionWifiLock?.acquire()
                }
            }
        }
    }

    private fun releaseTransitionLocks() {
        synchronized(transitionLockGuard) {
            runCatching {
                if (transitionWakeLock?.isHeld == true) transitionWakeLock?.release()
            }
            runCatching {
                if (transitionWifiLock?.isHeld == true) transitionWifiLock?.release()
            }
        }
    }

    private fun accumulateHeardTime(player: ExoPlayer?, overrideEndPosMs: Long? = null) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val curPos = overrideEndPosMs ?: player?.currentPosition?.takeIf { it >= 0L } ?: lastTickPlayerPosMs
        if (isPlayerCurrentlyPlaying && lastTickElapsedMs > 0L) {
            val wallDt = (nowElapsed - lastTickElapsedMs).coerceAtLeast(0L)
            val posDt = curPos - lastTickPlayerPosMs
            val delta = when {
                posDt in 0L..(wallDt + 3_000L) -> posDt
                wallDt in 1L..20_000L -> wallDt
                else -> 0L
            }
            if (delta > 0L) {
                trackHeardMs += delta
            }
        }
        lastTickElapsedMs = nowElapsed
        lastTickWallMs = System.currentTimeMillis()
        lastTickPlayerPosMs = curPos.coerceAtLeast(0L)
    }

    // Multi-quality video playback state
    private var videoQualitiesCache: List<StreamResolverClient.VideoQualityOption> = emptyList()
    private var videoCandidateIndex: Int = 0
    private var videoResumePosMs: Long = 0L
    private var videoOffsetMs: Long = 0L
    private var videoWasPlaying: Boolean = true
    private var videoPreferredHeightOverride: Int? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _notificationMetadata = MutableStateFlow<MediaMetadata?>(null)
    val notificationMetadata: StateFlow<MediaMetadata?> = _notificationMetadata.asStateFlow()
    private var notifMetaJob: Job? = null
    private val notifMetaRevision = java.util.concurrent.atomic.AtomicLong(0L)

    private val _events = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 12)
    val events: SharedFlow<Pair<String, Boolean>> = _events.asSharedFlow()
    private var smartRadioJob: Job? = null
    private var prefetchJob: Job? = null
    private var pendingSkipJob: Job? = null
    private var unshuffledQueue: List<Track>? = null
    private val prefetchedStreams = ConcurrentHashMap<String, Pair<ResolvedStream, Long>>()

    fun getExoPlayer(): ExoPlayer? = exoPlayer

    private val listener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (isLoadingNewTrack) return
            if (isPlayerCurrentlyPlaying) {
                accumulateHeardTime(exoPlayer, overrideEndPosMs = oldPosition.positionMs.coerceAtLeast(0L))
            }
            lastTickPlayerPosMs = newPosition.positionMs.coerceAtLeast(0L)
            lastTickElapsedMs = SystemClock.elapsedRealtime()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isLoadingNewTrack) return
            if (!isPlaying && isPlayerCurrentlyPlaying) {
                accumulateHeardTime(exoPlayer)
            }
            isPlayerCurrentlyPlaying = isPlaying
            lastTickWallMs = System.currentTimeMillis()
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            lastTickPlayerPosMs = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: lastTickPlayerPosMs
            _state.update { st ->
                st.copy(
                    isPlaying = isPlaying,
                    isBuffering = if (isPlaying) false else st.isBuffering,
                    error = if (isPlaying) null else st.error,
                )
            }
            if (!isPlaying) {
                if (trackHeardMs >= 10_000L) checkpointHistory("paused")
                saveResumeSnapshot()
            }
            pushDiscordAndJamState()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (isLoadingNewTrack) return
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio in 0.4f..2.6f) {
                    _state.update { it.copy(videoAspectRatio = ratio) }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isLoadingNewTrack) return
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = exoPlayer?.duration?.takeIf { it > 0 } ?: _state.value.durationMs
            _state.update { st ->
                st.copy(
                    isBuffering = buffering,
                    durationMs = dur,
                    error = if (playbackState == Player.STATE_READY) null else st.error,
                )
            }
            if (playbackState == Player.STATE_READY) {
                trackRetryCount = 0
                consecutiveAutoSkipFailures = 0
                releaseTransitionLocks()
                // Apply drift-compensated pending Jam sync right when Guest's stream becomes ready!
                val pVid = pendingJamVideoId
                val pSeek = pendingJamSeekMs
                val pPlay = pendingJamPlaying
                if (pVid != null && pVid == _state.value.currentTrack?.id && pSeek != null && pPlay != null) {
                    val elapsed = if (pPlay) (System.currentTimeMillis() - pendingJamAtWallMs).coerceIn(0L, 15_000L) else 0L
                    val targetPos = (pSeek + elapsed).coerceIn(0L, dur.takeIf { it > 0L } ?: (pSeek + elapsed))
                    pendingJamVideoId = null
                    pendingJamSeekMs = null
                    pendingJamPlaying = null
                    isApplyingJamSync = true
                    try {
                        exoPlayer?.let { ep ->
                            if (kotlin.math.abs(ep.currentPosition - targetPos) > 650L) {
                                ep.seekTo(targetPos)
                                _positionMs.value = targetPos
                            }
                            if (ep.playWhenReady != pPlay) {
                                ep.playWhenReady = pPlay
                            }
                        }
                    } finally {
                        isApplyingJamSync = false
                    }
                }
                pushDiscordAndJamState()
            }
            if (playbackState == Player.STATE_ENDED) {
                onTrackEnded()
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPlayerError(error: PlaybackException) {
            if (isLoadingNewTrack) return
            val errGen = playbackGeneration
            val st = _state.value
            val cur = st.currentTrack
            runCatching { Log.w(TAG, "onPlayerError track=${cur?.id} gen=$errGen: ${error.errorCodeName} ${error.message}") }

            // Video candidate failover without dropping back to audio unless all options fail
            if (st.videoMode && cur != null) {
                val nextIdx = videoCandidateIndex + 1
                if (nextIdx < videoQualitiesCache.size) {
                    videoCandidateIndex = nextIdx
                    val nextOpt = videoQualitiesCache[nextIdx]
                    val livePos = exoPlayer?.currentPosition?.takeIf { it > 0 } ?: videoResumePosMs
                    loadVideoQuality(cur, nextOpt, livePos, videoWasPlaying)
                    return
                }
                videoQualitiesCache = emptyList()
                val fallbackAudioPos = ((exoPlayer?.currentPosition?.takeIf { it > 0L } ?: videoResumePosMs) - videoOffsetMs).coerceAtLeast(0L)
                videoOffsetMs = 0L
                _state.update {
                    it.copy(
                        videoMode = false,
                        videoLoading = false,
                        videoOffsetMs = 0L,
                        videoQualities = emptyList(),
                        selectedVideoQuality = null,
                        error = "Video tidak dapat diputar untuk lagu ini, beralih ke audio.",
                    )
                }
                playTrackAt(st.currentIndex, startAtMs = fallbackAudioPos, autoPlay = videoWasPlaying)
                return
            }

            // Always evict any prefetched URL for the failing track so retry fetches a fresh stream!
            if (cur != null) {
                prefetchedStreams.remove(cur.id)
            }

            // Automatic seamless recovery on transient network / 1 MiB cutoff errors (up to 2 retries!)
            if (cur != null && trackRetryCount < 2) {
                trackRetryCount++
                val resumeAt = (exoPlayer?.currentPosition?.takeIf { it > 0L } ?: _positionMs.value).coerceAtLeast(0L)
                val origin = st.streamInfo?.origin
                if (origin == StreamOrigin.VisionOs) {
                    ytm.markVisionOsFileCutoff()
                }
                scope.launch {
                    delay(350L * trackRetryCount)
                    if (playbackGeneration == errGen && _state.value.currentTrack?.id == cur.id) {
                        playTrackAt(st.currentIndex, forceReload = true, startAtMs = resumeAt, autoPlay = true)
                    }
                }
                return
            }

            releaseTransitionLocks()
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = humanizeError(error),
                )
            }
        }
    }

    fun shouldStopOnTaskRemoved(): Boolean = currentSettings.stopOnAppClose

    fun flushHistoryNow() {
        flushHistory("quit", synchronous = true)
        saveResumeSnapshot(synchronous = true)
    }

    fun restoreSessionIfSaved() {
        if (_state.value.currentTrack != null) return
        scope.launch(Dispatchers.IO) {
            if (!resumeFile.exists()) return@launch
            val snap = runCatching {
                resumeJson.decodeFromString<ResumeSessionSnapshot>(resumeFile.readText())
            }.getOrNull() ?: return@launch
            if (snap.queue.isEmpty()) return@launch
            val idx = snap.currentIndex.coerceIn(0, snap.queue.lastIndex)
            val track = snap.queue[idx]
            val savedOffset = db.getLyricOffsetMs(track.id)
            val savedOfflineLyrics = downloadManager.loadOfflineLyrics(track.id, (track.durationSec ?: 0) * 1000)
            val resumePos = snap.positionMs.coerceAtLeast(0L)
            val resumeDur = snap.durationMs.takeIf { it > 0L } ?: ((track.durationSec ?: 0) * 1000L)
            withContext(Dispatchers.Main.immediate) {
                if (_state.value.currentTrack != null) return@withContext
                pendingResumeStartMs = resumePos
                awaitingFirstResumePlay = true
                _positionMs.value = resumePos
                _state.update {
                    if (it.currentTrack != null) it
                    else it.copy(
                        queue = snap.queue,
                        currentIndex = idx,
                        currentTrack = track,
                        positionMs = resumePos,
                        durationMs = resumeDur,
                        songLyricOffsetMs = savedOffset,
                        lyricsBundle = if (savedOfflineLyrics != null) {
                            LyricsBundle(sources = listOf(savedOfflineLyrics), loading = false)
                        } else LyricsBundle(loading = !currentSettings.offlineMode),
                    )
                }
                refreshNotificationMetadata()
                pushWidgetSnapshot(immediate = true)
                if (savedOfflineLyrics == null && !currentSettings.offlineMode) {
                    fetchLyricsFor(track, (track.durationSec ?: 0) * 1000)
                }
            }
        }
    }

    private fun saveResumeSnapshot(synchronous: Boolean = false) {
        val st = _state.value
        if (st.queue.isEmpty() || st.currentIndex !in st.queue.indices) return
        val pos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: st.durationMs
        val trimmedQueue = st.queue.take(60)
        val safeIdx = st.currentIndex.coerceIn(0, trimmedQueue.lastIndex)
        val snap = ResumeSessionSnapshot(
            queue = trimmedQueue,
            currentIndex = safeIdx,
            positionMs = pos,
            durationMs = dur,
            savedAtMs = System.currentTimeMillis(),
        )
        val writeBlock = {
            runCatching {
                val tmp = File(resumeFile.parentFile, "${resumeFile.name}.tmp")
                tmp.writeText(resumeJson.encodeToString(snap))
                if (!tmp.renameTo(resumeFile)) {
                    resumeFile.writeText(resumeJson.encodeToString(snap))
                    tmp.delete()
                }
            }
        }
        if (synchronous) {
            writeBlock()
        } else {
            scope.launch(Dispatchers.IO) { writeBlock() }
        }
    }

    fun updateSettings(settings: UserSettings) {
        val prev = currentSettings
        currentSettings = settings
        exoPlayer?.skipSilenceEnabled = settings.skipSilence
        eqProcessor.update(
            isEnabled = settings.eqEnabled,
            bandsDb = settings.eqBandsDb,
            isHifiEnhancer = settings.hifiEnhancer,
            isVocalRemover = _state.value.singEnabled,
            vocalKeepLevel = _state.value.singVocalLevel,
        )
        applyNormalization(_state.value.streamInfo?.loudnessDb)
        if (prev.showRomanization != settings.showRomanization ||
            prev.showTranslation != settings.showTranslation ||
            prev.translationTargetLang != settings.translationTargetLang
        ) {
            refreshLyricsExtras()
        }
        if (prev.notifArtStyle != settings.notifArtStyle ||
            prev.notifSubtitleMode != settings.notifSubtitleMode
        ) {
            refreshNotificationMetadata()
        }
        if (prev.widgetStylePreset != settings.widgetStylePreset ||
            prev.widgetSurfaceMode != settings.widgetSurfaceMode ||
            prev.widgetCornerStyle != settings.widgetCornerStyle ||
            prev.widgetShowFavorite != settings.widgetShowFavorite
        ) {
            pushWidgetSnapshot(immediate = true)
        }
        if (prev.highQualityPremium != settings.highQualityPremium ||
            prev.preferStudioAudio != settings.preferStudioAudio ||
            prev.backupStreamHls != settings.backupStreamHls
        ) {
            prefetchedStreams.clear()
        }
        val activeTrack = _state.value.currentTrack
        if (!prev.sponsorBlockEnabled && settings.sponsorBlockEnabled && activeTrack != null && activeTrack.localUri == null && !settings.offlineMode) {
            val tid = activeTrack.id
            scope.launch(Dispatchers.IO) {
                val segs = runCatching { ytm.sponsorBlockSegments(tid) }.getOrDefault(emptyList())
                _state.update { st -> if (st.currentTrack?.id == tid) st.copy(sponsorSegments = segs) else st }
            }
        }
        if (!prev.showSeekbarHeatmap && settings.showSeekbarHeatmap && activeTrack != null && activeTrack.localUri == null && !settings.offlineMode) {
            val tid = activeTrack.id
            heatmapJob?.cancel()
            heatmapJob = scope.launch(Dispatchers.IO) {
                val hm = runCatching { ytm.heatmap(tid) }.getOrNull()
                _state.update { st -> if (st.currentTrack?.id == tid) st.copy(heatmap = hm) else st }
            }
        }
    }

    fun ensureServiceStarted() {
        if (exoPlayer != null) return
        if (controller?.isConnected == true) return
        if (serviceConnectJob?.isActive == true) return
        controller?.let {
            runCatching { it.release() }
            controller = null
        }
        serviceConnectJob = scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
                controller = MediaController.Builder(context, token).buildAsync().await()
            }
        }
    }

    internal fun attachPlayer(player: ExoPlayer) {
        exoPlayer?.removeListener(listener)
        exoPlayer = player
        _exoPlayerFlow.value = player
        player.addListener(listener)
        player.skipSilenceEnabled = currentSettings.skipSilence
        eqProcessor.update(
            isEnabled = currentSettings.eqEnabled,
            bandsDb = currentSettings.eqBandsDb,
            isHifiEnhancer = currentSettings.hifiEnhancer,
            isVocalRemover = _state.value.singEnabled,
            vocalKeepLevel = _state.value.singVocalLevel,
        )
        applyPlaybackParameters()
        startPositionTicker()
    }

    internal fun detachPlayer() {
        accumulateHeardTime(exoPlayer)
        isPlayerCurrentlyPlaying = false
        flushHistory("quit", synchronous = true)
        saveResumeSnapshot(synchronous = true)
        releaseTransitionLocks()
        tickerJob?.cancel()
        serviceConnectJob?.cancel()
        serviceConnectJob = null
        exoPlayer?.removeListener(listener)
        exoPlayer = null
        _exoPlayerFlow.value = null
        controller?.let { runCatching { it.release() } }
        controller = null
    }

    fun playTrackWithSmartRadio(track: Track) {
        playTrack(track = track, queue = listOf(track), startIndex = 0)
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track), startIndex: Int = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)) {
        ensureServiceStarted()
        awaitingFirstResumePlay = false
        accumulateHeardTime(exoPlayer)
        flushHistory("changed")
        pendingSkipJob?.cancel()
        smartShuffleJob?.cancel()
        unshuffledQueue = null
        val isRadioSeed = queue.size <= 1
        val sanitizedQueue = queue.distinctBy { it.id }.ifEmpty { listOf(track) }
        val resolvedStart = sanitizedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update {
            it.copy(
                queue = sanitizedQueue,
                currentIndex = resolvedStart,
                currentTrack = track,
                shuffleMode = ShuffleMode.Off,
                smartRecommendedIds = emptySet(),
                isRadioQueue = isRadioSeed,
                error = null,
                videoMode = false,
                videoQualities = emptyList(),
                selectedVideoQuality = null,
                loopAMs = null,
                loopBMs = null,
            )
        }
        playTrackAt(resolvedStart)
        if (isRadioSeed && currentSettings.autoplayRadio && !currentSettings.offlineMode && track.localUri == null) {
            fetchSmartAutoplayFor(track)
        }
    }

    fun retryCurrentTrack() {
        val st = _state.value
        if (st.currentIndex !in st.queue.indices) return
        trackRetryCount = 0
        val resumeAt = _positionMs.value.coerceAtLeast(0L)
        playTrackAt(st.currentIndex, forceReload = true, startAtMs = resumeAt, autoPlay = true)
    }

    fun retryLyrics() {
        val st = _state.value
        val track = st.currentTrack ?: return
        _state.update { it.copy(lyricsBundle = LyricsBundle(loading = true), selectedLyricIndex = 0) }
        fetchLyricsFor(track, st.durationMs.toInt())
    }

    private fun fetchSmartAutoplayFor(seed: Track): Job {
        smartRadioJob?.cancel()
        _state.update { it.copy(radioLoading = true) }
        val job = scope.launch(Dispatchers.IO) {
            try {
                val (radioTracks, relatedTracks, taste) = coroutineScope {
                    val rDef = async {
                        withTimeoutOrNull(4_500L) {
                            runCatching { ytm.radio(seed.id, limit = 30) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val relDef = async {
                        withTimeoutOrNull(3_000L) {
                            runCatching { ytm.relatedTracks(seed.id) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val tDef = async { runCatching { db.getTasteProfile() }.getOrDefault(TasteProfile()) }
                    Triple(rDef.await(), relDef.await(), tDef.await())
                }
                val curState = _state.value
                val existingIds = curState.queue.map { it.id }.toSet()
                val excludeIds = existingIds + taste.recentTrackIds + taste.skippedTrackIds + seed.id
                val likedIds = curState.likedIds
                val hideExplicit = currentSettings.hideExplicit

                val candidates = buildSmartRadioCandidates(
                    seed = seed,
                    radioTracks = radioTracks,
                    relatedTracks = relatedTracks,
                    taste = taste,
                    likedIds = likedIds,
                    excludeIds = excludeIds,
                    hideExplicit = hideExplicit,
                )
                if (candidates.isEmpty()) return@launch

                _state.update { st ->
                    if (st.currentTrack?.id == seed.id || st.queue.any { it.id == seed.id }) {
                        val fresh = candidates.filter { cand -> st.queue.none { it.id == cand.id } }
                        if (fresh.isNotEmpty()) {
                            st.copy(queue = st.queue + fresh, isRadioQueue = true)
                        } else st
                    } else st
                }
                scheduleNextTrackPrefetch()
            } finally {
                _state.update { it.copy(radioLoading = false) }
            }
        }
        smartRadioJob = job
        return job
    }

    fun onStoppedFromNotification() {
        flushHistory("quit", synchronous = true)
        saveResumeSnapshot(synchronous = true)
        discordRpc.updatePresence(null)
        _state.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    fun playQueueIndex(index: Int) {
        val q = _state.value.queue
        if (index in q.indices) {
            awaitingFirstResumePlay = false
            accumulateHeardTime(exoPlayer)
            flushHistory("changed")
            playTrackAt(index)
        }
    }

    fun addToQueue(track: Track) {
        _state.update { st ->
            if (st.queue.isEmpty()) st.copy(queue = listOf(track))
            else st.copy(queue = st.queue + track)
        }
        _events.tryEmit("Ditambahkan ke antrean: ${track.title}" to false)
    }

    fun playNext(track: Track) {
        _state.update { st ->
            val insertAt = (st.currentIndex + 1).coerceIn(0, st.queue.size)
            val nextQueue = st.queue.toMutableList().apply { add(insertAt, track) }
            st.copy(queue = nextQueue)
        }
        _events.tryEmit("Akan diputar selanjutnya: ${track.title}" to false)
    }

    fun removeFromQueue(index: Int): Track? {
        val st = _state.value
        if (index !in st.queue.indices || index == st.currentIndex) return null
        val removed = st.queue[index]
        _state.update { cur ->
            if (index !in cur.queue.indices || index == cur.currentIndex) return@update cur
            val nextQueue = cur.queue.toMutableList().apply { removeAt(index) }
            val nextIdx = if (index < cur.currentIndex) cur.currentIndex - 1 else cur.currentIndex
            cur.copy(queue = nextQueue, currentIndex = nextIdx)
        }
        saveResumeSnapshot()
        return removed
    }

    fun restoreQueueItem(index: Int, track: Track) {
        _state.update { st ->
            val safeIdx = index.coerceIn(0, st.queue.size)
            val nextQueue = st.queue.toMutableList().apply { add(safeIdx, track) }
            val nextCurIdx = if (safeIdx <= st.currentIndex) st.currentIndex + 1 else st.currentIndex
            st.copy(queue = nextQueue, currentIndex = nextCurIdx)
        }
        saveResumeSnapshot()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _state.update { st ->
            if (fromIndex !in st.queue.indices || toIndex !in st.queue.indices || fromIndex == toIndex) return@update st
            val nextQueue = st.queue.toMutableList()
            val moved = nextQueue.removeAt(fromIndex)
            nextQueue.add(toIndex, moved)
            val nextCurIdx = when {
                st.currentIndex == fromIndex -> toIndex
                fromIndex < st.currentIndex && toIndex >= st.currentIndex -> st.currentIndex - 1
                fromIndex > st.currentIndex && toIndex <= st.currentIndex -> st.currentIndex + 1
                else -> st.currentIndex
            }
            st.copy(queue = nextQueue, currentIndex = nextCurIdx)
        }
        scheduleNextTrackPrefetch()
        saveResumeSnapshot()
    }

    fun clearUpcomingQueue() {
        _state.update { st ->
            val cur = st.currentTrack ?: return@update st
            st.copy(queue = listOf(cur), currentIndex = 0, smartRecommendedIds = emptySet())
        }
        saveResumeSnapshot()
        _events.tryEmit("Antrean berikutnya dibersihkan" to false)
    }

    fun togglePlayPause() {
        val st = _state.value
        if (isLoadingNewTrack) return
        if (awaitingFirstResumePlay && st.currentIndex in st.queue.indices) {
            awaitingFirstResumePlay = false
            playTrackAt(st.currentIndex, startAtMs = pendingResumeStartMs, autoPlay = true)
            return
        }
        val p = exoPlayer ?: run {
            if (st.currentIndex in st.queue.indices) {
                playTrackAt(st.currentIndex, startAtMs = _positionMs.value, autoPlay = true)
            }
            return
        }
        if (p.mediaItemCount == 0 && st.currentIndex in st.queue.indices) {
            playTrackAt(st.currentIndex, startAtMs = _positionMs.value, autoPlay = true)
            return
        }
        if (p.isPlaying) p.pause() else p.play()
        if (!isApplyingJamSync) jamGuestCommandSender?.invoke("toggle", null, null)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        exoPlayer?.seekTo(clamped)
        _positionMs.value = clamped
        if (awaitingFirstResumePlay) pendingResumeStartMs = clamped
        if (!isApplyingJamSync) {
            jamGuestCommandSender?.invoke("seek", clamped, null)
        }
        pushDiscordAndJamState()
    }

    fun skipNext() {
        if (!isApplyingJamSync && jamGuestCommandSender?.invoke("skip", null, null) == true) return
        skipNextInternal(fromTrackEnd = false)
    }

    private fun skipNextInternal(fromTrackEnd: Boolean) {
        val st = _state.value
        if (st.queue.isEmpty()) return
        awaitingFirstResumePlay = false
        if (fromTrackEnd) acquireTransitionLocks()
        if (st.currentIndex + 1 < st.queue.size) {
            pendingSkipJob?.cancel()
            if (!fromTrackEnd) {
                accumulateHeardTime(exoPlayer)
                flushHistory("changed")
            }
            playTrackAt(st.currentIndex + 1, fromTrackEnd = fromTrackEnd)
            return
        }
        if (st.repeatMode == RepeatMode.All) {
            pendingSkipJob?.cancel()
            if (!fromTrackEnd) {
                accumulateHeardTime(exoPlayer)
                flushHistory("changed")
            }
            playTrackAt(0, fromTrackEnd = fromTrackEnd)
            return
        }
        val cur = st.currentTrack ?: return
        if (currentSettings.autoplayRadio && !currentSettings.offlineMode && cur.localUri == null) {
            if (pendingSkipJob?.isActive == true) return
            acquireTransitionLocks()
            pendingSkipJob = scope.launch {
                val gen = ++playbackGeneration
                isLoadingNewTrack = true
                if (!fromTrackEnd) {
                    exoPlayer?.apply {
                        playWhenReady = false
                        stop()
                        clearMediaItems()
                    }
                }
                _state.update { it.copy(isPlaying = false, isBuffering = true, error = null) }
                val job = smartRadioJob?.takeIf { it.isActive } ?: fetchSmartAutoplayFor(cur)
                withTimeoutOrNull(8_000L) { job.join() }
                if (gen != playbackGeneration) return@launch
                val updated = _state.value
                if (updated.currentIndex + 1 < updated.queue.size) {
                    if (!fromTrackEnd) {
                        accumulateHeardTime(exoPlayer)
                        flushHistory("changed")
                    }
                    playTrackAt(updated.currentIndex + 1, fromTrackEnd = fromTrackEnd)
                } else {
                    isLoadingNewTrack = false
                    releaseTransitionLocks()
                    _state.update { it.copy(isBuffering = false) }
                    _events.tryEmit("Rekomendasi lagu berikutnya belum tersedia" to false)
                }
            }
        } else if (fromTrackEnd) {
            releaseTransitionLocks()
        }
    }

    fun skipPrevious() {
        val st = _state.value
        awaitingFirstResumePlay = false
        val livePos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        if (livePos > 3000L) {
            seekTo(0L)
            return
        }
        if (st.currentIndex > 0) {
            accumulateHeardTime(exoPlayer)
            flushHistory("changed")
            playTrackAt(st.currentIndex - 1)
        } else {
            seekTo(0L)
        }
    }

    /**
     * 3-state Shuffle matching Spotify & ytm-rs:
     * Off -> Dithered Shuffle -> Smart Shuffle (weaves taste-matched recommendations) -> Off.
     */
    fun toggleShuffle() {
        smartShuffleJob?.cancel()
        val st = _state.value
        val cur = st.currentTrack
        when (st.shuffleMode) {
            ShuffleMode.Off -> {
                unshuffledQueue = st.queue
                if (st.queue.size <= 2 || st.currentIndex !in st.queue.indices) {
                    _state.update { it.copy(shuffleMode = ShuffleMode.Shuffle) }
                } else {
                    val pastAndCurrent = st.queue.subList(0, st.currentIndex + 1)
                    val upcoming = st.queue.subList(st.currentIndex + 1, st.queue.size)
                    val shuffledUpcoming = DitheredShuffle.shuffleTracks(upcoming, before = pastAndCurrent)
                    _state.update { it.copy(shuffleMode = ShuffleMode.Shuffle, queue = pastAndCurrent + shuffledUpcoming) }
                }
                _events.tryEmit("Mode Acak aktif" to false)
                scheduleNextTrackPrefetch()
            }
            ShuffleMode.Shuffle -> {
                if (currentSettings.offlineMode || cur == null || cur.localUri != null) {
                    restoreUnshuffledQueue()
                    return
                }
                _state.update { it.copy(shuffleMode = ShuffleMode.SmartShuffle) }
                _events.tryEmit("Smart Shuffle aktif — menyisipkan rekomendasi selera Anda" to false)
                weaveSmartShuffleTracks(cur)
            }
            ShuffleMode.SmartShuffle -> {
                restoreUnshuffledQueue()
            }
        }
    }

    private fun restoreUnshuffledQueue() {
        val restored = unshuffledQueue
        unshuffledQueue = null
        _state.update { st ->
            val cur = st.currentTrack
            if (restored != null && cur != null) {
                val idx = restored.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
                st.copy(
                    shuffleMode = ShuffleMode.Off,
                    smartRecommendedIds = emptySet(),
                    queue = restored,
                    currentIndex = idx,
                )
            } else {
                val cleaned = st.queue.filter { it.id !in st.smartRecommendedIds || it.id == cur?.id }
                val idx = cur?.let { c -> cleaned.indexOfFirst { it.id == c.id }.coerceAtLeast(0) } ?: 0
                st.copy(
                    shuffleMode = ShuffleMode.Off,
                    smartRecommendedIds = emptySet(),
                    queue = cleaned,
                    currentIndex = idx,
                )
            }
        }
        _events.tryEmit("Mode Acak dimatikan" to false)
        scheduleNextTrackPrefetch()
    }

    private fun weaveSmartShuffleTracks(seed: Track) {
        smartShuffleJob?.cancel()
        smartShuffleJob = scope.launch(Dispatchers.IO) {
            val (radioTracks, relatedTracks, taste) = coroutineScope {
                val rDef = async { runCatching { ytm.radio(seed.id, limit = 25) }.getOrDefault(emptyList()) }
                val relDef = async { runCatching { ytm.relatedTracks(seed.id) }.getOrDefault(emptyList()) }
                val tDef = async { runCatching { db.getTasteProfile() }.getOrDefault(TasteProfile()) }
                Triple(rDef.await(), relDef.await(), tDef.await())
            }
            val curState = _state.value
            if (curState.shuffleMode != ShuffleMode.SmartShuffle) return@launch
            val existingIds = curState.queue.map { it.id }.toSet()
            val recs = buildSmartRadioCandidates(
                seed = seed,
                radioTracks = radioTracks,
                relatedTracks = relatedTracks,
                taste = taste,
                likedIds = curState.likedIds,
                excludeIds = existingIds + taste.skippedTrackIds + seed.id,
                hideExplicit = currentSettings.hideExplicit,
                limit = 8,
            )
            if (recs.isEmpty()) return@launch
            _state.update { st ->
                if (st.shuffleMode != ShuffleMode.SmartShuffle || st.currentIndex !in st.queue.indices) return@update st
                val head = st.queue.subList(0, st.currentIndex + 1)
                val tail = st.queue.subList(st.currentIndex + 1, st.queue.size)
                val woven = weaveRecommendationsIntoQueue(tail, recs, interval = 2)
                st.copy(
                    queue = head + woven,
                    smartRecommendedIds = st.smartRecommendedIds + recs.map { it.id },
                )
            }
            scheduleNextTrackPrefetch()
        }
    }

    fun cycleRepeatMode() {
        _state.update {
            val next = when (it.repeatMode) {
                RepeatMode.Off -> RepeatMode.All
                RepeatMode.All -> RepeatMode.One
                RepeatMode.One -> RepeatMode.Off
            }
            it.copy(repeatMode = next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(playbackSpeed = clamped) }
        applyPlaybackParameters()
    }

    fun setPitchSemitones(semitones: Int) {
        val clamped = semitones.coerceIn(-6, 6)
        _state.update { it.copy(pitchSemitones = clamped, linkPitchToSpeed = false) }
        applyPlaybackParameters()
    }

    fun setLinkPitchToSpeed(linked: Boolean) {
        _state.update { it.copy(linkPitchToSpeed = linked) }
        applyPlaybackParameters()
    }

    fun resetSpeedAndPitch() {
        _state.update { it.copy(playbackSpeed = 1.0f, pitchSemitones = 0, linkPitchToSpeed = false) }
        applyPlaybackParameters()
    }

    private fun applyPlaybackParameters() {
        val st = _state.value
        val speed = st.playbackSpeed.coerceIn(0.5f, 2.0f)
        val pitch = if (st.linkPitchToSpeed) {
            speed
        } else {
            2.0.pow(st.pitchSemitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
        }
        exoPlayer?.playbackParameters = PlaybackParameters(speed, pitch)
    }

    // ------------------------------------------------------------------ Sing / Vocal Remover

    fun toggleSingMode() {
        val next = !_state.value.singEnabled
        _state.update { it.copy(singEnabled = next) }
        eqProcessor.updateSing(next, _state.value.singVocalLevel)
    }

    fun setSingVocalLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _state.update { it.copy(singVocalLevel = clamped, singEnabled = true) }
        eqProcessor.updateSing(true, clamped)
    }

    // ------------------------------------------------------------------ Per-Song Lyric Offset

    fun adjustSongLyricOffset(deltaMs: Int, fallbackGlobalMs: Int): Int {
        val track = _state.value.currentTrack ?: return fallbackGlobalMs
        val current = _state.value.songLyricOffsetMs ?: fallbackGlobalMs
        val next = (current + deltaMs).coerceIn(-10_000, 10_000)
        _state.update { it.copy(songLyricOffsetMs = next) }
        scope.launch(Dispatchers.IO) {
            db.setLyricOffsetMs(track.id, next)
        }
        return next
    }

    fun resetSongLyricOffset() {
        val track = _state.value.currentTrack ?: return
        _state.update { it.copy(songLyricOffsetMs = 0) }
        scope.launch(Dispatchers.IO) {
            db.setLyricOffsetMs(track.id, 0)
        }
    }

    // ------------------------------------------------------------------ A-B Repeat Loop

    fun tapAbLoop() {
        val st = _state.value
        val pos = exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _positionMs.value
        when {
            st.loopAMs == null -> _state.update { it.copy(loopAMs = pos, loopBMs = null) }
            st.loopBMs == null && pos > st.loopAMs + 500L -> _state.update { it.copy(loopBMs = pos) }
            else -> _state.update { it.copy(loopAMs = null, loopBMs = null) }
        }
    }

    fun clearAbLoop() = _state.update { it.copy(loopAMs = null, loopBMs = null) }

    // ------------------------------------------------------------------ Sleep Timer

    fun setSleepTimerDuration(hours: Int, minutes: Int) {
        val totalMinutes = hours * 60 + minutes
        if (totalMinutes <= 0) {
            cancelSleepTimer()
            return
        }
        val endMs = System.currentTimeMillis() + totalMinutes * 60_000L
        _state.update {
            it.copy(sleepTimerEndMs = endMs, sleepEndOfTrack = false, sleepRemainingSec = totalMinutes * 60)
        }
    }

    fun setSleepTimerUntilClock(hour24: Int, minute: Int) {
        val now = java.util.Calendar.getInstance()
        val target = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) {
            target.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val remSec = ((target.timeInMillis - now.timeInMillis) / 1000L).toInt().coerceAtLeast(60)
        _state.update {
            it.copy(sleepTimerEndMs = target.timeInMillis, sleepEndOfTrack = false, sleepRemainingSec = remSec)
        }
    }

    fun setSleepEndOfTrack() {
        _state.update { it.copy(sleepTimerEndMs = null, sleepEndOfTrack = true, sleepRemainingSec = null) }
    }

    fun cancelSleepTimer() {
        _state.update { it.copy(sleepTimerEndMs = null, sleepEndOfTrack = false, sleepRemainingSec = null) }
        exoPlayer?.volume = baseGain
    }

    // ------------------------------------------------------------------ Music Video + Live Quality Switcher

    @OptIn(UnstableApi::class)
    fun toggleVideoMode() {
        val st = _state.value
        val track = st.currentTrack ?: return
        val player = exoPlayer ?: return
        val resumePos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying || player.playWhenReady

        if (st.videoMode) {
            val audioPos = (resumePos - videoOffsetMs).coerceAtLeast(0L)
            videoQualitiesCache = emptyList()
            videoOffsetMs = 0L
            _state.update {
                it.copy(
                    videoMode = false,
                    videoLoading = false,
                    videoOffsetMs = 0L,
                    videoQualities = emptyList(),
                    selectedVideoQuality = null,
                )
            }
            playTrackAt(st.currentIndex, startAtMs = audioPos, autoPlay = wasPlaying)
            return
        }

        if (currentSettings.offlineMode) {
            _state.update { it.copy(error = "Matikan Mode Offline untuk memutar Video") }
            return
        }
        if (track.localUri != null) {
            _state.update { it.copy(error = "Video tidak tersedia untuk berkas lokal") }
            return
        }

        videoResumePosMs = resumePos
        videoWasPlaying = wasPlaying
        val gen = playbackGeneration
        videoJob?.cancel()
        _state.update { it.copy(videoLoading = true, error = null) }
        videoJob = scope.launch {
            val resolved = withTimeoutOrNull(8_500L) {
                runCatching { ytm.resolveVideoQualities(track, maxHeight = 2160) }.getOrNull()
            }
            if (gen != playbackGeneration || _state.value.currentTrack?.id != track.id) return@launch
            if (resolved == null) {
                _state.update {
                    it.copy(
                        videoLoading = false,
                        error = "Video musik resmi tidak tersedia untuk lagu ini",
                    )
                }
                return@launch
            }
            val (officialMv, qualities) = resolved
            videoOffsetMs = officialMv.offsetMs
            videoQualitiesCache = qualities

            val prefHeight = videoPreferredHeightOverride ?: currentSettings.preferredVideoHeight
            val chosenIdx = pickPreferredVideoQualityIndex(qualities, prefHeight)
            videoCandidateIndex = chosenIdx
            val chosen = qualities[chosenIdx]
            val targetPos = (resumePos + officialMv.offsetMs).coerceAtLeast(0L)
            loadVideoQuality(track, chosen, targetPos, wasPlaying)
        }
    }

    @OptIn(UnstableApi::class)
    fun selectVideoQuality(option: StreamResolverClient.VideoQualityOption) {
        val st = _state.value
        val track = st.currentTrack ?: return
        val player = exoPlayer ?: return
        if (!st.videoMode) return
        videoJob?.cancel()
        val idx = videoQualitiesCache.indexOfFirst { it.id == option.id }.takeIf { it >= 0 } ?: return
        videoCandidateIndex = idx
        videoPreferredHeightOverride = if (option.isAuto) 0 else option.height
        val livePos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying || player.playWhenReady
        videoResumePosMs = livePos
        videoWasPlaying = wasPlaying
        _state.update { it.copy(videoLoading = true, error = null) }
        loadVideoQuality(track, option, livePos, wasPlaying)
    }

    @OptIn(UnstableApi::class)
    private fun loadVideoQuality(
        track: Track,
        option: StreamResolverClient.VideoQualityOption,
        resumePos: Long,
        wasPlaying: Boolean,
    ) {
        val player = exoPlayer ?: return
        val video = option.candidate
        val meta = buildMeta(track)
        val hlsDs = OkHttpDataSource.Factory(http).setUserAgent(video.userAgent)
        val chunkedDs = ChunkedStreamDataSource.Factory(http, video.userAgent)

        val mediaSource = when {
            video.isHls -> {
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(video.url)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .setMediaMetadata(meta)
                    .build()
                HlsMediaSource.Factory(hlsDs).createMediaSource(item)
            }
            video.isMuxed -> {
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(video.url)
                    .setMediaMetadata(meta)
                    .build()
                ProgressiveMediaSource.Factory(chunkedDs).createMediaSource(item)
            }
            else -> {
                val pairedUrl = video.pairedAudioUrl
                val audioSource = if (!pairedUrl.isNullOrBlank()) {
                    val item = MediaItem.Builder().setUri(pairedUrl).setMediaMetadata(meta).build()
                    ProgressiveMediaSource.Factory(chunkedDs).createMediaSource(item)
                } else {
                    val stStream = _state.value.streamInfo
                    if (stStream != null && stStream.origin == StreamOrigin.Local) {
                        val item = MediaItem.Builder().setUri(Uri.fromFile(File(stStream.url))).setMediaMetadata(meta).build()
                        ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item)
                    } else if (stStream != null && stStream.isHls) {
                        val audioHlsDs = OkHttpDataSource.Factory(http).setUserAgent(stStream.userAgent)
                        val item = MediaItem.Builder().setUri(stStream.url).setMimeType(MimeTypes.APPLICATION_M3U8).setMediaMetadata(meta).build()
                        HlsMediaSource.Factory(audioHlsDs).createMediaSource(item)
                    } else if (stStream != null) {
                        val audioDs = ChunkedStreamDataSource.Factory(http, stStream.userAgent)
                        val item = MediaItem.Builder().setUri(stStream.url).setMediaMetadata(meta).build()
                        ProgressiveMediaSource.Factory(audioDs).createMediaSource(item)
                    } else null
                }
                val videoItem = MediaItem.Builder().setUri(video.url).setMediaMetadata(meta).build()
                val videoSource = ProgressiveMediaSource.Factory(chunkedDs).createMediaSource(videoItem)
                if (audioSource != null) {
                    MergingMediaSource(true, true, videoSource, audioSource)
                } else {
                    videoSource
                }
            }
        }

        val aspect = if (video.width > 0 && video.height > 0) {
            (video.width.toFloat() / video.height.toFloat()).coerceIn(0.5f, 2.4f)
        } else 16f / 9f

        _state.update {
            it.copy(
                videoMode = true,
                videoLoading = false,
                videoAspectRatio = aspect,
                videoOffsetMs = videoOffsetMs,
                videoQualities = videoQualitiesCache,
                selectedVideoQuality = option,
                error = null,
            )
        }
        player.setMediaSource(mediaSource)
        if (resumePos > 0L) player.seekTo(resumePos)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    fun selectLyricSource(index: Int) {
        _state.update { it.copy(selectedLyricIndex = index) }
        refreshLyricsExtras()
    }

    fun toggleLikeCurrent() {
        val track = _state.value.currentTrack ?: return
        val nowLiked = track.id !in _state.value.likedIds
        _state.update { st ->
            val set = if (nowLiked) st.likedIds + track.id else st.likedIds - track.id
            st.copy(likedIds = set)
        }
        pushWidgetSnapshot(immediate = true)
        _events.tryEmit((if (nowLiked) "Ditambahkan ke Favorit" else "Dihapus dari Favorit") to false)
        if (track.localUri == null) {
            scope.launch {
                runCatching { ytm.likeTrack(track.id, nowLiked) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun playTrackAt(
        index: Int,
        forceReload: Boolean = false,
        startAtMs: Long = 0L,
        autoPlay: Boolean = true,
        fromTrackEnd: Boolean = false,
    ) {
        val queue = _state.value.queue
        val track = queue.getOrNull(index) ?: return

        // Hold PARTIAL_WAKE_LOCK + WifiLock across track resolution so locked-screen Doze NEVER stalls auto-next!
        acquireTransitionLocks()

        // Preload current AND upcoming track's 544px album art immediately into Coil RAM+Disk cache
        // so auto-next NEVER shows a blank/slow cover!
        preloadTrackArtwork(track)
        preloadTrackArtwork(queue.getOrNull(index + 1))

        pendingSkipJob?.cancel()
        playJob?.cancel()
        videoJob?.cancel()
        lyricsJob?.cancel()
        lyricsExtrasJob?.cancel()
        heatmapJob?.cancel()

        // Increment generation. On manual track switches stop old audio immediately; on natural end-of-track
        // keep ExoPlayer & foreground service warm while the next stream resolves so OS never demotes the service!
        val gen = ++playbackGeneration
        isLoadingNewTrack = true
        if (!fromTrackEnd) {
            exoPlayer?.apply {
                playWhenReady = false
                stop()
                clearMediaItems()
            }
        }

        if (currentSettings.autoplayRadio && !currentSettings.offlineMode && track.localUri == null && queue.size - 1 - index <= 2) {
            fetchSmartAutoplayFor(track)
        }

        trackStartedWallMs = System.currentTimeMillis()
        trackHeardMs = 0L
        lastTickWallMs = trackStartedWallMs
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        lastTickPlayerPosMs = startAtMs.coerceAtLeast(0L)
        isPlayerCurrentlyPlaying = false
        currentHistoryRowId = null
        lastHistoryCheckpointMs = 0L
        scrobbledCurrent = false
        crossfadeTriggered = false
        nextPrefetchRefreshed = false
        if (!forceReload) trackRetryCount = 0

        _positionMs.value = startAtMs
        // Reset stale video state & immediately clear previous track's notification metadata!
        videoOffsetMs = 0L
        videoQualitiesCache = emptyList()
        _notificationMetadata.value = buildMeta(track)

        _state.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
                isPlaying = false,
                isBuffering = true,
                positionMs = startAtMs,
                durationMs = (track.durationSec ?: 0) * 1000L,
                error = null,
                videoMode = false,
                videoLoading = false,
                videoOffsetMs = 0L,
                videoQualities = emptyList(),
                selectedVideoQuality = null,
                loopAMs = null,
                loopBMs = null,
                lyricsBundle = LyricsBundle(loading = true),
                selectedLyricIndex = 0,
                songLyricOffsetMs = null,
                sponsorSegments = emptyList(),
                heatmap = null,
            )
        }

        playJob = scope.launch {
            try {
                // Load per-song lyric timing offset asynchronously in parallel
                launch(Dispatchers.IO) {
                    val savedOffset = db.getLyricOffsetMs(track.id)
                    if (gen == playbackGeneration) {
                        _state.update { st -> if (st.currentTrack?.id == track.id) st.copy(songLyricOffsetMs = savedOffset) else st }
                    }
                }

                // Start MediaSessionService binding in parallel with stream resolution (zero sequential wait!)
                val playerDef = async {
                    var waits = 0
                    while (exoPlayer == null && waits < 40) {
                        ensureServiceStarted()
                        delay(50)
                        waits++
                    }
                    exoPlayer
                }

                // 0. Device local music track (MediaStore content:// URI)
                if (!track.localUri.isNullOrBlank()) {
                    val player = playerDef.await() ?: run {
                        if (gen == playbackGeneration) {
                            isLoadingNewTrack = false
                            _state.update { it.copy(isBuffering = false, error = "Layanan audio belum siap") }
                        }
                        return@launch
                    }
                    if (gen != playbackGeneration) return@launch
                    val item = MediaItem.Builder()
                        .setMediaId(track.id)
                        .setUri(Uri.parse(track.localUri))
                        .setMediaMetadata(buildMeta(track))
                        .build()
                    val source = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item)
                    isLoadingNewTrack = false
                    player.setMediaSource(source)
                    if (startAtMs > 0) player.seekTo(startAtMs)
                    player.prepare()
                    player.playWhenReady = autoPlay
                    applyNormalization(null)
                    applyPlaybackParameters()
                    val info = ResolvedStream(
                        url = track.localUri,
                        userAgent = "Local",
                        durationMs = (track.durationSec ?: 0) * 1000L,
                        codec = AudioCodec.Unknown,
                        origin = StreamOrigin.Local,
                    )
                    _state.update { it.copy(streamInfo = info, lyricsBundle = LyricsBundle(loading = false)) }
                    refreshNotificationMetadata()
                    saveResumeSnapshot()
                    if (!currentSettings.offlineMode) {
                        fetchLyricsFor(track, (track.durationSec ?: 0) * 1000)
                    }
                    return@launch
                }

                // 1. Check offline downloaded file first (automatically plays offline file even when online!)
                val offlineDef = async(Dispatchers.IO) {
                    downloadManager.getDownloadedFile(track.id)
                }
                val offline = offlineDef.await()
                if (gen != playbackGeneration) return@launch
                if (offline != null) {
                    val player = playerDef.await() ?: run {
                        if (gen == playbackGeneration) {
                            isLoadingNewTrack = false
                            _state.update { it.copy(isBuffering = false, error = "Layanan audio belum siap") }
                        }
                        return@launch
                    }
                    if (gen != playbackGeneration) return@launch
                    val meta = buildMeta(track)
                    val item = MediaItem.Builder()
                        .setMediaId(track.id)
                        .setUri(Uri.fromFile(File(offline.audioPath)))
                        .setMediaMetadata(meta)
                        .build()
                    val source = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item)
                    isLoadingNewTrack = false
                    player.setMediaSource(source)
                    if (startAtMs > 0) player.seekTo(startAtMs)
                    player.prepare()
                    player.playWhenReady = autoPlay
                    applyNormalization(null)
                    applyPlaybackParameters()

                    val info = ResolvedStream(
                        url = offline.audioPath,
                        userAgent = "Local",
                        sizeBytes = offline.sizeBytes,
                        durationMs = (track.durationSec ?: 0) * 1000L,
                        codec = if (offline.format.equals("OPUS", true)) AudioCodec.Opus else AudioCodec.Aac,
                        bitrateBps = offline.bitrateKbps * 1000L,
                        origin = StreamOrigin.Local,
                    )
                    _state.update { it.copy(streamInfo = info) }
                    refreshNotificationMetadata()
                    saveResumeSnapshot()

                    val savedOfflineLyrics = downloadManager.loadOfflineLyrics(track.id, (track.durationSec ?: 0) * 1000)
                    if (savedOfflineLyrics != null) {
                        _state.update { it.copy(lyricsBundle = LyricsBundle(sources = listOf(savedOfflineLyrics), loading = false)) }
                        if (!currentSettings.offlineMode) {
                            val needsExtras = (currentSettings.showRomanization && savedOfflineLyrics.lines.none { !it.romanization.isNullOrBlank() }) ||
                                (currentSettings.showTranslation && savedOfflineLyrics.lines.none { !it.translation.isNullOrBlank() })
                            if (needsExtras) refreshLyricsExtras()
                        }
                    } else if (!currentSettings.offlineMode) {
                        fetchLyricsFor(track, (track.durationSec ?: 0) * 1000)
                    } else {
                        _state.update { it.copy(lyricsBundle = LyricsBundle(sources = emptyList(), loading = false)) }
                    }
                    if (!currentSettings.offlineMode) {
                        launch { scrobbler.updateNowPlaying(track, currentSettings) }
                    }
                    return@launch
                }

                if (currentSettings.offlineMode) {
                    if (gen == playbackGeneration) {
                        isLoadingNewTrack = false
                        _state.update { it.copy(isBuffering = false, error = "Mode Offline aktif — unduh lagu ini dulu untuk diputar tanpa internet") }
                    }
                    return@launch
                }

                // 2. Resolve audio stream IN PARALLEL with service wait (with Doze socket recovery retries!)
                val streamDef = async(Dispatchers.IO) {
                    val cachedDirectly = if (!forceReload) {
                        prefetchedStreams.remove(track.id)
                            ?.takeIf { System.currentTimeMillis() - it.second < 18 * 60_000L }?.first
                    } else null
                    if (cachedDirectly != null) return@async cachedDirectly

                    // Bounded 1.6s budget for OMV->ATV studio switch so it NEVER delays track start!
                    val effectiveTrackId = if (currentSettings.preferStudioAudio && (track.musicVideo || track.video)) {
                        withTimeoutOrNull(1_600L) {
                            runCatching { ytm.pairedStudioSong(track)?.id }.getOrNull()
                        } ?: track.id
                    } else track.id

                    val prefetchedStudio = if (!forceReload && effectiveTrackId != track.id) {
                        prefetchedStreams.remove(effectiveTrackId)
                            ?.takeIf { System.currentTimeMillis() - it.second < 18 * 60_000L }?.first
                    } else null
                    if (prefetchedStudio != null) return@async prefetchedStudio

                    var lastErr: Throwable? = null
                    val maxAttempts = if (fromTrackEnd) 3 else 2
                    for (attempt in 1..maxAttempts) {
                        val attemptRes = runCatching {
                            ytm.resolveStream(
                                videoId = effectiveTrackId,
                                highQualityPremium = currentSettings.highQualityPremium,
                                backupStreamHls = currentSettings.backupStreamHls,
                            )
                        }
                        if (attemptRes.isSuccess) return@async attemptRes.getOrThrow()
                        val err = attemptRes.exceptionOrNull()!!
                        if (err is CancellationException) throw err
                        lastErr = err
                        if (err is PlayerRefusedException) break
                        // Evict stale Doze/NAT sockets before retrying stream resolution
                        runCatching { http.connectionPool.evictAll() }
                        if (attempt < maxAttempts) {
                            delay(550L * attempt)
                        }
                    }
                    throw (lastErr ?: IllegalStateException("Gagal memuat stream"))
                }

                // Launch non-critical metadata (SponsorBlock + Heatmap) in background
                if (currentSettings.sponsorBlockEnabled) {
                    launch {
                        val segs = ytm.sponsorBlockSegments(track.id)
                        if (gen == playbackGeneration) {
                            _state.update { st -> if (st.currentTrack?.id == track.id) st.copy(sponsorSegments = segs) else st }
                        }
                    }
                }
                if (currentSettings.showSeekbarHeatmap) {
                    heatmapJob = launch(Dispatchers.IO) {
                        val hm = ytm.heatmap(track.id)
                        if (hm != null && gen == playbackGeneration) {
                            _state.update { st -> if (st.currentTrack?.id == track.id) st.copy(heatmap = hm) else st }
                        }
                    }
                }

                val player = playerDef.await() ?: run {
                    if (gen == playbackGeneration) {
                        isLoadingNewTrack = false
                        _state.update { it.copy(isBuffering = false, error = "Layanan audio belum siap") }
                    }
                    return@launch
                }

                val resolvedResult = withTimeoutOrNull(if (fromTrackEnd) 22_000L else 15_000L) {
                    runCatching { streamDef.await() }
                }
                if (gen != playbackGeneration) return@launch

                val resolved = when {
                    resolvedResult == null -> {
                        isLoadingNewTrack = false
                        runCatching { Log.w(TAG, "Stream resolution timed out for ${track.id}") }
                        if (fromTrackEnd && consecutiveAutoSkipFailures < 2 && index + 1 < queue.size) {
                            consecutiveAutoSkipFailures++
                            playTrackAt(index + 1, fromTrackEnd = true)
                        } else {
                            releaseTransitionLocks()
                            _state.update { it.copy(isBuffering = false, error = "Koneksi server melambat. Ketuk Coba Lagi.") }
                        }
                        return@launch
                    }
                    resolvedResult.isFailure -> {
                        val err = resolvedResult.exceptionOrNull()!!
                        if (err is CancellationException) throw err
                        isLoadingNewTrack = false
                        runCatching { Log.w(TAG, "Stream resolution failed for ${track.id}: ${err.message}") }
                        if (fromTrackEnd && consecutiveAutoSkipFailures < 2 && index + 1 < queue.size) {
                            consecutiveAutoSkipFailures++
                            playTrackAt(index + 1, fromTrackEnd = true)
                        } else {
                            releaseTransitionLocks()
                            _state.update { it.copy(isBuffering = false, error = humanizeError(err)) }
                        }
                        return@launch
                    }
                    else -> resolvedResult.getOrThrow()
                }

                val itemBuilder = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(resolved.url)
                    .setMediaMetadata(buildMeta(track))
                if (resolved.isHls) {
                    itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                val mediaItem = itemBuilder.build()

                val source = if (resolved.isHls) {
                    val hlsDs = OkHttpDataSource.Factory(http).setUserAgent(resolved.userAgent)
                    HlsMediaSource.Factory(hlsDs).createMediaSource(mediaItem)
                } else {
                    // High-speed chunked range DataSource bypasses YouTube progressive bandwidth throttling!
                    val chunkedDs = ChunkedStreamDataSource.Factory(http, resolved.userAgent)
                    ProgressiveMediaSource.Factory(chunkedDs).createMediaSource(mediaItem)
                }

                if (gen != playbackGeneration) return@launch
                isLoadingNewTrack = false
                player.setMediaSource(source)
                if (startAtMs > 0) player.seekTo(startAtMs)
                player.prepare()
                player.playWhenReady = autoPlay
                applyNormalization(resolved.loudnessDb)
                applyPlaybackParameters()

                val durMs = resolved.durationMs.takeIf { it > 0 } ?: (track.durationSec ?: 0) * 1000L
                _state.update { it.copy(streamInfo = resolved, durationMs = durMs, error = null) }
                refreshNotificationMetadata()
                saveResumeSnapshot()

                fetchLyricsFor(track, durMs.toInt())
                scheduleNextTrackPrefetch()
                launch { scrobbler.updateNowPlaying(track, currentSettings) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                if (gen == playbackGeneration) {
                    isLoadingNewTrack = false
                    releaseTransitionLocks()
                    runCatching { Log.w(TAG, "Unexpected playTrackAt error for ${track.id}: ${e.message}") }
                    _state.update { it.copy(isPlaying = false, isBuffering = false, error = humanizeError(e)) }
                }
            }
        }
    }

    private fun scheduleNextTrackPrefetch(immediate: Boolean = false) {
        if (currentSettings.offlineMode) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            if (!immediate) delay(1_800L)
            val st = _state.value
            val next = st.queue.getOrNull(st.currentIndex + 1) ?: return@launch
            preloadTrackArtwork(next)
            if (next.localUri != null || downloadManager.isDownloaded(next.id)) return@launch
            val existing = prefetchedStreams[next.id]
            if (existing != null && System.currentTimeMillis() - existing.second < 12 * 60_000L) return@launch
            runCatching {
                ytm.resolveStream(
                    videoId = next.id,
                    highQualityPremium = currentSettings.highQualityPremium,
                    backupStreamHls = currentSettings.backupStreamHls,
                )
            }.onSuccess { stream ->
                if (prefetchedStreams.size > 4) prefetchedStreams.clear()
                prefetchedStreams[next.id] = stream to System.currentTimeMillis()
            }
        }
    }

    private fun buildMeta(track: Track): MediaMetadata {
        val artistText = formatNotificationSubtitle(track)
        val builder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(artistText)
            .setAlbumTitle(track.album?.name)
        // Avoid setting raw artworkUri on initial placeholder when a custom notification style is active,
        // so Samsung One UI never caches an unstyled 1:1/letterboxed cover before our styled bitmap arrives!
        if (currentSettings.notifArtStyle == NotificationArtStyle.Original) {
            builder.setArtworkUri(track.bestThumbUrl(544)?.let(Uri::parse))
        }
        return builder.build()
    }

    private fun formatNotificationSubtitle(track: Track): String = when (currentSettings.notifSubtitleMode) {
        NotificationSubtitleMode.ArtistOnly -> track.artistLine
        NotificationSubtitleMode.ArtistAndAlbum -> listOfNotNull(
            track.artistLine.takeIf { it.isNotBlank() },
            track.album?.name?.takeIf { it.isNotBlank() },
        ).joinToString(" • ").ifBlank { track.artistLine }
        NotificationSubtitleMode.ArtistAndQuality -> listOfNotNull(
            track.artistLine.takeIf { it.isNotBlank() },
            _state.value.streamInfo?.qualityBadge?.takeIf { it.isNotBlank() },
        ).joinToString(" • ").ifBlank { track.artistLine }
    }

    fun refreshNotificationMetadata() {
        val track = _state.value.currentTrack ?: return
        val style = currentSettings.notifArtStyle
        val subtitle = formatNotificationSubtitle(track)
        val rev = notifMetaRevision.incrementAndGet()
        notifMetaJob?.cancel()
        notifMetaJob = scope.launch {
            val extras = android.os.Bundle().apply {
                putLong("dmusic_notif_rev", rev)
                putString("dmusic_notif_style", style.name)
            }
            val builder = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(subtitle)
                .setAlbumTitle(track.album?.name)
                .setExtras(extras)
            val jpeg = NotificationArtworkStyler.renderStyledArtworkPng(
                context = context,
                artworkUrl = track.bestThumbUrl(544),
                style = style,
            )
            if (jpeg != null) {
                builder.setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            } else {
                builder.setArtworkUri(track.bestThumbUrl(544)?.let(Uri::parse))
            }
            if (_state.value.currentTrack?.id == track.id) {
                _notificationMetadata.value = builder.build()
            }
        }
    }

    private fun fetchLyricsFor(track: Track, durationMs: Int) {
        lyricsJob?.cancel()
        lyricsExtrasJob?.cancel()
        lyricsJob = scope.launch {
            var lastTopProvider: com.dmusic.app.core.model.LyricProvider? = null
            val bundle = lyricsRepo.fetchAll(
                track = track,
                durationMs = durationMs,
                onPartialBundle = { partial ->
                    if (_state.value.currentTrack?.id != track.id) return@fetchAll
                    val topProv = partial.sources.firstOrNull()?.provider
                    _state.update { it.copy(lyricsBundle = partial, selectedLyricIndex = 0) }
                    if (topProv != null && topProv != lastTopProvider) {
                        lastTopProvider = topProv
                        refreshLyricsExtras()
                    }
                },
            )
            if (_state.value.currentTrack?.id != track.id) return@launch
            val finalTop = bundle.sources.firstOrNull()?.provider
            _state.update { st ->
                val keepCurrent = finalTop != null && finalTop == lastTopProvider &&
                    st.lyricsBundle.sources.firstOrNull()?.lines?.any { !it.romanization.isNullOrBlank() || !it.translation.isNullOrBlank() } == true
                if (keepCurrent) {
                    // Merge enriched top source so we never flicker or wipe already-arrived Romanji/Translation!
                    val existingTop = st.lyricsBundle.sources.first()
                    val merged = bundle.sources.mapIndexed { i, src ->
                        if (i == 0 && src.provider == existingTop.provider) existingTop else src
                    }
                    st.copy(lyricsBundle = bundle.copy(sources = merged), selectedLyricIndex = 0)
                } else {
                    st.copy(lyricsBundle = bundle, selectedLyricIndex = 0)
                }
            }
            if (downloadManager.isDownloaded(track.id)) {
                bundle.sources.firstOrNull()?.let { downloadManager.saveOfflineLyrics(track.id, it) }
            }
            if (finalTop != lastTopProvider || lyricsExtrasJob?.isActive != true) {
                refreshLyricsExtras()
            }
        }
    }

    private fun refreshLyricsExtras() {
        val active = _state.value.activeLyrics ?: return
        val trackId = _state.value.currentTrack?.id ?: return
        val idx = _state.value.selectedLyricIndex
        val settings = currentSettings

        lyricsExtrasJob?.cancel()
        lyricsExtrasJob = scope.launch {
            fun applyUpdated(updatedLyrics: com.dmusic.app.core.model.LyricsData) {
                _state.update { st ->
                    if (st.currentTrack?.id != trackId) return@update st
                    val updatedList = st.lyricsBundle.sources.toMutableList()
                    val targetIdx = updatedList.indexOfFirst { it.provider == updatedLyrics.provider }
                        .takeIf { it >= 0 } ?: idx
                    if (targetIdx in updatedList.indices) {
                        updatedList[targetIdx] = updatedLyrics
                    }
                    st.copy(lyricsBundle = st.lyricsBundle.copy(sources = updatedList))
                }
            }

            val enriched = lyricsRepo.enrichWithExtras(
                lyrics = active,
                wantRomanization = settings.showRomanization,
                wantTranslation = settings.showTranslation,
                targetLang = settings.translationTargetLang,
                onPartialUpdate = { partial -> applyUpdated(partial) },
            )
            applyUpdated(enriched)
            if (downloadManager.isDownloaded(trackId)) {
                downloadManager.saveOfflineLyrics(trackId, enriched)
            }
        }
    }

    private fun applyNormalization(loudnessDb: Float?) {
        val p = exoPlayer ?: return
        baseGain = if (!currentSettings.volumeNormalization || loudnessDb == null) {
            1.0f
        } else if (loudnessDb > 0f) {
            10f.pow(-loudnessDb / 20f).coerceIn(0.25f, 1.0f)
        } else {
            1.0f
        }
        p.volume = baseGain
    }

    private fun checkpointHistory(reason: String) {
        val track = _state.value.currentTrack ?: return
        val heard = trackHeardMs
        val dur = _state.value.durationMs
        val started = trackStartedWallMs
        val rowId = currentHistoryRowId
        if (heard >= 10_000L && started > 0L) {
            lastHistoryCheckpointMs = System.currentTimeMillis()
            scope.launch(Dispatchers.IO) {
                val savedId = db.upsertPlaySession(rowId, track, started, heard, dur, reason)
                if (_state.value.currentTrack?.id == track.id && savedId > 0L) {
                    currentHistoryRowId = savedId
                }
            }
        }
    }

    private fun flushHistory(endedReason: String, synchronous: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        val heard = trackHeardMs
        val dur = _state.value.durationMs
        val started = trackStartedWallMs
        val rowId = currentHistoryRowId
        if (heard >= 3_000L && started > 0L) {
            if (synchronous) {
                runCatching { db.upsertPlaySession(rowId, track, started, heard, dur, endedReason) }
            } else {
                scope.launch(Dispatchers.IO) {
                    db.upsertPlaySession(rowId, track, started, heard, dur, endedReason)
                }
            }
        }
        trackHeardMs = 0L
        currentHistoryRowId = null
        lastHistoryCheckpointMs = 0L
    }

    private fun onTrackEnded() {
        if (crossfadeTriggered) return
        acquireTransitionLocks()
        val endDur = exoPlayer?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
        accumulateHeardTime(exoPlayer, overrideEndPosMs = endDur.takeIf { it > 0L })
        isPlayerCurrentlyPlaying = false
        flushHistory("done")
        if (_state.value.sleepEndOfTrack) {
            cancelSleepTimer()
            exoPlayer?.pause()
            releaseTransitionLocks()
            return
        }
        if (_state.value.repeatMode == RepeatMode.One) {
            // Reset fresh play session metadata so EVERY single repeat loop counts accurately in stats!
            trackStartedWallMs = System.currentTimeMillis()
            trackHeardMs = 0L
            currentHistoryRowId = null
            lastHistoryCheckpointMs = 0L
            scrobbledCurrent = false
            lastTickWallMs = trackStartedWallMs
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            lastTickPlayerPosMs = 0L
            seekTo(0L)
            exoPlayer?.play()
            releaseTransitionLocks()
        } else {
            skipNextInternal(fromTrackEnd = true)
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                val now = System.currentTimeMillis()
                if (p != null && !isLoadingNewTrack) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    val st = _state.value

                    // Self-healing state guard: Play spinner can NEVER stay stuck once ExoPlayer is ready or idle!
                    if (st.isBuffering) {
                        val pState = p.playbackState
                        if (pState == Player.STATE_READY) {
                            _state.update { it.copy(isBuffering = false, isPlaying = p.isPlaying) }
                        } else if (pState == Player.STATE_IDLE && playJob?.isActive != true && pendingSkipJob?.isActive != true) {
                            _state.update { it.copy(isBuffering = false, isPlaying = false) }
                        }
                    }

                    if (p.isPlaying) {
                        if (!isPlayerCurrentlyPlaying) {
                            isPlayerCurrentlyPlaying = true
                            lastTickElapsedMs = SystemClock.elapsedRealtime()
                            lastTickPlayerPosMs = pos
                        } else {
                            accumulateHeardTime(p)
                        }
                        if (trackHeardMs >= 10_000L && now - lastHistoryCheckpointMs >= 15_000L) {
                            checkpointHistory("playing")
                        }
                        if (now - lastResumeSaveMs >= 20_000L) {
                            lastResumeSaveMs = now
                            saveResumeSnapshot()
                        }
                        if (now - lastJamTickMs >= 4_000L && st.currentTrack != null) {
                            lastJamTickMs = now
                            jamTickSender?.invoke(st.currentTrack.id, pos, true)
                        }
                        // Refresh next track's stream URL ~35s before current song ends while CPU & Wi-Fi are active!
                        if (!nextPrefetchRefreshed && dur > 45_000L && (dur - pos) in 5_000L..38_000L) {
                            nextPrefetchRefreshed = true
                            scheduleNextTrackPrefetch(immediate = true)
                        }
                        val curTrack = st.currentTrack
                        if (!scrobbledCurrent && curTrack != null && MusicDatabase.countsAsPlay(trackHeardMs, dur)) {
                            scrobbledCurrent = true
                            checkpointHistory("counted")
                            if (!currentSettings.offlineMode) {
                                val startedSec = trackStartedWallMs / 1000L
                                launch { scrobbler.scrobble(curTrack, startedSec, currentSettings) }
                            }
                        }
                    } else {
                        lastTickWallMs = now
                        lastTickElapsedMs = SystemClock.elapsedRealtime()
                        lastTickPlayerPosMs = pos
                    }

                    // A-B Repeat Loop
                    if (st.loopAMs != null && st.loopBMs != null && p.isPlaying && pos >= st.loopBMs) {
                        p.seekTo(st.loopAMs)
                    }

                    // SponsorBlock auto-skip
                    if (currentSettings.sponsorBlockEnabled && p.isPlaying) {
                        val posSec = pos / 1000.0
                        val seg = st.sponsorSegments.firstOrNull { posSec >= it.startSec && posSec < it.endSec - 0.3 }
                        if (seg != null) {
                            p.seekTo((seg.endSec * 1000.0).toLong())
                        }
                    }

                    // Crossfade smooth ramp before track ends (never bypass "End of Track" sleep timer or dead-end queues!)
                    val cfMs = currentSettings.crossfadeSec * 1000L
                    var volumeMul = 1.0f
                    val canAdvanceNext = st.currentIndex + 1 < st.queue.size ||
                        st.repeatMode == RepeatMode.All ||
                        (currentSettings.autoplayRadio && !currentSettings.offlineMode && st.currentTrack?.localUri == null)
                    if (cfMs > 0L && dur > cfMs + 4000L && p.isPlaying && st.repeatMode != RepeatMode.One && !st.sleepEndOfTrack && canAdvanceNext) {
                        val remaining = dur - pos
                        if (remaining in 1..cfMs) {
                            volumeMul = (remaining.toFloat() / cfMs).coerceIn(0.05f, 1.0f)
                            if (remaining <= 450L && !crossfadeTriggered) {
                                crossfadeTriggered = true
                                skipNextInternal(fromTrackEnd = true)
                            }
                        } else if (pos < min(cfMs / 2L, 2000L)) {
                            volumeMul = (pos.toFloat() / min(cfMs / 2L, 2000L).coerceAtLeast(1L)).coerceIn(0.15f, 1.0f)
                        }
                    }

                    // Sleep timer countdown + gentle 5s fade-out
                    var sleepRemSec: Int? = st.sleepRemainingSec
                    st.sleepTimerEndMs?.let { endMs ->
                        val remMs = endMs - now
                        if (remMs <= 0L) {
                            p.pause()
                            cancelSleepTimer()
                            sleepRemSec = null
                        } else {
                            sleepRemSec = (remMs / 1000L).toInt()
                            if (remMs < 5000L) {
                                volumeMul = min(volumeMul, (remMs / 5000f).coerceIn(0.05f, 1f))
                            }
                        }
                    }

                    p.volume = (baseGain * volumeMul).coerceIn(0.02f, 1.0f)
                    _positionMs.value = pos
                    if (dur != st.durationMs || sleepRemSec != st.sleepRemainingSec) {
                        _state.update { it.copy(durationMs = dur, sleepRemainingSec = sleepRemSec) }
                    }
                }
                delay(if (exoPlayer?.isPlaying == true) 33L else 250L)
            }
        }
    }

    companion object {
        private const val TAG = "DMusicPlayer"
        private val RADIO_SPAM_WORDS = setOf(
            "dj", "koplo", "remix", "jedag", "jedug", "karaoke", "cover",
            "nightcore", "slowed", "sped", "8d", "mashup", "parody", "tiktok",
            "dangdut", "bootleg", "lirik", "lyrics", "tutorial", "chord",
        )

        internal fun humanizeError(err: Throwable): String {
            val cause = generateSequence(err) { it.cause }.lastOrNull() ?: err
            val msg = (err.message ?: cause.message).orEmpty()
            return when {
                cause is UnknownHostException || msg.contains("Unable to resolve host", ignoreCase = true) ->
                    "Gagal menjangkau server musik (DNS terputus sementara). Ketuk Coba Lagi."
                cause is SocketTimeoutException || msg.contains("timeout", ignoreCase = true) ->
                    "Koneksi server melambat. Ketuk Coba Lagi."
                err is PlayerRefusedException -> when {
                    err.status.equals("LOGIN_REQUIRED", ignoreCase = true) ->
                        "Lagu ini butuh akun Google (batas usia atau verifikasi). Masuk di Setelan."
                    else -> "Lagu tidak tersedia di wilayah ini (${err.status})."
                }
                else -> "Gagal memutar lagu. Ketuk Coba Lagi."
            }
        }

        internal fun pickPreferredVideoQualityIndex(
            qualities: List<StreamResolverClient.VideoQualityOption>,
            preferredHeight: Int,
        ): Int {
            if (qualities.isEmpty()) return 0
            if (preferredHeight <= 0) {
                return qualities.indexOfFirst { it.isAuto }.takeIf { it >= 0 } ?: 0
            }
            val exact = qualities.indexOfFirst { !it.isAuto && it.height == preferredHeight }
            if (exact >= 0) return exact
            val closestUnder = qualities.withIndex()
                .filter { !it.value.isAuto && it.value.height <= preferredHeight }
                .maxByOrNull { it.value.height }?.index
            return closestUnder ?: qualities.indexOfFirst { !it.isAuto }.takeIf { it >= 0 } ?: 0
        }

        internal fun weaveRecommendationsIntoQueue(
            upcoming: List<Track>,
            recommendations: List<Track>,
            interval: Int = 2,
        ): List<Track> {
            if (recommendations.isEmpty()) return upcoming
            if (upcoming.isEmpty()) return recommendations
            val out = ArrayList<Track>(upcoming.size + recommendations.size)
            var recIdx = 0
            upcoming.forEachIndexed { idx, track ->
                out.add(track)
                if ((idx + 1) % interval == 0 && recIdx < recommendations.size) {
                    out.add(recommendations[recIdx++])
                }
            }
            while (recIdx < recommendations.size && out.size < upcoming.size + 4) {
                out.add(recommendations[recIdx++])
            }
            return out
        }

        internal fun buildSmartRadioCandidates(
            seed: Track,
            radioTracks: List<Track>,
            relatedTracks: List<Track>,
            taste: TasteProfile,
            likedIds: Set<String>,
            excludeIds: Set<String>,
            hideExplicit: Boolean,
            limit: Int = 20,
        ): List<Track> {
            val seedTokens = MusicRepository.normalizeSearchText("${seed.title} ${seed.artistLine}").split(' ').toSet()
            val seedIsVariant = seedTokens.any { it in RADIO_SPAM_WORDS }
            val seedArtistNorm = MusicRepository.normalizeSearchText(seed.artists.firstOrNull()?.name.orEmpty())

            val radioIdxById = HashMap<String, Int>()
            radioTracks.forEachIndexed { idx, t -> radioIdxById.putIfAbsent(t.id, idx) }
            val relatedIds = relatedTracks.map { it.id }.toSet()

            val pool = LinkedHashMap<String, Track>()
            radioTracks.forEach { pool.putIfAbsent(it.id, it) }
            relatedTracks.forEach { pool.putIfAbsent(it.id, it) }

            val neighborhoodArtists = pool.values
                .mapNotNull { it.artists.firstOrNull()?.name?.let(MusicRepository::normalizeSearchText)?.takeIf(String::isNotBlank) }
                .toSet()

            val matchingFavorites = taste.favoriteTracks
                .filter { fav ->
                    val ak = MusicRepository.normalizeSearchText(fav.artists.firstOrNull()?.name.orEmpty())
                    fav.id !in excludeIds && ak.isNotBlank() && ak in neighborhoodArtists
                }
                .take(4)
            matchingFavorites.forEach { pool.putIfAbsent(it.id, it) }

            fun isAllowed(t: Track): Boolean {
                if (t.id in excludeIds) return false
                if (hideExplicit && t.explicit) return false
                if (!seedIsVariant) {
                    val tokens = MusicRepository.normalizeSearchText("${t.title} ${t.artistLine}").split(' ').toSet()
                    if (tokens.any { it in RADIO_SPAM_WORDS }) return false
                    if (t.durationSec != null && t.durationSec in 1..75) return false
                }
                return true
            }

            var filtered = pool.values.filter(::isAllowed)
            if (filtered.isEmpty()) {
                filtered = pool.values.filter { it.id != seed.id && (!hideExplicit || !it.explicit) }
            }

            val scored = filtered
                .map { t ->
                    var s = 0.0
                    val artistLower = t.artists.firstOrNull()?.name?.trim()?.lowercase().orEmpty()
                    val artistNorm = MusicRepository.normalizeSearchText(artistLower)
                    val radioIdx = radioIdxById[t.id]

                    if (radioIdx != null) {
                        s += (28.0 - radioIdx * 0.75).coerceAtLeast(2.0)
                    }
                    if (t.id in relatedIds) {
                        s += if (radioIdx != null) 14.0 else 18.0
                    }

                    if (!t.video) s += 12.0

                    taste.artistAffinity[artistLower]?.let { aff ->
                        s += aff.coerceIn(-12.0, 22.0)
                    }
                    taste.trackAffinity[t.id]?.let { aff ->
                        s += aff.coerceIn(-15.0, 12.0)
                    }
                    if (t.id in likedIds) s += 10.0

                    if (artistNorm.isNotBlank() && artistNorm == seedArtistNorm) s += 4.0

                    t to s
                }
                .sortedByDescending { it.second }
                .map { it.first }

            return DitheredShuffle.spaceScoredRecommendations(
                ranked = scored,
                seedArtist = seed.artists.firstOrNull()?.name,
                maxPerArtist = 2,
            ).take(limit)
        }
    }
}

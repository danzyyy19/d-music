package com.aeri.music.core.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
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
import com.aeri.music.core.database.DanzyDatabase
import com.aeri.music.core.downloads.OfflineDownloadManager
import com.aeri.music.core.innertube.InnerTubePlayerClient
import com.aeri.music.core.innertube.SponsorSegment
import com.aeri.music.core.innertube.YtmRepository
import com.aeri.music.core.integrations.Scrobbler
import com.aeri.music.core.lyrics.LyricsParser
import com.aeri.music.core.lyrics.LyricsRepository
import com.aeri.music.core.model.AudioCodec
import com.aeri.music.core.model.LyricProvider
import com.aeri.music.core.model.LyricsBundle
import com.aeri.music.core.model.LyricsData
import com.aeri.music.core.model.ResolvedStream
import com.aeri.music.core.model.StreamOrigin
import com.aeri.music.core.model.Track
import com.aeri.music.core.vault.NotificationArtStyle
import com.aeri.music.core.vault.NotificationSubtitleMode
import com.aeri.music.core.vault.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import okhttp3.OkHttpClient
import java.io.File
import kotlin.math.min
import kotlin.math.pow

enum class RepeatMode { Off, All, One }

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val playbackSpeed: Float = 1.0f,
    val streamInfo: ResolvedStream? = null,
    val error: String? = null,
    val lyricsBundle: LyricsBundle = LyricsBundle(),
    val selectedLyricIndex: Int = 0,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val likedIds: Set<String> = emptySet(),
    // Advanced playback features
    val videoMode: Boolean = false,
    val videoLoading: Boolean = false,
    val videoAspectRatio: Float = 16f / 9f,
    val loopAMs: Long? = null,
    val loopBMs: Long? = null,
    val sleepTimerEndMs: Long? = null,
    val sleepEndOfTrack: Boolean = false,
    val sleepRemainingSec: Int? = null,
) {
    val activeLyrics: LyricsData?
        get() = lyricsBundle.sources.getOrNull(selectedLyricIndex) ?: lyricsBundle.sources.firstOrNull()
}

class PlayerController(
    private val context: Context,
    private val http: OkHttpClient,
    private val ytm: YtmRepository,
    private val lyricsRepo: LyricsRepository,
    private val db: DanzyDatabase,
    private val downloadManager: OfflineDownloadManager,
    private val scrobbler: Scrobbler,
    private val eqProcessor: TenBandEqAudioProcessor,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var exoPlayer: ExoPlayer? = null
    private var controller: MediaController? = null
    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var tickerJob: Job? = null

    @Volatile
    private var currentSettings: UserSettings = UserSettings()
    private var baseGain: Float = 1.0f

    // Listening history & scrobble tracking for active track
    private var trackStartedWallMs: Long = 0L
    private var trackHeardMs: Long = 0L
    private var lastTickWallMs: Long = 0L
    private var currentHistoryRowId: Long? = null
    private var lastHistoryCheckpointMs: Long = 0L
    private var scrobbledCurrent: Boolean = false
    private var crossfadeTriggered: Boolean = false

    // Multi-candidate video waterfall state so a single video stream error never bounces back to audio!
    private var videoCandidates: List<InnerTubePlayerClient.VideoStreamUrl> = emptyList()
    private var videoCandidateIndex: Int = 0
    private var videoResumePosMs: Long = 0L
    private var videoOffsetMs: Long = 0L
    private var videoWasPlaying: Boolean = true

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /**
     * High-frequency 30Hz playback position stream decoupled from [state] so scrolling Settings/Home/Browse
     * never triggers 30fps root recompositions while music is playing!
     */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _notificationMetadata = MutableStateFlow<MediaMetadata?>(null)
    val notificationMetadata: StateFlow<MediaMetadata?> = _notificationMetadata.asStateFlow()
    private var notifMetaJob: Job? = null

    private val _events = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 12)
    val events: SharedFlow<Pair<String, Boolean>> = _events.asSharedFlow()
    private var smartRadioJob: Job? = null

    fun getExoPlayer(): ExoPlayer? = exoPlayer

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            lastTickWallMs = System.currentTimeMillis()
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying && trackHeardMs >= 10_000L) {
                checkpointHistory("paused")
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio in 0.4f..2.6f) {
                    _state.update { it.copy(videoAspectRatio = ratio) }
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val dur = exoPlayer?.duration?.takeIf { it > 0 } ?: _state.value.durationMs
            _state.update { it.copy(isBuffering = buffering, durationMs = dur) }
            if (playbackState == Player.STATE_ENDED) {
                onTrackEnded()
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPlayerError(error: PlaybackException) {
            val st = _state.value
            val cur = st.currentTrack

            // CRITICAL FIX: if Video mode hits an error on candidate N, seamlessly try candidate N+1
            // instead of letting VisionOs audio fallback silently bounce back to audio!
            if (st.videoMode && cur != null) {
                val nextIdx = videoCandidateIndex + 1
                if (nextIdx < videoCandidates.size) {
                    videoCandidateIndex = nextIdx
                    loadVideoCandidate(cur, videoCandidates[nextIdx], videoResumePosMs, videoWasPlaying)
                    return
                }
                // All video candidates exhausted -> restore audio cleanly at same position & show clear message
                videoCandidates = emptyList()
                _state.update {
                    it.copy(
                        videoMode = false,
                        videoLoading = false,
                        error = "Video tidak dapat diputar untuk lagu ini (${error.errorCodeName})",
                    )
                }
                playTrackAt(st.currentIndex, startAtMs = videoResumePosMs, autoPlay = videoWasPlaying)
                return
            }

            val origin = st.streamInfo?.origin
            if (cur != null && origin == StreamOrigin.VisionOs) {
                ytm.markVisionOsFileCutoff()
                playTrackAt(st.currentIndex, forceReload = true)
            } else {
                _state.update { it.copy(isBuffering = false, error = error.localizedMessage ?: "Playback failed") }
            }
        }
    }

    fun shouldStopOnTaskRemoved(): Boolean = currentSettings.stopOnAppClose

    fun flushHistoryNow() = flushHistory("quit", synchronous = true)

    fun updateSettings(settings: UserSettings) {
        val prev = currentSettings
        currentSettings = settings
        exoPlayer?.skipSilenceEnabled = settings.skipSilence
        eqProcessor.update(settings.eqEnabled, settings.eqBandsDb, settings.hifiEnhancer)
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
    }

    fun ensureServiceStarted() {
        if (controller != null || exoPlayer != null) return
        scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, AeriPlaybackService::class.java))
                controller = MediaController.Builder(context, token).buildAsync().await()
            }
        }
    }

    internal fun attachPlayer(player: ExoPlayer) {
        exoPlayer?.removeListener(listener)
        exoPlayer = player
        player.addListener(listener)
        player.skipSilenceEnabled = currentSettings.skipSilence
        eqProcessor.update(currentSettings.eqEnabled, currentSettings.eqBandsDb, currentSettings.hifiEnhancer)
        startPositionTicker()
    }

    internal fun detachPlayer() {
        flushHistory("quit", synchronous = true)
        tickerJob?.cancel()
        exoPlayer?.removeListener(listener)
        exoPlayer = null
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track), startIndex: Int = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)) {
        ensureServiceStarted()
        flushHistory("changed")
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = startIndex,
                currentTrack = track,
                error = null,
                videoMode = false,
                loopAMs = null,
                loopBMs = null,
            )
        }
        playTrackAt(startIndex)
        if (queue.size <= 1 && currentSettings.autoplayRadio && !currentSettings.offlineMode) {
            fetchSmartAutoplayFor(track)
        }
    }

    /**
     * Spotify-inspired Smart Autoplay engine:
     * Blends YouTube Music's contextual radio for the current song with the user's local Listening DNA
     * (favorite artists, most-played tracks, liked tracks) while filtering out recently played songs
     * and avoiding remixes/covers when the current song is an original studio track.
     */
    private fun fetchSmartAutoplayFor(seed: Track) {
        smartRadioJob?.cancel()
        smartRadioJob = scope.launch(Dispatchers.IO) {
            val radioTracks = runCatching { ytm.radio(seed.id, limit = 30) }.getOrDefault(emptyList())
            val stats = runCatching { db.getListeningStats() }.getOrNull()
            val curState = _state.value
            val existingIds = curState.queue.map { it.id }.toSet()
            val recentIds = stats?.recent?.take(15)?.map { it.track.id }?.toSet().orEmpty()
            val excludeIds = existingIds + recentIds + seed.id

            val favoriteArtistNames = stats?.topArtists?.map { it.name.lowercase() }?.toSet().orEmpty()
            val seedArtist = seed.artists.firstOrNull()?.name?.lowercase().orEmpty()
            val likedIds = curState.likedIds

            val filteredRadio = radioTracks
                .distinctBy { it.id }
                .filter { it.id !in excludeIds }
                .sortedByDescending { t ->
                    var score = 0.0
                    val artistLower = t.artists.firstOrNull()?.name?.lowercase().orEmpty()
                    if (!t.video) score += 10.0
                    if (artistLower in favoriteArtistNames) score += 14.0
                    if (artistLower == seedArtist) score += 6.0
                    if (t.id in likedIds) score += 8.0
                    score
                }

            // Gently weave 1-2 personal favorite tracks from Listening DNA into the flow
            val familiarFavorites = stats?.topSongs
                ?.mapNotNull { it.track }
                ?.filter { it.id !in excludeIds && filteredRadio.none { r -> r.id == it.id } }
                ?.take(3)
                .orEmpty()

            val blended = mutableListOf<Track>()
            val radioIter = filteredRadio.iterator()
            val favIter = familiarFavorites.iterator()
            var step = 0
            while (radioIter.hasNext() && blended.size < 20) {
                if (step > 0 && step % 4 == 0 && favIter.hasNext()) {
                    blended.add(favIter.next())
                }
                blended.add(radioIter.next())
                step++
            }
            if (blended.isEmpty()) return@launch

            _state.update { st ->
                if (st.currentTrack?.id == seed.id) {
                    val fresh = blended.filter { cand -> st.queue.none { it.id == cand.id } }
                    if (fresh.isNotEmpty()) st.copy(queue = st.queue + fresh) else st
                } else st
            }
        }
    }

    fun playQueueIndex(index: Int) {
        val q = _state.value.queue
        if (index in q.indices) {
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

    fun removeFromQueue(index: Int) {
        _state.update { st ->
            if (index !in st.queue.indices || index == st.currentIndex) return@update st
            val nextQueue = st.queue.toMutableList().apply { removeAt(index) }
            val nextIdx = if (index < st.currentIndex) st.currentIndex - 1 else st.currentIndex
            st.copy(queue = nextQueue, currentIndex = nextIdx)
        }
    }

    fun clearUpcomingQueue() {
        _state.update { st ->
            val cur = st.currentTrack ?: return@update st
            st.copy(queue = listOf(cur), currentIndex = 0)
        }
        _events.tryEmit("Antrean berikutnya dibersihkan" to false)
    }

    fun togglePlayPause() {
        val p = exoPlayer ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        exoPlayer?.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun skipNext() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val next = when {
            st.shuffle && st.queue.size > 1 -> (st.queue.indices - st.currentIndex).random()
            st.currentIndex + 1 < st.queue.size -> st.currentIndex + 1
            st.repeatMode == RepeatMode.All -> 0
            else -> return
        }
        flushHistory("changed")
        playTrackAt(next)
    }

    fun skipPrevious() {
        val st = _state.value
        if (st.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        if (st.currentIndex > 0) {
            flushHistory("changed")
            playTrackAt(st.currentIndex - 1)
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() = _state.update { it.copy(shuffle = !it.shuffle) }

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
        exoPlayer?.playbackParameters = PlaybackParameters(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    // ------------------------------------------------------------------ A-B Repeat Loop

    fun tapAbLoop() {
        val st = _state.value
        val pos = st.positionMs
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

    // ------------------------------------------------------------------ Music Video Toggle

    @OptIn(UnstableApi::class)
    fun toggleVideoMode() {
        val st = _state.value
        val track = st.currentTrack ?: return
        val player = exoPlayer ?: return
        val resumePos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.isPlaying || player.playWhenReady

        if (st.videoMode) {
            val audioPos = (resumePos - videoOffsetMs).coerceAtLeast(0L)
            videoCandidates = emptyList()
            videoOffsetMs = 0L
            _state.update { it.copy(videoMode = false, videoLoading = false) }
            playTrackAt(st.currentIndex, startAtMs = audioPos, autoPlay = wasPlaying)
            return
        }

        if (currentSettings.offlineMode) {
            _state.update { it.copy(error = "Matikan Mode Offline untuk memutar Video") }
            return
        }

        videoResumePosMs = resumePos
        videoWasPlaying = wasPlaying
        _state.update { it.copy(videoLoading = true, error = null) }
        scope.launch {
            val resolved = ytm.resolveVideoCandidates(track, maxHeight = 720)
            if (resolved == null) {
                _state.update {
                    it.copy(
                        videoLoading = false,
                        error = "Video musik official tidak tersedia untuk lagu ini",
                    )
                }
                return@launch
            }
            val (officialMv, candidates) = resolved
            videoOffsetMs = officialMv.offsetMs
            videoCandidates = candidates
            videoCandidateIndex = 0
            val targetPos = (resumePos + officialMv.offsetMs).coerceAtLeast(0L)
            loadVideoCandidate(track, candidates[0], targetPos, wasPlaying)
        }
    }

    @OptIn(UnstableApi::class)
    private fun loadVideoCandidate(
        track: Track,
        video: InnerTubePlayerClient.VideoStreamUrl,
        resumePos: Long,
        wasPlaying: Boolean,
    ) {
        val player = exoPlayer ?: return
        val meta = buildMeta(track)
        val videoDs = OkHttpDataSource.Factory(http).setUserAgent(video.userAgent)

        val mediaSource = when {
            video.isHls -> {
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(video.url)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .setMediaMetadata(meta)
                    .build()
                HlsMediaSource.Factory(videoDs).createMediaSource(item)
            }
            video.isMuxed -> {
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(video.url)
                    .setMediaMetadata(meta)
                    .build()
                ProgressiveMediaSource.Factory(videoDs).createMediaSource(item)
            }
            else -> {
                // Prefer same-client paired AAC audio so URLs share client/UA/expiry cleanly!
                val pairedUrl = video.pairedAudioUrl
                val audioSource = if (!pairedUrl.isNullOrBlank()) {
                    val item = MediaItem.Builder().setUri(pairedUrl).setMediaMetadata(meta).build()
                    ProgressiveMediaSource.Factory(videoDs).createMediaSource(item)
                } else {
                    val stStream = _state.value.streamInfo
                    if (stStream != null && stStream.origin == StreamOrigin.Local) {
                        val item = MediaItem.Builder().setUri(Uri.fromFile(File(stStream.url))).setMediaMetadata(meta).build()
                        ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item)
                    } else if (stStream != null) {
                        val audioDs = OkHttpDataSource.Factory(http).setUserAgent(stStream.userAgent)
                        val item = MediaItem.Builder().setUri(stStream.url).setMediaMetadata(meta).build()
                        ProgressiveMediaSource.Factory(audioDs).createMediaSource(item)
                    } else null
                }
                val videoItem = MediaItem.Builder().setUri(video.url).setMediaMetadata(meta).build()
                val videoSource = ProgressiveMediaSource.Factory(videoDs).createMediaSource(videoItem)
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

        _state.update { it.copy(videoMode = true, videoLoading = false, videoAspectRatio = aspect, error = null) }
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
        _events.tryEmit((if (nowLiked) "Ditambahkan ke Favorit" else "Dihapus dari Favorit") to false)
        scope.launch {
            runCatching { ytm.likeTrack(track.id, nowLiked) }
        }
    }

    @OptIn(UnstableApi::class)
    private fun playTrackAt(
        index: Int,
        forceReload: Boolean = false,
        startAtMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        val queue = _state.value.queue
        val track = queue.getOrNull(index) ?: return

        // Smart Autoplay queue top-up when nearing the end of the queue
        if (currentSettings.autoplayRadio && !currentSettings.offlineMode && queue.size - 1 - index <= 2) {
            fetchSmartAutoplayFor(track)
        }

        playJob?.cancel()
        lyricsJob?.cancel()

        trackStartedWallMs = System.currentTimeMillis()
        trackHeardMs = 0L
        lastTickWallMs = trackStartedWallMs
        currentHistoryRowId = null
        lastHistoryCheckpointMs = 0L
        scrobbledCurrent = false
        crossfadeTriggered = false

        _positionMs.value = startAtMs
        _state.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
                isBuffering = true,
                positionMs = startAtMs,
                durationMs = (track.durationSec ?: 0) * 1000L,
                error = null,
                videoMode = false,
                videoLoading = false,
                loopAMs = null,
                loopBMs = null,
                lyricsBundle = LyricsBundle(loading = true),
                selectedLyricIndex = 0,
                sponsorSegments = emptyList(),
            )
        }

        playJob = scope.launch {
            var waits = 0
            while (exoPlayer == null && waits < 30) {
                ensureServiceStarted()
                delay(100)
                waits++
            }
            val player = exoPlayer ?: run {
                _state.update { it.copy(isBuffering = false, error = "Audio service unavailable") }
                return@launch
            }

            // 1. Check offline downloaded file first!
            val offline = if (!forceReload) downloadManager.getDownloadedFile(track.id) else null
            if (offline != null) {
                val meta = buildMeta(track)
                val item = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(Uri.fromFile(File(offline.audioPath)))
                    .setMediaMetadata(meta)
                    .build()
                val source = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context)).createMediaSource(item)
                player.setMediaSource(source)
                if (startAtMs > 0) player.seekTo(startAtMs)
                player.prepare()
                player.playWhenReady = autoPlay
                applyNormalization(null)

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

                // Load saved rich offline karaoke lyrics (.lyrics.json) or .lrc sidecar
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
                launch { scrobbler.updateNowPlaying(track, currentSettings) }
                return@launch
            }

            if (currentSettings.offlineMode) {
                _state.update { it.copy(isBuffering = false, error = "Offline Mode active — download this song first to play offline") }
                return@launch
            }

            // 2. Fetch SponsorBlock in background
            if (currentSettings.sponsorBlockEnabled) {
                launch {
                    val segs = ytm.sponsorBlockSegments(track.id)
                    _state.update { st -> if (st.currentTrack?.id == track.id) st.copy(sponsorSegments = segs) else st }
                }
            }

            // 3. Resolve online stream via ytm-rs waterfall
            val resolved = runCatching {
                ytm.resolveStream(track.id, highQualityPremium = currentSettings.highQualityPremium)
            }.getOrElse { err ->
                _state.update { it.copy(isBuffering = false, error = err.message ?: "Failed to resolve audio stream") }
                return@launch
            }

            val itemBuilder = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(resolved.url)
                .setMediaMetadata(buildMeta(track))
            if (resolved.isHls) {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            val mediaItem = itemBuilder.build()

            val dsFactory = OkHttpDataSource.Factory(http).setUserAgent(resolved.userAgent)
            val source = if (resolved.isHls) {
                HlsMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
            } else {
                ProgressiveMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
            }

            player.setMediaSource(source)
            if (startAtMs > 0) player.seekTo(startAtMs)
            player.prepare()
            player.playWhenReady = autoPlay
            applyNormalization(resolved.loudnessDb)

            val durMs = resolved.durationMs.takeIf { it > 0 } ?: (track.durationSec ?: 0) * 1000L
            _state.update { it.copy(streamInfo = resolved, durationMs = durMs) }
            refreshNotificationMetadata()

            fetchLyricsFor(track, durMs.toInt())
            launch { scrobbler.updateNowPlaying(track, currentSettings) }
        }
    }

    private fun buildMeta(track: Track): MediaMetadata {
        val artistText = formatNotificationSubtitle(track)
        return MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(artistText)
            .setAlbumTitle(track.album?.name)
            .setArtworkUri(track.bestThumbUrl(544)?.let(Uri::parse))
            .build()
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
        notifMetaJob?.cancel()
        notifMetaJob = scope.launch {
            val builder = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(subtitle)
                .setAlbumTitle(track.album?.name)
            if (style == NotificationArtStyle.Original) {
                builder.setArtworkUri(track.bestThumbUrl(544)?.let(Uri::parse))
            } else {
                val png = NotificationArtworkStyler.renderStyledArtworkPng(
                    context = context,
                    artworkUrl = track.bestThumbUrl(544),
                    style = style,
                )
                if (png != null) {
                    builder.setArtworkData(png, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                } else {
                    builder.setArtworkUri(track.bestThumbUrl(544)?.let(Uri::parse))
                }
            }
            if (_state.value.currentTrack?.id == track.id) {
                _notificationMetadata.value = builder.build()
            }
        }
    }

    private fun fetchLyricsFor(track: Track, durationMs: Int) {
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            val bundle = lyricsRepo.fetchAll(track, durationMs)
            if (_state.value.currentTrack?.id != track.id) return@launch
            _state.update { it.copy(lyricsBundle = bundle, selectedLyricIndex = 0) }
            if (downloadManager.isDownloaded(track.id)) {
                bundle.sources.firstOrNull()?.let { downloadManager.saveOfflineLyrics(track.id, it) }
            }
            refreshLyricsExtras()
        }
    }

    private fun refreshLyricsExtras() {
        val active = _state.value.activeLyrics ?: return
        val trackId = _state.value.currentTrack?.id ?: return
        val idx = _state.value.selectedLyricIndex
        val settings = currentSettings
        if (!settings.showRomanization && !settings.showTranslation) return

        scope.launch {
            val enriched = lyricsRepo.enrichWithExtras(
                lyrics = active,
                wantRomanization = settings.showRomanization,
                wantTranslation = settings.showTranslation,
                targetLang = settings.translationTargetLang,
            )
            _state.update { st ->
                if (st.currentTrack?.id != trackId) return@update st
                val updatedList = st.lyricsBundle.sources.toMutableList()
                if (idx in updatedList.indices) {
                    updatedList[idx] = enriched
                }
                st.copy(lyricsBundle = st.lyricsBundle.copy(sources = updatedList))
            }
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
        flushHistory("done")
        if (_state.value.sleepEndOfTrack) {
            cancelSleepTimer()
            exoPlayer?.pause()
            return
        }
        if (_state.value.repeatMode == RepeatMode.One) {
            seekTo(0L)
            exoPlayer?.play()
        } else {
            skipNext()
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                val now = System.currentTimeMillis()
                if (p != null) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    val st = _state.value

                    // Accumulate heard time, checkpoint SQLite history every 15s & check scrobble threshold
                    if (p.isPlaying) {
                        val dt = (now - lastTickWallMs).coerceIn(0L, 500L)
                        trackHeardMs += dt
                        if (trackHeardMs >= 10_000L && now - lastHistoryCheckpointMs >= 15_000L) {
                            checkpointHistory("playing")
                        }
                        val curTrack = st.currentTrack
                        if (!scrobbledCurrent && curTrack != null && DanzyDatabase.countsAsPlay(trackHeardMs, dur)) {
                            scrobbledCurrent = true
                            checkpointHistory("counted")
                            val startedSec = trackStartedWallMs / 1000L
                            launch { scrobbler.scrobble(curTrack, startedSec, currentSettings) }
                        }
                    }
                    lastTickWallMs = now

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

                    // Crossfade smooth ramp before track ends
                    val cfMs = currentSettings.crossfadeSec * 1000L
                    var volumeMul = 1.0f
                    if (cfMs > 0L && dur > cfMs + 4000L && p.isPlaying && st.repeatMode != RepeatMode.One) {
                        val remaining = dur - pos
                        if (remaining in 1..cfMs) {
                            volumeMul = (remaining.toFloat() / cfMs).coerceIn(0.05f, 1.0f)
                            if (remaining <= 450L && !crossfadeTriggered) {
                                crossfadeTriggered = true
                                skipNext()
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
}

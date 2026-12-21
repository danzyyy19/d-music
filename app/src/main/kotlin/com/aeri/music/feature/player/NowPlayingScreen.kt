package com.aeri.music.feature.player

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import com.aeri.music.R
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.StateFlow
import com.aeri.music.core.designsystem.AeriAnimatedBackdrop
import com.aeri.music.core.designsystem.CoverFrameStyle
import com.aeri.music.core.designsystem.CoverShape
import com.aeri.music.core.designsystem.DanzyMusicVisualizer
import com.aeri.music.core.designsystem.DanzyWaveSeekbar
import com.aeri.music.core.designsystem.LocalAeriVisuals
import com.aeri.music.core.designsystem.LocalDanzyStrings
import com.aeri.music.core.downloads.DownloadTaskState
import com.aeri.music.core.player.PlaybackUiState
import com.aeri.music.core.player.RepeatMode as DanzyRepeatMode
import com.aeri.music.core.player.TenBandEqAudioProcessor
import com.aeri.music.core.vault.LyricDisplayMode
import com.aeri.music.core.vault.SeekbarWaveStyle
import com.aeri.music.core.vault.UserSettings
import com.aeri.music.core.vault.VisualizerStyle
import java.util.Calendar

enum class NowPlayingTab(val label: String) {
    Player("Player"),
    Lyrics("Lyrics"),
    Queue("Up Next"),
}

@Composable
fun FloatingMiniPlayer(
    state: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val visuals = LocalAeriVisuals.current
    val radius = visuals.preset.panelRadiusDp.coerceIn(12f, 22f).dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .shadow(18.dp, RoundedCornerShape(radius))
            .clip(RoundedCornerShape(radius))
            .border(
                width = 0.9.dp,
                color = visuals.accent.copy(alpha = visuals.preset.borderAlpha.coerceIn(0.10f, 0.35f)),
                shape = RoundedCornerShape(radius),
            )
            .clickable(onClick = onOpenNowPlaying),
        color = visuals.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(radius),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                visuals.accent.copy(alpha = 0.24f),
                                (visuals.preset.secondaryGlowColor ?: visuals.albumColors.secondary).copy(alpha = 0.14f),
                                Color.Transparent,
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = track.bestThumbUrl(160),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(if (visuals.preset.coverShape == CoverShape.Record) CircleShape else RoundedCornerShape(visuals.preset.thumbRadiusDp.coerceIn(6f, 14f).dp))
                        .background(visuals.text.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artistLine, color = visuals.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (state.isBuffering) {
                    CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.padding(10.dp).size(22.dp))
                } else {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = visuals.text,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Rounded.SkipNext, "Next", tint = visuals.text.copy(alpha = 0.88f), modifier = Modifier.size(26.dp))
                }
            }
            MiniPlayerProgressBar(
                positionMsFlow = positionMsFlow,
                durationMs = state.durationMs,
                accent = visuals.accent,
                trackColor = visuals.text.copy(alpha = 0.12f),
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    accent: Color,
    trackColor: Color,
) {
    val posMs by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) (posMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(2.5.dp),
        color = accent,
        trackColor = trackColor,
    )
}

@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    settings: UserSettings,
    exoPlayer: ExoPlayer?,
    isDownloaded: Boolean,
    downloadTask: DownloadTaskState?,
    onClose: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleVideoMode: () -> Unit,
    onDownloadCurrent: () -> Unit,
    onTapAbLoop: () -> Unit,
    onSetSleepDuration: (Int, Int) -> Unit,
    onSetSleepUntilClock: (Int, Int) -> Unit,
    onSetSleepEndOfTrack: () -> Unit,
    onCancelSleep: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (String, List<Float>) -> Unit,
    onCycleSeekbarStyle: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearUpcomingQueue: () -> Unit = {},
    onSelectLyricSource: (Int) -> Unit,
    onChangeLyricMode: (LyricDisplayMode) -> Unit,
    onToggleRomanization: () -> Unit,
    onToggleTranslation: () -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onCycleLyricFont: () -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val track = state.currentTrack ?: return
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(NowPlayingTab.Player) }
    var fullscreenKaraoke by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLangPickerDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        AeriAnimatedBackdrop(
            preset = visuals.preset,
            albumColors = visuals.albumColors,
            artworkUrl = track.bestThumbUrl(720),
            animate = settings.animatedBackdrop,
            isNowPlaying = true,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Hide header completely during Full-Screen Immersive Karaoke!
            if (!(activeTab == NowPlayingTab.Lyrics && fullscreenKaraoke)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Minimize", tint = Color.White, modifier = Modifier.size(30.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.12f),
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            NowPlayingTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                                        .clickable {
                                            activeTab = tab
                                            if (tab != NowPlayingTab.Lyrics) fullscreenKaraoke = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = tab.label,
                                        color = Color.White.copy(alpha = if (selected) 1f else 0.65f),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    IconButton(onClick = onOpenThemePicker) {
                        Icon(Icons.Rounded.Palette, "Themes", tint = Color.White, modifier = Modifier.size(23.dp))
                    }
                }
            }

            if (activeTab != NowPlayingTab.Player && !(activeTab == NowPlayingTab.Lyrics && fullscreenKaraoke)) {
                val miniProgress = if (state.durationMs > 0L) (livePositionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = track.bestThumbUrl(160),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artistLine, color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = "${formatMs(livePositionMs)} / ${formatMs(state.durationMs)}",
                            color = Color.White.copy(alpha = 0.52f),
                            fontSize = 11.sp,
                        )
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                    }
                    // Slim interactive mini progress bar directly under album thumbnail header!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .pointerInput(state.durationMs) {
                                detectTapGestures { offset ->
                                    if (state.durationMs > 0L) {
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        onSeekTo((frac * state.durationMs).toLong())
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LinearProgressIndicator(
                            progress = { miniProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .clip(CircleShape),
                            color = visuals.accent,
                            trackColor = Color.White.copy(alpha = 0.16f),
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = activeTab,
                modifier = Modifier.weight(1f),
                label = "npTab",
            ) { tab ->
                when (tab) {
                    NowPlayingTab.Player -> PlayerMainPane(
                        state = state,
                        positionMs = livePositionMs,
                        settings = settings,
                        exoPlayer = exoPlayer,
                        isDownloaded = isDownloaded,
                        downloadTask = downloadTask,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onSkipPrev = onSkipPrev,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleLike = onToggleLike,
                        onSetSpeed = onSetSpeed,
                        onToggleVideoMode = onToggleVideoMode,
                        onDownloadCurrent = onDownloadCurrent,
                        onTapAbLoop = onTapAbLoop,
                        onCycleSeekbarStyle = onCycleSeekbarStyle,
                        onCycleVisualizerStyle = onCycleVisualizerStyle,
                        onOpenEq = { showEqDialog = true },
                        onOpenSleep = { showSleepDialog = true },
                        onOpenLyrics = { activeTab = NowPlayingTab.Lyrics },
                        onOpenQueue = { activeTab = NowPlayingTab.Queue },
                    )
                    NowPlayingTab.Lyrics -> KaraokeLyricsView(
                        bundle = state.lyricsBundle,
                        selectedSourceIndex = state.selectedLyricIndex,
                        positionMs = livePositionMs,
                        isPlaying = state.isPlaying,
                        fullscreenMode = fullscreenKaraoke,
                        settings = settings,
                        onToggleFullscreen = { fullscreenKaraoke = !fullscreenKaraoke },
                        onOpenThemePicker = onOpenThemePicker,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onSkipPrev = onSkipPrev,
                        onSeekTo = onSeekTo,
                        onSelectSource = onSelectLyricSource,
                        onChangeLyricMode = onChangeLyricMode,
                        onToggleRomanization = onToggleRomanization,
                        onToggleTranslation = onToggleTranslation,
                        onOpenTranslationLangPicker = { showLangPickerDialog = true },
                        onCycleLyricFont = onCycleLyricFont,
                        onAdjustOffsetMs = onAdjustLyricOffset,
                    )
                    NowPlayingTab.Queue -> QueuePane(
                        state = state,
                        onPlayQueueIndex = onPlayQueueIndex,
                        onRemoveQueueIndex = onRemoveQueueIndex,
                        onClearUpcomingQueue = onClearUpcomingQueue,
                    )
                }
            }
        }
    }

    if (showEqDialog) {
        EqualizerDialog(
            enabled = settings.eqEnabled,
            presetName = settings.eqPresetName,
            bands = settings.eqBandsDb,
            onToggleEnabled = onSetEqEnabled,
            onUpdateBands = onSetEqBands,
            onDismiss = { showEqDialog = false },
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            activeRemainingSec = state.sleepRemainingSec,
            endOfTrack = state.sleepEndOfTrack,
            onPickDuration = { h, m ->
                onSetSleepDuration(h, m)
                showSleepDialog = false
            },
            onPickClockTime = { h, m ->
                onSetSleepUntilClock(h, m)
                showSleepDialog = false
            },
            onPickEndOfTrack = {
                onSetSleepEndOfTrack()
                showSleepDialog = false
            },
            onCancelTimer = {
                onCancelSleep()
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (showLangPickerDialog) {
        com.aeri.music.feature.settings.TranslationLanguagePickerDialog(
            selectedCode = settings.translationTargetLang,
            onSelect = { code ->
                onSelectTranslationLang(code)
                if (!settings.showTranslation) onToggleTranslation()
                showLangPickerDialog = false
            },
            onDismiss = { showLangPickerDialog = false },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerMainPane(
    state: PlaybackUiState,
    positionMs: Long,
    settings: UserSettings,
    exoPlayer: ExoPlayer?,
    isDownloaded: Boolean,
    downloadTask: DownloadTaskState?,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleVideoMode: () -> Unit,
    onDownloadCurrent: () -> Unit,
    onTapAbLoop: () -> Unit,
    onCycleSeekbarStyle: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val preset = visuals.preset
    val track = state.currentTrack ?: return
    val isLiked = track.id in state.likedIds

    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val sliderPos = if (scrubbing) scrubValue else (positionMs.toFloat() / duration).coerceIn(0f, 1f)

    // Apple Music / Aeri style gentle scale down when paused
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )

    val spinTransition = rememberInfiniteTransition(label = "vinyl")
    val spinAngle by if (preset.coverShape == CoverShape.Record && state.isPlaying && !state.videoMode) {
        val secs = preset.coverSpinSecs.takeIf { it > 0f } ?: 24f
        spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween((secs * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "angle",
        )
    } else remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Sleek centered Song | Video segmented toggle + Quality pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Quality badge cleanly tucked at top-left
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.11f),
            ) {
                Text(
                    text = state.streamInfo?.qualityBadge ?: preset.name,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            // Song | Video toggle pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (state.videoMode) visuals.accent else Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = !state.videoLoading, onClick = onToggleVideoMode),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.videoLoading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 1.8.dp, modifier = Modifier.size(13.dp))
                    } else {
                        Icon(
                            if (state.videoMode) Icons.Rounded.MusicNote else Icons.Rounded.OndemandVideo,
                            null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        if (state.videoMode) "Audio" else "Video",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Artwork OR Live Music Video PlayerView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (state.videoMode && exoPlayer != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(state.videoAspectRatio.coerceIn(0.75f, 2.2f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            (LayoutInflater.from(ctx).inflate(R.layout.view_video_player, null) as PlayerView).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                player = exoPlayer
                            }
                        },
                        update = { pv ->
                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                        },
                        onRelease = { pv ->
                            pv.player = null
                        },
                    )
                    if (state.isBuffering || state.videoLoading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    }
                }
            } else {
                val frameStyle = preset.coverFrameStyle
                val isRecord = preset.coverShape == CoverShape.Record || frameStyle == CoverFrameStyle.VinylDisc
                val cornerDp = when (frameStyle) {
                    CoverFrameStyle.VinylDisc -> 999f
                    CoverFrameStyle.MaterialExpressive -> preset.coverRadiusDp.coerceIn(26f, 36f)
                    CoverFrameStyle.CinemaFrame -> preset.coverRadiusDp.coerceIn(6f, 12f)
                    CoverFrameStyle.FullBleedCard -> preset.coverRadiusDp.coerceIn(8f, 16f)
                    else -> preset.coverRadiusDp.coerceIn(12f, 28f)
                }
                val shape = if (isRecord) CircleShape else RoundedCornerShape(cornerDp.dp)
                val frameBorderModifier = when (frameStyle) {
                    CoverFrameStyle.GlassFrame -> Modifier
                        .border(1.5.dp, Color.White.copy(alpha = 0.34f), shape)
                        .background(Color.White.copy(alpha = 0.08f), shape)
                        .padding(8.dp)
                    CoverFrameStyle.NeonGlow -> Modifier
                        .border(2.2.dp, visuals.accent.copy(alpha = 0.85f), shape)
                        .padding(4.dp)
                    CoverFrameStyle.MaterialExpressive -> Modifier
                        .border(2.dp, visuals.accent.copy(alpha = 0.45f), shape)
                        .background(visuals.surfaceElevated.copy(alpha = 0.55f), shape)
                        .padding(10.dp)
                    CoverFrameStyle.CinemaFrame -> Modifier
                        .border(1.2.dp, Color.White.copy(alpha = 0.20f), shape)
                    CoverFrameStyle.FullBleedCard -> Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
                    else -> Modifier
                }
                val innerShape = if (isRecord) CircleShape else RoundedCornerShape((cornerDp - 4f).coerceAtLeast(6f).dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isRecord) 0.86f else 0.88f)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                            rotationZ = spinAngle
                        }
                        .shadow(
                            elevation = if (frameStyle == CoverFrameStyle.NeonGlow) 40.dp else 30.dp,
                            shape = shape,
                            ambientColor = visuals.accent,
                            spotColor = visuals.accent,
                        )
                        .clip(shape)
                        .then(frameBorderModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRecord) {
                        // Realistic spinning vinyl disc with concentric grooves & center artwork label!
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            Color(0xFF1E1E22),
                                            Color(0xFF0A0A0D),
                                            Color(0xFF1C1C22),
                                            Color(0xFF08080A),
                                        )
                                    )
                                )
                                .border(2.dp, visuals.accent.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(0.86f)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(0.74f)
                                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                            )
                            AsyncImage(
                                model = track.bestThumbUrl(720),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize(0.60f)
                                    .clip(CircleShape)
                                    .border(2.dp, visuals.accent.copy(alpha = 0.7f), CircleShape),
                            )
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0A0A0D))
                                    .border(2.5.dp, Color.White.copy(alpha = 0.42f), CircleShape),
                            )
                        }
                    } else {
                        AsyncImage(
                            model = track.bestThumbUrl(720),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(innerShape)
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                    }
                }
            }
        }

        // Live customizable audio wave visualizer!
        if (settings.visualizerStyle != VisualizerStyle.Off) {
            DanzyMusicVisualizer(
                style = settings.visualizerStyle,
                isPlaying = state.isPlaying,
                accent = visuals.accent,
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .clickable(onClick = onCycleVisualizerStyle),
            )
            Spacer(Modifier.height(4.dp))
        }

        // Error banner if stream / video reports an issue (never fails silently!)
        state.error?.let { errMsg ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF44161D).copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
            ) {
                Text(
                    text = errMsg,
                    color = Color(0xFFFFB4AB),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Song title, artist, download & like buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = track.artistLine,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onDownloadCurrent, enabled = !isDownloaded && downloadTask == null) {
                when {
                    downloadTask != null && !downloadTask.failed -> {
                        CircularProgressIndicator(
                            progress = { downloadTask.progress.coerceAtLeast(0.1f) },
                            color = visuals.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    isDownloaded -> {
                        Icon(Icons.Rounded.DownloadDone, "Downloaded", tint = Color(0xFF69F0AE), modifier = Modifier.size(24.dp))
                    }
                    else -> {
                        Icon(Icons.Rounded.Download, "Download offline", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                    }
                }
            }

            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) visuals.accent else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        state.error?.let { err ->
            Text(
                err,
                color = Color(0xFFFF8A80),
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
        }

        Spacer(Modifier.height(6.dp))

        // Custom Sleek / Wave / Waveform Seekbar (replaces chunky Material Slider!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            DanzyWaveSeekbar(
                progress = sliderPos,
                isPlaying = state.isPlaying,
                style = settings.seekbarStyle,
                accent = visuals.accent,
                onSeekPreview = {
                    scrubbing = true
                    scrubValue = it
                },
                onSeekCommit = {
                    scrubbing = false
                    onSeekTo((it * duration).toLong())
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shownMs = if (scrubbing) (scrubValue * duration).toLong() else positionMs
                Text(formatMs(shownMs), color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                if (state.loopAMs != null) {
                    val abLabel = if (state.loopBMs != null) {
                        "Loop ${formatMs(state.loopAMs)} → ${formatMs(state.loopBMs)}"
                    } else "Loop A: ${formatMs(state.loopAMs)}"
                    Text(abLabel, color = visuals.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(formatMs(state.durationMs), color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(6.dp))

        // Transport controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (state.shuffle) visuals.accent else Color.White.copy(alpha = 0.65f))
            }
            IconButton(onClick = onSkipPrev, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Surface(
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier
                    .size(68.dp)
                    .shadow(16.dp, CircleShape)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (state.repeatMode == DanzyRepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    tint = if (state.repeatMode != DanzyRepeatMode.Off) visuals.accent else Color.White.copy(alpha = 0.65f),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Properly padded edge-to-edge Quick Tools strip (never clipped on the left!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickActionChip(
                icon = Icons.Rounded.Lyrics,
                label = "Lyrics",
                highlight = state.lyricsBundle.sources.isNotEmpty(),
                onClick = onOpenLyrics,
            )
            QuickActionChip(
                icon = Icons.Rounded.Equalizer,
                label = if (settings.eqEnabled) "EQ: ${settings.eqPresetName}" else "10-Band EQ",
                highlight = settings.eqEnabled,
                onClick = onOpenEq,
            )
            QuickActionChip(
                icon = Icons.Rounded.GraphicEq,
                label = settings.seekbarStyle.label,
                highlight = settings.visualizerStyle != VisualizerStyle.Off,
                onClick = onCycleSeekbarStyle,
            )
            val abText = when {
                state.loopAMs == null -> "A-B"
                state.loopBMs == null -> "Set B"
                else -> "A↔B On"
            }
            QuickActionChip(
                icon = Icons.Rounded.Loop,
                label = abText,
                highlight = state.loopAMs != null,
                onClick = onTapAbLoop,
            )
            val sleepText = when {
                state.sleepEndOfTrack -> "End Track"
                state.sleepRemainingSec != null -> formatClockRemaining(state.sleepRemainingSec)
                else -> "Timer"
            }
            QuickActionChip(
                icon = Icons.Rounded.Bedtime,
                label = sleepText,
                highlight = state.sleepRemainingSec != null || state.sleepEndOfTrack,
                onClick = onOpenSleep,
            )
            QuickActionChip(
                icon = Icons.Rounded.Speed,
                label = "${"%.2gx".format(state.playbackSpeed)}",
                highlight = state.playbackSpeed != 1.0f,
                onClick = {
                    val speeds = listOf(0.75f, 0.9f, 1.0f, 1.15f, 1.25f, 1.5f)
                    val nextIdx = speeds.indexOfFirst { it >= state.playbackSpeed + 0.01f }.let { if (it < 0) 0 else it }
                    onSetSpeed(speeds[nextIdx])
                },
            )
            QuickActionChip(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "Queue (${state.queue.size})",
                highlight = false,
                onClick = onOpenQueue,
            )
        }
    }
}

@Composable
fun EqualizerDialog(
    enabled: Boolean,
    presetName: String,
    bands: List<Float>,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateBands: (String, List<Float>) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("10-Band Equalizer", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = enabled,
                            onCheckedChange = onToggleEnabled,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Close", tint = visuals.text)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TenBandEqAudioProcessor.PRESETS.forEach { p ->
                        val active = presetName == p.name
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) visuals.accent else visuals.surfaceElevated,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    if (!enabled) onToggleEnabled(true)
                                    onUpdateBands(p.name, p.gainsDb)
                                },
                        ) {
                            Text(
                                p.name,
                                color = if (active) Color.White else visuals.text,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TenBandEqAudioProcessor.BAND_LABELS.forEachIndexed { idx, label ->
                        val gain = bands.getOrElse(idx) { 0f }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${label}Hz", color = visuals.textDim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
                            Slider(
                                value = gain,
                                onValueChange = { newVal ->
                                    val copy = bands.toMutableList()
                                    if (idx in copy.indices) copy[idx] = newVal
                                    if (!enabled) onToggleEnabled(true)
                                    onUpdateBands("Custom", copy)
                                },
                                valueRange = -12f..12f,
                                colors = SliderDefaults.colors(thumbColor = visuals.accent, activeTrackColor = visuals.accent),
                                modifier = Modifier.weight(1f).height(30.dp),
                            )
                            Text("%+.0fdB".format(gain), color = visuals.text, fontSize = 11.sp, modifier = Modifier.width(40.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Upgraded Custom Sleep Timer Dialog:
 * - Quick presets (15m, 30m, 45m, 1h, End of track)
 * - Custom Duration (Hours + Minutes steppers)
 * - Stop at Exact Clock Time (e.g., 23:30)
 */
@Composable
private fun SleepTimerDialog(
    activeRemainingSec: Int?,
    endOfTrack: Boolean,
    onPickDuration: (hours: Int, minutes: Int) -> Unit,
    onPickClockTime: (hour24: Int, minute: Int) -> Unit,
    onPickEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
    val cal = remember { Calendar.getInstance() }
    var customHours by remember { mutableIntStateOf(0) }
    var customMinutes by remember { mutableIntStateOf(30) }
    var clockHour by remember { mutableIntStateOf((cal.get(Calendar.HOUR_OF_DAY) + 1) % 24) }
    var clockMinute by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Duration, 1 = Stop at Clock Time

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.sleepTimer, color = visuals.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = visuals.text)
                    }
                }

                if (activeRemainingSec != null) {
                    Text(
                        "Berhenti dalam ${formatClockRemaining(activeRemainingSec)}",
                        color = visuals.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else if (endOfTrack) {
                    Text("Berhenti saat lagu ini selesai", color = visuals.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                // Quick presets row
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1j").forEach { (m, label) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = visuals.surfaceElevated,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onPickDuration(m / 60, m % 60) },
                        ) {
                            Text(label, color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = visuals.surfaceElevated,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onPickEndOfTrack),
                    ) {
                        Text("Akhir lagu", color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp))
                    }
                }

                // Mode switcher: Custom Duration vs Stop at Clock Time
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(visuals.surfaceElevated)
                        .padding(3.dp),
                ) {
                    listOf(strings.customDuration, strings.stopAtClockTime).forEachIndexed { idx, label ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (tab == idx) visuals.accent else Color.Transparent)
                                .clickable { tab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (tab == idx) Color.White else visuals.textDim,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (tab == 0) {
                    // Custom Hours + Minutes stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TimeStepper(
                            label = "Jam",
                            valueText = "%02d".format(customHours),
                            onDec = { customHours = (customHours - 1).coerceAtLeast(0) },
                            onInc = { customHours = (customHours + 1).coerceAtMost(12) },
                        )
                        Text(":", color = visuals.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        TimeStepper(
                            label = "Menit",
                            valueText = "%02d".format(customMinutes),
                            onDec = { customMinutes = if (customMinutes >= 5) customMinutes - 5 else 55 },
                            onInc = { customMinutes = (customMinutes + 5) % 60 },
                        )
                    }
                    Button(
                        onClick = { onPickDuration(customHours, customMinutes) },
                        enabled = customHours > 0 || customMinutes > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Mulai Timer (${customHours}j ${customMinutes}m)", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    // Stop at Exact Clock Time (24h)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TimeStepper(
                            label = "Jam (24h)",
                            valueText = "%02d".format(clockHour),
                            onDec = { clockHour = (clockHour + 23) % 24 },
                            onInc = { clockHour = (clockHour + 1) % 24 },
                        )
                        Text(":", color = visuals.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        TimeStepper(
                            label = "Menit",
                            valueText = "%02d".format(clockMinute),
                            onDec = { clockMinute = (clockMinute + 55) % 60 },
                            onInc = { clockMinute = (clockMinute + 5) % 60 },
                        )
                    }
                    Button(
                        onClick = { onPickClockTime(clockHour, clockMinute) },
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Schedule, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Berhenti Jam %02d:%02d".format(clockHour, clockMinute), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                if (activeRemainingSec != null || endOfTrack) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = visuals.accent.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onCancelTimer),
                    ) {
                        Text(
                            "Matikan Timer",
                            color = visuals.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(11.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepper(
    label: String,
    valueText: String,
    onDec: () -> Unit,
    onInc: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = visuals.textDim, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                shape = CircleShape,
                color = visuals.surfaceElevated,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onDec),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Remove, null, tint = visuals.text, modifier = Modifier.size(18.dp))
                }
            }
            Text(valueText, color = visuals.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Surface(
                shape = CircleShape,
                color = visuals.surfaceElevated,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onInc),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, null, tint = visuals.text, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlight: Boolean,
    onClick: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlight) visuals.accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.11f),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun QueuePane(
    state: PlaybackUiState,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (state.queue.size > 1) {
            item(key = "queue_hdr") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.queue.size} lagu di antrean",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearUpcomingQueue),
                    ) {
                        Text(
                            text = "Kosongkan",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
        itemsIndexed(
            items = state.queue,
            key = { idx, t -> "${idx}_${t.id}" },
            contentType = { _, _ -> "queue_track" },
        ) { index, track ->
            val current = index == state.currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (current) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onPlayQueueIndex(index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = track.bestThumbUrl(120),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (current) visuals.accent else Color.White,
                        fontSize = 14.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(track.artistLine, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current) {
                    Icon(Icons.Rounded.MusicNote, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                } else {
                    if (track.durationLabel.isNotEmpty()) {
                        Text(track.durationLabel, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                    IconButton(onClick = { onRemoveQueueIndex(index) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Remove", tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}

private fun formatClockRemaining(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600 + 59) / 60
    return if (h > 0) "${h}j ${m}m" else "${m}m"
}

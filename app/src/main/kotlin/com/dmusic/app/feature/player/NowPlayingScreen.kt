package com.dmusic.app.feature.player

import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import androidx.compose.runtime.rememberCoroutineScope
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.dmusic.app.R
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.dmusic.app.CommentsUiState
import com.dmusic.app.RelatedUiState
import kotlinx.coroutines.flow.StateFlow
import com.dmusic.app.core.designsystem.AnimatedBackdrop
import com.dmusic.app.core.designsystem.CoverFrameStyle
import com.dmusic.app.core.designsystem.CoverShape
import com.dmusic.app.core.designsystem.MusicVisualizer
import com.dmusic.app.core.designsystem.WaveSeekbar
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.downloads.DownloadTaskState
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.TrackComment
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.player.PlaybackUiState
import com.dmusic.app.core.player.RepeatMode as PlayerRepeatMode
import com.dmusic.app.core.player.ShuffleMode
import com.dmusic.app.core.player.TenBandEqAudioProcessor
import com.dmusic.app.core.vault.LyricDisplayMode
import com.dmusic.app.core.vault.SeekbarWaveStyle
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.VisualizerStyle
import com.dmusic.app.feature.settings.DMusicOptionChip
import com.dmusic.app.feature.settings.DMusicPrimaryButton
import com.dmusic.app.feature.settings.DMusicSecondaryButton
import com.dmusic.app.feature.settings.DMusicSegmentedBar
import java.util.Calendar

enum class NowPlayingTab(val label: String) {
    Player("Player"),
    Lyrics("Lirik"),
    Queue("Antrean"),
    Related("Terkait"),
    Comments("Komentar"),
}

/**
 * Resilient album cover loader with unified 544px cache key, automatic retry on transient error
 * (fixes blank artwork after auto-next on idle sockets), and YouTube hqdefault fallback.
 */
@Composable
fun ResilientCoverImage(
    track: Track,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val primaryUrl = remember(track.id, track.thumbs) { track.bestThumbUrl(544) }
    val fallbackUrl = remember(track.id, track.localUri) {
        if (track.localUri == null && track.id.length == 11) "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg" else null
    }
    var attempt by remember(track.id, primaryUrl) { mutableIntStateOf(0) }
    val activeUrl = when {
        attempt < 2 && !primaryUrl.isNullOrBlank() -> primaryUrl
        !fallbackUrl.isNullOrBlank() -> fallbackUrl
        else -> primaryUrl
    }

    val request = remember(activeUrl, attempt) {
        ImageRequest.Builder(context)
            .data(activeUrl)
            .apply {
                if (!activeUrl.isNullOrBlank() && attempt == 0) {
                    memoryCacheKey(activeUrl)
                    diskCacheKey(activeUrl)
                }
            }
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
        error = {
            LaunchedEffect(track.id, attempt) {
                if (attempt < 2) {
                    delay(280L * (attempt + 1))
                    attempt++
                }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.42f),
                    modifier = Modifier.size(28.dp),
                )
            }
        },
        loading = {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(22.dp),
                )
            }
        },
    )
}

@Composable
fun FloatingMiniPlayer(
    state: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val visuals = LocalAppVisuals.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragScope = rememberCoroutineScope()
    val radius = 20.dp

    val thresholdPx = with(density) { 64.dp.toPx() }
    val maxOffsetPx = with(density) { 104.dp.toPx() }
    val offsetX = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(radius)),
    ) {
        // Subtle directional swipe hints underneath the floating mini-player card
        val dragFrac = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
        if (abs(offsetX.value) > 4f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(visuals.accent.copy(alpha = 0.14f + 0.14f * dragFrac))
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.graphicsLayer { alpha = if (offsetX.value > 0f) dragFrac else 0f },
                ) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = visuals.accent, modifier = Modifier.size(22.dp))
                    Text("Sebelumnya", color = visuals.text, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.graphicsLayer { alpha = if (offsetX.value < 0f) dragFrac else 0f },
                ) {
                    Text("Berikutnya", color = visuals.text, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Icon(Icons.Rounded.SkipNext, null, tint = visuals.accent, modifier = Modifier.size(22.dp))
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .shadow(
                    elevation = if (visuals.isLight) 12.dp else 16.dp,
                    shape = RoundedCornerShape(radius),
                    ambientColor = Color.Black.copy(alpha = if (visuals.isLight) 0.12f else 0.45f),
                    spotColor = Color.Black.copy(alpha = if (visuals.isLight) 0.16f else 0.55f),
                )
                .clip(RoundedCornerShape(radius))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            if (visuals.isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.22f),
                            if (visuals.isLight) Color.Black.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.06f),
                        )
                    ),
                    shape = RoundedCornerShape(radius),
                )
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = offsetX.value
                            if (current <= -thresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipNext()
                            } else if (current >= thresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipPrev()
                            }
                            dragScope.launch {
                                offsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.84f, stiffness = 380f),
                                )
                            }
                        },
                        onDragCancel = {
                            dragScope.launch {
                                offsetX.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 380f))
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val target = (offsetX.value + dragAmount).coerceIn(-maxOffsetPx, maxOffsetPx)
                            dragScope.launch { offsetX.snapTo(target) }
                        },
                    )
                }
                .clickable(onClick = onOpenNowPlaying),
            color = if (visuals.isLight) Color.White.copy(alpha = 0.96f) else visuals.surface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(radius),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ResilientCoverImage(
                        track = track,
                        contentDescription = track.title,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(if (visuals.preset.coverShape == CoverShape.Record) CircleShape else RoundedCornerShape(visuals.preset.thumbRadiusDp.coerceIn(6f, 14f).dp)),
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
    relatedState: RelatedUiState = RelatedUiState(),
    commentsState: CommentsUiState = CommentsUiState(),
    signedIn: Boolean = false,
    onClose: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryPlayback: () -> Unit = {},
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetPitchSemitones: (Int) -> Unit = {},
    onSetLinkPitchToSpeed: (Boolean) -> Unit = {},
    onResetPacePitch: () -> Unit = {},
    onToggleSing: () -> Unit = {},
    onSetSingVocalLevel: (Float) -> Unit = {},
    onToggleVideoMode: () -> Unit,
    onSelectVideoQuality: (StreamResolverClient.VideoQualityOption) -> Unit = {},
    onDownloadCurrent: () -> Unit,
    onDownloadTrack: (Track) -> Unit = {},
    onTapAbLoop: () -> Unit,
    onSetSleepDuration: (Int, Int) -> Unit,
    onSetSleepUntilClock: (Int, Int) -> Unit,
    onSetSleepEndOfTrack: () -> Unit,
    onCancelSleep: () -> Unit,
    onSetEqEnabled: (Boolean) -> Unit,
    onPreviewEqBands: (Boolean, List<Float>) -> Unit = { _, _ -> },
    onSetEqBands: (String, List<Float>) -> Unit,
    onCycleSeekbarStyle: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onMoveQueueIndex: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearUpcomingQueue: () -> Unit = {},
    onSelectLyricSource: (Int) -> Unit,
    onChangeLyricMode: (LyricDisplayMode) -> Unit,
    onToggleRomanization: () -> Unit,
    onToggleTranslation: () -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onCycleLyricFont: () -> Unit,
    onAdjustLyricOffset: (Int) -> Unit,
    onResetSongLyricOffset: () -> Unit = {},
    onRetryLyrics: () -> Unit = {},
    onLoadRelated: () -> Unit = {},
    onLoadComments: () -> Unit = {},
    onSortComments: (Boolean) -> Unit = {},
    onLoadMoreComments: () -> Unit = {},
    onLoadCommentReplies: (TrackComment) -> Unit = {},
    onToggleLikeComment: (TrackComment) -> Unit = {},
    onPostComment: (String) -> Unit = {},
    onPostCommentReply: (TrackComment, String) -> Unit = { _, _ -> },
    onOpenTarget: (Target) -> Unit = {},
    onPlayRelatedTrack: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    onOpenArtist: (Track, Link?) -> Unit = { _, _ -> },
    onOpenAlbum: (Track) -> Unit = {},
    onToggleMiniLyrics: (Boolean) -> Unit = {},
    onSetMiniLyricsOptions: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onSetMiniLyricsFontSp: (Int) -> Unit = {},
    jamState: com.dmusic.app.core.jam.JamUiState = com.dmusic.app.core.jam.JamUiState(),
    karaokeLaunchToken: Int = 0,
    onKeepScreenActiveChange: (Boolean) -> Unit = {},
) {
    val visuals = LocalAppVisuals.current
    val strings = com.dmusic.app.core.designsystem.LocalAppStrings.current
    val track = state.currentTrack ?: return
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(NowPlayingTab.Player) }
    var fullscreenKaraoke by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showLangPickerDialog by remember { mutableStateOf(false) }
    var showSongInfoDialog by remember { mutableStateOf(false) }
    var showPacePitchDialog by remember { mutableStateOf(false) }
    var showCastDialog by remember { mutableStateOf(false) }
    var showMiniLyricsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(karaokeLaunchToken) {
        if (karaokeLaunchToken > 0) {
            activeTab = NowPlayingTab.Lyrics
            fullscreenKaraoke = true
        }
    }

    // Keep screen awake ONLY while viewing Lyrics (normal or fullscreen) or playing Music Video!
    val needsWake = activeTab == NowPlayingTab.Lyrics || state.videoMode
    LaunchedEffect(needsWake) {
        onKeepScreenActiveChange(needsWake)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onKeepScreenActiveChange(false) }
    }

    androidx.activity.compose.BackHandler(enabled = fullscreenKaraoke) {
        fullscreenKaraoke = false
    }

    LaunchedEffect(activeTab, track.id) {
        when (activeTab) {
            NowPlayingTab.Related -> onLoadRelated()
            NowPlayingTab.Comments -> onLoadComments()
            else -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        AnimatedBackdrop(
            preset = visuals.preset,
            albumColors = visuals.albumColors,
            artworkUrl = track.bestThumbUrl(544),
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
            if (!(activeTab == NowPlayingTab.Lyrics && fullscreenKaraoke)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Minimize", tint = Color.White, modifier = Modifier.size(28.dp))
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.weight(1f, fill = false).padding(horizontal = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(3.dp),
                        ) {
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
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                ) {
                                    val tabText = when (tab) {
                                        NowPlayingTab.Player -> strings.tabPlayer
                                        NowPlayingTab.Lyrics -> strings.tabLyrics
                                        NowPlayingTab.Queue -> strings.tabQueue
                                        NowPlayingTab.Related -> strings.tabRelated
                                        NowPlayingTab.Comments -> strings.tabComments
                                    }
                                    Text(
                                        text = tabText,
                                        color = Color.White.copy(alpha = if (selected) 1f else 0.65f),
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    IconButton(onClick = onOpenThemePicker, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Palette, "Themes", tint = Color.White, modifier = Modifier.size(21.dp))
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
                        ResilientCoverImage(
                            track = track,
                            contentDescription = track.title,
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
                        onRetryPlayback = onRetryPlayback,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleLike = onToggleLike,
                        onToggleSing = onToggleSing,
                        onToggleVideoMode = onToggleVideoMode,
                        onSelectVideoQuality = onSelectVideoQuality,
                        onDownloadCurrent = onDownloadCurrent,
                        onTapAbLoop = onTapAbLoop,
                        onCycleSeekbarStyle = onCycleSeekbarStyle,
                        onCycleVisualizerStyle = onCycleVisualizerStyle,
                        onOpenEq = { showEqDialog = true },
                        onOpenSleep = { showSleepDialog = true },
                        onOpenPacePitch = { showPacePitchDialog = true },
                        onOpenCast = { showCastDialog = true },
                        onOpenSongInfo = { showSongInfoDialog = true },
                        onOpenArtist = { onOpenArtist(track, track.artists.firstOrNull()) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onOpenLyrics = { activeTab = NowPlayingTab.Lyrics },
                        onOpenQueue = { activeTab = NowPlayingTab.Queue },
                        onToggleMiniLyrics = { onToggleMiniLyrics(!settings.showMiniLyricsOnPlayer) },
                        onOpenMiniLyricsSettings = { showMiniLyricsDialog = true },
                        jamState = jamState,
                    )
                    NowPlayingTab.Lyrics -> KaraokeLyricsView(
                        bundle = state.lyricsBundle,
                        selectedSourceIndex = state.selectedLyricIndex,
                        positionMs = (livePositionMs - if (state.videoMode) state.videoOffsetMs else 0L).coerceAtLeast(0L),
                        isPlaying = state.isPlaying,
                        fullscreenMode = fullscreenKaraoke,
                        settings = settings,
                        songOffsetMs = state.songLyricOffsetMs,
                        onRetryLyrics = onRetryLyrics,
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
                        onMoveQueueIndex = onMoveQueueIndex,
                        onRemoveQueueIndex = onRemoveQueueIndex,
                        onClearUpcomingQueue = onClearUpcomingQueue,
                    )
                    NowPlayingTab.Related -> RelatedPane(
                        uiState = relatedState,
                        currentTrackId = track.id,
                        onRetry = onLoadRelated,
                        onOpenTarget = onOpenTarget,
                        onPlayTrack = onPlayRelatedTrack,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onDownloadTrack = onDownloadTrack,
                        onAddToPlaylist = onAddToPlaylist,
                    )
                    NowPlayingTab.Comments -> CommentsPane(
                        uiState = commentsState,
                        signedIn = signedIn,
                        onRetry = onLoadComments,
                        onSort = onSortComments,
                        onLoadMore = onLoadMoreComments,
                        onLoadReplies = onLoadCommentReplies,
                        onToggleLike = onToggleLikeComment,
                        onPostComment = onPostComment,
                        onPostReply = onPostCommentReply,
                    )
                }
            }
        }
    }

    if (showSongInfoDialog) {
        SongInfoDialog(
            state = state,
            onOpenArtist = { link -> onOpenArtist(track, link) },
            onOpenAlbum = { onOpenAlbum(track) },
            onSaveToPlaylist = { onAddToPlaylist(track) },
            onResetLyricOffset = onResetSongLyricOffset,
            onDismiss = { showSongInfoDialog = false },
        )
    }

    if (showPacePitchDialog) {
        PacePitchSingDialog(
            speed = state.playbackSpeed,
            pitchSemitones = state.pitchSemitones,
            linkPitchToSpeed = state.linkPitchToSpeed,
            singEnabled = state.singEnabled,
            singVocalLevel = state.singVocalLevel,
            onSetSpeed = onSetSpeed,
            onSetPitch = onSetPitchSemitones,
            onSetLinkPitch = onSetLinkPitchToSpeed,
            onResetPacePitch = onResetPacePitch,
            onToggleSing = onToggleSing,
            onSetSingVocalLevel = onSetSingVocalLevel,
            onDismiss = { showPacePitchDialog = false },
        )
    }

    if (showCastDialog) {
        CastOutputDialog(onDismiss = { showCastDialog = false })
    }

    if (showEqDialog) {
        EqualizerDialog(
            enabled = settings.eqEnabled,
            presetName = settings.eqPresetName,
            bands = settings.eqBandsDb,
            onToggleEnabled = onSetEqEnabled,
            onPreviewBands = onPreviewEqBands,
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
        com.dmusic.app.feature.settings.TranslationLanguagePickerDialog(
            selectedCode = settings.translationTargetLang,
            onSelect = { code ->
                onSelectTranslationLang(code)
                if (!settings.showTranslation) onToggleTranslation()
                showLangPickerDialog = false
            },
            onDismiss = { showLangPickerDialog = false },
        )
    }

    if (showMiniLyricsDialog) {
        MiniLyricsCustomizeDialog(
            enabled = settings.showMiniLyricsOnPlayer,
            showOriginal = settings.miniLyricsShowOriginal,
            showRomanization = settings.miniLyricsShowRomanization,
            showTranslation = settings.miniLyricsShowTranslation,
            fontSizeSp = settings.miniLyricsFontSp,
            onToggleEnabled = onToggleMiniLyrics,
            onSaveOptions = onSetMiniLyricsOptions,
            onSetFontSp = onSetMiniLyricsFontSp,
            onDismiss = { showMiniLyricsDialog = false },
        )
    }
}

@Composable
private fun MiniLyricsCustomizeDialog(
    enabled: Boolean,
    showOriginal: Boolean,
    showRomanization: Boolean,
    showTranslation: Boolean,
    fontSizeSp: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveOptions: (Boolean, Boolean, Boolean) -> Unit,
    onSetFontSp: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val strings = com.dmusic.app.core.designsystem.LocalAppStrings.current
    var localOrig by remember(showOriginal) { mutableStateOf(showOriginal) }
    var localRoman by remember(showRomanization) { mutableStateOf(showRomanization) }
    var localTrans by remember(showTranslation) { mutableStateOf(showTranslation) }
    var localFontSp by remember(fontSizeSp) { mutableIntStateOf(fontSizeSp.coerceIn(14, 28)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.90f)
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
                    Text(strings.miniLyricsLabel, color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, strings.close, tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    "Lirik karaoke transparan yang mengalir per huruf di bawah sampul album. Tahan teks lirik untuk membuka pengaturan ini.",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                // Live font size preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF121218))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Biarkan nada ini mengalir pelan...",
                        color = Color.White,
                        fontFamily = visuals.lyricFont,
                        fontSize = localFontSp.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ukuran Teks", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "${localFontSp} sp",
                            color = visuals.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Slider(
                        value = localFontSp.toFloat(),
                        onValueChange = { localFontSp = kotlin.math.round(it).toInt().coerceIn(14, 28) },
                        onValueChangeFinished = { onSetFontSp(localFontSp) },
                        valueRange = 14f..28f,
                        colors = SliderDefaults.colors(
                            thumbColor = visuals.accent,
                            activeTrackColor = visuals.accent,
                            inactiveTrackColor = visuals.text.copy(alpha = 0.14f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(15 to "Kecil", 18 to "Sedang", 22 to "Besar", 26 to "Ekstra").forEach { (sz, lbl) ->
                            val picked = localFontSp == sz
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (picked) visuals.accent else visuals.text.copy(alpha = 0.08f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        localFontSp = sz
                                        onSetFontSp(sz)
                                    },
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (picked) Color.White else visuals.text,
                                    fontSize = 11.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Aktifkan Lirik Mini", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    com.dmusic.app.feature.settings.DMusicToggle(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Lirik asli", color = visuals.text, fontSize = 14.sp)
                    com.dmusic.app.feature.settings.DMusicToggle(
                        checked = localOrig,
                        onCheckedChange = {
                            localOrig = it
                            onSaveOptions(localOrig, localRoman, localTrans)
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Romanisasi / Romaji", color = visuals.text, fontSize = 14.sp)
                    com.dmusic.app.feature.settings.DMusicToggle(
                        checked = localRoman,
                        onCheckedChange = {
                            localRoman = it
                            onSaveOptions(localOrig, localRoman, localTrans)
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Terjemahan", color = visuals.text, fontSize = 14.sp)
                    com.dmusic.app.feature.settings.DMusicToggle(
                        checked = localTrans,
                        onCheckedChange = {
                            localTrans = it
                            onSaveOptions(localOrig, localRoman, localTrans)
                        },
                    )
                }
                com.dmusic.app.feature.settings.DMusicPrimaryButton(
                    text = strings.done,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun InlineMiniLyricsStrip(
    state: PlaybackUiState,
    positionMs: Long,
    settings: UserSettings,
    onOpenFullLyrics: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val lyricData = state.activeLyrics
    val effectiveOffset = state.songLyricOffsetMs ?: settings.lyricOffsetMs
    val leadMs = if (lyricData?.sync == com.dmusic.app.core.model.LyricSync.Word) 150L else 115L
    val lyricPosMs = (positionMs + leadMs + effectiveOffset - if (state.videoMode) state.videoOffsetMs else 0L).coerceAtLeast(0L)
    val lines = lyricData?.lines.orEmpty()
    val activeIdx = remember(lines, lyricPosMs / 60L) {
        if (lines.isEmpty()) -1
        else lines.indexOfLast { !it.isInstrumental && it.startMs <= lyricPosMs }.coerceAtLeast(-1)
    }
    val activeLine = lines.getOrNull(activeIdx)
    val ease = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val showAny = settings.miniLyricsShowOriginal || settings.miniLyricsShowRomanization || settings.miniLyricsShowTranslation
    if (!showAny) return

    // Completely transparent, frameless karaoke lyrics floating smoothly under the album art!
    // Tap -> Full Lyrics view | Long-press -> Customize size & display layers
    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(onOpenFullLyrics, onOpenSettings) {
                detectTapGestures(
                    onTap = { onOpenFullLyrics() },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenSettings()
                    },
                )
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            state.lyricsBundle.loading -> {
                Text(
                    text = "Memuat lirik...",
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
            activeLine == null -> {
                val pulseTrans = rememberInfiniteTransition(label = "miniInst")
                val pulse by pulseTrans.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 0.85f,
                    animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
                    label = "miniInstDot",
                )
                if (lines.isEmpty()) {
                    Text(
                        text = "Lirik tidak tersedia",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        repeat(3) { i ->
                            val a = ((pulse + i * 0.16f) % 1f).coerceIn(0.25f, 0.90f)
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = a)),
                            )
                        }
                    }
                }
            }
            else -> {
                AnimatedContent(
                    targetState = activeIdx,
                    transitionSpec = {
                        (fadeIn(tween(240, easing = ease)) + slideInVertically(tween(260, easing = ease)) { it / 3 }) togetherWith
                            (fadeOut(tween(150, easing = ease)) + slideOutVertically(tween(170, easing = ease)) { -it / 3 })
                    },
                    label = "inline_mini_karaoke",
                ) { idx ->
                    val ln = lines.getOrNull(idx) ?: activeLine
                    KaraokeFlowingMiniLine(
                        line = ln,
                        sync = lyricData?.sync ?: com.dmusic.app.core.model.LyricSync.Line,
                        effectiveMs = lyricPosMs,
                        fontSizeSp = settings.miniLyricsFontSp.coerceIn(14, 28).toFloat(),
                        showOriginal = settings.miniLyricsShowOriginal,
                        showRomanization = settings.miniLyricsShowRomanization,
                        showTranslation = settings.miniLyricsShowTranslation,
                    )
                }
            }
        }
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
    onRetryPlayback: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSing: () -> Unit,
    onToggleVideoMode: () -> Unit,
    onSelectVideoQuality: (StreamResolverClient.VideoQualityOption) -> Unit,
    onDownloadCurrent: () -> Unit,
    onTapAbLoop: () -> Unit,
    onCycleSeekbarStyle: () -> Unit,
    onCycleVisualizerStyle: () -> Unit,
    onOpenEq: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenPacePitch: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenSongInfo: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleMiniLyrics: () -> Unit = {},
    onOpenMiniLyricsSettings: () -> Unit = {},
    jamState: com.dmusic.app.core.jam.JamUiState = com.dmusic.app.core.jam.JamUiState(),
) {
    val visuals = LocalAppVisuals.current
    val strings = com.dmusic.app.core.designsystem.LocalAppStrings.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenWidthDp >= 560
    val preset = visuals.preset
    val track = state.currentTrack ?: return
    val isLiked = track.id in state.likedIds

    var scrubbing by remember(track.id) { mutableStateOf(false) }
    var scrubValue by remember(track.id) { mutableFloatStateOf(0f) }
    var videoQualityMenuOpen by remember { mutableStateOf(false) }
    val duration = state.durationMs.coerceAtLeast(1L)
    val sliderPos = if (scrubbing) scrubValue else (positionMs.toFloat() / duration).coerceIn(0f, 1f)

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )
    val showMiniLyrics = settings.showMiniLyricsOnPlayer && !state.videoMode
    val portraitArtFrac by animateFloatAsState(
        targetValue = when {
            isLandscape -> if (showMiniLyrics) 0.70f else 0.84f
            showMiniLyrics && settings.miniLyricsFontSp >= 22 -> 0.62f
            showMiniLyrics -> 0.68f
            else -> 0.88f
        },
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
        label = "artFrac",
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

    val topMetaRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isLandscape) 12.dp else 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenSongInfo),
                ) {
                    Text(
                        text = state.streamInfo?.qualityBadge ?: preset.name,
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (jamState.connected && !jamState.roomCode.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF15803D).copy(alpha = 0.34f),
                        modifier = Modifier.border(0.7.dp, Color(0xFF34D399).copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF34D399)))
                            Text(
                                text = "Jam · ${jamState.members.size}",
                                color = Color(0xFFD1FAE5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.videoMode && state.videoQualities.isNotEmpty()) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { videoQualityMenuOpen = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Rounded.HighQuality, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "${state.selectedVideoQuality?.label ?: "Auto"} ▾",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = videoQualityMenuOpen,
                            onDismissRequest = { videoQualityMenuOpen = false },
                        ) {
                            state.videoQualities.forEach { opt ->
                                val picked = state.selectedVideoQuality?.id == opt.id
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = if (opt.isAuto) "Auto (Adaptif)" else opt.label,
                                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                            if (picked) {
                                                Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    onClick = {
                                        videoQualityMenuOpen = false
                                        onSelectVideoQuality(opt)
                                    },
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (state.videoMode) visuals.accent else Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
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
        }
    }

    val artworkAndMiniLyrics: @Composable (Modifier) -> Unit = { stageMod ->
        Column(
            modifier = stageMod.padding(horizontal = if (isLandscape) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (showMiniLyrics) 12.dp else 0.dp, Alignment.CenterVertically),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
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
                            .then(
                                if (isLandscape) {
                                    Modifier.heightIn(max = if (showMiniLyrics) 180.dp else 230.dp).aspectRatio(1f)
                                } else {
                                    Modifier.fillMaxWidth(if (isRecord) (portraitArtFrac - 0.02f) else portraitArtFrac).aspectRatio(1f)
                                }
                            )
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                                rotationZ = spinAngle
                            }
                            .shadow(elevation = 20.dp, shape = shape)
                            .clip(shape)
                            .then(frameBorderModifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isRecord) {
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
                                Box(Modifier.fillMaxSize(0.86f).border(0.8.dp, Color.White.copy(alpha = 0.08f), CircleShape))
                                Box(Modifier.fillMaxSize(0.74f).border(0.8.dp, Color.White.copy(alpha = 0.08f), CircleShape))
                                ResilientCoverImage(
                                    track = track,
                                    contentDescription = track.title,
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
                            ResilientCoverImage(
                                track = track,
                                contentDescription = track.title,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(innerShape),
                            )
                        }
                    }
                }
            }

            if (showMiniLyrics) {
                InlineMiniLyricsStrip(
                    state = state,
                    positionMs = positionMs,
                    settings = settings,
                    onOpenFullLyrics = onOpenLyrics,
                    onOpenSettings = onOpenMiniLyricsSettings,
                )
            }
        }
    }

    val controlsPanel: @Composable (Modifier) -> Unit = { ctrlMod ->
        Column(
            modifier = ctrlMod,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isLandscape) Arrangement.Center else Arrangement.Bottom,
        ) {
            if (settings.visualizerStyle != VisualizerStyle.Off && !isLandscape) {
                MusicVisualizer(
                    style = settings.visualizerStyle,
                    isPlaying = state.isPlaying,
                    accent = visuals.accent,
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .clickable(onClick = onCycleVisualizerStyle),
                )
                Spacer(Modifier.height(4.dp))
            }

            state.error?.let { errMsg ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF44161D).copy(alpha = 0.88f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isLandscape) 16.dp else 24.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(errMsg, color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onRetryPlayback),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                Text(strings.retry, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isLandscape) 16.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = if (isLandscape) 19.sp else 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenSongInfo),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artistLine,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = if (isLandscape) 13.sp else 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenArtist)
                            .padding(vertical = 2.dp),
                    )
                }

                IconButton(onClick = onOpenSongInfo, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Info, "Info Lagu", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(21.dp))
                }

                IconButton(onClick = onDownloadCurrent, enabled = !isDownloaded && downloadTask == null, modifier = Modifier.size(38.dp)) {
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
                            Icon(Icons.Rounded.DownloadDone, "Tersimpan offline", tint = Color(0xFF81C784), modifier = Modifier.size(24.dp))
                        }
                        else -> {
                            Icon(Icons.Rounded.Download, strings.downloadOffline, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
                        }
                    }
                }

                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorit",
                        tint = if (isLiked) visuals.accent else Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.height(if (isLandscape) 4.dp else 6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isLandscape) 16.dp else 24.dp),
            ) {
                WaveSeekbar(
                    progress = sliderPos,
                    isPlaying = state.isPlaying,
                    style = settings.seekbarStyle,
                    accent = visuals.accent,
                    heatmap = if (settings.showSeekbarHeatmap) state.heatmap else null,
                    onSeekPreview = {
                        scrubbing = true
                        scrubValue = it
                    },
                    onSeekCommit = {
                        scrubbing = false
                        onSeekTo((it * duration).toLong())
                    },
                    onSeekCancel = {
                        scrubbing = false
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shownMs = if (scrubbing) (scrubValue * duration).toLong() else positionMs
                    Text(
                        formatMs(shownMs),
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    if (state.loopAMs != null) {
                        val abLabel = if (state.loopBMs != null) {
                            "Loop ${formatMs(state.loopAMs)} → ${formatMs(state.loopBMs)}"
                        } else "Loop A: ${formatMs(state.loopAMs)}"
                        Text(
                            abLabel,
                            color = visuals.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Text(
                        if (state.durationMs > 0L) formatMs(state.durationMs) else "--:--",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            Spacer(Modifier.height(if (isLandscape) 4.dp else 6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isLandscape) 16.dp else 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = when (state.shuffleMode) {
                                ShuffleMode.Off -> "Acak Mati"
                                ShuffleMode.Shuffle -> "Acak Aktif"
                                ShuffleMode.SmartShuffle -> "Acak Pintar Aktif"
                            },
                            tint = if (state.shuffle) visuals.accent else Color.White.copy(alpha = 0.65f),
                        )
                        if (state.shuffleMode == ShuffleMode.SmartShuffle) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(visuals.accent),
                            )
                        }
                    }
                }
                IconButton(onClick = onSkipPrev, modifier = Modifier.size(if (isLandscape) 46.dp else 52.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Sebelumnya", tint = Color.White, modifier = Modifier.size(if (isLandscape) 34.dp else 38.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .size(if (isLandscape) 58.dp else 68.dp)
                        .shadow(16.dp, CircleShape)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePlayPause),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(color = Color.Black, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Putar atau Jeda",
                                tint = Color.Black,
                                modifier = Modifier.size(if (isLandscape) 32.dp else 36.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(if (isLandscape) 46.dp else 52.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Berikutnya", tint = Color.White, modifier = Modifier.size(if (isLandscape) 34.dp else 38.dp))
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (state.repeatMode == PlayerRepeatMode.One) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Ulangi",
                        tint = if (state.repeatMode != PlayerRepeatMode.Off) visuals.accent else Color.White.copy(alpha = 0.65f),
                    )
                }
            }

            Spacer(Modifier.height(if (isLandscape) 6.dp else 10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = if (isLandscape) 14.dp else 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickActionChip(
                    icon = Icons.Rounded.Subtitles,
                    label = strings.miniLyricsLabel,
                    highlight = settings.showMiniLyricsOnPlayer,
                    onClick = onToggleMiniLyrics,
                )
                if (settings.showMiniLyricsOnPlayer) {
                    QuickActionChip(
                        icon = Icons.Rounded.Tune,
                        label = "Ukuran ${settings.miniLyricsFontSp}sp",
                        highlight = false,
                        onClick = onOpenMiniLyricsSettings,
                    )
                }
                QuickActionChip(
                    icon = Icons.Rounded.Lyrics,
                    label = strings.tabLyrics,
                    highlight = state.lyricsBundle.sources.isNotEmpty(),
                    onClick = onOpenLyrics,
                )
                QuickActionChip(
                    icon = Icons.Rounded.MicOff,
                    label = if (state.singEnabled) "${strings.singKaraokeLabel} ${(state.singVocalLevel * 100).toInt()}%" else strings.singKaraokeLabel,
                    highlight = state.singEnabled,
                    onClick = onToggleSing,
                )
                QuickActionChip(
                    icon = Icons.Rounded.Speed,
                    label = buildString {
                        append("%.2gx".format(state.playbackSpeed))
                        if (state.pitchSemitones != 0) append(" ${if (state.pitchSemitones > 0) "+" else ""}${state.pitchSemitones}st")
                    },
                    highlight = state.playbackSpeed != 1.0f || state.pitchSemitones != 0 || state.linkPitchToSpeed,
                    onClick = onOpenPacePitch,
                )
                QuickActionChip(
                    icon = Icons.Rounded.Equalizer,
                    label = if (settings.eqEnabled) "EQ: ${settings.eqPresetName}" else "10-Band EQ",
                    highlight = settings.eqEnabled,
                    onClick = onOpenEq,
                )
                QuickActionChip(
                    icon = Icons.Rounded.Cast,
                    label = "Cast",
                    highlight = false,
                    onClick = onOpenCast,
                )
                QuickActionChip(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = strings.save,
                    highlight = false,
                    onClick = onAddToPlaylist,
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
                    else -> "A↔B Aktif"
                }
                QuickActionChip(
                    icon = Icons.Rounded.Loop,
                    label = abText,
                    highlight = state.loopAMs != null,
                    onClick = onTapAbLoop,
                )
                val sleepText = when {
                    state.sleepEndOfTrack -> "Akhir Lagu"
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
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "${strings.tabQueue} (${state.queue.size})",
                    highlight = false,
                    onClick = onOpenQueue,
                )
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                topMetaRow()
                artworkAndMiniLyrics(Modifier.weight(1f).fillMaxWidth())
            }
            controlsPanel(Modifier.weight(0.55f).fillMaxHeight())
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            topMetaRow()
            artworkAndMiniLyrics(Modifier.weight(1f).fillMaxWidth())
            controlsPanel(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun EqualizerDialog(
    enabled: Boolean,
    presetName: String,
    bands: List<Float>,
    onToggleEnabled: (Boolean) -> Unit,
    onPreviewBands: (Boolean, List<Float>) -> Unit = { _, _ -> },
    onUpdateBands: (String, List<Float>) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var localEnabled by remember(enabled) { mutableStateOf(enabled) }
    var localPreset by remember(presetName) { mutableStateOf(presetName) }
    var localBands by remember(bands, presetName) {
        mutableStateOf(List(10) { idx -> bands.getOrElse(idx) { 0f } })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "10-Band Equalizer",
                        color = visuals.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = localEnabled,
                            onCheckedChange = { next ->
                                localEnabled = next
                                onPreviewBands(next, localBands)
                                onToggleEnabled(next)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Close", tint = visuals.text)
                        }
                    }
                }
                Text(
                    "Atur Bass (31–250Hz), Vokal (500–2KHz), dan Treble (4K–16KHz) secara real-time",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TenBandEqAudioProcessor.PRESETS.forEach { p ->
                        val active = localPreset == p.name
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) visuals.accent else visuals.surfaceElevated,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    localEnabled = true
                                    localPreset = p.name
                                    localBands = p.gainsDb
                                    onPreviewBands(true, p.gainsDb)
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
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    TenBandEqAudioProcessor.BAND_LABELS.forEachIndexed { idx, label ->
                        val gain = localBands.getOrElse(idx) { 0f }
                        val roleColor = when {
                            idx <= 2 -> visuals.accent
                            idx <= 6 -> visuals.textDim
                            else -> visuals.accent.copy(alpha = 0.85f)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${label}Hz",
                                color = roleColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.width(46.dp),
                            )
                            Slider(
                                value = gain,
                                onValueChange = { newVal ->
                                    val snapped = (kotlin.math.round(newVal * 2f) / 2f).coerceIn(-12f, 12f)
                                    val next = localBands.toMutableList().apply { this[idx] = snapped }
                                    localBands = next
                                    localPreset = "Custom"
                                    if (!localEnabled) localEnabled = true
                                    onPreviewBands(true, next)
                                },
                                onValueChangeFinished = {
                                    if (!enabled) onToggleEnabled(true)
                                    onUpdateBands("Custom", localBands)
                                },
                                valueRange = -12f..12f,
                                colors = SliderDefaults.colors(
                                    thumbColor = visuals.accent,
                                    activeTrackColor = visuals.accent,
                                    inactiveTrackColor = visuals.text.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                String.format(java.util.Locale.US, "%+.1fdB", gain),
                                color = if (kotlin.math.abs(gain) >= 0.5f) visuals.text else visuals.textDim,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.width(48.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (localEnabled) "Status: Aktif ($localPreset)" else "Status: Nonaktif",
                        color = if (localEnabled) visuals.accent else visuals.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(
                        onClick = {
                            val flat = List(10) { 0f }
                            localPreset = "Flat"
                            localBands = flat
                            onPreviewBands(localEnabled, flat)
                            onUpdateBands("Flat", flat)
                        },
                    ) {
                        Text("Reset Flat", color = visuals.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Refined Studio Sleep Timer Sheet:
 * - Clean calm typography, tabular figures, zero generic pill bloat
 * - Quick presets (15m, 30m, 45m, 1j, Akhir lagu)
 * - Segmented Custom Duration vs Exact Clock Stop with live calculated stop-time readout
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
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    val cal = remember { Calendar.getInstance() }
    var customHours by remember { mutableIntStateOf(0) }
    var customMinutes by remember { mutableIntStateOf(30) }
    var clockHour by remember { mutableIntStateOf((cal.get(Calendar.HOUR_OF_DAY) + 1) % 24) }
    var clockMinute by remember { mutableIntStateOf(0) }
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Durasi, 1 = Jam berhenti

    val computedStopLabel = remember(customHours, customMinutes) {
        val target = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, customHours)
            add(Calendar.MINUTE, customMinutes)
        }
        String.format(java.util.Locale.US, "%02d:%02d", target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Bedtime, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                        Text(strings.sleepTimer, color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(19.dp))
                    }
                }

                // Active countdown banner when running
                if (activeRemainingSec != null || endOfTrack) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(visuals.accent.copy(alpha = 0.12f))
                            .border(0.8.dp, visuals.accent.copy(alpha = 0.34f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Timer aktif", color = visuals.textDim, fontSize = 11.sp)
                            Text(
                                text = if (endOfTrack) "Berhenti di akhir lagu" else "Sisa ${formatClockRemaining(activeRemainingSec!!)}",
                                color = visuals.accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                        Text(
                            text = "Matikan",
                            color = Color(0xFFFF8A80),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onCancelTimer)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                // Quick presets strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pintasan cepat", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(15 to "15 mnt", 30 to "30 mnt", 45 to "45 mnt", 60 to "1 jam").forEach { (m, label) ->
                            DMusicOptionChip(
                                label = label,
                                selected = false,
                                onClick = { onPickDuration(m / 60, m % 60) },
                            )
                        }
                        DMusicOptionChip(
                            label = "Akhir lagu",
                            selected = endOfTrack,
                            onClick = onPickEndOfTrack,
                        )
                    }
                }

                // Mode switcher (Custom Duration vs Stop at Clock Time)
                DMusicSegmentedBar(
                    options = listOf(0, 1),
                    selected = modeIdx,
                    labelOf = { if (it == 0) strings.customDuration else strings.stopAtClockTime },
                    onSelect = { modeIdx = it },
                )

                // Precision digital readout + tactile steppers
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(visuals.text.copy(alpha = 0.04f))
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(vertical = 18.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (modeIdx == 0) {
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
                            Text(
                                ":",
                                color = visuals.textDim,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                            TimeStepper(
                                label = "Menit",
                                valueText = "%02d".format(customMinutes),
                                onDec = { customMinutes = if (customMinutes >= 5) customMinutes - 5 else 55 },
                                onInc = { customMinutes = (customMinutes + 5) % 60 },
                            )
                        }
                        Text(
                            text = if (customHours > 0 || customMinutes > 0) {
                                "Musik meredup halus dan berhenti pukul $computedStopLabel"
                            } else "Pilih durasi minimal 5 menit",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TimeStepper(
                                label = "Jam (24j)",
                                valueText = "%02d".format(clockHour),
                                onDec = { clockHour = (clockHour + 23) % 24 },
                                onInc = { clockHour = (clockHour + 1) % 24 },
                            )
                            Text(
                                ":",
                                color = visuals.textDim,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                            TimeStepper(
                                label = "Menit",
                                valueText = "%02d".format(clockMinute),
                                onDec = { clockMinute = (clockMinute + 55) % 60 },
                                onInc = { clockMinute = (clockMinute + 5) % 60 },
                            )
                        }
                        Text(
                            text = "Volume meredup halus 5 detik sebelum pukul %02d:%02d".format(clockHour, clockMinute),
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }

                if (modeIdx == 0) {
                    DMusicPrimaryButton(
                        text = "Aktifkan Timer (${if (customHours > 0) "${customHours}j " else ""}${customMinutes}m)",
                        enabled = customHours > 0 || customMinutes > 0,
                        onClick = { onPickDuration(customHours, customMinutes) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    DMusicPrimaryButton(
                        text = "Berhenti Pukul %02d:%02d".format(clockHour, clockMinute),
                        icon = Icons.Rounded.Schedule,
                        onClick = { onPickClockTime(clockHour, clockMinute) },
                        modifier = Modifier.fillMaxWidth(),
                    )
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
    val visuals = LocalAppVisuals.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = visuals.textDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(visuals.text.copy(alpha = 0.08f))
                    .clickable(onClick = onDec),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Remove, null, tint = visuals.text, modifier = Modifier.size(17.dp))
            }
            Text(
                text = valueText,
                color = visuals.text,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(visuals.text.copy(alpha = 0.08f))
                    .clickable(onClick = onInc),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, null, tint = visuals.text, modifier = Modifier.size(17.dp))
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
    val visuals = LocalAppVisuals.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) visuals.accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun QueuePane(
    state: PlaybackUiState,
    onPlayQueueIndex: (Int) -> Unit,
    onMoveQueueIndex: (Int, Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var filterQuery by remember { mutableStateOf("") }
    var reorderMode by remember { mutableStateOf(false) }
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var draggedOffsetY by remember { mutableFloatStateOf(0f) }

    val queueRef = rememberUpdatedState(state.queue)
    val onMoveRef = rememberUpdatedState(onMoveQueueIndex)

    // Smooth auto-scroll when dragging a song near the top or bottom edge of the Queue list
    LaunchedEffect(draggedIndex != null) {
        if (draggedIndex == null) return@LaunchedEffect
        while (draggedIndex != null) {
            val dIdx = draggedIndex ?: break
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == dIdx + 1 }
            if (info != null) {
                val viewportTop = listState.layoutInfo.viewportStartOffset
                val viewportBottom = listState.layoutInfo.viewportEndOffset
                val itemCenter = info.offset + info.size / 2f + draggedOffsetY
                val scrollStep = when {
                    itemCenter < viewportTop + 120f -> -18f
                    itemCenter > viewportBottom - 120f -> 18f
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val consumed = listState.scrollBy(scrollStep)
                    if (consumed != 0f) {
                        draggedOffsetY += consumed
                    }
                }
            }
            delay(16L)
        }
    }

    fun applyDragDelta(deltaY: Float) {
        var cur = draggedIndex ?: return
        draggedOffsetY += deltaY
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cur + 1 }
        val stepPx = (info?.size?.toFloat()?.takeIf { it > 40f } ?: 168f)
        val threshold = stepPx * 0.52f
        val maxIdx = queueRef.value.lastIndex

        while (draggedOffsetY > threshold && cur < maxIdx) {
            onMoveRef.value(cur, cur + 1)
            cur++
            draggedIndex = cur
            draggedOffsetY -= stepPx
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        while (draggedOffsetY < -threshold && cur > 0) {
            onMoveRef.value(cur, cur - 1)
            cur--
            draggedIndex = cur
            draggedOffsetY += stepPx
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val indexedQueue = remember(state.queue, filterQuery, reorderMode) {
        val q = if (reorderMode) "" else filterQuery.trim().lowercase()
        val seen = HashMap<String, Int>()
        state.queue.mapIndexedNotNull { idx, t ->
            val occ = seen[t.id] ?: 0
            seen[t.id] = occ + 1
            val stableKey = "${t.id}#$occ"
            if (q.isEmpty() || t.title.lowercase().contains(q) || t.artistLine.lowercase().contains(q)) {
                Triple(idx, t, stableKey)
            } else null
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "queue_hdr") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = when {
                                reorderMode -> "Seret lagu ke atas / bawah"
                                state.radioLoading -> "Menyiapkan radio sesuai selera..."
                                state.shuffleMode == ShuffleMode.SmartShuffle -> "Smart Shuffle · ${state.queue.size} lagu"
                                state.isRadioQueue -> "Radio untukmu · ${state.queue.size} lagu"
                                else -> "Antrean · ${state.queue.size} lagu"
                            },
                            color = if (reorderMode) visuals.accent else Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = if (reorderMode) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.radioLoading && !reorderMode) {
                            CircularProgressIndicator(
                                color = visuals.accent,
                                strokeWidth = 1.8.dp,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                    if (state.queue.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (reorderMode) visuals.accent else Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        reorderMode = !reorderMode
                                        if (reorderMode) filterQuery = ""
                                        draggedIndex = null
                                        draggedOffsetY = 0f
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (reorderMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = if (reorderMode) "Selesai" else "Atur",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            if (!reorderMode) {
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
                }
                if (!reorderMode && state.queue.size > 4) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filter dalam antrean...", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Close, "Hapus", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = visuals.accent,
                            focusedBorderColor = visuals.accent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        itemsIndexed(
            items = indexedQueue,
            key = { _, triple -> triple.third },
            contentType = { _, _ -> "queue_track" },
        ) { _, (index, track, stableKey) ->
            val current = index == state.currentIndex
            val isSmartRec = track.id in state.smartRecommendedIds
            val canDrag = filterQuery.isBlank() && state.queue.size > 1
            val isDragging = draggedIndex == index
            val dragScale by animateFloatAsState(
                targetValue = if (isDragging) 1.03f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "queueDragScale",
            )
            val indexState = rememberUpdatedState(index)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isDragging) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragging) 3f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) draggedOffsetY else 0f
                        scaleX = dragScale
                        scaleY = dragScale
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            isDragging -> visuals.accent.copy(alpha = 0.26f)
                            current -> Color.White.copy(alpha = 0.14f)
                            reorderMode -> Color.White.copy(alpha = 0.06f)
                            else -> Color.Transparent
                        }
                    )
                    .then(
                        if (isDragging) {
                            Modifier.border(1.2.dp, visuals.accent.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        } else Modifier
                    )
                    .then(
                        if (!reorderMode) {
                            Modifier.clickable { onPlayQueueIndex(index) }
                        } else Modifier
                    )
                    .then(
                        if (canDrag) {
                            Modifier.pointerInput(stableKey, reorderMode) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedIndex = indexState.value
                                        draggedOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        applyDragDelta(dragAmount.y)
                                    },
                                    onDragEnd = {
                                        draggedIndex = null
                                        draggedOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggedIndex = null
                                        draggedOffsetY = 0f
                                    },
                                )
                            }
                        } else Modifier
                    )
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (reorderMode && canDrag) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .pointerInput(stableKey, "handle_left") {
                                detectDragGestures(
                                    onDragStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedIndex = indexState.value
                                        draggedOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        applyDragDelta(dragAmount.y)
                                    },
                                    onDragEnd = {
                                        draggedIndex = null
                                        draggedOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggedIndex = null
                                        draggedOffsetY = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle,
                            contentDescription = "Seret untuk mengurutkan",
                            tint = if (isDragging) Color.White else visuals.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                AsyncImage(
                    model = track.bestThumbUrl(120),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (current) visuals.accent else Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isSmartRec) "${track.artistLine} · Rekomendasi" else track.artistLine,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current) {
                    Icon(Icons.Rounded.MusicNote, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                } else {
                    if (!reorderMode && canDrag) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .pointerInput(stableKey, "handle_right") {
                                    detectDragGestures(
                                        onDragStart = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggedIndex = indexState.value
                                            draggedOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            applyDragDelta(dragAmount.y)
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            draggedOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            draggedOffsetY = 0f
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DragHandle,
                                contentDescription = "Seret antrean",
                                tint = Color.White.copy(alpha = 0.48f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(onClick = { onRemoveQueueIndex(index) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Hapus", tint = Color.White.copy(alpha = 0.52f), modifier = Modifier.size(15.dp))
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

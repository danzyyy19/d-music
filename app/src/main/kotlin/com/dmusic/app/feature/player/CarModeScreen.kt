package com.dmusic.app.feature.player

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.player.AudioOutputDevice
import com.dmusic.app.core.player.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/**
 * High-Contrast Eyes-Free Car Mode / Driver Cockpit UI:
 * - Extra-large touch targets (Play/Pause 104dp, Prev/Next 72dp) designed for effortless driving use
 * - Full-screen eyes-free gestures: Swipe Left = Next, Swipe Right = Previous, Double-Tap = Play/Pause
 * - Night-safe obsidian cockpit palette with subtle album tint and adaptive Portrait + Landscape dashboard layouts
 */
@Composable
fun CarModeScreen(
    state: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    activeAudioDevice: AudioOutputDevice,
    isOnline: Boolean,
    globalLyricOffsetMs: Int = 0,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onToggleLike: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val visuals = LocalAppVisuals.current
    val haptics = LocalHapticFeedback.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE && config.screenWidthDp >= 560
    val posMs by positionMsFlow.collectAsStateWithLifecycle()
    val track = state.currentTrack
    val isLiked = track?.id?.let { it in state.likedIds } == true
    val isPlayingRef = rememberUpdatedState(state.isPlaying)
    val onTogglePlayPauseRef = rememberUpdatedState(onTogglePlayPause)
    val onSkipNextRef = rememberUpdatedState(onSkipNext)
    val onSkipPrevRef = rememberUpdatedState(onSkipPrev)

    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var gestureFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(gestureFeedback) {
        if (gestureFeedback != null) {
            delay(950L)
            gestureFeedback = null
        }
    }

    val lyricData = state.activeLyrics
    val effectiveOffset = state.songLyricOffsetMs ?: globalLyricOffsetMs
    val lyricPosMs = (posMs + effectiveOffset - if (state.videoMode) state.videoOffsetMs else 0L).coerceAtLeast(0L)
    val activeLyric = remember(lyricData, lyricPosMs / 250L) {
        if (lyricData == null || lyricData.sync == com.dmusic.app.core.model.LyricSync.None) return@remember null
        lyricData.lines.lastOrNull { !it.isInstrumental && it.startMs <= lyricPosMs }?.text
    }

    val cockpitBg = Brush.verticalGradient(
        listOf(
            visuals.albumColors.deepBase.copy(alpha = 0.72f),
            Color(0xFF07070A),
            Color(0xFF040406),
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040406))
            .background(cockpitBg)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val wasPlaying = isPlayingRef.value
                        onTogglePlayPauseRef.value()
                        gestureFeedback = if (wasPlaying) "Dijeda" else "Diputar"
                    },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumX = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccumX += dragAmount },
                    onDragEnd = {
                        when {
                            dragAccumX < -120f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipNextRef.value()
                                gestureFeedback = "Lagu berikutnya →"
                            }
                            dragAccumX > 120f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSkipPrevRef.value()
                                gestureFeedback = "← Lagu sebelumnya"
                            }
                        }
                        dragAccumX = 0f
                    },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Cockpit Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.12f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.DirectionsCar, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                            Text("Mode Berkendara", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.08f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                if (!isOnline) Icons.Rounded.WifiOff else Icons.Rounded.BluetoothAudio,
                                null,
                                tint = if (!isOnline) Color(0xFFFF8A80) else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (!isOnline) "Offline" else activeAudioDevice.name,
                                color = if (!isOnline) Color(0xFFFFB4AB) else Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, "Keluar Mode Berkendara", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }

            val trackInfoBlock: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    horizontalAlignment = if (isLandscape) Alignment.Start else Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = track?.title ?: "Belum ada lagu",
                        color = Color.White,
                        fontSize = if (isLandscape) 26.sp else 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                    )
                    Text(
                        text = track?.artistLine ?: "D'Music",
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                    )
                    if (!activeLyric.isNullOrBlank()) {
                        Text(
                            text = activeLyric,
                            color = visuals.accentOnDark,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            val transportBlock: @Composable () -> Unit = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    val prog = if (state.durationMs > 0L) (posMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(
                        progress = { prog },
                        color = visuals.accent,
                        trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipPrev()
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.SkipPrevious, "Sebelumnya", tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTogglePlayPause()
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.isBuffering) {
                                    CircularProgressIndicator(color = Color.Black, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                                } else {
                                    Icon(
                                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        "Putar atau Jeda",
                                        tint = Color.Black,
                                        modifier = Modifier.size(56.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSkipNext()
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.SkipNext, "Berikutnya", tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Geser kiri/kanan: ganti lagu · Ketuk 2×: jeda/putar",
                            color = Color.White.copy(alpha = 0.50f),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isLiked) visuals.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleLike),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    "Favorit",
                                    tint = if (isLiked) visuals.accent else Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = track?.bestThumbUrl(544),
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight(0.86f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp)),
                    )
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        trackInfoBlock(Modifier.fillMaxWidth())
                        transportBlock()
                    }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AsyncImage(
                        model = track?.bestThumbUrl(544),
                        contentDescription = track?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .fillMaxWidth(0.56f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                    )
                    trackInfoBlock(Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                }
                transportBlock()
            }
        }

        // Gesture confirmation flash
        AnimatedVisibility(
            visible = gestureFeedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            gestureFeedback?.let { label ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    modifier = Modifier.border(1.dp, visuals.accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

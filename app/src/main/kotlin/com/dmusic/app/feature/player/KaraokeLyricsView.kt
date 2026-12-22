package com.dmusic.app.feature.player

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dmusic.app.core.designsystem.AgentAlignMode
import com.dmusic.app.core.designsystem.MusicVisualizer
import com.dmusic.app.core.designsystem.InstrumentalStyle
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LyricAlignMode
import com.dmusic.app.core.designsystem.LyricFillMode
import com.dmusic.app.core.designsystem.TranslationLanguages
import com.dmusic.app.core.lyrics.LyricsParser
import com.dmusic.app.core.model.LyricLine
import com.dmusic.app.core.model.LyricPart
import com.dmusic.app.core.model.LyricSync
import com.dmusic.app.core.model.LyricsBundle
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.vault.LyricAlignChoice
import com.dmusic.app.core.vault.LyricDisplayMode
import com.dmusic.app.core.vault.UserSettings
import kotlin.math.abs
import kotlin.math.sin

/**
 * Multi-mode synced karaoke lyrics engine with:
 * - Fixed inter-word spacing on TTML word-synced lyrics
 * - Synced Karaoke Wave animation on BOTH main lyrics AND romanization (Romaji/Pinyin/KR)
 * - Clean 100% Full-Screen Immersive Karaoke mode with a subtle translucent `⋮` 3-dot trigger
 */
@Composable
fun KaraokeLyricsView(
    bundle: LyricsBundle,
    selectedSourceIndex: Int,
    positionMs: Long,
    isPlaying: Boolean,
    fullscreenMode: Boolean,
    settings: UserSettings,
    onToggleFullscreen: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectSource: (Int) -> Unit,
    onChangeLyricMode: (LyricDisplayMode) -> Unit,
    onToggleRomanization: () -> Unit,
    onToggleTranslation: () -> Unit,
    onOpenTranslationLangPicker: () -> Unit,
    onCycleLyricFont: () -> Unit,
    onAdjustOffsetMs: (Int) -> Unit,
    songOffsetMs: Int? = null,
    onRetryLyrics: () -> Unit = {},
    singEnabled: Boolean = false,
    singVocalLevel: Float = 0.15f,
    pitchSemitones: Int = 0,
    onToggleSing: () -> Unit = {},
    onSetSingVocalLevel: (Float) -> Unit = {},
    onSetPitch: (Int) -> Unit = {},
    onOpenLyricsCard: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val lyrics: LyricsData? = bundle.sources.getOrNull(selectedSourceIndex) ?: bundle.sources.firstOrNull()
    val effectiveSettings = remember(settings, songOffsetMs) {
        if (songOffsetMs != null) settings.copy(lyricOffsetMs = songOffsetMs) else settings
    }
    var showFullscreenMenu by remember(fullscreenMode) { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // In normal mode, show compact control strip; in fullscreen mode, hide EVERYTHING!
            if (!fullscreenMode) {
                LyricsControlStrip(
                    bundle = bundle,
                    selectedSourceIndex = selectedSourceIndex,
                    settings = effectiveSettings,
                    singEnabled = singEnabled,
                    hasLyricsLines = lyrics?.lines?.any { !it.isInstrumental && it.text.isNotBlank() } == true,
                    onEnterFullscreen = onToggleFullscreen,
                    onToggleSing = onToggleSing,
                    onOpenLyricsCard = onOpenLyricsCard,
                    onSelectSource = onSelectSource,
                    onChangeLyricMode = onChangeLyricMode,
                    onToggleRomanization = onToggleRomanization,
                    onToggleTranslation = onToggleTranslation,
                    onOpenTranslationLangPicker = onOpenTranslationLangPicker,
                    onCycleLyricFont = onCycleLyricFont,
                    onAdjustOffsetMs = onAdjustOffsetMs,
                )
                AnimatedVisibility(visible = singEnabled) {
                    LiveKaraokeConsoleBar(
                        vocalLevel = singVocalLevel,
                        pitchSemitones = pitchSemitones,
                        onSetVocalLevel = onSetSingVocalLevel,
                        onSetPitch = onSetPitch,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    bundle.loading && (lyrics == null || lyrics.lines.isEmpty()) -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.5.dp)
                            Spacer(Modifier.height(12.dp))
                            Text("Finding synced lyrics...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        }
                    }
                    lyrics == null || lyrics.lines.isEmpty() -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Lirik tidak ditemukan untuk lagu ini",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Diperiksa di Better Lyrics, Unison, LRCLib & YouTube Music",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onRetryLyrics),
                            ) {
                                Text(
                                    "Coba Muat Ulang Lirik",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    else -> {
                        SyncedLyricsList(
                            lyrics = lyrics,
                            positionMs = positionMs,
                            fullscreenMode = fullscreenMode,
                            settings = effectiveSettings,
                            onSeekTo = onSeekTo,
                        )
                    }
                }
            }

            // Optional subtle wave visualizer along the bottom in fullscreen karaoke
            if (fullscreenMode) {
                MusicVisualizer(
                    style = settings.visualizerStyle,
                    isPlaying = isPlaying,
                    accent = visuals.accent,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                )
            }
        }

        // In Full-Screen Immersive Karaoke mode: ONLY show a tiny subtle 3-dot button in the top-right!
        if (fullscreenMode) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = if (showFullscreenMenu) 0.65f else 0.28f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 14.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { showFullscreenMenu = !showFullscreenMenu },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (showFullscreenMenu) Icons.Rounded.Close else Icons.Rounded.MoreVert,
                        contentDescription = "Karaoke Menu",
                        tint = Color.White.copy(alpha = if (showFullscreenMenu) 0.95f else 0.58f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = showFullscreenMenu,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp, start = 16.dp, end = 16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF14111B).copy(alpha = 0.92f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Mini Playback Transport + Theme + Exit Fullscreen
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onSkipPrev) {
                                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White)
                                }
                                IconButton(onClick = onTogglePlayPause) {
                                    Icon(
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        "Play/Pause",
                                        tint = visuals.accent,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                                IconButton(onClick = onSkipNext) {
                                    Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(onClick = {
                                    showFullscreenMenu = false
                                    onOpenThemePicker()
                                }) {
                                    Icon(Icons.Rounded.Palette, "Themes", tint = Color.White)
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = visuals.accent.copy(alpha = 0.28f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            showFullscreenMenu = false
                                            onToggleFullscreen()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(Icons.Rounded.FullscreenExit, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Text("Exit Full", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        LyricsControlStrip(
                            bundle = bundle,
                            selectedSourceIndex = selectedSourceIndex,
                            settings = effectiveSettings,
                            singEnabled = singEnabled,
                            hasLyricsLines = lyrics?.lines?.any { !it.isInstrumental && it.text.isNotBlank() } == true,
                            onEnterFullscreen = null,
                            onToggleSing = onToggleSing,
                            onOpenLyricsCard = onOpenLyricsCard?.let { cb ->
                                {
                                    showFullscreenMenu = false
                                    cb()
                                }
                            },
                            onSelectSource = onSelectSource,
                            onChangeLyricMode = onChangeLyricMode,
                            onToggleRomanization = onToggleRomanization,
                            onToggleTranslation = onToggleTranslation,
                            onOpenTranslationLangPicker = {
                                showFullscreenMenu = false
                                onOpenTranslationLangPicker()
                            },
                            onCycleLyricFont = onCycleLyricFont,
                            onAdjustOffsetMs = onAdjustOffsetMs,
                        )
                        if (singEnabled) {
                            LiveKaraokeConsoleBar(
                                vocalLevel = singVocalLevel,
                                pitchSemitones = pitchSemitones,
                                onSetVocalLevel = onSetSingVocalLevel,
                                onSetPitch = onSetPitch,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsControlStrip(
    bundle: LyricsBundle,
    selectedSourceIndex: Int,
    settings: UserSettings,
    singEnabled: Boolean = false,
    hasLyricsLines: Boolean = false,
    onEnterFullscreen: (() -> Unit)?,
    onToggleSing: () -> Unit = {},
    onOpenLyricsCard: (() -> Unit)? = null,
    onSelectSource: (Int) -> Unit,
    onChangeLyricMode: (LyricDisplayMode) -> Unit,
    onToggleRomanization: () -> Unit,
    onToggleTranslation: () -> Unit,
    onOpenTranslationLangPicker: () -> Unit,
    onCycleLyricFont: () -> Unit,
    onAdjustOffsetMs: (Int) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onEnterFullscreen != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onEnterFullscreen),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Fullscreen, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text("Layar Penuh", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Live Karaoke vocal-remover toggle right in Lyrics view!
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (singEnabled) visuals.accent.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSing),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.MicOff, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Karaoke", color = Color.White, fontSize = 12.sp, fontWeight = if (singEnabled) FontWeight.SemiBold else FontWeight.Medium)
                }
            }

            // Share Lyrics Quote Card shortcut
            if (onOpenLyricsCard != null && hasLyricsLines) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenLyricsCard),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.FormatQuote, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("Kartu Lirik", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            LyricDisplayMode.entries.forEach { mode ->
                val active = settings.lyricDisplayMode == mode
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) visuals.accent.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onChangeLyricMode(mode) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (mode == LyricDisplayMode.KaraokeWave) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                        Text(
                            text = mode.label,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bundle.sources.forEachIndexed { idx, src ->
                val selected = idx == selectedSourceIndex
                val syncTag = when (src.sync) {
                    LyricSync.Word -> "Word"
                    LyricSync.Line -> "Synced"
                    LyricSync.None -> "Plain"
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectSource(idx) },
                ) {
                    Text(
                        text = "${src.provider.displayName} • $syncTag",
                        color = Color.White.copy(alpha = if (selected) 0.98f else 0.65f),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            SmallTogglePill(label = "Romaji", active = settings.showRomanization, onClick = onToggleRomanization)
            SmallTogglePill(
                label = "Translate",
                active = settings.showTranslation,
                showIcon = true,
                onClick = onToggleTranslation,
            )
            SmallTogglePill(
                label = "${TranslationLanguages.shortCode(settings.translationTargetLang)} ▾",
                active = settings.showTranslation,
                onClick = onOpenTranslationLangPicker,
            )
            SmallTogglePill(
                label = "Aa ${settings.lyricFontChoice.label}",
                active = settings.lyricFontChoice.fontKey != "theme",
                onClick = onCycleLyricFont,
            )

            Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(alpha = 0.09f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onAdjustOffsetMs(settings.lyricOffsetMs - 250) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Remove, "Delay", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = if (settings.lyricOffsetMs == 0) "0ms" else "%+dms".format(settings.lyricOffsetMs),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onAdjustOffsetMs(settings.lyricOffsetMs + 250) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, "Advance", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveKaraokeConsoleBar(
    vocalLevel: Float,
    pitchSemitones: Int,
    onSetVocalLevel: (Float) -> Unit,
    onSetPitch: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.44f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Vokal ${(vocalLevel * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    listOf(0f to "0%", 0.15f to "15%", 0.45f to "45%").forEach { (lvl, lbl) ->
                        val active = abs(vocalLevel - lvl) < 0.04f
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) visuals.accent else Color.White.copy(alpha = 0.12f))
                                .clickable { onSetVocalLevel(lvl) }
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text(lbl, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Nada", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = pitchSemitones > -6) { onSetPitch(pitchSemitones - 1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Remove, "Turunkan nada", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = if (pitchSemitones > 0) "+${pitchSemitones}st" else "${pitchSemitones}st",
                        color = if (pitchSemitones != 0) visuals.accent else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = pitchSemitones < 6) { onSetPitch(pitchSemitones + 1) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, "Naikkan nada", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
            com.dmusic.app.feature.settings.DMusicSlider(
                value = vocalLevel,
                range = 0f..1f,
                onValueChange = onSetVocalLevel,
                onValueChangeFinished = {},
            )
        }
    }
}

@Composable
private fun SmallTogglePill(
    label: String,
    active: Boolean,
    showIcon: Boolean = false,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) visuals.accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showIcon) {
                Icon(Icons.Rounded.Translate, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
            Text(
                text = label,
                color = Color.White.copy(alpha = if (active) 1f else 0.65f),
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun SyncedLyricsList(
    lyrics: LyricsData,
    positionMs: Long,
    fullscreenMode: Boolean,
    settings: UserSettings,
    onSeekTo: (Long) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val preset = visuals.preset
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    val leadMs = if (lyrics.sync == LyricSync.Word) 150L else 115L
    val effectiveMs = (positionMs + leadMs + settings.lyricOffsetMs).coerceAtLeast(0L)

    val activeIndex = remember(lyrics, effectiveMs) {
        if (lyrics.sync == LyricSync.None) -1
        else lyrics.lines.indexOfLast { effectiveMs >= it.startMs }
    }

    // Pause auto-scroll ONLY on genuine user finger drag; show a crisp floating "Sync" pill
    // so users can jump back to the currently sung lyric line with one tap!
    var userScrolledAway by remember(lyrics) { mutableStateOf(false) }
    var syncTrigger by remember(lyrics) { mutableIntStateOf(0) }
    var hasInitialAligned by remember(lyrics) { mutableStateOf(false) }

    LaunchedEffect(listState.interactionSource, lyrics) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userScrolledAway = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(300f)
        // Position active lyric slightly ABOVE center (~30% from top) so upcoming lines below are easy to predict!
        val targetOffsetPx = (viewportHeightPx * 0.30f).coerceIn(96f, viewportHeightPx * 0.38f)
        val topPad = (maxHeight * 0.24f).coerceAtLeast(80.dp)
        val bottomPad = (maxHeight * 0.62f).coerceAtLeast(220.dp)

        LaunchedEffect(activeIndex, lyrics, userScrolledAway, syncTrigger, viewportHeightPx) {
            if (activeIndex < 0 || userScrolledAway) return@LaunchedEffect

            // Wait for LazyColumn to finish first layout pass when opening mid-song
            var attempts = 0
            while (listState.layoutInfo.visibleItemsInfo.isEmpty() && attempts < 6) {
                withFrameNanos { }
                attempts++
            }

            val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIndex }
            val targetInList = listState.layoutInfo.viewportStartOffset + targetOffsetPx
            if (visibleItem != null && hasInitialAligned) {
                val delta = (visibleItem.offset - targetInList)
                if (abs(delta) > 6f) {
                    listState.animateScrollBy(
                        value = delta,
                        animationSpec = tween(
                            durationMillis = 460,
                            easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f),
                        ),
                    )
                }
            } else {
                // Jump cleanly when opening mid-song or pressing Sync from far away, then settle precisely at 30%
                val topPadPx = with(density) { topPad.toPx() }
                val rawOffset = -(targetOffsetPx - topPadPx).toInt()
                if (!hasInitialAligned) {
                    listState.scrollToItem(index = activeIndex, scrollOffset = rawOffset)
                    hasInitialAligned = true
                } else {
                    listState.animateScrollToItem(index = activeIndex, scrollOffset = rawOffset)
                }
                withFrameNanos { }
                val settled = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIndex }
                if (settled != null) {
                    val settledTarget = listState.layoutInfo.viewportStartOffset + targetOffsetPx
                    val fineDelta = settled.offset - settledTarget
                    if (abs(fineDelta) > 8f) {
                        listState.animateScrollBy(
                            value = fineDelta,
                            animationSpec = tween(300, easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)),
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topPad,
                bottom = bottomPad,
                start = if (fullscreenMode) 26.dp else 22.dp,
                end = if (fullscreenMode) 26.dp else 22.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(
                when (settings.lyricDisplayMode) {
                    LyricDisplayMode.MinimalCenter -> 28.dp
                    LyricDisplayMode.AppleFocus -> 24.dp
                    else -> 22.dp
                }
            ),
        ) {
            itemsIndexed(
                items = lyrics.lines,
                key = { idx, line -> "${idx}_${line.startMs}_${line.isInstrumental}" },
                contentType = { _, line -> if (line.isInstrumental) "inst" else "line" },
            ) { index, line ->
                val distance = if (activeIndex < 0) 0 else index - activeIndex
                val isActive = index == activeIndex && lyrics.sync != LyricSync.None
                val isPast = activeIndex >= 0 && index < activeIndex

                if (line.isInstrumental) {
                    if (isActive && preset.instrumentalStyle != InstrumentalStyle.Hidden) {
                        val progress = ((effectiveMs - line.startMs).toFloat() / line.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                        InstrumentalBreakRow(
                            style = when (settings.lyricDisplayMode) {
                                LyricDisplayMode.AppleFocus -> InstrumentalStyle.Dots
                                else -> preset.instrumentalStyle
                            },
                            progress = progress,
                            accent = visuals.accent,
                            centered = settings.lyricDisplayMode == LyricDisplayMode.MinimalCenter || preset.lyricAlign == LyricAlignMode.Center,
                        )
                    }
                } else {
                    LyricLineRow(
                        line = line,
                        sync = lyrics.sync,
                        effectiveMs = effectiveMs,
                        isActive = isActive,
                        isPast = isPast,
                        distance = distance,
                        fullscreenBoost = if (fullscreenMode) 1.14f else 1.0f,
                        settings = settings,
                        onClick = {
                            if (lyrics.sync != LyricSync.None) {
                                userScrolledAway = false
                                syncTrigger++
                                onSeekTo(line.startMs.toLong())
                            }
                        },
                    )
                }
            }

            item(key = "credits", contentType = "credits") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (lyrics.songwriters.isNotEmpty()) {
                        Text(
                            text = "Written by ${lyrics.songwriters.joinToString(", ")}",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 12.sp,
                            fontFamily = visuals.lyricFont,
                        )
                    }
                    lyrics.unisonCredit?.let { credit ->
                        val creditText = credit.submitterName?.let { "Lyrics via Unison • Submitted by $it" }
                            ?: "Lyrics via Unison"
                        Text(
                            text = creditText,
                            color = Color.White.copy(alpha = 0.36f),
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        // Floating "Sync" button whenever user manually scrolls away from the active sung line
        AnimatedVisibility(
            visible = userScrolledAway && activeIndex >= 0 && lyrics.sync != LyricSync.None,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = visuals.accent,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        userScrolledAway = false
                        syncTrigger++
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "Sinkronkan lirik",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Sync",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricLineRow(
    line: LyricLine,
    sync: LyricSync,
    effectiveMs: Long,
    isActive: Boolean,
    isPast: Boolean,
    distance: Int,
    fullscreenBoost: Float,
    settings: UserSettings,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val preset = visuals.preset
    val mode = settings.lyricDisplayMode

    val alignment: Alignment.Horizontal = when (settings.lyricAlignChoice) {
        LyricAlignChoice.Left -> Alignment.Start
        LyricAlignChoice.Center -> Alignment.CenterHorizontally
        LyricAlignChoice.Right -> Alignment.End
        LyricAlignChoice.FollowTheme -> when {
            mode == LyricDisplayMode.MinimalCenter -> Alignment.CenterHorizontally
            preset.lyricAlign == LyricAlignMode.Center -> Alignment.CenterHorizontally
            preset.lyricAlign == LyricAlignMode.Right -> Alignment.End
            line.agent == "v1000" && preset.agentAlign == AgentAlignMode.Stock -> Alignment.CenterHorizontally
            line.agent != null && line.agent != "v1" && preset.agentAlign != AgentAlignMode.Same -> Alignment.End
            else -> Alignment.Start
        }
    }
    val chosenWeight = FontWeight(settings.lyricWeightChoice.weight)
    val textAlign = when (alignment) {
        Alignment.CenterHorizontally -> TextAlign.Center
        Alignment.End -> TextAlign.End
        else -> TextAlign.Start
    }
    val horizontalArr = when (alignment) {
        Alignment.CenterHorizontally -> Arrangement.Center
        Alignment.End -> Arrangement.End
        else -> Arrangement.Start
    }

    val absDist = abs(distance)
    val targetAlpha = when {
        sync == LyricSync.None -> 0.88f
        isActive -> 1.0f
        mode == LyricDisplayMode.AppleFocus -> when {
            isPast -> 0.22f
            absDist == 1 -> 0.42f
            absDist == 2 -> 0.28f
            else -> 0.18f
        }
        mode == LyricDisplayMode.MinimalCenter -> if (isPast) 0.20f else (0.48f - absDist * 0.08f).coerceAtLeast(0.18f)
        else -> {
            val steps = if (isPast) preset.lyricPastSteps else preset.lyricUpcomingSteps
            val stepAlpha = steps.getOrNull((absDist - 1).coerceAtLeast(0))?.alpha ?: steps.lastOrNull()?.alpha
            stepAlpha ?: if (isPast) 0.30f else (preset.lyricDimAlpha + 0.12f).coerceIn(0.28f, 0.52f)
        }
    }

    val targetBlurDp = when {
        sync == LyricSync.None || isActive -> 0f
        mode == LyricDisplayMode.AppleFocus -> (absDist * 1.4f).coerceIn(1.2f, 5.5f)
        mode == LyricDisplayMode.KaraokeWave -> {
            val steps = if (isPast) preset.lyricPastSteps else preset.lyricUpcomingSteps
            val stepBlur = steps.getOrNull((absDist - 1).coerceAtLeast(0))?.blurDp ?: steps.lastOrNull()?.blurDp ?: 0f
            (stepBlur * 0.45f).coerceIn(0f, 4.0f)
        }
        else -> 0f
    }

    val targetScale = when {
        sync == LyricSync.None -> 1.0f
        isActive -> preset.lyricActiveScale.coerceIn(1.0f, 1.05f)
        else -> preset.lyricRestScale.coerceIn(0.92f, 0.98f)
    }

    val animatedAlpha by animateFloatAsState(targetAlpha, tween(280, easing = FastOutSlowInEasing), label = "lAlpha")
    val animatedScale by animateFloatAsState(targetScale, tween(220, easing = FastOutSlowInEasing), label = "lScale")
    val sungColor = preset.lyricSungColor ?: Color.White
    val dimColor = sungColor.copy(alpha = preset.lyricDimAlpha.coerceIn(0.26f, 0.50f))
    val glowColor = preset.lyricGlowColor ?: visuals.accent

    val baseFontSp = when (mode) {
        LyricDisplayMode.AppleFocus -> 28f
        LyricDisplayMode.KaraokeWave -> 26f
        LyricDisplayMode.MinimalCenter -> 24f
        LyricDisplayMode.ClassicLine -> 23f
    } * settings.lyricFontScale * fullscreenBoost

    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurDp > 0.3f) {
        Modifier.blur(targetBlurDp.dp)
    } else Modifier

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(blurMod)
            .graphicsLayer {
                alpha = animatedAlpha
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = alignment,
    ) {
        val mainParts = line.parts.filterNot { it.isBackground }
        val bgParts = line.parts.filter { it.isBackground }

        // Use real TTML/word parts when available; otherwise synthesize smooth script-aware
        // character/word sweep for line-synced Japanese, Chinese, Russian, Korean, & Latin lyrics!
        val effectiveParts = remember(line.text, line.startMs, line.durationMs, mainParts, sync) {
            if (sync == LyricSync.Word && mainParts.isNotEmpty()) {
                mainParts
            } else if (sync != LyricSync.None && line.durationMs > 0) {
                LyricsParser.buildTimedPartsForText(line.text, line.startMs, line.durationMs)
            } else emptyList()
        }

        val useWordKaraoke = isActive &&
            sync != LyricSync.None &&
            effectiveParts.isNotEmpty() &&
            mode != LyricDisplayMode.ClassicLine &&
            preset.lyricFill != LyricFillMode.Line

        if (useWordKaraoke) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = horizontalArr,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                effectiveParts.forEach { part ->
                    KaraokeWordToken(
                        part = part,
                        effectiveMs = effectiveMs,
                        fontSizeSp = baseFontSp,
                        sungColor = sungColor,
                        dimColor = dimColor,
                        glowColor = glowColor,
                        waveEnabled = mode == LyricDisplayMode.KaraokeWave && preset.lyricLetterWave,
                        sweepEnabled = preset.lyricFill == LyricFillMode.Sweep,
                        weight = chosenWeight,
                    )
                }
            }
        } else {
            val lineColor by animateColorAsState(
                targetValue = if (isActive || sync == LyricSync.None) sungColor else Color.White.copy(alpha = 0.85f),
                animationSpec = tween(220),
                label = "lineColor",
            )
            Text(
                text = line.text,
                color = lineColor,
                fontFamily = visuals.lyricFont,
                fontWeight = chosenWeight,
                fontSize = baseFontSp.sp,
                lineHeight = (baseFontSp * 1.24f).sp,
                textAlign = textAlign,
                style = if (isActive && mode == LyricDisplayMode.KaraokeWave) {
                    TextStyle(shadow = Shadow(color = glowColor.copy(alpha = 0.45f), blurRadius = 18f))
                } else TextStyle.Default,
            )
        }

        // Background vocals row
        if (bgParts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = bgParts.joinToString("") { it.text }.trim(),
                color = Color.White.copy(alpha = if (isActive) 0.65f else 0.38f),
                fontFamily = visuals.lyricFont,
                fontSize = (baseFontSp * 0.64f).sp,
                fontWeight = FontWeight.Medium,
                fontStyle = FontStyle.Italic,
                textAlign = textAlign,
            )
        }

        // Romanization — NOW WITH SYNCED KARAOKE WAVE SWEEP just like Aeri!
        if (settings.showRomanization && !line.romanization.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            val romanFontSp = (baseFontSp * 0.58f).coerceIn(13f, 19f)
            val romanParts = remember(line.romanization, line.startMs, line.durationMs) {
                LyricsParser.buildTimedPartsForText(line.romanization, line.startMs, line.durationMs)
            }
            if (isActive && settings.karaokeRomanization && sync != LyricSync.None && romanParts.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = horizontalArr,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    romanParts.forEach { rPart ->
                        KaraokeWordToken(
                            part = rPart,
                            effectiveMs = effectiveMs,
                            fontSizeSp = romanFontSp,
                            sungColor = visuals.accentOnDark,
                            dimColor = Color.White.copy(alpha = 0.38f),
                            glowColor = visuals.accentOnDark,
                            waveEnabled = mode == LyricDisplayMode.KaraokeWave,
                            sweepEnabled = true,
                            weight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                LyricDecorationLine(
                    text = line.romanization,
                    isPill = preset.lyricRomanPill,
                    isActive = isActive,
                    fontSizeSp = romanFontSp,
                    textAlign = textAlign,
                    accent = visuals.accentOnDark,
                )
            }
        }

        // Translation
        if (settings.showTranslation && !line.translation.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            LyricDecorationLine(
                text = line.translation,
                isPill = preset.lyricTransPill,
                isActive = isActive,
                fontSizeSp = (baseFontSp * 0.56f).coerceIn(12f, 18f),
                textAlign = textAlign,
                accent = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KaraokeFlowingMiniLine(
    line: LyricLine,
    sync: LyricSync,
    effectiveMs: Long,
    fontSizeSp: Float,
    showOriginal: Boolean,
    showRomanization: Boolean,
    showTranslation: Boolean,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val preset = visuals.preset
    val sungColor = preset.lyricSungColor ?: Color.White
    val dimColor = sungColor.copy(alpha = 0.36f)
    val glowColor = preset.lyricGlowColor ?: visuals.accent

    val mainParts = remember(line.parts) { line.parts.filterNot { it.isBackground } }
    val lineDuration = line.durationMs.takeIf { it > 0 } ?: 3200
    val effectiveMainParts = remember(line.text, line.startMs, lineDuration, mainParts, sync) {
        if (sync == LyricSync.Word && mainParts.isNotEmpty()) {
            mainParts
        } else if (line.text.isNotBlank()) {
            LyricsParser.buildTimedPartsForText(line.text, line.startMs, lineDuration)
        } else emptyList()
    }

    val hasOrig = showOriginal && line.text.isNotBlank()
    val romText = line.romanization?.takeIf { showRomanization && it.isNotBlank() && it != line.text }
    val transText = line.translation?.takeIf { showTranslation && it.isNotBlank() && it != line.text }

    val primaryIsRoman = !hasOrig && romText != null
    val primaryIsTrans = !hasOrig && romText == null && transText != null

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            hasOrig -> {
                if (effectiveMainParts.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        effectiveMainParts.forEach { part ->
                            KaraokeWordToken(
                                part = part,
                                effectiveMs = effectiveMs,
                                fontSizeSp = fontSizeSp,
                                sungColor = sungColor,
                                dimColor = dimColor,
                                glowColor = glowColor,
                                waveEnabled = true,
                                sweepEnabled = true,
                                weight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    Text(
                        text = line.text,
                        color = sungColor,
                        fontFamily = visuals.lyricFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.28f).sp,
                        textAlign = TextAlign.Center,
                        style = TextStyle(shadow = Shadow(color = glowColor.copy(alpha = 0.45f), blurRadius = 14f)),
                    )
                }
            }
            primaryIsRoman -> {
                val rParts = remember(romText, line.startMs, lineDuration) {
                    LyricsParser.buildTimedPartsForText(romText, line.startMs, lineDuration)
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    rParts.forEach { part ->
                        KaraokeWordToken(
                            part = part,
                            effectiveMs = effectiveMs,
                            fontSizeSp = fontSizeSp,
                            sungColor = sungColor,
                            dimColor = dimColor,
                            glowColor = glowColor,
                            waveEnabled = true,
                            sweepEnabled = true,
                            weight = FontWeight.Bold,
                        )
                    }
                }
            }
            primaryIsTrans -> {
                val tParts = remember(transText, line.startMs, lineDuration) {
                    LyricsParser.buildTimedPartsForText(transText, line.startMs, lineDuration)
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    tParts.forEach { part ->
                        KaraokeWordToken(
                            part = part,
                            effectiveMs = effectiveMs,
                            fontSizeSp = fontSizeSp,
                            sungColor = sungColor,
                            dimColor = dimColor,
                            glowColor = glowColor,
                            waveEnabled = true,
                            sweepEnabled = true,
                            weight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        if (hasOrig && romText != null) {
            val rFont = (fontSizeSp * 0.68f).coerceIn(12f, 18f)
            val rParts = remember(romText, line.startMs, lineDuration) {
                LyricsParser.buildTimedPartsForText(romText, line.startMs, lineDuration)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                rParts.forEach { rPart ->
                    KaraokeWordToken(
                        part = rPart,
                        effectiveMs = effectiveMs,
                        fontSizeSp = rFont,
                        sungColor = visuals.accentOnDark,
                        dimColor = Color.White.copy(alpha = 0.34f),
                        glowColor = visuals.accentOnDark,
                        waveEnabled = false,
                        sweepEnabled = true,
                        weight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if ((hasOrig || primaryIsRoman) && transText != null) {
            Text(
                text = transText,
                color = Color.White.copy(alpha = 0.76f),
                fontFamily = visuals.lyricFont,
                fontSize = (fontSizeSp * 0.68f).coerceIn(12f, 18f).sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                style = TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 8f)),
            )
        }
    }
}

@Composable
private fun KaraokeWordToken(
    part: LyricPart,
    effectiveMs: Long,
    fontSizeSp: Float,
    sungColor: Color,
    dimColor: Color,
    glowColor: Color,
    waveEnabled: Boolean,
    sweepEnabled: Boolean,
    weight: FontWeight = FontWeight.ExtraBold,
) {
    val visuals = LocalAppVisuals.current
    val dur = part.durationMs.coerceAtLeast(120).toFloat()
    val elapsed = (effectiveMs - part.startMs).toFloat()
    val rawProgress = ((elapsed + dur * 0.10f) / (dur * 1.18f)).coerceIn(0f, 1f)
    val isCurrentlySung = elapsed >= -80f && elapsed <= dur + 260f

    val liftPx = if (waveEnabled && isCurrentlySung) {
        val wave = sin(rawProgress * Math.PI).toFloat()
        -5.0f * wave
    } else if (waveEnabled && rawProgress >= 1f) {
        -1.2f
    } else 0f

    val wordScale = if (waveEnabled && dur >= 1100f && isCurrentlySung) {
        1f + 0.055f * sin(rawProgress * Math.PI).toFloat()
    } else 1f

    val glowRadius = if (isCurrentlySung) (16f * sin(rawProgress * Math.PI).toFloat()).coerceAtLeast(4f) else 0f

    val style = when {
        !sweepEnabled -> TextStyle(
            color = if (rawProgress > 0.1f) sungColor else dimColor,
            shadow = if (glowRadius > 0f) Shadow(glowColor.copy(alpha = 0.55f), blurRadius = glowRadius) else null,
        )
        rawProgress <= 0f -> TextStyle(color = dimColor)
        rawProgress >= 1f -> TextStyle(
            color = sungColor,
            shadow = if (glowRadius > 0f) Shadow(glowColor.copy(alpha = 0.35f), blurRadius = glowRadius) else null,
        )
        else -> {
            val edge = rawProgress.coerceIn(0.02f, 0.98f)
            val soft = (edge + 0.16f).coerceAtMost(1f)
            TextStyle(
                brush = Brush.horizontalGradient(
                    0f to sungColor,
                    edge to sungColor,
                    soft to dimColor,
                    1f to dimColor,
                ),
                shadow = Shadow(glowColor.copy(alpha = 0.55f), blurRadius = glowRadius),
            )
        }
    }

    Text(
        text = part.text,
        fontFamily = visuals.lyricFont,
        fontWeight = weight,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * 1.24f).sp,
        style = style,
        modifier = Modifier.graphicsLayer {
            translationY = liftPx
            scaleX = wordScale
            scaleY = wordScale
        },
    )
}

@Composable
private fun LyricDecorationLine(
    text: String,
    isPill: Boolean,
    isActive: Boolean,
    fontSizeSp: Float,
    textAlign: TextAlign,
    accent: Color,
) {
    val visuals = LocalAppVisuals.current
    if (isPill) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White.copy(alpha = if (isActive) 0.16f else 0.08f),
        ) {
            Text(
                text = text,
                color = Color.White.copy(alpha = if (isActive) 0.92f else 0.62f),
                fontFamily = visuals.lyricFont,
                fontSize = fontSizeSp.sp,
                textAlign = textAlign,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    } else {
        Text(
            text = text,
            color = if (isActive) accent.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.56f),
            fontFamily = visuals.lyricFont,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            textAlign = textAlign,
        )
    }
}

@Composable
private fun InstrumentalBreakRow(
    style: InstrumentalStyle,
    progress: Float,
    accent: Color,
    centered: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "inst")
    val pulse by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (style) {
            InstrumentalStyle.Dots -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        val threshold = i / 3f
                        val dotFill = ((progress - threshold) * 3f).coerceIn(0f, 1f)
                        val scale = 0.85f + 0.30f * dotFill * pulse
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f + 0.72f * dotFill)),
                        )
                    }
                }
            }
            InstrumentalStyle.Ring -> {
                Canvas(modifier = Modifier.size(30.dp)) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            InstrumentalStyle.Note, InstrumentalStyle.Glyph -> {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = "Instrumental",
                    tint = Color.White.copy(alpha = 0.45f + 0.55f * pulse),
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            scaleX = 0.9f + 0.15f * pulse
                            scaleY = 0.9f + 0.15f * pulse
                        },
                )
            }
            InstrumentalStyle.Hidden -> Unit
        }
    }
}

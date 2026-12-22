package com.dmusic.app

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dmusic.app.core.designsystem.AnimatedBackdrop
import com.dmusic.app.core.designsystem.AppTheme
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.rememberAlbumColors
import com.dmusic.app.core.model.LyricLine
import com.dmusic.app.core.model.LyricSync
import com.dmusic.app.core.player.AppForegroundTracker
import com.dmusic.app.core.vault.LockscreenClockStyle
import com.dmusic.app.core.vault.LockscreenLyricMode
import com.dmusic.app.core.vault.LockscreenStyle
import com.dmusic.app.core.vault.ThemeAppearanceMode
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated customizable Lockscreen Player Activity for D'Music.
 * Shows smoothly over the Android keyguard when enabled in Settings, or on-demand as a live preview.
 */
class LockScreenActivity : ComponentActivity() {
    private var unlockReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val isPreview = intent?.getBooleanExtra(EXTRA_PREVIEW, false) == true
        if (!isPreview) {
            val recv = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_USER_PRESENT) {
                        finish()
                    }
                }
            }
            unlockReceiver = recv
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(recv, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(recv, filter)
            }
        }

        val container = (application as MusicApplication).container
        setContent {
            val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = com.dmusic.app.core.vault.UserSettings())
            val playback by container.playerController.state.collectAsStateWithLifecycle()
            val posMs by container.playerController.positionMs.collectAsStateWithLifecycle()
            val themes by container.themesFlow.collectAsStateWithLifecycle()
            val preset = remember(themes, settings.themeId) {
                themes.firstOrNull { it.id == settings.themeId } ?: container.themes.first()
            }
            val albumColors = rememberAlbumColors(playback.currentTrack?.bestThumbUrl(544))

            AppTheme(
                preset = preset,
                appearanceMode = ThemeAppearanceMode.Dark,
                appLanguage = settings.appLanguage,
                appFontChoice = settings.appFontChoice,
                lyricFontChoice = settings.lyricFontChoice,
                dynamicAlbumAccent = settings.dynamicAlbumAccent,
                albumColors = albumColors,
            ) {
                LockScreenPlayerContent(
                    isPreview = isPreview,
                    settings = settings,
                    playback = playback,
                    positionMs = posMs,
                    onTogglePlayPause = container.playerController::togglePlayPause,
                    onSkipPrev = container.playerController::skipPrevious,
                    onSkipNext = container.playerController::skipNext,
                    onToggleLike = container.playerController::toggleLikeCurrent,
                    onDismiss = {
                        if (!isPreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            if (km?.isKeyguardLocked == true) {
                                km.requestDismissKeyguard(this, null)
                            }
                        }
                        finish()
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppForegroundTracker.isLockscreenVisible = true
    }

    override fun onPause() {
        AppForegroundTracker.isLockscreenVisible = false
        super.onPause()
    }

    override fun onDestroy() {
        AppForegroundTracker.isLockscreenVisible = false
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
        unlockReceiver = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PREVIEW = "dmusic_lockscreen_preview"

        fun createIntent(context: Context, preview: Boolean = false): Intent =
            Intent(context, LockScreenActivity::class.java).apply {
                putExtra(EXTRA_PREVIEW, preview)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                )
            }
    }
}

@Composable
private fun LockScreenPlayerContent(
    isPreview: Boolean,
    settings: com.dmusic.app.core.vault.UserSettings,
    playback: com.dmusic.app.core.player.PlaybackUiState,
    positionMs: Long,
    onTogglePlayPause: () -> Unit,
    onSkipPrev: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleLike: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val track = playback.currentTrack
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val clockText = remember(nowMs) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs)) }
    val dateText = remember(nowMs, settings.appLanguage) {
        val loc = if (settings.appLanguage == com.dmusic.app.core.vault.AppLanguage.Indonesia) Locale("id", "ID") else Locale.getDefault()
        SimpleDateFormat("EEEE, d MMMM", loc).format(Date(nowMs))
    }

    // Active synced lyric index calculation (respects song lyric offset; never freezes on last line for plain lyrics)
    val lyricData = playback.activeLyrics
    val effectiveOffset = playback.songLyricOffsetMs ?: settings.lyricOffsetMs
    val lyricPosMs = (positionMs + effectiveOffset - if (playback.videoMode) playback.videoOffsetMs else 0L).coerceAtLeast(0L)
    val activeLyricIdx = remember(lyricData, lyricPosMs / 120L) {
        if (lyricData == null || lyricData.sync == LyricSync.None) return@remember -1
        val lines = lyricData.lines
        if (lines.isEmpty()) -1
        else lines.indexOfLast { !it.isInstrumental && it.startMs <= lyricPosMs }.coerceAtLeast(-1)
    }
    val thumbUrl = track?.bestThumbUrl(720)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY < -140f) {
                            onDismiss()
                        }
                        dragOffsetY = 0f
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0 || dragOffsetY < 0f) {
                            dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(0f)
                        }
                    },
                )
            }
            .graphicsLayer {
                translationY = dragOffsetY * 0.45f
                alpha = (1f + dragOffsetY / 700f).coerceIn(0.45f, 1f)
            },
    ) {
        // Background style
        when (settings.lockscreenStyle) {
            LockscreenStyle.MinimalDark -> {
                Box(Modifier.fillMaxSize().background(Color(0xFF050507)))
            }
            LockscreenStyle.FullPoster -> {
                if (!thumbUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.56f),
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Black.copy(alpha = 0.84f),
                                    Color.Black.copy(alpha = 0.96f),
                                )
                            )
                        ),
                )
            }
            LockscreenStyle.BlurCover -> {
                AnimatedBackdrop(
                    preset = visuals.preset,
                    albumColors = visuals.albumColors,
                    artworkUrl = thumbUrl,
                    animate = false,
                    isNowPlaying = true,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!thumbUrl.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(42.dp)
                            .alpha(0.32f),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.38f),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.72f),
                                )
                            )
                        ),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 26.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Preview badge / Clock
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isPreview) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                "Pratinjau Layar Kunci",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                when (settings.lockscreenClockStyle) {
                    LockscreenClockStyle.LargeCenter -> {
                        Text(
                            text = clockText,
                            color = Color.White,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-2).sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            text = dateText,
                            color = Color.White.copy(alpha = 0.76f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    LockscreenClockStyle.CompactTop -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = clockText,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Text("·", color = Color.White.copy(alpha = 0.45f), fontSize = 18.sp)
                            Text(dateText, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                        }
                    }
                    LockscreenClockStyle.Hidden -> Spacer(Modifier.height(8.dp))
                }
            }

            // Centerpiece: Album Art (hidden in FullPoster mode so full artwork breathes!) + Optional Synced Lyrics
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (settings.lockscreenStyle != LockscreenStyle.FullPoster && !thumbUrl.isNullOrBlank()) {
                    val artMaxW = if (settings.lockscreenLyricMode == LockscreenLyricMode.MultiLine) 170.dp else 220.dp
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .widthIn(max = artMaxW)
                            .fillMaxWidth(0.60f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp)),
                    )
                    Spacer(Modifier.height(18.dp))
                }

                // Customizable Lockscreen Synced Lyrics!
                if (settings.lockscreenLyricMode != LockscreenLyricMode.Off && lyricData != null && activeLyricIdx >= 0) {
                    val lines = lyricData.lines
                    val activeLine = lines[activeLyricIdx]
                    val prevLine = lines.getOrNull(activeLyricIdx - 1)?.takeIf { !it.isInstrumental }
                    val nextLine = lines.getOrNull(activeLyricIdx + 1)?.takeIf { !it.isInstrumental }
                    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

                    AnimatedContent(
                        targetState = activeLyricIdx,
                        transitionSpec = {
                            (fadeIn(tween(260, easing = ease)) + slideInVertically(tween(280, easing = ease)) { it / 3 }) togetherWith
                                (fadeOut(tween(180, easing = ease)) + slideOutVertically(tween(200, easing = ease)) { -it / 3 })
                        },
                        label = "lockscreen_lyric",
                    ) { idx ->
                        val cur = lines.getOrNull(idx) ?: activeLine
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (settings.lockscreenLyricMode == LockscreenLyricMode.MultiLine && prevLine != null) {
                                Text(
                                    text = prevLine.text,
                                    color = Color.White.copy(alpha = 0.38f),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = cur.text,
                                color = Color.White,
                                fontSize = if (settings.lockscreenLyricMode == LockscreenLyricMode.MultiLine) 18.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (settings.lockscreenShowRomanization && !cur.romanization.isNullOrBlank()) {
                                Text(
                                    text = cur.romanization,
                                    color = visuals.accent.copy(alpha = 0.92f),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (settings.lockscreenShowTranslation && !cur.translation.isNullOrBlank()) {
                                Text(
                                    text = cur.translation,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (settings.lockscreenLyricMode == LockscreenLyricMode.MultiLine && nextLine != null) {
                                Text(
                                    text = nextLine.text,
                                    color = Color.White.copy(alpha = 0.42f),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom transport controls & swipe-up unlock cue
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (track != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.artistLine,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val prog = if (playback.durationMs > 0L) (positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(
                        progress = { prog },
                        color = visuals.accent,
                        trackColor = Color.White.copy(alpha = 0.20f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                    )

                    val isLiked = track.id in playback.likedIds
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onToggleLike) {
                            Icon(
                                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                "Favorit",
                                tint = if (isLiked) visuals.accent else Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(onClick = onSkipPrev) {
                            Icon(Icons.Rounded.SkipPrevious, "Sebelumnya", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(58.dp),
                            onClick = onTogglePlayPause,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    "Putar/Jeda",
                                    tint = Color(0xFF0E0D14),
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        IconButton(onClick = onSkipNext) {
                            Icon(Icons.Rounded.SkipNext, "Berikutnya", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.size(48.dp))
                    }
                } else {
                    Text("Tidak ada lagu yang diputar", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                }

                // Swipe-up cue
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isPreview) "Geser ke atas untuk menutup pratinjau" else "Geser ke atas untuk membuka layar",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

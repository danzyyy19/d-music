package com.dmusic.app.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dmusic.app.core.network.TrackHeatmap
import com.dmusic.app.core.vault.BannerStyle
import com.dmusic.app.core.vault.LogoStyle
import com.dmusic.app.core.vault.SeekbarWaveStyle
import com.dmusic.app.core.vault.VisualizerStyle
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 100% original D'Music vector brand marks (D'Music Wave, D'Music Vinyl, D'Music Minimal) —
 * completely distinct from any third-party trademarked music service logo.
 */
@Composable
fun AppBrandLogo(
    style: LogoStyle,
    size: Dp = 36.dp,
    accent: Color = LocalAppVisuals.current.accent,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = minOf(w, h) / 2f
        val center = Offset(w / 2f, h / 2f)

        fun drawDWaveMark(strokeColor: Color) {
            val barW = w * 0.088f
            val bars = listOf(0.26f to 0.24f, 0.40f to 0.48f, 0.54f to 0.34f)
            bars.forEach { (xFrac, hFrac) ->
                val bh = h * hFrac
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(w * xFrac - barW / 2f, center.y - bh / 2f),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
            val arc = Path().apply {
                moveTo(w * 0.63f, center.y - h * 0.23f)
                cubicTo(
                    w * 0.84f, center.y - h * 0.23f,
                    w * 0.86f, center.y + h * 0.23f,
                    w * 0.63f, center.y + h * 0.23f,
                )
            }
            drawPath(
                path = arc,
                color = strokeColor,
                style = Stroke(width = w * 0.095f, cap = StrokeCap.Round),
            )
        }

        when (style) {
            LogoStyle.Wave -> {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFEB334F), Color(0xFFC9213C))
                    ),
                    cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                )
                drawDWaveMark(Color.White)
            }
            LogoStyle.VinylEmblem -> {
                drawCircle(
                    color = Color(0xFF17161C),
                    radius = r,
                    center = center,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = r * 0.92f,
                    center = center,
                    style = Stroke(width = r * 0.06f),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = r * 0.82f,
                    center = center,
                    style = Stroke(width = r * 0.05f),
                )
                drawDWaveMark(Color.White)
            }
            LogoStyle.MinimalMono -> {
                drawRoundRect(
                    color = accent.copy(alpha = 0.14f),
                    cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.72f),
                    cornerRadius = CornerRadius(r * 0.56f, r * 0.56f),
                    style = Stroke(width = r * 0.08f),
                )
                drawDWaveMark(accent)
            }
        }
    }
}

/**
 * Customizable hero banner for Home screen that genuinely honors BOTH the active 30+ App Themes
 * (accent, surface, border frame, corner radius, light/dark mode) AND the chosen [BannerStyle].
 */
@Composable
fun HomeHeroBanner(
    style: BannerStyle,
    customImagePath: String,
    artworkUrl: String?,
    title: String,
    subtitle: String,
    isPlaying: Boolean = false,
    onBannerClick: () -> Unit = {},
    onCustomizeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (style == BannerStyle.Hidden) return
    val visuals = LocalAppVisuals.current
    val preset = visuals.preset
    val radius = preset.panelRadiusDp.coerceIn(14f, 26f).dp
    val shape = RoundedCornerShape(radius)

    val themePrimary = preset.staticAccentColor ?: visuals.accent
    val themeSecondary = preset.secondaryGlowColor ?: visuals.surfaceElevated

    val gradientColors = when (style) {
        BannerStyle.ThemeMatch -> if (visuals.isLight) {
            listOf(
                themePrimary.copy(alpha = 0.22f),
                visuals.surface,
            )
        } else {
            listOf(
                themePrimary.copy(alpha = 0.42f),
                themeSecondary.copy(alpha = 0.55f),
                preset.bgSolid,
            )
        }
        BannerStyle.AuroraViolet -> listOf(Color(0xFF4C2889), Color(0xFF28174E), Color(0xFF151026))
        BannerStyle.MidnightCrimson -> listOf(Color(0xFF7A1C33), Color(0xFF421220), Color(0xFF190C11))
        BannerStyle.CyberTeal -> listOf(Color(0xFF0E5A6D), Color(0xFF103244), Color(0xFF0B1822))
        BannerStyle.SunsetGold -> listOf(Color(0xFF7D4917), Color(0xFF472811), Color(0xFF1C130C))
        BannerStyle.AlbumDynamic -> if (visuals.isLight) {
            listOf(visuals.surfaceElevated, visuals.surface)
        } else {
            listOf(themePrimary.copy(alpha = 0.34f), visuals.surfaceElevated, visuals.surface)
        }
        BannerStyle.CustomImage, BannerStyle.Hidden -> listOf(visuals.surfaceElevated, visuals.surface)
    }

    val borderColor = when (preset.coverFrameStyle) {
        CoverFrameStyle.NeonGlow -> visuals.accent.copy(alpha = 0.65f)
        CoverFrameStyle.GlassFrame -> Color.White.copy(alpha = if (visuals.isLight) 0.35f else 0.24f)
        CoverFrameStyle.MaterialExpressive -> visuals.accent.copy(alpha = 0.40f)
        else -> visuals.text.copy(alpha = preset.borderAlpha.coerceIn(0.08f, 0.24f))
    }

    val fullBleedPhoto: Any? = when {
        style == BannerStyle.CustomImage && customImagePath.isNotBlank() && File(customImagePath).exists() -> File(customImagePath)
        style == BannerStyle.AlbumDynamic && !artworkUrl.isNullOrBlank() -> artworkUrl
        else -> null
    }
    val showInsetCover = fullBleedPhoto == null && !artworkUrl.isNullOrBlank()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(118.dp)
            .clip(shape)
            .background(Brush.linearGradient(gradientColors))
            .border(width = if (preset.coverFrameStyle == CoverFrameStyle.NeonGlow) 1.3.dp else 0.9.dp, color = borderColor, shape = shape)
            .clickable(onClick = onBannerClick),
    ) {
        if (fullBleedPhoto != null) {
            AsyncImage(
                model = fullBleedPhoto,
                contentDescription = "Banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Theme-tinted overlay scrim so changing app theme visibly transforms AlbumDynamic too!
            val scrimBase = if (style == BannerStyle.AlbumDynamic) {
                preset.bgSolid.copy(alpha = 0.78f)
            } else {
                Color.Black.copy(alpha = 0.72f)
            }
            val scrimAccent = if (style == BannerStyle.AlbumDynamic) {
                themePrimary.copy(alpha = 0.30f)
            } else {
                Color.Black.copy(alpha = 0.35f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                scrimBase,
                                scrimAccent,
                                preset.bgSolid.copy(alpha = 0.56f),
                            )
                        )
                    )
            )
        }

        val usesDarkBackdrop = fullBleedPhoto != null ||
            style in setOf(BannerStyle.AuroraViolet, BannerStyle.MidnightCrimson, BannerStyle.CyberTeal, BannerStyle.SunsetGold) ||
            !visuals.isLight
        val titleColor = if (usesDarkBackdrop) Color.White else visuals.text
        val subtitleColor = if (usesDarkBackdrop) Color.White.copy(alpha = 0.78f) else visuals.textDim
        val editBg = if (usesDarkBackdrop) Color.Black.copy(alpha = 0.36f) else visuals.text.copy(alpha = 0.08f)
        val editTint = if (usesDarkBackdrop) Color.White.copy(alpha = 0.92f) else visuals.text

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showInsetCover) {
                val thumbShape = if (preset.coverShape == CoverShape.Record) CircleShape else RoundedCornerShape(12.dp)
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(thumbShape)
                        .border(1.dp, if (usesDarkBackdrop) Color.White.copy(alpha = 0.22f) else visuals.text.copy(alpha = 0.14f), thumbShape),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (isPlaying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(visuals.accent),
                        )
                        Text(
                            text = "Sedang diputar",
                            color = if (usesDarkBackdrop) Color.White.copy(alpha = 0.72f) else visuals.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = subtitleColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = editBg,
                modifier = Modifier
                    .align(Alignment.Top)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCustomizeClick),
            ) {
                Box(modifier = Modifier.padding(8.dp)) {
                    Icon(Icons.Rounded.Edit, "Atur banner", tint = editTint, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Custom polished seekbar with 4 user-selectable wave styles (Squiggly Wave, Straight Sleek,
 * Bar Waveform, Neon Glow) replacing the chunky default Material 3 slider.
 */
@Composable
fun WaveSeekbar(
    progress: Float,
    isPlaying: Boolean,
    style: SeekbarWaveStyle,
    accent: Color,
    onSeekPreview: (Float) -> Unit,
    onSeekCommit: (Float) -> Unit,
    onSeekCancel: () -> Unit = {},
    heatmap: TrackHeatmap? = null,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(progress) }
    val shown = (if (dragging) dragFrac else progress).coerceIn(0f, 1f)
    val onSeekPreviewState = androidx.compose.runtime.rememberUpdatedState(onSeekPreview)
    val onSeekCommitState = androidx.compose.runtime.rememberUpdatedState(onSeekCommit)
    val onSeekCancelState = androidx.compose.runtime.rememberUpdatedState(onSeekCancel)

    val waveAmp by animateFloatAsState(
        targetValue = if (isPlaying && style == SeekbarWaveStyle.Squiggly) 1f else 0f,
        animationSpec = tween(420),
        label = "amp",
    )
    val inf = rememberInfiniteTransition(label = "seekwave")
    val phase by if (isPlaying && style == SeekbarWaveStyle.Squiggly) {
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
            label = "wavePhase",
        )
    } else remember { mutableFloatStateOf(0f) }

    val waveformHeights = remember {
        List(44) { i ->
            val v = 0.28f + 0.68f * abs(sin(i * 0.67f + 0.4f) * cos(i * 0.29f))
            v.coerceIn(0.22f, 1.0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekCommitState.value(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFrac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekPreviewState.value(dragFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFrac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekPreviewState.value(dragFrac)
                    },
                    onDragEnd = {
                        dragging = false
                        onSeekCommitState.value(dragFrac)
                    },
                    onDragCancel = {
                        dragging = false
                        onSeekCancelState.value()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val cy = size.height / 2f
            val splitX = w * shown

            // Subtle Most-Replayed heatmap silhouette above seekbar (ported from ytm-rs heatmap.rs)
            if (heatmap != null && heatmap.points.size >= 8) {
                val maxPeakH = (cy - 3.dp.toPx()).coerceAtLeast(4f)
                val samples = 64
                val fillPath = Path().apply {
                    moveTo(0f, cy)
                    for (i in 0..samples) {
                        val frac = i.toFloat() / samples
                        val hVal = heatmap.at(frac)
                        lineTo(frac * w, cy - hVal * maxPeakH)
                    }
                    lineTo(w, cy)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.03f),
                        ),
                        startY = cy - maxPeakH,
                        endY = cy,
                    ),
                )
            }

            when (style) {
                SeekbarWaveStyle.Squiggly -> {
                    // Inactive straight track
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(splitX, cy),
                        end = Offset(w, cy),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    // Active squiggly sine wave
                    val path = Path()
                    val stepPx = 3f
                    val ampPx = 4.2.dp.toPx() * waveAmp
                    val wavelengthPx = 24.dp.toPx()
                    var x = 0f
                    while (x <= splitX) {
                        val y = cy + sin((x / wavelengthPx) * (2f * PI.toFloat()) - phase) * ampPx
                        if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += stepPx
                    }
                    if (splitX > 0f) {
                        val endY = cy + sin((splitX / wavelengthPx) * (2f * PI.toFloat()) - phase) * ampPx
                        path.lineTo(splitX, endY)
                        drawPath(
                            path = path,
                            color = Color.White,
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    // Crisp tactile circular thumb
                    val thumbR = if (dragging) 7.dp.toPx() else 5.dp.toPx()
                    drawCircle(color = Color.White, radius = thumbR, center = Offset(splitX, cy))
                }

                SeekbarWaveStyle.SleekLine -> {
                    val hTrack = if (dragging) 6.dp.toPx() else 4.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(0f, cy - hTrack / 2f),
                        size = Size(w, hTrack),
                        cornerRadius = CornerRadius(hTrack / 2f, hTrack / 2f),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, cy - hTrack / 2f),
                        size = Size(splitX.coerceAtLeast(hTrack), hTrack),
                        cornerRadius = CornerRadius(hTrack / 2f, hTrack / 2f),
                    )
                    if (dragging) {
                        drawCircle(color = Color.White, radius = 7.dp.toPx(), center = Offset(splitX, cy))
                    }
                }

                SeekbarWaveStyle.WaveformBars -> {
                    val count = waveformHeights.size
                    val slotW = w / count
                    val barW = (slotW * 0.56f).coerceAtLeast(2.dp.toPx())
                    val maxH = size.height * 0.78f
                    waveformHeights.forEachIndexed { idx, hFrac ->
                        val bx = idx * slotW + (slotW - barW) / 2f
                        val bh = maxH * hFrac
                        val filled = (bx + barW / 2f) <= splitX
                        drawRoundRect(
                            color = if (filled) Color.White else Color.White.copy(alpha = 0.24f),
                            topLeft = Offset(bx, cy - bh / 2f),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    }
                }

                SeekbarWaveStyle.GlowLine -> {
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(0f, cy),
                        end = Offset(w, cy),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    // Subtle warm accent halo
                    drawLine(
                        color = accent.copy(alpha = 0.24f),
                        start = Offset(0f, cy),
                        end = Offset(splitX, cy),
                        strokeWidth = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = accent,
                        start = Offset(0f, cy),
                        end = Offset(splitX, cy),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(color = Color.White, radius = if (dragging) 7.dp.toPx() else 5.dp.toPx(), center = Offset(splitX, cy))
                }
            }
        }
    }
}

/**
 * Customizable live music visualizer (Bars, Ribbon Wave, Album Pulse, Orbit Dots)
 * rendered smoothly along the bottom of Now Playing or Full-Screen Karaoke!
 */
@Composable
fun MusicVisualizer(
    style: VisualizerStyle,
    isPlaying: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    if (style == VisualizerStyle.Off) return
    val inf = rememberInfiniteTransition(label = "viz")
    val t by if (isPlaying) {
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "vizT",
        )
    } else remember { mutableFloatStateOf(0f) }

    val energy by animateFloatAsState(if (isPlaying) 1f else 0.14f, tween(360), label = "vizEnergy")

    Canvas(modifier = modifier.fillMaxWidth().height(36.dp)) {
        val w = size.width
        val h = size.height
        val cy = h / 2f

        when (style) {
            VisualizerStyle.Bars -> {
                val bars = 30
                val slot = w / bars
                val barW = slot * 0.48f
                for (i in 0 until bars) {
                    val norm = i.toFloat() / bars
                    val env = sin(norm * PI).toFloat()
                    val wave = 0.25f + 0.75f * abs(sin(t * 2f + i * 0.55f) * cos(t * 1.3f - i * 0.28f))
                    val bh = (h * 0.88f * wave * (0.35f + 0.65f * env) * energy).coerceAtLeast(3.dp.toPx())
                    val x = i * slot + (slot - barW) / 2f
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), accent.copy(alpha = 0.55f))),
                        topLeft = Offset(x, h - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }
            VisualizerStyle.Ribbon -> {
                listOf(1.0f to 0.75f, 1.5f to 0.42f).forEachIndexed { idx, (freq, alpha) ->
                    val path = Path()
                    val steps = 64
                    for (s in 0..steps) {
                        val frac = s.toFloat() / steps
                        val x = frac * w
                        val env = sin(frac * PI).toFloat()
                        val y = cy + sin(frac * 4f * PI.toFloat() * freq + t * (idx + 1) * 1.6f) * (h * 0.38f * env * energy)
                        if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = if (idx == 0) accent.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            VisualizerStyle.Pulse -> {
                val bars = 24
                val slot = w / bars
                val barW = slot * 0.45f
                for (i in 0 until bars) {
                    val wave = 0.2f + 0.8f * abs(sin(t * 1.8f + i * 0.42f))
                    val bh = (h * 0.75f * wave * energy).coerceAtLeast(3.dp.toPx())
                    val x = i * slot + (slot - barW) / 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.48f),
                        topLeft = Offset(x, cy - bh / 2f),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }
            VisualizerStyle.Dots -> {
                val count = 20
                val slot = w / count
                for (i in 0 until count) {
                    val y = cy + sin(t * 2f + i * 0.52f) * (h * 0.34f * energy)
                    val r = (2.2f + 2.2f * abs(cos(t + i * 0.35f)) * energy).dp.toPx()
                    drawCircle(
                        color = if (i % 2 == 0) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.7f),
                        radius = r,
                        center = Offset(i * slot + slot / 2f, y),
                    )
                }
            }
            VisualizerStyle.Off -> Unit
        }
    }
}

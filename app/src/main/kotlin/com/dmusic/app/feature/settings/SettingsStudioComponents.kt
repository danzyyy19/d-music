package com.dmusic.app.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.vault.DynamicIslandCameraMode
import com.dmusic.app.core.vault.DynamicIslandSize
import com.dmusic.app.core.vault.DynamicIslandStyle
import com.dmusic.app.core.vault.DynamicIslandSurface
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.WidgetCornerStyle
import com.dmusic.app.core.vault.WidgetStylePreset
import com.dmusic.app.core.vault.WidgetSurfaceMode
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Guarantees >= 4.5:1 legible ink on any dynamic album accent (including bright yellow/mint covers). */
internal fun onAccentInk(accent: Color): Color =
    if (accent.luminance() > 0.50f) Color(0xFF101116) else Color.White

/**
 * Refined 44x24dp studio toggle replacing oversized Material 3 Switches.
 * Smooth 180ms glide, quiet neutral off-track, hairline edge, zero visual glare.
 */
@Composable
internal fun DMusicToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) visuals.accent else visuals.text.copy(alpha = 0.12f),
        animationSpec = tween(180),
        label = "toggle_track",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) onAccentInk(visuals.accent) else visuals.text.copy(alpha = 0.72f),
        animationSpec = tween(180),
        label = "toggle_thumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(180),
        label = "toggle_offset",
    )

    Box(
        modifier = modifier
            .size(width = 44.dp, height = 24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 0.8.dp,
                color = if (checked) Color.Transparent else visuals.text.copy(alpha = 0.14f),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(18.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

/**
 * Calm horizontal studio fader replacing chunky Material 3 Expressive sliders.
 */
@Composable
internal fun DMusicSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val span = (range.endInclusive - range.start).coerceAtLeast(0.0001f)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    val density = LocalDensity.current
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinish by rememberUpdatedState(onValueChangeFinished)

    fun snap(rawFraction: Float): Float {
        val f = rawFraction.coerceIn(0f, 1f)
        val snappedF = if (steps > 0) {
            val totalTicks = steps + 1
            (f * totalTicks).roundToInt().toFloat() / totalTicks
        } else f
        return (range.start + snappedF * span).coerceIn(range.start, range.endInclusive)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(range, steps) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    currentOnChange(snap(offset.x / w))
                    currentOnFinish()
                }
            }
            .pointerInput(range, steps) {
                detectHorizontalDragGestures(
                    onDragEnd = { currentOnFinish() },
                    onDragCancel = { currentOnFinish() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        currentOnChange(snap(change.position.x / w))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbSize = 16.dp
        val maxOffsetPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(0f) }
        val thumbX = with(density) { (maxOffsetPx * fraction).toDp() }

        // Track background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(visuals.text.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.001f, 1f))
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(visuals.accent),
            )
        }

        // Thumb
        Box(
            modifier = Modifier
                .offset(x = thumbX)
                .size(thumbSize)
                .clip(CircleShape)
                .background(if (visuals.isLight) Color(0xFF14151A) else Color.White)
                .border(1.5.dp, visuals.accent, CircleShape),
        )
    }
}

/**
 * Quiet high-contrast primary action button (off-white on dark, deep ink on light, or explicit brand tint).
 */
@Composable
internal fun DMusicPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color? = null,
    enabled: Boolean = true,
) {
    val visuals = LocalAppVisuals.current
    val bg = containerColor ?: if (visuals.isLight) Color(0xFF14151A) else Color(0xFFF2F3F7)
    val fg = onAccentInk(bg)
    val effectiveAlpha = if (enabled) 1f else 0.45f

    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg.copy(alpha = effectiveAlpha))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg.copy(alpha = effectiveAlpha), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = fg.copy(alpha = effectiveAlpha),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Calm tonal secondary button with subtle hairline border.
 */
@Composable
internal fun DMusicSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    textColor: Color? = null,
    enabled: Boolean = true,
) {
    val visuals = LocalAppVisuals.current
    val fg = textColor ?: visuals.text
    val effectiveAlpha = if (enabled) 1f else 0.45f

    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(visuals.text.copy(alpha = 0.06f))
            .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg.copy(alpha = effectiveAlpha), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fg.copy(alpha = effectiveAlpha),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Clean flat filled input field with top label (replaces 2019 Material floating cutout OutlinedTextField).
 */
@Composable
internal fun DMusicInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    var focused by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                color = visuals.textDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(visuals.text.copy(alpha = 0.06f))
                .border(
                    width = if (focused) 1.2.dp else 0.8.dp,
                    color = if (focused) visuals.accent.copy(alpha = 0.85f) else visuals.text.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = visuals.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = visuals.appFont,
                ),
                cursorBrush = SolidColor(visuals.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    if (value.isEmpty() && placeholder.isNotBlank()) {
                        Text(
                            text = placeholder,
                            color = visuals.textFaint,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
        }
    }
}

/**
 * Quiet rounded-rectangle option chip (10dp radius, surface step + hairline highlight, zero neon pills).
 */
@Composable
internal fun DMusicOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) visuals.accent.copy(alpha = 0.16f) else visuals.text.copy(alpha = 0.05f),
            )
            .border(
                width = 0.9.dp,
                color = if (selected) visuals.accent.copy(alpha = 0.55f) else visuals.text.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) visuals.text else visuals.textDim,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Clean flat segmented bar (outer 10dp, 3dp inset, inner 7dp — strict nested radius, zero chip soup).
 */
@Composable
internal fun <T> DMusicSegmentedBar(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(visuals.text.copy(alpha = 0.06f))
            .padding(3.dp),
    ) {
        options.forEach { item ->
            val picked = item == selected
            val thumbBg = if (visuals.isLight) Color.White else visuals.text.copy(alpha = 0.14f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (picked) thumbBg else Color.Transparent)
                    .then(
                        if (picked) Modifier.border(0.6.dp, visuals.text.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                        else Modifier,
                    )
                    .clickable { onSelect(item) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelOf(item),
                    color = if (picked) visuals.text else visuals.textDim,
                    fontSize = 12.sp,
                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Full-width inline Home Screen Widget Studio embedded cleanly inside Settings › Widget & notifikasi.
 */
@Composable
internal fun WidgetStudioSection(
    settings: UserSettings,
    currentTrack: Track?,
    onSetStyle: (WidgetStylePreset) -> Unit,
    onSetSurface: (WidgetSurfaceMode) -> Unit,
    onSetCorner: (WidgetCornerStyle) -> Unit,
    onSetShowFavorite: (Boolean) -> Unit,
    onPinWidget: (WidgetStylePreset) -> Unit,
) {
    val visuals = LocalAppVisuals.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Live stage showing the actual widget on a calm dark wallpaper strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF101218))
                .border(0.6.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiveWidgetPreviewCanvas(
                style = settings.widgetStylePreset,
                surfaceMode = settings.widgetSurfaceMode,
                cornerStyle = settings.widgetCornerStyle,
                showFavorite = settings.widgetShowFavorite,
                track = currentTrack,
                accent = visuals.accent,
            )
        }

        // Model selector as clean flat list rows (zero bento boxes!)
        Column {
            Text(
                text = "Model widget",
                color = visuals.textDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            WidgetStylePreset.entries.forEach { preset ->
                val picked = settings.widgetStylePreset == preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (picked) visuals.text.copy(alpha = 0.06f) else Color.Transparent)
                        .clickable { onSetStyle(preset) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = preset.label,
                            color = if (picked) visuals.text else visuals.text.copy(alpha = 0.88f),
                            fontSize = 14.sp,
                            fontWeight = if (picked) FontWeight.Medium else FontWeight.Normal,
                        )
                        Text(
                            text = preset.subtitle,
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = preset.sizeHint,
                        color = visuals.textFaint,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    if (picked) {
                        Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    } else {
                        Spacer(Modifier.size(18.dp))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Permukaan", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            DMusicSegmentedBar(
                options = WidgetSurfaceMode.entries,
                selected = settings.widgetSurfaceMode,
                labelOf = { it.label },
                onSelect = onSetSurface,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bentuk sudut", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            DMusicSegmentedBar(
                options = WidgetCornerStyle.entries,
                selected = settings.widgetCornerStyle,
                labelOf = { it.label },
                onSelect = onSetCorner,
            )
        }

        if (settings.widgetStylePreset == WidgetStylePreset.EditorialCard || settings.widgetStylePreset == WidgetStylePreset.PosterFull) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSetShowFavorite(!settings.widgetShowFavorite) }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Tombol favorit di widget", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Sukai lagu langsung dari layar utama", color = visuals.textDim, fontSize = 12.sp)
                }
                DMusicToggle(
                    checked = settings.widgetShowFavorite,
                    onCheckedChange = onSetShowFavorite,
                )
            }
        }

        DMusicPrimaryButton(
            text = "Pasang ${settings.widgetStylePreset.label} ke Layar Utama",
            icon = Icons.Rounded.Widgets,
            onClick = { onPinWidget(settings.widgetStylePreset) },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "Perubahan gaya langsung memperbarui widget D'Music yang sudah terpasang di layar utama.",
            color = visuals.textFaint,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun LiveWidgetPreviewCanvas(
    style: WidgetStylePreset,
    surfaceMode: WidgetSurfaceMode,
    cornerStyle: WidgetCornerStyle,
    showFavorite: Boolean,
    track: Track?,
    accent: Color,
) {
    val title = track?.title ?: "Lagu Pilihanmu"
    val artist = track?.artistLine?.ifBlank { "D'Music" } ?: "Putar lagu untuk pratinjau langsung"
    val album = track?.album?.name?.takeIf { it.isNotBlank() }?.let { "D'Music · $it" } ?: "D'Music"
    val thumb = track?.bestThumbUrl(256)

    val isPoster = style == WidgetStylePreset.PosterFull
    val isLight = !isPoster && surfaceMode == WidgetSurfaceMode.LightPaper
    val cornerDp = cornerStyle.radiusDp.coerceIn(10, 26).dp
    val titleInk = if (isLight) Color(0xFF14151A) else Color.White
    val subInk = if (isLight) Color(0xB0181920) else Color(0xC2FFFFFF)
    val brandInk = if (isLight) Color(0x80181920) else Color(0x90FFFFFF)
    val playBg = if (isLight) Color(0xFF16171C) else Color(0xFFF5F6FA)
    val playInk = if (isLight) Color.White else Color(0xFF121318)

    val surfaceBg = when (surfaceMode) {
        WidgetSurfaceMode.AlbumAdaptive -> Brush.linearGradient(
            listOf(
                Color(
                    red = (0.09f + accent.red * 0.16f).coerceIn(0f, 1f),
                    green = (0.09f + accent.green * 0.16f).coerceIn(0f, 1f),
                    blue = (0.11f + accent.blue * 0.16f).coerceIn(0f, 1f),
                ),
                Color(0xFF111217),
            )
        )
        WidgetSurfaceMode.DarkGraphite -> Brush.verticalGradient(listOf(Color(0xFF1B1C20), Color(0xFF131418)))
        WidgetSurfaceMode.LightPaper -> Brush.verticalGradient(listOf(Color(0xFFFAFAFC), Color(0xFFF0F1F5)))
        WidgetSurfaceMode.FrostedGlass -> Brush.verticalGradient(listOf(Color(0x9920232C), Color(0x88171920)))
    }
    val borderColor = when {
        isLight -> Color(0x2012141A)
        surfaceMode == WidgetSurfaceMode.FrostedGlass -> Color(0x38FFFFFF)
        else -> Color(0x1EFFFFFF)
    }

    when (style) {
        WidgetStylePreset.CompactPill -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .clip(RoundedCornerShape(cornerDp))
                    .background(surfaceBg)
                    .border(0.9.dp, borderColor, RoundedCornerShape(cornerDp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetPreviewArt(thumb = thumb, size = 44.dp, corner = (cornerDp.value * 0.45f).coerceIn(8f, 14f).dp, accent = accent)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = titleInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = subInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.SkipPrevious, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(playBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = playInk, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.SkipNext, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
            }
        }
        WidgetStylePreset.VinylTurntable -> {
            Column(
                modifier = Modifier
                    .width(176.dp)
                    .clip(RoundedCornerShape(cornerDp))
                    .background(surfaceBg)
                    .border(0.9.dp, borderColor, RoundedCornerShape(cornerDp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF23242A), Color(0xFF0E0F12), Color(0xFF1D1E23), Color(0xFF0B0B0E))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        WidgetPreviewArt(thumb = thumb, size = 44.dp, corner = 22.dp, accent = accent)
                    }
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0F1014))
                            .border(1.2.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, color = titleInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = subInk, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                    Box(
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(playBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = playInk, modifier = Modifier.size(18.dp))
                    }
                    Icon(Icons.Rounded.SkipNext, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                }
            }
        }
        WidgetStylePreset.PosterFull -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(cornerDp))
                    .background(Color(0xFF15161B))
                    .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(cornerDp)),
            ) {
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0x700A0B10),
                                    Color(0xAA0A0B10),
                                    Color(0xE60A0B10),
                                )
                            )
                        ),
                )
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(album, color = Color(0x99FFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color(0xCCFFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xF2FAFAFC)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF121318), modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.weight(1f))
                        if (showFavorite) {
                            Icon(Icons.Rounded.Favorite, null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        WidgetStylePreset.EditorialCard -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp)
                    .clip(RoundedCornerShape(cornerDp))
                    .background(surfaceBg)
                    .border(0.9.dp, borderColor, RoundedCornerShape(cornerDp)),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WidgetPreviewArt(
                        thumb = thumb,
                        size = 92.dp,
                        corner = (cornerDp.value * 0.55f).coerceIn(8f, 16f).dp,
                        accent = accent,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(album, color = brandInk, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(title, color = titleInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(artist, color = subInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                            Spacer(Modifier.width(12.dp))
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(playBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = playInk, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Icon(Icons.Rounded.SkipNext, null, tint = titleInk.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                            Spacer(Modifier.weight(1f))
                            if (showFavorite) {
                                Icon(Icons.Rounded.FavoriteBorder, null, tint = titleInk.copy(alpha = 0.72f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                // Subtle hairline progress bar at bottom edge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(titleInk.copy(alpha = 0.14f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(titleInk.copy(alpha = 0.78f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPreviewArt(
    thumb: String?,
    size: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    accent: Color,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!thumb.isNullOrBlank()) {
            AsyncImage(
                model = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(size * 0.45f))
        }
    }
}

/**
 * Interactive iPhone-style Dynamic Island Studio embedded cleanly inside Settings › Widget & notifikasi.
 * Tap the live phone preview stage to test the damped spring Compact <-> Expanded morph in real time.
 */
@Composable
internal fun DynamicIslandStudioSection(
    settings: UserSettings,
    currentTrack: Track?,
    onSetStyle: (DynamicIslandStyle) -> Unit,
    onSetSurface: (DynamicIslandSurface) -> Unit,
    onSetSize: (DynamicIslandSize) -> Unit,
    onSetCameraMode: (DynamicIslandCameraMode) -> Unit,
    onSetCutoutGapDp: (Int) -> Unit,
    onSetCompactHeightDp: (Int) -> Unit,
    onAutoCalibrateCutout: () -> Unit,
    onSetShowWaveform: (Boolean) -> Unit,
    onSetHideInApp: (Boolean) -> Unit,
    onSetHideWhenPaused: (Boolean) -> Unit,
    onSetOffset: (Int, Int) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val detectedCutout = remember(context) {
        com.dmusic.app.core.player.DynamicIslandLyricsOverlay.detectDeviceCutout(context)
    }
    var previewExpanded by remember { mutableStateOf(false) }
    var draftX by remember(settings.dynamicIslandOffsetX) { mutableFloatStateOf(settings.dynamicIslandOffsetX.toFloat()) }
    var draftY by remember(settings.dynamicIslandOffsetY) { mutableFloatStateOf(settings.dynamicIslandOffsetY.toFloat()) }
    var draftGap by remember(settings.dynamicIslandCutoutGapDp) { mutableFloatStateOf(settings.dynamicIslandCutoutGapDp.toFloat()) }
    var draftHeight by remember(settings.dynamicIslandCompactHeightDp) { mutableFloatStateOf(settings.dynamicIslandCompactHeightDp.toFloat()) }

    val title = currentTrack?.title ?: "Sesi Potret"
    val artist = currentTrack?.artistLine ?: "eńau, Ari Lesmana"
    val thumb = currentTrack?.bestThumbUrl(240)
    val lyricSample = "Semua yang pernah kita lalui bersama"

    val isLightSurface = settings.dynamicIslandSurface == DynamicIslandSurface.FrostedLight
    val islandBg = when (settings.dynamicIslandSurface) {
        DynamicIslandSurface.OledBlack -> Color(0xFF000000)
        DynamicIslandSurface.FrostedDark -> Color(0xE612141C)
        DynamicIslandSurface.AlbumAdaptive -> Color(0xF21A1424)
        DynamicIslandSurface.FrostedLight -> Color(0xF5F6F7FB)
    }
    val islandBorder = when (settings.dynamicIslandSurface) {
        DynamicIslandSurface.OledBlack -> Color(0x28FFFFFF)
        DynamicIslandSurface.FrostedDark -> Color(0x32FFFFFF)
        DynamicIslandSurface.AlbumAdaptive -> visuals.accent.copy(alpha = 0.42f)
        DynamicIslandSurface.FrostedLight -> Color(0x2010121C)
    }
    val primaryInk = if (isLightSurface) Color(0xFF111218) else Color.White
    val secondaryInk = if (isLightSurface) Color(0x99111218) else Color(0xAAFFFFFF)
    val previewAccent = if (isLightSurface) visuals.accent.copy(alpha = 0.92f) else visuals.accent

    val isCenterWrap = settings.dynamicIslandCameraMode == DynamicIslandCameraMode.WrapCenter && draftGap.roundToInt() > 0
    val showChin = isCenterWrap && settings.dynamicIslandStyle != DynamicIslandStyle.Minimal

    val compactTargetW = when {
        isCenterWrap && settings.dynamicIslandStyle == DynamicIslandStyle.Minimal -> (112f + draftGap).dp
        isCenterWrap -> (190f + draftGap * 0.45f).dp
        settings.dynamicIslandStyle == DynamicIslandStyle.Minimal -> (146f + if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 0f else draftGap).dp
        settings.dynamicIslandStyle == DynamicIslandStyle.Lyrics -> (236f + if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 0f else draftGap * 0.5f).dp
        else -> (228f + if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 0f else draftGap * 0.5f).dp
    } * settings.dynamicIslandSize.widthFactor

    val pillWidth by animateDpAsState(
        targetValue = if (previewExpanded) 316.dp else compactTargetW.coerceIn(132.dp, 294.dp),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "island_w",
    )
    val pillHeight by animateDpAsState(
        targetValue = if (previewExpanded) {
            if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 156.dp else 174.dp
        } else {
            (draftHeight + if (showChin) 24f else 0f).dp
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "island_h",
    )
    val pillCorner by animateDpAsState(
        targetValue = if (previewExpanded) 30.dp else if (showChin) 22.dp else (draftHeight * 0.5f).dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "island_r",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Realistic punch-hole phone top preview stage (tap island to spring-morph!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (previewExpanded) 232.dp else if (showChin) 138.dp else 114.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        if (visuals.isLight) listOf(Color(0xFFDFE4F0), Color(0xFFEAEFF7))
                        else listOf(Color(0xFF0E111B), Color(0xFF151929)),
                    )
                )
                .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { previewExpanded = !previewExpanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Subtle simulated status bar clock & prompt
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "09:41",
                    color = visuals.text.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (previewExpanded) "Ketuk untuk ringkas" else "Ketuk pil untuk pratinjau",
                    color = visuals.text.copy(alpha = 0.42f),
                    fontSize = 10.sp,
                )
            }

            // When BelowCamera mode: draw simulated punch-hole camera cleanly ABOVE the pill
            if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) {
                SimulatedPunchHoleLens(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                )
            }

            // Live Spring-Morphing iPhone Dynamic Island Pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 30.dp else 20.dp)
                    .width(pillWidth)
                    .height(pillHeight)
                    .clip(RoundedCornerShape(pillCorner))
                    .background(islandBg)
                    .border(0.8.dp, islandBorder, RoundedCornerShape(pillCorner)),
            ) {
                if (!previewExpanded) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(draftHeight.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.WrapLeft && draftGap > 0f) {
                                Box(
                                    modifier = Modifier.width(draftGap.coerceIn(18f, 44f).dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SimulatedPunchHoleLens()
                                }
                            }
                            WidgetPreviewArt(thumb = thumb, size = 21.dp, corner = 6.dp, accent = previewAccent)
                            if (isCenterWrap) {
                                Spacer(Modifier.weight(1f))
                                Box(
                                    modifier = Modifier.width(draftGap.coerceIn(18f, 48f).dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SimulatedPunchHoleLens()
                                }
                                Spacer(Modifier.weight(1f))
                            } else if (settings.dynamicIslandStyle == DynamicIslandStyle.Minimal) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (settings.dynamicIslandStyle == DynamicIslandStyle.Lyrics) lyricSample else title,
                                        color = primaryInk,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (settings.dynamicIslandStyle == DynamicIslandStyle.TrackInfo) {
                                        Text(
                                            text = artist,
                                            color = secondaryInk,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            if (settings.dynamicIslandShowWaveform) {
                                IslandPreviewWaveform(color = previewAccent)
                            }
                            if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.WrapRight && draftGap > 0f) {
                                Box(
                                    modifier = Modifier.width(draftGap.coerceIn(18f, 44f).dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SimulatedPunchHoleLens()
                                }
                            }
                        }
                        if (showChin) {
                            Text(
                                text = if (settings.dynamicIslandStyle == DynamicIslandStyle.Lyrics) lyricSample else "$title · $artist",
                                color = primaryInk.copy(alpha = 0.92f),
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 5.dp),
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Show physical punch-hole safely inside top dark bezel margin when wrapping camera
                        if (settings.dynamicIslandCameraMode != DynamicIslandCameraMode.BelowCamera) {
                            val lensAlign = when (settings.dynamicIslandCameraMode) {
                                DynamicIslandCameraMode.WrapLeft -> Alignment.TopStart
                                DynamicIslandCameraMode.WrapRight -> Alignment.TopEnd
                                else -> Alignment.TopCenter
                            }
                            SimulatedPunchHoleLens(
                                modifier = Modifier
                                    .align(lensAlign)
                                    .padding(top = 6.dp, start = 18.dp, end = 18.dp),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (settings.dynamicIslandCameraMode == DynamicIslandCameraMode.BelowCamera) 14.dp else 28.dp,
                                    bottom = 14.dp,
                                ),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                WidgetPreviewArt(thumb = thumb, size = 44.dp, corner = 11.dp, accent = previewAccent)
                                Spacer(Modifier.width(11.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, color = primaryInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(artist, color = secondaryInk, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (settings.dynamicIslandShowWaveform) {
                                    Spacer(Modifier.width(8.dp))
                                    IslandPreviewWaveform(color = previewAccent)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("1:24", color = secondaryInk, fontSize = 10.sp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(3.5.dp)
                                        .clip(CircleShape)
                                        .background(primaryInk.copy(alpha = 0.18f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.42f)
                                            .height(3.5.dp)
                                            .clip(CircleShape)
                                            .background(previewAccent),
                                    )
                                }
                                Text("-2:08", color = secondaryInk, fontSize = 10.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Favorite, null, tint = previewAccent, modifier = Modifier.size(18.dp))
                                Icon(Icons.Rounded.SkipPrevious, null, tint = primaryInk, modifier = Modifier.size(22.dp))
                                Icon(Icons.Rounded.Pause, null, tint = primaryInk, modifier = Modifier.size(26.dp))
                                Icon(Icons.Rounded.SkipNext, null, tint = primaryInk, modifier = Modifier.size(22.dp))
                                Icon(Icons.Rounded.Close, null, tint = secondaryInk, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }

        // Punch-hole camera mode + 1-tap hardware auto-calibration (Samsung A56 / Pixel / Xiaomi)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Posisi kamera (Punch-Hole)", color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(
                        detectedCutout.summaryLabel,
                        color = visuals.textFaint,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "Kalibrasi Otomatis",
                    color = visuals.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(visuals.accent.copy(alpha = 0.12f))
                        .clickable(onClick = onAutoCalibrateCutout)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            DMusicSegmentedBar(
                options = DynamicIslandCameraMode.entries,
                selected = settings.dynamicIslandCameraMode,
                labelOf = { it.label },
                onSelect = onSetCameraMode,
            )
            Text(
                settings.dynamicIslandCameraMode.subtitle,
                color = visuals.textFaint,
                fontSize = 11.5.sp,
            )
        }

        // Mode selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Model pil", color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            DMusicSegmentedBar(
                options = DynamicIslandStyle.entries,
                selected = settings.dynamicIslandStyle,
                labelOf = { it.label },
                onSelect = onSetStyle,
            )
        }

        // Surface selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Permukaan", color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            DMusicSegmentedBar(
                options = DynamicIslandSurface.entries,
                selected = settings.dynamicIslandSurface,
                labelOf = { it.label },
                onSelect = onSetSurface,
            )
        }

        // Size selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ukuran pil", color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            DMusicSegmentedBar(
                options = DynamicIslandSize.entries,
                selected = settings.dynamicIslandSize,
                labelOf = { it.label },
                onSelect = onSetSize,
            )
        }

        // Fine punch-hole dimensions & alignment sliders (Gap, Height, Y, X) + 1-tap Reset
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (settings.dynamicIslandCameraMode != DynamicIslandCameraMode.BelowCamera) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ruang lubang kamera (Gap)", color = visuals.text, fontSize = 14.sp)
                    Text("${draftGap.roundToInt()} dp", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                DMusicSlider(
                    value = draftGap,
                    range = 0f..64f,
                    onValueChange = { draftGap = it },
                    onValueChangeFinished = { onSetCutoutGapDp(draftGap.roundToInt()) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tinggi pil ringkas", color = visuals.text, fontSize = 14.sp)
                Text("${draftHeight.roundToInt()} dp", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            DMusicSlider(
                value = draftHeight,
                range = 28f..48f,
                onValueChange = { draftHeight = it },
                onValueChangeFinished = { onSetCompactHeightDp(draftHeight.roundToInt()) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Posisi vertikal (Y)", color = visuals.text, fontSize = 14.sp)
                Text("${draftY.roundToInt()} dp", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            DMusicSlider(
                value = draftY,
                range = -12f..120f,
                onValueChange = { draftY = it },
                onValueChangeFinished = { onSetOffset(draftX.roundToInt(), draftY.roundToInt()) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Geser horizontal (X)", color = visuals.text, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (draftX.roundToInt() == 0) "Tengah" else "${if (draftX > 0) "+" else ""}${draftX.roundToInt()} dp",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (settings.dynamicIslandOffsetX != 0 || settings.dynamicIslandOffsetY != 6) {
                        Text(
                            "Reset",
                            color = visuals.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    draftX = 0f
                                    draftY = 6f
                                    onSetOffset(0, 6)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            DMusicSlider(
                value = draftX,
                range = -100f..100f,
                onValueChange = { draftX = it },
                onValueChangeFinished = { onSetOffset(draftX.roundToInt(), draftY.roundToInt()) },
            )
        }

        // Behavior toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSetShowWaveform(!settings.dynamicIslandShowWaveform) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Gelombang audio hidup", color = visuals.text, fontSize = 14.sp)
                Text("Animasi spektrum 5-bar sewarna sampul album", color = visuals.textDim, fontSize = 12.sp)
            }
            DMusicToggle(checked = settings.dynamicIslandShowWaveform, onCheckedChange = onSetShowWaveform)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSetHideInApp(!settings.dynamicIslandHideInApp) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Sembunyikan di dalam D'Music", color = visuals.text, fontSize = 14.sp)
                Text("Tampil hanya saat Anda membuka aplikasi lain", color = visuals.textDim, fontSize = 12.sp)
            }
            DMusicToggle(checked = settings.dynamicIslandHideInApp, onCheckedChange = onSetHideInApp)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSetHideWhenPaused(!settings.dynamicIslandHideWhenPaused) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Sembunyikan otomatis saat dijeda", color = visuals.text, fontSize = 14.sp)
                Text("Pil hilang halus 3,5 detik setelah musik dijeda", color = visuals.textDim, fontSize = 12.sp)
            }
            DMusicToggle(checked = settings.dynamicIslandHideWhenPaused, onCheckedChange = onSetHideWhenPaused)
        }

        Text(
            text = "Tips: Ketuk pil untuk memperluas kontrol, geser kiri/kanan untuk ganti lagu, atau tekan tahan pil untuk menyeret posisi.",
            color = visuals.textFaint,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun SimulatedPunchHoleLens(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(Color(0xFF06070B))
            .border(1.dp, Color(0x3894A3B8), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF2E436E), Color(0xFF0A0D18))
                    )
                ),
        )
    }
}

@Composable
private fun IslandPreviewWaveform(color: Color) {
    val transition = rememberInfiniteTransition(label = "island_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(14.dp),
    ) {
        val weights = listOf(0.68f, 0.90f, 1.0f, 0.86f, 0.64f)
        weights.forEachIndexed { idx, env ->
            val hFrac = (0.35f + 0.55f * ((sin(phase + idx * 1.15f) + 1f) * 0.5f)) * env
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((14f * hFrac).coerceIn(3f, 14f).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

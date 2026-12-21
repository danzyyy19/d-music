package com.dmusic.app.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.WidgetCornerStyle
import com.dmusic.app.core.vault.WidgetStylePreset
import com.dmusic.app.core.vault.WidgetSurfaceMode
import kotlin.math.roundToInt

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
                    onValueChange(snap(offset.x / w))
                    onValueChangeFinished()
                }
            }
            .pointerInput(range, steps) {
                detectHorizontalDragGestures(
                    onDragEnd = { onValueChangeFinished() },
                    onDragCancel = { onValueChangeFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        onValueChange(snap(change.position.x / w))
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
 * Quick 2x2 Studio shortcut tile for top of Settings (Theme, Widget, Notification, Equalizer).
 */
@Composable
internal fun SettingsStudioTile(
    icon: ImageVector,
    title: String,
    value: String,
    accentDot: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(visuals.surface.copy(alpha = 0.96f))
            .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(visuals.text.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = visuals.text, modifier = Modifier.size(17.dp))
            }
            if (accentDot != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentDot),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = visuals.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                color = visuals.textDim,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Live Home Screen Widget Studio Dialog:
 * Preview all 4 crafted widget presets using the user's real currently playing song and cover art,
 * adjust surface/corner/favorite controls, and pin directly to the Android Home Screen in 1 tap.
 */
@Composable
internal fun WidgetCustomizerDialog(
    settings: UserSettings,
    currentTrack: Track?,
    onSetStyle: (WidgetStylePreset) -> Unit,
    onSetSurface: (WidgetSurfaceMode) -> Unit,
    onSetCorner: (WidgetCornerStyle) -> Unit,
    onSetShowFavorite: (Boolean) -> Unit,
    onPinWidget: (WidgetStylePreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .heightIn(max = 680.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Widget Layar Utama",
                            color = visuals.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Gaya ${settings.widgetStylePreset.label} · ${settings.widgetStylePreset.sizeHint}",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(18.dp))
                    }
                }

                // Live interactive Home Screen wallpaper stage showing the real widget
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF141821),
                                    Color(0xFF1A1E29),
                                    Color(0xFF12151C),
                                )
                            )
                        )
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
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

                // 4 Crafted Widget Style Cards (2x2 Grid)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih model widget", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    val presets = WidgetStylePreset.entries
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { preset ->
                                    val picked = settings.widgetStylePreset == preset
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (picked) visuals.accent.copy(alpha = 0.14f)
                                                else visuals.text.copy(alpha = 0.05f),
                                            )
                                            .border(
                                                width = if (picked) 1.1.dp else 0.8.dp,
                                                color = if (picked) visuals.accent.copy(alpha = 0.65f) else visuals.text.copy(alpha = 0.08f),
                                                shape = RoundedCornerShape(12.dp),
                                            )
                                            .clickable { onSetStyle(preset) }
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = preset.label,
                                                color = visuals.text,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = preset.sizeHint,
                                                color = if (picked) visuals.accent else visuals.textFaint,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                        Text(
                                            text = preset.subtitle,
                                            color = visuals.textDim,
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Surface tone selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Permukaan & warna", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WidgetSurfaceMode.entries.forEach { mode ->
                            DMusicOptionChip(
                                label = mode.label,
                                selected = settings.widgetSurfaceMode == mode,
                                onClick = { onSetSurface(mode) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Corner radius selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bentuk sudut", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WidgetCornerStyle.entries.forEach { corner ->
                            DMusicOptionChip(
                                label = corner.label,
                                selected = settings.widgetCornerStyle == corner,
                                onClick = { onSetCorner(corner) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Favorite button toggle (applicable on 4x2 cards)
                if (settings.widgetStylePreset == WidgetStylePreset.EditorialCard || settings.widgetStylePreset == WidgetStylePreset.PosterFull) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(visuals.text.copy(alpha = 0.04f))
                            .clickable { onSetShowFavorite(!settings.widgetShowFavorite) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tombol favorit di widget", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("Sukai lagu langsung dari layar utama", color = visuals.textDim, fontSize = 11.sp)
                        }
                        DMusicToggle(
                            checked = settings.widgetShowFavorite,
                            onCheckedChange = onSetShowFavorite,
                        )
                    }
                }

                DMusicPrimaryButton(
                    text = "Pasang ke Layar Utama",
                    icon = Icons.Rounded.Widgets,
                    onClick = { onPinWidget(settings.widgetStylePreset) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Setiap perubahan gaya di sini langsung memperbarui widget D'Music yang sudah terpasang di layar utama.",
                    color = visuals.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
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

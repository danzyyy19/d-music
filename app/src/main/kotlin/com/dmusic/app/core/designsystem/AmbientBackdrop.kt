package com.dmusic.app.core.designsystem

import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class AlbumColors(
    val primary: Color = Color(0xFFFF3048),
    val secondary: Color = Color(0xFF5A2A82),
    val tertiary: Color = Color(0xFF1A3A5C),
    val deepBase: Color = Color(0xFF0C0A0E),
)

@Composable
fun rememberAlbumColors(imageUrl: String?): AlbumColors {
    val context = LocalContext.current
    var extracted by remember { mutableStateOf(AlbumColors()) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) return@LaunchedEffect
        val colors = withContext(Dispatchers.IO) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                val bmp: Bitmap = loader.execute(req).image?.toBitmap() ?: return@runCatching null
                val palette = Palette.from(bmp).maximumColorCount(12).generate()
                val vibrant = palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: 0xFFFF3048.toInt()
                val secondary = palette.darkVibrantSwatch?.rgb
                    ?: palette.mutedSwatch?.rgb
                    ?: 0xFF4A2570.toInt()
                val tertiary = palette.lightMutedSwatch?.rgb
                    ?: palette.darkMutedSwatch?.rgb
                    ?: 0xFF1D2F4F.toInt()
                val deep = palette.darkMutedSwatch?.rgb ?: 0xFF0C0A0E.toInt()
                AlbumColors(
                    primary = Color(vibrant),
                    secondary = Color(secondary),
                    tertiary = Color(tertiary),
                    deepBase = Color(deep).copy(alpha = 1f),
                )
            }.getOrNull()
        }
        if (colors != null) extracted = colors
    }

    val c1 by animateColorAsState(extracted.primary, tween(1100), label = "c1")
    val c2 by animateColorAsState(extracted.secondary, tween(1100), label = "c2")
    val c3 by animateColorAsState(extracted.tertiary, tween(1100), label = "c3")
    val base by animateColorAsState(extracted.deepBase, tween(1100), label = "base")
    return AlbumColors(c1, c2, c3, base)
}

private const val KAWARP_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform half4 uColor1;
uniform half4 uColor2;
uniform half4 uColor3;
uniform half4 uBase;
uniform float uDim;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uRes, float2(1.0));
    float t = uTime * 0.35;
    // Domain-warped organic fluid motion inspired by Aeri's Kawarp shader
    float2 p = uv * 2.0 - 1.0;
    p.x += 0.28 * sin(p.y * 2.4 + t * 1.1) + 0.14 * cos(p.x * 3.1 - t * 0.7);
    p.y += 0.28 * cos(p.x * 2.1 - t * 0.9) + 0.14 * sin(p.y * 2.8 + t * 1.2);

    float w1 = smoothstep(1.35, 0.0, length(p - float2(-0.45 * cos(t), 0.38 * sin(t * 0.8))));
    float w2 = smoothstep(1.45, 0.0, length(p - float2(0.52 * sin(t * 0.7), -0.42 * cos(t * 0.9))));
    float w3 = smoothstep(1.30, 0.0, length(p - float2(0.15 * cos(t * 1.3), 0.55 * cos(t * 0.6))));

    half3 col = uBase.rgb * 0.45;
    col = mix(col, uColor1.rgb, half(w1 * 0.62));
    col = mix(col, uColor2.rgb, half(w2 * 0.58));
    col = mix(col, uColor3.rgb, half(w3 * 0.45));

    // Gentle vignette & brightness dim for crisp lyric readability
    float vig = 1.0 - 0.32 * length(uv - 0.5);
    col *= half(vig * uDim);
    return half4(col, 1.0);
}
"""

/**
 * Renders Aeri's signature animated Kawarp backdrop (GPU AGSL shader on Android 13+,
 * smooth animated fluid blobs on Android 8–12) and honors each theme's `BackdropMode`.
 */
@Composable
fun AnimatedBackdrop(
    preset: ThemePreset,
    albumColors: AlbumColors,
    artworkUrl: String?,
    animate: Boolean,
    isNowPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val mode = if (isNowPlaying) preset.bgMode else {
        if (preset.bgMode == BackdropMode.Solid) BackdropMode.Solid else BackdropMode.AccentGradient
    }

    // When a theme specifies its own static palette (and we aren't in Match-Song mode),
    // honor the theme's distinctive palette so switching themes visibly transforms the whole atmosphere!
    val useThemePalette = !visuals.isSongDynamic && preset.staticAccentColor != null && !preset.usesCoverAccent
    val c1 = if (useThemePalette) preset.staticAccentColor!! else albumColors.primary
    val c2 = if (useThemePalette) (preset.secondaryGlowColor ?: preset.staticAccentColor!!.copy(alpha = 0.7f)) else albumColors.secondary
    val c3 = if (useThemePalette) (preset.menuColor ?: preset.bgSolid) else albumColors.tertiary

    // Light-mode airy pastel backdrop for browse screens (never black scrim over light ink!)
    if (visuals.isLight && !isNowPlaying) {
        val lightBase = visuals.background
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val p1 = Offset(w * 0.14f, h * 0.08f)
                    val p2 = Offset(w * 0.88f, h * 0.24f)
                    val p3 = Offset(w * 0.50f, h * 0.88f)
                    val b1 = Brush.radialGradient(
                        listOf(c1.copy(alpha = 0.14f), Color.Transparent),
                        center = p1,
                        radius = (w * 0.95f).coerceAtLeast(1f),
                    )
                    val b2 = Brush.radialGradient(
                        listOf(c2.copy(alpha = 0.09f), Color.Transparent),
                        center = p2,
                        radius = (w * 0.85f).coerceAtLeast(1f),
                    )
                    val b3 = Brush.radialGradient(
                        listOf(c1.copy(alpha = 0.07f), Color.Transparent),
                        center = p3,
                        radius = (w * 0.90f).coerceAtLeast(1f),
                    )
                    onDrawBehind {
                        drawRect(lightBase)
                        drawCircle(brush = b1, radius = w * 0.95f, center = p1)
                        drawCircle(brush = b2, radius = w * 0.85f, center = p2)
                        drawCircle(brush = b3, radius = w * 0.90f, center = p3)
                    }
                },
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (mode) {
            BackdropMode.Solid -> {
                val base = preset.bgSolid
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(base)
                    val washColor = preset.pageWashColor ?: preset.staticAccentColor
                    val washAlpha = if (preset.pageWashAlpha > 0f) preset.pageWashAlpha else if (isNowPlaying) 0.16f else 0.09f
                    if (washColor != null) {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    washColor.copy(alpha = washAlpha),
                                    Color.Transparent,
                                )
                            )
                        )
                    }
                }
            }
            BackdropMode.CoverFullbleed -> {
                if (!artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.64f),
                                Color.Black.copy(alpha = 0.90f),
                            )
                        )
                    )
                }
            }
            BackdropMode.CoverStatic, BackdropMode.AccentGradient, BackdropMode.Fluid -> {
                val speed = preset.bgSpeed.coerceIn(0.3f, 3.0f)
                val durationMs = (24_000 / speed).toInt().coerceIn(8_000, 45_000)
                val transition = rememberInfiniteTransition(label = "kawarp")
                val phase by if (animate && mode == BackdropMode.Fluid) {
                    transition.animateFloat(
                        initialValue = 0f,
                        targetValue = (2.0 * PI).toFloat(),
                        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
                        label = "phase",
                    )
                } else {
                    remember { mutableStateOf(0.8f) }
                }

                val dim = if (isNowPlaying) (preset.bgNpDim * (1f - preset.bgScrim * 0.45f)).coerceIn(0.35f, 0.85f) else 0.38f

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && mode == BackdropMode.Fluid) {
                    val shader = remember { RuntimeShader(KAWARP_AGSL) }
                    val shaderBrush = remember(shader) { ShaderBrush(shader) }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                shader.setFloatUniform("uRes", size.width, size.height)
                                onDrawBehind {
                                    shader.setFloatUniform("uTime", phase * 3.0f)
                                    shader.setFloatUniform("uColor1", c1.red, c1.green, c1.blue, 1f)
                                    shader.setFloatUniform("uColor2", c2.red, c2.green, c2.blue, 1f)
                                    shader.setFloatUniform("uColor3", c3.red, c3.green, c3.blue, 1f)
                                    shader.setFloatUniform("uBase", preset.bgSolid.red, preset.bgSolid.green, preset.bgSolid.blue, 1f)
                                    shader.setFloatUniform("uDim", dim)
                                    drawRect(shaderBrush)
                                }
                            },
                    )
                } else if (!animate || mode != BackdropMode.Fluid) {
                    // Zero-allocation cached static gradient backdrop for buttery 120fps scrolling on Settings/Home/Browse!
                    val scrimAlpha = if (isNowPlaying) preset.bgScrim.coerceIn(0.18f, 0.52f) else 0.34f
                    val alphaScale = if (isNowPlaying) 0.56f else 0.30f
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                val p1 = Offset(w * 0.43f, h * 0.35f)
                                val p2 = Offset(w * 0.87f, h * 0.83f)
                                val p3 = Offset(w * 0.70f, h * 0.62f)
                                val b1 = Brush.radialGradient(listOf(c1.copy(alpha = alphaScale), Color.Transparent), center = p1, radius = (w * 0.95f).coerceAtLeast(1f))
                                val b2 = Brush.radialGradient(listOf(c2.copy(alpha = alphaScale * 0.95f), Color.Transparent), center = p2, radius = (w * 1.05f).coerceAtLeast(1f))
                                val b3 = Brush.radialGradient(listOf(c3.copy(alpha = alphaScale * 0.75f), Color.Transparent), center = p3, radius = (w * 0.85f).coerceAtLeast(1f))
                                val scrimColor = Color.Black.copy(alpha = scrimAlpha)
                                onDrawBehind {
                                    drawRect(preset.bgSolid)
                                    drawCircle(brush = b1, radius = w * 0.95f, center = p1)
                                    drawCircle(brush = b2, radius = w * 1.05f, center = p2)
                                    drawCircle(brush = b3, radius = w * 0.85f, center = p3)
                                    drawRect(scrimColor)
                                }
                            },
                    )
                } else {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(preset.bgSolid)
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas
                        val p1 = Offset(w * (0.28f + 0.22f * cos(phase)), h * (0.24f + 0.16f * sin(phase)))
                        val p2 = Offset(w * (0.76f + 0.18f * sin(phase * 0.8f)), h * (0.68f + 0.18f * cos(phase * 0.7f)))
                        val p3 = Offset(w * (0.50f + 0.25f * sin(phase * 1.2f)), h * (0.48f + 0.22f * cos(phase * 1.1f)))
                        val alphaScale = if (isNowPlaying) 0.56f else 0.30f
                        val r1 = (w * 0.95f).coerceAtLeast(1f)
                        val r2 = (w * 1.05f).coerceAtLeast(1f)
                        val r3 = (w * 0.85f).coerceAtLeast(1f)

                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(c1.copy(alpha = alphaScale), Color.Transparent),
                                center = p1,
                                radius = r1,
                            ),
                            radius = r1,
                            center = p1,
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(c2.copy(alpha = alphaScale * 0.95f), Color.Transparent),
                                center = p2,
                                radius = r2,
                            ),
                            radius = r2,
                            center = p2,
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(c3.copy(alpha = alphaScale * 0.75f), Color.Transparent),
                                center = p3,
                                radius = r3,
                            ),
                            radius = r3,
                            center = p3,
                        )
                        drawRect(Color.Black.copy(alpha = if (isNowPlaying) preset.bgScrim.coerceIn(0.18f, 0.52f) else 0.34f))
                    }
                }
            }
        }
    }
}

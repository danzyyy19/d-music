package com.dmusic.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dmusic.app.core.vault.WidgetCornerStyle
import com.dmusic.app.core.vault.WidgetStylePreset
import com.dmusic.app.core.vault.WidgetSurfaceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class WidgetSnapshot(
    val trackId: String = "",
    val title: String = "D'Music",
    val artist: String = "Ketuk untuk memutar musik",
    val album: String = "",
    val thumbUrl: String? = null,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false,
    val progressFrac: Float = 0f,
)

data class WidgetVisualSpec(
    val background: Bitmap,
    val artwork: Bitmap,
    val playButtonBitmap: Bitmap,
    val titleColor: Int,
    val subtitleColor: Int,
    val brandColor: Int,
    val iconTint: Int,
    val likeActiveTint: Int,
    val hideArtView: Boolean = false,
)

/**
 * Pure Canvas renderer for D'Music Home Screen Widgets.
 * Keeps bitmap dimensions compact so RemoteViews Binder IPC stays fast and crash-free across
 * Samsung One UI, Pixel Launcher, and third-party launchers.
 */
object MusicWidgetRenderer {

    suspend fun loadAlbumBitmap(context: Context, thumbUrl: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (thumbUrl.isNullOrBlank()) return@withContext null
        runCatching {
            val model: Any = if (thumbUrl.startsWith("/")) File(thumbUrl) else thumbUrl
            val loader = SingletonImageLoader.get(context)
            val req = ImageRequest.Builder(context)
                .data(model)
                .size(320, 320)
                .allowHardware(false)
                .build()
            loader.execute(req).image?.toBitmap()
        }.getOrNull()
    }

    fun render(
        sourceArt: Bitmap?,
        style: WidgetStylePreset,
        surfaceMode: WidgetSurfaceMode,
        cornerStyle: WidgetCornerStyle,
        isPlaying: Boolean,
        progressFrac: Float,
        widthPx: Int,
        heightPx: Int,
    ): WidgetVisualSpec {
        val accentInt = sourceArt?.let {
            val palette = Palette.from(it).maximumColorCount(8).generate()
            palette.vibrantSwatch?.rgb ?: palette.mutedSwatch?.rgb ?: palette.dominantSwatch?.rgb
        } ?: Color.rgb(225, 58, 79)

        val isPoster = style == WidgetStylePreset.PosterFull && sourceArt != null && widthPx > heightPx
        val isLight = !isPoster && surfaceMode == WidgetSurfaceMode.LightPaper

        val titleColor = if (isLight) Color.rgb(20, 21, 26) else Color.WHITE
        val subtitleColor = if (isLight) Color.argb(175, 24, 25, 32) else Color.argb(195, 255, 255, 255)
        val brandColor = if (isLight) Color.argb(125, 24, 25, 32) else Color.argb(145, 255, 255, 255)
        val iconTint = if (isLight) Color.rgb(34, 36, 44) else Color.argb(235, 255, 255, 255)
        val likeActiveTint = if (isLight) Color.rgb(218, 42, 68) else lightenForDark(accentInt)

        val radiusPx = (cornerStyle.radiusDp * 1.85f).coerceAtMost(minOf(widthPx, heightPx) * 0.46f)
        val bg = renderBackground(
            width = widthPx,
            height = heightPx,
            radius = radiusPx,
            sourceArt = sourceArt,
            accentInt = accentInt,
            style = style,
            surfaceMode = surfaceMode,
            progressFrac = progressFrac,
        )

        val artSize = if (style == WidgetStylePreset.VinylTurntable) 240 else 220
        val art = if (style == WidgetStylePreset.VinylTurntable) {
            renderVinylBitmap(sourceArt, accentInt, artSize)
        } else {
            val artCorner = (cornerStyle.radiusDp * 0.62f).coerceIn(10f, 26f) * (artSize / 96f)
            renderRoundedCover(sourceArt, accentInt, artSize, artCorner)
        }

        val playBtn = renderPlayCircle(
            size = 112,
            isPlaying = isPlaying,
            isLight = isLight,
            isPoster = isPoster,
            accentInt = accentInt,
        )

        return WidgetVisualSpec(
            background = bg,
            artwork = art,
            playButtonBitmap = playBtn,
            titleColor = titleColor,
            subtitleColor = subtitleColor,
            brandColor = brandColor,
            iconTint = iconTint,
            likeActiveTint = likeActiveTint,
            hideArtView = isPoster,
        )
    }

    private fun renderBackground(
        width: Int,
        height: Int,
        radius: Float,
        sourceArt: Bitmap?,
        accentInt: Int,
        style: WidgetStylePreset,
        surfaceMode: WidgetSurfaceMode,
        progressFrac: Float,
    ): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(1f, 1f, width - 1f, height - 1f)
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val save = canvas.save()
        canvas.clipPath(clipPath)

        if (style == WidgetStylePreset.PosterFull && sourceArt != null && width > height) {
            drawCenterCrop(canvas, sourceArt, rect, paint)
            // Smooth studio dark scrim so white typography and buttons remain >7:1 readable
            paint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.argb(115, 10, 11, 16),
                    Color.argb(170, 10, 11, 16),
                    Color.argb(232, 10, 11, 16),
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, paint)
            paint.shader = null
        } else {
            when (surfaceMode) {
                WidgetSurfaceMode.AlbumAdaptive -> {
                    // Tinted neutral graphite surface grounded in album tone (calm, zero neon)
                    val topColor = blendSurface(Color.rgb(22, 23, 28), accentInt, 0.24f)
                    val bottomColor = blendSurface(Color.rgb(15, 16, 20), accentInt, 0.12f)
                    paint.shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        topColor,
                        bottomColor,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(rect, paint)
                    paint.shader = null
                }
                WidgetSurfaceMode.DarkGraphite -> {
                    paint.shader = LinearGradient(
                        0f, 0f, 0f, height.toFloat(),
                        Color.rgb(26, 27, 31),
                        Color.rgb(18, 19, 22),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(rect, paint)
                    paint.shader = null
                }
                WidgetSurfaceMode.LightPaper -> {
                    paint.shader = LinearGradient(
                        0f, 0f, 0f, height.toFloat(),
                        Color.rgb(250, 250, 252),
                        Color.rgb(240, 241, 245),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(rect, paint)
                    paint.shader = null
                }
                WidgetSurfaceMode.FrostedGlass -> {
                    val glassTop = blendSurface(Color.rgb(24, 26, 32), accentInt, 0.14f)
                    paint.color = Color.argb(176, Color.red(glassTop), Color.green(glassTop), Color.blue(glassTop))
                    canvas.drawRect(rect, paint)
                }
            }
        }

        // Subtle studio progress hairline along the bottom edge for 4x2 cards
        if (height >= 200 && progressFrac > 0.005f) {
            val barH = 4f
            val padX = (radius * 0.55f).coerceAtLeast(24f)
            val trackY = height - barH - 2f
            val trackW = (width - padX * 2f).coerceAtLeast(10f)
            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (surfaceMode == WidgetSurfaceMode.LightPaper && style != WidgetStylePreset.PosterFull) {
                    Color.argb(28, 16, 18, 24)
                } else {
                    Color.argb(38, 255, 255, 255)
                }
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (surfaceMode == WidgetSurfaceMode.LightPaper && style != WidgetStylePreset.PosterFull) {
                    Color.rgb(28, 30, 36)
                } else {
                    Color.argb(220, 255, 255, 255)
                }
            }
            canvas.drawRoundRect(RectF(padX, trackY, padX + trackW, trackY + barH), barH, barH, trackPaint)
            canvas.drawRoundRect(
                RectF(padX, trackY, padX + trackW * progressFrac.coerceIn(0f, 1f), trackY + barH),
                barH,
                barH,
                fillPaint,
            )
        }

        canvas.restoreToCount(save)

        // Quiet 1.5px hairline border
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = when {
                surfaceMode == WidgetSurfaceMode.LightPaper && style != WidgetStylePreset.PosterFull -> Color.argb(26, 18, 20, 26)
                surfaceMode == WidgetSurfaceMode.FrostedGlass -> Color.argb(56, 255, 255, 255)
                else -> Color.argb(28, 255, 255, 255)
            }
        }
        canvas.drawRoundRect(rect, radius, radius, strokePaint)
        return out
    }

    private fun renderRoundedCover(
        source: Bitmap?,
        accentInt: Int,
        size: Int,
        cornerRadius: Float,
    ): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) })
        if (source != null) {
            drawCenterCrop(canvas, source, rect, paint)
        } else {
            paint.shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                blendSurface(Color.rgb(34, 36, 44), accentInt, 0.35f),
                Color.rgb(20, 21, 26),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(rect, paint)
            paint.shader = null
            drawDMusicGlyph(canvas, size / 2f, size / 2f, size * 0.24f, Color.argb(210, 255, 255, 255))
        }
        canvas.restoreToCount(save)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(32, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(1f, 1f, size - 1f, size - 1f), cornerRadius, cornerRadius, border)
        return out
    }

    private fun renderVinylBitmap(source: Bitmap?, accentInt: Int, size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = size / 2f
        val cy = size / 2f
        val discR = size * 0.47f

        // Matte vinyl platter with subtle radial light catch
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, discR,
                intArrayOf(
                    Color.rgb(34, 35, 41),
                    Color.rgb(14, 15, 18),
                    Color.rgb(28, 29, 34),
                    Color.rgb(12, 12, 15),
                ),
                floatArrayOf(0.42f, 0.65f, 0.84f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, discR, discPaint)

        // Concentric vinyl grooves
        val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = Color.argb(42, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, discR * 0.92f, groove)
        canvas.drawCircle(cx, cy, discR * 0.81f, groove)
        canvas.drawCircle(cx, cy, discR * 0.70f, groove)

        // Center album label
        val labelR = discR * 0.52f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val save = canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, labelR, Path.Direction.CW) })
        if (source != null) {
            drawCenterCrop(canvas, source, RectF(cx - labelR, cy - labelR, cx + labelR, cy + labelR), paint)
        } else {
            paint.color = blendSurface(Color.rgb(38, 40, 48), accentInt, 0.45f)
            canvas.drawCircle(cx, cy, labelR, paint)
        }
        canvas.restoreToCount(save)

        val labelRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(120, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, labelR, labelRing)

        // Center spindle hole
        val holeR = size * 0.055f
        val holeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(14, 15, 18) }
        val holeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = Color.argb(170, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, holeR, holeFill)
        canvas.drawCircle(cx, cy, holeR, holeRing)

        return out
    }

    private fun renderPlayCircle(
        size: Int,
        isPlaying: Boolean,
        isLight: Boolean,
        isPoster: Boolean,
        accentInt: Int,
    ): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cx = size / 2f
        val cy = size / 2f
        val r = size * 0.46f

        // Quiet high-contrast off-white button on dark surfaces, crisp dark ink button on light paper
        val bgColor = when {
            isLight -> Color.rgb(22, 23, 28)
            isPoster -> Color.argb(242, 250, 250, 252)
            else -> Color.rgb(245, 246, 250)
        }
        val fgColor = if (isLight) Color.WHITE else Color.rgb(18, 19, 24)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawCircle(cx, cy, r, circlePaint)

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            style = Paint.Style.FILL
        }
        if (isPlaying) {
            val barW = size * 0.095f
            val barH = size * 0.34f
            val gap = size * 0.075f
            val top = cy - barH / 2f
            val rad = barW * 0.45f
            canvas.drawRoundRect(RectF(cx - gap - barW, top, cx - gap, top + barH), rad, rad, iconPaint)
            canvas.drawRoundRect(RectF(cx + gap, top, cx + gap + barW, top + barH), rad, rad, iconPaint)
        } else {
            val path = Path().apply {
                val left = cx - size * 0.11f
                val right = cx + size * 0.19f
                val halfH = size * 0.18f
                moveTo(left, cy - halfH)
                lineTo(right, cy)
                lineTo(left, cy + halfH)
                close()
            }
            canvas.drawPath(path, iconPaint)
        }
        return out
    }

    private fun drawDMusicGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeCap = Paint.Cap.ROUND
            strokeWidth = r * 0.28f
        }
        val dx = r * 0.55f
        canvas.drawLine(cx - dx, cy - r * 0.42f, cx - dx, cy + r * 0.42f, p)
        canvas.drawLine(cx, cy - r * 0.80f, cx, cy + r * 0.80f, p)
        canvas.drawLine(cx + dx, cy - r * 0.52f, cx + dx, cy + r * 0.52f, p)
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dst: RectF, paint: Paint) {
        val sw = src.width.toFloat().coerceAtLeast(1f)
        val sh = src.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(dst.width() / sw, dst.height() / sh)
        val dw = sw * scale
        val dh = sh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), paint)
    }

    private fun blendSurface(base: Int, tint: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(base) * inv + Color.red(tint) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * inv + Color.green(tint) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * inv + Color.blue(tint) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lightenForDark(color: Int): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * 0.35f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * 0.35f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * 0.35f).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

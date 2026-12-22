package com.dmusic.app.core.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dmusic.app.core.vault.NotificationArtStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Renders customized album artwork bitmaps for the Android 13–15 & Samsung One UI 6/7
 * system Media Notification according to the user's chosen [NotificationArtStyle].
 *
 * Uses a wide 2:1 (768x384) canvas matching Samsung One UI & Material You media cards so
 * styled frames (RoundedCard, VinylDisc, BlurredGlow, MinimalBadge) are NEVER vertically
 * cropped off into vertical side bars, while keeping the focal visual centered inside
 * the 384x384 square safe zone for lockscreen/watch widgets too.
 */
object NotificationArtworkStyler {
    private const val WIDTH = 768
    private const val HEIGHT = 384

    suspend fun renderStyledArtworkPng(
        context: Context,
        artworkUrl: String?,
        style: NotificationArtStyle,
    ): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val rawSource: Bitmap? = if (!artworkUrl.isNullOrBlank() && style != NotificationArtStyle.MinimalBadge) {
                val model: Any = if (artworkUrl.startsWith("/")) File(artworkUrl) else artworkUrl
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(model)
                    .size(544, 544)
                    .allowHardware(false)
                    .build()
                loader.execute(req).image?.toBitmap()
            } else null

            val source = rawSource?.let { trimLetterboxBars(it) }

            val out = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val palette = source?.let { Palette.from(it).maximumColorCount(10).generate() }
            val accentInt = palette?.vibrantSwatch?.rgb
                ?: palette?.lightVibrantSwatch?.rgb
                ?: palette?.dominantSwatch?.rgb
                ?: Color.rgb(235, 51, 79)
            val deepInt = palette?.darkMutedSwatch?.rgb
                ?: palette?.darkVibrantSwatch?.rgb
                ?: Color.rgb(16, 15, 22)

            val wf = WIDTH.toFloat()
            val hf = HEIGHT.toFloat()
            val cx = wf / 2f
            val cy = hf / 2f

            when (style) {
                NotificationArtStyle.Original -> {
                    if (source != null) {
                        drawCenterCrop(canvas, source, RectF(0f, 0f, wf, hf), paint)
                        // Subtle edge scrim for crisp white One UI controls
                        val scrim = Paint().apply {
                            shader = LinearGradient(
                                0f, 0f, 0f, hf,
                                intArrayOf(Color.argb(65, 0, 0, 0), Color.argb(30, 0, 0, 0), Color.argb(120, 0, 0, 0)),
                                floatArrayOf(0f, 0.45f, 1f),
                                Shader.TileMode.CLAMP,
                            )
                        }
                        canvas.drawRect(0f, 0f, wf, hf, scrim)
                    } else {
                        drawMinimalDMusicBadge(canvas)
                    }
                }

                NotificationArtStyle.RoundedCard -> {
                    // Rich wide studio mat + fully-framed rounded square card inside One UI's visible height
                    paint.shader = LinearGradient(
                        0f, 0f, wf, hf,
                        intArrayOf(blendDark(accentInt, 0.46f), blendDark(deepInt, 0.55f), Color.rgb(12, 12, 17)),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null

                    val cardSize = hf * 0.70f // 268px — fits completely with breathing room inside 384px height!
                    val rect = RectF(cx - cardSize / 2f, cy - cardSize / 2f, cx + cardSize / 2f, cy + cardSize / 2f)
                    val radius = cardSize * 0.12f

                    // Soft drop shadow behind card
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(145, 0, 0, 0)
                    }
                    canvas.drawRoundRect(
                        RectF(rect.left + 4f, rect.top + 10f, rect.right + 4f, rect.bottom + 14f),
                        radius + 2f,
                        radius + 2f,
                        shadowPaint,
                    )

                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(canvas, source, rect, paint)
                        canvas.restoreToCount(save)
                    }
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 5f
                        color = Color.argb(215, 255, 255, 255)
                    }
                    canvas.drawRoundRect(rect, radius, radius, stroke)
                }

                NotificationArtStyle.VinylDisc -> {
                    // Full circular vinyl record completely visible inside Samsung One UI's 2:1 wide card!
                    paint.shader = RadialGradient(
                        cx, cy, wf * 0.62f,
                        intArrayOf(blendDark(accentInt, 0.56f), blendDark(deepInt, 0.42f), Color.rgb(9, 9, 13)),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, wf, hf, paint)
                    paint.shader = null

                    val discRadius = hf * 0.41f // 157px radius -> 314px diameter inside 384px height!
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) }
                    canvas.drawCircle(cx, cy + 6f, discRadius + 5f, shadowPaint)

                    val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, discRadius,
                            intArrayOf(Color.rgb(36, 36, 44), Color.rgb(11, 11, 15), Color.rgb(30, 30, 38), Color.rgb(8, 8, 11)),
                            floatArrayOf(0.42f, 0.66f, 0.84f, 1.0f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawCircle(cx, cy, discRadius, discPaint)

                    val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 2f
                        color = Color.argb(72, 255, 255, 255)
                    }
                    canvas.drawCircle(cx, cy, discRadius * 0.94f, groovePaint)
                    canvas.drawCircle(cx, cy, discRadius * 0.82f, groovePaint)
                    canvas.drawCircle(cx, cy, discRadius * 0.70f, groovePaint)

                    val labelRadius = discRadius * 0.54f
                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addCircle(cx, cy, labelRadius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(
                            canvas,
                            source,
                            RectF(cx - labelRadius, cy - labelRadius, cx + labelRadius, cy + labelRadius),
                            paint,
                        )
                        canvas.restoreToCount(save)
                    }
                    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4f
                        color = accentInt
                    }
                    canvas.drawCircle(cx, cy, labelRadius, ringPaint)

                    val spindleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 12, 16) }
                    val spindleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 3.5f
                        color = Color.argb(195, 255, 255, 255)
                    }
                    canvas.drawCircle(cx, cy, discRadius * 0.13f, spindleFill)
                    canvas.drawCircle(cx, cy, discRadius * 0.13f, spindleRing)
                }

                NotificationArtStyle.BlurredGlow -> {
                    // Downsampled soft-blur album backdrop + glowing radial aura + centered floating poster
                    if (source != null) {
                        val tiny = Bitmap.createScaledBitmap(source, 24, 12, true)
                        drawCenterCrop(canvas, tiny, RectF(0f, 0f, wf, hf), paint)
                        tiny.recycle()
                    } else {
                        canvas.drawColor(Color.rgb(14, 13, 20))
                    }
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, wf * 0.55f,
                            Color.argb(145, Color.red(accentInt), Color.green(accentInt), Color.blue(accentInt)),
                            Color.argb(200, 10, 10, 15),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRect(0f, 0f, wf, hf, glowPaint)

                    val posterSize = hf * 0.64f // 246px centered cleanly
                    val rect = RectF(cx - posterSize / 2f, cy - posterSize / 2f, cx + posterSize / 2f, cy + posterSize / 2f)
                    val radius = posterSize * 0.10f
                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(canvas, source, rect, paint)
                        canvas.restoreToCount(save)
                    }
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4f
                        color = Color.argb(185, 255, 255, 255)
                    }
                    canvas.drawRoundRect(rect, radius, radius, border)
                }

                NotificationArtStyle.MinimalBadge -> {
                    drawMinimalDMusicBadge(canvas)
                }
            }

            if (source != null && source !== rawSource) {
                source.recycle()
            }

            val baos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            out.recycle()
            baos.toByteArray()
        }.getOrNull()
    }

    private fun drawMinimalDMusicBadge(canvas: Canvas) {
        val wf = WIDTH.toFloat()
        val hf = HEIGHT.toFloat()
        val cx = wf / 2f
        val cy = hf / 2f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(Color.rgb(185, 28, 56), Color.rgb(54, 16, 28), Color.rgb(16, 14, 20)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, bg)

        val s = hf * 0.68f
        val left = cx - s / 2f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.085f
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        canvas.drawLine(left + s * 0.24f, cy - s * 0.12f, left + s * 0.24f, cy + s * 0.12f, barPaint)
        canvas.drawLine(left + s * 0.38f, cy - s * 0.24f, left + s * 0.38f, cy + s * 0.24f, barPaint)
        canvas.drawLine(left + s * 0.52f, cy - s * 0.16f, left + s * 0.52f, cy + s * 0.16f, barPaint)

        val arc = Path().apply {
            moveTo(left + s * 0.62f, cy - s * 0.24f)
            cubicTo(
                left + s * 0.86f, cy - s * 0.24f,
                left + s * 0.88f, cy + s * 0.24f,
                left + s * 0.62f, cy + s * 0.24f,
            )
        }
        canvas.drawPath(arc, barPaint)
    }

    /**
     * Strips baked-in black letterbox/pillarbox bars from YouTube 4:3 / 16:9 thumbnails so album covers
     * NEVER show ugly black side or top/bottom borders inside Samsung One UI media controls.
     */
    private fun trimLetterboxBars(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 64 || h < 64) return src

        fun isDarkPixel(px: Int): Boolean {
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            return r < 22 && g < 22 && b < 22
        }

        fun isDarkRow(y: Int): Boolean {
            var dark = 0
            val samples = 16
            for (i in 0 until samples) {
                val x = (w * (i + 0.5f) / samples).toInt().coerceIn(0, w - 1)
                if (isDarkPixel(src.getPixel(x, y))) dark++
            }
            return dark >= samples - 1
        }

        fun isDarkCol(x: Int): Boolean {
            var dark = 0
            val samples = 16
            for (i in 0 until samples) {
                val y = (h * (i + 0.5f) / samples).toInt().coerceIn(0, h - 1)
                if (isDarkPixel(src.getPixel(x, y))) dark++
            }
            return dark >= samples - 1
        }

        var top = 0
        var bottom = h - 1
        var left = 0
        var right = w - 1

        val maxTrimY = (h * 0.24f).toInt()
        val maxTrimX = (w * 0.26f).toInt()

        while (top < maxTrimY && isDarkRow(top)) top++
        while (bottom > h - 1 - maxTrimY && isDarkRow(bottom)) bottom--
        while (left < maxTrimX && isDarkCol(left)) left++
        while (right > w - 1 - maxTrimX && isDarkCol(right)) right--

        val newW = right - left + 1
        val newH = bottom - top + 1
        val trimmedAny = (top > 4 || h - 1 - bottom > 4 || left > 4 || w - 1 - right > 4)
        return if (trimmedAny && newW >= w / 2 && newH >= h / 2) {
            runCatching { Bitmap.createBitmap(src, left, top, newW, newH) }.getOrDefault(src)
        } else {
            src
        }
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dest: RectF, paint: Paint) {
        val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1)
        val dstRatio = dest.width() / dest.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (src.height * dstRatio).toInt()
            val left = (src.width - cropW) / 2
            Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / dstRatio).toInt()
            val top = (src.height - cropH) / 2
            Rect(0, top, src.width, top + cropH)
        }
        canvas.drawBitmap(src, srcRect, dest, paint)
    }

    private fun blendDark(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

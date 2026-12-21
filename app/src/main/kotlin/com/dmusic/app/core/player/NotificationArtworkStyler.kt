package com.dmusic.app.core.player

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
import com.dmusic.app.core.vault.NotificationArtStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Renders customized album artwork bitmaps for the Android system Media Notification
 * according to the user's chosen [NotificationArtStyle].
 * Encodes as compact 384x384 JPEG (~25 KB) for instant Binder IPC & Samsung One UI rendering.
 */
object NotificationArtworkStyler {
    private const val SIZE = 384

    suspend fun renderStyledArtworkPng(
        context: Context,
        artworkUrl: String?,
        style: NotificationArtStyle,
    ): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val source: Bitmap? = if (!artworkUrl.isNullOrBlank() && style != NotificationArtStyle.MinimalBadge) {
                val model: Any = if (artworkUrl.startsWith("/")) File(artworkUrl) else artworkUrl
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(model)
                    .size(SIZE, SIZE)
                    .allowHardware(false)
                    .build()
                loader.execute(req).image?.toBitmap()
            } else null

            val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val accentInt = source?.let {
                val p = Palette.from(it).maximumColorCount(8).generate()
                p.vibrantSwatch?.rgb ?: p.dominantSwatch?.rgb
            } ?: Color.rgb(235, 51, 79)

            when (style) {
                NotificationArtStyle.Original -> {
                    if (source != null) {
                        drawCenterCrop(canvas, source, RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), paint)
                    } else {
                        drawMinimalDMusicBadge(canvas)
                    }
                }
                NotificationArtStyle.RoundedCard -> {
                    // Clearly visible inset card with crisp white border & album-tinted dark studio mat
                    paint.shader = LinearGradient(
                        0f, 0f, SIZE.toFloat(), SIZE.toFloat(),
                        blendDark(accentInt, 0.45f),
                        Color.rgb(14, 13, 20),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
                    paint.shader = null

                    val inset = SIZE * 0.16f
                    val rect = RectF(inset, inset, SIZE - inset, SIZE - inset)
                    val radius = SIZE * 0.11f
                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(canvas, source, rect, paint)
                        canvas.restoreToCount(save)
                    }
                    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 6f
                        color = Color.argb(190, 255, 255, 255)
                    }
                    canvas.drawRoundRect(rect, radius, radius, stroke)
                }
                NotificationArtStyle.VinylDisc -> {
                    val cx = SIZE / 2f
                    val cy = SIZE / 2f
                    paint.shader = RadialGradient(
                        cx, cy, SIZE * 0.72f,
                        blendDark(accentInt, 0.48f),
                        Color.rgb(10, 9, 13),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
                    paint.shader = null

                    val discRadius = SIZE * 0.43f
                    val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, discRadius,
                            intArrayOf(Color.rgb(34, 34, 42), Color.rgb(10, 10, 14), Color.rgb(28, 28, 36), Color.rgb(8, 8, 10)),
                            floatArrayOf(0.45f, 0.68f, 0.84f, 1.0f),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawCircle(cx, cy, discRadius, discPaint)

                    val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 2.5f
                        color = Color.argb(60, 255, 255, 255)
                    }
                    canvas.drawCircle(cx, cy, discRadius * 0.92f, groovePaint)
                    canvas.drawCircle(cx, cy, discRadius * 0.78f, groovePaint)

                    val labelRadius = discRadius * 0.56f
                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addCircle(cx, cy, labelRadius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(canvas, source, RectF(cx - labelRadius, cy - labelRadius, cx + labelRadius, cy + labelRadius), paint)
                        canvas.restoreToCount(save)
                    }
                    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4.5f
                        color = accentInt
                    }
                    canvas.drawCircle(cx, cy, labelRadius, ringPaint)

                    val spindleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 12, 16) }
                    val spindleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4f
                        color = Color.argb(180, 255, 255, 255)
                    }
                    canvas.drawCircle(cx, cy, SIZE * 0.06f, spindleFill)
                    canvas.drawCircle(cx, cy, SIZE * 0.06f, spindleRing)
                }
                NotificationArtStyle.BlurredGlow -> {
                    paint.shader = RadialGradient(
                        SIZE * 0.5f, SIZE * 0.44f, SIZE * 0.78f,
                        accentInt,
                        Color.rgb(12, 10, 16),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
                    paint.shader = null
                    val scrim = Paint().apply { color = Color.argb(95, 8, 8, 12) }
                    canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), scrim)

                    val inset = SIZE * 0.20f
                    val rect = RectF(inset, inset, SIZE - inset, SIZE - inset)
                    val radius = SIZE * 0.09f
                    if (source != null) {
                        val save = canvas.save()
                        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                        canvas.clipPath(path)
                        drawCenterCrop(canvas, source, rect, paint)
                        canvas.restoreToCount(save)
                    }
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4.5f
                        color = Color.argb(165, 255, 255, 255)
                    }
                    canvas.drawRoundRect(rect, radius, radius, border)
                }
                NotificationArtStyle.MinimalBadge -> {
                    drawMinimalDMusicBadge(canvas)
                }
            }

            val baos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            out.recycle()
            baos.toByteArray()
        }.getOrNull()
    }

    private fun drawMinimalDMusicBadge(canvas: Canvas) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, SIZE.toFloat(), SIZE.toFloat(),
                Color.rgb(235, 51, 79),
                Color.rgb(201, 33, 60),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), bg)

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = SIZE * 0.07f
            strokeCap = Paint.Cap.ROUND
            color = Color.WHITE
        }
        val cy = SIZE / 2f
        canvas.drawLine(SIZE * 0.27f, cy - SIZE * 0.11f, SIZE * 0.27f, cy + SIZE * 0.11f, barPaint)
        canvas.drawLine(SIZE * 0.39f, cy - SIZE * 0.21f, SIZE * 0.39f, cy + SIZE * 0.21f, barPaint)
        canvas.drawLine(SIZE * 0.51f, cy - SIZE * 0.14f, SIZE * 0.51f, cy + SIZE * 0.14f, barPaint)

        val arc = Path().apply {
            moveTo(SIZE * 0.60f, cy - SIZE * 0.21f)
            cubicTo(
                SIZE * 0.82f, cy - SIZE * 0.21f,
                SIZE * 0.84f, cy + SIZE * 0.21f,
                SIZE * 0.60f, cy + SIZE * 0.21f,
            )
        }
        canvas.drawPath(arc, barPaint)
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dest: RectF, paint: Paint) {
        val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1)
        val dstRatio = dest.width() / dest.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (src.height * dstRatio).toInt()
            val left = (src.width - cropW) / 2
            android.graphics.Rect(left, 0, left + cropW, src.height)
        } else {
            val cropH = (src.width / dstRatio).toInt()
            val top = (src.height - cropH) / 2
            android.graphics.Rect(0, top, src.width, top + cropH)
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

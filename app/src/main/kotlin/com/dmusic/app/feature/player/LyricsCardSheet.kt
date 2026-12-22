package com.dmusic.app.feature.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.model.LyricLine
import com.dmusic.app.core.model.Track
import com.dmusic.app.feature.settings.DMusicOptionChip
import com.dmusic.app.feature.settings.DMusicPrimaryButton
import com.dmusic.app.feature.settings.DMusicSecondaryButton
import com.dmusic.app.feature.settings.DMusicSegmentedBar
import com.dmusic.app.feature.settings.DMusicToggle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class LyricsCardTheme(val label: String) {
    AlbumMood("Warna Album"),
    Obsidian("Obsidian"),
    PaperEditorial("Editorial"),
    PosterBlur("Poster Blur"),
}

enum class LyricsCardRatio(val label: String, val w: Int, val h: Int) {
    Story("Story 9:16", 1080, 1920),
    Square("Persegi 1:1", 1080, 1080),
}

/**
 * Shareable Lyrics Quote Poster Card Builder (WA Status / IG Story / Gallery):
 * Lets users pick 1–4 synced lyric lines, style the editorial poster card, preview live,
 * render a crisp 1080px PNG via Android Canvas, and share or save directly to Gallery.
 */
@Composable
fun LyricsCardDialog(
    track: Track,
    lines: List<LyricLine>,
    activePositionMs: Long,
    isSynced: Boolean = true,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val selectableLines = remember(track.id, lines) { lines.filter { !it.isInstrumental && it.text.isNotBlank() } }
    val initialSelected = remember(track.id, selectableLines, isSynced) {
        val activeIdx = if (isSynced) {
            selectableLines.indexOfLast { it.startMs <= activePositionMs }.coerceAtLeast(0)
        } else {
            0
        }
        buildList {
            if (activeIdx in selectableLines.indices) add(activeIdx)
            if (activeIdx + 1 in selectableLines.indices) add(activeIdx + 1)
        }
    }
    val pickedIndices = remember(track.id, selectableLines) { mutableStateListOf<Int>().apply { addAll(initialSelected) } }
    var cardTheme by remember { mutableStateOf(LyricsCardTheme.AlbumMood) }
    var ratio by remember { mutableStateOf(LyricsCardRatio.Story) }
    var includeTranslation by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }

    val selectedLines = remember(pickedIndices.toList(), selectableLines) {
        pickedIndices.sorted().mapNotNull { selectableLines.getOrNull(it) }
    }
    val hasTranslations = remember(selectableLines) { selectableLines.any { !it.translation.isNullOrBlank() } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kartu Kutipan Lirik", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Pilih 1–4 baris lirik (${selectedLines.size}/4 dipilih)",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                // Live Poster Card Preview
                val previewBg = when (cardTheme) {
                    LyricsCardTheme.AlbumMood -> Brush.linearGradient(
                        listOf(visuals.albumColors.primary.copy(alpha = 0.85f), visuals.albumColors.deepBase)
                    )
                    LyricsCardTheme.Obsidian -> Brush.verticalGradient(listOf(Color(0xFF17171D), Color(0xFF0A0A0D)))
                    LyricsCardTheme.PaperEditorial -> Brush.verticalGradient(listOf(Color(0xFFF6F2EA), Color(0xFFEBE4D7)))
                    LyricsCardTheme.PosterBlur -> Brush.linearGradient(
                        listOf(visuals.albumColors.secondary.copy(alpha = 0.9f), Color(0xFF101016))
                    )
                }
                val cardInk = if (cardTheme == LyricsCardTheme.PaperEditorial) Color(0xFF181614) else Color.White

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(previewBg)
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(
                                model = track.bestThumbUrl(240),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color.Black.copy(alpha = 0.25f)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, color = cardInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artistLine, color = cardInk.copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (selectedLines.isEmpty()) {
                                Text("Pilih baris lirik di bawah...", color = cardInk.copy(alpha = 0.55f), fontSize = 15.sp)
                            } else {
                                selectedLines.forEach { ln ->
                                    Text(
                                        text = ln.text,
                                        color = cardInk,
                                        fontFamily = visuals.lyricFont,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 21.sp,
                                    )
                                    if (includeTranslation && !ln.translation.isNullOrBlank()) {
                                        Text(
                                            text = ln.translation,
                                            color = cardInk.copy(alpha = 0.70f),
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("D'Music", color = cardInk.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(ratio.label, color = cardInk.copy(alpha = 0.45f), fontSize = 10.sp)
                        }
                    }
                }

                // Style & Ratio pickers
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LyricsCardTheme.entries.forEach { th ->
                        DMusicOptionChip(
                            label = th.label,
                            selected = cardTheme == th,
                            onClick = { cardTheme = th },
                        )
                    }
                }

                DMusicSegmentedBar(
                    options = LyricsCardRatio.entries,
                    selected = ratio,
                    labelOf = { it.label },
                    onSelect = { ratio = it },
                )

                if (hasTranslations) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sertakan terjemahan", color = visuals.text, fontSize = 13.sp)
                        DMusicToggle(checked = includeTranslation, onCheckedChange = { includeTranslation = it })
                    }
                }

                // Selectable Lyric Lines List
                if (selectableLines.isEmpty()) {
                    Text("Lirik belum tersedia untuk lagu ini.", color = visuals.textDim, fontSize = 13.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false).heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(selectableLines, key = { idx, ln -> "${idx}_${ln.startMs}" }) { idx, ln ->
                            val picked = idx in pickedIndices
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (picked) visuals.accent.copy(alpha = 0.16f) else visuals.text.copy(alpha = 0.04f))
                                    .border(
                                        0.8.dp,
                                        if (picked) visuals.accent.copy(alpha = 0.55f) else Color.Transparent,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        if (picked) {
                                            pickedIndices.remove(idx)
                                        } else if (pickedIndices.size < 4) {
                                            pickedIndices.add(idx)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = ln.text,
                                    color = if (picked) visuals.text else visuals.textDim,
                                    fontSize = 13.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                )
                                if (picked) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DMusicSecondaryButton(
                        text = if (exporting) "..." else "Simpan Galeri",
                        icon = Icons.Rounded.Download,
                        enabled = !exporting && selectedLines.isNotEmpty(),
                        onClick = {
                            exporting = true
                            scope.launch {
                                val res = runCatching {
                                    val bmp = renderLyricsPosterBitmap(
                                        context = context,
                                        track = track,
                                        lines = selectedLines,
                                        theme = cardTheme,
                                        ratio = ratio,
                                        includeTranslation = includeTranslation,
                                        fallbackAccent = visuals.accent.toArgb(),
                                    )
                                    try {
                                        savePosterToGallery(context, bmp, track.title)
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                                exporting = false
                                onMessage(if (res.isSuccess) "Kartu lirik disimpan ke Galeri (Pictures/D'Music)" else "Gagal menyimpan gambar")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    DMusicPrimaryButton(
                        text = if (exporting) "Membuat..." else "Bagikan",
                        icon = Icons.Rounded.Share,
                        enabled = !exporting && selectedLines.isNotEmpty(),
                        onClick = {
                            exporting = true
                            scope.launch {
                                val res = runCatching {
                                    val bmp = renderLyricsPosterBitmap(
                                        context = context,
                                        track = track,
                                        lines = selectedLines,
                                        theme = cardTheme,
                                        ratio = ratio,
                                        includeTranslation = includeTranslation,
                                        fallbackAccent = visuals.accent.toArgb(),
                                    )
                                    try {
                                        sharePosterImage(context, bmp, track.title)
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                                exporting = false
                                if (res.isFailure) onMessage("Gagal membagikan kartu lirik")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private suspend fun renderLyricsPosterBitmap(
    context: Context,
    track: Track,
    lines: List<LyricLine>,
    theme: LyricsCardTheme,
    ratio: LyricsCardRatio,
    includeTranslation: Boolean,
    fallbackAccent: Int,
): Bitmap = withContext(Dispatchers.IO) {
    val w = ratio.w
    val h = ratio.h
    val artBmp: Bitmap? = track.bestThumbUrl(720)?.let { url ->
        runCatching {
            val req = ImageRequest.Builder(context).data(url).size(600, 600).allowHardware(false).build()
            SingletonImageLoader.get(context).execute(req).image?.toBitmap()
        }.getOrNull()
    }
    val pal = artBmp?.let { Palette.from(it).maximumColorCount(12).generate() }
    val primary = pal?.vibrantSwatch?.rgb ?: pal?.dominantSwatch?.rgb ?: fallbackAccent
    val deep = pal?.darkMutedSwatch?.rgb ?: pal?.darkVibrantSwatch?.rgb ?: android.graphics.Color.rgb(16, 15, 22)

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    val isPaper = theme == LyricsCardTheme.PaperEditorial
    val ink = if (isPaper) android.graphics.Color.rgb(24, 22, 20) else android.graphics.Color.WHITE
    val subInk = if (isPaper) android.graphics.Color.argb(175, 24, 22, 20) else android.graphics.Color.argb(190, 255, 255, 255)

    // 1. Backdrop
    when (theme) {
        LyricsCardTheme.AlbumMood -> {
            paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(primary, deep, android.graphics.Color.rgb(12, 11, 16)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }
        LyricsCardTheme.Obsidian -> {
            paint.shader = RadialGradient(w * 0.25f, h * 0.2f, w * 1.1f, android.graphics.Color.argb(90, android.graphics.Color.red(primary), android.graphics.Color.green(primary), android.graphics.Color.blue(primary)), android.graphics.Color.rgb(10, 10, 14), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }
        LyricsCardTheme.PaperEditorial -> {
            paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), android.graphics.Color.rgb(248, 244, 236), android.graphics.Color.rgb(235, 228, 214), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }
        LyricsCardTheme.PosterBlur -> {
            if (artBmp != null) {
                val tiny = Bitmap.createScaledBitmap(artBmp, 24, 24, true)
                canvas.drawBitmap(tiny, null, Rect(0, 0, w, h), paint)
                tiny.recycle()
            } else {
                canvas.drawColor(deep)
            }
            val scrim = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), android.graphics.Color.argb(120, 0, 0, 0), android.graphics.Color.argb(215, 10, 10, 15), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrim)
        }
    }

    // 2. Centered Editorial Quote Card Container
    val padX = w * 0.09f
    val cardLeft = padX
    val cardRight = w - padX
    val cardW = cardRight - cardLeft
    val cardTop = if (ratio == LyricsCardRatio.Story) h * 0.20f else h * 0.10f
    val cardBottom = if (ratio == LyricsCardRatio.Story) h * 0.80f else h * 0.90f
    val cardRect = RectF(cardLeft, cardTop, cardRight, cardBottom)

    val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isPaper) android.graphics.Color.argb(235, 255, 252, 246) else android.graphics.Color.argb(115, 10, 10, 14)
    }
    canvas.drawRoundRect(cardRect, 52f, 52f, cardBgPaint)
    val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = if (isPaper) android.graphics.Color.argb(36, 20, 18, 16) else android.graphics.Color.argb(56, 255, 255, 255)
    }
    canvas.drawRoundRect(cardRect, 52f, 52f, cardBorder)

    val innerPad = 68f
    val innerLeft = cardLeft + innerPad
    val innerW = (cardW - innerPad * 2).toInt()
    var cursorY = cardTop + innerPad

    // 3. Header: Album cover + Title + Artist
    val artSize = 136f
    if (artBmp != null) {
        val dst = RectF(innerLeft, cursorY, innerLeft + artSize, cursorY + artSize)
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(dst, 26f, 26f, Path.Direction.CW) })
        canvas.drawBitmap(artBmp, null, dst, paint)
        canvas.restoreToCount(save)
    }
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = 40f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = subInk
        textSize = 31f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val metaX = innerLeft + artSize + 30f
    val metaMaxW = (cardRight - innerPad - metaX).toInt().coerceAtLeast(100)
    val titleLayout = StaticLayout.Builder.obtain(track.title, 0, track.title.length, titlePaint, metaMaxW).setMaxLines(2).build()
    canvas.save()
    canvas.translate(metaX, cursorY + 12f)
    titleLayout.draw(canvas)
    canvas.translate(0f, titleLayout.height + 10f)
    val artistLayout = StaticLayout.Builder.obtain(track.artistLine, 0, track.artistLine.length, artistPaint, metaMaxW).setMaxLines(1).build()
    artistLayout.draw(canvas)
    canvas.restore()

    cursorY += artSize + 68f

    // 4. Main Lyric Quote Lines
    val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = if (lines.size <= 2) 60f else 48f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val transPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = subInk
        textSize = 34f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val maxQuoteBottom = cardBottom - 130f
    lines.forEach { ln ->
        if (cursorY < maxQuoteBottom) {
            val lLayout = StaticLayout.Builder.obtain(ln.text, 0, ln.text.length, quotePaint, innerW).setLineSpacing(10f, 1.0f).build()
            canvas.save()
            canvas.translate(innerLeft, cursorY)
            lLayout.draw(canvas)
            canvas.restore()
            cursorY += lLayout.height + 20f

            if (includeTranslation && !ln.translation.isNullOrBlank() && cursorY < maxQuoteBottom) {
                val tLayout = StaticLayout.Builder.obtain(ln.translation, 0, ln.translation.length, transPaint, innerW).build()
                canvas.save()
                canvas.translate(innerLeft, cursorY)
                tLayout.draw(canvas)
                canvas.restore()
                cursorY += tLayout.height + 24f
            }
        }
    }

    // 5. Footer D'Music signature
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = subInk
        textSize = 30f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    canvas.drawText("D'Music", innerLeft, cardBottom - 56f, footerPaint)
    out
}

private suspend fun sharePosterImage(context: Context, bitmap: Bitmap, title: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        // Keep cache tidy by removing previously shared temporary card files
        dir.listFiles()?.forEach { old -> runCatching { old.delete() } }
        val outFile = File(dir, "dmusic_lyric_card_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 96, out) }
        outFile
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "$title · D'Music")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Bagikan Kartu Lirik").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    withContext(Dispatchers.Main) {
        context.startActivity(chooser)
    }
}

private suspend fun savePosterToGallery(context: Context, bitmap: Bitmap, title: String) = withContext(Dispatchers.IO) {
    val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32).ifBlank { "lyric" }
    val fileName = "DMusic_${safeName}_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/D'Music")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore insert failed")
        resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 96, out) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "D'Music").apply { mkdirs() }
        FileOutputStream(File(dir, fileName)).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 96, out) }
    }
}

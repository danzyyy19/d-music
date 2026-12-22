package com.dmusic.app.feature.browse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import com.dmusic.app.core.local.LocalAudioFolder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dmusic.app.SpotifyTransferUiState
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.model.AccountChannel
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.ProxyMode
import com.dmusic.app.core.network.ProxyUrlParser
import com.dmusic.app.core.recognize.HumRecognizePhase
import com.dmusic.app.core.recognize.MelodyContour
import com.dmusic.app.core.recognize.RecognizePhase

@Composable
fun SongRecognitionDialog(
    phase: RecognizePhase,
    humPhase: HumRecognizePhase = HumRecognizePhase.Idle,
    currentTrack: Track? = null,
    onStartAgain: () -> Unit,
    onStartHumPitch: () -> Unit = {},
    onCancelHumPitch: () -> Unit = {},
    onSaveContourForCurrent: (MelodyContour) -> Unit = {},
    onIdentifyLyricsPhrase: (String) -> Unit = {},
    onIdentifyLyricsHypotheses: (List<String>) -> Unit = { list -> list.firstOrNull()?.let(onIdentifyLyricsPhrase) },
    onCancel: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onSearchQuery: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val strings = com.dmusic.app.core.designsystem.LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var mode by remember { mutableStateOf(0) } // 0 = Dengar Musik, 1 = Nyanyi Lirik, 2 = Senandung Nada (YIN Pitch)
    var lyricDraft by remember { mutableStateOf("") }
    var voiceStatus by remember { mutableStateOf<String?>(null) }
    var inAppListening by remember { mutableStateOf(false) }
    var partialHeard by remember { mutableStateOf("") }
    var humBars by remember { mutableStateOf(List(12) { 0.14f }) }
    var speechRecRef by remember { mutableStateOf<android.speech.SpeechRecognizer?>(null) }

    fun stopInAppSingRecognizer() {
        inAppListening = false
        runCatching { speechRecRef?.stopListening() }
        runCatching { speechRecRef?.cancel() }
        runCatching { speechRecRef?.destroy() }
        speechRecRef = null
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            stopInAppSingRecognizer()
            onCancelHumPitch()
        }
    }

    fun startInAppSingRecognizer() {
        stopInAppSingRecognizer()
        voiceStatus = null
        partialHeard = ""
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(context)) {
            voiceStatus = "Pengenal suara perangkat tidak tersedia — ketik potongan lirik di bawah."
            return
        }
        val sr = runCatching { android.speech.SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (sr == null) {
            voiceStatus = "Gagal memulai mikrofon pengenal lirik. Ketik potongan lirik di bawah."
            return
        }
        speechRecRef = sr
        sr.setRecognitionListener(object : android.speech.RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {
                inAppListening = true
                voiceStatus = null
            }

            override fun onBeginningOfSpeech() {
                inAppListening = true
            }

            override fun onRmsChanged(rmsdB: Float) {
                val level = ((rmsdB + 2f) / 12f).coerceIn(0.10f, 1.0f)
                humBars = List(12) { idx ->
                    val dist = kotlin.math.abs(idx - 5.5f) / 5.5f
                    (level * (1f - dist * 0.45f) + ((idx * 17) % 10) * 0.015f).coerceIn(0.10f, 1f)
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                inAppListening = false
            }

            override fun onError(error: Int) {
                inAppListening = false
                val msg = when (error) {
                    android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                    android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> "Suara lirik belum tertangkap jelas. Coba nyanyikan lebih dekat ke mikrofon."
                    android.speech.SpeechRecognizer.ERROR_NETWORK,
                    android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    -> "Koneksi internet dibutuhkan untuk mencocokkan suara."
                    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Izin mikrofon belum diberikan."
                    else -> "Belum dapat mengenali suara (kode $error). Coba lagi atau ketik liriknya."
                }
                if (partialHeard.trim().length >= 4) {
                    val fallback = partialHeard.trim()
                    lyricDraft = fallback
                    onIdentifyLyricsHypotheses(listOf(fallback))
                } else {
                    voiceStatus = msg
                }
                stopInAppSingRecognizer()
            }

            override fun onResults(results: android.os.Bundle?) {
                inAppListening = false
                val matches = results?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.map { it.trim() }
                    ?.filter { it.length >= 3 }
                    .orEmpty()
                stopInAppSingRecognizer()
                if (matches.isNotEmpty()) {
                    lyricDraft = matches.first()
                    partialHeard = matches.first()
                    voiceStatus = null
                    onIdentifyLyricsHypotheses(matches)
                } else if (partialHeard.trim().length >= 3) {
                    val fallback = partialHeard.trim()
                    lyricDraft = fallback
                    onIdentifyLyricsHypotheses(listOf(fallback))
                } else {
                    voiceStatus = "Lirik tidak tertangkap. Nyanyikan lebih jelas atau ketik penggalannya."
                }
            }

            override fun onPartialResults(partialResults: android.os.Bundle?) {
                val p = partialResults?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (p.isNotBlank()) partialHeard = p
            }

            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
        })

        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(android.speech.RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(android.speech.RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        inAppListening = true
        runCatching { sr.startListening(intent) }.onFailure {
            inAppListening = false
            voiceStatus = "Gagal membuka pengenal suara internal. Ketik potongan lirik di bawah."
            stopInAppSingRecognizer()
        }
    }

    Dialog(
        onDismissRequest = {
            stopInAppSingRecognizer()
            onCancelHumPitch()
            onCancel()
            onDismiss()
        },
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Mic, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                        Text(strings.recognizeSongTitle, color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = { stopInAppSingRecognizer(); onCancelHumPitch(); onCancel(); onDismiss() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, strings.close, tint = visuals.textDim)
                    }
                }

                // 3-Mode Switcher: Dengar Musik (Shazam) · Nyanyi Lirik · Senandung Nada (YIN Pitch Contour)
                com.dmusic.app.feature.settings.DMusicSegmentedBar(
                    options = listOf(0, 1, 2),
                    selected = mode,
                    labelOf = {
                        when (it) {
                            0 -> "Dengar"
                            1 -> "Lirik"
                            else -> "Senandung"
                        }
                    },
                    onSelect = { nextMode ->
                        if (mode != nextMode) {
                            stopInAppSingRecognizer()
                            onCancelHumPitch()
                            onCancel()
                            mode = nextMode
                            voiceStatus = null
                            partialHeard = ""
                        }
                    },
                )

                when {
                    mode == 2 -> {
                        when (humPhase) {
                            is HumRecognizePhase.Idle -> {
                                Text(
                                    "Senandungkan nada (\"hmm-hmm\" atau bersiul) selama 7 detik — algoritma YIN Pitch Contour mengenali melodi bahkan saat offline.",
                                    color = visuals.textDim,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                )
                                Button(
                                    onClick = onStartHumPitch,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.MusicNote, null, tint = visuals.onAccent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mulai Senandung Nada", color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            is HumRecognizePhase.Listening -> {
                                // Live YIN Pitch Contour Oscilloscope Canvas
                                val accentColor = visuals.accent
                                val guideColor = visuals.text.copy(alpha = 0.08f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(visuals.text.copy(alpha = 0.04f))
                                        .border(0.7.dp, visuals.text.copy(alpha = 0.09f), RoundedCornerShape(14.dp)),
                                ) {
                                    Canvas(modifier = Modifier.matchParentSize().padding(horizontal = 10.dp, vertical = 10.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        // Subtle musical staff reference lines
                                        listOf(0.2f, 0.5f, 0.8f).forEach { frac ->
                                            drawLine(
                                                color = guideColor,
                                                start = Offset(0f, h * frac),
                                                end = Offset(w, h * frac),
                                                strokeWidth = 1f,
                                            )
                                        }
                                        val pts = humPhase.pitchTrail
                                        if (pts.size >= 2) {
                                            val stepX = w / (pts.size - 1).coerceAtLeast(1)
                                            val path = Path()
                                            var started = false
                                            pts.forEachIndexed { idx, v ->
                                                if (v > 0.01f) {
                                                    val x = idx * stepX
                                                    val y = (1f - v.coerceIn(0f, 1f)) * h
                                                    if (!started) {
                                                        path.moveTo(x, y)
                                                        started = true
                                                    } else {
                                                        path.lineTo(x, y)
                                                    }
                                                } else {
                                                    started = false
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = accentColor,
                                                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(visuals.surface.copy(alpha = 0.86f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (humPhase.currentHz > 0f) "${humPhase.currentNote} · ${humPhase.currentHz.toInt()} Hz" else "Menunggu nada...",
                                            color = if (humPhase.voicedDetected) visuals.accent else visuals.textDim,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                        )
                                    }
                                }
                                Text(
                                    text = "Menangkap kontur nada... (${humPhase.elapsedSec}/7 dtk)",
                                    color = visuals.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                )
                                OutlinedButton(
                                    onClick = onCancelHumPitch,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Batalkan", color = visuals.text)
                                }
                            }
                            is HumRecognizePhase.Analyzing -> {
                                CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                                Text("Mencocokkan kontur melodi (DTW)...", color = visuals.text, fontSize = 14.sp)
                            }
                            is HumRecognizePhase.Result -> {
                                val contour = humPhase.contour
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(visuals.text.copy(alpha = 0.04f))
                                        .border(0.7.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = "Melodi: ${contour.noteNames.take(8).joinToString(" → ")}",
                                        color = visuals.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Tempo ~${contour.estimatedBpm} BPM · Pola ${contour.parsonsCode.take(14)}",
                                        color = visuals.textDim,
                                        fontSize = 11.sp,
                                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                                if (humPhase.matches.isEmpty()) {
                                    Text(
                                        "Belum ada pola melodi cocok di bank lokal. Putar lagu favorit lalu simpan melodinya di bawah agar bisa dikenali instan bahkan saat offline.",
                                        color = visuals.textDim,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        items(humPhase.matches, key = { "${it.title}_${it.artist}_${it.sourceLabel}" }) { cand ->
                                            val pct = (cand.score * 100f).toInt().coerceIn(1, 99)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(visuals.text.copy(alpha = 0.045f))
                                                    .clickable {
                                                        val resolved = cand.track
                                                        if (resolved != null) {
                                                            onPlayTrack(resolved)
                                                        } else {
                                                            onSearchQuery("${cand.title} ${cand.artist}")
                                                        }
                                                        onDismiss()
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                val thumb = cand.track?.bestThumbUrl(96)
                                                if (!thumb.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = thumb,
                                                        contentDescription = cand.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)),
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(visuals.accent.copy(alpha = 0.14f)),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(Icons.Rounded.MusicNote, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(cand.title, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("${cand.artist} · ${cand.sourceLabel}", color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Text(
                                                    text = "$pct%",
                                                    color = visuals.accent,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (currentTrack != null && contour.intervals.size >= 3) {
                                    OutlinedButton(
                                        onClick = { onSaveContourForCurrent(contour) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Rounded.BookmarkAdd, null, tint = visuals.accent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Simpan nada untuk \"${currentTrack.title}\"",
                                            color = visuals.text,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Button(
                                    onClick = onStartHumPitch,
                                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Senandung Lagi", color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            is HumRecognizePhase.Failed -> {
                                Text(humPhase.message, color = visuals.danger, fontSize = 13.sp)
                                Button(
                                    onClick = onStartHumPitch,
                                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(strings.retry, color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    mode == 1 && inAppListening -> {
                        Row(
                            modifier = Modifier.height(52.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            humBars.forEach { level ->
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height((10 + level * 38).dp)
                                        .clip(CircleShape)
                                        .background(visuals.accent),
                                )
                            }
                        }
                        Text(
                            text = if (partialHeard.isNotBlank()) "“$partialHeard”" else "Nyanyikan atau senandungkan penggalan lirik...",
                            color = visuals.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { stopInAppSingRecognizer() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Batal", color = visuals.text)
                            }
                            if (partialHeard.trim().length >= 3) {
                                Button(
                                    onClick = {
                                        val p = partialHeard.trim()
                                        stopInAppSingRecognizer()
                                        onIdentifyLyricsHypotheses(listOf(p))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Cari Sekarang", color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    phase is RecognizePhase.Idle -> {
                        if (mode == 0) {
                            Text(
                                "Ketuk mulai lalu dekatkan mikrofon ke musik yang sedang diputar.",
                                color = visuals.textDim,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                            Button(
                                onClick = onStartAgain,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Mic, null, tint = visuals.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mulai Mendengarkan", color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Text(
                                "Nyanyikan langsung di sini tanpa berpindah ke aplikasi lain — D'Music mencocokkan lirik secara real-time.",
                                color = visuals.textDim,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                            Button(
                                onClick = ::startInAppSingRecognizer,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Mic, null, tint = visuals.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mulai Nyanyi / Senandung", color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedTextField(
                                value = lyricDraft,
                                onValueChange = { lyricDraft = it },
                                placeholder = { Text("Atau ketik potongan lirik lagu...", color = visuals.textFaint, fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                trailingIcon = {
                                    if (lyricDraft.trim().length >= 3) {
                                        IconButton(onClick = { onIdentifyLyricsHypotheses(listOf(lyricDraft.trim())) }) {
                                            Icon(Icons.Rounded.Search, "Cari lirik", tint = visuals.accent)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            voiceStatus?.let { msg ->
                                Text(msg, color = visuals.danger, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                    phase is RecognizePhase.Listening -> {
                        Row(
                            modifier = Modifier.height(48.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            phase.bars.forEach { level ->
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height((10 + level * 36).dp)
                                        .clip(CircleShape)
                                        .background(if (phase.hearing) visuals.accent else visuals.textFaint.copy(alpha = 0.4f)),
                                )
                            }
                        }
                        Text(
                            text = if (phase.hearing) "Mendengarkan musik... (${phase.elapsedSec}d)" else "Menunggu suara musik...",
                            color = visuals.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        OutlinedButton(onClick = { onCancel(); onDismiss() }, shape = RoundedCornerShape(10.dp)) {
                            Text("Batalkan", color = visuals.text)
                        }
                    }
                    phase is RecognizePhase.Identifying -> {
                        CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                        Text("Mencocokkan lagu di YouTube Music...", color = visuals.text, fontSize = 14.sp)
                    }
                    phase is RecognizePhase.Found -> {
                        AsyncImage(
                            model = phase.track.bestThumbUrl(300),
                            contentDescription = phase.track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(110.dp).clip(RoundedCornerShape(14.dp)).background(visuals.surfaceElevated),
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(phase.track.title, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(phase.track.artistLine, color = visuals.textDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onPlayTrack(phase.track)
                                    onDismiss()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = visuals.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.playAll, color = visuals.onAccent, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onSearchQuery("${phase.heard.title} ${phase.heard.artist}")
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = visuals.text, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.search, color = visuals.text)
                            }
                        }
                    }
                    phase is RecognizePhase.Unsure -> {
                        Icon(Icons.Rounded.GraphicEq, null, tint = visuals.accent, modifier = Modifier.size(34.dp))
                        Text(phase.heard.title, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(phase.heard.artist, color = visuals.textDim, fontSize = 13.sp)
                        Button(
                            onClick = {
                                onSearchQuery("${phase.heard.title} ${phase.heard.artist}")
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Cari di YouTube Music", color = visuals.onAccent)
                        }
                    }
                    phase is RecognizePhase.NoMatch -> {
                        Text("Lagu belum ditemukan. Coba nyanyikan lebih jelas atau gunakan mode Dengar Musik.", color = visuals.textDim, fontSize = 13.sp)
                        Button(
                            onClick = { if (mode == 0) onStartAgain() else startInAppSingRecognizer() },
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(strings.retry, color = visuals.onAccent)
                        }
                    }
                    phase is RecognizePhase.Failed -> {
                        Text(phase.message, color = visuals.danger, fontSize = 13.sp)
                        Button(
                            onClick = { if (mode == 0) onStartAgain() else startInAppSingRecognizer() },
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(strings.retry, color = visuals.onAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpotifyTransferDialog(
    uiState: SpotifyTransferUiState,
    signedIn: Boolean,
    onStartTransfer: (String) -> Unit,
    onPlayMatched: (List<Track>) -> Unit,
    onSaveToPlaylist: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var link by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Transfer dari Spotify", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                Text(
                    "Tempel tautan playlist, album, atau lagu publik dari open.spotify.com untuk dicocokkan ke YouTube Music.",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                )

                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    placeholder = { Text("https://open.spotify.com/playlist/...", color = visuals.textFaint, fontSize = 12.sp) },
                    singleLine = true,
                    enabled = !uiState.running,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (uiState.running) {
                    val progress = if (uiState.totalCount > 0) uiState.doneCount.toFloat() / uiState.totalCount else 0f
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = visuals.accent,
                        trackColor = visuals.surfaceElevated,
                    )
                    Text(uiState.statusText, color = visuals.textDim, fontSize = 12.sp)
                } else {
                    Button(
                        onClick = { onStartTransfer(link) },
                        enabled = link.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Cocokkan Lagu", color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }

                uiState.error?.let { err ->
                    Text(err, color = if (visuals.isLight) Color(0xFFB3261E) else Color(0xFFFFB4AB), fontSize = 12.sp)
                }

                uiState.result?.let { res ->
                    Text(
                        "${res.playlistName} · ${res.matchedTracks.size}/${res.sourceTracks.size} lagu cocok",
                        color = visuals.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(res.matchedTracks, key = { it.id }) { track ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AsyncImage(
                                    model = track.bestThumbUrl(96),
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, color = visuals.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artistLine, color = visuals.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (res.matchedTracks.isNotEmpty()) {
                                    onPlayMatched(res.matchedTracks)
                                    onDismiss()
                                }
                            },
                            enabled = res.matchedTracks.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Putar", color = Color.White, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onSaveToPlaylist,
                            enabled = signedIn && res.matchedTracks.isNotEmpty() && !uiState.savingPlaylist,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (uiState.savingPlaylist) {
                                CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = visuals.text, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(if (signedIn) "Simpan Playlist" else "Login dulu", color = visuals.text, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateOrEditPlaylistDialog(
    initialTitle: String = "",
    initialDescription: String = "",
    isEdit: Boolean = false,
    onConfirm: (title: String, description: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var title by remember { mutableStateOf(initialTitle) }
    var desc by remember { mutableStateOf(initialDescription) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isEdit) "Ubah Playlist" else "Buat Playlist Baru",
                        color = visuals.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nama playlist") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isEdit) {
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Deskripsi (opsional)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) {
                        Text("Batal", color = visuals.text)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                onConfirm(title.trim(), desc.trim())
                                onDismiss()
                            }
                        },
                        enabled = title.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("Simpan", color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun ProxySettingsDialog(
    mode: ProxyMode,
    customUrl: String,
    onSave: (ProxyMode, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var selectedMode by remember { mutableStateOf(mode) }
    var urlInput by remember { mutableStateOf(customUrl) }
    val validCustom = selectedMode != ProxyMode.Custom || ProxyUrlParser.parse(urlInput) != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pengaturan Proxy", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                ProxyMode.entries.forEach { m ->
                    val active = selectedMode == m
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) visuals.accent.copy(alpha = 0.14f) else visuals.surfaceElevated.copy(alpha = 0.5f))
                            .clickable { selectedMode = m }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(m.label, color = if (active) visuals.accent else visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (active) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    }
                }

                if (selectedMode == ProxyMode.Custom) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("URL Proxy (http:// atau socks5://)") },
                        placeholder = { Text("socks5://127.0.0.1:1080", fontSize = 12.sp) },
                        singleLine = true,
                        isError = urlInput.isNotBlank() && !validCustom,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (urlInput.isNotBlank() && !validCustom) {
                        Text("Format tidak valid. Contoh: http://host:8080 atau socks5://host:1080", color = if (visuals.isLight) Color(0xFFB3261E) else Color(0xFFFFB4AB), fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = {
                        onSave(selectedMode, urlInput)
                        onDismiss()
                    },
                    enabled = validCustom,
                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Terapkan Proxy", color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun ChannelSwitcherDialog(
    channels: List<AccountChannel>,
    onSelect: (AccountChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pilih Channel Akun", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                if (channels.isEmpty()) {
                    Text("Tidak ada channel tambahan pada akun Google ini.", color = visuals.textDim, fontSize = 13.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        channels.forEach { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (ch.isSelected) visuals.accent.copy(alpha = 0.14f) else visuals.surfaceElevated.copy(alpha = 0.5f))
                                    .clickable {
                                        onSelect(ch)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.AccountCircle, null, tint = if (ch.isSelected) visuals.accent else visuals.textDim, modifier = Modifier.size(22.dp))
                                    Column {
                                        Text(ch.name, color = if (ch.isSelected) visuals.accent else visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        ch.handle?.let { Text(it, color = visuals.textDim, fontSize = 11.sp) }
                                    }
                                }
                                if (ch.isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LocalMusicFolderDialog(
    folders: List<LocalAudioFolder>,
    selectedFolders: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var picked by remember(selectedFolders) { mutableStateOf(selectedFolders) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(20.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Folder Musik Eksternal", color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Pilih folder yang ingin dipindai agar voice note WhatsApp tidak ikut terbaca",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim)
                    }
                }

                val autoMode = picked.isEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (autoMode) visuals.accent.copy(alpha = 0.16f) else visuals.surfaceElevated.copy(alpha = 0.55f))
                        .border(
                            0.8.dp,
                            if (autoMode) visuals.accent.copy(alpha = 0.50f) else visuals.text.copy(alpha = 0.08f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { picked = emptySet() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Filter Otomatis (Direkomendasikan)",
                            color = if (autoMode) visuals.accent else visuals.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Otomatis abaikan WhatsApp Voice Notes, Rekaman, & Nada Dering",
                            color = visuals.textDim,
                            fontSize = 11.sp,
                        )
                    }
                    if (autoMode) {
                        Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    }
                }

                if (folders.isEmpty()) {
                    Text(
                        "Belum ada folder audio terdeteksi di penyimpanan perangkat.",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    Text(
                        text = if (picked.isEmpty()) "Atau centang folder tertentu:" else "${picked.size} folder dipilih:",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false).heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(folders, key = { it.path }) { folder ->
                            val isSelected = folder.path in picked
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) visuals.accent.copy(alpha = 0.15f)
                                        else visuals.text.copy(alpha = 0.04f)
                                    )
                                    .clickable {
                                        picked = if (isSelected) picked - folder.path else picked + folder.path
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Folder,
                                    null,
                                    tint = if (isSelected) visuals.accent else if (folder.isVoiceOrSystem) visuals.textFaint else visuals.textDim,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.displayName,
                                        color = if (isSelected) visuals.accent else visuals.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(folder.path)
                                            append(" · ${folder.trackCount} berkas")
                                            if (folder.isVoiceOrSystem) append(" · Voice/Sistem")
                                        },
                                        color = visuals.textDim,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Batal", color = visuals.text)
                    }
                    Button(
                        onClick = {
                            onSave(picked)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Terapkan", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

package com.dmusic.app.core.recognize

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class HeardSong(
    val title: String,
    val artist: String,
)

sealed interface RecognizePhase {
    data object Idle : RecognizePhase
    data class Listening(val elapsedSec: Int, val hearing: Boolean, val bars: List<Float>, val modeLabel: String = "Dengar Musik") : RecognizePhase
    data object Identifying : RecognizePhase
    data class Found(val track: Track, val heard: HeardSong) : RecognizePhase
    data class Unsure(val heard: HeardSong) : RecognizePhase
    data object NoMatch : RecognizePhase
    data class Failed(val message: String) : RecognizePhase
}

/**
 * Pure Kotlin Shazam acoustic recognizer (16 kHz mono PCM -> 4-band spectral peaks -> Shazam discovery API):
 * - Prefers UNPROCESSED / VOICE_RECOGNITION audio source so Samsung/OEM voice noise cancellation never erases music
 * - Supports both native 16 kHz and 48 kHz (3:1 downsampled) hardware audio capture
 * - Runs fingerprinting & Shazam HTTP checks asynchronously so AudioRecord NEVER overflows or drops samples
 * - Auto-normalizes quiet room-volume audio before peak extraction so peaks are reliably detected
 * - Resolves matches directly on YouTube Music and surfaces clear error diagnostics instead of failing silently.
 */
class SongRecognizer(
    private val http: OkHttpClient,
    private val repository: MusicRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val shazamHttp = http.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val _phase = MutableStateFlow<RecognizePhase>(RecognizePhase.Idle)
    val phase: StateFlow<RecognizePhase> = _phase.asStateFlow()

    private val sessionGen = java.util.concurrent.atomic.AtomicLong(0L)

    fun reset() {
        sessionGen.incrementAndGet()
        _phase.value = RecognizePhase.Idle
    }

    fun cancel() {
        sessionGen.incrementAndGet()
        _phase.value = RecognizePhase.Idle
    }

    private data class OpenedRecorder(
        val recorder: AudioRecord,
        val hardwareRate: Int,
        val downsampleRatio: Int,
    )

    @SuppressLint("MissingPermission")
    private fun openBestRecorder(excludeSources: Set<Int> = emptySet()): OpenedRecorder? {
        val sources = buildList {
            // Prefer UNPROCESSED (flat frequency response, no Samsung voice bandpass filter!) then MIC, then VOICE_RECOGNITION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(MediaRecorder.AudioSource.UNPROCESSED)
            }
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        }.filterNot { it in excludeSources }
        val configs = listOf(
            SAMPLE_RATE to 1,
            48_000 to 3,
        )
        for ((rate, ratio) in configs) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            // 2 full seconds of 16-bit PCM hardware buffer so reads never overrun!
            val bufBytes = max(minBuf * 4, rate * 2 * 2)
            for (src in sources) {
                val rec = runCatching {
                    AudioRecord(
                        src,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufBytes,
                    )
                }.getOrNull()
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    runCatching { Log.d(TAG, "Opened AudioRecord src=$src rate=${rate}Hz ratio=$ratio buf=${bufBytes}B") }
                    return OpenedRecorder(rec, rate, ratio)
                }
                rec?.release()
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    suspend fun startListening(): RecognizePhase = withContext(Dispatchers.IO) {
        val myGen = sessionGen.incrementAndGet()
        val opened = openBestRecorder()
        if (opened == null) {
            val fail = RecognizePhase.Failed("Gagal membuka mikrofon. Pastikan izin mikrofon diberikan dan tidak sedang dipakai aplikasi lain.")
            if (sessionGen.get() == myGen) _phase.value = fail
            return@withContext fail
        }

        val recorder = opened.recorder
        val ratio = opened.downsampleRatio
        val captured = ShortArray(SAMPLE_RATE * 14)
        var capturedLen = 0
        val readBuf = ShortArray(1024 * ratio + ratio)
        var remCount = 0
        val remBuf = ShortArray(ratio)
        val askAtSamples = listOf(
            (SAMPLE_RATE * 3.5).toInt(),
            (SAMPLE_RATE * 6.5).toInt(),
            (SAMPLE_RATE * 9.5).toInt(),
            (SAMPLE_RATE * 12.5).toInt(),
        )
        var nextAskIdx = 0
        var heardAnySound = false
        val foundSignal = CompletableDeferred<HeardSong>()
        val lastNetError = AtomicReference<String?>(null)

        try {
            recorder.startRecording()
            if (sessionGen.get() == myGen) {
                _phase.value = RecognizePhase.Listening(0, false, List(12) { 0.08f })
            }

            val matchedHeard: HeardSong? = coroutineScope {
                val probeJobs = mutableListOf<kotlinx.coroutines.Job>()

                while (sessionGen.get() == myGen && currentCoroutineContext().isActive && !foundSignal.isCompleted && nextAskIdx < askAtSamples.size) {
                    val n = recorder.read(readBuf, remCount, 1024 * ratio)
                    if (n <= 0) {
                        if (n < 0) {
                            runCatching { Log.w(TAG, "AudioRecord.read error code=$n") }
                            break
                        }
                        continue
                    }
                    if (remCount > 0) {
                        System.arraycopy(remBuf, 0, readBuf, 0, remCount)
                    }
                    val totalAvail = remCount + n
                    val outCount = if (ratio == 1) totalAvail else totalAvail / ratio
                    remCount = if (ratio == 1) 0 else totalAvail % ratio
                    if (remCount > 0) {
                        System.arraycopy(readBuf, outCount * ratio, remBuf, 0, remCount)
                    }

                    var peakAbs = 0
                    val copyLen = min(outCount, captured.size - capturedLen)
                    if (ratio == 1) {
                        for (i in 0 until copyLen) {
                            val s = readBuf[i]
                            captured[capturedLen + i] = s
                            val a = abs(s.toInt())
                            if (a > peakAbs) peakAbs = a
                        }
                    } else {
                        for (i in 0 until copyLen) {
                            val c = i * ratio
                            val s0 = readBuf[(c - 3).coerceAtLeast(0)].toDouble()
                            val s1 = readBuf[(c - 2).coerceAtLeast(0)].toDouble()
                            val s2 = readBuf[(c - 1).coerceAtLeast(0)].toDouble()
                            val s3 = readBuf[c.coerceIn(0, totalAvail - 1)].toDouble()
                            val s4 = readBuf[(c + 1).coerceAtMost(totalAvail - 1)].toDouble()
                            val s5 = readBuf[(c + 2).coerceAtMost(totalAvail - 1)].toDouble()
                            val s6 = readBuf[(c + 3).coerceAtMost(totalAvail - 1)].toDouble()
                            val filtered = (s0 * -0.025 + s1 * 0.045 + s2 * 0.230 + s3 * 0.500 + s4 * 0.230 + s5 * 0.045 + s6 * -0.025)
                                .roundToInt().coerceIn(-32768, 32767).toShort()
                            captured[capturedLen + i] = filtered
                            val a = abs(filtered.toInt())
                            if (a > peakAbs) peakAbs = a
                        }
                    }
                    capturedLen += copyLen

                    val barSrcLen = copyLen.coerceAtLeast(1)
                    val barBase = (capturedLen - copyLen).coerceAtLeast(0)
                    val bars = List(12) { b ->
                        val segStart = barBase + (b * barSrcLen) / 12
                        val segEnd = (barBase + ((b + 1) * barSrcLen) / 12).coerceAtLeast(segStart + 1).coerceAtMost(capturedLen)
                        var sumSq = 0.0
                        for (i in segStart until segEnd) {
                            val s = captured[i].toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / (segEnd - segStart).coerceAtLeast(1)) / 32768.0
                        (rms * 8.5).toFloat().coerceIn(0.08f, 1f)
                    }
                    if (peakAbs > 120) heardAnySound = true
                    val elapsedSec = capturedLen / SAMPLE_RATE
                    if (!foundSignal.isCompleted && sessionGen.get() == myGen) {
                        _phase.value = RecognizePhase.Listening(elapsedSec, heardAnySound, bars)
                    }

                    if (capturedLen >= askAtSamples[nextAskIdx]) {
                        val attempt = nextAskIdx + 1
                        nextAskIdx++
                        if (heardAnySound && capturedLen >= SAMPLE_RATE * 2) {
                            val slice = captured.copyOf(capturedLen)
                            val job = launch(Dispatchers.Default) {
                                try {
                                    val heard = identifyPcm16(slice, attempt)
                                    if (heard != null) {
                                        foundSignal.complete(heard)
                                        // Immediately abort slower sibling probes so user gets instant results!
                                        probeJobs.forEach { sibling -> if (sibling !== currentCoroutineContext()[kotlinx.coroutines.Job]) sibling.cancel() }
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: ShazamError) {
                                    lastNetError.set(e.userMessage)
                                    runCatching { Log.w(TAG, "Shazam attempt $attempt error: ${e.userMessage}") }
                                } catch (e: Throwable) {
                                    lastNetError.set("Gangguan koneksi ke server pengenal lagu")
                                    runCatching { Log.w(TAG, "Shazam attempt $attempt exception: ${e.message}") }
                                }
                            }
                            probeJobs.add(job)
                        }
                    }
                }

                runCatching { recorder.stop() }
                if (sessionGen.get() == myGen && !foundSignal.isCompleted && probeJobs.isNotEmpty()) {
                    _phase.value = RecognizePhase.Identifying
                    for (j in probeJobs) {
                        if (foundSignal.isCompleted || sessionGen.get() != myGen) break
                        j.join()
                    }
                }
                probeJobs.forEach { it.cancel() }
                if (foundSignal.isCompleted) foundSignal.await() else null
            }

            if (sessionGen.get() != myGen) {
                return@withContext RecognizePhase.Idle
            }

            if (matchedHeard != null) {
                _phase.value = RecognizePhase.Identifying
                val resolved = resolveOnYouTubeMusic(matchedHeard)
                val finalPhase = if (resolved != null) {
                    RecognizePhase.Found(resolved, matchedHeard)
                } else {
                    RecognizePhase.Unsure(matchedHeard)
                }
                _phase.value = finalPhase
                return@withContext finalPhase
            }

            val err = lastNetError.get()
            val finalPhase = when {
                !heardAnySound -> RecognizePhase.Failed("Tidak ada suara yang terdengar. Pastikan musik cukup terdengar dan dekatkan ke mikrofon.")
                err != null -> RecognizePhase.Failed(err)
                else -> RecognizePhase.NoMatch
            }
            _phase.value = finalPhase
            finalPhase
        } catch (ce: CancellationException) {
            _phase.value = RecognizePhase.Idle
            throw ce
        } catch (e: Throwable) {
            val fail = RecognizePhase.Failed("Gagal mengenali lagu: ${e.message ?: "kesalahan audio"}")
            _phase.value = fail
            fail
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }

    /**
     * Public testable entry point: normalizes 16 kHz mono PCM, extracts Shazam peaks, and queries Shazam API.
     */
    suspend fun identifyPcm16(rawSamples: ShortArray, attemptIndex: Int = 1): HeardSong? {
        val normalized = normalizeAudio(rawSamples)
        val sig = ShazamSignature.fromSamples(normalized)
        runCatching { Log.d(TAG, "Attempt #$attemptIndex: samples=${rawSamples.size} dur=${sig.durationMs}ms peaks=${sig.peakCount}") }
        if (sig.peakCount == 0) return null
        return identifyWithShazam(sig)
    }

    private class ShazamError(val userMessage: String) : Exception(userMessage)

    private suspend fun identifyWithShazam(sig: ShazamSignature): HeardSong? {
        val nowMs = System.currentTimeMillis()
        val body = buildJsonObject {
            put("geolocation", buildJsonObject {
                put("altitude", 300)
                put("latitude", 45)
                put("longitude", 2)
            })
            put("signature", buildJsonObject {
                put("samplems", sig.durationMs)
                put("timestamp", nowMs)
                put("uri", sig.toUri())
            })
            put("timestamp", nowMs)
            put("timezone", "Europe/Paris")
        }
        val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", SHAZAM_UA)
            .header("Content-Language", "en_US")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        shazamHttp.executeCancellable(req).use { resp ->
            val rawText = resp.body?.string().orEmpty()
            runCatching { Log.d(TAG, "Shazam HTTP ${resp.code} bodyLen=${rawText.length}") }
            if (resp.code == 429) {
                throw ShazamError("Server pengenal lagu sedang sibuk (limit). Coba lagi dalam 1 menit.")
            }
            if (!resp.isSuccessful) {
                throw ShazamError("Server pengenal lagu merespons HTTP ${resp.code}.")
            }
            val root = json.parseToJsonElement(rawText).jsonObject
            // Reject false-positive responses where Shazam returned empty matches!
            val matches = root["matches"]?.let { runCatching { it as kotlinx.serialization.json.JsonArray }.getOrNull() }
            if (matches != null && matches.isEmpty()) return null
            val trackObj = root["track"]?.jsonObject ?: return null
            val title = trackObj["title"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
            val artist = trackObj["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            return HeardSong(title = title, artist = artist)
        }
    }

    /**
     * Resolves a Shazam match on YouTube Music AND verifies token overlap so a completely
     * unrelated song (false match) is never shown as Found!
     */
    private suspend fun resolveOnYouTubeMusic(heard: HeardSong): Track? {
        val query = "${heard.title} ${heard.artist}".trim()
        val page = runCatching { repository.searchSongs(query) }.getOrNull() ?: return null
        val candidates = page.tracks.filter { !it.video }.ifEmpty { page.tracks }
        val expectedTokens = MusicRepository.normalizeSearchText("${heard.title} ${heard.artist}")
            .split(' ').filter { it.length >= 2 }.toSet()
        if (expectedTokens.isEmpty()) return candidates.firstOrNull()

        val best = candidates.firstOrNull { tr ->
            val trTokens = MusicRepository.normalizeSearchText("${tr.title} ${tr.artistLine}")
                .split(' ').filter { it.length >= 2 }.toSet()
            val overlap = expectedTokens.count { it in trTokens }
            overlap >= 1 && (overlap * 2 >= min(expectedTokens.size, 4) ||
                MusicRepository.normalizeSearchText(tr.title).contains(MusicRepository.normalizeSearchText(heard.title)))
        }
        return best
    }

    /**
     * Identifies a song from one or more sung/spoken lyric hypotheses (100% in-app!)
     * by checking every hypothesis across LRCLib's full-lyrics database and YouTube Music.
     */
    suspend fun identifyFromLyricsHypotheses(hypotheses: List<String>): RecognizePhase = withContext(Dispatchers.IO) {
        val cleaned = hypotheses.map { it.trim() }.filter { it.length >= 3 }.distinct()
        if (cleaned.isEmpty()) {
            val fail = RecognizePhase.Failed("Nyanyikan atau ucapkan minimal beberapa kata lirik lagu.")
            _phase.value = fail
            return@withContext fail
        }
        _phase.value = RecognizePhase.Identifying
        return@withContext try {
            // 1. Query LRCLib full lyrics corpus across all hypotheses for high-confidence lyric matches
            for (phrase in cleaned.take(3)) {
                val lrcHits = runCatching { repository.searchLyricsCandidates(phrase, limit = 3) }.getOrDefault(emptyList())
                for ((title, artist) in lrcHits) {
                    val heard = HeardSong(title = title, artist = artist)
                    val resolved = resolveOnYouTubeMusic(heard)
                    if (resolved != null) {
                        val found = RecognizePhase.Found(resolved, heard)
                        _phase.value = found
                        return@withContext found
                    }
                }
            }
            // 2. Fallback to YouTube Music semantic lyric search on the primary hypothesis
            for (phrase in cleaned.take(2)) {
                val ytmPage = runCatching { repository.searchSongs(phrase) }.getOrNull()
                val top = ytmPage?.tracks?.firstOrNull { !it.video } ?: ytmPage?.tracks?.firstOrNull()
                if (top != null) {
                    val found = RecognizePhase.Found(top, HeardSong(top.title, top.artistLine))
                    _phase.value = found
                    return@withContext found
                }
            }
            _phase.value = RecognizePhase.NoMatch
            RecognizePhase.NoMatch
        } catch (ce: CancellationException) {
            _phase.value = RecognizePhase.Idle
            throw ce
        } catch (e: Throwable) {
            val fail = RecognizePhase.Failed("Gagal mencocokkan lirik: ${e.message ?: "gangguan jaringan"}")
            _phase.value = fail
            fail
        }
    }

    suspend fun identifyFromLyricsPhrase(phrase: String): RecognizePhase =
        identifyFromLyricsHypotheses(listOf(phrase))

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val TAG = "DMusicRecognize"
        private const val SHAZAM_UA = "Dalvik/2.1.0 (Linux; U; Android 6.0.1; SM-G920F Build/MMB29K)"

        /**
         * Removes DC offset and gently normalizes quiet room-volume recordings up to target peak (~80% FS)
         * capped at 12x gain so pure silence is not turned into white noise.
         */
        internal fun normalizeAudio(samples: ShortArray): ShortArray {
            if (samples.isEmpty()) return samples
            var sum = 0L
            for (s in samples) sum += s.toLong()
            val mean = (sum / samples.size).toInt()
            var peak = 0
            for (s in samples) {
                val a = abs(s.toInt() - mean)
                if (a > peak) peak = a
            }
            if (peak < 80) return samples
            val targetPeak = 26_000.0
            val gain = (targetPeak / peak.toDouble()).coerceIn(1.0, 12.0)
            if (gain <= 1.05 && abs(mean) < 64) return samples
            return ShortArray(samples.size) { i ->
                ((samples[i].toInt() - mean) * gain).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
    }
}

/**
 * Pure Kotlin Shazam acoustic fingerprint generator (16 kHz mono PCM -> 4-band spectral peak signature).
 */
class ShazamSignature(
    val sampleCount: Int,
    val bands: Array<List<Peak>>,
) {
    data class Peak(val fftPass: Int, val magnitude: Int, val bin: Int)

    val durationMs: Int
        get() = ((sampleCount.toLong() * 1000L) / SAMPLE_RATE).toInt()

    val peakCount: Int
        get() = bands.sumOf { it.size }

    fun toBinary(): ByteArray {
        val bandChunks = ArrayList<Pair<Int, ByteArray>>()
        for (band in bands.indices) {
            val peaks = bands[band]
            if (peaks.isEmpty()) continue
            val buf = ByteBuffer.allocate(peaks.size * 10 + 16).order(ByteOrder.LITTLE_ENDIAN)
            var pass = 0
            for (p in peaks) {
                val delta = p.fftPass - pass
                if (delta >= 255) {
                    buf.put(0xFF.toByte())
                    buf.putInt(p.fftPass)
                    pass = p.fftPass
                }
                buf.put((p.fftPass - pass).toByte())
                buf.putShort(p.magnitude.toShort())
                buf.putShort(p.bin.toShort())
                pass = p.fftPass
            }
            val arr = ByteArray(buf.position())
            buf.flip()
            buf.get(arr)
            bandChunks.add(band to arr)
        }

        val payloadBytes = bandChunks.sumOf { (_, pb) -> 8 + pb.size + ((4 - pb.size % 4) % 4) }
        val totalLen = 56 + payloadBytes
        val out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0xCAFE2580.toInt()) // magic1
        out.putInt(0) // crc32 placeholder
        out.putInt(totalLen - 48) // size minus 48-byte header
        out.putInt(0x94119C00.toInt()) // magic2
        repeat(3) { out.putInt(0) }
        out.putInt(3 shl 27) // 16 kHz
        repeat(2) { out.putInt(0) }
        out.putInt(sampleCount + (SAMPLE_RATE * 0.24f).toInt())
        out.putInt((15 shl 19) + 0x40000)
        out.putInt(0x40000000)
        out.putInt(totalLen - 48)

        for ((band, pb) in bandChunks) {
            out.putInt(0x60030040 + band)
            out.putInt(pb.size)
            out.put(pb)
            val pad = (4 - pb.size % 4) % 4
            repeat(pad) { out.put(0) }
        }

        val bytes = out.array()
        val crc = CRC32().apply { update(bytes, 8, bytes.size - 8) }.value.toInt()
        ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc)
        return bytes
    }

    fun toUri(): String =
        "data:audio/vnd.shazam.sig;base64,${Base64.getEncoder().encodeToString(toBinary())}"

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FFT_SIZE = 2048
        private const val BINS = 1025

        private val HANNING: FloatArray by lazy {
            FloatArray(FFT_SIZE) { i ->
                (0.5 - 0.5 * cos(2.0 * PI * (i + 1) / 2049.0)).toFloat()
            }
        }

        fun fromSamples(samples: ShortArray): ShazamSignature {
            val ring = ShortArray(FFT_SIZE)
            var ringAt = 0
            val fftRe = DoubleArray(FFT_SIZE)
            val fftIm = DoubleArray(FFT_SIZE)
            val ffts = Array(256) { FloatArray(BINS) }
            var fftsAt = 0
            val spread = Array(256) { FloatArray(BINS) }
            var spreadAt = 0
            var spreadDone = 0
            val bands = Array(4) { mutableListOf<Peak>() }

            val chunks = samples.size / 128
            for (c in 0 until chunks) {
                val base = c * 128
                for (k in 0 until 128) {
                    ring[(ringAt + k) and 2047] = samples[base + k]
                }
                ringAt = (ringAt + 128) and 2047

                for (i in 0 until FFT_SIZE) {
                    fftRe[i] = ring[(i + ringAt) and 2047].toDouble() * HANNING[i]
                    fftIm[i] = 0.0
                }
                fftRadix2(fftRe, fftIm)

                val outSpec = ffts[fftsAt and 255]
                val scale = (1 shl 17).toDouble()
                for (b in 0 until BINS) {
                    val p = (fftRe[b] * fftRe[b] + fftIm[b] * fftIm[b]) / scale
                    outSpec[b] = max(p.toFloat(), 1e-10f)
                }
                fftsAt = (fftsAt + 1) and 255

                // Peak spreading (frequency then time)
                val s = ffts[(fftsAt - 1) and 255].copyOf()
                for (i in 0..1022) {
                    s[i] = max(s[i], max(s[i + 1], s[i + 2]))
                }
                spread[spreadAt and 255] = s
                for (former in intArrayOf(1, 3, 6)) {
                    val f = spread[(spreadAt - former) and 255]
                    for (i in 0 until BINS) {
                        if (s[i] > f[i]) f[i] = s[i]
                    }
                }
                spreadAt = (spreadAt + 1) and 255
                spreadDone++

                if (spreadDone >= 46) {
                    val fft46 = ffts[(fftsAt - 46) and 255]
                    val spread49 = spread[(spreadAt - 49) and 255]
                    for (bin in 10..1014) {
                        val v = fft46[bin]
                        if (v < (1f / 64f) || v < spread49[bin - 1]) continue

                        var around = 0f
                        for (o in intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)) {
                            val cand = spread49[bin + o]
                            if (cand > around) around = cand
                        }
                        if (v <= around) continue

                        for (o in intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)) {
                            val cand = spread[(spreadAt + o) and 255][bin - 1]
                            if (cand > around) around = cand
                        }
                        if (v <= around) continue

                        // CRITICAL SHAZAM FORMULA (matches songrec / ShazamIO / ytm-rs):
                        // ln(max(v, 1/64)), NOT max(ln(v), 1/64)! Values in (1/64 .. 1.0) have negative ln(v)
                        // which is essential for parabolic frequency interpolation & accurate fingerprint bins!
                        val m = ln(max(v.toDouble(), 1.0 / 64.0)) * 1477.3 + 6144.0
                        val before = ln(max(fft46[bin - 1].toDouble(), 1.0 / 64.0)) * 1477.3 + 6144.0
                        val after = ln(max(fft46[bin + 1].toDouble(), 1.0 / 64.0)) * 1477.3 + 6144.0
                        val var1 = m * 2.0 - before - after
                        if (var1 <= 0.0 || !var1.isFinite()) continue
                        val var2 = (after - before) * 32.0 / var1
                        val corrected = (bin * 64 + var2.toInt()).coerceIn(0, 65535)
                        val hz = (corrected * (16000.0 / 2.0 / 1024.0 / 64.0)).toInt()
                        val band = when (hz) {
                            in 250..519 -> 0
                            in 520..1449 -> 1
                            in 1450..3499 -> 2
                            in 3500..5500 -> 3
                            else -> continue
                        }
                        bands[band].add(Peak(fftPass = spreadDone - 46, magnitude = m.toInt().coerceIn(0, 65535), bin = corrected))
                    }
                }
            }
            return ShazamSignature(samples.size, Array(4) { bands[it] })
        }

        private fun fftRadix2(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }
            var len = 2
            while (len <= n) {
                val ang = -2.0 * PI / len
                val wLenRe = cos(ang)
                val wLenIm = sin(ang)
                var i = 0
                while (i < n) {
                    var wRe = 1.0
                    var wIm = 0.0
                    val half = len shr 1
                    for (k in 0 until half) {
                        val uRe = re[i + k]
                        val uIm = im[i + k]
                        val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                        val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                        re[i + k] = uRe + vRe
                        im[i + k] = uIm + vIm
                        re[i + k + half] = uRe - vRe
                        im[i + k + half] = uIm - vIm
                        val nextWRe = wRe * wLenRe - wIm * wLenIm
                        wIm = wRe * wLenIm + wIm * wLenRe
                        wRe = nextWRe
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}

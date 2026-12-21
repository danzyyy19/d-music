package com.dmusic.app.core.recognize

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class HeardSong(
    val title: String,
    val artist: String,
)

sealed interface RecognizePhase {
    data object Idle : RecognizePhase
    data class Listening(val elapsedSec: Int, val hearing: Boolean, val bars: List<Float>) : RecognizePhase
    data object Identifying : RecognizePhase
    data class Found(val track: Track, val heard: HeardSong) : RecognizePhase
    data class Unsure(val heard: HeardSong) : RecognizePhase
    data object NoMatch : RecognizePhase
    data class Failed(val message: String) : RecognizePhase
}

/**
 * Pure Kotlin port of ytm-rs's `src/recognize/signature.rs` & `shazam.rs` (based on SongRec):
 * - Captures 16 kHz mono PCM from device microphone (`AudioRecord`)
 * - Computes 2048-point radix-2 FFT with Hanning window, frequency & time peak spreading
 * - Encodes Shazam 4-band peak fingerprint binary with CRC32 & Base64 URI
 * - Queries Shazam match endpoint at 4s, 8s, and 12s, stopping on first match and resolving on YouTube Music.
 */
class SongRecognizer(
    private val http: OkHttpClient,
    private val repository: MusicRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val shazamHttp = http.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val _phase = MutableStateFlow<RecognizePhase>(RecognizePhase.Idle)
    val phase: StateFlow<RecognizePhase> = _phase.asStateFlow()

    @Volatile
    private var cancelled = false

    fun reset() {
        cancelled = true
        _phase.value = RecognizePhase.Idle
    }

    fun cancel() {
        cancelled = true
        _phase.value = RecognizePhase.Idle
    }

    @SuppressLint("MissingPermission")
    suspend fun startListening(): RecognizePhase = withContext(Dispatchers.IO) {
        cancelled = false
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            val fail = RecognizePhase.Failed("Mikrofon tidak tersedia di perangkat ini")
            _phase.value = fail
            return@withContext fail
        }

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf * 2, SAMPLE_RATE),
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder?.release()
            val fail = RecognizePhase.Failed("Gagal membuka mikrofon. Pastikan izin mikrofon diberikan.")
            _phase.value = fail
            return@withContext fail
        }

        val captured = ShortArray(SAMPLE_RATE * 13)
        var capturedLen = 0
        val readBuf = ShortArray(1024)
        val askAtSamples = listOf(SAMPLE_RATE * 4, SAMPLE_RATE * 8, SAMPLE_RATE * 12)
        var nextAskIdx = 0
        var heardAnySound = false

        try {
            recorder.startRecording()
            _phase.value = RecognizePhase.Listening(0, false, List(12) { 0.08f })

            while (!cancelled && currentCoroutineContext().isActive && nextAskIdx < askAtSamples.size) {
                val n = recorder.read(readBuf, 0, readBuf.size)
                if (n <= 0) continue

                val copyLen = min(n, captured.size - capturedLen)
                if (copyLen > 0) {
                    System.arraycopy(readBuf, 0, captured, capturedLen, copyLen)
                    capturedLen += copyLen
                }

                // Compute 12 responsive visual meter bars
                var peakAbs = 0
                val bars = List(12) { b ->
                    val segStart = (b * n) / 12
                    val segEnd = (((b + 1) * n) / 12).coerceAtLeast(segStart + 1).coerceAtMost(n)
                    var sumSq = 0.0
                    for (i in segStart until segEnd) {
                        val s = readBuf[i].toInt()
                        val a = abs(s)
                        if (a > peakAbs) peakAbs = a
                        sumSq += s.toDouble() * s.toDouble()
                    }
                    val rms = sqrt(sumSq / (segEnd - segStart).coerceAtLeast(1)) / 32768.0
                    (rms * 5.5).toFloat().coerceIn(0.08f, 1f)
                }
                if (peakAbs > 320) heardAnySound = true
                val elapsedSec = capturedLen / SAMPLE_RATE
                _phase.value = RecognizePhase.Listening(elapsedSec, heardAnySound, bars)

                if (capturedLen >= askAtSamples[nextAskIdx]) {
                    nextAskIdx++
                    if (heardAnySound && capturedLen >= SAMPLE_RATE * 2) {
                        val slice = captured.copyOf(capturedLen)
                        val sig = ShazamSignature.fromSamples(slice)
                        if (sig.peakCount > 0) {
                            val matchResult = runCatching { identifyWithShazam(sig) }
                            val heard = matchResult.getOrNull()
                            if (heard != null) {
                                _phase.value = RecognizePhase.Identifying
                                val resolved = resolveOnYouTubeMusic(heard)
                                val finalPhase = if (resolved != null) {
                                    RecognizePhase.Found(resolved, heard)
                                } else {
                                    RecognizePhase.Unsure(heard)
                                }
                                _phase.value = finalPhase
                                return@withContext finalPhase
                            }
                        }
                    }
                }
            }

            if (cancelled) {
                _phase.value = RecognizePhase.Idle
                return@withContext RecognizePhase.Idle
            }

            val finalPhase = if (!heardAnySound) {
                RecognizePhase.Failed("Tidak ada suara yang terdengar. Dekatkan mikrofon ke sumber musik.")
            } else {
                RecognizePhase.NoMatch
            }
            _phase.value = finalPhase
            finalPhase
        } catch (e: Throwable) {
            val fail = RecognizePhase.Failed("Gagal mengenali lagu: ${e.message ?: "kesalahan audio"}")
            _phase.value = fail
            fail
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }

    private fun identifyWithShazam(sig: ShazamSignature): HeardSong? {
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
            put("timezone", "Asia/Jakarta")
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
        shazamHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val trackObj = root["track"]?.jsonObject ?: return null
            val title = trackObj["title"]?.jsonPrimitive?.contentOrNull?.trim() ?: return null
            val artist = trackObj["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            return HeardSong(title = title, artist = artist)
        }
    }

    private suspend fun resolveOnYouTubeMusic(heard: HeardSong): Track? {
        val query = "${heard.title} ${heard.artist}".trim()
        val page = runCatching { repository.searchSongs(query) }.getOrNull() ?: return null
        return page.tracks.firstOrNull { !it.video } ?: page.tracks.firstOrNull()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val SHAZAM_UA = "Dalvik/2.1.0 (Linux; U; Android 6.0.1; SM-G920F Build/MMB29K)"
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
        "data:audio/vnd.shazam.sig;base64,${Base64.encodeToString(toBinary(), Base64.NO_WRAP)}"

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

                        val m = max(ln(v.toDouble()), 1.0 / 64.0) * 1477.3 + 6144.0
                        val before = max(ln(fft46[bin - 1].toDouble()), 1.0 / 64.0) * 1477.3 + 6144.0
                        val after = max(ln(fft46[bin + 1].toDouble()), 1.0 / 64.0) * 1477.3 + 6144.0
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

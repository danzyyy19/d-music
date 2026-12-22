package com.dmusic.app.core.recognize

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class MelodyContour(
    val intervals: List<Int>,
    val parsonsCode: String,
    val noteNames: List<String>,
    val estimatedBpm: Int,
    val voicedRatio: Float,
)

data class HumMatchCandidate(
    val title: String,
    val artist: String,
    val score: Float,
    val sourceLabel: String,
    val track: Track? = null,
)

sealed interface HumRecognizePhase {
    data object Idle : HumRecognizePhase
    data class Listening(
        val elapsedSec: Int,
        val currentHz: Float,
        val currentNote: String,
        val pitchTrail: List<Float>, // normalized 0..1 scrolling pitch curve
        val voicedDetected: Boolean,
    ) : HumRecognizePhase
    data object Analyzing : HumRecognizePhase
    data class Result(
        val contour: MelodyContour,
        val matches: List<HumMatchCandidate>,
    ) : HumRecognizePhase
    data class Failed(val message: String) : HumRecognizePhase
}

/**
 * Pure-Kotlin Acoustic Hum-to-Search Engine using YIN Fundamental Frequency (F0) Pitch Contour Fingerprinting:
 * - Captures 16 kHz mono PCM directly from the device microphone (`UNPROCESSED` / `MIC`)
 * - Estimates continuous vocal F0 (`75–900 Hz`) via de Cheveigné & Kawahara YIN + CMND + Parabolic Interpolation
 * - Smooths pitch with a 5-frame median filter, quantizes musical notes, and produces a **transposition-invariant**
 *   semitone interval vector + Parsons code (`*UUDDR...`) + tempo estimate (BPM)
 * - Matches offline via Dynamic Time Warping (DTW) against user-saved SQLite melody fingerprints + curated motif bank,
 *   then hydrates online YouTube Music tracks when connected (Hybrid Offline/Online architecture).
 */
class HumPitchRecognizer(
    private val database: MusicDatabase,
    private val repository: MusicRepository,
) {
    private val _phase = MutableStateFlow<HumRecognizePhase>(HumRecognizePhase.Idle)
    val phase: StateFlow<HumRecognizePhase> = _phase.asStateFlow()

    private val sessionGen = java.util.concurrent.atomic.AtomicLong(0L)

    fun reset() {
        sessionGen.incrementAndGet()
        _phase.value = HumRecognizePhase.Idle
    }

    fun cancel() {
        sessionGen.incrementAndGet()
        _phase.value = HumRecognizePhase.Idle
    }

    fun saveLastContourForTrack(track: Track, contour: MelodyContour): Boolean {
        if (contour.intervals.size < 3) return false
        database.saveMelodyFingerprint(
            track = track,
            intervals = contour.intervals,
            parsonsCode = contour.parsonsCode,
            bpm = contour.estimatedBpm,
        )
        return true
    }

    @SuppressLint("MissingPermission")
    suspend fun startHummingCapture(durationSec: Int = 7): HumRecognizePhase = withContext(Dispatchers.IO) {
        val myGen = sessionGen.incrementAndGet()
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) add(MediaRecorder.AudioSource.UNPROCESSED)
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        }
        val configs = listOf(SAMPLE_RATE to 1, 48_000 to 3)
        var recorder: AudioRecord? = null
        var ratio = 1
        outer@ for ((rate, r) in configs) {
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) continue
            val bufBytes = max(minBuf * 4, rate * 2 * 2)
            for (src in sources) {
                val rec = runCatching {
                    AudioRecord(src, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufBytes)
                }.getOrNull()
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = rec
                    ratio = r
                    break@outer
                }
                rec?.release()
            }
        }
        if (recorder == null) {
            val fail = HumRecognizePhase.Failed("Gagal membuka mikrofon untuk menangkap senandung.")
            if (sessionGen.get() == myGen) _phase.value = fail
            return@withContext fail
        }

        val totalSamples = SAMPLE_RATE * durationSec.coerceIn(5, 10)
        val captured = ShortArray(totalSamples)
        var capturedLen = 0
        val readBuf = ShortArray(FRAME_SIZE * ratio)
        var remCount = 0
        val remBuf = ShortArray(ratio)
        val floatFrame = FloatArray(FRAME_SIZE)
        var lastEvaluatedAt = 0
        val trail = ArrayDeque<Float>(40)
        repeat(32) { trail.addLast(0.5f) }
        var voicedAny = false

        try {
            recorder.startRecording()
            if (sessionGen.get() == myGen) {
                _phase.value = HumRecognizePhase.Listening(0, 0f, "—", trail.toList(), false)
            }

            while (sessionGen.get() == myGen && currentCoroutineContext().isActive && capturedLen < totalSamples) {
                val maxRead = min(readBuf.size - remCount, (totalSamples - capturedLen) * ratio)
                if (maxRead <= 0) break
                val n = recorder.read(readBuf, remCount, maxRead)
                if (n <= 0) {
                    if (n < 0) break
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
                val copyLen = min(outCount, totalSamples - capturedLen)
                if (ratio == 1) {
                    System.arraycopy(readBuf, 0, captured, capturedLen, copyLen)
                } else {
                    for (i in 0 until copyLen) {
                        val c = i * ratio
                        val avg = (readBuf[c].toInt() + readBuf[c + 1].toInt() + readBuf[c + 2].toInt()) / 3
                        captured[capturedLen + i] = avg.coerceIn(-32768, 32767).toShort()
                    }
                }
                capturedLen += copyLen

                // Evaluate live YIN on sliding 1024-sample window regardless of Android HAL partial read size!
                if (capturedLen >= FRAME_SIZE && capturedLen - lastEvaluatedAt >= FRAME_SIZE / 2) {
                    lastEvaluatedAt = capturedLen
                    val base = capturedLen - FRAME_SIZE
                    for (i in 0 until FRAME_SIZE) floatFrame[i] = captured[base + i] / 32768f
                    val (hz, conf) = estimatePitchYin(floatFrame, SAMPLE_RATE)
                    val voiced = hz in MIN_HZ..MAX_HZ && conf >= 0.45f
                    if (voiced) voicedAny = true
                    val norm = if (voiced) {
                        val midi = hzToMidi(hz)
                        ((midi - 42f) / 36f).coerceIn(0.06f, 0.94f)
                    } else 0.5f
                    if (trail.size >= 36) trail.removeFirst()
                    trail.addLast(norm)
                    val note = if (voiced) midiToNoteName(hzToMidi(hz).roundToInt()) else "—"
                    if (sessionGen.get() == myGen) {
                        _phase.value = HumRecognizePhase.Listening(
                            elapsedSec = capturedLen / SAMPLE_RATE,
                            currentHz = if (voiced) hz else 0f,
                            currentNote = note,
                            pitchTrail = trail.toList(),
                            voicedDetected = voicedAny,
                        )
                    }
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (err: Throwable) {
            runCatching { Log.w(TAG, "Hum capture error: ${err.message}") }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }

        if (sessionGen.get() != myGen || !currentCoroutineContext().isActive) {
            return@withContext HumRecognizePhase.Idle
        }

        _phase.value = HumRecognizePhase.Analyzing
        val trimmed = captured.copyOf(capturedLen)
        val contour = extractContour(trimmed, SAMPLE_RATE)
        if (contour.intervals.size < 3) {
            val fail = HumRecognizePhase.Failed(
                "Kontur nada terlalu pendek (${contour.noteNames.size} nada). Coba senandungkan 5–8 detik melodi reff lebih jelas dekat mikrofon."
            )
            _phase.value = fail
            return@withContext fail
        }

        // 1. Offline DTW matching against user's saved melody bank + starter motif catalog
        val scored = mutableListOf<HumMatchCandidate>()
        val savedBank = database.listMelodyFingerprints()
        savedBank.forEach { saved ->
            val sim = dtwIntervalSimilarity(contour.intervals, saved.intervals)
            if (sim >= 0.52f) {
                val localTrack = Track(
                    id = saved.videoId,
                    title = saved.title,
                    artists = listOf(Link(saved.artists)),
                    thumbs = saved.thumbUrl?.let { listOf(Thumb(it, 300, 300)) }.orEmpty(),
                )
                scored.add(
                    HumMatchCandidate(
                        title = saved.title,
                        artist = saved.artists,
                        score = sim,
                        sourceLabel = "Koleksi Melodi Offline",
                        track = localTrack,
                    )
                )
            }
        }

        STARTER_MOTIFS.forEach { motif ->
            val sim = dtwIntervalSimilarity(contour.intervals, motif.intervals)
            if (sim >= 0.56f) {
                scored.add(
                    HumMatchCandidate(
                        title = motif.title,
                        artist = motif.artist,
                        score = sim,
                        sourceLabel = "Pola Melodi Populer",
                        track = null,
                    )
                )
            }
        }

        val topRaw = scored
            .sortedByDescending { it.score }
            .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
            .take(5)

        // 2. Hybrid online hydration: resolve starter motifs into playable YouTube Music tracks when online
        val hydrated = topRaw.map { cand ->
            if (cand.track != null) cand
            else {
                val found = withTimeoutOrNull(3_500L) {
                    runCatching {
                        repository.searchSongsRaw("${cand.title} ${cand.artist}").tracks.firstOrNull { !it.video }
                    }.getOrNull()
                }
                cand.copy(track = found)
            }
        }

        val result = HumRecognizePhase.Result(contour = contour, matches = hydrated)
        _phase.value = result
        result
    }

    private data class BuiltInMotif(
        val title: String,
        val artist: String,
        val intervals: List<Int>,
    )

    companion object {
        private const val TAG = "DMusicHumYin"
        const val SAMPLE_RATE = 16_000
        const val FRAME_SIZE = 1024
        const val HOP_SIZE = 512
        const val MIN_HZ = 75f
        const val MAX_HZ = 900f
        private const val YIN_THRESHOLD = 0.16f

        private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        /** Curated transposition-invariant starter motifs (semitone interval steps) for instant out-of-the-box hum recognition. */
        private val STARTER_MOTIFS = listOf(
            BuiltInMotif("Twinkle Twinkle Little Star", "Traditional", listOf(0, 7, 0, 2, 0, -2, -2, 0, -2, 0, -1, 0, -2)),
            BuiltInMotif("Happy Birthday", "Traditional", listOf(0, 2, -2, 5, -1, -4, 0, 2, -2, 7, -2)),
            BuiltInMotif("Seven Nation Army", "The White Stripes", listOf(0, 3, -3, -2, -2, -1)),
            BuiltInMotif("Smoke on the Water", "Deep Purple", listOf(3, 2, -5, 3, 3, -1, -5, 3, 2, -2, -3)),
            BuiltInMotif("Ode to Joy", "Ludwig van Beethoven", listOf(0, 1, 2, 0, -2, -1, -2, 0, 2, 2, 0, -2, 0)),
            BuiltInMotif("Shape of You", "Ed Sheeran", listOf(3, -3, 0, 3, -3, 0, 3, 2, -2, -3)),
            BuiltInMotif("Canon in D", "Johann Pachelbel", listOf(-2, -2, -1, -2, -2, 2, 2)),
            BuiltInMotif("Kangen", "Dewa 19", listOf(2, 2, -2, -2, 2, 3, -1, -2)),
            BuiltInMotif("Separuh Aku", "NOAH", listOf(0, -1, -2, 2, 1, 2, -2, -1)),
            BuiltInMotif("Hati-Hati di Jalan", "Tulus", listOf(2, 2, 1, -1, -2, -2, 2, 2)),
        )

        fun hzToMidi(hz: Float): Float = (69.0 + 12.0 * log2((hz / 440.0).coerceAtLeast(1e-6))).toFloat()

        fun midiToNoteName(midi: Int): String {
            val safe = midi.coerceIn(0, 127)
            val note = NOTE_NAMES[safe % 12]
            val octave = (safe / 12) - 1
            return "$note$octave"
        }

        /**
         * YIN Fundamental Frequency Estimator (de Cheveigné & Kawahara 2002):
         * Returns `(frequencyHz, confidence)` where confidence is `1 - cmndMin` (`0..1`).
         */
        fun estimatePitchYin(frame: FloatArray, sampleRate: Int): Pair<Float, Float> {
            val n = frame.size
            if (n < 256) return 0f to 0f

            // RMS energy gate to reject room silence
            var energy = 0.0
            for (i in 0 until n) energy += frame[i] * frame[i]
            val rms = sqrt(energy / n)
            if (rms < 0.012) return 0f to 0f

            val half = n / 2
            val minTau = (sampleRate / MAX_HZ).toInt().coerceAtLeast(8)
            val maxTau = min((sampleRate / MIN_HZ).toInt(), half - 2)
            if (maxTau <= minTau + 2) return 0f to 0f

            // Step 1: Difference function d(tau)
            val diff = FloatArray(maxTau + 1)
            for (tau in 1..maxTau) {
                var sum = 0.0
                for (j in 0 until half) {
                    val d = frame[j] - frame[j + tau]
                    sum += d * d
                }
                diff[tau] = sum.toFloat()
            }

            // Step 2: Cumulative mean normalized difference function d'(tau)
            val cmnd = FloatArray(maxTau + 1)
            cmnd[0] = 1f
            var runningSum = 0.0
            for (tau in 1..maxTau) {
                runningSum += diff[tau]
                cmnd[tau] = if (runningSum > 1e-9) (diff[tau] * tau / runningSum).toFloat() else 1f
            }

            // Step 3: Absolute threshold search for first local minimum below YIN_THRESHOLD
            var tauEstimate = -1
            var tau = minTau
            while (tau <= maxTau) {
                if (cmnd[tau] < YIN_THRESHOLD) {
                    while (tau + 1 <= maxTau && cmnd[tau + 1] < cmnd[tau]) {
                        tau++
                    }
                    tauEstimate = tau
                    break
                }
                tau++
            }
            if (tauEstimate < 0) {
                // Fallback: global minimum if still fairly periodic (< 0.35)
                var bestIdx = minTau
                var bestVal = cmnd[minTau]
                for (t in minTau + 1..maxTau) {
                    if (cmnd[t] < bestVal) {
                        bestVal = cmnd[t]
                        bestIdx = t
                    }
                }
                if (bestVal > 0.35f) return 0f to 0f
                tauEstimate = bestIdx
            }

            // Step 4: Parabolic interpolation around tauEstimate for sub-sample precision
            val betterTau = if (tauEstimate in (minTau + 1) until maxTau) {
                val s0 = cmnd[tauEstimate - 1]
                val s1 = cmnd[tauEstimate]
                val s2 = cmnd[tauEstimate + 1]
                val denom = 2f * (2f * s1 - s2 - s0)
                if (abs(denom) > 1e-6f) tauEstimate + (s2 - s0) / denom else tauEstimate.toFloat()
            } else tauEstimate.toFloat()

            val freq = if (betterTau > 0f) sampleRate / betterTau else 0f
            val confidence = (1f - cmnd[tauEstimate]).coerceIn(0f, 1f)
            return if (freq in MIN_HZ..MAX_HZ) freq to confidence else 0f to 0f
        }

        /**
         * Extracts a transposition-invariant musical contour from 16 kHz mono PCM samples:
         * median-smoothed MIDI sequence -> note segmentation -> semitone intervals + Parsons code + BPM.
         */
        fun extractContour(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): MelodyContour {
            if (samples.size < FRAME_SIZE) {
                return MelodyContour(emptyList(), "*", emptyList(), 0, 0f)
            }
            val rawMidis = mutableListOf<Float?>()
            val frame = FloatArray(FRAME_SIZE)
            var pos = 0
            while (pos + FRAME_SIZE <= samples.size) {
                for (i in 0 until FRAME_SIZE) frame[i] = samples[pos + i] / 32768f
                val (hz, conf) = estimatePitchYin(frame, sampleRate)
                if (hz in MIN_HZ..MAX_HZ && conf >= 0.45f) {
                    rawMidis.add(hzToMidi(hz))
                } else {
                    rawMidis.add(null)
                }
                pos += HOP_SIZE
            }

            val voicedCount = rawMidis.count { it != null }
            val voicedRatio = if (rawMidis.isNotEmpty()) voicedCount.toFloat() / rawMidis.size else 0f

            // 5-frame median filter removes single-frame octave errors and breath transients
            val smoothed = List(rawMidis.size) { idx ->
                val window = mutableListOf<Float>()
                for (k in max(0, idx - 2)..min(rawMidis.lastIndex, idx + 2)) {
                    rawMidis[k]?.let { window.add(it) }
                }
                if (window.size >= 3) {
                    window.sort()
                    window[window.size / 2].roundToInt()
                } else null
            }

            // Merge consecutive frames of the same quantized MIDI note (>= 3 frames ≈ 96ms per note)
            val notes = mutableListOf<Int>()
            val onsetFrames = mutableListOf<Int>()
            var curNote: Int? = null
            var curRun = 0
            var curStart = 0
            smoothed.forEachIndexed { idx, midi ->
                val cur = curNote
                if (midi != null && cur != null && abs(midi - cur) <= 0) {
                    curRun++
                } else {
                    if (cur != null && curRun >= 3) {
                        notes.add(cur)
                        onsetFrames.add(curStart)
                    }
                    curNote = midi
                    curRun = if (midi != null) 1 else 0
                    curStart = idx
                }
            }
            curNote?.let { last ->
                if (curRun >= 3) {
                    notes.add(last)
                    onsetFrames.add(curStart)
                }
            }

            if (notes.size < 2) {
                return MelodyContour(
                    intervals = emptyList(),
                    parsonsCode = "*",
                    noteNames = notes.map(::midiToNoteName),
                    estimatedBpm = 0,
                    voicedRatio = voicedRatio,
                )
            }

            // Compute transposition-invariant semitone intervals clamped to [-12..+12]
            val intervals = ArrayList<Int>(notes.size - 1)
            val parsons = StringBuilder("*")
            for (i in 1 until notes.size) {
                val diff = (notes[i] - notes[i - 1]).coerceIn(-12, 12)
                intervals.add(diff)
                parsons.append(
                    when {
                        diff > 0 -> 'U'
                        diff < 0 -> 'D'
                        else -> 'R'
                    }
                )
            }

            // Estimate BPM from median inter-onset interval (IOI)
            val ioiSecList = mutableListOf<Double>()
            val frameSec = HOP_SIZE.toDouble() / sampleRate.toDouble()
            for (i in 1 until onsetFrames.size) {
                val dt = (onsetFrames[i] - onsetFrames[i - 1]) * frameSec
                if (dt in 0.16..1.40) ioiSecList.add(dt)
            }
            val bpm = if (ioiSecList.isNotEmpty()) {
                ioiSecList.sort()
                val med = ioiSecList[ioiSecList.size / 2]
                var est = (60.0 / med).roundToInt()
                while (est < 65) est *= 2
                while (est > 185) est /= 2
                est
            } else 0

            return MelodyContour(
                intervals = intervals,
                parsonsCode = parsons.toString(),
                noteNames = notes.map(::midiToNoteName),
                estimatedBpm = bpm,
                voicedRatio = voicedRatio,
            )
        }

        /**
         * Dynamic Time Warping (DTW) similarity (`0.0..1.0`) between two semitone interval sequences.
         * Key-transposition invariant AND tempo-stretch tolerant!
         */
        fun dtwIntervalSimilarity(query: List<Int>, target: List<Int>): Float {
            if (query.isEmpty() || target.isEmpty()) return 0f
            val n = query.size
            val m = target.size
            val dp = Array(n + 1) { FloatArray(m + 1) { Float.POSITIVE_INFINITY } }
            dp[0][0] = 0f
            for (i in 1..n) {
                for (j in 1..m) {
                    val cost = abs(query[i - 1] - target[j - 1]).toFloat().coerceAtMost(6f)
                    val bestPrev = min(dp[i - 1][j], min(dp[i][j - 1], dp[i - 1][j - 1]))
                    dp[i][j] = cost + bestPrev
                }
            }
            val avgCost = dp[n][m] / max(n, m).toFloat()
            return (1f - (avgCost / 4.5f)).coerceIn(0f, 1f)
        }
    }
}

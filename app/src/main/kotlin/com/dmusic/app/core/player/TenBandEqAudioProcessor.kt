package com.dmusic.app.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class EqPreset(val name: String, val gainsDb: List<Float>)

/**
 * Real-time 10-band Peaking Biquad IIR Equalizer for Jetpack Media3 ExoPlayer,
 * matching ytm-rs's `src/audio/eq.rs` center frequencies (31Hz .. 16kHz).
 */
@OptIn(UnstableApi::class)
class TenBandEqAudioProcessor : BaseAudioProcessor() {

    private class Biquad {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        var z1 = 0.0
        var z2 = 0.0

        fun configurePeaking(freqHz: Double, sampleRate: Double, q: Double, gainDb: Double) {
            if (kotlin.math.abs(gainDb) < 0.05 || freqHz >= sampleRate * 0.48) {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosW0
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosW0
            val rawA2 = 1.0 - alpha / a

            b0 = rawB0 / rawA0
            b1 = rawB1 / rawA0
            b2 = rawB2 / rawA0
            a1 = rawA1 / rawA0
            a2 = rawA2 / rawA0
        }

        fun configureLowPass(freqHz: Double, sampleRate: Double, q: Double = 0.70710678) {
            val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val rawA0 = 1.0 + alpha
            b0 = ((1.0 - cosW0) * 0.5) / rawA0
            b1 = (1.0 - cosW0) / rawA0
            b2 = ((1.0 - cosW0) * 0.5) / rawA0
            a1 = (-2.0 * cosW0) / rawA0
            a2 = (1.0 - alpha) / rawA0
        }

        fun configureHighPass(freqHz: Double, sampleRate: Double, q: Double = 0.70710678) {
            val w0 = 2.0 * PI * freqHz.coerceIn(20.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val rawA0 = 1.0 + alpha
            b0 = ((1.0 + cosW0) * 0.5) / rawA0
            b1 = (-(1.0 + cosW0)) / rawA0
            b2 = ((1.0 + cosW0) * 0.5) / rawA0
            a1 = (-2.0 * cosW0) / rawA0
            a2 = (1.0 - alpha) / rawA0
        }

        fun process(input: Double): Double {
            val out = b0 * input + z1
            z1 = b1 * input - a1 * out + z2
            z2 = b2 * input - a2 * out
            return out
        }

        fun resetState() {
            z1 = 0.0
            z2 = 0.0
        }
    }

    private val lock = Any()
    @Volatile
    private var enabled: Boolean = false
    @Volatile
    private var hifiEnhancer: Boolean = false
    @Volatile
    private var vocalRemoverEnabled: Boolean = false
    @Volatile
    private var vocalLevel: Float = 0.15f // 0.0 = max vocal removal, 1.0 = full vocals
    @Volatile
    private var monoDownmix: Boolean = false
    @Volatile
    private var stereoBalance: Float = 0f // -1.0 = Full Left, 0.0 = Center, +1.0 = Full Right
    private val gainsDb = FloatArray(BAND_FREQS_HZ.size) { 0f }
    private var filters: Array<Array<Biquad>> = emptyArray()
    // Studio 3-band Mid crossover: preserves punchy sub-bass (<150Hz) and crisp cymbals/air (>4.4kHz)
    // while deeply cancelling the center-panned lead vocal band (150Hz..4.4kHz)!
    private val midBassLp1 = Biquad()
    private val midBassLp2 = Biquad()
    private val midAirHp = Biquad()
    private var sampleRateHz: Double = 48_000.0
    private var channels: Int = 2

    fun update(
        isEnabled: Boolean,
        bandsDb: List<Float>,
        isHifiEnhancer: Boolean = hifiEnhancer,
        isVocalRemover: Boolean = vocalRemoverEnabled,
        vocalKeepLevel: Float = vocalLevel,
        isMonoDownmix: Boolean = monoDownmix,
        balance: Float = stereoBalance,
    ) {
        synchronized(lock) {
            enabled = isEnabled
            hifiEnhancer = isHifiEnhancer
            vocalRemoverEnabled = isVocalRemover
            vocalLevel = vocalKeepLevel.coerceIn(0f, 1f)
            monoDownmix = isMonoDownmix
            stereoBalance = balance.coerceIn(-1f, 1f)
            for (i in gainsDb.indices) {
                gainsDb[i] = (bandsDb.getOrNull(i) ?: 0f).coerceIn(-12f, 12f)
            }
            recomputeLocked()
        }
    }

    fun updateSing(isVocalRemover: Boolean, vocalKeepLevel: Float) {
        synchronized(lock) {
            vocalRemoverEnabled = isVocalRemover
            vocalLevel = vocalKeepLevel.coerceIn(0f, 1f)
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        synchronized(lock) {
            sampleRateHz = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
            channels = inputAudioFormat.channelCount.coerceIn(1, 8)
            filters = Array(channels) { Array(BAND_FREQS_HZ.size) { Biquad() } }
            midBassLp1.configureLowPass(150.0, sampleRateHz)
            midBassLp2.configureLowPass(150.0, sampleRateHz)
            midAirHp.configureHighPass(4400.0, sampleRateHz)
            midBassLp1.resetState()
            midBassLp2.resetState()
            midAirHp.resetState()
            recomputeLocked()
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        synchronized(lock) {
            filters.forEach { ch -> ch.forEach { it.resetState() } }
            midBassLp1.resetState()
            midBassLp2.resetState()
            midAirHp.resetState()
        }
    }

    override fun onReset() {
        synchronized(lock) {
            filters = emptyArray()
            midBassLp1.resetState()
            midBassLp2.resetState()
            midAirHp.resetState()
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val doEq = enabled || hifiEnhancer
        val doSing = vocalRemoverEnabled && vocalLevel < 0.99f && channels == 2
        val doMono = monoDownmix && channels == 2
        val doBalance = kotlin.math.abs(stereoBalance) >= 0.01f && channels == 2
        if ((!doEq && !doSing && !doMono && !doBalance) || filters.isEmpty()) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        synchronized(lock) {
            val chCount = channels
            val effectiveGains = FloatArray(BAND_FREQS_HZ.size) { idx ->
                val userGain = if (enabled) gainsDb[idx] else 0f
                val hifiGain = if (hifiEnhancer) HIFI_CURVE_DB[idx] else 0f
                (userGain + hifiGain).coerceIn(-12f, 12f)
            }
            val maxBoost = if (doEq) (effectiveGains.maxOrNull()?.coerceAtLeast(0f) ?: 0f) else 0f
            // Gentle headroom scaling (-0.24 dB per +1 dB max boost) preserves unmistakable EQ impact while softLimit prevents clipping
            val preGain = if (maxBoost > 1.0f) 10.0.pow(-maxBoost * 0.24 / 20.0) else 1.0
            val bal = stereoBalance.toDouble().coerceIn(-1.0, 1.0)
            // Equal-power / linear stereo pan attenuation (0 dB at center, smooth fade on opposite channel)
            val leftBalGain = if (bal > 0.0) (1.0 - bal).coerceIn(0.0, 1.0) else 1.0
            val rightBalGain = if (bal < 0.0) (1.0 + bal).coerceIn(0.0, 1.0) else 1.0

            if ((doSing || doMono || doBalance) && chCount == 2) {
                val frameCount = remaining / 4
                val vKeep = vocalLevel.toDouble().coerceIn(0.0, 1.0)
                val vocalGain = vKeep * vKeep
                val removeAmt = 1.0 - vKeep
                val sideBoost = 1.0 + removeAmt * 0.65
                val makeup = 1.0 + removeAmt * 0.28
                val fL = filters[0]
                val fR = filters[1]
                for (f in 0 until frameCount) {
                    val lIn = inputBuffer.short.toDouble() / 32768.0
                    val rIn = inputBuffer.short.toDouble() / 32768.0

                    var lOut: Double
                    var rOut: Double
                    if (doSing) {
                        val mid = 0.5 * (lIn + rIn)
                        val side = 0.5 * (lIn - rIn)
                        val bassMid = midBassLp2.process(midBassLp1.process(mid))
                        val airMid = midAirHp.process(mid) * 0.75
                        val vocalCore = mid - bassMid - airMid
                        val newMid = bassMid + airMid + vocalCore * vocalGain
                        val newSide = side * sideBoost
                        lOut = (newMid + newSide) * preGain * makeup
                        rOut = (newMid - newSide) * preGain * makeup
                    } else {
                        lOut = lIn * preGain
                        rOut = rIn * preGain
                    }

                    if (doEq) {
                        for (b in fL.indices) {
                            if (kotlin.math.abs(effectiveGains[b]) >= 0.05f) {
                                lOut = fL[b].process(lOut)
                                rOut = fR[b].process(rOut)
                            }
                        }
                    }

                    if (doMono) {
                        val mono = 0.5 * (lOut + rOut)
                        lOut = mono
                        rOut = mono
                    }
                    if (doBalance) {
                        lOut *= leftBalGain
                        rOut *= rightBalGain
                    }

                    out.putShort((softLimit(lOut) * 32767.0).toInt().toShort())
                    out.putShort((softLimit(rOut) * 32767.0).toInt().toShort())
                }
            } else {
                val sampleCount = remaining / 2
                var ch = 0
                for (s in 0 until sampleCount) {
                    var sample = (inputBuffer.short.toDouble() / 32768.0) * preGain
                    val chFilters = filters[ch]
                    for (b in chFilters.indices) {
                        if (kotlin.math.abs(effectiveGains[b]) >= 0.05f) {
                            sample = chFilters[b].process(sample)
                        }
                    }
                    val limited = softLimit(sample)
                    out.putShort((limited * 32767.0).toInt().toShort())
                    ch++
                    if (ch >= chCount) ch = 0
                }
            }
        }
        out.flip()
    }

    private fun recomputeLocked() {
        val q = sqrt(2.0) // 1-octave Q factor
        for (ch in filters.indices) {
            for (b in BAND_FREQS_HZ.indices) {
                val userGain = if (enabled) gainsDb[b] else 0f
                val hifiGain = if (hifiEnhancer) HIFI_CURVE_DB[b] else 0f
                val total = (userGain + hifiGain).coerceIn(-12f, 12f)
                filters[ch][b].configurePeaking(BAND_FREQS_HZ[b], sampleRateHz, q, total.toDouble())
            }
        }
    }

    companion object {
        val BAND_FREQS_HZ = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
        val BAND_LABELS = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

        // Subtle mastering-grade clarity curve for non-Premium 48kHz Opus streams
        private val HIFI_CURVE_DB = floatArrayOf(2.2f, 2.0f, 1.0f, 0.0f, -0.5f, 0.5f, 1.4f, 2.0f, 2.8f, 3.2f)

        /**
         * C1-continuous soft-knee saturation limiter:
         * Linear pass-through for |x| <= 0.85, matching value (0.85) AND slope (1.0) at the knee
         * so peaks asymptotically approach +/-0.999 with zero waveform discontinuity or crackling!
         */
        internal fun softLimit(x: Double): Double {
            val ax = kotlin.math.abs(x)
            if (ax <= 0.85) return x
            val knee = 0.85 + 0.149 * tanh((ax - 0.85) / 0.149)
            return (if (x >= 0.0) knee else -knee).coerceIn(-0.999, 0.999)
        }

        val PRESETS = listOf(
            EqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Studio Hi-Fi", listOf(2.5f, 2.2f, 1.0f, 0.0f, -0.5f, 0.5f, 1.5f, 2.5f, 3.2f, 3.8f)),
            EqPreset("Hi-Res Clarity", listOf(1.0f, 1.5f, 0.5f, -0.5f, 0.0f, 1.5f, 2.5f, 3.5f, 4.0f, 4.5f)),
            EqPreset("Bass Boost", listOf(6f, 5.5f, 4f, 2f, 0f, 0f, 0f, 1f, 1.5f, 2f)),
            EqPreset("Vocal", listOf(-2f, -1f, 0f, 2f, 4f, 4.5f, 3f, 1.5f, 0f, -1f)),
            EqPreset("Electronic", listOf(5f, 4f, 1.5f, 0f, -1.5f, 1f, 2.5f, 3.5f, 4.5f, 4f)),
            EqPreset("Rock", listOf(4.5f, 3f, 1.5f, -1f, -2f, 0.5f, 2.5f, 4f, 4.5f, 3.5f)),
            EqPreset("Pop", listOf(-1f, 1.5f, 3.5f, 4f, 2.5f, 0f, -1f, 1.5f, 2.5f, 2f)),
            EqPreset("Acoustic", listOf(2f, 2.5f, 2f, 1f, 2f, 2f, 3f, 3.5f, 2.5f, 1.5f)),
            EqPreset("Late Night", listOf(3f, 2f, 0.5f, -1f, -1.5f, 0f, 1f, 0.5f, -1f, -2f)),
        )
    }
}

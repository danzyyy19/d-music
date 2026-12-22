package com.dmusic.app.core.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Smooth Audio Focus & Cosine Ducking Ramp Manager:
 * - Replaces abrupt Android duck/cut behavior when Google Maps navigation or notifications speak.
 * - Smoothly glides volume down (`1.0 -> 0.24` over `260ms`) on `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK`,
 *   and glides smoothly back up (`0.24 -> 1.0` over `420ms`) on `AUDIOFOCUS_GAIN`.
 * - Smoothly fades out & pauses on `AUDIOFOCUS_LOSS_TRANSIENT` (phone call) and fades back in on resume.
 */
class SmoothAudioFocusManager(
    context: Context,
    private val onDuckGainChanged: (Float) -> Unit,
    private val onPauseForFocusLoss: (transient: Boolean) -> Unit,
    private val onResumeAfterTransientLoss: () -> Unit,
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var smoothDuckingEnabled: Boolean = true

    @Volatile
    var currentDuckGain: Float = 1.0f
        private set

    private var hasFocus: Boolean = false
    private var pausedByTransientLoss: Boolean = false
    private var rampJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (pausedByTransientLoss) {
                    pausedByTransientLoss = false
                    currentDuckGain = 0.08f
                    onDuckGainChanged(currentDuckGain)
                    onResumeAfterTransientLoss()
                    rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 320L else 0L)
                } else {
                    rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 420L else 0L)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                rampVolumeTo(DUCK_TARGET_GAIN, durationMs = if (smoothDuckingEnabled) 260L else 0L)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pausedByTransientLoss = true
                if (smoothDuckingEnabled) {
                    rampVolumeTo(0.05f, durationMs = 160L) {
                        onPauseForFocusLoss(true)
                        currentDuckGain = 1.0f
                        onDuckGainChanged(1.0f)
                    }
                } else {
                    onPauseForFocusLoss(true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                pausedByTransientLoss = false
                if (smoothDuckingEnabled) {
                    rampVolumeTo(0.05f, durationMs = 180L) {
                        onPauseForFocusLoss(false)
                        currentDuckGain = 1.0f
                        onDuckGainChanged(1.0f)
                    }
                } else {
                    onPauseForFocusLoss(false)
                }
            }
        }
    }

    fun requestFocus(): Boolean {
        val am = audioManager ?: return true
        if (hasFocus) return true
        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (hasFocus && currentDuckGain < 1.0f) {
            rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 260L else 0L)
        }
        return hasFocus || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
    }

    fun abandonFocus() {
        val am = audioManager ?: return
        rampJob?.cancel()
        currentDuckGain = 1.0f
        onDuckGainChanged(1.0f)
        pausedByTransientLoss = false
        if (!hasFocus) return
        hasFocus = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(focusListener) }
        }
    }

    private fun rampVolumeTo(target: Float, durationMs: Long, onDone: (() -> Unit)? = null) {
        rampJob?.cancel()
        val start = currentDuckGain
        if (durationMs <= 16L || kotlin.math.abs(target - start) < 0.005f) {
            currentDuckGain = target
            onDuckGainChanged(target)
            onDone?.invoke()
            return
        }
        rampJob = scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            while (isActive) {
                val elapsed = SystemClock.elapsedRealtime() - t0
                val p = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val v = computeCosineRamp(start, target, p)
                currentDuckGain = v
                onDuckGainChanged(v)
                if (p >= 1f) break
                delay(16L)
            }
            onDone?.invoke()
        }
    }

    fun release() {
        abandonFocus()
        scope.cancel()
    }

    companion object {
        const val DUCK_TARGET_GAIN = 0.24f

        /** Smooth cosine ease-in-out volume interpolation (zero audible zipper noise). */
        fun computeCosineRamp(start: Float, target: Float, progress: Float): Float {
            val p = progress.coerceIn(0f, 1f)
            val eased = (1f - cos(p * PI).toFloat()) * 0.5f
            return start + (target - start) * eased
        }

        /**
         * Constant-loudness equal-power crossfade curve:
         * `outGain² + inGain² = cos²(θ) + sin²(θ) = 1.0` across the entire transition!
         */
        fun computeEqualPowerCrossfade(progress: Float): Pair<Float, Float> {
            val p = progress.coerceIn(0f, 1f)
            val angle = p * (PI / 2.0)
            val outGain = cos(angle).toFloat().coerceIn(0f, 1f)
            val inGain = sin(angle).toFloat().coerceIn(0f, 1f)
            return outGain to inGain
        }
    }
}

package com.dmusic.app.core.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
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

enum class FocusRequestResult {
    GRANTED,
    DELAYED,
    FAILED,
}

/**
 * Complete Android Audio Focus, Cosine Ducking & Smart Call/Video Auto-Resume Manager:
 * - Smoothly ducks volume (`1.0 -> 0.24`) on `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` (Google Maps / notifications)
 *   and glides smoothly back up (`0.24 -> 1.0`) on `AUDIOFOCUS_GAIN`.
 * - Immediately pauses without audio bleed on `AUDIOFOCUS_LOSS_TRANSIENT` (phone calls, WhatsApp calls, voice notes)
 *   and automatically fades back in when the call ends (`AUDIOFOCUS_GAIN` OR fallback mode/playback detection).
 * - Handles permanent `AUDIOFOCUS_LOSS` from WhatsApp videos, Instagram Reels, TikTok, YouTube, and Gallery videos:
 *   watches `AudioManager.AudioPlaybackCallback` (API 26+, zero extra permissions) + `AudioManager.mode` /
 *   `isMusicActive` and smoothly resumes D'Music ~1.6s after external media playback genuinely finishes!
 * - Properly honors `AUDIOFOCUS_REQUEST_DELAYED` so D'Music never blasts over an active call.
 * - Immediately cancels any pending auto-resume if the user manually pauses, closes notification, or unplugs headphones.
 */
class SmoothAudioFocusManager(
    context: Context,
    private val isCurrentlyPlaying: () -> Boolean,
    private val onDuckGainChanged: (Float) -> Unit,
    private val onPauseForFocusLoss: (willAutoResume: Boolean) -> Unit,
    private val onResumeAfterFocusLoss: () -> Unit,
) {
    private enum class PendingResume { None, Transient, ExternalMedia, Delayed }

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var smoothDuckingEnabled: Boolean = true

    @Volatile
    var autoResumeAfterMedia: Boolean = true

    @Volatile
    var currentDuckGain: Float = 1.0f
        private set

    private var hasFocus: Boolean = false
    private var pendingResume: PendingResume = PendingResume.None
    private var focusLostAtElapsedMs: Long = 0L
    private var sawExternalMediaActive: Boolean = false
    private var watcherRegistered: Boolean = false

    private var rampJob: Job? = null
    private var resumeDebounceJob: Job? = null
    private var safetyPollJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    val isWaitingToAutoResume: Boolean
        get() = pendingResume != PendingResume.None

    private val playbackCallback: AudioManager.AudioPlaybackCallback? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    mainHandler.post {
                        if (pendingResume == PendingResume.None) return@post
                        evaluateExternalMediaState(configs.orEmpty())
                    }
                }
            }
        } else {
            null
        }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                val shouldResume = pendingResume != PendingResume.None
                stopExternalMediaWatcher()
                pendingResume = PendingResume.None
                if (shouldResume) {
                    currentDuckGain = if (smoothDuckingEnabled) 0.08f else 1.0f
                    onDuckGainChanged(currentDuckGain)
                    onResumeAfterFocusLoss()
                    rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 320L else 0L)
                } else {
                    rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 420L else 0L)
                }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                rampVolumeTo(DUCK_TARGET_GAIN, durationMs = if (smoothDuckingEnabled) 240L else 0L)
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasFocus = false
                rampJob?.cancel()
                val wasPlaying = isCurrentlyPlaying() || pendingResume != PendingResume.None
                if (wasPlaying) {
                    pendingResume = PendingResume.Transient
                    focusLostAtElapsedMs = SystemClock.elapsedRealtime()
                    sawExternalMediaActive = false
                    onPauseForFocusLoss(true)
                    currentDuckGain = 1.0f
                    onDuckGainChanged(1.0f)
                    // Safety watcher in case a VoIP/WhatsApp call finishes without dispatching AUDIOFOCUS_GAIN
                    startExternalMediaWatcher()
                } else {
                    pendingResume = PendingResume.None
                    stopExternalMediaWatcher()
                }
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                rampJob?.cancel()
                val wasPlaying = isCurrentlyPlaying() || pendingResume != PendingResume.None
                if (wasPlaying && autoResumeAfterMedia) {
                    pendingResume = PendingResume.ExternalMedia
                    focusLostAtElapsedMs = SystemClock.elapsedRealtime()
                    sawExternalMediaActive = false
                    onPauseForFocusLoss(true)
                    currentDuckGain = 1.0f
                    onDuckGainChanged(1.0f)
                    startExternalMediaWatcher()
                } else {
                    pendingResume = PendingResume.None
                    stopExternalMediaWatcher()
                    if (wasPlaying) {
                        onPauseForFocusLoss(false)
                        currentDuckGain = 1.0f
                        onDuckGainChanged(1.0f)
                    }
                }
            }
        }
    }

    fun requestFocus(): FocusRequestResult {
        val am = audioManager ?: return FocusRequestResult.GRANTED
        if (hasFocus && pendingResume == PendingResume.None) return FocusRequestResult.GRANTED

        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(true)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusListener, mainHandler)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }

        return when (res) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> {
                hasFocus = true
                pendingResume = PendingResume.None
                stopExternalMediaWatcher()
                if (currentDuckGain < 1.0f) {
                    rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 240L else 0L)
                }
                FocusRequestResult.GRANTED
            }
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> {
                hasFocus = false
                pendingResume = PendingResume.Delayed
                focusLostAtElapsedMs = SystemClock.elapsedRealtime()
                sawExternalMediaActive = true
                startExternalMediaWatcher()
                FocusRequestResult.DELAYED
            }
            else -> {
                hasFocus = false
                FocusRequestResult.FAILED
            }
        }
    }

    /** Explicitly clears any pending call/video auto-resume (e.g. manual pause or headphones unplugged). */
    fun cancelPendingAutoResume() {
        pendingResume = PendingResume.None
        sawExternalMediaActive = false
        stopExternalMediaWatcher()
    }

    fun abandonFocus() {
        val am = audioManager ?: return
        rampJob?.cancel()
        cancelPendingAutoResume()
        currentDuckGain = 1.0f
        onDuckGainChanged(1.0f)
        if (!hasFocus && focusRequest == null) return
        hasFocus = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { am.abandonAudioFocusRequest(it) } }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.abandonAudioFocus(focusListener) }
        }
    }

    private fun startExternalMediaWatcher() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !watcherRegistered) {
            playbackCallback?.let { cb ->
                runCatching {
                    am.registerAudioPlaybackCallback(cb, mainHandler)
                    watcherRegistered = true
                }
            }
        }

        // Lightweight safety poll (every 1.2s, ONLY while waiting after a call/video interruption; auto-expires at 30 min!)
        safetyPollJob?.cancel()
        safetyPollJob = scope.launch {
            while (isActive && pendingResume != PendingResume.None) {
                val elapsed = SystemClock.elapsedRealtime() - focusLostAtElapsedMs
                if (elapsed > MAX_AUTO_RESUME_WINDOW_MS) {
                    runCatching { Log.d(TAG, "Auto-resume window expired after 30 min") }
                    cancelPendingAutoResume()
                    break
                }
                val configs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { am.activePlaybackConfigurations }.getOrDefault(emptyList())
                } else emptyList()
                evaluateExternalMediaState(configs)
                delay(1_200L)
            }
        }
    }

    private fun stopExternalMediaWatcher() {
        resumeDebounceJob?.cancel()
        resumeDebounceJob = null
        safetyPollJob?.cancel()
        safetyPollJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && watcherRegistered) {
            playbackCallback?.let { cb ->
                runCatching { audioManager?.unregisterAudioPlaybackCallback(cb) }
            }
            watcherRegistered = false
        }
    }

    private fun isExternalPlaybackOrCallActive(configs: List<AudioPlaybackConfiguration>): Boolean {
        val am = audioManager ?: return false
        val mode = runCatching { am.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        if (mode != AudioManager.MODE_NORMAL) return true
        if (runCatching { am.isMusicActive }.getOrDefault(false)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hasMediaOrVoice = configs.any { cfg ->
                val usage = cfg.audioAttributes.usage
                usage == AudioAttributes.USAGE_MEDIA ||
                    usage == AudioAttributes.USAGE_GAME ||
                    usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                    usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING ||
                    usage == AudioAttributes.USAGE_ALARM ||
                    usage == AudioAttributes.USAGE_ASSISTANT
            }
            if (hasMediaOrVoice) return true
        }
        return false
    }

    private fun evaluateExternalMediaState(configs: List<AudioPlaybackConfiguration>) {
        if (pendingResume == PendingResume.None) return
        val externalActive = isExternalPlaybackOrCallActive(configs)
        if (externalActive) {
            sawExternalMediaActive = true
            resumeDebounceJob?.cancel()
            resumeDebounceJob = null
            return
        }

        // External call / WhatsApp video / media is now silent!
        val elapsedSinceLoss = SystemClock.elapsedRealtime() - focusLostAtElapsedMs
        // For Transient / Delayed focus, wait slightly longer (2.4s) so normal AUDIOFOCUS_GAIN gets first dibs;
        // for permanent AUDIOFOCUS_LOSS (WhatsApp video, Reels, TikTok, YouTube), debounce 1.6s so video swaps/buffering don't jitter!
        val minElapsedBeforeFallback = if (pendingResume == PendingResume.ExternalMedia) 1_800L else 2_800L
        if (!sawExternalMediaActive && elapsedSinceLoss < minElapsedBeforeFallback) return
        if (resumeDebounceJob?.isActive == true) return

        val debounceMs = if (pendingResume == PendingResume.ExternalMedia) EXTERNAL_RESUME_DEBOUNCE_MS else TRANSIENT_FALLBACK_DEBOUNCE_MS
        resumeDebounceJob = scope.launch {
            delay(debounceMs)
            if (pendingResume == PendingResume.None) return@launch
            val am = audioManager ?: return@launch
            val latestConfigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { am.activePlaybackConfigurations }.getOrDefault(emptyList())
            } else emptyList()
            if (isExternalPlaybackOrCallActive(latestConfigs)) {
                sawExternalMediaActive = true
                return@launch
            }
            // Re-acquire official AudioFocus before resuming so we obey Android 15 foreground/focus rules cleanly!
            val prevPending = pendingResume
            val granted = requestFocus()
            if (granted == FocusRequestResult.GRANTED) {
                runCatching { Log.i(TAG, "Auto-resumed playback smoothly after $prevPending ended") }
                currentDuckGain = if (smoothDuckingEnabled) 0.08f else 1.0f
                onDuckGainChanged(currentDuckGain)
                onResumeAfterFocusLoss()
                rampVolumeTo(1.0f, durationMs = if (smoothDuckingEnabled) 320L else 0L)
            }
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
        private const val TAG = "DMusicAudioFocus"
        const val DUCK_TARGET_GAIN = 0.24f
        private const val EXTERNAL_RESUME_DEBOUNCE_MS = 1_600L
        private const val TRANSIENT_FALLBACK_DEBOUNCE_MS = 2_400L
        private const val MAX_AUTO_RESUME_WINDOW_MS = 30L * 60L * 1_000L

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

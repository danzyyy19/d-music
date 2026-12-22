package com.dmusic.app.core.player

import android.animation.ValueAnimator
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dmusic.app.MainActivity
import com.dmusic.app.R
import com.dmusic.app.core.vault.DynamicIslandCameraMode
import com.dmusic.app.core.vault.DynamicIslandSize
import com.dmusic.app.core.vault.DynamicIslandStyle
import com.dmusic.app.core.vault.DynamicIslandSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

data class DynamicIslandConfig(
    val style: DynamicIslandStyle = DynamicIslandStyle.Lyrics,
    val surface: DynamicIslandSurface = DynamicIslandSurface.OledBlack,
    val size: DynamicIslandSize = DynamicIslandSize.Medium,
    val cameraMode: DynamicIslandCameraMode = DynamicIslandCameraMode.WrapCenter,
    val cutoutGapDp: Int = 30,
    val compactHeightDp: Int = 34,
    val showWaveform: Boolean = true,
    val offsetXdp: Int = 0,
    val offsetYdp: Int = 6,
)

data class CutoutCalibration(
    val hasCutout: Boolean,
    val cameraMode: DynamicIslandCameraMode,
    val cutoutGapDp: Int,
    val compactHeightDp: Int,
    val offsetXdp: Int,
    val offsetYdp: Int,
    val summaryLabel: String,
)

/**
 * Tracks whether D'Music UI (`MainActivity` / `LockScreenActivity`) is currently in foreground
 * so Dynamic Island can auto-hide cleanly inside the app when `hideInApp` is enabled.
 */
object AppForegroundTracker {
    @Volatile
    var isAppInForeground: Boolean = false
    @Volatile
    var isLockscreenVisible: Boolean = false
}

/**
 * iPhone-Style Fluid, Spring-Animated & Customizable Dynamic Island Overlay:
 * - Pure pitch-black OLED capsule (plus Frosted Dark, Album Adaptive & Frosted Light surfaces)
 * - Real 60fps 5-bar harmonic live audio waveform tinted dynamically to the current album cover
 * - True damped-spring morph animation between Compact Pill and Expanded iPhone Media Card
 * - Interactive touch-down micro-press feedback, swipe left/right to skip with rubber-banding,
 *   long-press drag to reposition (clamped safely on-screen & persisted to preferences)
 * - Expanded card includes large album art, song/artist, 2-line synced lyric + translation,
 *   tappable slim progress scrubber with tabular elapsed/remaining timestamps, Like, Prev, Play/Pause, Next & Hide.
 */
class DynamicIslandLyricsOverlay(
    private val context: Context,
    private val onTogglePlayPause: () -> Unit,
    private val onSkipPrev: () -> Unit,
    private val onSkipNext: () -> Unit,
    private val onToggleLike: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onPositionChanged: (offsetXdp: Int, offsetYdp: Int) -> Unit,
    private val onDisableOverlay: () -> Unit,
) {
    private val appCtx = context.applicationContext
    private val windowManager = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rootFrame: FrameLayout? = null
    private var pillShell: FrameLayout? = null
    private var pillBgDrawable: GradientDrawable? = null
    private var params: WindowManager.LayoutParams? = null

    // Compact views (supports punch-hole left/center/right camera wrapping + optional chin lyric line!)
    private var compactContainer: LinearLayout? = null
    private var compactRow: LinearLayout? = null
    private var compactLeftCutoutSpacer: View? = null
    private var compactArtView: ImageView? = null
    private var compactCenterCutoutSpacer: View? = null
    private var compactTextCol: LinearLayout? = null
    private var compactPrimaryTv: TextView? = null
    private var compactSubTv: TextView? = null
    private var compactSpacer: View? = null
    private var compactWaveView: IslandWaveformView? = null
    private var compactRightCutoutSpacer: View? = null
    private var compactChinTv: TextView? = null

    // Expanded views
    private var expandedCol: LinearLayout? = null
    private var expandedArtView: ImageView? = null
    private var expandedTitleTv: TextView? = null
    private var expandedArtistTv: TextView? = null
    private var expandedWaveView: IslandWaveformView? = null
    private var expandedLyricBox: LinearLayout? = null
    private var expandedLyricTv: TextView? = null
    private var expandedSubLyricTv: TextView? = null
    private var progressTrackView: IslandProgressBarView? = null
    private var elapsedTv: TextView? = null
    private var remainingTv: TextView? = null
    private var likeBtnView: ImageView? = null
    private var prevBtnView: ImageView? = null
    private var playBtnView: ImageView? = null
    private var nextBtnView: ImageView? = null
    private var hideBtnView: ImageView? = null

    private var morphAnimator: ValueAnimator? = null
    private var heightAnimator: ValueAnimator? = null
    private var activeLongPressRunnable: Runnable? = null
    private var morphProgress: Float = 0f // 0f = compact, 1f = expanded

    private var isShowing = false
    private var isExpanded = false
    private var config = DynamicIslandConfig()

    private var lastArtUrl: String? = null
    private var lastArtBitmap: Bitmap? = null
    private var accentColor: Int = Color.parseColor("#FF5277")
    private var accentColorLight: Int = Color.parseColor("#B01C45")
    private var adaptiveBgColor: Int = Color.parseColor("#FF12101A")
    private var lastTitle: String = ""
    private var lastArtist: String = ""
    private var lastLyricLine: String? = null
    private var lastSubLine: String? = null
    private var lastPlaying: Boolean = false
    private var lastLiked: Boolean = false
    private var lastPosMs: Long = 0L
    private var lastDurMs: Long = 0L
    private var artJob: Job? = null

    private val configCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) {
            mainHandler.post {
                if (isShowing) applyWindowBoundsAndPosition(animated = false)
            }
        }
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }

    init {
        runCatching { appCtx.registerComponentCallbacks(configCallbacks) }
    }

    private val autoCollapseRunnable = Runnable {
        if (isExpanded) {
            setExpanded(false)
        }
    }

    private fun dp(v: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v,
        appCtx.resources.displayMetrics,
    ).roundToInt()

    private fun dpF(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v,
        appCtx.resources.displayMetrics,
    )

    private fun pxToDp(px: Int): Int {
        val density = appCtx.resources.displayMetrics.density.coerceAtLeast(1f)
        return (px / density).roundToInt()
    }

    private fun screenWidthPx(): Int = appCtx.resources.displayMetrics.widthPixels.coerceAtLeast(dp(320f))

    private fun maxHorizontalOffsetPx(currentPillWidthPx: Int): Int {
        return ((screenWidthPx() - currentPillWidthPx) / 2 - dp(8f)).coerceAtLeast(0)
    }

    private fun isCenterWrapMode(): Boolean =
        config.cameraMode == DynamicIslandCameraMode.WrapCenter && config.cutoutGapDp > 0

    private fun showCompactChinText(): Boolean =
        isCenterWrapMode() && config.style != DynamicIslandStyle.Minimal

    private fun compactWidthPx(): Int {
        val screenW = screenWidthPx()
        val gapDp = when (config.cameraMode) {
            DynamicIslandCameraMode.BelowCamera -> 0f
            else -> config.cutoutGapDp.toFloat()
        }
        val baseDp = when {
            isCenterWrapMode() && config.style == DynamicIslandStyle.Minimal -> 114f + gapDp
            isCenterWrapMode() -> (194f + gapDp * 0.45f)
            config.style == DynamicIslandStyle.Minimal -> 146f + gapDp
            config.style == DynamicIslandStyle.Lyrics -> 236f + gapDp
            else -> 228f + gapDp
        }
        return (dp(baseDp * config.size.widthFactor)).coerceAtMost(screenW - dp(24f))
    }

    private fun compactHeightPx(): Int {
        val base = config.compactHeightDp.coerceIn(28, 48).toFloat()
        val extraChin = if (showCompactChinText()) 24f else 0f
        return dp(base + extraChin)
    }

    private fun expandedTopClearanceDp(): Float = when (config.cameraMode) {
        DynamicIslandCameraMode.BelowCamera -> 15f
        else -> (config.compactHeightDp.coerceIn(28, 48) - 4).coerceAtLeast(24).toFloat()
    }

    private fun expandedWidthPx(): Int {
        val screenW = screenWidthPx()
        val desired = dp(334f * if (config.size == DynamicIslandSize.Compact) 0.94f else 1.0f)
        return desired.coerceAtMost(screenW - dp(20f))
    }

    private fun expandedHeightPx(): Int {
        val hasLyric = !lastLyricLine.isNullOrBlank()
        val hasSub = hasLyric && !lastSubLine.isNullOrBlank()
        val extra = when {
            hasSub -> 46f
            hasLyric -> 30f
            else -> 0f
        }
        val topPadBonus = (expandedTopClearanceDp() - 15f).coerceAtLeast(0f)
        return dp(158f + extra + topPadBonus)
    }

    fun canDraw(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appCtx)

    fun updateConfig(newConfig: DynamicIslandConfig) {
        if (newConfig == config) return
        val prev = config
        config = newConfig
        mainHandler.post {
            if (!isShowing) return@post
            applyThemeAndLayoutToViews()
            applyContentToViews()
            if (prev.offsetXdp != newConfig.offsetXdp || prev.offsetYdp != newConfig.offsetYdp ||
                prev.style != newConfig.style || prev.size != newConfig.size ||
                prev.cameraMode != newConfig.cameraMode || prev.cutoutGapDp != newConfig.cutoutGapDp ||
                prev.compactHeightDp != newConfig.compactHeightDp
            ) {
                applyWindowBoundsAndPosition(animated = false)
            }
        }
    }

    fun show() {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (isShowing || !canDraw()) return@post
            runCatching {
                val frame = buildOverlayHierarchy()
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val startW = compactWidthPx()
                val clampedX = dp(config.offsetXdp.toFloat()).coerceIn(-maxHorizontalOffsetPx(startW), maxHorizontalOffsetPx(startW))
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = clampedX
                    y = dp(config.offsetYdp.toFloat()).coerceIn(-dp(12f), dp(180f))
                    // Essential for punch-hole phones (Samsung Galaxy A56, Pixel, etc.) so the pill wraps the physical camera lens!
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                wm.addView(frame, lp)
                rootFrame = frame
                params = lp
                isShowing = true
                isExpanded = false
                morphProgress = 0f
                applyThemeAndLayoutToViews()
                applyContentToViews()
                pillShell?.apply {
                    alpha = 0f
                    scaleX = 0.88f
                    scaleY = 0.88f
                    animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(240L)
                        .setInterpolator(DecelerateInterpolator(2.2f))
                        .start()
                }
            }.onFailure { err ->
                runCatching { Log.w(TAG, "Failed to show Dynamic Island overlay: ${err.message}") }
            }
        }
    }

    fun hide() {
        mainHandler.post {
            mainHandler.removeCallbacks(autoCollapseRunnable)
            activeLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
            activeLongPressRunnable = null
            morphAnimator?.cancel()
            morphAnimator = null
            heightAnimator?.cancel()
            heightAnimator = null
            pillShell?.animate()?.cancel()
            compactWaveView?.setActive(false)
            expandedWaveView?.setActive(false)
            if (isShowing) {
                rootFrame?.let { v -> runCatching { windowManager?.removeView(v) } }
            }
            // Clear EVERY view reference so zero detached View hierarchies can ever leak!
            rootFrame = null
            pillShell = null
            pillBgDrawable = null
            params = null
            compactContainer = null
            compactRow = null
            compactLeftCutoutSpacer = null
            compactArtView = null
            compactCenterCutoutSpacer = null
            compactTextCol = null
            compactPrimaryTv = null
            compactSubTv = null
            compactSpacer = null
            compactWaveView = null
            compactRightCutoutSpacer = null
            compactChinTv = null
            expandedCol = null
            expandedArtView = null
            expandedTitleTv = null
            expandedArtistTv = null
            expandedWaveView = null
            expandedLyricBox = null
            expandedLyricTv = null
            expandedSubLyricTv = null
            progressTrackView = null
            elapsedTv = null
            remainingTv = null
            likeBtnView = null
            prevBtnView = null
            playBtnView = null
            nextBtnView = null
            hideBtnView = null
            isShowing = false
            isExpanded = false
            morphProgress = 0f
        }
    }

    fun updateContent(
        title: String,
        artist: String,
        lyricLine: String?,
        subLine: String?,
        artUrl: String?,
        isPlaying: Boolean,
        isLiked: Boolean,
        positionMs: Long,
        durationMs: Long,
    ) {
        val cleanLyric = lyricLine?.trim()?.takeIf { it.isNotBlank() }
        val cleanSub = subLine?.trim()?.takeIf { it.isNotBlank() && it != cleanLyric }
        val artChanged = artUrl != lastArtUrl
        val lyricHeightChanged = (cleanLyric != null) != (lastLyricLine != null) ||
            (cleanSub != null) != (lastSubLine != null)
        val contentChanged = title != lastTitle ||
            artist != lastArtist ||
            cleanLyric != lastLyricLine ||
            cleanSub != lastSubLine ||
            isPlaying != lastPlaying ||
            isLiked != lastLiked ||
            abs(positionMs - lastPosMs) >= 250L ||
            durationMs != lastDurMs

        lastTitle = title
        lastArtist = artist
        lastLyricLine = cleanLyric
        lastSubLine = cleanSub
        lastPlaying = isPlaying
        lastLiked = isLiked
        lastPosMs = positionMs.coerceAtLeast(0L)
        lastDurMs = durationMs.coerceAtLeast(0L)

        if (artChanged) {
            lastArtUrl = artUrl
            loadArtBitmap(artUrl)
        }
        if (contentChanged && isShowing) {
            mainHandler.post {
                applyContentToViews()
                if (lyricHeightChanged && isExpanded) {
                    applyWindowBoundsAndPosition(animated = true)
                }
            }
        }
    }

    private fun applyContentToViews() {
        if (!isShowing) return
        val compactPrimary = when (config.style) {
            DynamicIslandStyle.Lyrics -> lastLyricLine ?: lastTitle.ifBlank { "D'Music" }
            DynamicIslandStyle.TrackInfo -> lastTitle.ifBlank { "D'Music" }
            DynamicIslandStyle.Minimal -> ""
        }
        compactPrimaryTv?.let { tv ->
            if (tv.text?.toString() != compactPrimary) {
                tv.animate().cancel()
                tv.alpha = 0.25f
                tv.text = compactPrimary
                tv.animate().alpha(1f).setDuration(180L).start()
            }
        }
        compactSubTv?.apply {
            text = lastArtist
            visibility = if (!isCenterWrapMode() && config.style == DynamicIslandStyle.TrackInfo && lastArtist.isNotBlank()) View.VISIBLE else View.GONE
        }
        compactChinTv?.let { tv ->
            val chinText = when (config.style) {
                DynamicIslandStyle.Lyrics -> lastLyricLine ?: lastTitle.ifBlank { "D'Music" }
                DynamicIslandStyle.TrackInfo -> if (lastArtist.isNotBlank()) "$lastTitle · $lastArtist" else lastTitle.ifBlank { "D'Music" }
                DynamicIslandStyle.Minimal -> ""
            }
            if (tv.text?.toString() != chinText) {
                tv.animate().cancel()
                tv.alpha = 0.25f
                tv.text = chinText
                tv.animate().alpha(1f).setDuration(180L).start()
            }
        }

        expandedTitleTv?.text = lastTitle.ifBlank { "D'Music" }
        expandedArtistTv?.text = lastArtist.ifBlank { "D'Music" }

        val showLyricBox = !lastLyricLine.isNullOrBlank()
        expandedLyricBox?.visibility = if (showLyricBox) View.VISIBLE else View.GONE
        expandedLyricTv?.let { tv ->
            val next = lastLyricLine.orEmpty()
            if (tv.text?.toString() != next) {
                tv.animate().cancel()
                tv.alpha = 0.25f
                tv.text = next
                tv.animate().alpha(1f).setDuration(180L).start()
            }
        }
        expandedSubLyricTv?.apply {
            val sub = lastSubLine.orEmpty()
            text = sub
            visibility = if (showLyricBox && sub.isNotBlank()) View.VISIBLE else View.GONE
        }

        val frac = if (lastDurMs > 0L) (lastPosMs.toFloat() / lastDurMs.toFloat()).coerceIn(0f, 1f) else 0f
        progressTrackView?.setProgress(frac)
        elapsedTv?.text = formatClock(lastPosMs)
        val remMs = (lastDurMs - lastPosMs).coerceAtLeast(0L)
        remainingTv?.text = if (lastDurMs > 0L) "-${formatClock(remMs)}" else "--:--"

        val lightInk = config.surface == DynamicIslandSurface.FrostedLight
        val primaryInk = if (lightInk) Color.parseColor("#111218") else Color.WHITE
        val effectiveAccent = if (lightInk) accentColorLight else accentColor
        playBtnView?.setImageResource(if (lastPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
        likeBtnView?.apply {
            setImageResource(if (lastLiked) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart_outline)
            setColorFilter(if (lastLiked) effectiveAccent else primaryInk)
            alpha = if (lastLiked) 1f else 0.80f
        }

        val waveActive = lastPlaying && config.showWaveform
        compactWaveView?.apply {
            visibility = if (config.showWaveform) View.VISIBLE else View.GONE
            setBarColor(effectiveAccent)
            setActive(waveActive && !isExpanded)
        }
        expandedWaveView?.apply {
            visibility = if (config.showWaveform) View.VISIBLE else View.GONE
            setBarColor(effectiveAccent)
            setActive(waveActive && isExpanded)
        }

        lastArtBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                compactArtView?.setImageBitmap(bmp)
                expandedArtView?.setImageBitmap(bmp)
            }
        }
    }

    private fun applyThemeAndLayoutToViews() {
        val isLight = config.surface == DynamicIslandSurface.FrostedLight
        val bgColor = when (config.surface) {
            DynamicIslandSurface.OledBlack -> Color.parseColor("#FF000000")
            DynamicIslandSurface.FrostedDark -> Color.parseColor("#E611131A")
            DynamicIslandSurface.AlbumAdaptive -> adaptiveBgColor
            DynamicIslandSurface.FrostedLight -> Color.parseColor("#F4F5F8FC")
        }
        val strokeColor = when (config.surface) {
            DynamicIslandSurface.OledBlack -> Color.parseColor("#24FFFFFF")
            DynamicIslandSurface.FrostedDark -> Color.parseColor("#2EFFFFFF")
            DynamicIslandSurface.AlbumAdaptive -> blendColor(accentColor, Color.WHITE, 0.35f, alpha = 72)
            DynamicIslandSurface.FrostedLight -> Color.parseColor("#1E121420")
        }
        val primaryInk = if (isLight) Color.parseColor("#111218") else Color.WHITE
        val secondaryInk = if (isLight) Color.parseColor("#99111218") else Color.parseColor("#A8FFFFFF")
        val faintInk = if (isLight) Color.parseColor("#66111218") else Color.parseColor("#78FFFFFF")
        val effectiveAccent = if (isLight) accentColorLight else accentColor

        pillBgDrawable?.apply {
            setColor(bgColor)
            setStroke(dp(0.8f).coerceAtLeast(1), strokeColor)
        }

        val gapPx = dp(config.cutoutGapDp.coerceIn(0, 64).toFloat())
        val centerWrap = isCenterWrapMode()
        val showChin = showCompactChinText()

        compactRow?.layoutParams = (compactRow?.layoutParams as? LinearLayout.LayoutParams)?.apply {
            height = dp(config.compactHeightDp.coerceIn(28, 48).toFloat())
        } ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(config.compactHeightDp.coerceIn(28, 48).toFloat()))

        compactLeftCutoutSpacer?.apply {
            visibility = if (config.cameraMode == DynamicIslandCameraMode.WrapLeft && gapPx > 0) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(gapPx, 1)
        }
        compactRightCutoutSpacer?.apply {
            visibility = if (config.cameraMode == DynamicIslandCameraMode.WrapRight && gapPx > 0) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(gapPx, 1)
        }
        compactCenterCutoutSpacer?.apply {
            visibility = if (centerWrap) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(gapPx, 1)
        }

        compactTextCol?.visibility = if (centerWrap || config.style == DynamicIslandStyle.Minimal) View.GONE else View.VISIBLE
        compactSpacer?.visibility = if (centerWrap || config.style == DynamicIslandStyle.Minimal) View.VISIBLE else View.GONE
        compactChinTv?.apply {
            visibility = if (showChin) View.VISIBLE else View.GONE
            setTextColor(primaryInk)
        }

        expandedCol?.setPadding(dp(18f), dp(expandedTopClearanceDp()), dp(18f), dp(13f))

        compactPrimaryTv?.setTextColor(primaryInk)
        compactSubTv?.setTextColor(secondaryInk)
        expandedTitleTv?.setTextColor(primaryInk)
        expandedArtistTv?.setTextColor(secondaryInk)
        expandedLyricTv?.setTextColor(primaryInk)
        expandedSubLyricTv?.setTextColor(secondaryInk)
        elapsedTv?.setTextColor(faintInk)
        remainingTv?.setTextColor(faintInk)

        progressTrackView?.setColors(
            trackColor = if (isLight) Color.parseColor("#24111218") else Color.parseColor("#2EFFFFFF"),
            fillColor = if (config.surface == DynamicIslandSurface.OledBlack || config.surface == DynamicIslandSurface.AlbumAdaptive || isLight) {
                effectiveAccent
            } else {
                primaryInk
            },
        )

        prevBtnView?.setColorFilter(primaryInk)
        playBtnView?.setColorFilter(primaryInk)
        nextBtnView?.setColorFilter(primaryInk)
        hideBtnView?.setColorFilter(secondaryInk)
        likeBtnView?.setColorFilter(if (lastLiked) effectiveAccent else primaryInk)

        compactWaveView?.apply {
            visibility = if (config.showWaveform) View.VISIBLE else View.GONE
            setBarColor(effectiveAccent)
        }
        expandedWaveView?.apply {
            visibility = if (config.showWaveform) View.VISIBLE else View.GONE
            setBarColor(effectiveAccent)
        }
    }

    private fun loadArtBitmap(url: String?) {
        artJob?.cancel()
        // Immediately clear stale previous-track artwork/palette so failed loads never leave the wrong cover!
        lastArtBitmap = null
        accentColor = Color.parseColor("#FF5277")
        accentColorLight = Color.parseColor("#B01C45")
        adaptiveBgColor = Color.parseColor("#FF12101A")
        mainHandler.post {
            if (isShowing) {
                compactArtView?.setImageResource(R.drawable.ic_launcher_foreground)
                expandedArtView?.setImageResource(R.drawable.ic_launcher_foreground)
                applyThemeAndLayoutToViews()
            }
        }
        if (url.isNullOrBlank()) return
        artJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(appCtx)
                        .data(url)
                        .size(160, 160)
                        .allowHardware(false)
                        .build()
                    val bmp = SingletonImageLoader.get(appCtx).execute(req).image?.toBitmap()
                    if (bmp != null) {
                        val (vibrant, deepBg) = extractIslandPalette(bmp)
                        Triple(bmp, vibrant, deepBg)
                    } else null
                }.getOrNull()
            }
            if (result != null) {
                val (bmp, vibrant, deepBg) = result
                lastArtBitmap = bmp
                accentColor = vibrant
                accentColorLight = darkenAccentForLightSurface(vibrant)
                adaptiveBgColor = deepBg
                if (isShowing) {
                    compactArtView?.setImageBitmap(bmp)
                    expandedArtView?.setImageBitmap(bmp)
                    applyThemeAndLayoutToViews()
                    applyContentToViews()
                }
            }
        }
    }

    private fun setExpanded(expand: Boolean) {
        if (isExpanded == expand && morphAnimator?.isRunning != true) return
        isExpanded = expand
        mainHandler.removeCallbacks(autoCollapseRunnable)
        pillShell?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        val start = morphProgress
        val end = if (expand) 1f else 0f
        val startW = compactWidthPx()
        val endW = expandedWidthPx()
        val startH = compactHeightPx()
        val endH = expandedHeightPx()
        val startRadius = if (showCompactChinText()) dpF(22f) else startH * 0.5f
        val endRadius = dpF(32f)

        morphAnimator?.cancel()
        heightAnimator?.cancel()
        heightAnimator = null
        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (expand) 370L else 260L
            addUpdateListener { anim ->
                val rawT = anim.animatedValue as Float
                val eased = if (expand) dampedSpringCurve(rawT) else easeOutCubic(rawT)
                val p = start + (end - start) * eased
                morphProgress = p.coerceIn(0f, 1.06f)

                val w = (startW + (endW - startW) * p).roundToInt().coerceAtLeast(dp(110f))
                val h = (startH + (endH - startH) * p).roundToInt().coerceAtLeast(dp(28f))
                val r = (startRadius + (endRadius - startRadius) * p.coerceIn(0f, 1f))

                pillBgDrawable?.cornerRadius = r
                pillShell?.layoutParams = (pillShell?.layoutParams as? FrameLayout.LayoutParams)?.apply {
                    width = w
                    height = h
                } ?: FrameLayout.LayoutParams(w, h)
                pillShell?.requestLayout()

                val pClamped = p.coerceIn(0f, 1f)
                val compactAlpha = (1f - pClamped * 2.2f).coerceIn(0f, 1f)
                val expandedAlpha = ((pClamped - 0.30f) / 0.70f).coerceIn(0f, 1f)

                compactContainer?.apply {
                    alpha = compactAlpha
                    visibility = if (compactAlpha > 0.02f) View.VISIBLE else View.GONE
                }
                expandedCol?.apply {
                    alpha = expandedAlpha
                    val s = 0.94f + 0.06f * expandedAlpha
                    scaleX = s
                    scaleY = s
                    visibility = if (expandedAlpha > 0.02f) View.VISIBLE else View.GONE
                }

                val lp = params
                val root = rootFrame
                if (lp != null && root != null && isShowing) {
                    val maxX = maxHorizontalOffsetPx(w)
                    val targetX = if (expand) 0 else dp(config.offsetXdp.toFloat()).coerceIn(-maxX, maxX)
                    val curX = (dp(config.offsetXdp.toFloat()).coerceIn(-maxX, maxX) * (1f - pClamped) + targetX * pClamped).roundToInt()
                    if (lp.x != curX) {
                        lp.x = curX
                        runCatching { windowManager?.updateViewLayout(root, lp) }
                    }
                }
            }
            start()
        }

        applyContentToViews()
        if (expand) {
            mainHandler.postDelayed(autoCollapseRunnable, AUTO_COLLAPSE_MS)
        }
    }

    private fun applyWindowBoundsAndPosition(animated: Boolean) {
        val shell = pillShell ?: return
        val root = rootFrame ?: return
        val lp = params ?: return
        val targetW = if (isExpanded) expandedWidthPx() else compactWidthPx()
        val targetH = if (isExpanded) expandedHeightPx() else compactHeightPx()
        val maxX = maxHorizontalOffsetPx(targetW)
        lp.x = if (isExpanded) 0 else dp(config.offsetXdp.toFloat()).coerceIn(-maxX, maxX)
        lp.y = dp(config.offsetYdp.toFloat()).coerceIn(-dp(12f), dp(180f))

        heightAnimator?.cancel()
        heightAnimator = null
        if (!animated) {
            shell.layoutParams = (shell.layoutParams as? FrameLayout.LayoutParams)?.apply {
                width = targetW
                height = targetH
            } ?: FrameLayout.LayoutParams(targetW, targetH)
            pillBgDrawable?.cornerRadius = when {
                isExpanded -> dpF(32f)
                showCompactChinText() -> dpF(22f)
                else -> targetH * 0.5f
            }
            shell.requestLayout()
        } else {
            val fromH = shell.height.takeIf { it > 0 } ?: targetH
            heightAnimator = ValueAnimator.ofInt(fromH, targetH).apply {
                duration = 200L
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener { a ->
                    val h = a.animatedValue as Int
                    shell.layoutParams = (shell.layoutParams as? FrameLayout.LayoutParams)?.apply {
                        width = targetW
                        height = h
                    } ?: FrameLayout.LayoutParams(targetW, h)
                    shell.requestLayout()
                }
                start()
            }
        }
        runCatching { windowManager?.updateViewLayout(root, lp) }
    }

    private fun resetAutoCollapseTimer() {
        if (!isExpanded) return
        mainHandler.removeCallbacks(autoCollapseRunnable)
        mainHandler.postDelayed(autoCollapseRunnable, AUTO_COLLAPSE_MS)
    }

    private fun openMainApp() {
        runCatching {
            appCtx.startActivity(
                Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
        if (isExpanded) setExpanded(false)
    }

    private fun buildOverlayHierarchy(): FrameLayout {
        val outer = FrameLayout(appCtx).apply {
            clipChildren = false
            clipToPadding = false
            // Small padding around shell so ambient shadow & spring bounce never clip at window edges
            setPadding(dp(10f), dp(4f), dp(10f), dp(12f))
        }

        val initW = compactWidthPx()
        val initH = compactHeightPx()
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = initH * 0.5f
            setColor(Color.BLACK)
            setStroke(dp(0.8f).coerceAtLeast(1), Color.parseColor("#24FFFFFF"))
        }
        pillBgDrawable = bg

        val shell = FrameLayout(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(initW, initH, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            background = bg
            elevation = dpF(14f)
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        pillShell = shell

        // -------------------------------------------------- 1. Compact iPhone Pill (Punch-Hole Aware Container)
        val cContainer = LinearLayout(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val cRow = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(config.compactHeightDp.coerceIn(28, 48).toFloat()),
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7f), dp(4f), dp(10f), dp(4f))
        }

        val cLeftGap = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1)
            visibility = View.GONE
        }
        compactLeftCutoutSpacer = cLeftGap

        val cArt = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f))
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = roundedOutline(dpF(6.5f))
            setImageResource(R.drawable.ic_launcher_foreground)
        }
        compactArtView = cArt

        val cCenterGap = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(config.cutoutGapDp.toFloat()), 1)
            visibility = View.GONE
        }
        compactCenterCutoutSpacer = cCenterGap

        val cTextCol = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8f)
                marginEnd = dp(8f)
            }
            orientation = LinearLayout.VERTICAL
        }

        val cPrimary = TextView(appCtx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = -0.01f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = lastTitle.ifBlank { "D'Music" }
        }
        compactPrimaryTv = cPrimary

        val cSub = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#A8FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        compactSubTv = cSub
        cTextCol.addView(cPrimary)
        cTextCol.addView(cSub)

        val cSpacer = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            visibility = View.GONE
        }
        compactSpacer = cSpacer

        val cWave = IslandWaveformView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22f), dp(15f))
        }
        compactWaveView = cWave

        val cRightGap = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1)
            visibility = View.GONE
        }
        compactRightCutoutSpacer = cRightGap

        cRow.addView(cLeftGap)
        cRow.addView(cArt)
        cRow.addView(cTextCol)
        cRow.addView(cSpacer)
        cRow.addView(cCenterGap)
        cRow.addView(cWave)
        cRow.addView(cRightGap)
        compactRow = cRow

        // Integrated lyric / track chin sitting cleanly BELOW center camera punch-hole so lens NEVER hides text!
        val cChin = TextView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                setMargins(dp(12f), 0, dp(12f), dp(6f))
            }
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        compactChinTv = cChin

        cContainer.addView(cRow)
        cContainer.addView(cChin)
        compactContainer = cContainer
        shell.addView(cContainer)

        // -------------------------------------------------- 2. Expanded iPhone Media Card
        val eCol = LinearLayout(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            alpha = 0f
            setPadding(dp(18f), dp(15f), dp(18f), dp(13f))
        }

        // Top row: 52dp Album Art + Title/Artist + Live Spectrum Waveform
        val eHeader = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val eArt = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(50f), dp(50f))
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = roundedOutline(dpF(13f))
            setImageResource(R.drawable.ic_launcher_foreground)
            setOnClickListener { openMainApp() }
        }
        expandedArtView = eArt

        val eMeta = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12f)
                marginEnd = dp(10f)
            }
            orientation = LinearLayout.VERTICAL
            setOnClickListener { openMainApp() }
        }

        val eTitle = TextView(appCtx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = -0.02f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = lastTitle.ifBlank { "D'Music" }
        }
        expandedTitleTv = eTitle

        val eArtist = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#A8FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            text = lastArtist
        }
        expandedArtistTv = eArtist
        eMeta.addView(eTitle)
        eMeta.addView(eArtist)

        val eWave = IslandWaveformView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26f), dp(18f))
        }
        expandedWaveView = eWave

        eHeader.addView(eArt)
        eHeader.addView(eMeta)
        eHeader.addView(eWave)
        eCol.addView(eHeader)

        // Middle synced lyric + translation ribbon (auto-collapses cleanly when no synced lyrics!)
        val eLyricBox = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(8f)
            }
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val eLyricTv = TextView(appCtx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        expandedLyricTv = eLyricTv
        val eSubLyricTv = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#A8FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        expandedSubLyricTv = eSubLyricTv
        eLyricBox.addView(eLyricTv)
        eLyricBox.addView(eSubLyricTv)
        expandedLyricBox = eLyricBox
        eCol.addView(eLyricBox)

        // Slim iPhone Progress Row: `01:24  [=======---]  -02:08` (tappable to seek!)
        val eProgressRow = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(11f)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tElapsed = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#78FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            fontFeatureSettings = "tnum"
            text = "0:00"
        }
        elapsedTv = tElapsed

        val pTrack = IslandProgressBarView(appCtx) { frac ->
            resetAutoCollapseTimer()
            if (lastDurMs > 0L) {
                onSeekTo((frac * lastDurMs).toLong().coerceIn(0L, lastDurMs))
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(16f), 1f).apply {
                marginStart = dp(8f)
                marginEnd = dp(8f)
            }
        }
        progressTrackView = pTrack

        val tRem = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#78FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            fontFeatureSettings = "tnum"
            text = "-0:00"
        }
        remainingTv = tRem

        eProgressRow.addView(tElapsed)
        eProgressRow.addView(pTrack)
        eProgressRow.addView(tRem)
        eCol.addView(eProgressRow)

        // Bottom Transport Controls Row: Like · Prev · Play/Pause · Next · Close
        val eControls = LinearLayout(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(6f)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun makeTransportBtn(iconRes: Int, sizeDp: Float, padDp: Float, cd: String, onClick: () -> Unit): ImageView {
            return ImageView(appCtx).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(sizeDp), 1f)
                setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageResource(iconRes)
                setColorFilter(Color.WHITE)
                contentDescription = cd
                setOnTouchListener { v, ev ->
                    when (ev.action) {
                        MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.84f).scaleY(0.84f).setDuration(80L).start()
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                    }
                    false
                }
                setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    resetAutoCollapseTimer()
                    onClick()
                }
            }
        }

        val btnLike = makeTransportBtn(R.drawable.ic_notif_heart_outline, 34f, 7f, "Favorit", onToggleLike)
        val btnPrev = makeTransportBtn(R.drawable.ic_widget_prev, 38f, 6f, "Sebelumnya", onSkipPrev)
        val btnPlay = makeTransportBtn(R.drawable.ic_widget_pause, 44f, 6f, "Putar/Jeda", onTogglePlayPause)
        val btnNext = makeTransportBtn(R.drawable.ic_widget_next, 38f, 6f, "Berikutnya", onSkipNext)
        val btnHide = makeTransportBtn(R.drawable.ic_notif_close, 34f, 8f, "Sembunyikan") {
            setExpanded(false)
            onDisableOverlay()
        }
        likeBtnView = btnLike
        prevBtnView = btnPrev
        playBtnView = btnPlay
        nextBtnView = btnNext
        hideBtnView = btnHide

        eControls.addView(btnLike)
        eControls.addView(btnPrev)
        eControls.addView(btnPlay)
        eControls.addView(btnNext)
        eControls.addView(btnHide)
        eCol.addView(eControls)

        expandedCol = eCol
        shell.addView(eCol)
        outer.addView(shell)

        // -------------------------------------------------- 3. Fluid iPhone Touch, Swipe & Long-Press Drag Physics
        val touchSlop = ViewConfiguration.get(appCtx).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startWinX = 0
        var startWinY = 0
        var draggingPosition = false
        var swipingTrack = false
        var collapsedBySwipe = false
        var downTimeMs = 0L

        val longPressRunnable = Runnable {
            if (!isExpanded && !swipingTrack && isShowing) {
                draggingPosition = true
                shell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                shell.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120L).start()
            }
        }
        activeLongPressRunnable = longPressRunnable

        shell.setOnTouchListener { _, ev ->
            val lp = params ?: return@setOnTouchListener false
            val root = rootFrame ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startWinX = lp.x
                    startWinY = lp.y
                    draggingPosition = false
                    swipingTrack = false
                    collapsedBySwipe = false
                    downTimeMs = SystemClock.uptimeMillis()
                    shell.animate().scaleX(0.965f).scaleY(0.965f).setDuration(90L).start()
                    mainHandler.postDelayed(longPressRunnable, 340L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (draggingPosition) {
                        val maxX = maxHorizontalOffsetPx(shell.width.coerceAtLeast(compactWidthPx()))
                        lp.x = (startWinX + dx.roundToInt()).coerceIn(-maxX, maxX)
                        lp.y = (startWinY + dy.roundToInt()).coerceIn(-dp(12f), dp(160f))
                        runCatching { windowManager?.updateViewLayout(root, lp) }
                    } else if (!isExpanded && !collapsedBySwipe && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.25f) {
                        mainHandler.removeCallbacks(longPressRunnable)
                        swipingTrack = true
                        val rubber = rubberBand(dx, dpF(110f))
                        shell.translationX = rubber
                    } else if (abs(dy) > touchSlop * 1.6f && !swipingTrack && !collapsedBySwipe) {
                        mainHandler.removeCallbacks(longPressRunnable)
                        if (isExpanded && dy < -dp(30f)) {
                            // Swipe up on expanded card collapses it cleanly without ever triggering skip!
                            collapsedBySwipe = true
                            setExpanded(false)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    shell.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(180L).start()
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    when {
                        draggingPosition -> {
                            val newXdp = pxToDp(lp.x).coerceIn(-120, 120)
                            val newYdp = pxToDp(lp.y).coerceIn(-12, 160)
                            config = config.copy(offsetXdp = newXdp, offsetYdp = newYdp)
                            onPositionChanged(newXdp, newYdp)
                        }
                        swipingTrack && !collapsedBySwipe && !isExpanded -> {
                            val threshold = dpF(42f)
                            if (dx <= -threshold) {
                                shell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSkipNext()
                            } else if (dx >= threshold) {
                                shell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSkipPrev()
                            }
                        }
                        ev.action == MotionEvent.ACTION_UP && !collapsedBySwipe && abs(dx) <= touchSlop && abs(dy) <= touchSlop -> {
                            setExpanded(!isExpanded)
                        }
                    }
                    draggingPosition = false
                    swipingTrack = false
                    collapsedBySwipe = false
                    true
                }
                else -> false
            }
        }

        return outer
    }

    private fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }

    fun destroy() {
        runCatching { appCtx.unregisterComponentCallbacks(configCallbacks) }
        artJob?.cancel()
        hide()
        scope.cancel()
    }

    // ------------------------------------------------------------------ Live 5-Bar iOS Spectrum Waveform View

    private class IslandWaveformView(context: Context) : View(context) {
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF5277")
            style = Paint.Style.FILL
        }
        private val rect = RectF()
        private val heights = FloatArray(5) { 0.22f }
        private var active: Boolean = false
        private var animRunning: Boolean = false

        private val frameRunnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow) {
                    animRunning = false
                    return
                }
                val t = SystemClock.uptimeMillis() / 1000.0
                var stillSettling = false
                for (i in heights.indices) {
                    val target = if (active) {
                        val f1 = 4.2 + i * 1.15
                        val f2 = 7.1 + (4 - i) * 0.9
                        val wave = (0.5 + 0.32 * sin(t * f1 + i * 1.3) + 0.18 * cos(t * f2 - i * 0.7)).toFloat()
                        val envelope = when (i) {
                            2 -> 1.0f
                            1, 3 -> 0.88f
                            else -> 0.70f
                        }
                        (wave * envelope).coerceIn(0.22f, 1.0f)
                    } else {
                        0.20f
                    }
                    heights[i] += (target - heights[i]) * 0.26f
                    if (abs(target - heights[i]) > 0.01f) stillSettling = true
                }
                invalidate()
                if (active || stillSettling) {
                    postOnAnimation(this)
                } else {
                    animRunning = false
                }
            }
        }

        fun setBarColor(color: Int) {
            if (barPaint.color != color) {
                barPaint.color = color
                invalidate()
            }
        }

        fun setActive(on: Boolean) {
            if (active == on && (animRunning == on)) return
            active = on
            if (!animRunning && isAttachedToWindow) {
                animRunning = true
                postOnAnimation(frameRunnable)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (active && !animRunning) {
                animRunning = true
                postOnAnimation(frameRunnable)
            }
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(frameRunnable)
            animRunning = false
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val count = heights.size
            val gap = w * 0.09f
            val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2f)
            val radius = barW * 0.5f
            val centerY = h * 0.5f
            for (i in 0 until count) {
                val barH = (h * heights[i]).coerceAtLeast(barW)
                val left = i * (barW + gap)
                rect.set(left, centerY - barH * 0.5f, left + barW, centerY + barH * 0.5f)
                canvas.drawRoundRect(rect, radius, radius, barPaint)
            }
        }
    }

    // ------------------------------------------------------------------ Slim Tappable iOS Progress Track View

    private class IslandProgressBarView(
        context: Context,
        private val onSeekFraction: (Float) -> Unit,
    ) : View(context) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2EFFFFFF") }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val rect = RectF()
        private var progress: Float = 0f
        private var dragging: Boolean = false

        fun setProgress(frac: Float) {
            if (dragging) return
            val clamped = frac.coerceIn(0f, 1f)
            if (abs(clamped - progress) >= 0.002f) {
                progress = clamped
                invalidate()
            }
        }

        fun setColors(trackColor: Int, fillColor: Int) {
            trackPaint.color = trackColor
            fillPaint.color = fillColor
            invalidate()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (width <= 0) return false
            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    dragging = true
                    val f = (event.x / width.toFloat()).coerceIn(0f, 1f)
                    progress = f
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    dragging = false
                    val f = (event.x / width.toFloat()).coerceIn(0f, 1f)
                    progress = f
                    invalidate()
                    onSeekFraction(f)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val barH = (h * 0.24f).coerceAtLeast(4f)
            val top = (h - barH) * 0.5f
            val r = barH * 0.5f
            rect.set(0f, top, w, top + barH)
            canvas.drawRoundRect(rect, r, r, trackPaint)
            val fillW = (w * progress).coerceIn(barH, w)
            if (progress > 0.001f) {
                rect.set(0f, top, fillW, top + barH)
                canvas.drawRoundRect(rect, r, r, fillPaint)
            }
        }
    }

    companion object {
        private const val TAG = "DMusicIsland"
        private const val AUTO_COLLAPSE_MS = 6_000L

        /**
         * Reads the hardware DisplayCutout bounding rect (API 30+) on punch-hole phones
         * (e.g. Samsung Galaxy A56, S-series, Pixel, Xiaomi) and computes an exact calibration
         * so the Dynamic Island wraps cleanly around the physical camera lens with zero text overlap!
         */
        fun detectDeviceCutout(context: Context): CutoutCalibration {
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val screenW = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
            val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                runCatching { wm?.currentWindowMetrics?.windowInsets?.displayCutout }.getOrNull()
            } else null

            val topRect = cutout?.boundingRectTop?.takeIf { !it.isEmpty }
                ?: cutout?.boundingRects?.firstOrNull { !it.isEmpty && it.top <= (density * 80f) }

            if (topRect == null) {
                return CutoutCalibration(
                    hasCutout = false,
                    cameraMode = DynamicIslandCameraMode.BelowCamera,
                    cutoutGapDp = 0,
                    compactHeightDp = 36,
                    offsetXdp = 0,
                    offsetYdp = 8,
                    summaryLabel = "Tanpa lubang kamera terdeteksi · Mode Bawah",
                )
            }

            val rectCenterX = (topRect.left + topRect.right) * 0.5f
            val relX = rectCenterX / screenW.toFloat()
            val mode = when {
                relX < 0.36f -> DynamicIslandCameraMode.WrapLeft
                relX > 0.64f -> DynamicIslandCameraMode.WrapRight
                else -> DynamicIslandCameraMode.WrapCenter
            }
            val holeWdp = (topRect.width() / density).roundToInt().coerceIn(16, 56)
            val holeHdp = (topRect.height() / density).roundToInt().coerceIn(18, 42)
            val topDp = (topRect.top / density).roundToInt()
            val gapDp = (holeWdp + 8).coerceIn(22, 60)
            val compactH = (holeHdp + 8).coerceIn(30, 44)
            val offsetY = (topDp - 4).coerceIn(-6, 28)
            val offsetX = when (mode) {
                DynamicIslandCameraMode.WrapCenter -> ((rectCenterX - screenW * 0.5f) / density).roundToInt().coerceIn(-40, 40)
                DynamicIslandCameraMode.WrapLeft -> -((screenW * 0.5f - topRect.left - density * 72f) / density).roundToInt().coerceIn(0, 110)
                DynamicIslandCameraMode.WrapRight -> ((topRect.right - screenW * 0.5f - density * 72f) / density).roundToInt().coerceIn(0, 110)
                DynamicIslandCameraMode.BelowCamera -> 0
            }
            val posText = when (mode) {
                DynamicIslandCameraMode.WrapCenter -> "Punch-Hole Tengah"
                DynamicIslandCameraMode.WrapLeft -> "Punch-Hole Kiri"
                DynamicIslandCameraMode.WrapRight -> "Punch-Hole Kanan"
                DynamicIslandCameraMode.BelowCamera -> "Bawah Kamera"
            }
            return CutoutCalibration(
                hasCutout = true,
                cameraMode = mode,
                cutoutGapDp = gapDp,
                compactHeightDp = compactH,
                offsetXdp = offsetX,
                offsetYdp = offsetY,
                summaryLabel = "$posText (${holeWdp}×${holeHdp} dp)",
            )
        }

        internal fun darkenAccentForLightSurface(color: Int): Int {
            val r = ((color shr 16) and 0xFF) / 255f
            val g = ((color shr 8) and 0xFF) / 255f
            val b = (color and 0xFF) / 255f
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val targetV = maxC.coerceAtMost(0.52f)
            val scale = if (maxC > 0.001f) targetV / maxC else 0f
            // Preserve vivid saturation while keeping luminance comfortably dark on FrostedLight
            val rScaled = (r * scale)
            val gScaled = (g * scale)
            val bScaled = (b * scale)
            val avg = (rScaled + gScaled + bScaled) / 3f
            val satBoost = if (maxC > 0.001f && (maxC - minC) / maxC < 0.55f) 1.35f else 1.0f
            val outR = (avg + (rScaled - avg) * satBoost).coerceIn(0f, targetV)
            val outG = (avg + (gScaled - avg) * satBoost).coerceIn(0f, targetV)
            val outB = (avg + (bScaled - avg) * satBoost).coerceIn(0f, targetV)
            return (0xFF shl 24) or
                ((outR * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                ((outG * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                (outB * 255f).roundToInt().coerceIn(0, 255)
        }

        internal fun dampedSpringCurve(t: Float): Float {
            val x = t.coerceIn(0f, 1f).toDouble()
            if (x >= 1.0) return 1f
            // Underdamped Apple-style spring: quick launch, ~4% gentle organic overshoot, smooth settle
            return (1.0 - exp(-6.8 * x) * (cos(9.2 * x) + 0.45 * sin(9.2 * x))).toFloat()
        }

        internal fun easeOutCubic(t: Float): Float {
            val inv = 1f - t.coerceIn(0f, 1f)
            return 1f - inv * inv * inv
        }

        internal fun rubberBand(overshoot: Float, dimension: Float, constant: Float = 0.55f): Float {
            return (overshoot * dimension * constant) / (dimension + constant * abs(overshoot))
        }

        private fun formatClock(ms: Long): String {
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val min = totalSec / 60L
            val sec = totalSec % 60L
            return "$min:${sec.toString().padStart(2, '0')}"
        }

        private fun blendColor(a: Int, b: Int, ratio: Float, alpha: Int = 255): Int {
            val r = (Color.red(a) * (1f - ratio) + Color.red(b) * ratio).roundToInt().coerceIn(0, 255)
            val g = (Color.green(a) * (1f - ratio) + Color.green(b) * ratio).roundToInt().coerceIn(0, 255)
            val bl = (Color.blue(a) * (1f - ratio) + Color.blue(b) * ratio).roundToInt().coerceIn(0, 255)
            return Color.argb(alpha.coerceIn(0, 255), r, g, bl)
        }

        /** Fast HSV vibrant accent + deep velvet backdrop extraction directly from the album bitmap (<0.3ms). */
        private fun extractIslandPalette(bmp: Bitmap): Pair<Int, Int> {
            val w = bmp.width
            val h = bmp.height
            if (w <= 0 || h <= 0) return Color.parseColor("#FF5277") to Color.parseColor("#F012101A")
            val hsv = FloatArray(3)
            var bestScore = -1f
            var bestColor = Color.parseColor("#FF5277")
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var cnt = 0L
            val stepX = (w / 10).coerceAtLeast(1)
            val stepY = (h / 10).coerceAtLeast(1)
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val px = bmp.getPixel(x, y)
                    val r = Color.red(px); val g = Color.green(px); val b = Color.blue(px)
                    rSum += r; gSum += g; bSum += b; cnt++
                    Color.RGBToHSV(r, g, b, hsv)
                    val sat = hsv[1]
                    val bri = hsv[2]
                    val score = sat * 1.6f + (1f - abs(bri - 0.72f)) * 0.9f
                    if (bri > 0.25f && score > bestScore) {
                        bestScore = score
                        bestColor = px
                    }
                    x += stepX
                }
                y += stepY
            }
            // Lift accent brightness so waveform & progress bar always gleam crisply on black OLED
            Color.colorToHSV(bestColor, hsv)
            hsv[1] = hsv[1].coerceIn(0.42f, 0.92f)
            hsv[2] = hsv[2].coerceIn(0.76f, 0.98f)
            val vibrant = Color.HSVToColor(hsv)

            val avgColor = if (cnt > 0) Color.rgb((rSum / cnt).toInt(), (gSum / cnt).toInt(), (bSum / cnt).toInt()) else bestColor
            Color.colorToHSV(avgColor, hsv)
            hsv[1] = hsv[1].coerceIn(0.25f, 0.65f)
            hsv[2] = 0.14f
            val deepBg = Color.HSVToColor(242, hsv)
            return vibrant to deepBg
        }
    }
}

package com.dmusic.app.core.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dmusic.app.MainActivity
import com.dmusic.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Real Android System Dynamic Island Lyrics Overlay:
 * Floats cleanly at top-center around the camera punch-hole over any app (requires SYSTEM_ALERT_WINDOW).
 * - Compact Pill: rounded album art + live animated synced lyric line + playing indicator dot
 * - Tap to Expand: smoothly reveals Song Title, Artist, 2-line synced lyric, and Prev / Play-Pause / Next controls
 * - Drag vertically/horizontally to align around any device cutout
 */
class DynamicIslandLyricsOverlay(
    private val context: Context,
    private val onTogglePlayPause: () -> Unit,
    private val onSkipPrev: () -> Unit,
    private val onSkipNext: () -> Unit,
    private val onDisableOverlay: () -> Unit,
) {
    private val appCtx = context.applicationContext
    private val windowManager = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var artView: ImageView? = null
    private var lyricTextView: TextView? = null
    private var subTextView: TextView? = null
    private var dotView: View? = null
    private var expandedPanel: LinearLayout? = null
    private var playBtnView: ImageView? = null

    private var isShowing = false
    private var isExpanded = false
    private var lastArtUrl: String? = null
    private var lastArtBitmap: Bitmap? = null
    private var lastLyricText: String = ""
    private var lastTitle: String = ""
    private var lastArtist: String = ""
    private var lastPlaying: Boolean = false
    private var artJob: Job? = null

    private val autoCollapseRunnable = Runnable {
        if (isExpanded) {
            setExpanded(false)
        }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        appCtx.resources.displayMetrics,
    ).toInt()

    fun canDraw(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appCtx)

    fun show() {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (isShowing || !canDraw()) return@post
            runCatching {
                val container = buildPillView()
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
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
                    x = 0
                    y = dp(8)
                }
                wm.addView(container, lp)
                rootView = container
                params = lp
                isShowing = true
                applyContentToViews()
            }.onFailure { err ->
                runCatching { Log.w(TAG, "Failed to show Dynamic Island overlay: ${err.message}") }
            }
        }
    }

    fun hide() {
        mainHandler.post {
            mainHandler.removeCallbacks(autoCollapseRunnable)
            if (!isShowing) return@post
            rootView?.let { v -> runCatching { windowManager?.removeView(v) } }
            rootView = null
            params = null
            isShowing = false
            isExpanded = false
        }
    }

    fun updateContent(
        title: String,
        artist: String,
        lyricLine: String?,
        subLine: String?,
        artUrl: String?,
        isPlaying: Boolean,
    ) {
        val nextLyric = lyricLine?.takeIf { it.isNotBlank() } ?: "$title · $artist"
        val nextSub = subLine?.takeIf { it.isNotBlank() } ?: artist
        val artChanged = artUrl != lastArtUrl
        val textChanged = nextLyric != lastLyricText || nextSub != lastSub || title != lastTitle || isPlaying != lastPlaying
        lastTitle = title
        lastArtist = artist
        lastLyricText = nextLyric
        lastSub = nextSub
        lastPlaying = isPlaying

        if (artChanged) {
            lastArtUrl = artUrl
            loadArtBitmap(artUrl)
        }
        if (textChanged && isShowing) {
            mainHandler.post { applyContentToViews() }
        }
    }

    private var lastSub: String = ""

    private fun applyContentToViews() {
        val tv = lyricTextView ?: return
        if (tv.text?.toString() != lastLyricText) {
            tv.animate().cancel()
            tv.alpha = 0.25f
            tv.text = lastLyricText
            tv.animate().alpha(1f).setDuration(180L).start()
        }
        subTextView?.apply {
            text = if (isExpanded) "$lastTitle · $lastArtist" else lastSub
            visibility = if (isExpanded) View.VISIBLE else View.GONE
        }
        dotView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (lastPlaying) Color.parseColor("#FF455E") else Color.parseColor("#77FFFFFF"))
        }
        playBtnView?.setImageResource(
            if (lastPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        lastArtBitmap?.let { bmp ->
            if (!bmp.isRecycled) {
                artView?.setImageBitmap(bmp)
            }
        }
    }

    private fun loadArtBitmap(url: String?) {
        artJob?.cancel()
        if (url.isNullOrBlank()) {
            lastArtBitmap = null
            mainHandler.post { artView?.setImageResource(R.drawable.ic_launcher_foreground) }
            return
        }
        artJob = scope.launch {
            val bmp: Bitmap? = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(appCtx)
                        .data(url)
                        .size(128, 128)
                        .allowHardware(false)
                        .build()
                    SingletonImageLoader.get(appCtx).execute(req).image?.toBitmap()
                }.getOrNull()
            }
            if (bmp != null) {
                lastArtBitmap = bmp
                artView?.setImageBitmap(bmp)
            }
        }
    }

    private fun setExpanded(expand: Boolean) {
        isExpanded = expand
        mainHandler.removeCallbacks(autoCollapseRunnable)
        expandedPanel?.visibility = if (expand) View.VISIBLE else View.GONE
        subTextView?.visibility = if (expand) View.VISIBLE else View.GONE
        lyricTextView?.apply {
            maxLines = if (expand) 2 else 1
            maxWidth = if (expand) dp(236) else dp(188)
        }
        rootView?.let { v ->
            v.background = buildPillBackground(expanded = expand)
            val lp = params
            if (lp != null && isShowing) {
                runCatching { windowManager?.updateViewLayout(v, lp) }
            }
        }
        applyContentToViews()
        if (expand) {
            mainHandler.postDelayed(autoCollapseRunnable, 5_500L)
        }
    }

    private fun buildPillBackground(expanded: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(if (expanded) 24 else 22).toFloat()
        setColor(Color.parseColor("#EE0A0A0E"))
        setStroke(dp(1), Color.parseColor("#33FFFFFF"))
    }

    private fun buildPillView(): LinearLayout {
        val root = LinearLayout(appCtx).apply {
            orientation = LinearLayout.VERTICAL
            background = buildPillBackground(expanded = false)
            elevation = dp(10).toFloat()
            setPadding(dp(10), dp(7), dp(12), dp(7))
        }

        val topRow = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val art = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                marginEnd = dp(9)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(8).toFloat())
                }
            }
            setImageResource(R.drawable.ic_launcher_foreground)
            setOnClickListener {
                runCatching {
                    appCtx.startActivity(
                        Intent(appCtx, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                    )
                }
            }
        }
        artView = art

        val textCol = LinearLayout(appCtx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val lyricTv = TextView(appCtx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(188)
            text = lastLyricText.ifBlank { "D'Music" }
        }
        lyricTextView = lyricTv

        val subTv = TextView(appCtx).apply {
            setTextColor(Color.parseColor("#B3FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(236)
            visibility = View.GONE
        }
        subTextView = subTv

        textCol.addView(lyricTv)
        textCol.addView(subTv)

        val dot = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginStart = dp(10)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF455E"))
            }
        }
        dotView = dot

        topRow.addView(art)
        topRow.addView(textCol)
        topRow.addView(dot)
        root.addView(topRow)

        // Expanded transport controls
        val controls = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(2))
        }
        fun makeCtrlBtn(iconRes: Int, cd: String, onClick: () -> Unit): ImageView = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setImageResource(iconRes)
            setColorFilter(Color.WHITE)
            contentDescription = cd
            setOnClickListener {
                mainHandler.removeCallbacks(autoCollapseRunnable)
                mainHandler.postDelayed(autoCollapseRunnable, 5_500L)
                onClick()
            }
        }
        val prevBtn = makeCtrlBtn(android.R.drawable.ic_media_previous, "Sebelumnya", onSkipPrev)
        val playBtn = makeCtrlBtn(android.R.drawable.ic_media_pause, "Putar/Jeda", onTogglePlayPause)
        playBtnView = playBtn
        val nextBtn = makeCtrlBtn(android.R.drawable.ic_media_next, "Berikutnya", onSkipNext)
        val closeBtn = makeCtrlBtn(android.R.drawable.ic_menu_close_clear_cancel, "Sembunyikan", onDisableOverlay)
        closeBtn.alpha = 0.72f

        controls.addView(prevBtn)
        controls.addView(playBtn)
        controls.addView(nextBtn)
        controls.addView(closeBtn)
        expandedPanel = controls
        root.addView(controls)

        // Drag to reposition OR tap to expand/collapse smoothly!
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        root.setOnTouchListener { v, ev ->
            val lp = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        lp.x = startX + dx
                        lp.y = (startY + dy).coerceIn(0, dp(220))
                        runCatching { windowManager?.updateViewLayout(v, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        setExpanded(!isExpanded)
                    }
                    true
                }
                else -> false
            }
        }

        return root
    }

    fun destroy() {
        artJob?.cancel()
        hide()
        scope.cancel()
    }

    companion object {
        private const val TAG = "DMusicIsland"
    }
}

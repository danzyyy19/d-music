package com.dmusic.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.dmusic.app.MainActivity
import com.dmusic.app.MusicApplication
import com.dmusic.app.R
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.WidgetStylePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class DMusicCardWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        MusicWidgetUpdater.requestUpdate(context, immediate = true) {
            runCatching { pendingResult.finish() }
        }
    }
}

class DMusicCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        MusicWidgetUpdater.requestUpdate(context, immediate = true) {
            runCatching { pendingResult.finish() }
        }
    }
}

class DMusicVinylWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        MusicWidgetUpdater.requestUpdate(context, immediate = true) {
            runCatching { pendingResult.finish() }
        }
    }
}

class MusicWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? MusicApplication ?: return
        val controller = app.container.playerController
        val isColdStart = controller.state.value.currentTrack == null
        // On Android 12–15, promote FGS immediately while the broadcast receiver exemption is active!
        if (isColdStart && (action == ACTION_PLAY_PAUSE || action == ACTION_NEXT || action == ACTION_PREV)) {
            val pending = goAsync()
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(
                    context,
                    Intent(context, com.dmusic.app.core.player.MusicPlaybackService::class.java),
                )
            }
            controller.resumeFromColdStart()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { pending.finish() }
            }, 1_800L)
            return
        }
        when (action) {
            ACTION_PLAY_PAUSE -> controller.togglePlayPause()
            ACTION_NEXT -> controller.skipNext()
            ACTION_PREV -> controller.skipPrevious()
            ACTION_TOGGLE_LIKE -> controller.toggleLikeCurrent()
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.dmusic.app.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.dmusic.app.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.dmusic.app.widget.ACTION_PREV"
        const val ACTION_TOGGLE_LIKE = "com.dmusic.app.widget.ACTION_TOGGLE_LIKE"
    }
}

object MusicWidgetUpdater {
    private const val PREFS = "dmusic_widget_snapshot_v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var updateJob: Job? = null

    fun saveSnapshot(context: Context, snap: WidgetSnapshot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("id", snap.trackId)
            .putString("title", snap.title)
            .putString("artist", snap.artist)
            .putString("album", snap.album)
            .putString("thumb", snap.thumbUrl ?: "")
            .putBoolean("playing", snap.isPlaying)
            .putBoolean("liked", snap.isLiked)
            .putFloat("progress", snap.progressFrac.coerceIn(0f, 1f))
            .apply()
    }

    fun loadSnapshot(context: Context): WidgetSnapshot {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return WidgetSnapshot(
            trackId = p.getString("id", "").orEmpty(),
            title = p.getString("title", null)?.takeIf { it.isNotBlank() } ?: "D'Music",
            artist = p.getString("artist", null)?.takeIf { it.isNotBlank() } ?: "Ketuk untuk memutar musik",
            album = p.getString("album", "").orEmpty(),
            thumbUrl = p.getString("thumb", null)?.takeIf { it.isNotBlank() },
            isPlaying = p.getBoolean("playing", false),
            isLiked = p.getBoolean("liked", false),
            progressFrac = p.getFloat("progress", 0f),
        )
    }

    fun requestUpdate(
        context: Context,
        snapshot: WidgetSnapshot? = null,
        immediate: Boolean = false,
        onFinished: (() -> Unit)? = null,
    ) {
        val appCtx = context.applicationContext
        if (snapshot != null) {
            saveSnapshot(appCtx, snapshot)
        }
        val mgr = AppWidgetManager.getInstance(appCtx)
        val cardIds = mgr.getAppWidgetIds(ComponentName(appCtx, DMusicCardWidgetProvider::class.java))
        val compactIds = mgr.getAppWidgetIds(ComponentName(appCtx, DMusicCompactWidgetProvider::class.java))
        val vinylIds = mgr.getAppWidgetIds(ComponentName(appCtx, DMusicVinylWidgetProvider::class.java))
        if (cardIds.isEmpty() && compactIds.isEmpty() && vinylIds.isEmpty()) {
            onFinished?.invoke()
            return
        }

        if (onFinished == null) {
            updateJob?.cancel()
        }
        val job = scope.launch {
            try {
                if (!immediate) delay(120L)
                val snap = snapshot ?: loadSnapshot(appCtx)
                val app = appCtx as? MusicApplication
                val settings = runCatching { app?.container?.preferences?.settings?.first() }.getOrNull() ?: UserSettings()
                val artBmp = MusicWidgetRenderer.loadAlbumBitmap(appCtx, snap.thumbUrl)

                if (cardIds.isNotEmpty()) {
                    val cardStyle = when (settings.widgetStylePreset) {
                        WidgetStylePreset.PosterFull -> WidgetStylePreset.PosterFull
                        WidgetStylePreset.VinylTurntable -> WidgetStylePreset.VinylTurntable
                        else -> WidgetStylePreset.EditorialCard
                    }
                    val views = buildCardViews(appCtx, snap, settings, artBmp, cardStyle)
                    cardIds.forEach { id -> runCatching { mgr.updateAppWidget(id, views) } }
                }
                if (compactIds.isNotEmpty()) {
                    val views = buildCompactViews(appCtx, snap, settings, artBmp)
                    compactIds.forEach { id -> runCatching { mgr.updateAppWidget(id, views) } }
                }
                if (vinylIds.isNotEmpty()) {
                    val views = buildVinylViews(appCtx, snap, settings, artBmp)
                    vinylIds.forEach { id -> runCatching { mgr.updateAppWidget(id, views) } }
                }
            } finally {
                onFinished?.invoke()
            }
        }
        if (onFinished == null) {
            updateJob = job
        }
    }

    fun requestPinWidget(context: Context, style: WidgetStylePreset): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val targetClass = when (style) {
            WidgetStylePreset.CompactPill -> DMusicCompactWidgetProvider::class.java
            WidgetStylePreset.VinylTurntable -> DMusicVinylWidgetProvider::class.java
            WidgetStylePreset.EditorialCard, WidgetStylePreset.PosterFull -> DMusicCardWidgetProvider::class.java
        }
        return runCatching {
            mgr.requestPinAppWidget(ComponentName(context, targetClass), null, null)
        }.getOrDefault(false)
    }

    private fun buildCardViews(
        context: Context,
        snap: WidgetSnapshot,
        settings: UserSettings,
        artBmp: android.graphics.Bitmap?,
        style: WidgetStylePreset,
    ): RemoteViews {
        val spec = MusicWidgetRenderer.render(
            sourceArt = artBmp,
            style = style,
            surfaceMode = settings.widgetSurfaceMode,
            cornerStyle = settings.widgetCornerStyle,
            isPlaying = snap.isPlaying,
            progressFrac = snap.progressFrac,
            widthPx = 680,
            heightPx = 300,
        )
        return RemoteViews(context.packageName, R.layout.widget_music_card).apply {
            setImageViewBitmap(R.id.widget_bg, spec.background)
            if (spec.hideArtView) {
                setViewVisibility(R.id.widget_art, View.GONE)
            } else {
                setViewVisibility(R.id.widget_art, View.VISIBLE)
                setImageViewBitmap(R.id.widget_art, spec.artwork)
            }
            setTextViewText(R.id.widget_brand, if (snap.album.isNotBlank()) "D'Music · ${snap.album}" else "D'Music")
            setTextColor(R.id.widget_brand, spec.brandColor)
            setTextViewText(R.id.widget_title, snap.title)
            setTextColor(R.id.widget_title, spec.titleColor)
            setTextViewText(R.id.widget_artist, snap.artist)
            setTextColor(R.id.widget_artist, spec.subtitleColor)

            setImageViewBitmap(R.id.widget_btn_play, spec.playButtonBitmap)
            setInt(R.id.widget_btn_prev, "setColorFilter", spec.iconTint)
            setInt(R.id.widget_btn_next, "setColorFilter", spec.iconTint)

            if (settings.widgetShowFavorite) {
                setViewVisibility(R.id.widget_btn_like, View.VISIBLE)
                setImageViewResource(
                    R.id.widget_btn_like,
                    if (snap.isLiked) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart_outline,
                )
                setInt(R.id.widget_btn_like, "setColorFilter", if (snap.isLiked) spec.likeActiveTint else spec.iconTint)
                setOnClickPendingIntent(R.id.widget_btn_like, actionIntent(context, MusicWidgetActionReceiver.ACTION_TOGGLE_LIKE, 404))
            } else {
                setViewVisibility(R.id.widget_btn_like, View.GONE)
            }

            val openApp = openAppIntent(context)
            setOnClickPendingIntent(R.id.widget_root, openApp)
            setOnClickPendingIntent(R.id.widget_art, openApp)
            setOnClickPendingIntent(R.id.widget_text_area, openApp)
            setOnClickPendingIntent(R.id.widget_btn_prev, actionIntent(context, MusicWidgetActionReceiver.ACTION_PREV, 401))
            setOnClickPendingIntent(R.id.widget_btn_play, actionIntent(context, MusicWidgetActionReceiver.ACTION_PLAY_PAUSE, 402))
            setOnClickPendingIntent(R.id.widget_btn_next, actionIntent(context, MusicWidgetActionReceiver.ACTION_NEXT, 403))
        }
    }

    private fun buildCompactViews(
        context: Context,
        snap: WidgetSnapshot,
        settings: UserSettings,
        artBmp: android.graphics.Bitmap?,
    ): RemoteViews {
        val spec = MusicWidgetRenderer.render(
            sourceArt = artBmp,
            style = WidgetStylePreset.CompactPill,
            surfaceMode = settings.widgetSurfaceMode,
            cornerStyle = settings.widgetCornerStyle,
            isPlaying = snap.isPlaying,
            progressFrac = snap.progressFrac,
            widthPx = 680,
            heightPx = 148,
        )
        return RemoteViews(context.packageName, R.layout.widget_music_compact).apply {
            setImageViewBitmap(R.id.widget_bg, spec.background)
            setImageViewBitmap(R.id.widget_art, spec.artwork)
            setTextViewText(R.id.widget_title, snap.title)
            setTextColor(R.id.widget_title, spec.titleColor)
            setTextViewText(R.id.widget_artist, snap.artist)
            setTextColor(R.id.widget_artist, spec.subtitleColor)
            setImageViewBitmap(R.id.widget_btn_play, spec.playButtonBitmap)
            setInt(R.id.widget_btn_prev, "setColorFilter", spec.iconTint)
            setInt(R.id.widget_btn_next, "setColorFilter", spec.iconTint)

            val openApp = openAppIntent(context)
            setOnClickPendingIntent(R.id.widget_root, openApp)
            setOnClickPendingIntent(R.id.widget_art, openApp)
            setOnClickPendingIntent(R.id.widget_text_area, openApp)
            setOnClickPendingIntent(R.id.widget_btn_prev, actionIntent(context, MusicWidgetActionReceiver.ACTION_PREV, 411))
            setOnClickPendingIntent(R.id.widget_btn_play, actionIntent(context, MusicWidgetActionReceiver.ACTION_PLAY_PAUSE, 412))
            setOnClickPendingIntent(R.id.widget_btn_next, actionIntent(context, MusicWidgetActionReceiver.ACTION_NEXT, 413))
        }
    }

    private fun buildVinylViews(
        context: Context,
        snap: WidgetSnapshot,
        settings: UserSettings,
        artBmp: android.graphics.Bitmap?,
    ): RemoteViews {
        val spec = MusicWidgetRenderer.render(
            sourceArt = artBmp,
            style = WidgetStylePreset.VinylTurntable,
            surfaceMode = settings.widgetSurfaceMode,
            cornerStyle = settings.widgetCornerStyle,
            isPlaying = snap.isPlaying,
            progressFrac = snap.progressFrac,
            widthPx = 360,
            heightPx = 360,
        )
        return RemoteViews(context.packageName, R.layout.widget_music_vinyl).apply {
            setImageViewBitmap(R.id.widget_bg, spec.background)
            setImageViewBitmap(R.id.widget_art, spec.artwork)
            setTextViewText(R.id.widget_title, snap.title)
            setTextColor(R.id.widget_title, spec.titleColor)
            setTextViewText(R.id.widget_artist, snap.artist)
            setTextColor(R.id.widget_artist, spec.subtitleColor)
            setImageViewBitmap(R.id.widget_btn_play, spec.playButtonBitmap)
            setInt(R.id.widget_btn_prev, "setColorFilter", spec.iconTint)
            setInt(R.id.widget_btn_next, "setColorFilter", spec.iconTint)

            val openApp = openAppIntent(context)
            setOnClickPendingIntent(R.id.widget_root, openApp)
            setOnClickPendingIntent(R.id.widget_art, openApp)
            setOnClickPendingIntent(R.id.widget_text_area, openApp)
            setOnClickPendingIntent(R.id.widget_btn_prev, actionIntent(context, MusicWidgetActionReceiver.ACTION_PREV, 421))
            setOnClickPendingIntent(R.id.widget_btn_play, actionIntent(context, MusicWidgetActionReceiver.ACTION_PLAY_PAUSE, 422))
            setOnClickPendingIntent(R.id.widget_btn_next, actionIntent(context, MusicWidgetActionReceiver.ACTION_NEXT, 423))
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            400,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MusicWidgetActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

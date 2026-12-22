package com.dmusic.app.core.health

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import coil3.SingletonImageLoader
import com.dmusic.app.core.network.NetworkFactory
import com.dmusic.app.core.network.NetworkMonitor
import com.dmusic.app.core.player.AudioDiskCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File

data class AppHealthSnapshot(
    val heapUsedMb: Float = 0f,
    val heapMaxMb: Float = 256f,
    val audioCacheUsedBytes: Long = 0L,
    val audioCacheLimitBytes: Long = 250L * 1024L * 1024L,
    val audioCacheTrackCount: Int = 0,
    val imageCacheBytes: Long = 0L,
    val lyricsCacheBytes: Long = 0L,
    val okhttpCacheBytes: Long = 0L,
    val tempFilesBytes: Long = 0L,
    val activeConnections: Int = 0,
    val idleConnections: Int = 0,
    val dnsCachedHosts: Int = 0,
    val batteryUnrestricted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val isOnline: Boolean = true,
    val autoRecoveryCount: Int = 0,
    val lastRecoveryTimeMs: Long = 0L,
    val lastRecoveryNote: String = "Belum diperlukan",
) {
    val totalCacheBytes: Long
        get() = audioCacheUsedBytes + imageCacheBytes + lyricsCacheBytes + okhttpCacheBytes + tempFilesBytes

    val heapUsageRatio: Float
        get() = if (heapMaxMb > 0f) (heapUsedMb / heapMaxMb).coerceIn(0f, 1f) else 0f
}

/**
 * Memory Health Diagnostics & Automatic Low-Memory Recovery Controller:
 * - Tracks live JVM heap, ExoPlayer SimpleCache, Coil 3 artwork cache, Lyrics disk cache,
 *   managed OkHttp HTTP disk cache, active socket pools, DNS cache, and critical Android permissions.
 * - Hooks into `Application.onTrimMemory` to automatically reclaim RAM, evict stale sockets,
 *   and purge orphaned temp files so D'Music stays ultra-lightweight across multi-hour listening sessions.
 */
class AppHealthManager(
    private val context: Context,
    private val audioCache: AudioDiskCacheManager,
    private val okHttpCache: Cache,
    private val httpClients: List<OkHttpClient>,
    private val networkMonitor: NetworkMonitor,
) {
    private val appCtx = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _snapshot = MutableStateFlow(AppHealthSnapshot())
    val snapshot: StateFlow<AppHealthSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var autoRecoveryCount: Int = 0
    @Volatile
    private var lastRecoveryTimeMs: Long = 0L
    @Volatile
    private var lastRecoveryNote: String = "Sistem berjalan optimal"

    suspend fun refreshSnapshot(): AppHealthSnapshot = withContext(Dispatchers.IO) {
        val rt = Runtime.getRuntime()
        val usedBytes = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val maxBytes = rt.maxMemory().coerceAtLeast(1L)

        val audioStats = audioCache.getStats()
        val imgBytes = dirSizeBytes(File(appCtx.cacheDir, "image_cache"))
        val lyrBytes = dirSizeBytes(File(appCtx.cacheDir, "lyrics_extras_v2"))
        val httpBytes = runCatching { okHttpCache.size() }.getOrElse { dirSizeBytes(File(appCtx.cacheDir, "okhttp_http_cache")) }
        val tempBytes = dirSizeBytes(File(appCtx.cacheDir, "shared_cards")) +
            dirSizeBytes(File(appCtx.cacheDir, "updates"))

        var totalConn = 0
        var idleConn = 0
        httpClients.forEach { c ->
            totalConn += c.connectionPool.connectionCount()
            idleConn += c.connectionPool.idleConnectionCount()
        }

        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOk = pm?.isIgnoringBatteryOptimizations(appCtx.packageName) == true
        val overlayOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appCtx)
        val notifOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appCtx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        val snap = AppHealthSnapshot(
            heapUsedMb = usedBytes / (1024f * 1024f),
            heapMaxMb = maxBytes / (1024f * 1024f),
            audioCacheUsedBytes = audioStats.usedBytes,
            audioCacheLimitBytes = audioStats.maxBytes,
            audioCacheTrackCount = audioStats.cachedItemCount,
            imageCacheBytes = imgBytes,
            lyricsCacheBytes = lyrBytes,
            okhttpCacheBytes = httpBytes,
            tempFilesBytes = tempBytes,
            activeConnections = totalConn,
            idleConnections = idleConn,
            dnsCachedHosts = NetworkFactory.sharedDns.cacheSize(),
            batteryUnrestricted = batteryOk,
            overlayGranted = overlayOk,
            notificationsGranted = notifOk,
            isOnline = networkMonitor.isOnline,
            autoRecoveryCount = autoRecoveryCount,
            lastRecoveryTimeMs = lastRecoveryTimeMs,
            lastRecoveryNote = lastRecoveryNote,
        )
        _snapshot.value = snap
        snap
    }

    /**
     * Called automatically by `MusicApplication.onTrimMemory` / `onLowMemory` when Android signals memory pressure.
     * On routine app switches (`TRIM_MEMORY_UI_HIDDEN`), only trims in-memory image cache (keeps warm HTTP sockets!).
     * On real memory pressure, evicts sockets and cleans temp files off the Main thread.
     */
    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        if (level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { SingletonImageLoader.get(appCtx).memoryCache?.clear() }
            return
        }
        val critical = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        if (!critical) return

        runCatching {
            SingletonImageLoader.get(appCtx).memoryCache?.clear()
        }
        ioScope.launch {
            httpClients.forEach { client ->
                runCatching { client.connectionPool.evictAll() }
            }
            val prunedDns = NetworkFactory.sharedDns.pruneExpired()
            val freedTemp = purgeStaleTempFiles()
            autoRecoveryCount++
            lastRecoveryTimeMs = System.currentTimeMillis()
            lastRecoveryNote = "Auto-trim memori (level $level) · DNS -$prunedDns · Temp -${formatBytes(freedTemp)}"
            runCatching { Log.i(TAG, lastRecoveryNote) }
        }
    }

    suspend fun clearAudioCache(): Long = withContext(Dispatchers.IO) {
        val freed = audioCache.clearAll()
        refreshSnapshot()
        freed
    }

    suspend fun clearImageCache(): Long = withContext(Dispatchers.IO) {
        val dir = File(appCtx.cacheDir, "image_cache")
        val before = dirSizeBytes(dir)
        runCatching {
            val loader = SingletonImageLoader.get(appCtx)
            loader.memoryCache?.clear()
            // Always use Coil's own diskCache.clear() so we never corrupt its open DiskLruCache journal!
            loader.diskCache?.clear()
        }
        refreshSnapshot()
        before
    }

    suspend fun clearLyricsCache(): Long = withContext(Dispatchers.IO) {
        val dir = File(appCtx.cacheDir, "lyrics_extras_v2")
        val before = dirSizeBytes(dir)
        if (dir.exists()) runCatching { dir.deleteRecursively() }
        refreshSnapshot()
        before
    }

    suspend fun clearOkHttpCache(): Long = withContext(Dispatchers.IO) {
        val before = runCatching { okHttpCache.size() }.getOrDefault(0L)
        runCatching { okHttpCache.evictAll() }
        httpClients.forEach { runCatching { it.connectionPool.evictAll() } }
        NetworkFactory.sharedDns.pruneExpired()
        refreshSnapshot()
        before
    }

    /** 1-tap Optimization: trims RAM, clears OkHttp/temp/stale caches without touching offline downloads or user audio cache! */
    suspend fun optimizeNow(): Long = withContext(Dispatchers.IO) {
        runCatching { SingletonImageLoader.get(appCtx).memoryCache?.clear() }
        val httpFreed = runCatching { okHttpCache.size() }.getOrDefault(0L)
        runCatching { okHttpCache.evictAll() }
        httpClients.forEach { runCatching { it.connectionPool.evictAll() } }
        val tempFreed = purgeStaleTempFiles(forceAll = true)
        val dnsPruned = NetworkFactory.sharedDns.pruneExpired()
        autoRecoveryCount++
        lastRecoveryTimeMs = System.currentTimeMillis()
        val totalFreed = httpFreed + tempFreed
        lastRecoveryNote = "Optimasi manual · ${formatBytes(totalFreed)} dibebaskan · $dnsPruned DNS lama dibersihkan"
        refreshSnapshot()
        totalFreed
    }

    private fun purgeStaleTempFiles(forceAll: Boolean = false): Long {
        var freed = 0L
        val cutoff = System.currentTimeMillis() - 30 * 60_000L
        listOf(
            File(appCtx.cacheDir, "shared_cards"),
            File(appCtx.cacheDir, "updates"),
        ).forEach { dir ->
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && (forceAll || f.lastModified() < cutoff)) {
                        val len = f.length()
                        if (runCatching { f.delete() }.getOrDefault(false)) freed += len
                    }
                }
            }
        }
        return freed
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f -> if (f.isFile) total += f.length() }
        return total
    }

    companion object {
        private const val TAG = "DMusicHealth"

        fun formatBytes(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
                safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
                safe >= 1024L -> "${safe / 1024L} KB"
                else -> "$safe B"
            }
        }
    }
}

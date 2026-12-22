package com.dmusic.app.core.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.util.TreeSet

data class AudioCacheStats(
    val usedBytes: Long = 0L,
    val maxBytes: Long = 250L * 1024L * 1024L,
    val cachedItemCount: Int = 0,
    val enabled: Boolean = true,
)

/**
 * Managed ExoPlayer SimpleCache with configurable LRU disk quota (`0` = Off, `100 MB` .. `2 GB`):
 * - Keys progressive streams by stable `trackId` (`dmusic_audio_v1_<id>`) so replayed/repeated songs
 *   load in 0 ms without burning mobile data — even after YouTube rotates signed stream URLs!
 * - Auto-evicts least-recently-used tracks whenever usage reaches the user's quota.
 * - Gracefully falls back to direct network streaming on any disk error (`FLAG_IGNORE_CACHE_ON_ERROR`).
 */
@OptIn(UnstableApi::class)
class AudioDiskCacheManager(context: Context) {
    private val appCtx = context.applicationContext
    private val cacheDir = File(appCtx.cacheDir, "audio_stream_cache")
    private val dbProvider by lazy { StandaloneDatabaseProvider(appCtx) }
    private val lock = Any()

    /**
     * Live-resizable LRU CacheEvictor so changing the disk quota in Settings (e.g. 250 MB -> 1 GB or
     * 1 GB -> 100 MB) immediately updates eviction headroom without needing to recreate SimpleCache!
     */
    private class DynamicLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
        @Volatile
        var maxBytes: Long = initialMaxBytes.coerceAtLeast(0L)
        private val leastRecentlyUsed = TreeSet<CacheSpan> { a, b ->
            val cmp = a.lastTouchTimestamp.compareTo(b.lastTouchTimestamp)
            if (cmp != 0) cmp else a.compareTo(b)
        }
        private var currentSize: Long = 0L

        override fun requiresCacheSpanTouches(): Boolean = true

        override fun onCacheInitialized() = Unit

        override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
            if (length != androidx.media3.common.C.LENGTH_UNSET.toLong()) {
                evictCache(cache, length)
            }
        }

        override fun onSpanAdded(cache: Cache, span: CacheSpan) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
            evictCache(cache, 0L)
        }

        override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
            leastRecentlyUsed.remove(span)
            currentSize = (currentSize - span.length).coerceAtLeast(0L)
        }

        override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
            onSpanRemoved(cache, oldSpan)
            onSpanAdded(cache, newSpan)
        }

        private fun evictCache(cache: Cache, requiredSpace: Long) {
            val budget = maxBytes
            while (currentSize + requiredSpace > budget && leastRecentlyUsed.isNotEmpty()) {
                val oldest = leastRecentlyUsed.first()
                cache.removeSpan(oldest)
            }
        }
    }

    @Volatile
    private var quotaMb: Int = DEFAULT_QUOTA_MB

    @Volatile
    private var cacheInstance: SimpleCache? = null

    private val evictor = DynamicLruCacheEvictor(DEFAULT_QUOTA_MB.toLong() * 1024L * 1024L)

    private fun getOrCreateCacheLocked(): SimpleCache? {
        val mb = quotaMb
        if (mb <= 0) return null
        cacheInstance?.let { return it }
        return runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            evictor.maxBytes = mb.toLong() * 1024L * 1024L
            SimpleCache(cacheDir, evictor, dbProvider).also {
                cacheInstance = it
            }
        }.onFailure { err ->
            runCatching { Log.w(TAG, "SimpleCache init failed: ${err.message}") }
        }.getOrNull()
    }

    /**
     * Wraps an upstream DataSource.Factory in a dynamic CacheDataSource that immediately honors
     * live quota changes (bypassing cache writes when `quotaMb == 0`) without recreating ExoPlayer.
     */
    fun wrapDataSourceFactory(upstream: DataSource.Factory): DataSource.Factory {
        return DataSource.Factory {
            if (quotaMb <= 0) {
                upstream.createDataSource()
            } else {
                val cache = synchronized(lock) { getOrCreateCacheLocked() }
                if (cache == null) {
                    upstream.createDataSource()
                } else {
                    val sinkFactory = CacheDataSink.Factory()
                        .setCache(cache)
                        .setFragmentSize(2L * 1024L * 1024L)
                    CacheDataSource.Factory()
                        .setCache(cache)
                        .setUpstreamDataSourceFactory(upstream)
                        .setCacheWriteDataSinkFactory(sinkFactory)
                        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                        .createDataSource()
                }
            }
        }
    }

    /**
     * Updates the user's preferred cache quota in MB (`0` = Off).
     * Immediately trims oldest cached keys if current disk footprint exceeds the new budget.
     */
    fun updateQuotaMb(newMb: Int) {
        val clamped = newMb.coerceIn(0, MAX_QUOTA_MB)
        synchronized(lock) {
            val limitBytes = clamped.toLong() * 1024L * 1024L
            evictor.maxBytes = limitBytes
            if (clamped == quotaMb && (clamped == 0 || cacheInstance != null)) return
            quotaMb = clamped
            val existing = cacheInstance
            if (clamped == 0 && existing != null) {
                runCatching { existing.keys.toList().forEach { k -> existing.removeResource(k) } }
                return
            }
            if (existing != null && existing.cacheSpace > limitBytes) {
                trimCacheToBudgetLocked(existing, limitBytes)
            }
        }
    }

    private fun trimCacheToBudgetLocked(cache: SimpleCache, budgetBytes: Long) {
        runCatching {
            val entries = cache.keys.map { key ->
                val spans = cache.getCachedSpans(key)
                val oldestTouch = spans.minOfOrNull { it.lastTouchTimestamp } ?: 0L
                key to oldestTouch
            }.sortedBy { it.second }

            for ((key, _) in entries) {
                if (cache.cacheSpace <= budgetBytes) break
                cache.removeResource(key)
            }
        }
    }

    fun isTrackCached(trackId: String): Boolean {
        if (quotaMb <= 0) return false
        val cache = synchronized(lock) { cacheInstance ?: getOrCreateCacheLocked() } ?: return false
        return runCatching {
            val key = cacheKeyForTrack(trackId)
            val spans = cache.getCachedSpans(key)
            if (spans.isEmpty()) return@runCatching false
            // Must contain the start of the stream (offset 0) so offline playback never fails immediately!
            val hasStart = spans.any { it.position == 0L && it.length > 0L }
            if (!hasStart) return@runCatching false
            val cachedBytes = spans.sumOf { it.length }
            val expectedLen = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
                cache.getContentMetadata(key)
            )
            // Require either complete cached stream (>= 98% of known content length) or >= 1.5 MB contiguous data
            if (expectedLen > 0L) {
                cachedBytes >= (expectedLen * 98L) / 100L
            } else {
                cachedBytes >= 1536L * 1024L
            }
        }.getOrDefault(false)
    }

    fun getStats(): AudioCacheStats = synchronized(lock) {
        val mb = quotaMb
        val maxBytes = mb.toLong() * 1024L * 1024L
        val cache = cacheInstance
        if (cache != null) {
            val used = runCatching { cache.cacheSpace }.getOrDefault(0L)
            val count = runCatching { cache.keys.size }.getOrDefault(0)
            AudioCacheStats(
                usedBytes = used,
                maxBytes = maxBytes,
                cachedItemCount = count,
                enabled = mb > 0,
            )
        } else {
            val diskBytes = dirSizeBytes(cacheDir)
            AudioCacheStats(
                usedBytes = diskBytes,
                maxBytes = maxBytes,
                cachedItemCount = 0,
                enabled = mb > 0,
            )
        }
    }

    fun clearAll(): Long = synchronized(lock) {
        val before = getStats().usedBytes
        val cache = cacheInstance
        if (cache != null) {
            runCatching {
                cache.keys.toList().forEach { key -> cache.removeResource(key) }
            }
        } else {
            runCatching { cacheDir.deleteRecursively() }
        }
        before
    }

    fun release() = synchronized(lock) {
        runCatching { cacheInstance?.release() }
        cacheInstance = null
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f -> if (f.isFile) total += f.length() }
        return total
    }

    companion object {
        private const val TAG = "DMusicAudioCache"
        const val DEFAULT_QUOTA_MB = 250
        const val MAX_QUOTA_MB = 2048
        val QUOTA_PRESETS_MB = listOf(0, 100, 250, 500, 1024, 2048)

        fun cacheKeyForTrack(trackId: String): String = "dmusic_audio_v1_$trackId"

        fun formatQuotaLabel(mb: Int): String = when {
            mb <= 0 -> "Mati"
            mb >= 1024 -> "${mb / 1024} GB"
            else -> "$mb MB"
        }
    }
}

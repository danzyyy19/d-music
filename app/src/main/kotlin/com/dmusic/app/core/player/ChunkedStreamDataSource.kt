package com.dmusic.app.core.player

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * High-speed chunked Media3 DataSource for `googlevideo.com` progressive streams (matching ytm-rs's
 * `src/stream.rs` technique):
 *
 * Why this eliminates playback delay on 1 Gbps connections:
 * 1. Open-ended requests (`Range: bytes=0-`) on YouTube progressive streams trigger YouTube's
 *    server-side bandwidth throttle (~40-80 KB/s regardless of line speed).
 * 2. Bounded `&range=start-end` chunk requests bypass throttling and saturate full bandwidth.
 * 3. First chunk is 64 KB so ExoPlayer decodes and starts audio almost instantaneously (<100 ms),
 *    followed by 512 KB chunks with 1-chunk parallel read-ahead prefetching.
 * 4. Instant cancellation via tracked OkHttp `Call` references so rapid track skipping NEVER
 *    blocks ExoPlayer's loader thread waiting on stale chunks.
 * 5. Automatic failover to YouTube's embedded backup CDN cluster (`secondHost`) AND clean fallback
 *    to standard `OkHttpDataSource` if a URL rejects `&range=`.
 */
class StreamExpiredHttpException(val code: Int, message: String) : IOException(message)

@OptIn(UnstableApi::class)
class ChunkedStreamDataSource(
    private val httpClient: OkHttpClient,
    private val userAgent: String,
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val httpClient: OkHttpClient,
        private val userAgent: String,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ChunkedStreamDataSource(httpClient, userAgent)
    }

    private val streamHttp: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(16, TimeUnit.SECONDS)
        .build()

    private var delegate: DataSource? = null
    private var opened = false
    @Volatile
    private var closed = false
    @Volatile
    private var activeCall: Call? = null
    @Volatile
    private var activePrefetchCall: Call? = null

    private var baseUrl: String = ""
    private var activeUrl: String = ""
    private var currentUri: Uri? = null
    private var totalLength: Long = C.LENGTH_UNSET.toLong()
    private var readPosition: Long = 0L
    private var remainingBytes: Long = C.LENGTH_UNSET.toLong()

    private var currentChunk: ByteArray = ByteArray(0)
    private var currentChunkOffset: Int = 0
    private var currentChunkStartPos: Long = -1L

    private var prefetchPos: Long = -1L
    private var prefetchFuture: Future<ByteArray?>? = null

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        val rawUrl = dataSpec.uri.toString()
        currentUri = dataSpec.uri

        if (!isChunkableGoogleVideo(rawUrl)) {
            return openFallbackDelegate(dataSpec, alreadyInitializing = false)
        }

        transferInitializing(dataSpec)
        baseUrl = stripRangeParam(rawUrl)
        activeUrl = baseUrl
        readPosition = dataSpec.position.coerceAtLeast(0L)

        val clen = extractContentLength(baseUrl)
        totalLength = when {
            clen != null && clen > 0L -> clen
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.position + dataSpec.length
            else -> C.LENGTH_UNSET.toLong()
        }

        remainingBytes = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalLength != C.LENGTH_UNSET.toLong() -> (totalLength - readPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        currentChunk = ByteArray(0)
        currentChunkOffset = 0
        currentChunkStartPos = -1L
        cancelPrefetch()

        // Eagerly fetch the first small chunk so open() validates reachability and primes ExoPlayer immediately
        if (remainingBytes != 0L) {
            val firstSize = if (readPosition == 0L) FIRST_CHUNK_BYTES else NORMAL_CHUNK_BYTES
            val bytes = try {
                fetchChunkWithFailover(readPosition, firstSize)
            } catch (e: IOException) {
                if (closed || e is InterruptedIOException) throw e
                // On initial open at position 0, if &range= returned HTTP 400/403, try standard OkHttpDataSource once;
                // if mid-track seek/resume gets 403/410, surface StreamExpiredHttpException immediately so we re-resolve URL!
                if (readPosition == 0L && (e.message?.contains("HTTP 403") == true || e.message?.contains("HTTP 400") == true)) {
                    runCatching { Log.w(TAG, "Chunked range rejected (${e.message}), falling back to standard OkHttpDataSource") }
                    return openFallbackDelegate(dataSpec, alreadyInitializing = true)
                }
                throw e
            }
            currentChunk = bytes
            currentChunkOffset = 0
            currentChunkStartPos = readPosition
            if (bytes.isEmpty()) {
                remainingBytes = 0L
            } else {
                schedulePrefetch(readPosition + bytes.size)
            }
        }

        opened = true
        transferStarted(dataSpec)
        return remainingBytes
    }

    private fun openFallbackDelegate(dataSpec: DataSpec, alreadyInitializing: Boolean): Long {
        if (!alreadyInitializing) transferInitializing(dataSpec)
        val fallback = OkHttpDataSource.Factory(httpClient)
            .setUserAgent(userAgent)
            .createDataSource()
        val result = fallback.open(dataSpec)
        delegate = fallback
        opened = true
        transferStarted(dataSpec)
        return result
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        delegate?.let {
            val n = it.read(buffer, offset, length)
            if (n > 0) bytesTransferred(n)
            return n
        }
        if (closed) throw InterruptedIOException("DataSource closed")
        if (length == 0) return 0
        if (remainingBytes == 0L) return C.RESULT_END_OF_INPUT

        if (currentChunkOffset >= currentChunk.size) {
            val nextBytes = loadNextChunk(readPosition)
            if (nextBytes.isEmpty()) {
                remainingBytes = 0L
                return C.RESULT_END_OF_INPUT
            }
            currentChunk = nextBytes
            currentChunkOffset = 0
            currentChunkStartPos = readPosition
            schedulePrefetch(readPosition + nextBytes.size)
        }

        val available = currentChunk.size - currentChunkOffset
        val maxRead = if (remainingBytes != C.LENGTH_UNSET.toLong()) {
            min(min(length.toLong(), remainingBytes), available.toLong()).toInt()
        } else {
            min(length, available)
        }
        if (maxRead <= 0) return C.RESULT_END_OF_INPUT

        System.arraycopy(currentChunk, currentChunkOffset, buffer, offset, maxRead)
        currentChunkOffset += maxRead
        readPosition += maxRead
        if (remainingBytes != C.LENGTH_UNSET.toLong()) {
            remainingBytes = (remainingBytes - maxRead).coerceAtLeast(0L)
        }
        bytesTransferred(maxRead)
        return maxRead
    }

    override fun getUri(): Uri? = delegate?.uri ?: currentUri

    override fun close() {
        closed = true
        activeCall?.cancel()
        activeCall = null
        cancelPrefetch()
        delegate?.let {
            try {
                it.close()
            } finally {
                delegate = null
                if (opened) {
                    opened = false
                    transferEnded()
                }
            }
            return
        }
        currentChunk = ByteArray(0)
        currentChunkOffset = 0
        currentChunkStartPos = -1L
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun loadNextChunk(pos: Long): ByteArray {
        if (closed) throw InterruptedIOException("DataSource closed")
        if (totalLength != C.LENGTH_UNSET.toLong() && pos >= totalLength) {
            return ByteArray(0)
        }
        val fut = prefetchFuture
        if (fut != null && prefetchPos == pos) {
            prefetchFuture = null
            prefetchPos = -1L
            val prefetched = try {
                fut.get(8, TimeUnit.SECONDS)
            } catch (_: Throwable) {
                activePrefetchCall?.cancel()
                activePrefetchCall = null
                fut.cancel(true)
                null
            }
            if (closed) throw InterruptedIOException("DataSource closed")
            if (prefetched != null && prefetched.isNotEmpty()) return prefetched
        } else {
            cancelPrefetch()
        }
        return fetchChunkWithFailover(pos, NORMAL_CHUNK_BYTES)
    }

    private fun schedulePrefetch(nextPos: Long) {
        if (closed) return
        if (totalLength != C.LENGTH_UNSET.toLong() && nextPos >= totalLength) return
        if (remainingBytes != C.LENGTH_UNSET.toLong() && remainingBytes <= currentChunk.size) return
        cancelPrefetch()
        prefetchPos = nextPos
        val urlSnapshot = activeUrl
        prefetchFuture = prefetchPool.submit<ByteArray?> {
            if (closed) return@submit null
            runCatching { fetchChunkOnce(urlSnapshot, nextPos, NORMAL_CHUNK_BYTES, isPrefetch = true) }.getOrNull()
        }
    }

    private fun cancelPrefetch() {
        activePrefetchCall?.cancel()
        activePrefetchCall = null
        prefetchFuture?.cancel(true)
        prefetchFuture = null
        prefetchPos = -1L
    }

    private fun fetchChunkWithFailover(start: Long, size: Long): ByteArray {
        var lastError: IOException? = null
        val maxAttempts = 3
        for (attempt in 0 until maxAttempts) {
            if (closed || Thread.currentThread().isInterrupted) {
                throw InterruptedIOException("Stream load cancelled")
            }
            try {
                return fetchChunkOnce(activeUrl, start, size, isPrefetch = false)
            } catch (e: IOException) {
                if (closed || Thread.currentThread().isInterrupted || e is InterruptedIOException) {
                    throw e
                }
                lastError = e
                // If HTTP 403/410 (IP-bound URL changed during cell handoff or expired), try backup cluster once then fail fast
                // so PlayerController immediately fetches a fresh URL instead of spinning on a dead URL!
                if (e is StreamExpiredHttpException) {
                    if (attempt == 0) {
                        val backup = secondHost(activeUrl)
                        if (backup != null && backup != activeUrl) {
                            activeUrl = backup
                            continue
                        }
                    }
                    throw e
                }
                if (attempt == 0) {
                    val backup = secondHost(activeUrl)
                    if (backup != null && backup != activeUrl) {
                        activeUrl = backup
                        continue
                    }
                }
                if (attempt < maxAttempts - 1) {
                    try {
                        Thread.sleep(if (attempt == 0) 250L else 600L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw InterruptedIOException("Interrupted during retry backoff")
                    }
                }
            }
        }
        throw lastError ?: IOException("Failed to fetch audio chunk at $start")
    }

    private fun fetchChunkOnce(url: String, start: Long, chunkSize: Long, isPrefetch: Boolean): ByteArray {
        if (closed) throw InterruptedIOException("DataSource closed")
        val (a, b) = chunkBounds(start, chunkSize, totalLength)
        if (b < a) return ByteArray(0)
        val rangedUrl = buildRangeUrl(url, a, b)
        val req = Request.Builder()
            .url(rangedUrl)
            .header("User-Agent", userAgent)
            .get()
            .build()
        val call = streamHttp.newCall(req)
        if (isPrefetch) activePrefetchCall = call else activeCall = call
        try {
            if (closed) {
                call.cancel()
                throw InterruptedIOException("DataSource closed")
            }
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 403 || resp.code == 410) {
                        throw StreamExpiredHttpException(resp.code, "HTTP ${resp.code} fetching range $a-$b")
                    }
                    throw IOException("HTTP ${resp.code} fetching range $a-$b")
                }
                return resp.body?.bytes() ?: ByteArray(0)
            }
        } finally {
            if (isPrefetch) {
                if (activePrefetchCall === call) activePrefetchCall = null
            } else {
                if (activeCall === call) activeCall = null
            }
        }
    }

    companion object {
        private const val TAG = "DMusicChunk"
        const val FIRST_CHUNK_BYTES = 64L * 1024L
        const val NORMAL_CHUNK_BYTES = 512L * 1024L

        private val prefetchPool = Executors.newCachedThreadPool { r ->
            Thread(r, "dmusic-stream-prefetch").apply { isDaemon = true }
        }

        internal fun isChunkableGoogleVideo(url: String): Boolean {
            if (!url.startsWith("http://") && !url.startsWith("https://")) return false
            if (url.contains(".m3u8", ignoreCase = true) || url.contains("/manifest/hls", ignoreCase = true)) return false
            val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
            return host.endsWith(".googlevideo.com") && url.contains("/videoplayback")
        }

        internal fun stripRangeParam(url: String): String {
            val parsed = url.toHttpUrlOrNull() ?: return url
            if (parsed.queryParameter("range") == null) return url
            return parsed.newBuilder().removeAllQueryParameters("range").build().toString()
        }

        internal fun extractContentLength(url: String): Long? {
            val parsed = url.toHttpUrlOrNull() ?: return null
            return parsed.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
        }

        internal fun chunkBounds(start: Long, chunkSize: Long, totalLength: Long): Pair<Long, Long> {
            val rawEnd = start + chunkSize - 1L
            val end = if (totalLength > 0L) min(rawEnd, totalLength - 1L) else rawEnd
            return start to end
        }

        internal fun buildRangeUrl(baseUrl: String, start: Long, end: Long): String {
            val separator = if ('?' in baseUrl) '&' else '?'
            return "$baseUrl${separator}range=$start-$end"
        }

        /**
         * Exact port of ytm-rs's `src/stream.rs::second_host`:
         * Rewrites `rr1---sn-a.googlevideo.com` to the alternate cluster in `&mn=sn-a,sn-b` + `&fvip=N`.
         */
        internal fun secondHost(url: String): String? {
            val parsed = url.toHttpUrlOrNull() ?: return null
            val host = parsed.host
            if (!host.endsWith(".googlevideo.com")) return null
            val mn = parsed.queryParameter("mn")?.replace("%2C", ",")?.replace("%2c", ",") ?: return null
            val cluster = mn.split(',').getOrNull(1)?.trim() ?: return null
            val server = parsed.queryParameter("fvip")?.trim() ?: return null
            if (!cluster.startsWith("sn-") || cluster.any { !it.isLetterOrDigit() && it != '-' }) return null
            if (server.isEmpty() || server.any { !it.isDigit() }) return null
            val nextHost = "rr$server---$cluster.googlevideo.com"
            if (nextHost.equals(host, ignoreCase = true)) return null
            return url.replaceFirst("://$host", "://$nextHost")
        }
    }
}

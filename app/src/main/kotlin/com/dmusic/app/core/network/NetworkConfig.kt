package com.dmusic.app.core.network

import android.content.Context
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Authenticator
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class ProxyMode(val label: String) {
    System("Ikuti Sistem"),
    Off("Mati (Langsung)"),
    Custom("Proxy Kustom"),
}

data class ParsedProxyConfig(
    val type: Proxy.Type,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
) {
    fun redactedDisplay(): String {
        val scheme = if (type == Proxy.Type.SOCKS) "socks5" else "http"
        val auth = if (!username.isNullOrBlank()) "$username:•••@" else ""
        return "$scheme://$auth$host:$port"
    }
}

/**
 * Parses `http://host:port`, `https://host:port`, `socks5://host:port`, or bare `host:port`
 * with optional `user:pass@` credentials.
 */
object ProxyUrlParser {
    fun parse(raw: String): ParsedProxyConfig? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val full = if ("://" in trimmed) trimmed else "http://$trimmed"
        val uri = runCatching { URI(full) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val type = when (scheme) {
            "http", "https" -> Proxy.Type.HTTP
            "socks", "socks5", "socks5h" -> Proxy.Type.SOCKS
            else -> return null
        }
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = when {
            uri.port in 1..65535 -> uri.port
            scheme == "https" -> 443
            scheme == "http" -> 8080
            else -> 1080
        }
        val userInfo = uri.userInfo
        val username = userInfo?.substringBefore(':')?.takeIf { it.isNotBlank() }
        val password = userInfo?.substringAfter(':', "")?.takeIf { it.isNotEmpty() }
        return ParsedProxyConfig(type = type, host = host, port = port, username = username, password = password)
    }
}

/**
 * Live-updatable proxy controller applied to the shared OkHttpClient so changing proxy settings
 * takes effect immediately without restarting the app.
 */
class DynamicProxyController {
    @Volatile
    private var mode: ProxyMode = ProxyMode.System

    @Volatile
    private var customConfig: ParsedProxyConfig? = null

    private val onProxyChangedCallbacks = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun registerOnChanged(cb: () -> Unit) {
        onProxyChangedCallbacks.add(cb)
    }

    fun update(newMode: ProxyMode, customUrl: String) {
        val nextCfg = if (newMode == ProxyMode.Custom) ProxyUrlParser.parse(customUrl) else null
        val changed = mode != newMode || customConfig != nextCfg
        mode = newMode
        customConfig = nextCfg
        if (changed) {
            onProxyChangedCallbacks.forEach { runCatching { it() } }
        }
    }

    val selector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            return when (mode) {
                ProxyMode.Off -> listOf(Proxy.NO_PROXY)
                ProxyMode.Custom -> {
                    val cfg = customConfig ?: return listOf(Proxy.NO_PROXY)
                    listOf(Proxy(cfg.type, InetSocketAddress.createUnresolved(cfg.host, cfg.port)))
                }
                ProxyMode.System -> {
                    runCatching { ProxySelector.getDefault()?.select(uri) }.getOrNull()
                        ?.takeIf { it.isNotEmpty() } ?: listOf(Proxy.NO_PROXY)
                }
            }
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
            // OkHttp handles fallback automatically
        }
    }

    val authenticator: Authenticator = object : Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            val cfg = customConfig ?: return null
            val user = cfg.username ?: return null
            if (response.request.header("Proxy-Authorization") != null) return null
            val cred = Credentials.basic(user, cfg.password.orEmpty())
            return response.request.newBuilder()
                .header("Proxy-Authorization", cred)
                .build()
        }
    }
}

/**
 * Resilient DNS resolver with:
 * 1. In-memory TTL cache (90s fresh, 10m stale backup) so brief Wi-Fi <-> 5G handoff DNS blips never fail playback
 * 2. Per-hostname single-flight locking so 6 concurrent search requests don't stampede DNS/DoH
 * 3. Direct IP-literal DNS-over-HTTPS fallback (Cloudflare 1.1.1.1 / 1.0.0.1 & Google 8.8.8.8) with hard 2.5s cap
 * 4. Last-known-good stale IP fallback if completely transient
 */
class ResilientDns : Dns {
    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val freshUntilMs: Long,
        val staleUntilMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val hostLocks = ConcurrentHashMap<String, Any>()
    private val json = Json { ignoreUnknownKeys = true }

    // Minimal IP-literal client used ONLY when system DNS throws UnknownHostException
    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .callTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val key = hostname.lowercase()
        val now = System.currentTimeMillis()
        val cached = cache[key]
        if (cached != null && now < cached.freshUntilMs) {
            return cached.addresses
        }

        val lock = hostLocks.computeIfAbsent(key) { Any() }
        synchronized(lock) {
            val now2 = System.currentTimeMillis()
            val rechecked = cache[key]
            if (rechecked != null && now2 < rechecked.freshUntilMs) {
                return rechecked.addresses
            }

            // 1. Primary: system DNS (fast local path)
            val systemRes = runCatching { Dns.SYSTEM.lookup(hostname) }
            if (systemRes.isSuccess) {
                val list = prioritizeIpv4(systemRes.getOrThrow())
                if (list.isNotEmpty()) {
                    cache[key] = CacheEntry(list, now2 + FRESH_TTL_MS, now2 + STALE_TTL_MS)
                    return list
                }
            }

            // 2. Quick second system lookup after tiny pause (handles Android network switch race)
            runCatching { Thread.sleep(40L) }
            val retryRes = runCatching { Dns.SYSTEM.lookup(hostname) }
            if (retryRes.isSuccess) {
                val list = prioritizeIpv4(retryRes.getOrThrow())
                if (list.isNotEmpty()) {
                    cache[key] = CacheEntry(list, now2 + FRESH_TTL_MS, now2 + STALE_TTL_MS)
                    return list
                }
            }

            // 3. DNS-over-HTTPS fallback using direct IP literals (zero DNS dependency!)
            val dohAddresses = resolveViaDoh(hostname)
            if (dohAddresses.isNotEmpty()) {
                runCatching { Log.w(TAG, "System DNS missed $hostname, resolved via DoH (${dohAddresses.size} IPs)") }
                cache[key] = CacheEntry(dohAddresses, now2 + FRESH_TTL_MS, now2 + STALE_TTL_MS)
                return dohAddresses
            }

            // 4. Stale cache fallback if we had a known-good IP recently
            if (rechecked != null && now2 < rechecked.staleUntilMs && rechecked.addresses.isNotEmpty()) {
                runCatching { Log.w(TAG, "Using stale DNS cache for $hostname") }
                return rechecked.addresses
            }

            runCatching { Log.w(TAG, "DNS resolution failed completely for $hostname: ${retryRes.exceptionOrNull()?.message}") }
            throw (retryRes.exceptionOrNull() as? UnknownHostException)
                ?: UnknownHostException("Unable to resolve host \"$hostname\"")
        }
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val endpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://8.8.8.8/resolve?name=$hostname&type=A",
            "https://1.0.0.1/dns-query?name=$hostname&type=A",
        )
        for (url in endpoints) {
            val ips = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                dohClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val answers = root["Answer"]?.jsonArray.orEmpty()
                    answers.mapNotNull { el ->
                        val obj = el.jsonObject
                        val type = obj["type"]?.jsonPrimitive?.intOrNull
                        val data = obj["data"]?.jsonPrimitive?.contentOrNull?.trim()
                        if (type == 1 && !data.isNullOrBlank()) {
                            runCatching { InetAddress.getByName(data) }.getOrNull()
                        } else null
                    }
                }
            }.getOrDefault(emptyList())
            if (ips.isNotEmpty()) return ips
        }
        return emptyList()
    }

    private fun prioritizeIpv4(list: List<InetAddress>): List<InetAddress> {
        if (list.size <= 1) return list
        val ipv4 = list.filter { it.address.size == 4 }
        val ipv6 = list.filter { it.address.size != 4 }
        return if (ipv4.isNotEmpty()) ipv4 + ipv6 else list
    }

    fun cacheSize(): Int = cache.size

    fun pruneExpired(): Int {
        val now = System.currentTimeMillis()
        var removed = 0
        val it = cache.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (now >= e.value.staleUntilMs) {
                it.remove()
                removed++
            }
        }
        return removed
    }

    /** Clears cached fresh DNS entries on Wi-Fi <-> 4G/5G handoff so stale ISP/NAT64 IPs are never reused. */
    fun clearAll() {
        cache.clear()
    }

    private companion object {
        const val TAG = "DMusicNet"
        const val FRESH_TTL_MS = 90_000L
        const val STALE_TTL_MS = 10 * 60_000L
    }
}

/**
 * Coroutine-cancellable OkHttp execution: the instant a coroutine is cancelled (e.g. rapid track skip,
 * search change, or background lyrics cancel), the underlying HTTP socket is aborted immediately
 * instead of leaking a blocked Dispatchers.IO thread and OkHttp Dispatcher slot.
 */
suspend fun OkHttpClient.executeCancellable(request: Request): Response =
    suspendCancellableCoroutine { cont ->
        val call = newCall(request)
        cont.invokeOnCancellation {
            runCatching { call.cancel() }
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    runCatching { response.close() }
                }
            }
        })
    }

object NetworkFactory {
    // Shared resilient DNS instance so all pools share warm IP cache without duplicate lookups
    val sharedDns: ResilientDns = ResilientDns()

    /** Primary client for interactive Search, InnerTube API, and Audio/Video streaming. */
    fun createHttpClient(proxyController: DynamicProxyController): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 40, TimeUnit.SECONDS))
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .dns(sharedDns)
            .proxySelector(proxyController.selector)
            .proxyAuthenticator(proxyController.authenticator)
            .build()
    }

    /**
     * Dedicated Coil 3 ImageLoader client with its own Dispatcher and short 30s keep-alive + 15s HTTP/2 ping
     * so album art NEVER stalls on NAT-expired idle sockets during auto-next or competes with audio/lyrics!
     */
    fun createImageHttpClient(proxyController: DynamicProxyController): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 30, TimeUnit.SECONDS))
            .pingInterval(15, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .dns(sharedDns)
            .proxySelector(proxyController.selector)
            .proxyAuthenticator(proxyController.authenticator)
            .build()
    }

    /** Managed 32 MB OkHttp HTTP disk cache shared by background metadata, lyrics & theme requests. */
    fun createOkHttpDiskCache(context: Context): Cache {
        val dir = File(context.cacheDir, "okhttp_http_cache").apply { mkdirs() }
        return Cache(dir, 32L * 1024L * 1024L)
    }

    /**
     * Isolated client for background non-critical calls (Lyrics, Translation, Scrobbling, Updater, Themes)
     * backed by a managed 32 MB HTTP disk cache so repeated API / ETag calls hit disk at 0ms.
     */
    fun createBackgroundHttpClient(
        proxyController: DynamicProxyController,
        httpCache: Cache? = null,
    ): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 8
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(12, 30, TimeUnit.SECONDS))
            .apply { if (httpCache != null) cache(httpCache) }
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .dns(sharedDns)
            .proxySelector(proxyController.selector)
            .proxyAuthenticator(proxyController.authenticator)
            .build()
    }
}

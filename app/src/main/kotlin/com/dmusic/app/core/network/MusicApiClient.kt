package com.dmusic.app.core.network

import android.content.Context
import android.util.Log
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.vault.SessionVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

class MusicApiException(val status: Int, val serverMessage: String = "") :
    Exception(if (serverMessage.isBlank()) "HTTP $status" else "HTTP $status: $serverMessage")

class SessionRevokedException : Exception("Google signed this session out")

/**
 * 1:1 Android port of ytm-rs's `src/ytmapi.rs` & `src/webmusic.rs` transport:
 * - Scrapes & caches `INNERTUBE_CLIENT_VERSION` + `VISITOR_DATA` from `music.youtube.com`
 * - Signs requests with `SAPISIDHASH` / `SAPISID1PHASH` / `SAPISID3PHASH`
 * - Rotates session cookies (`accounts.youtube.com/RotateCookies`) & tracks `Set-Cookie`
 * - Implements exact retry/jitter & account throttle circuit-breaker rules
 */
class MusicApiClient(
    context: Context,
    private val http: OkHttpClient,
    private val vault: SessionVault,
) {
    @Serializable
    private data class WebMeta(
        val version: String = FALLBACK_VERSION,
        val visitorData: String = "",
        val fetchedAtSec: Long = 0L,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val metaFile = File(context.filesDir, "ytmapi.json")
    private val webMutex = Mutex()
    private val metaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionLock = Any()

    private val apiHttp = http.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    private val metaHttp = http.newBuilder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var cachedWeb: WebMeta? = runCatching {
        if (metaFile.exists()) json.decodeFromString<WebMeta>(metaFile.readText()) else null
    }.getOrNull()

    private val _session = MutableStateFlow(vault.load())
    val session: StateFlow<GoogleSession?> = _session.asStateFlow()

    private val refusals = AtomicLong(0)
    private val pausedUntilMs = AtomicLong(0)
    private val rotatedAtMs = AtomicLong(0)
    private val failedWebAtSec = AtomicLong(0)

    @Volatile
    private var overrideHl: String? = null

    @Volatile
    private var overrideGl: String? = null

    fun setLocale(hl: String, gl: String) {
        overrideHl = hl.takeIf { it.isNotBlank() }
        overrideGl = gl.takeIf { it.isNotBlank() }
    }

    fun currentSession(): GoogleSession? = _session.value

    fun signIn(newSession: GoogleSession) {
        synchronized(sessionLock) {
            vault.save(newSession)
            _session.value = newSession
            refusals.set(0)
            pausedUntilMs.set(0)
            rotatedAtMs.set(0)
        }
    }

    fun signOut() {
        synchronized(sessionLock) {
            vault.clear()
            _session.value = null
            refusals.set(0)
            pausedUntilMs.set(0)
            rotatedAtMs.set(0)
        }
    }

    fun switchChannel(pageId: String?, accountName: String?, accountHandle: String?) {
        synchronized(sessionLock) {
            val cur = _session.value ?: return
            val updated = cur.copy(
                pageId = pageId,
                accountName = accountName ?: cur.accountName,
                accountHandle = accountHandle,
            )
            vault.save(updated)
            _session.value = updated
        }
    }

    /**
     * Non-blocking zero-latency visitorData lookup for hot playback paths:
     * returns cached/session visitorData immediately without ever blocking on webMutex or HTML scraping.
     */
    fun fastVisitorData(): String {
        currentSession()?.visitorData?.takeIf { it.isNotBlank() }?.let { return it }
        cachedWeb?.visitorData?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    suspend fun visitorData(fresh: Boolean = false): String {
        // 1. Prefer signed-in session visitorData if present
        if (!fresh) {
            currentSession()?.visitorData?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val meta = getWebMeta(fresh)
        if (meta.visitorData.isNotBlank()) return meta.visitorData

        // 2. Direct lightweight InnerTube /visitor_id JSON endpoint
        val fromEndpoint = runCatching { fetchVisitorIdFromApi() }.getOrNull()
        if (!fromEndpoint.isNullOrBlank()) {
            cacheVisitorData(fromEndpoint)
            return fromEndpoint
        }
        return ""
    }

    suspend fun call(endpoint: String, body: JsonObject, auth: Boolean = true): JsonObject {
        val acc = if (auth) currentSession() else null
        return callWith(endpoint, body, acc)
    }

    suspend fun callSignedIn(endpoint: String, body: JsonObject): JsonObject {
        val acc = currentSession() ?: error("Masuk akun Google terlebih dahulu")
        return callWith(endpoint, body, acc)
    }

    suspend fun callInEnglish(endpoint: String, body: JsonObject, auth: Boolean = false): JsonObject {
        val merged = JsonObject(body + ("_forceEnglish" to kotlinx.serialization.json.JsonPrimitive(true)))
        return call(endpoint, merged, auth)
    }

    /**
     * Calls `www.youtube.com/youtubei/v1/<endpoint>` (with automatic failover to `youtubei.googleapis.com`),
     * used for YouTube features not exposed on music.youtube.com (Most Replayed heatmap, add-to-playlist ticks).
     */
    suspend fun callYoutube(endpoint: String, body: JsonObject, auth: Boolean = false): JsonObject =
        withContext(Dispatchers.IO) {
            val webVersion = "2.20260708.00.00"
            val payload = buildJsonObject {
                for ((k, v) in body) put(k, v)
                put("context", buildJsonObject {
                    put("client", buildJsonObject {
                        put("clientName", "WEB")
                        put("clientVersion", webVersion)
                        put("hl", "en")
                        put("gl", "US")
                    })
                })
            }
            val acc = if (auth) currentSession() else null
            val urls = listOf(
                "https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false" to "https://www.youtube.com",
                "https://youtubei.googleapis.com/youtubei/v1/$endpoint?prettyPrint=false" to "https://www.youtube.com",
            )
            var lastErr: Throwable? = null
            for ((url, origin) in urls) {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", StreamResolverClient.WEB_UA)
                    .header("X-YouTube-Client-Name", "1")
                    .header("X-YouTube-Client-Version", webVersion)
                    .header("Origin", origin)
                    .header("Referer", "$origin/")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                if (acc != null) {
                    signRequest(reqBuilder, acc, origin)
                } else {
                    reqBuilder.header("Cookie", CONSENT_COOKIE)
                }
                val attempt = runCatching {
                    apiHttp.executeCancellable(reqBuilder.build()).use { resp ->
                        val text = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) throw MusicApiException(resp.code, text.take(160))
                        json.parseToJsonElement(text).jsonObject
                    }
                }
                if (attempt.isSuccess) return@withContext attempt.getOrThrow()
                lastErr = attempt.exceptionOrNull()
            }
            throw (lastErr ?: IllegalStateException("Gagal menghubungi YouTube"))
        }

    /**
     * Calls an endpoint signed in as the Google account itself (WITHOUT `X-Goog-PageId`),
     * matching ytm-rs's `call_as_google_account` for listing all brand channels via `account/accounts_list`.
     */
    suspend fun callAsGoogleAccount(endpoint: String, body: JsonObject): JsonObject =
        withContext(Dispatchers.IO) {
            val acc = currentSession() ?: error("Masuk akun Google terlebih dahulu")
            val ownAcc = acc.copy(pageId = null)
            callOnce(endpoint, body, ownAcc, fresh = false)
        }

    private suspend fun callWith(endpoint: String, body: JsonObject, account: GoogleSession?): JsonObject {
        val first = try {
            Result.success(callOnce(endpoint, body, account, fresh = false))
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Result.failure(e)
        }
        if (first.isSuccess) return first.getOrThrow()
        val err = first.exceptionOrNull()!!
        runCatching { Log.w(TAG, "API $endpoint (auth=${account != null}) attempt 1 failed: ${err.javaClass.simpleName}: ${err.message}") }

        // Bounded fast retry (max 1 retry = max ~18s worst case instead of 120s retry storm!)
        if (account == null && isAnonymousRetryable(err)) {
            val stale = (err as? MusicApiException)?.status == 400
            delay(250L + (System.currentTimeMillis() % 120))
            return callOnce(endpoint, body, null, fresh = stale)
        }

        // For signed-in 400/401/403, fail fast so callResilient can immediately fall back to anonymous!
        if (account != null && isSignedInRetryable(err)) {
            delay(250L + (System.currentTimeMillis() % 120))
            return callOnce(endpoint, body, currentSession() ?: account, fresh = false)
        }
        throw err
    }

    private suspend fun callOnce(
        endpoint: String,
        rawBody: JsonObject,
        account: GoogleSession?,
        fresh: Boolean,
    ): JsonObject = withContext(Dispatchers.IO) {
        val web = getWebMeta(fresh)
        if (account != null) {
            waitIfPaused()
        }
        val activeAcc = account?.let { currentSession() ?: it }
        val visitor = activeAcc?.visitorData?.takeIf { it.isNotBlank() } ?: web.visitorData
        val forceEnglish = rawBody["_forceEnglish"]?.jsonPrimitive?.contentOrNull == "true"
        val locale = Locale.getDefault()
        val hl = if (forceEnglish) "en" else (overrideHl ?: locale.language.ifBlank { "en" })
        val gl = if (forceEnglish) "US" else (overrideGl ?: locale.country.ifBlank { "US" })
        val tz = TimeZone.getDefault()
        val utcOffsetMinutes = tz.getOffset(System.currentTimeMillis()) / 60_000

        val payload = buildJsonObject {
            for ((k, v) in rawBody) {
                if (k != "_forceEnglish") put(k, v)
            }
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", web.version)
                    put("platform", "DESKTOP")
                    put("originalUrl", ORIGIN)
                    put("visitorData", visitor)
                    put("hl", hl)
                    put("gl", gl)
                    put("timeZone", tz.id)
                    put("utcOffsetMinutes", utcOffsetMinutes)
                })
                put("request", buildJsonObject { put("useSsl", true) })
                put("user", buildJsonObject { put("lockedSafetyMode", false) })
            })
        }

        // Only fail over to youtubei.googleapis.com for anonymous calls:
        // sending music.youtube.com Cookie/SAPISIDHASH to youtubei.googleapis.com triggers 401/403!
        val endpoints = if (activeAcc == null) {
            listOf(
                "$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false",
                "https://youtubei.googleapis.com/youtubei/v1/$endpoint?prettyPrint=false",
            )
        } else {
            listOf("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
        }
        var lastIo: java.io.IOException? = null
        for (url in endpoints) {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", StreamResolverClient.WEB_UA)
                .header("Origin", ORIGIN)
                .header("X-Origin", ORIGIN)
                .header("Referer", ORIGIN)
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", web.version)
                .post(payload.toString().toRequestBody(JSON_MEDIA))

            if (visitor.isNotBlank()) {
                reqBuilder.header("X-Goog-Visitor-Id", visitor)
            }
            if (activeAcc != null) {
                signRequest(reqBuilder, activeAcc, ORIGIN)
            } else {
                reqBuilder.header("Cookie", CONSENT_COOKIE)
            }

            val callResult = try {
                apiHttp.executeCancellable(reqBuilder.build()).use { resp ->
                    if (activeAcc != null) {
                        applySetCookies(activeAcc, resp.headers("Set-Cookie"))
                    }
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = runCatching {
                            json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                        }.getOrNull().orEmpty()
                        val apiErr = MusicApiException(resp.code, msg)
                        if (activeAcc != null && isThrottled(apiErr)) {
                            noteRefusal()
                        }
                        throw apiErr
                    }
                    if (activeAcc != null) {
                        refusals.set(0)
                    }
                    val parsed = json.parseToJsonElement(text).jsonObject
                    parsed["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { cacheVisitorData(it) }
                    parsed
                }
            } catch (io: java.io.IOException) {
                lastIo = io
                null
            }
            if (callResult != null) return@withContext callResult
        }
        throw (lastIo ?: java.io.IOException("Gagal terhubung ke server musik"))
    }

    private fun cacheVisitorData(vd: String) {
        val cur = cachedWeb ?: WebMeta()
        if (cur.visitorData == vd) return
        val updated = cur.copy(visitorData = vd, fetchedAtSec = System.currentTimeMillis() / 1000L)
        cachedWeb = updated
        runCatching { metaFile.writeText(json.encodeToString(WebMeta.serializer(), updated)) }
    }

    private suspend fun fetchVisitorIdFromApi(): String? = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", cachedWeb?.version ?: FALLBACK_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                })
            })
        }
        val req = Request.Builder()
            .url("$ORIGIN/youtubei/v1/visitor_id?prettyPrint=false")
            .header("User-Agent", StreamResolverClient.WEB_UA)
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", cachedWeb?.version ?: FALLBACK_VERSION)
            .header("Cookie", CONSENT_COOKIE)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        metaHttp.executeCancellable(req).use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            obj["responseContext"]?.jsonObject?.get("visitorData")?.jsonPrimitive?.contentOrNull
        }
    }

    /**
     * Validates cookies captured from Google Sign-In WebView and extracts datasyncId,
     * sessionIndex, visitorData, and YouTube Premium status.
     */
    suspend fun buildSessionFromCookie(cookie: String): GoogleSession = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://music.youtube.com/",
            "https://www.youtube.com/results?search_query=",
        )
        var html = ""
        var setCookies: List<String> = emptyList()
        for (url in urls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", StreamResolverClient.WEB_UA)
                .header("Cookie", cookie)
                .get()
                .build()
            val result = runCatching {
                apiHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null
                    else resp.body?.string().orEmpty() to resp.headers("Set-Cookie")
                }
            }.getOrNull()
            if (result != null && (result.first.contains("\"USER_SESSION_ID\":\"") || result.first.contains("\"DATASYNC_ID\":\"") || result.first.contains("\"datasyncId\":\""))) {
                html = result.first
                setCookies = result.second
                break
            } else if (result != null && html.isEmpty()) {
                html = result.first
                setCookies = result.second
            }
        }
        val datasync = (between(html, "\"datasyncId\":\"", "\"") ?: between(html, "\"DATASYNC_ID\":\"", "\""))?.split("||", limit = 2)
        val dsPrimary = datasync?.getOrNull(0).orEmpty()
        val dsUser = datasync?.getOrNull(1).orEmpty()
        val pageId = dsPrimary.takeIf { it.isNotEmpty() && dsUser.isNotEmpty() }
        val userId = (if (dsUser.isEmpty()) dsPrimary else dsUser).takeIf { it.isNotEmpty() }
        val sessionIndex = between(html, "\"SESSION_INDEX\":\"", "\"")?.toIntOrNull() ?: 0
        val visitorData = between(html, "\"VISITOR_DATA\":\"", "\"")?.takeIf { it.isNotEmpty() }

        var session = GoogleSession(
            cookie = cookie,
            sessionIndex = sessionIndex,
            pageId = pageId,
            visitorData = visitorData,
            userId = userId,
        )
        updateCookies(session, setCookies)?.let { session = it }
        require(session.hasAuthCookie) { "Signed-in session missing SAPISID cookie" }

        val premium = runCatching { checkIsPremium(session) }.getOrDefault(false)
        session.copy(isPremium = premium)
    }

    suspend fun checkIsPremium(session: GoogleSession): Boolean = withContext(Dispatchers.IO) {
        val webVersion = "2.20260708.00.00"
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB")
                    put("clientVersion", webVersion)
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            put("browseId", "FEwhat_to_watch")
        }
        val reqBuilder = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false")
            .header("User-Agent", StreamResolverClient.WEB_UA)
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", webVersion)
            .header("Origin", "https://www.youtube.com")
            .header("X-Origin", "https://www.youtube.com")
            .post(body.toString().toRequestBody(JSON_MEDIA))
        signRequest(reqBuilder, session, "https://www.youtube.com")
        apiHttp.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext false
            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val logo = root["topbar"]?.jsonObject
                ?.get("desktopTopbarRenderer")?.jsonObject
                ?.get("logo")?.jsonObject
                ?.get("topbarLogoRenderer")?.jsonObject
            val iconType = logo?.get("iconImage")?.jsonObject?.get("iconType")?.jsonPrimitive?.contentOrNull
            val tooltip = logo?.get("tooltipText")?.toString()?.lowercase().orEmpty()
            iconType == "YOUTUBE_PREMIUM_LOGO" || tooltip.contains("premium")
        }
    }

    suspend fun rotateCookiesIfNeeded() = withContext(Dispatchers.IO) {
        val acc = currentSession() ?: return@withContext
        val now = System.currentTimeMillis()
        if (now - rotatedAtMs.get() < 60_000L) return@withContext
        rotatedAtMs.set(now)
        val req = Request.Builder()
            .url("https://accounts.youtube.com/RotateCookies")
            .header("User-Agent", StreamResolverClient.WEB_UA)
            .header("Origin", "https://accounts.youtube.com")
            .header("Cookie", acc.cookie)
            .post("""[000,"-0000000000000000000"]""".toRequestBody(JSON_MEDIA))
            .build()
        apiHttp.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw SessionRevokedException()
            if (resp.isSuccessful) {
                applySetCookies(acc, resp.headers("Set-Cookie"))
            }
        }
    }

    private suspend fun getWebMeta(fresh: Boolean): WebMeta {
        val nowSec = System.currentTimeMillis() / 1000L
        val fast = cachedWeb
        if (!fresh && fast != null && fast.visitorData.isNotBlank()) {
            // Stale-while-revalidate: never stall parallel search calls on webMutex when we already have visitorData!
            if ((nowSec - fast.fetchedAtSec) > REFRESH_SEC && (nowSec - failedWebAtSec.get()) >= 30L) {
                metaScope.launch { refreshWebMetaLocked(force = true) }
            }
            return fast
        }
        return refreshWebMetaLocked(force = fresh)
    }

    private suspend fun refreshWebMetaLocked(force: Boolean): WebMeta = webMutex.withLock {
        val nowSec = System.currentTimeMillis() / 1000L
        val cur = cachedWeb
        val stale = cur == null || force || (nowSec - cur.fetchedAtSec) > REFRESH_SEC || cur.visitorData.isBlank()
        val backingOff = (nowSec - failedWebAtSec.get()) < 15L
        if (stale && !backingOff) {
            // Fast path FIRST: ~2 KB /youtubei/v1/visitor_id JSON endpoint (<400 ms instead of multi-MB HTML scrape!)
            val fastVd = runCatching { fetchVisitorIdFromApi() }.getOrNull()
            if (!fastVd.isNullOrBlank()) {
                val fastMeta = WebMeta(
                    version = cur?.version ?: FALLBACK_VERSION,
                    visitorData = fastVd,
                    fetchedAtSec = nowSec,
                )
                cachedWeb = fastMeta
                runCatching { metaFile.writeText(json.encodeToString(WebMeta.serializer(), fastMeta)) }
            } else {
                val scraped = runCatching { scrapeWebMeta() }.getOrNull()
                if (scraped != null) {
                    cachedWeb = scraped
                    runCatching { metaFile.writeText(json.encodeToString(WebMeta.serializer(), scraped)) }
                } else {
                    failedWebAtSec.set(nowSec)
                }
            }
        }
        cachedWeb ?: WebMeta()
    }

    private suspend fun scrapeWebMeta(): WebMeta = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(ORIGIN)
            .header("User-Agent", StreamResolverClient.WEB_UA)
            .header("Cookie", CONSENT_COOKIE)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        metaHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} loading music.youtube.com")
            val cookieVisitor = resp.headers("Set-Cookie").firstNotNullOfOrNull { line ->
                line.substringAfter("__Secure-YEC=", "").takeIf { it.isNotEmpty() }?.substringBefore(';')
            }
            val html = resp.body?.string().orEmpty()
            val visitor = cookieVisitor
                ?: between(html, "\"VISITOR_DATA\":\"", "\"")
                ?: between(html, "\\\"VISITOR_DATA\\\":\\\"", "\\\"")
                ?: between(html, "\"visitorData\":\"", "\"")
                ?: fetchVisitorIdFromApi()
                ?: error("no VISITOR_DATA found")
            val version = between(html, "\"INNERTUBE_CLIENT_VERSION\":\"", "\"")
                ?: between(html, "\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"", "\"")
                ?: FALLBACK_VERSION
            WebMeta(version = version, visitorData = visitor, fetchedAtSec = System.currentTimeMillis() / 1000L)
        }
    }

    private fun applySetCookies(used: GoogleSession, setCookies: List<String>) {
        if (setCookies.isEmpty()) return
        synchronized(sessionLock) {
            val cur = _session.value ?: return
            if (cur.userId != used.userId) return
            val updated = updateCookies(cur, setCookies) ?: return
            vault.save(updated)
            _session.value = updated
        }
    }

    private suspend fun waitIfPaused() {
        while (true) {
            val wait = pausedUntilMs.get() - System.currentTimeMillis()
            if (wait <= 0) return
            delay(wait)
        }
    }

    private fun noteRefusal() {
        val n = refusals.incrementAndGet()
        if (n < 6L) return
        val shift = min((n - 6L).toInt(), 3)
        val ms = 5_000L shl shift
        val until = System.currentTimeMillis() + ms
        pausedUntilMs.updateAndGet { maxOf(it, until) }
    }

    private fun isThrottled(e: MusicApiException): Boolean =
        e.status == 403 && !e.serverMessage.lowercase().contains("permission")

    private fun isAnonymousRetryable(e: Throwable): Boolean = when (e) {
        is MusicApiException -> e.status == 400 || e.status == 403 || e.status == 429 || e.status >= 500
        is java.io.IOException -> true
        else -> false
    }

    private fun isSignedInRetryable(e: Throwable): Boolean = when (e) {
        is MusicApiException -> e.status in 502..504
        is java.io.IOException -> true
        else -> false
    }

    companion object {
        private const val TAG = "DMusicApi"
        const val ORIGIN = "https://music.youtube.com"
        private const val FALLBACK_VERSION = "1.20261006.10.00"
        private const val REFRESH_SEC = 24L * 3600L
        private const val CONSENT_COOKIE = "SOCS=CAISAiAD"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun buildSapisidAuth(session: GoogleSession, origin: String, timestampSec: Long = System.currentTimeMillis() / 1000L): String {
            val schemes = listOf(
                "SAPISIDHASH" to "SAPISID",
                "SAPISID1PHASH" to "__Secure-1PAPISID",
                "SAPISID3PHASH" to "__Secure-3PAPISID",
            )
            val parts = schemes.mapNotNull { (scheme, cookieName) ->
                val sid = session.cookieValue(cookieName) ?: return@mapNotNull null
                val sha1 = MessageDigest.getInstance("SHA-1")
                    .digest("$timestampSec $sid $origin".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                "$scheme ${timestampSec}_$sha1"
            }
            require(parts.isNotEmpty()) { "Session has no SAPISID cookie" }
            return parts.joinToString(" ")
        }

        fun signRequest(builder: Request.Builder, session: GoogleSession, origin: String) {
            builder
                .header("Cookie", session.cookie)
                .header("Authorization", buildSapisidAuth(session, origin))
                .header("X-Goog-AuthUser", session.sessionIndex.toString())
            session.pageId?.let { builder.header("X-Goog-PageId", it) }
        }

        internal fun updateCookies(session: GoogleSession, setCookies: List<String>): GoogleSession? {
            val year = 1970 + (System.currentTimeMillis() / 1000L) / 31_556_952L
            val jar = session.cookie.split(';')
                .mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx <= 0) null
                    else kv.substring(0, idx).trim() to kv.substring(idx + 1).trim()
                }
                .toMutableList()
            var changed = false
            for (line in setCookies) {
                val segments = line.split(';')
                val first = segments.firstOrNull() ?: continue
                val eq = first.indexOf('=')
                if (eq <= 0) continue
                val name = first.substring(0, eq).trim()
                val value = first.substring(eq + 1).trim()
                val attrs = segments.drop(1).associate { seg ->
                    val i = seg.indexOf('=')
                    if (i > 0) seg.substring(0, i).trim().lowercase() to seg.substring(i + 1).trim()
                    else seg.trim().lowercase() to ""
                }
                val wide = attrs["domain"]?.trimStart('.')?.equals("youtube.com", ignoreCase = true) == true
                val expiredByYear = attrs["expires"]?.let { exp ->
                    Regex("\\b(\\d{4})\\b").find(exp)?.groupValues?.get(1)?.toLongOrNull()?.let { it < year }
                } == true
                val gone = value.isEmpty() || (attrs["max-age"]?.toLongOrNull()?.let { it <= 0L } == true) || expiredByYear
                if (!wide || gone) continue

                val existingIdx = jar.indexOfFirst { it.first == name }
                if (existingIdx >= 0) {
                    if (jar[existingIdx].second != value) {
                        jar[existingIdx] = name to value
                        changed = true
                    }
                } else {
                    jar.add(name to value)
                    changed = true
                }
            }
            if (!changed) return null
            return session.copy(cookie = jar.joinToString("; ") { "${it.first}=${it.second}" })
        }

        internal fun between(source: String, start: String, end: String): String? {
            val i = source.indexOf(start)
            if (i < 0) return null
            val from = i + start.length
            val j = source.indexOf(end, from)
            if (j < 0) return null
            return source.substring(from, j)
        }
    }
}

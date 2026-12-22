package com.dmusic.app.core.cipher

import android.content.Context
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Pure Android port of ytm-rs's `src/jsc.rs`:
 * Runs yt-dlp's EJS solver (`assets/ejs/yt.solver.lib.min.js` + `yt.solver.core.min.js`)
 * inside Android's official sandboxed V8 isolate (`androidx.javascriptengine`) with zero
 * bundled C++ binary overhead, caching the preprocessed player script on disk and
 * closing the isolate after 20s idle so memory drops back to 0.
 */
class EjsCipherSolver(
    private val context: Context,
    private val http: OkHttpClient,
) {
    data class PlayerVersion(val id: String, val sts: Int)

    private val dir = File(context.filesDir, "ejs")
    private val playerMutex = Mutex()
    private val jsMutex = Mutex()
    private val idleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cachedPlayer: Pair<PlayerVersion, Long>? = null
    @Volatile
    private var failedAtMs: Long = 0L

    private var sandbox: JavaScriptSandbox? = null
    private var isolate: JavaScriptIsolate? = null
    private var loadedPlayerId: String? = null
    private var idleCloseJob: Job? = null

    fun isReady(): Boolean = cachedPlayer != null

    suspend fun warm() {
        val player = getPlayer()
        solve(player, null, null)
    }

    suspend fun getPlayer(): PlayerVersion = playerMutex.withLock {
        val now = System.currentTimeMillis()
        cachedPlayer?.let { (p, at) ->
            if (now - at < PLAYER_TTL_MS) return p
        }
        if (failedAtMs > 0 && now - failedAtMs < FAIL_COOLDOWN_MS) {
            error("YouTube player preparation failed recently")
        }
        return runCatching { preparePlayer() }
            .onSuccess { cachedPlayer = it to System.currentTimeMillis() }
            .onFailure { failedAtMs = System.currentTimeMillis() }
            .getOrThrow()
    }

    private suspend fun preparePlayer(): PlayerVersion = withContext(Dispatchers.IO) {
        val iframeHtml = fetchText("https://www.youtube.com/iframe_api")
        val id = extractPlayerId(iframeHtml) ?: error("no player version in iframe_api")
        val scriptFile = File(dir, "$id.js")
        val stsFile = File(dir, "$id.sts")

        val existingSts = stsFile.takeIf { it.exists() && scriptFile.exists() }
            ?.readText()?.trim()?.toIntOrNull()
        if (existingSts != null) {
            return@withContext PlayerVersion(id, existingSts)
        }

        val baseJs = fetchText("https://www.youtube.com/s/player/$id/player_ias.vflset/en_US/base.js")
        val sts = extractSignatureTimestamp(baseJs) ?: error("no signatureTimestamp in player $id")
        val preprocessed = preprocessBaseJs(baseJs)

        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        scriptFile.writeText(preprocessed)
        stsFile.writeText(sts.toString())
        PlayerVersion(id, sts)
    }

    suspend fun solve(
        player: PlayerVersion,
        n: String?,
        sig: String?,
    ): Pair<String?, String?> = jsMutex.withLock {
        if (!JavaScriptSandbox.isSupported()) {
            error("AndroidX JavaScriptSandbox is not supported on this device")
        }
        try {
            if (n == null && sig == null) {
                ensureLoaded(player.id)
                return@withLock null to null
            }
            val iso = ensureLoaded(player.id)
            val nOut = n?.let { evalSolverFn(iso, "n", it) }
            val sigOut = sig?.let { evalSolverFn(iso, "sig", it) }
            nOut to sigOut
        } finally {
            scheduleIdleClose()
        }
    }

    private suspend fun evalSolverFn(iso: JavaScriptIsolate, fn: String, value: String): String {
        val encoded = kotlinx.serialization.json.JsonPrimitive(value).toString()
        return iso.evaluateJavaScriptAsync("_r.$fn($encoded)").await()
    }

    private suspend fun ensureLoaded(playerId: String): JavaScriptIsolate {
        idleCloseJob?.cancel()
        if (isolate != null && loadedPlayerId == playerId) {
            return isolate!!
        }
        closeIsolateLocked()
        val sb = sandbox ?: JavaScriptSandbox.createConnectedInstanceAsync(context).await().also { sandbox = it }
        val iso = sb.createIsolate()
        try {
            val pre = withContext(Dispatchers.IO) { File(dir, "$playerId.js").readText() }
            val wrapper = "var _r = {n: null, sig: null};\n(function(_result) {\n$pre\n})(_r);\n'ok';"
            iso.evaluateJavaScriptAsync(wrapper).await()
            isolate = iso
            loadedPlayerId = playerId
            return iso
        } catch (t: Throwable) {
            runCatching { iso.close() }
            closeIsolateLocked()
            throw t
        }
    }

    private suspend fun preprocessBaseJs(baseJs: String): String = jsMutex.withLock {
        if (!JavaScriptSandbox.isSupported()) {
            error("AndroidX JavaScriptSandbox is not supported on this device")
        }
        val lib = context.assets.open("ejs/yt.solver.lib.min.js").bufferedReader().use { it.readText() }
        val core = context.assets.open("ejs/yt.solver.core.min.js").bufferedReader().use { it.readText() }
        val inputJson = buildJsonObject {
            put("type", "player")
            put("player", baseJs)
            put("output_preprocessed", true)
            put("requests", buildJsonArray {})
        }.toString()

        val sb = JavaScriptSandbox.createConnectedInstanceAsync(context).await()
        try {
            val iso = sb.createIsolate()
            try {
                val src = "$lib\nObject.assign(globalThis, lib);\n$core\nJSON.stringify(jsc($inputJson));"
                val out = iso.evaluateJavaScriptAsync(src).await()
                val obj = Json.parseToJsonElement(out).jsonObject
                obj["preprocessed_player"]?.jsonPrimitive?.content
                    ?: error("EJS solver returned no preprocessed_player")
            } finally {
                iso.close()
            }
        } finally {
            sb.close()
        }
    }

    private fun scheduleIdleClose() {
        idleCloseJob?.cancel()
        idleCloseJob = idleScope.launch {
            delay(IDLE_CLOSE_MS)
            jsMutex.withLock { closeIsolateLocked() }
        }
    }

    private fun closeIsolateLocked() {
        runCatching { isolate?.close() }
        isolate = null
        loadedPlayerId = null
        runCatching { sandbox?.close() }
        sandbox = null
    }

    private val fetchHttp = http.newBuilder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).get().build()
        fetchHttp.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        private const val PLAYER_TTL_MS = 3_600_000L
        private const val FAIL_COOLDOWN_MS = 600_000L
        private const val IDLE_CLOSE_MS = 20_000L

        internal fun extractPlayerId(iframe: String): String? {
            var idx = iframe.indexOf("player")
            while (idx >= 0) {
                val rest = iframe.substring(idx + 6).trimStart('\\', '/')
                if (rest.length > 8) {
                    val candidate = rest.substring(0, 8)
                    val nextChar = rest[8]
                    if (candidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } && (nextChar == '\\' || nextChar == '/')) {
                        return candidate
                    }
                }
                idx = iframe.indexOf("player", idx + 6)
            }
            return null
        }

        internal fun extractSignatureTimestamp(baseJs: String): Int? {
            for (key in listOf("signatureTimestamp", "sts")) {
                var idx = baseJs.indexOf(key)
                while (idx >= 0) {
                    val after = baseJs.substring(idx + key.length).trimStart()
                    if (after.startsWith(':')) {
                        val digits = after.drop(1).trimStart().takeWhile { it.isDigit() }
                        if (digits.length == 5) {
                            digits.toIntOrNull()?.let { return it }
                        }
                    }
                    idx = baseJs.indexOf(key, idx + key.length)
                }
            }
            return null
        }
    }
}

package com.dmusic.app.core.integrations

import android.content.Context
import android.util.Base64
import android.util.Log
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.executeCancellable
import com.dmusic.app.core.vault.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class DiscordRpcUiState(
    val hasToken: Boolean = false,
    val enabled: Boolean = false,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val authInvalid: Boolean = false,
    val username: String? = null,
    val statusMessage: String = "Belum terhubung",
)

data class DiscordTokenVerification(
    val valid: Boolean,
    val httpCode: Int = 0,
    val username: String? = null,
    val errorMessage: String? = null,
)

data class DiscordPresenceSnapshot(
    val track: Track,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedWallMs: Long = System.currentTimeMillis(),
)

/**
 * Native Android Discord Rich Presence client over Discord Gateway v10 WebSocket:
 * - Validates token quickly via `/api/v9/users/@me` before opening the Gateway socket
 * - Uses dedicated zero-callTimeout WebSocket OkHttpClient (`readTimeout=0`, `callTimeout=0`, `pingInterval=25s`)
 * - Tracks connection generation (`AtomicLong`) and overrides `onClosing` + 15s handshake watchdog so UI can NEVER hang on "Menghubungkan..."
 * - Safely parses large multi-MB `READY` frames without choking DOM memory
 * - Resolves album art via Discord external-assets proxy and coalesces rapid skips.
 */
class DiscordRpcClient(
    context: Context,
    private val http: OkHttpClient,
) {
    private val prefs = context.getSharedPreferences("dmusic_discord_vault", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // REST client with bounded timeouts for `/users/@me` and `/external-assets`
    private val apiHttp = http.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    // Dedicated long-lived WebSocket client: MUST have callTimeout=0 and readTimeout=0!
    private val wsHttp = http.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val externalAssetCache = ConcurrentHashMap<String, String>()
    private val connGen = AtomicLong(0L)

    @Volatile private var ws: WebSocket? = null
    @Volatile private var sequenceNum: Long? = null
    @Volatile private var connectJob: Job? = null
    @Volatile private var handshakeTimeoutJob: Job? = null
    @Volatile private var heartbeatJob: Job? = null
    @Volatile private var reconnectJob: Job? = null
    @Volatile private var pushJob: Job? = null
    @Volatile private var latestSettings: UserSettings = UserSettings()
    @Volatile private var latestPresence: DiscordPresenceSnapshot? = null
    @Volatile private var manualDisconnect: Boolean = false
    @Volatile private var reconnectAttempts: Int = 0
    @Volatile private var verifiedUsername: String? = null

    private val _state = MutableStateFlow(
        DiscordRpcUiState(
            hasToken = loadToken() != null,
            statusMessage = if (loadToken() != null) "Siap terhubung" else "Belum masuk Discord",
        )
    )
    val state: StateFlow<DiscordRpcUiState> = _state.asStateFlow()

    fun loadToken(): String? {
        val raw = prefs.getString(KEY_TOKEN, null) ?: return null
        return runCatching {
            String(Base64.decode(raw, Base64.NO_WRAP), Charsets.UTF_8).trim().takeIf { it.length >= 20 }
        }.getOrNull()
    }

    fun saveToken(rawToken: String): Boolean {
        val clean = sanitizeToken(rawToken)
        if (clean.length < 20) return false
        val encoded = Base64.encodeToString(clean.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        prefs.edit().putString(KEY_TOKEN, encoded).commit()
        verifiedUsername = null
        _state.update { it.copy(hasToken = true, authInvalid = false, statusMessage = "Token tersimpan, memverifikasi...") }
        if (latestSettings.discordRpcEnabled) {
            reconnectNow()
        }
        return true
    }

    /** Live REST verification against `/api/v9/users/@me` used both by Gateway login and WebView capture gate. */
    suspend fun verifyToken(rawToken: String): DiscordTokenVerification {
        val clean = sanitizeToken(rawToken)
        if (clean.length < 20 || clean.contains(' ')) {
            return DiscordTokenVerification(valid = false, httpCode = 0, errorMessage = "Format token tidak valid")
        }
        return when (val res = validateTokenRest(clean)) {
            is TokenCheck.Valid -> DiscordTokenVerification(valid = true, httpCode = 200, username = res.username)
            is TokenCheck.Invalid -> DiscordTokenVerification(valid = false, httpCode = res.code, errorMessage = "Token ditolak (${res.code})")
            is TokenCheck.NetworkError -> DiscordTokenVerification(valid = false, httpCode = 0, errorMessage = res.reason)
        }
    }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).commit()
        verifiedUsername = null
        disconnect(clearStatus = "Keluar dari Discord")
        _state.update { it.copy(hasToken = false, authInvalid = false, username = null) }
    }

    fun updateSettings(settings: UserSettings) {
        val prev = latestSettings
        latestSettings = settings
        _state.update { it.copy(enabled = settings.discordRpcEnabled) }

        if (!settings.discordRpcEnabled || settings.offlineMode) {
            if (_state.value.connected || _state.value.connecting) {
                clearActivityNow()
                disconnect(
                    clearStatus = if (settings.offlineMode) "Dijeda (Mode Offline)" else "Discord Rich Presence nonaktif"
                )
            }
            return
        }

        val token = loadToken()
        if (token.isNullOrBlank()) {
            _state.update {
                it.copy(
                    hasToken = false,
                    connected = false,
                    connecting = false,
                    statusMessage = "Masuk Discord terlebih dahulu",
                )
            }
            return
        }

        if (!_state.value.connected && !_state.value.connecting) {
            startConnectFlow(token)
        } else if (
            prev.discordAppName != settings.discordAppName ||
            prev.discordShowWhenPaused != settings.discordShowWhenPaused ||
            prev.discordShowButtons != settings.discordShowButtons
        ) {
            schedulePresencePush()
        }
    }

    fun updatePresence(snapshot: DiscordPresenceSnapshot?) {
        latestPresence = snapshot
        if (!latestSettings.discordRpcEnabled || latestSettings.offlineMode) return
        val token = loadToken() ?: return
        if (!_state.value.connected && !_state.value.connecting) {
            startConnectFlow(token)
            return
        }
        schedulePresencePush()
    }

    fun reconnectNow() {
        val token = loadToken() ?: return
        if (!latestSettings.discordRpcEnabled || latestSettings.offlineMode) {
            _state.update { it.copy(statusMessage = "Aktifkan sakelar Discord RPC terlebih dahulu") }
            return
        }
        reconnectAttempts = 0
        disconnect(clearStatus = "Menghubungkan ulang...")
        startConnectFlow(token)
    }

    fun disconnect(clearStatus: String = "Terputus") {
        manualDisconnect = true
        connGen.incrementAndGet()
        connectJob?.cancel()
        handshakeTimeoutJob?.cancel()
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        pushJob?.cancel()
        runCatching { ws?.close(1000, "disconnect") }
        ws = null
        sequenceNum = null
        _state.update {
            it.copy(
                connected = false,
                connecting = false,
                statusMessage = clearStatus,
            )
        }
    }

    private fun startConnectFlow(token: String) {
        manualDisconnect = false
        val gen = connGen.incrementAndGet()
        connectJob?.cancel()
        handshakeTimeoutJob?.cancel()
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        runCatching { ws?.close(1000, "reconnect") }
        ws = null
        sequenceNum = null

        _state.update {
            it.copy(
                connecting = true,
                connected = false,
                authInvalid = false,
                statusMessage = "Memverifikasi akun Discord...",
            )
        }

        connectJob = scope.launch {
            // 1. Validate token fast (~300ms) via Discord REST `/users/@me` so invalid/expired tokens fail immediately!
            val validation = validateTokenRest(token)
            if (connGen.get() != gen || manualDisconnect) return@launch
            when (validation) {
                is TokenCheck.Invalid -> {
                    _state.update {
                        it.copy(
                            connected = false,
                            connecting = false,
                            authInvalid = true,
                            username = null,
                            statusMessage = "Sesi Discord tidak valid atau kedaluwarsa (${validation.code}). Silakan masuk ulang.",
                        )
                    }
                    return@launch
                }
                is TokenCheck.Valid -> {
                    verifiedUsername = validation.username
                    _state.update {
                        it.copy(
                            authInvalid = false,
                            username = validation.username ?: it.username,
                            statusMessage = "Menghubungkan Gateway Discord...",
                        )
                    }
                }
                is TokenCheck.NetworkError -> {
                    // Transient error or blocked REST — still attempt Gateway directly
                    _state.update { it.copy(statusMessage = "Menghubungkan ke Discord...") }
                }
            }

            openGatewaySocket(gen, token)
        }
    }

    private sealed interface TokenCheck {
        data class Valid(val username: String?) : TokenCheck
        data class Invalid(val code: Int) : TokenCheck
        data class NetworkError(val reason: String) : TokenCheck
    }

    private suspend fun validateTokenRest(token: String): TokenCheck {
        val req = Request.Builder()
            .url("https://discord.com/api/v9/users/@me")
            .header("Authorization", token)
            .header("User-Agent", DISCORD_UA)
            .header("Accept", "application/json")
            .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8")
            .get()
            .build()
        return try {
            apiHttp.executeCancellable(req).use { resp ->
                when (resp.code) {
                    in 200..299 -> {
                        val raw = resp.body?.string().orEmpty()
                        val uname = runCatching {
                            val o = json.parseToJsonElement(raw).jsonObject
                            o["global_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: o["username"]?.jsonPrimitive?.contentOrNull
                        }.getOrNull()
                        TokenCheck.Valid(uname)
                    }
                    401, 403 -> TokenCheck.Invalid(resp.code)
                    else -> TokenCheck.NetworkError("HTTP ${resp.code}")
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            TokenCheck.NetworkError(e.message ?: "network")
        }
    }

    private fun openGatewaySocket(gen: Long, token: String) {
        if (connGen.get() != gen || manualDisconnect) return

        // 15-second handshake watchdog guarantees UI NEVER hangs permanently on "Menghubungkan..."
        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = scope.launch {
            delay(15_000L)
            if (connGen.get() == gen && !_state.value.connected && !manualDisconnect) {
                runCatching { Log.w(TAG, "Discord Gateway handshake timed out (gen=$gen)") }
                runCatching { ws?.close(1000, "handshake timeout") }
                ws = null
                _state.update {
                    it.copy(
                        connected = false,
                        connecting = false,
                        statusMessage = "Gateway Discord timeout. Mencoba ulang...",
                    )
                }
                if (latestSettings.discordRpcEnabled && !latestSettings.offlineMode) {
                    scheduleReconnect()
                }
            }
        }

        val req = Request.Builder()
            .url(GATEWAY_URL)
            .header("User-Agent", DISCORD_UA)
            .build()

        val socket = wsHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connGen.get() != gen) {
                    webSocket.close(1000, "stale")
                    return
                }
                runCatching { Log.d(TAG, "Discord Gateway socket opened (gen=$gen)") }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connGen.get() != gen) return
                runCatching { handleGatewayPacket(gen, webSocket, token, text) }
                    .onFailure { err ->
                        runCatching { Log.w(TAG, "Discord packet error (len=${text.length}): ${err.message}") }
                    }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                runCatching { Log.w(TAG, "Discord Gateway closing code=$code reason=$reason") }
                runCatching { webSocket.close(code, reason) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (connGen.get() != gen) return
                handshakeTimeoutJob?.cancel()
                heartbeatJob?.cancel()
                ws = null
                val code = response?.code
                val invalidAuth = code == 401 || code == 403
                val msg = if (invalidAuth) {
                    "Sesi Discord ditolak (HTTP $code). Silakan masuk ulang."
                } else {
                    "Terputus dari Discord (${t.message?.take(45) ?: "jaringan"})"
                }
                runCatching { Log.w(TAG, "Discord Gateway failure code=$code err=${t.message}") }
                _state.update { it.copy(connected = false, connecting = false, authInvalid = invalidAuth, statusMessage = msg) }
                if (!manualDisconnect && latestSettings.discordRpcEnabled && !latestSettings.offlineMode && !invalidAuth) {
                    scheduleReconnect()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                handshakeTimeoutJob?.cancel()
                heartbeatJob?.cancel()
                ws = null
                val invalidAuth = code == 4004
                val status = when {
                    invalidAuth -> "Sesi Discord ditolak (4004). Silakan masuk ulang."
                    manualDisconnect -> _state.value.statusMessage
                    else -> "Koneksi Discord ditutup ($code)"
                }
                runCatching { Log.w(TAG, "Discord Gateway closed code=$code reason=$reason") }
                _state.update { it.copy(connected = false, connecting = false, authInvalid = invalidAuth, statusMessage = status) }
                if (!manualDisconnect && !invalidAuth && latestSettings.discordRpcEnabled && !latestSettings.offlineMode) {
                    scheduleReconnect()
                }
            }
        })
        if (connGen.get() == gen) {
            ws = socket
        } else {
            socket.close(1000, "superseded")
        }
    }

    private fun handleGatewayPacket(gen: Long, webSocket: WebSocket, token: String, raw: String) {
        // Fast-path for potentially multi-MB READY dispatches so we never OOM or lag parsing 100+ guild JSON trees!
        if (raw.length > 64_000 && raw.contains("\"t\":\"READY\"")) {
            val seq = Regex(""""s"\s*:\s*(\d+)""").find(raw)?.groupValues?.get(1)?.toLongOrNull()
            if (seq != null) sequenceNum = seq
            val uname = verifiedUsername
                ?: Regex(""""global_name"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.get(1)
                ?: Regex(""""username"\s*:\s*"([^"]+)"""").find(raw)?.groupValues?.get(1)
            onGatewayReady(uname)
            return
        }

        // Ignore huge non-READY dispatches (e.g. GUILD_CREATE, READY_SUPPLEMENTAL) without full DOM parse
        if (raw.length > 64_000 && raw.contains("\"op\":0")) {
            val seq = Regex(""""s"\s*:\s*(\d+)""").find(raw)?.groupValues?.get(1)?.toLongOrNull()
            if (seq != null) sequenceNum = seq
            return
        }

        val obj = json.parseToJsonElement(raw).jsonObject
        obj["s"]?.jsonPrimitive?.longOrNull?.let { sequenceNum = it }
        val op = obj["op"]?.jsonPrimitive?.intOrNull ?: return
        val eventName = obj["t"]?.jsonPrimitive?.contentOrNull

        when (op) {
            10 -> { // HELLO
                val intervalMs = obj["d"]?.jsonObject?.get("heartbeat_interval")?.jsonPrimitive?.longOrNull ?: 41_250L
                runCatching { Log.d(TAG, "Discord HELLO received interval=${intervalMs}ms") }
                startHeartbeat(gen, webSocket, intervalMs)
                sendIdentify(webSocket, token)
            }
            0 -> { // DISPATCH
                if (eventName == "READY") {
                    val userObj = obj["d"]?.jsonObject?.get("user")?.jsonObject
                    val uname = userObj?.get("global_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: userObj?.get("username")?.jsonPrimitive?.contentOrNull
                        ?: verifiedUsername
                    onGatewayReady(uname)
                }
            }
            1 -> { // Heartbeat request
                sendHeartbeat(webSocket)
            }
            7, 9 -> { // Reconnect / Invalid session -> close cleanly, onClosed triggers single reconnect
                runCatching { Log.w(TAG, "Discord Gateway requested reconnect (op=$op)") }
                runCatching { webSocket.close(1000, "reconnecting") }
            }
        }
    }

    private fun onGatewayReady(username: String?) {
        handshakeTimeoutJob?.cancel()
        reconnectAttempts = 0
        val display = username ?: verifiedUsername
        runCatching { Log.d(TAG, "Discord READY! user=$display") }
        _state.update {
            it.copy(
                connected = true,
                connecting = false,
                authInvalid = false,
                username = display,
                statusMessage = if (!display.isNullOrBlank()) "Terhubung sebagai $display" else "Terhubung ke Discord",
            )
        }
        schedulePresencePush(delayMs = 250L)
    }

    private fun startHeartbeat(gen: Long, webSocket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay((intervalMs / 2L).coerceIn(2_000L, 15_000L))
            while (isActive && connGen.get() == gen) {
                sendHeartbeat(webSocket)
                delay(intervalMs.coerceAtLeast(10_000L))
            }
        }
    }

    private fun sendHeartbeat(webSocket: WebSocket) {
        val payload = buildJsonObject {
            put("op", 1)
            val seq = sequenceNum
            if (seq != null) put("d", seq) else put("d", JsonNull)
        }
        webSocket.send(payload.toString())
    }

    private fun sendIdentify(webSocket: WebSocket, token: String) {
        val payload = buildJsonObject {
            put("op", 2)
            put("d", buildJsonObject {
                put("token", token)
                put("capabilities", 16381)
                put("large_threshold", 50)
                put("properties", buildJsonObject {
                    put("os", "Android")
                    put("browser", "Discord Android")
                    put("device", "Android")
                })
                put("compress", false)
                put("presence", buildJsonObject {
                    put("status", "online")
                    put("since", 0)
                    put("activities", buildJsonArray {})
                    put("afk", false)
                })
            })
        }
        webSocket.send(payload.toString())
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val backoff = (5_000L shl reconnectAttempts.coerceAtMost(3)).coerceAtMost(45_000L)
            reconnectAttempts++
            delay(backoff)
            val token = loadToken() ?: return@launch
            if (!manualDisconnect && latestSettings.discordRpcEnabled && !latestSettings.offlineMode) {
                startConnectFlow(token)
            }
        }
    }

    private fun schedulePresencePush(delayMs: Long = 450L) {
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(delayMs)
            if (!_state.value.connected) return@launch

            val snap = latestPresence
            val settings = latestSettings
            if (snap == null || (!snap.isPlaying && !settings.discordShowWhenPaused)) {
                clearActivityNow()
                return@launch
            }

            val token = loadToken() ?: return@launch
            val coverUrl = snap.track.bestThumbUrl(544)
            val resolvedAsset = if (!coverUrl.isNullOrBlank() && coverUrl.startsWith("http")) {
                resolveExternalAsset(token, coverUrl)
            } else null

            // Re-read current live WebSocket AFTER suspending external-assets resolution!
            val liveWs = ws ?: return@launch
            if (!_state.value.connected) return@launch

            val packet = buildPresencePayload(
                snapshot = snap,
                appName = settings.discordAppName,
                showButtons = settings.discordShowButtons,
                resolvedLargeImage = resolvedAsset,
            )
            liveWs.send(packet.toString())
        }
    }

    private fun clearActivityNow() {
        val activeWs = ws ?: return
        val packet = buildJsonObject {
            put("op", 3)
            put("d", buildJsonObject {
                put("since", 0)
                put("activities", buildJsonArray {})
                put("status", "online")
                put("afk", false)
            })
        }
        runCatching { activeWs.send(packet.toString()) }
    }

    private suspend fun resolveExternalAsset(token: String, imageUrl: String): String? {
        externalAssetCache[imageUrl]?.let { return it }
        if (externalAssetCache.size > 80) externalAssetCache.clear()
        val body = buildJsonObject {
            put("urls", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(imageUrl)) })
        }
        val req = Request.Builder()
            .url("https://discord.com/api/v9/applications/$APPLICATION_ID/external-assets")
            .header("Authorization", token)
            .header("User-Agent", DISCORD_UA)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        return runCatching {
            apiHttp.executeCancellable(req).use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                val path = arr.firstOrNull()?.jsonObject?.get("external_asset_path")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: return@use null
                val mp = if (path.startsWith("mp:")) path else "mp:$path"
                externalAssetCache[imageUrl] = mp
                mp
            }
        }.onFailure {
            runCatching { Log.w(TAG, "Discord external-assets failed: ${it.message}") }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "DMusicDiscord"
        private const val KEY_TOKEN = "discord_token_b64_v1"
        const val APPLICATION_ID = "1521756469433991299"
        private const val GATEWAY_URL = "wss://gateway.discord.gg/?v=10&encoding=json"
        private const val DISCORD_UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        internal fun sanitizeToken(raw: String): String {
            var s = raw.trim()
            // Handle single or double JSON-encoded strings returned from WebView evaluateJavascript / localStorage
            repeat(3) {
                s = s.replace("\\\"", "\"").replace("\\\\", "\\").trim().trim('"', '\'', ' ', '\n', '\r', '\t')
            }
            if (s.startsWith("authorization:", ignoreCase = true)) {
                s = s.substring("authorization:".length).trim().trim('"', '\'', ' ')
            }
            if (s.startsWith("bearer ", ignoreCase = true)) {
                s = s.substring("bearer ".length).trim().trim('"', '\'', ' ')
            } else if (s.startsWith("bot ", ignoreCase = true)) {
                s = s.substring("bot ".length).trim().trim('"', '\'', ' ')
            }
            return s.trim('"', '\'', ' ', '\n', '\r', '\t')
        }

        /** Discord rejects activity strings shorter than 2 or longer than 128 characters. */
        internal fun normalizeDiscordField(text: String): String {
            var clean = text.trim().take(128)
            while (clean.length < 2) clean += "\u2800"
            return clean
        }

        internal fun buildPresencePayload(
            snapshot: DiscordPresenceSnapshot,
            appName: String,
            showButtons: Boolean,
            resolvedLargeImage: String?,
        ): JsonObject {
            val nowMs = System.currentTimeMillis()
            val track = snapshot.track
            val elapsedMs = if (snapshot.isPlaying) {
                (snapshot.positionMs + (nowMs - snapshot.updatedWallMs).coerceAtLeast(0L)).coerceAtLeast(0L)
            } else snapshot.positionMs.coerceAtLeast(0L)
            val startMs = nowMs - elapsedMs
            val endMs = if (snapshot.durationMs > 0L) startMs + snapshot.durationMs else null
            val displayName = appName.trim().ifBlank { "D'Music" }.take(64)

            val activity = buildJsonObject {
                put("name", displayName)
                put("type", 2) // LISTENING
                put("application_id", APPLICATION_ID)
                put("details", normalizeDiscordField(track.title))
                put("state", normalizeDiscordField(track.artistLine))
                if (snapshot.isPlaying) {
                    put("timestamps", buildJsonObject {
                        put("start", startMs)
                        if (endMs != null) put("end", endMs)
                    })
                }
                if (!resolvedLargeImage.isNullOrBlank() || !track.album?.name.isNullOrBlank()) {
                    put("assets", buildJsonObject {
                        if (!resolvedLargeImage.isNullOrBlank()) {
                            put("large_image", resolvedLargeImage)
                        }
                        val hover = track.album?.name?.takeIf { it.isNotBlank() } ?: track.title
                        put("large_text", normalizeDiscordField(hover))
                    })
                }
                if (showButtons && track.localUri == null && track.id.length == 11) {
                    val songUrl = "https://music.youtube.com/watch?v=${track.id}"
                    put("buttons", buildJsonArray {
                        add(kotlinx.serialization.json.JsonPrimitive("Dengarkan di YouTube Music"))
                    })
                    put("metadata", buildJsonObject {
                        put("button_urls", buildJsonArray {
                            add(kotlinx.serialization.json.JsonPrimitive(songUrl))
                        })
                    })
                }
            }

            return buildJsonObject {
                put("op", 3)
                put("d", buildJsonObject {
                    put("since", 0)
                    put("activities", buildJsonArray { add(activity) })
                    put("status", "online")
                    put("afk", false)
                })
            }
        }
    }
}

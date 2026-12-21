package com.dmusic.app.core.integrations

import android.content.Context
import android.util.Base64
import android.util.Log
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.executeCancellable
import com.dmusic.app.core.vault.UserSettings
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

data class DiscordRpcUiState(
    val hasToken: Boolean = false,
    val enabled: Boolean = false,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val username: String? = null,
    val statusMessage: String = "Belum terhubung",
)

data class DiscordPresenceSnapshot(
    val track: Track,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedWallMs: Long = System.currentTimeMillis(),
)

/**
 * Native Android Discord Rich Presence client over Discord Gateway v10 WebSocket
 * (`wss://gateway.discord.gg/?v=10&encoding=json`):
 * - Displays "Listening to <D'Music>" with live track title, artist, album cover art
 *   (resolved via Discord external-assets proxy), and live playback progress bar!
 * - Coalesces rapid track skips and automatically reconnects with heartbeat keepalive.
 * - Stores the user's Discord token strictly in app-private storage (never logged or exported).
 */
class DiscordRpcClient(
    context: Context,
    private val http: OkHttpClient,
) {
    private val prefs = context.getSharedPreferences("dmusic_discord_vault", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val apiHttp = http.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    private val externalAssetCache = ConcurrentHashMap<String, String>()

    @Volatile private var ws: WebSocket? = null
    @Volatile private var sequenceNum: Long? = null
    @Volatile private var heartbeatJob: Job? = null
    @Volatile private var reconnectJob: Job? = null
    @Volatile private var pushJob: Job? = null
    @Volatile private var latestSettings: UserSettings = UserSettings()
    @Volatile private var latestPresence: DiscordPresenceSnapshot? = null
    @Volatile private var manualDisconnect: Boolean = false
    @Volatile private var reconnectAttempts: Int = 0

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

    fun saveToken(rawToken: String) {
        val clean = sanitizeToken(rawToken)
        if (clean.length < 20) return
        val encoded = Base64.encodeToString(clean.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        prefs.edit().putString(KEY_TOKEN, encoded).commit()
        _state.update { it.copy(hasToken = true, statusMessage = "Token tersimpan, menghubungkan...") }
        if (latestSettings.discordRpcEnabled) {
            reconnectNow()
        }
    }

    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).commit()
        disconnect(clearStatus = "Keluar dari Discord")
        _state.update { it.copy(hasToken = false, username = null) }
    }

    fun updateSettings(settings: UserSettings) {
        val prev = latestSettings
        latestSettings = settings
        _state.update { it.copy(enabled = settings.discordRpcEnabled) }

        if (!settings.discordRpcEnabled) {
            if (_state.value.connected || _state.value.connecting) {
                clearActivityNow()
                disconnect(clearStatus = "Discord Rich Presence nonaktif")
            }
            return
        }

        val token = loadToken()
        if (token.isNullOrBlank()) {
            _state.update { it.copy(hasToken = false, connected = false, connecting = false, statusMessage = "Masuk Discord terlebih dahulu") }
            return
        }

        if (!_state.value.connected && !_state.value.connecting) {
            connect(token)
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
        if (!latestSettings.discordRpcEnabled) return
        val token = loadToken() ?: return
        if (!_state.value.connected && !_state.value.connecting) {
            connect(token)
            return
        }
        schedulePresencePush()
    }

    fun reconnectNow() {
        val token = loadToken() ?: return
        disconnect(clearStatus = "Menghubungkan ulang...")
        connect(token)
    }

    fun disconnect(clearStatus: String = "Terputus") {
        manualDisconnect = true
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

    private fun connect(token: String) {
        manualDisconnect = false
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        runCatching { ws?.close(1000, "reconnect") }
        ws = null
        sequenceNum = null

        _state.update { it.copy(connecting = true, connected = false, statusMessage = "Menghubungkan ke Discord...") }
        val req = Request.Builder()
            .url(GATEWAY_URL)
            .header("User-Agent", DISCORD_UA)
            .build()

        ws = apiHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { handleGatewayPacket(webSocket, token, text) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (ws !== webSocket) return
                heartbeatJob?.cancel()
                ws = null
                val code = response?.code
                val msg = if (code == 401 || code == 403) {
                    "Token Discord tidak valid atau kedaluwarsa"
                } else {
                    "Terputus dari Discord (${t.message?.take(40) ?: "jaringan"})"
                }
                _state.update { it.copy(connected = false, connecting = false, statusMessage = msg) }
                if (!manualDisconnect && latestSettings.discordRpcEnabled && code != 401) {
                    scheduleReconnect()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (ws !== webSocket) return
                heartbeatJob?.cancel()
                ws = null
                val invalidAuth = code == 4004
                val status = if (invalidAuth) {
                    "Token Discord ditolak (4004). Masuk ulang."
                } else if (manualDisconnect) {
                    _state.value.statusMessage
                } else {
                    "Koneksi Discord ditutup ($code)"
                }
                _state.update { it.copy(connected = false, connecting = false, statusMessage = status) }
                if (!manualDisconnect && !invalidAuth && latestSettings.discordRpcEnabled) {
                    scheduleReconnect()
                }
            }
        })
    }

    private fun handleGatewayPacket(webSocket: WebSocket, token: String, raw: String) {
        val obj = json.parseToJsonElement(raw).jsonObject
        obj["s"]?.jsonPrimitive?.longOrNull?.let { sequenceNum = it }
        val op = obj["op"]?.jsonPrimitive?.intOrNull ?: return
        val eventName = obj["t"]?.jsonPrimitive?.contentOrNull

        when (op) {
            10 -> { // HELLO
                val intervalMs = obj["d"]?.jsonObject?.get("heartbeat_interval")?.jsonPrimitive?.longOrNull ?: 41_250L
                startHeartbeat(webSocket, intervalMs)
                sendIdentify(webSocket, token)
            }
            0 -> { // DISPATCH
                if (eventName == "READY") {
                    reconnectAttempts = 0
                    val userObj = obj["d"]?.jsonObject?.get("user")?.jsonObject
                    val uname = userObj?.get("global_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: userObj?.get("username")?.jsonPrimitive?.contentOrNull
                    _state.update {
                        it.copy(
                            connected = true,
                            connecting = false,
                            username = uname,
                            statusMessage = if (uname != null) "Terhubung sebagai $uname" else "Terhubung ke Discord",
                        )
                    }
                    schedulePresencePush(delayMs = 200L)
                }
            }
            1 -> { // Heartbeat request
                sendHeartbeat(webSocket)
            }
            7, 9 -> { // Reconnect / Invalid session
                runCatching { webSocket.close(1000, "reconnecting") }
                if (!manualDisconnect && latestSettings.discordRpcEnabled) {
                    scheduleReconnect()
                }
            }
        }
    }

    private fun startHeartbeat(webSocket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay((intervalMs / 2L).coerceIn(2_000L, 15_000L))
            while (isActive && ws === webSocket) {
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
                put("capabilities", 65)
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
            if (!manualDisconnect && latestSettings.discordRpcEnabled) {
                connect(token)
            }
        }
    }

    private fun schedulePresencePush(delayMs: Long = 450L) {
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(delayMs)
            val activeWs = ws ?: return@launch
            if (!_state.value.connected) return@launch

            val snap = latestPresence
            val settings = latestSettings
            if (snap == null || (!snap.isPlaying && !settings.discordShowWhenPaused)) {
                clearActivityNow()
                return@launch
            }

            val token = loadToken() ?: return@launch
            val coverUrl = snap.track.bestThumbUrl(544)
            val resolvedAsset = if (!coverUrl.isNullOrBlank()) {
                resolveExternalAsset(token, coverUrl)
            } else null

            val packet = buildPresencePayload(
                snapshot = snap,
                appName = settings.discordAppName,
                showButtons = settings.discordShowButtons,
                resolvedLargeImage = resolvedAsset,
            )
            activeWs.send(packet.toString())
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
        private const val DISCORD_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0 Mobile Safari/537.36"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        internal fun sanitizeToken(raw: String): String =
            raw.trim().trim('"', '\'', ' ')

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

package com.dmusic.app.core.jam

import com.dmusic.app.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class JamMember(val id: String, val name: String)

data class JamUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val roomCode: String? = null,
    val isHost: Boolean = false,
    val myId: String? = null,
    val hostId: String? = null,
    val allowGuestControl: Boolean = false,
    val allowGuestQueue: Boolean = true,
    val members: List<JamMember> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

/**
 * Listen Together ("Jam") WebSocket client 100% wire-compatible with ytm-rs's
 * `src/jam.rs` & Cloudflare Durable Object relay `server/src/lib.rs`:
 * - Connects to `<server>/jam/<CODE>?create=<0|1>&name=<URL_ENCODED>&v=1`
 * - Uses text `"ping"` / `"pong"` keepalives + `{"t":"ping","c":...}` clock drift compensation
 * - No audio goes through the relay; only tiny JSON playback sync messages
 */
class JamClient(
    private val http: OkHttpClient,
    private val onRemoteSync: (videoId: String, positionMs: Long, playing: Boolean) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wsHttp = http.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val connGen = AtomicLong(0L)
    private val clockOffsetMs = AtomicLong(0L)
    @Volatile private var bestRttMs: Long = Long.MAX_VALUE
    @Volatile private var ws: WebSocket? = null
    private var keepaliveJob: Job? = null
    private var clockSyncJob: Job? = null

    private val _state = MutableStateFlow(JamUiState())
    val state: StateFlow<JamUiState> = _state.asStateFlow()

    fun createRoom(serverUrl: String, displayName: String) {
        val code = generateCode()
        connect(serverUrl, code, create = true, name = displayName.ifBlank { "Host D'Music" })
    }

    fun joinRoom(serverUrl: String, rawCode: String, displayName: String): Boolean {
        val code = normalizeCode(rawCode) ?: run {
            _state.value = JamUiState(
                statusMessage = "Kode room harus 6 karakter valid (tanpa 0, O, 1, I, L).",
                isError = true,
            )
            return false
        }
        connect(serverUrl, code, create = false, name = displayName.ifBlank { "Tamu D'Music" })
        return true
    }

    private fun connect(serverUrl: String, code: String, create: Boolean, name: String) {
        disconnectInternal(sendBye = false, sendEnd = false)
        val gen = connGen.incrementAndGet()
        bestRttMs = Long.MAX_VALUE
        clockOffsetMs.set(0L)

        val url = buildJamWebSocketUrl(serverUrl, code, create, name)
        val req = runCatching {
            Request.Builder()
                .url(url)
                .header("User-Agent", "DMusicAndroid/Jam-v1")
                .build()
        }.getOrElse {
            _state.value = JamUiState(
                statusMessage = "URL server relay tidak valid. Gunakan wss://jam.aerimusic.app",
                isError = true,
            )
            return
        }

        _state.value = JamUiState(
            connecting = true,
            roomCode = code,
            isHost = create,
            statusMessage = if (create) "Membuat room $code..." else "Menghubungkan ke room $code...",
            isError = false,
        )

        val socket = wsHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connGen.get() != gen) {
                    webSocket.close(1000, "stale")
                    return
                }
                startKeepalive(webSocket, gen)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connGen.get() != gen) return
                if (text == "pong") return
                runCatching {
                    handleMessage(webSocket, gen, json.parseToJsonElement(text).jsonObject)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                runCatching { webSocket.close(code, reason) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (connGen.get() != gen) return
                stopTimers()
                ws = null
                val httpCode = response?.code
                val msg = when {
                    httpCode == 404 -> "Server relay menolak path /jam/ (HTTP 404). Pastikan URL server adalah wss://jam.aerimusic.app"
                    httpCode == 400 -> "Kode room tidak valid (HTTP 400)."
                    httpCode != null -> "Gagal terhubung ke server relay (HTTP $httpCode)."
                    t.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                        "Server relay tidak terjangkau. Periksa koneksi internet Anda."
                    else -> t.message ?: "Koneksi ke room gagal."
                }
                _state.value = _state.value.copy(
                    connected = false,
                    connecting = false,
                    statusMessage = msg,
                    isError = true,
                )
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                stopTimers()
                ws = null
                val current = _state.value
                if (!current.isError || current.connected) {
                    _state.value = JamUiState(
                        statusMessage = reason.takeIf { it.isNotBlank() && it != "bye" } ?: "Koneksi room ditutup",
                        isError = false,
                    )
                }
            }
        })
        if (connGen.get() == gen) ws = socket else socket.close(1000, "superseded")
    }

    private fun startKeepalive(socket: WebSocket, gen: Long) {
        keepaliveJob?.cancel()
        keepaliveJob = mainScope.launch(Dispatchers.IO) {
            while (isActive && connGen.get() == gen) {
                delay(25_000L)
                if (connGen.get() != gen) break
                runCatching { socket.send("ping") }
            }
        }
    }

    private fun startClockSyncPings(socket: WebSocket, gen: Long) {
        clockSyncJob?.cancel()
        clockSyncJob = mainScope.launch(Dispatchers.IO) {
            repeat(4) {
                if (!isActive || connGen.get() != gen) return@launch
                delay(220L)
                val ping = buildJsonObject {
                    put("t", "ping")
                    put("c", System.currentTimeMillis())
                }
                runCatching { socket.send(ping.toString()) }
            }
        }
    }

    private fun stopTimers() {
        keepaliveJob?.cancel()
        keepaliveJob = null
        clockSyncJob?.cancel()
        clockSyncJob = null
    }

    fun sendHostState(queue: List<Track>, index: Int, videoId: String, positionMs: Long, playing: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        val payload = buildJsonObject {
            put("t", "state")
            put("index", index.coerceAtLeast(0))
            put("vid", videoId)
            put("pos", positionMs.coerceAtLeast(0L))
            put("playing", playing)
            put("queue", buildJsonArray {
                queue.take(50).forEach { t ->
                    if (isValidVideoId(t.id)) {
                        add(buildJsonObject {
                            put("id", t.id)
                            put("title", t.title)
                            put("artists", buildJsonArray {
                                t.artists.forEach { a ->
                                    add(buildJsonObject {
                                        put("name", a.name)
                                        a.id?.let { put("id", it) }
                                    })
                                }
                            })
                            put("thumbs", buildJsonArray {
                                t.thumbs.take(2).forEach { th ->
                                    if (th.url.startsWith("https://")) {
                                        add(buildJsonObject {
                                            put("url", th.url)
                                            put("width", th.width)
                                            put("height", th.height)
                                        })
                                    }
                                }
                            })
                        })
                    }
                }
            })
        }
        ws?.send(payload.toString())
    }

    fun sendHostTick(videoId: String, positionMs: Long, playing: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        val payload = buildJsonObject {
            put("t", "tick")
            put("vid", videoId)
            put("pos", positionMs.coerceAtLeast(0L))
            put("playing", playing)
        }
        ws?.send(payload.toString())
    }

    fun setGuestPermissions(allowControl: Boolean, allowQueue: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        ws?.send(buildJsonObject {
            put("t", "control")
            put("on", allowControl)
            put("queue", allowQueue)
        }.toString())
        _state.value = _state.value.copy(
            allowGuestControl = allowControl,
            allowGuestQueue = allowQueue,
        )
    }

    fun endRoom() {
        disconnectInternal(sendBye = false, sendEnd = true)
        _state.value = JamUiState(statusMessage = "Room diakhiri")
    }

    fun leave() {
        disconnectInternal(sendBye = true, sendEnd = false)
        _state.value = JamUiState()
    }

    private fun disconnectInternal(sendBye: Boolean, sendEnd: Boolean) {
        connGen.incrementAndGet()
        stopTimers()
        val live = ws
        ws = null
        if (live != null) {
            if (sendEnd) runCatching { live.send("""{"t":"end"}""") }
            else if (sendBye) runCatching { live.send("""{"t":"bye"}""") }
            runCatching { live.close(1000, "bye") }
        }
    }

    private fun handleMessage(socket: WebSocket, gen: Long, msg: JsonObject) {
        when (msg["t"]?.jsonPrimitive?.contentOrNull) {
            "welcome" -> {
                val you = msg["you"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val host = msg["host"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val members = parseMembers(msg)
                msg["now"]?.jsonPrimitive?.longOrNull?.let { serverNow ->
                    clockOffsetMs.set(serverNow - System.currentTimeMillis())
                }
                _state.value = _state.value.copy(
                    connected = true,
                    connecting = false,
                    myId = you,
                    hostId = host,
                    isHost = you.isNotBlank() && you == host,
                    allowGuestControl = msg["control"]?.jsonPrimitive?.booleanOrNull == true,
                    allowGuestQueue = msg["queue"]?.jsonPrimitive?.booleanOrNull != false,
                    members = members,
                    statusMessage = "Terhubung (${members.size} pendengar)",
                    isError = false,
                )
                startClockSyncPings(socket, gen)
                msg["state"]?.jsonObject?.let(::applyRemoteTickOrState)
                msg["tick"]?.jsonObject?.let(::applyRemoteTickOrState)
            }
            "pong" -> {
                val c = msg["c"]?.jsonPrimitive?.longOrNull ?: return
                val s = msg["s"]?.jsonPrimitive?.longOrNull ?: return
                val now = System.currentTimeMillis()
                val rtt = (now - c).coerceAtLeast(0L)
                if (rtt < bestRttMs) {
                    bestRttMs = rtt
                    clockOffsetMs.set(s - (c + rtt / 2L))
                }
            }
            "members" -> {
                val host = msg["host"]?.jsonPrimitive?.contentOrNull ?: _state.value.hostId
                val members = parseMembers(msg)
                _state.value = _state.value.copy(
                    hostId = host,
                    isHost = _state.value.myId != null && _state.value.myId == host,
                    members = members,
                    statusMessage = "${members.size} pendengar di room",
                    isError = false,
                )
            }
            "control" -> {
                _state.value = _state.value.copy(
                    allowGuestControl = msg["on"]?.jsonPrimitive?.booleanOrNull == true,
                    allowGuestQueue = msg["queue"]?.jsonPrimitive?.booleanOrNull != false,
                )
            }
            "state", "tick" -> {
                if (!_state.value.isHost) {
                    applyRemoteTickOrState(msg)
                }
            }
            "ended" -> {
                disconnectInternal(sendBye = false, sendEnd = false)
                _state.value = JamUiState(statusMessage = "Host telah mengakhiri sesi Listen Together")
            }
            "error" -> {
                val errCode = msg["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawMsg = msg["msg"]?.jsonPrimitive?.contentOrNull
                val friendly = when (errCode) {
                    "not_found" -> "Room tidak ditemukan. Periksa kode room dari host."
                    "taken" -> "Kode room sedang digunakan, silakan coba buat lagi."
                    "full" -> "Room sudah penuh (maksimal 16 pendengar)."
                    "bad" -> "Format permintaan room tidak valid."
                    "denied" -> rawMsg ?: "Host belum mengizinkan kontrol dari tamu."
                    "rate" -> "Terlalu banyak permintaan, tunggu sebentar."
                    else -> rawMsg ?: errCode.ifBlank { "Terjadi kesalahan pada sesi Jam." }
                }
                val isFatal = errCode !in setOf("denied", "rate")
                if (isFatal) {
                    disconnectInternal(sendBye = false, sendEnd = false)
                    _state.value = JamUiState(statusMessage = friendly, isError = true)
                } else {
                    _state.value = _state.value.copy(statusMessage = friendly, isError = false)
                }
            }
        }
    }

    private fun applyRemoteTickOrState(obj: JsonObject) {
        val vid = obj["vid"]?.jsonPrimitive?.contentOrNull?.takeIf { isValidVideoId(it) } ?: return
        val basePos = obj["pos"]?.jsonPrimitive?.longOrNull ?: 0L
        val playing = obj["playing"]?.jsonPrimitive?.booleanOrNull ?: false
        val ts = obj["ts"]?.jsonPrimitive?.longOrNull
        val adjustedPos = if (playing && ts != null) {
            val ageMs = ((System.currentTimeMillis() + clockOffsetMs.get()) - ts).coerceIn(0L, 60_000L)
            basePos + ageMs
        } else {
            basePos
        }
        mainScope.launch {
            onRemoteSync(vid, adjustedPos, playing)
        }
    }

    private fun parseMembers(obj: JsonObject): List<JamMember> =
        obj["members"]?.jsonArray.orEmpty().mapNotNull { elem ->
            val o = elem.jsonObject
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Pendengar"
            JamMember(id, name)
        }

    companion object {
        const val DEFAULT_RELAY_URL = "wss://jam.aerimusic.app"
        const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun generateCode(): String = buildString(6) {
            repeat(6) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }

        fun normalizeCode(raw: String): String? {
            val cleaned = raw.filter { !it.isWhitespace() && it != '-' }.uppercase()
            val key = if (cleaned.length == 8 && cleaned.startsWith("JM")) cleaned.drop(2) else cleaned
            return key.takeIf { it.length == 6 && it.all { ch -> ch in ALPHABET } }
        }

        fun formatCodeForDisplay(code: String): String {
            val clean = code.uppercase().trim()
            return if (clean.length == 6) "${clean.substring(0, 3)}-${clean.substring(3)}" else clean
        }

        fun shareLink(code: String): String = "https://aerimusic.app/jam/?c=${code.uppercase().trim()}"

        fun buildJamWebSocketUrl(
            serverUrl: String,
            code: String,
            create: Boolean,
            name: String,
        ): String {
            var base = serverUrl.trim().trimEnd('/')
            if (base.isBlank()) base = DEFAULT_RELAY_URL
            if (base.startsWith("https://", ignoreCase = true)) {
                base = "wss://" + base.substring(8)
            } else if (base.startsWith("http://", ignoreCase = true)) {
                base = "ws://" + base.substring(7)
            } else if (!base.startsWith("ws://", ignoreCase = true) && !base.startsWith("wss://", ignoreCase = true)) {
                base = "wss://$base"
            }
            // Strip trailing /jam or /room if a user accidentally pasted a path
            if (base.endsWith("/jam", ignoreCase = true)) base = base.dropLast(4)
            if (base.endsWith("/room", ignoreCase = true)) base = base.dropLast(5)
            val safeName = name.trim().take(24).ifBlank { "D'Music" }
            val encodedName = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
            val createFlag = if (create) "1" else "0"
            return "$base/jam/$code?create=$createFlag&name=$encodedName&v=1"
        }

        fun isValidVideoId(id: String): Boolean =
            id.length == 11 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}

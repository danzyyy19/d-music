package com.dmusic.app.core.jam

import android.util.Log
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Thumb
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
import kotlinx.serialization.json.intOrNull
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

data class JamRemoteSync(
    val videoId: String,
    val positionMs: Long,
    val playing: Boolean,
    val queue: List<Track>? = null,
    val index: Int? = null,
)

data class JamGuestRequest(
    val fromId: String,
    val fromName: String,
    val kind: String,
    val posMs: Long? = null,
    val index: Int? = null,
    val track: Track? = null,
)

data class JamUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val reconnecting: Boolean = false,
    val roomCode: String? = null,
    val isHost: Boolean = false,
    val myId: String? = null,
    val hostId: String? = null,
    val allowGuestControl: Boolean = false,
    val allowGuestQueue: Boolean = true,
    val karaokeMode: Boolean = false,
    val members: List<JamMember> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false,
)

/**
 * Listen Together ("Jam") WebSocket client 100% wire-compatible with ytm-rs's
 * `src/jam.rs` & Cloudflare Durable Object relay `server/src/lib.rs`:
 * - Connects to `<server>/jam/<CODE>?create=<0|1>&name=<URL_ENCODED>&v=1`
 * - Sends valid `"state"` frames including required `"by": {}` & YouTube-only `thumbs`
 * - Full queue + cover metadata sync, clock-offset compensation, guest requests (`req`),
 *   host broadcast on join, and automatic reconnection on transient network drops
 */
class JamClient(
    private val http: OkHttpClient,
    private val onRemoteSync: (JamRemoteSync) -> Unit,
    private val onHostShouldBroadcast: () -> Unit = {},
    private val onGuestRequestForHost: (JamGuestRequest) -> Unit = {},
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
    @Volatile private var userEndedSession = false
    @Volatile private var lastServerUrl: String = DEFAULT_RELAY_URL
    @Volatile private var lastRoomCode: String? = null
    @Volatile private var lastDisplayName: String = "D'Music"
    @Volatile private var reconnectAttempt = 0
    private var keepaliveJob: Job? = null
    private var clockSyncJob: Job? = null
    private var reconnectJob: Job? = null

    private val _state = MutableStateFlow(JamUiState())
    val state: StateFlow<JamUiState> = _state.asStateFlow()

    fun createRoom(serverUrl: String, displayName: String) {
        val code = generateCode()
        userEndedSession = false
        reconnectAttempt = 0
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
        userEndedSession = false
        reconnectAttempt = 0
        connect(serverUrl, code, create = false, name = displayName.ifBlank { "Tamu D'Music" })
        return true
    }

    fun setKaraokeMode(enabled: Boolean) {
        _state.value = _state.value.copy(karaokeMode = enabled)
    }

    private fun connect(serverUrl: String, code: String, create: Boolean, name: String, isReconnect: Boolean = false) {
        disconnectInternal(sendBye = false, sendEnd = false, cancelReconnect = !isReconnect)
        lastServerUrl = serverUrl
        lastRoomCode = code
        lastDisplayName = name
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

        val prev = _state.value
        _state.value = if (isReconnect) {
            prev.copy(
                connected = false,
                connecting = true,
                reconnecting = true,
                statusMessage = "Menyambungkan kembali ke room ${formatCodeForDisplay(code)}...",
                isError = false,
            )
        } else {
            JamUiState(
                connecting = true,
                roomCode = code,
                isHost = create,
                statusMessage = if (create) "Membuat room ${formatCodeForDisplay(code)}..." else "Menghubungkan ke room ${formatCodeForDisplay(code)}...",
                isError = false,
            )
        }

        val socket = wsHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connGen.get() != gen) {
                    webSocket.close(1000, "stale")
                    return
                }
                reconnectAttempt = 0
                startKeepalive(webSocket, gen)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connGen.get() != gen) return
                if (text == "pong") return
                runCatching {
                    handleMessage(webSocket, gen, json.parseToJsonElement(text).jsonObject)
                }.onFailure { err ->
                    runCatching { Log.w(TAG, "Failed parsing Jam message: ${err.message}") }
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
                if (!userEndedSession && httpCode == null && lastRoomCode != null && reconnectAttempt < 6) {
                    scheduleReconnect(gen)
                    return
                }
                val msg = when {
                    httpCode == 404 -> "Server relay menolak path /jam/ (HTTP 404). Pastikan URL server adalah wss://jam.aerimusic.app"
                    httpCode == 400 -> "Kode room tidak valid (HTTP 400)."
                    httpCode != null -> "Gagal terhubung ke server relay (HTTP $httpCode)."
                    t.message?.contains("Unable to resolve host", ignoreCase = true) == true ->
                        "Server relay tidak terjangkau. Periksa koneksi internet Anda."
                    else -> t.message ?: "Koneksi ke room terputus."
                }
                _state.value = _state.value.copy(
                    connected = false,
                    connecting = false,
                    reconnecting = false,
                    statusMessage = msg,
                    isError = true,
                )
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                stopTimers()
                ws = null
                val isRejection = code in 4000..4099 || reason in setOf("not_found", "taken", "full", "ended", "bye")
                if (!userEndedSession && !isRejection && lastRoomCode != null && reconnectAttempt < 6) {
                    scheduleReconnect(gen)
                    return
                }
                val current = _state.value
                if (!current.isError || current.connected) {
                    _state.value = JamUiState(
                        statusMessage = reason.takeIf { it.isNotBlank() && it != "bye" && it != "ended" }
                            ?: if (reason == "ended") "Host telah mengakhiri sesi" else "Koneksi room ditutup",
                        isError = false,
                    )
                }
            }
        })
        if (connGen.get() == gen) ws = socket else socket.close(1000, "superseded")
    }

    private fun scheduleReconnect(expectedGen: Long) {
        val code = lastRoomCode ?: return
        reconnectAttempt++
        val delayMs = (1_500L * (1L shl (reconnectAttempt - 1).coerceAtMost(3))).coerceAtMost(10_000L)
        _state.value = _state.value.copy(
            connected = false,
            connecting = true,
            reconnecting = true,
            statusMessage = "Koneksi terputus, menyambung ulang (${reconnectAttempt}/6)...",
            isError = false,
        )
        reconnectJob?.cancel()
        reconnectJob = mainScope.launch {
            delay(delayMs)
            if (userEndedSession || connGen.get() != expectedGen) return@launch
            connect(lastServerUrl, code, create = false, name = lastDisplayName, isReconnect = true)
        }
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
                delay(200L)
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

    /**
     * Broadcasts full Host playback state & queue to relay.
     * Matches `server/src/lib.rs::valid_state`:
     * - `vid`: 11-char YouTube videoId or ""
     * - `pos`: non-negative ms
     * - `playing`: boolean
     * - `index`: index into filtered `queue`
     * - `queue`: only tracks with valid 11-char YouTube IDs & YouTube image host HTTPS thumbs
     * - `by`: required JSON object `{}`!
     */
    fun sendHostState(queue: List<Track>, index: Int, videoId: String, positionMs: Long, playing: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        val payload = buildHostStatePayload(queue, index, videoId, positionMs, playing) ?: return
        ws?.send(payload.toString())
    }

    fun sendHostTick(videoId: String, positionMs: Long, playing: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        val safeVid = if (isValidVideoId(videoId)) videoId else ""
        val payload = buildJsonObject {
            put("t", "tick")
            put("vid", safeVid)
            put("pos", positionMs.coerceAtLeast(0L))
            put("playing", playing)
        }
        ws?.send(payload.toString())
    }

    fun sendGuestCommand(
        kind: String,
        posMs: Long? = null,
        index: Int? = null,
        track: Track? = null,
    ): Boolean {
        val st = _state.value
        if (!st.connected || st.isHost) return false
        val isControl = kind in setOf("toggle", "skip", "prev", "seek", "jump")
        if (isControl && !st.allowGuestControl) return false
        if (!isControl && !st.allowGuestQueue) return false

        val cmd = buildJsonObject {
            put("k", kind)
            if (kind == "seek" && posMs != null) put("pos", posMs.coerceAtLeast(0L))
            if (kind == "jump" && index != null) put("index", index.coerceAtLeast(0))
            if ((kind == "add" || kind == "next") && track != null && isValidVideoId(track.id)) {
                put("track", encodeTrackForRelay(track))
            }
        }
        val req = buildJsonObject {
            put("t", "req")
            put("cmd", cmd)
        }
        return ws?.send(req.toString()) == true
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
        userEndedSession = true
        lastRoomCode = null
        disconnectInternal(sendBye = false, sendEnd = true, cancelReconnect = true)
        _state.value = JamUiState(statusMessage = "Room diakhiri")
    }

    fun leave() {
        userEndedSession = true
        lastRoomCode = null
        disconnectInternal(sendBye = true, sendEnd = false, cancelReconnect = true)
        _state.value = JamUiState()
    }

    private fun disconnectInternal(sendBye: Boolean, sendEnd: Boolean, cancelReconnect: Boolean) {
        connGen.incrementAndGet()
        stopTimers()
        if (cancelReconnect) {
            reconnectJob?.cancel()
            reconnectJob = null
        }
        val live = ws
        ws = null
        if (live != null) {
            if (sendEnd) runCatching { live.send("""{"t":"end"}""") }
            else if (sendBye) runCatching { live.send("""{"t":"bye"}""") }
            runCatching { live.close(1000, if (sendEnd) "ended" else "bye") }
        }
    }

    private fun handleMessage(socket: WebSocket, gen: Long, msg: JsonObject) {
        when (msg["t"]?.jsonPrimitive?.contentOrNull) {
            "welcome" -> {
                val you = msg["you"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val host = msg["host"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val members = parseMembers(msg)
                val amHost = you.isNotBlank() && you == host
                msg["now"]?.jsonPrimitive?.longOrNull?.let { serverNow ->
                    clockOffsetMs.set(serverNow - System.currentTimeMillis())
                }
                _state.value = _state.value.copy(
                    connected = true,
                    connecting = false,
                    reconnecting = false,
                    myId = you,
                    hostId = host,
                    isHost = amHost,
                    allowGuestControl = msg["control"]?.jsonPrimitive?.booleanOrNull == true,
                    allowGuestQueue = msg["queue"]?.jsonPrimitive?.booleanOrNull != false,
                    members = members,
                    statusMessage = "Terhubung (${members.size} pendengar)",
                    isError = false,
                )
                startClockSyncPings(socket, gen)
                if (amHost) {
                    // Immediately push current song & queue so room storage has fresh state for anyone joining!
                    mainScope.launch { onHostShouldBroadcast() }
                } else {
                    // Apply latest full state first (gives Guest real queue + artwork), then newer tick playhead if present
                    val stateObj = msg["state"] as? JsonObject
                    val tickObj = msg["tick"] as? JsonObject
                    if (stateObj != null) {
                        val stateTs = stateObj["ts"]?.jsonPrimitive?.longOrNull ?: 0L
                        val tickTs = tickObj?.get("ts")?.jsonPrimitive?.longOrNull ?: 0L
                        if (tickObj != null && tickTs >= stateTs) {
                            // Merge full queue from state with fresher playhead from tick!
                            applyRemoteSyncObject(stateObj, overridePlayhead = tickObj)
                        } else {
                            applyRemoteSyncObject(stateObj)
                        }
                    } else if (tickObj != null) {
                        applyRemoteSyncObject(tickObj)
                    }
                }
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
                val prevCount = _state.value.members.size
                val host = msg["host"]?.jsonPrimitive?.contentOrNull ?: _state.value.hostId
                val members = parseMembers(msg)
                val amHost = _state.value.myId != null && _state.value.myId == host
                _state.value = _state.value.copy(
                    hostId = host,
                    isHost = amHost,
                    members = members,
                    statusMessage = "${members.size} pendengar di room",
                    isError = false,
                )
                // When a newcomer joins, Host immediately broadcasts fresh state + playhead so they sync in <1s!
                if (amHost && members.size > prevCount) {
                    mainScope.launch { onHostShouldBroadcast() }
                }
            }
            "control" -> {
                _state.value = _state.value.copy(
                    allowGuestControl = msg["on"]?.jsonPrimitive?.booleanOrNull == true,
                    allowGuestQueue = msg["queue"]?.jsonPrimitive?.booleanOrNull != false,
                )
            }
            "state", "tick" -> {
                if (!_state.value.isHost) {
                    applyRemoteSyncObject(msg)
                }
            }
            "req" -> {
                if (_state.value.isHost) {
                    val fromId = msg["from"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val fromName = msg["name"]?.jsonPrimitive?.contentOrNull ?: "Tamu"
                    val cmd = msg["cmd"] as? JsonObject ?: return
                    val kind = cmd["k"]?.jsonPrimitive?.contentOrNull ?: return
                    val posMs = cmd["pos"]?.jsonPrimitive?.longOrNull
                    val idx = cmd["index"]?.jsonPrimitive?.intOrNull
                    val track = (cmd["track"] as? JsonObject)?.let(::parseRelayTrack)
                    mainScope.launch {
                        onGuestRequestForHost(
                            JamGuestRequest(
                                fromId = fromId,
                                fromName = fromName,
                                kind = kind,
                                posMs = posMs,
                                index = idx,
                                track = track,
                            )
                        )
                    }
                }
            }
            "ended" -> {
                userEndedSession = true
                lastRoomCode = null
                disconnectInternal(sendBye = false, sendEnd = false, cancelReconnect = true)
                _state.value = JamUiState(statusMessage = "Host telah mengakhiri sesi Dengarkan Bersama")
            }
            "error" -> {
                val errCode = msg["code"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawMsg = msg["msg"]?.jsonPrimitive?.contentOrNull
                runCatching { Log.w(TAG, "Jam relay error code=$errCode msg=$rawMsg") }
                val friendly = when (errCode) {
                    "not_found" -> "Room tidak ditemukan. Periksa kode room dari host."
                    "taken" -> "Kode room sedang digunakan, silakan coba buat lagi."
                    "full" -> "Room sudah penuh (maksimal 16 pendengar)."
                    "bad" -> "Format sinkronisasi ditolak server (${rawMsg ?: "bad"})."
                    "denied" -> rawMsg ?: "Host belum mengizinkan kontrol dari tamu."
                    "rate" -> "Terlalu banyak permintaan, tunggu sebentar."
                    else -> rawMsg ?: errCode.ifBlank { "Terjadi kesalahan pada sesi Jam." }
                }
                // ONLY room-entry rejections are fatal! Never kill an active room on transient bad/denied/rate!
                val isFatal = errCode in setOf("not_found", "taken", "full")
                if (isFatal) {
                    userEndedSession = true
                    lastRoomCode = null
                    disconnectInternal(sendBye = false, sendEnd = false, cancelReconnect = true)
                    _state.value = JamUiState(statusMessage = friendly, isError = true)
                } else {
                    _state.value = _state.value.copy(statusMessage = friendly, isError = false)
                }
            }
        }
    }

    private fun applyRemoteSyncObject(obj: JsonObject, overridePlayhead: JsonObject? = null) {
        val src = overridePlayhead ?: obj
        val vid = src["vid"]?.jsonPrimitive?.contentOrNull?.takeIf { isValidVideoId(it) } ?: return
        val basePos = src["pos"]?.jsonPrimitive?.longOrNull ?: 0L
        val playing = src["playing"]?.jsonPrimitive?.booleanOrNull ?: false
        val ts = src["ts"]?.jsonPrimitive?.longOrNull
        val adjustedPos = if (playing && ts != null) {
            val ageMs = ((System.currentTimeMillis() + clockOffsetMs.get()) - ts).coerceIn(0L, 60_000L)
            basePos + ageMs
        } else {
            basePos
        }
        val queue = obj["queue"]?.jsonArray?.mapNotNull { elem ->
            (elem as? JsonObject)?.let(::parseRelayTrack)
        }?.takeIf { it.isNotEmpty() }
        val idx = obj["index"]?.jsonPrimitive?.intOrNull

        mainScope.launch {
            onRemoteSync(
                JamRemoteSync(
                    videoId = vid,
                    positionMs = adjustedPos,
                    playing = playing,
                    queue = queue,
                    index = idx,
                )
            )
        }
    }

    private fun parseRelayTrack(o: JsonObject): Track? {
        val id = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf { isValidVideoId(it) } ?: return null
        val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Lagu Jam"
        val artists = o["artists"]?.jsonArray.orEmpty().mapNotNull { a ->
            val ao = a as? JsonObject ?: return@mapNotNull null
            val name = ao["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Link(name, ao["id"]?.jsonPrimitive?.contentOrNull)
        }
        val thumbs = o["thumbs"]?.jsonArray.orEmpty().mapNotNull { th ->
            val to = th as? JsonObject ?: return@mapNotNull null
            val u = to["url"]?.jsonPrimitive?.contentOrNull?.takeIf { isAllowedRelayImageUrl(it) } ?: return@mapNotNull null
            Thumb(u, to["width"]?.jsonPrimitive?.intOrNull ?: 544, to["height"]?.jsonPrimitive?.intOrNull ?: 544)
        }.ifEmpty {
            listOf(Thumb("https://i.ytimg.com/vi/$id/hqdefault.jpg", 480, 360))
        }
        val dur = o["duration_secs"]?.jsonPrimitive?.intOrNull ?: o["durationSec"]?.jsonPrimitive?.intOrNull
        return Track(
            id = id,
            title = title,
            artists = artists,
            durationSec = dur,
            thumbs = thumbs,
        )
    }

    private fun parseMembers(obj: JsonObject): List<JamMember> =
        obj["members"]?.jsonArray.orEmpty().mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Pendengar"
            JamMember(id, name)
        }

    companion object {
        private const val TAG = "DMusicJam"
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

        fun isValidVideoId(id: String): Boolean =
            id.length == 11 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }

        internal fun isAllowedRelayImageUrl(url: String): Boolean {
            if (!url.startsWith("https://")) return false
            val host = url.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore('#')
            if (host.isBlank() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return false
            return host == "ytimg.com" || host.endsWith(".ytimg.com") ||
                host == "googleusercontent.com" || host.endsWith(".googleusercontent.com") ||
                host == "ggpht.com" || host.endsWith(".ggpht.com")
        }

        internal fun encodeTrackForRelay(t: Track): JsonObject = buildJsonObject {
            put("id", t.id)
            put("title", t.title)
            t.durationSec?.let { put("duration_secs", it) }
            put("artists", buildJsonArray {
                t.artists.forEach { a ->
                    add(buildJsonObject {
                        put("name", a.name)
                        a.id?.let { put("id", it) }
                    })
                }
            })
            put("thumbs", buildJsonArray {
                t.thumbs.filter { isAllowedRelayImageUrl(it.url) }.take(2).forEach { th ->
                    add(buildJsonObject {
                        put("url", th.url)
                        put("width", th.width)
                        put("height", th.height)
                    })
                }
            })
        }

        /**
         * Builds a relay-validated `"state"` JSON frame guaranteed to pass `server/src/lib.rs::valid_state`.
         */
        internal fun buildHostStatePayload(
            queue: List<Track>,
            index: Int,
            videoId: String,
            positionMs: Long,
            playing: Boolean,
        ): JsonObject? {
            val validTracks = queue.filter { isValidVideoId(it.id) }.take(50)
            val safeVid = if (isValidVideoId(videoId)) videoId else ""
            if (safeVid.isEmpty() && validTracks.isEmpty()) return null
            val mappedIdx = if (safeVid.isNotEmpty()) {
                validTracks.indexOfFirst { it.id == safeVid }.let { if (it >= 0) it else index.coerceIn(0, (validTracks.size - 1).coerceAtLeast(0)) }
            } else {
                index.coerceIn(0, (validTracks.size - 1).coerceAtLeast(0))
            }
            return buildJsonObject {
                put("t", "state")
                put("index", mappedIdx)
                put("vid", safeVid)
                put("pos", positionMs.coerceAtLeast(0L))
                put("playing", playing)
                put("by", buildJsonObject { })
                put("queue", buildJsonArray {
                    validTracks.forEach { t -> add(encodeTrackForRelay(t)) }
                })
            }
        }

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
            if (base.endsWith("/jam", ignoreCase = true)) base = base.dropLast(4)
            if (base.endsWith("/room", ignoreCase = true)) base = base.dropLast(5)
            val safeName = name.trim().take(24).ifBlank { "D'Music" }
            val encodedName = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
            val createFlag = if (create) "1" else "0"
            return "$base/jam/$code?create=$createFlag&name=$encodedName&v=1"
        }
    }
}

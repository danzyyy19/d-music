package com.dmusic.app.core.jam

import com.dmusic.app.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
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
import java.security.SecureRandom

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
)

/**
 * Listen Together ("Jam") WebSocket client 100% wire-compatible with ytm-rs's
 * `src/jam.rs` & Cloudflare Worker `server/src/lib.rs`.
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
    @Volatile private var ws: WebSocket? = null

    private val _state = MutableStateFlow(JamUiState())
    val state: StateFlow<JamUiState> = _state.asStateFlow()

    fun createRoom(serverUrl: String, displayName: String) {
        val code = generateCode()
        connect(serverUrl, code, create = true, name = displayName.ifBlank { "Android Host" })
    }

    fun joinRoom(serverUrl: String, rawCode: String, displayName: String): Boolean {
        val code = normalizeCode(rawCode) ?: return false
        connect(serverUrl, code, create = false, name = displayName.ifBlank { "Android Guest" })
        return true
    }

    private fun connect(serverUrl: String, code: String, create: Boolean, name: String) {
        leave()
        val gen = connGen.incrementAndGet()
        val base = serverUrl.trim().trimEnd('/')
        val url = "$base/room/$code"
        val req = runCatching { Request.Builder().url(url).build() }.getOrElse {
            _state.value = JamUiState(statusMessage = "URL server Jam tidak valid")
            return
        }
        _state.value = JamUiState(connecting = true, roomCode = code, isHost = create, statusMessage = "Connecting to $code...")

        val socket = wsHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connGen.get() != gen) {
                    webSocket.close(1000, "stale")
                    return
                }
                val hello = buildJsonObject {
                    put("t", "hello")
                    put("name", name)
                    put("create", create)
                }
                webSocket.send(hello.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connGen.get() != gen) return
                runCatching { handleMessage(json.parseToJsonElement(text).jsonObject) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                runCatching { webSocket.close(code, reason) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (connGen.get() != gen) return
                _state.value = _state.value.copy(
                    connected = false,
                    connecting = false,
                    statusMessage = t.message ?: "Connection failed",
                )
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (connGen.get() != gen) return
                _state.value = JamUiState(statusMessage = reason.ifBlank { "Room closed" })
            }
        })
        if (connGen.get() == gen) ws = socket else socket.close(1000, "superseded")
    }

    fun sendHostState(queue: List<Track>, index: Int, videoId: String, positionMs: Long, playing: Boolean) {
        if (!_state.value.connected || !_state.value.isHost) return
        val payload = buildJsonObject {
            put("t", "state")
            put("index", index)
            put("vid", videoId)
            put("pos", positionMs)
            put("playing", playing)
            put("queue", buildJsonArray {
                queue.take(50).forEach { t ->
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
                                add(buildJsonObject {
                                    put("url", th.url)
                                    put("width", th.width)
                                    put("height", th.height)
                                })
                            }
                        })
                    })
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
            put("pos", positionMs)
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
    }

    fun leave() {
        connGen.incrementAndGet()
        ws?.close(1000, "bye")
        ws = null
        _state.value = JamUiState()
    }

    private fun handleMessage(msg: JsonObject) {
        when (msg["t"]?.jsonPrimitive?.contentOrNull) {
            "welcome" -> {
                val you = msg["you"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val host = msg["host"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val members = parseMembers(msg)
                _state.value = _state.value.copy(
                    connected = true,
                    connecting = false,
                    myId = you,
                    hostId = host,
                    isHost = you == host,
                    allowGuestControl = msg["control"]?.jsonPrimitive?.booleanOrNull == true,
                    allowGuestQueue = msg["queue"]?.jsonPrimitive?.booleanOrNull != false,
                    members = members,
                    statusMessage = "Connected (${members.size} listening)",
                )
                msg["state"]?.jsonObject?.let(::applyRemoteTickOrState)
                msg["tick"]?.jsonObject?.let(::applyRemoteTickOrState)
            }
            "members" -> {
                val host = msg["host"]?.jsonPrimitive?.contentOrNull ?: _state.value.hostId
                val members = parseMembers(msg)
                _state.value = _state.value.copy(
                    hostId = host,
                    isHost = _state.value.myId != null && _state.value.myId == host,
                    members = members,
                    statusMessage = "${members.size} listening",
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
                leave()
                _state.value = JamUiState(statusMessage = "Host ended the Jam")
            }
            "error" -> {
                val m = msg["msg"]?.jsonPrimitive?.contentOrNull ?: msg["code"]?.jsonPrimitive?.contentOrNull
                _state.value = _state.value.copy(statusMessage = m)
            }
        }
    }

    private fun applyRemoteTickOrState(obj: JsonObject) {
        val vid = obj["vid"]?.jsonPrimitive?.contentOrNull?.takeIf { isValidVideoId(it) } ?: return
        val pos = obj["pos"]?.jsonPrimitive?.longOrNull ?: 0L
        val playing = obj["playing"]?.jsonPrimitive?.booleanOrNull ?: false
        mainScope.launch {
            onRemoteSync(vid, pos, playing)
        }
    }

    private fun parseMembers(obj: JsonObject): List<JamMember> =
        obj["members"]?.jsonArray.orEmpty().mapNotNull { elem ->
            val o = elem.jsonObject
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Listener"
            JamMember(id, name)
        }

    companion object {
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

        fun isValidVideoId(id: String): Boolean =
            id.length == 11 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}

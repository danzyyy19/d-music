package com.dmusic.app.core.network

import android.util.Base64
import com.dmusic.app.core.cipher.EjsCipherSolver
import com.dmusic.app.core.model.AudioCodec
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.model.ResolvedStream
import com.dmusic.app.core.model.StreamOrigin
import com.dmusic.app.core.model.StreamWant
import com.dmusic.app.core.vault.AudioQualityTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class PlayerRefusedException(val status: String, val reason: String) : Exception("$status: $reason")

/**
 * Direct InnerTube `/player` and `/next` clients matching ytm-rs's `src/innertube.rs` and `src/webmusic.rs`:
 * - VISIONOS (101 / 1.02): unciphered Opus 251 / AAC 140 & HLS itag 234 fallback
 * - IOS_PRODUCER (92 / 0.147.945): Made for Kids fallback
 * - ANDROID_VR (28 / 1.73.21): Album songs queue (avoids music video versions)
 * - WEB_REMIX (67) + EJS cipher solver: Signed-in YouTube Premium 256kbps (itag 774 / 141) & RSS feeds
 */
class StreamResolverClient(
    private val http: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private data class ClientProfile(
        val name: String,
        val id: String,
        val version: String,
        val ua: String,
        val model: String,
        val os: String,
        val osVersion: String,
    )

    private val playerHttp = http.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    data class VideoStreamUrl(
        val url: String,
        val width: Int,
        val height: Int,
        val fps: Int = 30,
        val userAgent: String,
        val isHls: Boolean = false,
        val isMuxed: Boolean = false,
        val pairedAudioUrl: String? = null,
    )

    data class VideoQualityOption(
        val id: String,
        val label: String,
        val height: Int,
        val fps: Int = 30,
        val isAuto: Boolean = false,
        val candidate: VideoStreamUrl,
    )

    /**
     * Fast single-roundtrip video quality resolver:
     * - Queries VISIONOS once (falls back to IOS_PRODUCER only if VISIONOS returns no video).
     * - Exposes Auto (HLS) + every distinct resolution up to 2160p (1080p, 720p, 480p, 360p, 240p)
     *   so the user can switch video quality live during playback!
     */
    suspend fun resolveVideoQualities(videoId: String, visitorData: String, maxHeight: Int = 2160): List<VideoQualityOption> =
        withContext(Dispatchers.IO) {
            val visionResp = runCatching { callPlayer(videoId, visitorData, VISIONOS) }.getOrNull()
            val visionList = if (visionResp != null) {
                extractVideoQualityOptions(visionResp, VISIONOS.ua, maxHeight)
            } else emptyList()
            if (visionList.isNotEmpty()) return@withContext visionList

            val iosResp = runCatching { callPlayer(videoId, visitorData, IOS_PRODUCER) }.getOrNull()
            if (iosResp != null) {
                extractVideoQualityOptions(iosResp, IOS_PRODUCER.ua, maxHeight)
            } else emptyList()
        }

    suspend fun resolveVideoCandidates(videoId: String, visitorData: String, maxHeight: Int = 2160): List<VideoStreamUrl> =
        resolveVideoQualities(videoId, visitorData, maxHeight).map { it.candidate }.distinctBy { it.url }

    suspend fun visionOsVideoStream(videoId: String, visitorData: String, maxHeight: Int = 1080): VideoStreamUrl? =
        resolveVideoCandidates(videoId, visitorData, maxHeight).firstOrNull()

    internal fun extractVideoQualityOptions(
        resp: JsonObject,
        ua: String,
        maxHeight: Int,
    ): List<VideoQualityOption> {
        val sd = resp["streamingData"]?.jsonObject ?: return emptyList()
        val options = mutableListOf<VideoQualityOption>()

        val hlsUrl = sd["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull
        if (!hlsUrl.isNullOrBlank()) {
            val cand = VideoStreamUrl(
                url = hlsUrl,
                width = 1280,
                height = 720,
                fps = 30,
                userAgent = ua,
                isHls = true,
                isMuxed = true,
            )
            options.add(
                VideoQualityOption(
                    id = "auto",
                    label = "Auto",
                    height = 0,
                    fps = 0,
                    isAuto = true,
                    candidate = cand,
                )
            )
        }

        val byHeight = linkedMapOf<Int, VideoQualityOption>()

        // Adaptive video streams paired with same-client audio (all resolutions up to maxHeight)
        val adaptive = sd["adaptiveFormats"]?.jsonArray
        if (adaptive != null) {
            val pairedAudio = listOf(140, 251, 139)
                .firstNotNullOfOrNull { selectAudioFormat(adaptive, it)?.get("url")?.jsonPrimitive?.contentOrNull }

            adaptive.mapNotNull { it as? JsonObject }
                .filter { f ->
                    val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val url = f["url"]?.jsonPrimitive?.contentOrNull
                    !url.isNullOrBlank() && (
                        (mime.startsWith("video/mp4") && mime.contains("avc1")) ||
                            (mime.startsWith("video/webm") && mime.contains("vp9"))
                        )
                }
                .filter { (it["height"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE) in 144..maxHeight }
                .sortedWith(
                    compareByDescending<JsonObject> { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                        .thenByDescending {
                            val m = it["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (m.contains("avc1")) 1 else 0 // Prefer H.264 hardware decode on Android
                        }
                        .thenBy { it["fps"]?.jsonPrimitive?.intOrNull ?: 30 }
                )
                .forEach { picked ->
                    val h = picked["height"]?.jsonPrimitive?.intOrNull ?: return@forEach
                    val w = picked["width"]?.jsonPrimitive?.intOrNull ?: ((h * 16) / 9)
                    val fps = picked["fps"]?.jsonPrimitive?.intOrNull ?: 30
                    if (h !in byHeight) {
                        val cand = VideoStreamUrl(
                            url = picked["url"]!!.jsonPrimitive.content,
                            width = w,
                            height = h,
                            fps = fps,
                            userAgent = ua,
                            isHls = false,
                            isMuxed = false,
                            pairedAudioUrl = pairedAudio,
                        )
                        val label = if (fps >= 50) "${h}p${fps}" else "${h}p"
                        byHeight[h] = VideoQualityOption(
                            id = "${h}p",
                            label = label,
                            height = h,
                            fps = fps,
                            isAuto = false,
                            candidate = cand,
                        )
                    }
                }
        }

        // Progressive muxed MP4 fallback for heights not already covered
        sd["formats"]?.jsonArray
            ?.mapNotNull { it as? JsonObject }
            ?.filter { f ->
                val url = f["url"]?.jsonPrimitive?.contentOrNull
                val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                !url.isNullOrBlank() && mime.startsWith("video/")
            }
            ?.sortedByDescending { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?.forEach { muxed ->
                val h = muxed["height"]?.jsonPrimitive?.intOrNull ?: 360
                val w = muxed["width"]?.jsonPrimitive?.intOrNull ?: 640
                if (h !in byHeight) {
                    val cand = VideoStreamUrl(
                        url = muxed["url"]!!.jsonPrimitive.content,
                        width = w,
                        height = h,
                        fps = muxed["fps"]?.jsonPrimitive?.intOrNull ?: 30,
                        userAgent = ua,
                        isHls = false,
                        isMuxed = true,
                    )
                    byHeight[h] = VideoQualityOption(
                        id = "${h}p",
                        label = "${h}p",
                        height = h,
                        fps = cand.fps,
                        isAuto = false,
                        candidate = cand,
                    )
                }
            }

        options.addAll(byHeight.values.sortedByDescending { it.height })
        return options
    }

    suspend fun visionOsStream(
        videoId: String,
        visitorData: String,
        want: StreamWant = StreamWant.Play,
        qualityTier: AudioQualityTier = AudioQualityTier.Ultra,
    ): ResolvedStream {
        val resp = callPlayer(videoId, visitorData, VISIONOS)
        return pickAudio(resp, want, VISIONOS.ua, StreamOrigin.VisionOs, qualityTier)
    }

    suspend fun visionOsHlsStream(videoId: String, visitorData: String): ResolvedStream = withContext(Dispatchers.IO) {
        val resp = callPlayer(videoId, visitorData, VISIONOS)
        val streamingData = resp["streamingData"]?.jsonObject ?: error("no streamingData")
        val masterUrl = streamingData["hlsManifestUrl"]?.jsonPrimitive?.contentOrNull
            ?: error("no HLS manifest in visionOS player response")
        val formats = streamingData["adaptiveFormats"]?.jsonArray ?: JsonArray(emptyList())
        val aac = selectAudioFormat(formats, 140)
        val trackId = aac?.get("audioTrack")?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        val masterText = getText(masterUrl, VISIONOS.ua)
        val mediaUrl = pickHlsAudioPlaylist(masterText, "234", trackId)
            ?: masterUrl
        val durationMs = aac?.get("approxDurationMs")?.jsonPrimitive?.longOrNull ?: 0L
        ResolvedStream(
            url = mediaUrl,
            isHls = true,
            userAgent = VISIONOS.ua,
            durationMs = durationMs,
            loudnessDb = extractLoudness(resp, aac),
            codec = AudioCodec.Aac,
            itag = 234,
            origin = StreamOrigin.VisionOsHls,
        )
    }

    suspend fun iosProducerStream(
        videoId: String,
        visitorData: String,
        qualityTier: AudioQualityTier = AudioQualityTier.Ultra,
    ): ResolvedStream {
        val resp = callPlayer(videoId, visitorData, IOS_PRODUCER)
        return pickAudio(resp, StreamWant.Aac, IOS_PRODUCER.ua, StreamOrigin.IosProducer, qualityTier)
    }

    suspend fun webMusicPremiumStream(
        session: GoogleSession,
        solver: EjsCipherSolver,
        videoId: String,
        want: StreamWant = StreamWant.Play,
        qualityTier: AudioQualityTier = AudioQualityTier.Ultra,
    ): ResolvedStream = withContext(Dispatchers.IO) {
        val player = solver.getPlayer()
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", WEB_MUSIC_VERSION)
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            put("videoId", videoId)
            put("playbackContext", buildJsonObject {
                put("contentPlaybackContext", buildJsonObject {
                    put("html5Preference", "HTML5_PREF_WANTS")
                    put("signatureTimestamp", player.sts)
                })
            })
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val reqBuilder = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", WEB_UA)
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", WEB_MUSIC_VERSION)
            .header("Origin", "https://music.youtube.com")
            .header("X-Origin", "https://music.youtube.com")
            .post(body.toString().toRequestBody(JSON_MEDIA))
        MusicApiClient.signRequest(reqBuilder, session, "https://music.youtube.com")

        val resp = executeJson(reqBuilder.build())
        ensurePlayable(resp)

        // Check externally hosted RSS podcast first
        val videoDetails = resp["videoDetails"]?.jsonObject
        if (videoDetails?.get("isExternallyHostedPodcast")?.jsonPrimitive?.booleanOrNull == true) {
            val fmt = resp["streamingData"]?.jsonObject?.get("formats")?.jsonArray?.firstOrNull()?.jsonObject
            val url = fmt?.get("url")?.jsonPrimitive?.contentOrNull ?: error("RSS episode has no URL")
            val durMs = fmt["approxDurationMs"]?.jsonPrimitive?.longOrNull
                ?: videoDetails["lengthSeconds"]?.jsonPrimitive?.longOrNull?.times(1000L)
                ?: 0L
            return@withContext ResolvedStream(
                url = url,
                userAgent = WEB_UA,
                durationMs = durMs,
                codec = AudioCodec.Mp3,
                origin = StreamOrigin.RssFeed,
            )
        }

        val formats = resp["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray
            ?: error("no adaptiveFormats in web player response")
        val itags = itagOrderFor(want = want, qualityTier = qualityTier, includePremium = true)
        val chosen = itags.firstNotNullOfOrNull { selectAudioFormat(formats, it) }
            ?: error("no audio stream in web music response")

        val rawUrl: String
        val cipherS: String?
        val cipherSp: String
        val directUrl = chosen["url"]?.jsonPrimitive?.contentOrNull
        if (directUrl != null) {
            rawUrl = directUrl
            cipherS = null
            cipherSp = "signature"
        } else {
            val cipher = chosen["signatureCipher"]?.jsonPrimitive?.contentOrNull
                ?: error("format has neither url nor signatureCipher")
            val params = parseFormQuery(cipher)
            rawUrl = params["url"] ?: error("signatureCipher missing url")
            cipherS = params["s"] ?: error("signatureCipher missing s")
            cipherSp = params["sp"] ?: "signature"
        }

        val parsedUrl = rawUrl.toHttpUrlOrNull() ?: error("invalid stream URL")
        val nParam = parsedUrl.queryParameter("n")
        val (solvedN, solvedSig) = solver.solve(player, nParam, cipherS)

        val finalUrlBuilder = parsedUrl.newBuilder()
        if (solvedN != null) {
            finalUrlBuilder.setQueryParameter("n", solvedN)
        }
        if (solvedSig != null) {
            finalUrlBuilder.setQueryParameter(cipherSp, solvedSig)
        }

        val mime = chosen["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isOpus = mime.startsWith("audio/webm") && mime.contains("opus")
        val itag = chosen["itag"]?.jsonPrimitive?.intOrNull ?: 0
        ResolvedStream(
            url = finalUrlBuilder.build().toString(),
            userAgent = WEB_UA,
            sizeBytes = chosen["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L,
            durationMs = chosen["approxDurationMs"]?.jsonPrimitive?.longOrNull ?: 0L,
            loudnessDb = extractLoudness(resp, chosen),
            codec = if (isOpus) AudioCodec.Opus else AudioCodec.Aac,
            itag = itag,
            bitrateBps = extractBitrate(chosen),
            origin = StreamOrigin.WebMusicPremium,
        )
    }

    suspend fun albumQueueAndroidVr(playlistId: String): JsonObject = withContext(Dispatchers.IO) {
        val version = "1.73.21"
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", "ANDROID_VR")
                    put("clientVersion", version)
                    put("deviceMake", "Pico")
                    put("deviceModel", "A8110")
                    put("osName", "Android")
                    put("osVersion", "10")
                    put("androidSdkVersion", 29)
                    put("hl", "en")
                    put("gl", "US")
                })
            })
            put("playlistId", playlistId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val req = Request.Builder()
            .url("https://youtubei.googleapis.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", "com.google.android.apps.youtube.vr.pico/$version (Linux; U; Android 10; A8110 Build/QKQ1) gzip")
            .header("X-YouTube-Client-Name", "28")
            .header("X-YouTube-Client-Version", version)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        executeJson(req)
    }

    private suspend fun callPlayer(videoId: String, visitorData: String, client: ClientProfile): JsonObject =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("context", buildJsonObject {
                    put("client", buildJsonObject {
                        put("clientName", client.name)
                        put("clientVersion", client.version)
                        put("deviceMake", "Apple")
                        put("deviceModel", client.model)
                        put("userAgent", client.ua)
                        put("osName", client.os)
                        put("osVersion", client.osVersion)
                        put("hl", "en")
                        put("gl", "US")
                        if (visitorData.isNotBlank()) put("visitorData", visitorData)
                    })
                })
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }
            val hosts = listOf(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false" to "https://www.youtube.com",
                "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false" to "https://www.youtube.com",
            )
            var lastErr: Throwable? = null
            for ((url, origin) in hosts) {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", client.ua)
                    .header("X-YouTube-Client-Name", client.id)
                    .header("X-YouTube-Client-Version", client.version)
                    .header("Origin", origin)
                    .post(body.toString().toRequestBody(JSON_MEDIA))
                if (visitorData.isNotBlank()) {
                    reqBuilder.header("X-Goog-Visitor-Id", visitorData)
                }
                val attempt = runCatching { executeJson(reqBuilder.build()) }
                if (attempt.isSuccess) {
                    val resp = attempt.getOrThrow()
                    ensurePlayable(resp)
                    return@withContext resp
                }
                val err = attempt.exceptionOrNull()!!
                lastErr = err
                // Only fail over host on transport/DNS/5xx errors, not playability refusals
                if (err is PlayerRefusedException) throw err
            }
            throw (lastErr ?: IllegalStateException("Gagal menghubungi server YouTube"))
        }

    private fun ensurePlayable(resp: JsonObject) {
        val statusObj = resp["playabilityStatus"]?.jsonObject ?: return
        val status = statusObj["status"]?.jsonPrimitive?.contentOrNull ?: "UNPLAYABLE"
        if (status != "OK") {
            val reason = statusObj["reason"]?.jsonPrimitive?.contentOrNull ?: "no reason given"
            throw PlayerRefusedException(status, reason)
        }
    }

    private fun pickAudio(
        resp: JsonObject,
        want: StreamWant,
        ua: String,
        origin: StreamOrigin,
        qualityTier: AudioQualityTier = AudioQualityTier.Ultra,
    ): ResolvedStream {
        val formats = resp["streamingData"]?.jsonObject?.get("adaptiveFormats")?.jsonArray
            ?: error("no adaptiveFormats in player response")
        val itags = itagOrderFor(want = want, qualityTier = qualityTier, includePremium = false)
        for (itag in itags) {
            val f = selectAudioFormat(formats, itag) ?: continue
            val url = f["url"]?.jsonPrimitive?.contentOrNull ?: continue
            val isOpus = itag in OPUS_ITAGS
            return ResolvedStream(
                url = url,
                userAgent = ua,
                sizeBytes = f["contentLength"]?.jsonPrimitive?.longOrNull ?: 0L,
                durationMs = f["approxDurationMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                loudnessDb = extractLoudness(resp, f),
                codec = if (isOpus) AudioCodec.Opus else AudioCodec.Aac,
                itag = itag,
                bitrateBps = extractBitrate(f),
                origin = origin,
            )
        }
        error("no playable audio stream in ${origin.name} response")
    }

    private suspend fun executeJson(req: Request): JsonObject {
        playerHttp.executeCancellable(req).use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}: ${text.take(200)}")
            return json.parseToJsonElement(text).jsonObject
        }
    }

    private suspend fun getText(url: String, ua: String): String {
        val req = Request.Builder().url(url).header("User-Agent", ua).get().build()
        playerHttp.executeCancellable(req).use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        const val VISIONOS_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        const val IOS_PRODUCER_UA =
            "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
        private const val WEB_MUSIC_VERSION = "1.20260707.12.00"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val VISIONOS = ClientProfile(
            name = "VISIONOS",
            id = "101",
            version = "1.02",
            ua = VISIONOS_UA,
            model = "RealityDevice17,1",
            os = "visionOS",
            osVersion = "26.5.23O471",
        )
        const val ANDROID_VR_UA = "com.google.android.apps.youtube.vr.pico/1.73.21 (Linux; U; Android 10; A8110 Build/QKQ1) gzip"
        private val IOS_PRODUCER = ClientProfile(
            name = "IOS_PRODUCER",
            id = "92",
            version = "0.147.945",
            ua = IOS_PRODUCER_UA,
            model = "iPhone16,2",
            os = "iPhone",
            osVersion = "18.3.2.22D82",
        )

        private val OPUS_ITAGS = setOf(774, 251, 250, 249)

        /**
         * Adaptive audio itag preference order matching Wi-Fi vs Cellular (4G/5G Metered) quality tier:
         * - Ultra: 256kbps Premium (774/141) -> 160k Opus (251) -> 128k AAC (140)
         * - High: 160k Opus (251) -> 128k AAC (140) -> 70k Opus (250)
         * - Medium: 128k AAC (140) -> 70k Opus (250) -> 160k Opus (251) -> 48k AAC (139)
         * - DataSaver: 48-64k Opus (249) -> 48k AAC (139) -> 70k Opus (250) -> 128k AAC (140) -> 251
         */
        internal fun itagOrderFor(
            want: StreamWant,
            qualityTier: AudioQualityTier,
            includePremium: Boolean,
        ): List<Int> {
            return when (want) {
                StreamWant.Aac -> when (qualityTier) {
                    AudioQualityTier.DataSaver -> listOf(139, 140)
                    AudioQualityTier.Medium, AudioQualityTier.High -> listOf(140, 139)
                    AudioQualityTier.Ultra -> if (includePremium) listOf(141, 140, 139) else listOf(140, 139)
                }
                StreamWant.Opus -> when (qualityTier) {
                    AudioQualityTier.DataSaver -> listOf(249, 250, 139, 140, 251)
                    AudioQualityTier.Medium -> listOf(250, 251, 140, 139)
                    AudioQualityTier.High -> listOf(251, 250, 140, 139)
                    AudioQualityTier.Ultra -> if (includePremium) listOf(774, 251, 141, 140, 139) else listOf(251, 140, 139)
                }
                StreamWant.Play -> when (qualityTier) {
                    AudioQualityTier.DataSaver -> listOf(249, 139, 250, 140, 251)
                    AudioQualityTier.Medium -> listOf(140, 250, 251, 139)
                    AudioQualityTier.High -> listOf(251, 140, 250, 139)
                    AudioQualityTier.Ultra -> if (includePremium) listOf(774, 141, 251, 140, 139) else listOf(251, 140, 139)
                }
            }
        }

        private val ORIGINAL_XTAGS_MARKER = byteArrayOf(
            0x05, 'a'.code.toByte(), 'c'.code.toByte(), 'o'.code.toByte(), 'n'.code.toByte(), 't'.code.toByte(),
            0x12, 0x08, 'o'.code.toByte(), 'r'.code.toByte(), 'i'.code.toByte(), 'g'.code.toByte(),
            'i'.code.toByte(), 'n'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(),
        )

        /**
         * Matches ytm-rs's `innertube::audio_format`: prefers `acont=original` in base64 xtags
         * so dubbed videos always play their original audio track.
         */
        internal fun selectAudioFormat(formats: JsonArray, itag: Int): JsonObject? {
            val matching = formats.mapNotNull { it as? JsonObject }
                .filter { it["itag"]?.jsonPrimitive?.intOrNull == itag }
            return matching.firstOrNull { f ->
                f["xtags"]?.jsonPrimitive?.contentOrNull?.let(::isOriginalAudioTrack) == true
            } ?: matching.firstOrNull { f ->
                f["audioTrack"]?.jsonObject?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull == true
            } ?: matching.firstOrNull()
        }

        internal fun isOriginalAudioTrack(xtags: String): Boolean {
            return runCatching {
                val decoded = Base64.decode(xtags.trimEnd('='), Base64.URL_SAFE or Base64.NO_PADDING)
                containsBytes(decoded, ORIGINAL_XTAGS_MARKER)
            }.getOrDefault(false)
        }

        internal fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
            if (needle.size > haystack.size) return false
            outer@ for (i in 0..(haystack.size - needle.size)) {
                for (j in needle.indices) {
                    if (haystack[i + j] != needle[j]) continue@outer
                }
                return true
            }
            return false
        }

        internal fun pickHlsAudioPlaylist(master: String, group: String, trackId: String?): String? {
            val groupToken = "GROUP-ID=\"$group\""
            val renditions = master.lineSequence()
                .filter { it.startsWith("#EXT-X-MEDIA:") && it.contains("TYPE=AUDIO") && it.contains(groupToken) && it.contains("URI=\"") }
                .toList()
            val wanted = trackId?.let { "YT-EXT-AUDIO-CONTENT-ID=\"$it\"" }
            val line = wanted?.let { w -> renditions.firstOrNull { it.contains(w) } }
                ?: renditions.firstOrNull()
                ?: return null
            val start = line.indexOf("URI=\"").takeIf { it >= 0 }?.plus(5) ?: return null
            val end = line.indexOf('"', start).takeIf { it >= 0 } ?: return null
            return line.substring(start, end)
        }

        internal fun extractBitrate(format: JsonObject): Long? =
            (format["averageBitrate"]?.jsonPrimitive?.longOrNull
                ?: format["bitrate"]?.jsonPrimitive?.longOrNull)
                ?.takeIf { it > 0 }

        internal fun extractLoudness(resp: JsonObject, format: JsonObject?): Float? {
            format?.get("loudnessDb")?.jsonPrimitive?.doubleOrNull?.let { return it.toFloat() }
            val audioCfg = resp["playerConfig"]?.jsonObject?.get("audioConfig")?.jsonObject ?: return null
            val track = audioCfg["trackAbsoluteLoudnessLkfs"]?.jsonPrimitive?.doubleOrNull
                ?: audioCfg["perceptualLoudnessDb"]?.jsonPrimitive?.doubleOrNull
                ?: return null
            val target = audioCfg["loudnessTargetLkfs"]?.jsonPrimitive?.doubleOrNull ?: -14.0
            return (track - target).toFloat()
        }

        private fun parseFormQuery(query: String): Map<String, String> =
            query.split('&').mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else URLDecoder.decode(part.substring(0, idx), "UTF-8") to
                    URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            }.toMap()
    }
}

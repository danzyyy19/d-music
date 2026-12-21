package com.aeri.music.core.innertube

import com.aeri.music.core.cipher.EjsCipherSolver
import com.aeri.music.core.model.ArtistDetail
import com.aeri.music.core.model.Card
import com.aeri.music.core.model.Charts
import com.aeri.music.core.model.CollectionDetail
import com.aeri.music.core.model.GoogleSession
import com.aeri.music.core.model.HomePage
import com.aeri.music.core.model.MoodGroup
import com.aeri.music.core.model.ResolvedStream
import com.aeri.music.core.model.SearchLead
import com.aeri.music.core.model.SearchPage
import com.aeri.music.core.model.StreamWant
import com.aeri.music.core.model.Suggestion
import com.aeri.music.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

data class SponsorSegment(val startSec: Double, val endSec: Double, val videoDurationSec: Double)

enum class SearchFilter(val params: String) {
    Songs("EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
    Albums("EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
    Artists("EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
    Playlists("EgeKAQQoADgBahIQAxAEEAkQDhAKEAUQERAQEBU%3D"),
    Community("EgeKAQQoAEABahIQAxAEEAkQDhAKEAUQERAQEBU%3D"),
    Videos("EgWKAQIQAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D"),
}

/**
 * High-level YouTube Music repository implementing the exact API surface and
 * stream resolution waterfall of ytm-rs (`src/ytm.rs` + `src/backend.rs` + `src/sponsorblock.rs`).
 */
class YtmRepository(
    val api: YtmApiClient,
    private val playerClient: InnerTubePlayerClient,
    private val cipherSolver: EjsCipherSolver,
    private val http: OkHttpClient,
) {
    private val preferVisionOsHls = AtomicBoolean(false)
    private val json = Json { ignoreUnknownKeys = true }

    fun markVisionOsFileCutoff() {
        preferVisionOsHls.set(true)
    }

    suspend fun home(params: String? = null): HomePage {
        val body = buildJsonObject {
            put("browseId", "FEmusic_home")
            if (params != null) put("params", params)
        }
        return YtmParser.parseHome(api.call("browse", body, auth = true))
    }

    suspend fun homeMore(continuation: String): HomePage {
        val body = buildJsonObject { put("continuation", continuation) }
        return YtmParser.parseHomeMore(api.call("browse", body, auth = true))
    }

    suspend fun moods(): List<MoodGroup> {
        val body = buildJsonObject { put("browseId", "FEmusic_moods_and_genres") }
        return YtmParser.parseMoods(api.call("browse", body, auth = true))
    }

    suspend fun moodDetail(params: String): HomePage {
        val body = buildJsonObject {
            put("browseId", "FEmusic_moods_and_genres_category")
            put("params", params)
        }
        return YtmParser.parseHome(api.call("browse", body, auth = true))
    }

    suspend fun charts(): Charts {
        val body = buildJsonObject {
            put("browseId", "FEmusic_charts")
            put("params", "sgYPRkVtdXNpY19leHBsb3Jl")
        }
        return YtmParser.parseCharts(api.call("browse", body, auth = false))
    }

    suspend fun newAlbums(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_new_releases_albums") }
        return YtmParser.parseGridCards(api.call("browse", body, auth = true))
    }

    suspend fun searchLead(query: String): SearchLead {
        val body = buildJsonObject { put("query", query) }
        return YtmParser.parseSearchLead(api.call("search", body, auth = true))
    }

    suspend fun searchSongs(query: String): SearchPage {
        val body = buildJsonObject {
            put("query", query)
            put("params", SearchFilter.Songs.params)
        }
        return YtmParser.parseSearchTrackPage(api.call("search", body, auth = true))
    }

    suspend fun searchCards(query: String, filter: SearchFilter): List<Card> {
        val body = buildJsonObject {
            put("query", query)
            put("params", filter.params)
        }
        return YtmParser.parseSearchCards(api.call("search", body, auth = true))
    }

    suspend fun suggestions(input: String): Pair<List<Suggestion>, List<Card>> {
        val body = buildJsonObject { put("input", input) }
        return YtmParser.parseSuggestions(api.call("music/get_search_suggestions", body, auth = true))
    }

    suspend fun album(id: String): CollectionDetail {
        val body = buildJsonObject { put("browseId", id) }
        return YtmParser.parseCollection(api.call("browse", body, auth = false), id, isAlbum = true)
    }

    suspend fun playlist(id: String): CollectionDetail {
        val browseId = if (id.startsWith("VL") || id.startsWith("MP")) id else "VL$id"
        val body = buildJsonObject { put("browseId", browseId) }
        return YtmParser.parseCollection(api.call("browse", body, auth = true), id, isAlbum = false)
    }

    suspend fun artist(id: String): ArtistDetail {
        val body = buildJsonObject { put("browseId", id) }
        return YtmParser.parseArtist(api.call("browse", body, auth = true), id)
    }

    suspend fun radio(videoId: String, limit: Int = 25): List<Track> {
        val body = buildJsonObject {
            put("playlistId", "RDAMVM$videoId")
            put("params", "wAEB8gECeAE%3D")
            put("enablePersistentPlaylistPanel", true)
            put("isAudioOnly", true)
            put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        }
        val (tracks, _) = YtmParser.parseRadioPanel(api.call("next", body, auth = true))
        return tracks.take(limit)
    }

    suspend fun ytmPlainLyrics(videoId: String): String? {
        val watch = api.call("next", buildJsonObject { put("videoId", videoId) }, auth = false)
        val browseId = YtmParser.extractLyricsBrowseId(watch) ?: return null
        val page = api.call("browse", buildJsonObject { put("browseId", browseId) }, auth = false)
        return YtmParser.parseYtmPlainLyrics(page)
    }

    suspend fun likedSongs(): CollectionDetail = playlist("LM")

    suspend fun savedPlaylists(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_liked_playlists") }
        return YtmParser.parseGridCards(api.callSignedIn("browse", body))
    }

    suspend fun savedAlbums(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_liked_albums") }
        return YtmParser.parseGridCards(api.callSignedIn("browse", body))
    }

    suspend fun likeTrack(videoId: String, like: Boolean) {
        val endpoint = if (like) "like/like" else "like/removelike"
        val body = buildJsonObject {
            put("target", buildJsonObject { put("videoId", videoId) })
        }
        api.callSignedIn(endpoint, body)
    }

    suspend fun completeSignIn(cookie: String): GoogleSession {
        var session = api.buildSessionFromCookie(cookie)
        api.signIn(session)
        runCatching {
            val menu = api.callSignedIn("account/account_menu", buildJsonObject { put("deviceTheme", "DEVICE_THEME_SUPPORTED") })
            val (name, handle, avatar) = YtmParser.parseAccountInfo(menu)
            session = session.copy(accountName = name, accountHandle = handle, avatarUrl = avatar)
            api.signIn(session)
        }
        return session
    }

    suspend fun warmPremiumSolver() {
        val acc = api.currentSession()
        if (acc != null && acc.isPremium) {
            runCatching { cipherSolver.warm() }
        }
    }

    suspend fun resolveVideoStream(videoId: String, maxHeight: Int = 720): InnerTubePlayerClient.VideoStreamUrl? {
        val vd = api.visitorData(fresh = false)
        return runCatching { playerClient.visionOsVideoStream(videoId, vd, maxHeight) }.getOrNull()
    }

    /**
     * Resolves the real 16:9 Official Music Video ID for an Audio Art Track on YouTube Music:
     * 1. Checks `/youtubei/v1/next` (`playlistId = RDAMVM<id>`) for `counterpartRenderer`
     * 2. Falls back to YouTube Music Video Search (`params = EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D`)
     *    using `"<title> <artist>"` so Art Tracks (which only have a static 1:1 album cover video)
     *    always switch to the REAL moving Official Music Video!
     */
    suspend fun resolveMusicVideoId(track: Track): String {
        val videoId = track.id
        // 1. Official counterpart from YouTube Music watch panel
        val next = runCatching {
            api.call(
                "next",
                buildJsonObject {
                    put("videoId", videoId)
                    put("playlistId", "RDAMVM$videoId")
                    put("enablePersistentPlaylistPanel", true)
                    put("isAudioOnly", true)
                },
                auth = false,
            )
        }.getOrNull()
        if (next != null) {
            val text = next.toString()
            val idx = text.indexOf("\"counterpartRenderer\"")
            if (idx >= 0) {
                val sub = text.substring(idx, (idx + 1400).coerceAtMost(text.length))
                val m = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""").find(sub)
                val mvId = m?.groupValues?.getOrNull(1)
                if (!mvId.isNullOrBlank() && mvId != videoId) return mvId
            }
        }

        // 2. YouTube Music Video Search (finds real Official MV for Topic / Art Tracks!)
        val artist = track.artists.firstOrNull()?.name.orEmpty()
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val query = listOf(track.title.trim(), artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isNotBlank()) {
            val searchResp = runCatching {
                api.call(
                    "search",
                    buildJsonObject {
                        put("query", query)
                        put("params", "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D") // Videos filter
                    },
                    auth = false,
                )
            }.getOrNull()
            if (searchResp != null) {
                val matches = Regex(""""videoId"\s*:\s*"([A-Za-z0-9_-]{11})"""").findAll(searchResp.toString())
                    .map { it.groupValues[1] }
                    .distinct()
                    .filter { it != videoId }
                    .toList()
                matches.firstOrNull()?.let { return it }
            }
        }
        return videoId
    }

    suspend fun resolveVideoCandidates(track: Track, maxHeight: Int = 720): List<InnerTubePlayerClient.VideoStreamUrl> {
        val vd = api.visitorData(fresh = false)
        val targetId = resolveMusicVideoId(track)
        val primary = runCatching { playerClient.resolveVideoCandidates(targetId, vd, maxHeight) }.getOrDefault(emptyList())
        if (primary.isNotEmpty() || targetId == track.id) return primary
        return runCatching { playerClient.resolveVideoCandidates(track.id, vd, maxHeight) }.getOrDefault(emptyList())
    }

    /**
     * Exact stream resolution waterfall ported from ytm-rs (`src/backend.rs:3946`):
     * 1. Signed-in YouTube Premium + HQ enabled + EJS ready -> WEB_REMIX /player (256kbps Opus 774 / AAC 141)
     * 2. If 1 MiB cutoff detected on network -> VISIONOS HLS itag 234 (played natively by Media3 HlsMediaSource)
     * 3. Default -> VISIONOS /player (unciphered Opus 251 / AAC 140)
     * 4. Fallback -> Signed-in WEB_REMIX (age-restricted/RSS) -> IOS_PRODUCER (Made for Kids) -> VISIONOS HLS
     */
    suspend fun resolveStream(
        videoId: String,
        highQualityPremium: Boolean = true,
        want: StreamWant = StreamWant.Play,
    ): ResolvedStream {
        val session = api.currentSession()
        if (highQualityPremium && session != null && session.isPremium && cipherSolver.isReady()) {
            runCatching {
                return playerClient.webMusicPremiumStream(session, cipherSolver, videoId, want)
            }
        }

        val vd = api.visitorData(fresh = false)

        if (preferVisionOsHls.get()) {
            runCatching {
                return playerClient.visionOsHlsStream(videoId, vd)
            }
        }

        val visionRes = runCatching { playerClient.visionOsStream(videoId, vd, want) }
        if (visionRes.isSuccess) return visionRes.getOrThrow()

        // Signed-in fallback (Premium-only, age-restricted, or RSS podcast)
        if (session != null) {
            runCatching {
                return playerClient.webMusicPremiumStream(session, cipherSolver, videoId, want)
            }
        }

        // Made for Kids fallback (IOS_PRODUCER)
        runCatching {
            return playerClient.iosProducerStream(videoId, vd)
        }

        // Last resort: VISIONOS HLS 234
        return playerClient.visionOsHlsStream(videoId, vd)
    }

    /**
     * SponsorBlock (`sponsor.ajay.app`): privacy-preserving 4-hex SHA-256 prefix lookup
     * matching ytm-rs's `src/sponsorblock.rs`.
     */
    suspend fun sponsorBlockSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val hash = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
        val prefix = "%02x%02x".format(hash[0], hash[1])
        val categories = """["music_offtopic","sponsor","selfpromo","interaction"]"""
        val url = "https://sponsor.ajay.app/api/skipSegments/$prefix?categories=${java.net.URLEncoder.encode(categories, "UTF-8")}&actionType=skip"
        val req = Request.Builder().url(url).get().build()
        runCatching {
            http.newCall(req).execute().use { resp ->
                if (resp.code == 404 || !resp.isSuccessful) return@withContext emptyList()
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                arr.mapNotNull { it.jsonObject }
                    .filter { it["videoID"]?.jsonPrimitive?.content == videoId }
                    .flatMap { it["segments"]?.jsonArray.orEmpty() }
                    .mapNotNull { seg ->
                        val o = seg.jsonObject
                        if (o["actionType"]?.jsonPrimitive?.content != "skip") return@mapNotNull null
                        val bounds = o["segment"]?.jsonArray ?: return@mapNotNull null
                        val start = bounds.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                        val end = bounds.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                        if (end <= start + 0.5) return@mapNotNull null
                        val dur = o["videoDuration"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                        SponsorSegment(start, end, dur)
                    }
                    .sortedBy { it.startSec }
            }
        }.getOrDefault(emptyList())
    }
}

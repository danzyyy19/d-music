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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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
        // Include podcast/video items when a mood/podcast chip filter is active so Podcast shelves never come back empty!
        return YtmParser.parseHome(api.call("browse", body, auth = true), includeVideos = params != null)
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

    suspend fun searchSongs(query: String, topCardSong: Track? = null): SearchPage {
        val body = buildJsonObject {
            put("query", query)
            put("params", SearchFilter.Songs.params)
        }
        val page = YtmParser.parseSearchTrackPage(api.call("search", body, auth = true))
        return page.copy(tracks = rankSearchSongs(query, page.tracks, topCardSong))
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

    data class ResolvedMusicVideo(
        val videoId: String,
        val offsetMs: Long = 0L,
    )

    /**
     * Exact 1:1 port of ytm-rs's Official Music Video resolver (`paired_video` + `searched_video`):
     * 1. If the playing track is already an Official Music Video (`track.musicVideo`), use it directly.
     * 2. Check YouTube Music's own official Song↔MV pair (`counterpartRenderer` + `segmentMap` offset)
     *    when signed in.
     * 3. Search YouTube Music Videos (`MUSIC_VIDEO_TYPE_OMV` ONLY — strictly rejects UGC/fan uploads,
     *    covers, live recordings, short trailers, and wrong artists!).
     * 4. Returns null if no official full MV exists, instead of playing an unofficial/wrong video.
     */
    suspend fun resolveOfficialMusicVideo(track: Track): ResolvedMusicVideo? {
        if (track.musicVideo) return ResolvedMusicVideo(track.id, 0L)

        // 1. Official YouTube Music watch-panel counterpart (works for signed-in Premium accounts)
        if (api.currentSession() != null) {
            val next = runCatching {
                api.call(
                    "next",
                    buildJsonObject {
                        put("videoId", track.id)
                        put("isAudioOnly", true)
                        put("enablePersistentPlaylistPanel", true)
                    },
                    auth = true,
                )
            }.getOrNull()
            if (next != null) {
                parsePairedOfficialVideo(next, track.id)?.let { return it }
            }
        }

        // 2. Signed-out YouTube Music Videos search filtered strictly to Official Music Videos (OMV)
        val leadArtist = track.artists.firstOrNull()?.name.orEmpty()
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (leadArtist.isBlank()) return null

        val cleanSongTitle = track.title.trim()
        val searchResp = runCatching {
            api.callInEnglish(
                "search",
                buildJsonObject {
                    put("query", "$cleanSongTitle $leadArtist")
                    put("params", "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D") // Videos filter
                },
                auth = false,
            )
        }.getOrNull() ?: return null

        val hits = YtmParser.parseSearchTrackPage(searchResp).tracks
        val matched = hits.take(8).firstOrNull { hit -> isOfficialVideoMatch(hit, track) }
        return matched?.let { ResolvedMusicVideo(it.id, 0L) }
    }

    suspend fun resolveVideoCandidates(
        track: Track,
        maxHeight: Int = 720,
    ): Pair<ResolvedMusicVideo, List<InnerTubePlayerClient.VideoStreamUrl>>? {
        val official = resolveOfficialMusicVideo(track) ?: return null
        val vd = api.visitorData(fresh = false)
        val candidates = runCatching {
            playerClient.resolveVideoCandidates(official.videoId, vd, maxHeight)
        }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return null
        return official to candidates
    }

    companion object {
        private val VARIANT_WORDS = setOf(
            "live", "cover", "remix", "acoustic", "karaoke", "nightcore", "instrumental",
            "piano", "guitar", "drum", "bass", "reaction", "tutorial", "amv", "fmv",
            "teaser", "trailer", "short", "sped", "slowed", "reverb", "8d", "mashup",
            "parody", "concert", "fancam", "dance", "practice", "choreography", "lyric", "lyrics",
            "koplo", "dj", "jedag", "jedug", "dangdut", "lo-fi", "lofi", "bootleg", "remake",
        )

        /**
         * Ranks YouTube Music song search results so the ORIGINAL, MOST POPULAR studio version
         * always appears first (never buries originals underneath DJ / Remix / Koplo / Cover uploads
         * unless the user explicitly searched for those keywords!).
         */
        internal fun rankSearchSongs(query: String, tracks: List<Track>, topCardSong: Track? = null): List<Track> {
            val combined = buildList {
                if (topCardSong != null && tracks.none { it.id == topCardSong.id }) {
                    add(topCardSong)
                }
                addAll(tracks)
            }
            if (combined.size <= 1) return combined

            val queryNorm = normalizeSearchText(query)
            val queryTokens = queryNorm.split(' ').filter { it.isNotBlank() }.toSet()
            val userAskedVariant = queryTokens.any { it in VARIANT_WORDS }

            fun score(track: Track, originalIndex: Int): Double {
                var s = 0.0
                val titleNorm = normalizeSearchText(track.title)
                val artistNorm = normalizeSearchText(track.artistLine)
                val titleTokens = titleNorm.split(' ').filter { it.isNotBlank() }.toSet()
                val artistTokens = artistNorm.split(' ').filter { it.isNotBlank() }.toSet()
                val allTokens = titleTokens + artistTokens

                // 1. Top Result boost from YouTube Music's own lead card
                if (topCardSong != null && track.id == topCardSong.id) s += 38.0

                // 2. Exact / prefix title match with the query
                when {
                    titleNorm == queryNorm -> s += 45.0
                    titleNorm.startsWith(queryNorm) -> s += 28.0
                    queryNorm.isNotBlank() && titleNorm.contains(queryNorm) -> s += 16.0
                }
                if (queryTokens.isNotEmpty()) {
                    val matched = queryTokens.count { it in allTokens }
                    s += (matched.toDouble() / queryTokens.size) * 20.0
                }

                // 3. Official studio audio track (non-UGC video) + popularity plays count
                if (!track.video) s += 14.0
                val plays = track.plays ?: 0L
                if (plays > 0L) {
                    s += kotlin.math.ln(plays.toDouble() + 1.0) * 3.5
                }

                // 4. Strongly demote remixes / DJ / koplo / covers / slowed / karaoke when user didn't ask for them!
                if (!userAskedVariant) {
                    val variantHits = allTokens.count { it in VARIANT_WORDS }
                    if (variantHits > 0) s -= 55.0 * variantHits
                    if (titleNorm.contains("sped up") || titleNorm.contains("jedag jedug") || titleNorm.contains("full bass")) {
                        s -= 60.0
                    }
                }

                // 5. Mild tie-breaker preserving YouTube Music's relevance ordering among equally clean studio tracks
                s -= originalIndex * 1.2
                return s
            }

            return combined
                .mapIndexed { idx, t -> t to score(t, idx) }
                .sortedByDescending { it.second }
                .map { it.first }
        }

        private fun normalizeSearchText(raw: String): String = raw
            .lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        private val VIDEO_SUFFIX_REGEX = Regex(
            """\s*[\(\[【「『]?\s*(?:official\s*(?:music\s*)?video|official\s*mv|music\s*video|m/v|mv|hd|4k|uhd|hq|full\s*ver\.?|ver\.?)\s*[\)\]】」』]?""",
            RegexOption.IGNORE_CASE,
        )

        internal fun parsePairedOfficialVideo(root: JsonObject, songId: String): ResolvedMusicVideo? {
            val contents = root["contents"]?.jsonObject
                ?.get("singleColumnMusicWatchNextResultsRenderer")?.jsonObject
                ?.get("tabbedRenderer")?.jsonObject
                ?.get("watchNextTabbedResultsRenderer")?.jsonObject
                ?.get("tabs")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("tabRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("musicQueueRenderer")?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("playlistPanelRenderer")?.jsonObject
                ?.get("contents")?.jsonArray
                ?: return null

            for (item in contents) {
                val wrapper = item.jsonObject["playlistPanelVideoWrapperRenderer"]?.jsonObject ?: continue
                val primaryId = wrapper["primaryRenderer"]?.jsonObject
                    ?.get("playlistPanelVideoRenderer")?.jsonObject
                    ?.get("videoId")?.jsonPrimitive?.contentOrNull
                if (primaryId != songId) continue

                for (cp in wrapper["counterpart"]?.jsonArray.orEmpty()) {
                    val cpObj = cp.jsonObject
                    val renderer = cpObj["counterpartRenderer"]?.jsonObject
                        ?.get("playlistPanelVideoRenderer")?.jsonObject ?: continue
                    val cpId = renderer["videoId"]?.jsonPrimitive?.contentOrNull ?: continue
                    if (cpId == songId) continue
                    val navStr = renderer["navigationEndpoint"]?.toString().orEmpty()
                    if (!navStr.contains("MUSIC_VIDEO_TYPE_OMV")) continue

                    val seg = cpObj["segmentMap"]?.jsonObject?.get("segment")?.jsonArray?.firstOrNull()?.jsonObject
                    val videoStart = seg?.get("counterpartVideoStartTimeMilliseconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    val songStart = seg?.get("primaryVideoStartTimeMilliseconds")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    val offsetMs = if (videoStart != null && songStart != null) videoStart - songStart else 0L
                    return ResolvedMusicVideo(cpId, offsetMs)
                }
            }
            return null
        }

        /**
         * Strict Official Music Video matching mirroring ytm-rs's `sure_video` & `same_song`:
         * - Must be marked Official Music Video (`MUSIC_VIDEO_TYPE_OMV`), NEVER UGC/fan upload
         * - Artist must match (same channel ID or normalized artist name)
         * - Core song title must match, and no extra cover/live/short/remix qualifiers
         * - Duration must be compatible with full song (rejects 1:37 Short Ver. trailers for 4:37 songs!)
         */
        internal fun isOfficialVideoMatch(video: Track, song: Track): Boolean {
            if (!video.musicVideo) return false
            if (video.id == song.id) return true

            // 1. Duration check (rejects short trailers & full concerts)
            val sDur = song.durationSec
            val vDur = video.durationSec
            if (sDur != null && sDur > 0 && vDur != null && vDur > 0) {
                val minAllowed = (sDur * 0.70).toInt().coerceAtLeast(sDur - 35)
                val maxAllowed = sDur + maxOf(90, sDur / 2)
                if (vDur < minAllowed || vDur > maxAllowed) return false
            }

            // 2. Artist match
            if (video.artists.isEmpty() || song.artists.isEmpty()) return false
            val artistMatched = song.artists.any { sa ->
                video.artists.any { va -> sameArtistName(va.id, va.name, sa.id, sa.name) }
            }
            if (!artistMatched) return false

            // 3. Variant / qualifier safety (reject Cover / Live / Short / Acoustic / Nightcore / Lyric video unless song has it)
            val songVariants = extractVariants(song.title)
            val videoVariants = extractVariants(video.title)
            if ((videoVariants - songVariants).isNotEmpty()) return false

            // 4. Core title match (strip "Artist - " prefix and "(Official Music Video)" suffix)
            val songNorm = normalizeTitleForMatch(song.title, song.artists.map { it.name })
            val videoNorm = normalizeTitleForMatch(video.title, video.artists.map { it.name } + song.artists.map { it.name })
            if (songNorm.isBlank() || videoNorm.isBlank()) return false

            return videoNorm == songNorm ||
                videoNorm.startsWith(songNorm) ||
                songNorm.startsWith(videoNorm)
        }

        private fun sameArtistName(idA: String?, nameA: String, idB: String?, nameB: String): Boolean {
            if (!idA.isNullOrBlank() && idA == idB) return true
            val a = cleanNorm(nameA.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), ""))
            val b = cleanNorm(nameB.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), ""))
            if (a.isBlank() || b.isBlank()) return false
            return a == b || a.contains(b) || b.contains(a)
        }

        private fun extractVariants(title: String): Set<String> {
            val tokens = title.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }
            return tokens.filter { it in VARIANT_WORDS }.toSet()
        }

        private fun normalizeTitleForMatch(raw: String, artistNames: List<String>): String {
            var s = raw
            // Strip leading "Artist - " if video title starts with the artist name
            val dashIdx = s.indexOf(" - ")
            if (dashIdx > 0) {
                val lead = cleanNorm(s.substring(0, dashIdx))
                if (artistNames.any { cleanNorm(it) == lead && lead.isNotBlank() }) {
                    s = s.substring(dashIdx + 3)
                }
            }
            s = VIDEO_SUFFIX_REGEX.replace(s, "")
            // Strip parenthetical featuring tags for base title comparison
            s = s.replace(Regex("""\s*[\(\[](?:feat\.?|ft\.?|featuring|with)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            return cleanNorm(s)
        }

        private fun cleanNorm(s: String): String =
            s.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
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

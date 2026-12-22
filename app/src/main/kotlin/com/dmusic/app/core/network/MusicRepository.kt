package com.dmusic.app.core.network

import android.util.Log
import com.dmusic.app.core.cipher.EjsCipherSolver
import com.dmusic.app.core.model.AccountChannel
import com.dmusic.app.core.model.ArtistDetail
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Charts
import com.dmusic.app.core.model.CollectionDetail
import com.dmusic.app.core.model.CommentsPage
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.model.HomePage
import com.dmusic.app.core.model.MoodGroup
import com.dmusic.app.core.model.ResolvedStream
import com.dmusic.app.core.model.SearchLead
import com.dmusic.app.core.model.SearchPage
import com.dmusic.app.core.model.Shelf
import com.dmusic.app.core.model.ShelfKind
import com.dmusic.app.core.model.StreamWant
import com.dmusic.app.core.model.Suggestion
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.text.Normalizer
import java.util.concurrent.TimeUnit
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
class MusicRepository(
    val api: MusicApiClient,
    private val playerClient: StreamResolverClient,
    private val cipherSolver: EjsCipherSolver,
    private val http: OkHttpClient,
) {
    @Volatile private var preferVisionOsHlsUntilMs: Long = 0L
    private val json = Json { ignoreUnknownKeys = true }
    private val quickHttp = http.newBuilder().callTimeout(4, TimeUnit.SECONDS).build()

    fun markVisionOsFileCutoff() {
        preferVisionOsHlsUntilMs = System.currentTimeMillis() + 5 * 60_000L
    }

    /**
     * Calls InnerTube with the signed-in session when present, falling back to anonymous
     * if the signed-in call fails (400/401/403 or transient signed-in error) so Search,
     * Suggestions, and Radio never hang or return false connection errors.
     */
    private suspend fun callResilient(endpoint: String, body: JsonObject): JsonObject {
        if (api.currentSession() == null) return api.call(endpoint, body, auth = false)
        return runCatching { api.call(endpoint, body, auth = true) }.getOrElse { err ->
            val status = (err as? MusicApiException)?.status
            if (status == 400 || status == 401 || status == 403 || status == 429) {
                runCatching { Log.w("DMusicRepo", "callResilient($endpoint) auth HTTP $status -> falling back to anonymous") }
                api.call(endpoint, body, auth = false)
            } else {
                throw err
            }
        }
    }

    suspend fun home(params: String? = null): HomePage {
        val body = buildJsonObject {
            put("browseId", "FEmusic_home")
            if (params != null) put("params", params)
        }
        // Include podcast/video items when a mood/podcast chip filter is active so Podcast shelves never come back empty!
        val parsed = MusicResponseParser.parseHome(callResilient("browse", body), includeVideos = params != null)
        return if (params == null) {
            parsed.copy(shelves = stabilizeHomeShelfOrder(parsed.shelves))
        } else parsed
    }

    suspend fun homeMore(continuation: String): HomePage {
        val body = buildJsonObject { put("continuation", continuation) }
        return MusicResponseParser.parseHomeMore(api.call("browse", body, auth = true))
    }

    suspend fun moods(): List<MoodGroup> {
        val body = buildJsonObject { put("browseId", "FEmusic_moods_and_genres") }
        return MusicResponseParser.parseMoods(api.call("browse", body, auth = true))
    }

    suspend fun moodDetail(params: String): HomePage {
        val body = buildJsonObject {
            put("browseId", "FEmusic_moods_and_genres_category")
            put("params", params)
        }
        return MusicResponseParser.parseHome(api.call("browse", body, auth = true))
    }

    suspend fun charts(): Charts {
        val body = buildJsonObject {
            put("browseId", "FEmusic_charts")
            put("params", "sgYPRkVtdXNpY19leHBsb3Jl")
        }
        return MusicResponseParser.parseCharts(api.call("browse", body, auth = false))
    }

    suspend fun newAlbums(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_new_releases_albums") }
        return MusicResponseParser.parseGridCards(api.call("browse", body, auth = true))
    }

    suspend fun searchLead(query: String): SearchLead {
        val body = buildJsonObject { put("query", query) }
        return MusicResponseParser.parseSearchLead(callResilient("search", body))
    }

    suspend fun searchSongsRaw(query: String): SearchPage {
        val body = buildJsonObject {
            put("query", query)
            put("params", SearchFilter.Songs.params)
        }
        return MusicResponseParser.parseSearchTrackPage(callResilient("search", body))
    }

    suspend fun searchSongs(query: String, topCardSong: Track? = null): SearchPage {
        val page = searchSongsRaw(query)
        return page.copy(tracks = rankSearchSongs(query, page.tracks, topCardSong))
    }

    suspend fun searchMore(continuation: String): SearchPage {
        val body = buildJsonObject { put("continuation", continuation) }
        return MusicResponseParser.parseSearchTrackPage(callResilient("search", body))
    }

    suspend fun searchVideos(query: String): SearchPage {
        val body = buildJsonObject {
            put("query", query)
            put("params", SearchFilter.Videos.params)
        }
        return MusicResponseParser.parseSearchTrackPage(callResilient("search", body))
    }

    suspend fun searchCards(query: String, filter: SearchFilter): List<Card> {
        val body = buildJsonObject {
            put("query", query)
            put("params", filter.params)
        }
        return MusicResponseParser.parseSearchCards(callResilient("search", body))
    }

    suspend fun suggestions(input: String): Pair<List<Suggestion>, List<Card>> {
        val body = buildJsonObject { put("input", input) }
        val (sugs, cards) = MusicResponseParser.parseSuggestions(callResilient("music/get_search_suggestions", body))
        return sugs to rankSuggestionCards(input, cards)
    }

    /**
     * Searches LRCLib's indexed lyrics corpus when a user types a phrase of lyrics (3+ words),
     * returning `(trackName, artistName)` pairs whose actual lyric body matches the query!
     */
    suspend fun searchLyricsCandidates(query: String, limit: Int = 3): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val clean = normalizeSearchText(query)
            val tokens = clean.split(' ').filter { it.length >= 2 }.toSet()
            if (tokens.size < 3) return@withContext emptyList()
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query.trim())
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "DMusicAndroid/0.4.0")
                .get()
                .build()
            runCatching {
                quickHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                    arr.mapNotNull { it.jsonObject }
                        .mapNotNull { hit ->
                            val trackName = hit["trackName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            val artistName = hit["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            if (trackName.isBlank() || artistName.isBlank()) return@mapNotNull null
                            val body = normalizeSearchText(
                                hit["plainLyrics"]?.jsonPrimitive?.contentOrNull
                                    ?: hit["syncedLyrics"]?.jsonPrimitive?.contentOrNull
                                    ?: "",
                            )
                            val titleArtist = normalizeSearchText("$trackName $artistName")
                            val bodyMatches = tokens.count { it in body }
                            val exactPhraseInLyrics = clean.length >= 8 && body.contains(clean)
                            val titleMatches = tokens.count { it in titleArtist }
                            val score = (if (exactPhraseInLyrics) 100 else 0) + bodyMatches * 10 + titleMatches * 4
                            if (exactPhraseInLyrics || bodyMatches >= (tokens.size * 2) / 3) {
                                Triple(trackName, artistName, score)
                            } else null
                        }
                        .sortedByDescending { it.third }
                        .distinctBy { normalizeSearchText("${it.first} ${it.second}") }
                        .take(limit)
                        .map { it.first to it.second }
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Resolves a single pasted YouTube / YouTube Music URL directly into a playable Target.
     */
    suspend fun resolveDirectLink(rawInput: String): Target? {
        val trimmed = rawInput.trim()
        if (!trimmed.contains("youtu", ignoreCase = true) && !trimmed.startsWith("http", ignoreCase = true)) {
            return null
        }
        val videoId = extractYouTubeVideoId(trimmed)
        if (videoId != null) {
            val radioHits = runCatching { radio(videoId, limit = 3) }.getOrDefault(emptyList())
            val found = radioHits.firstOrNull { it.id == videoId }
                ?: Track(id = videoId, title = "YouTube Track")
            return Target.Song(found)
        }
        val listId = Regex("""[?&]list=([A-Za-z0-9_-]{10,})""").find(trimmed)?.groupValues?.get(1)
        if (!listId.isNullOrBlank()) {
            return if (listId.startsWith("OLAK5uy_") || listId.startsWith("MPRE")) {
                Target.Album(listId)
            } else {
                Target.Playlist(listId)
            }
        }
        val browseId = Regex("""/browse/([A-Za-z0-9_-]{8,})""").find(trimmed)?.groupValues?.get(1)
        if (!browseId.isNullOrBlank()) {
            return when {
                browseId.startsWith("MPRE") -> Target.Album(browseId)
                browseId.startsWith("UC") -> Target.Artist(browseId)
                else -> Target.Playlist(browseId)
            }
        }
        return null
    }

    suspend fun relatedShelves(videoId: String): List<Shelf> {
        val watch = callResilient("next", buildJsonObject { put("videoId", videoId) })
        val browseId = MusicResponseParser.extractRelatedBrowseId(watch) ?: return emptyList()
        val page = callResilient("browse", buildJsonObject { put("browseId", browseId) })
        return MusicResponseParser.parseRelatedShelves(page)
    }

    suspend fun relatedTracks(videoId: String): List<Track> {
        val shelves = runCatching { relatedShelves(videoId) }.getOrDefault(emptyList())
        return buildList {
            for (shelf in shelves) {
                when (val k = shelf.kind) {
                    is ShelfKind.Songs -> addAll(k.tracks)
                    is ShelfKind.Cards -> k.cards.mapNotNull { (it.target as? Target.Song)?.track }.let(::addAll)
                }
            }
        }.distinctBy { it.id }
    }

    suspend fun album(id: String): CollectionDetail {
        val body = buildJsonObject { put("browseId", id) }
        return MusicResponseParser.parseCollection(api.call("browse", body, auth = false), id, isAlbum = true)
    }

    suspend fun playlist(id: String): CollectionDetail {
        val browseId = if (id.startsWith("VL") || id.startsWith("MP")) id else "VL$id"
        val body = buildJsonObject { put("browseId", browseId) }
        val first = MusicResponseParser.parseCollection(callResilient("browse", body), id, isAlbum = false)
        val allTracks = first.tracks.toMutableList()
        val seenIds = first.tracks.mapTo(HashSet()) { it.id }
        var cont = first.continuation
        var pages = 0
        while (!cont.isNullOrBlank() && pages < 8) {
            pages++
            val nextPage = runCatching {
                val nextJson = callResilient("browse", buildJsonObject { put("continuation", cont) })
                MusicResponseParser.parseCollection(nextJson, id, isAlbum = false)
            }.getOrNull() ?: break
            if (nextPage.tracks.isEmpty()) break
            nextPage.tracks.forEach { t ->
                if (seenIds.add(t.id)) allTracks.add(t)
            }
            cont = nextPage.continuation
        }
        return first.copy(tracks = allTracks, continuation = cont)
    }

    suspend fun artist(id: String): ArtistDetail {
        val body = buildJsonObject { put("browseId", id) }
        return MusicResponseParser.parseArtist(api.call("browse", body, auth = true), id)
    }

    suspend fun radio(videoId: String, limit: Int = 25): List<Track> {
        val body = buildJsonObject {
            put("playlistId", "RDAMVM$videoId")
            put("params", "wAEB8gECeAE%3D")
            put("enablePersistentPlaylistPanel", true)
            put("isAudioOnly", true)
            put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        }
        val (tracks, _) = MusicResponseParser.parseRadioPanel(callResilient("next", body))
        return tracks.take(limit)
    }

    suspend fun youtubePlainLyrics(videoId: String): String? {
        val watch = api.call("next", buildJsonObject { put("videoId", videoId) }, auth = false)
        val browseId = MusicResponseParser.extractLyricsBrowseId(watch) ?: return null
        val page = api.call("browse", buildJsonObject { put("browseId", browseId) }, auth = false)
        return MusicResponseParser.parseYoutubePlainLyrics(page)
    }

    suspend fun likedSongs(): CollectionDetail = playlist("LM")

    suspend fun savedPlaylists(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_liked_playlists") }
        return MusicResponseParser.parseGridCards(api.callSignedIn("browse", body))
    }

    suspend fun savedAlbums(): List<Card> {
        val body = buildJsonObject { put("browseId", "FEmusic_liked_albums") }
        return MusicResponseParser.parseGridCards(api.callSignedIn("browse", body))
    }

    suspend fun uploads(): List<Track> {
        val body = buildJsonObject { put("browseId", "FEmusic_library_privately_owned_tracks") }
        val (first, firstToken) = MusicResponseParser.parseUploads(api.callSignedIn("browse", body))
        val all = first.toMutableList()
        var token = firstToken
        var pages = 0
        while (!token.isNullOrBlank() && pages < 5) {
            val activeToken = token
            val (more, nextTok) = MusicResponseParser.parseUploads(
                api.callSignedIn("browse", buildJsonObject { put("continuation", activeToken) })
            )
            if (more.isEmpty()) break
            all.addAll(more)
            token = nextTok
            pages++
        }
        return all.distinctBy { it.id }
    }

    suspend fun channels(): List<AccountChannel> {
        val resp = api.callAsGoogleAccount("account/accounts_list", buildJsonObject {})
        return MusicResponseParser.parseChannels(resp)
    }

    // ------------------------------------------------------------------ Playlist Management

    suspend fun createPlaylist(title: String, videoIds: List<String> = emptyList()): String {
        val safeTitle = title.filter { it != '<' && it != '>' }.trim().ifBlank { "Playlist Baru" }
        val body = buildJsonObject {
            put("title", safeTitle)
            put("description", "")
            put("privacyStatus", "PRIVATE")
            if (videoIds.isNotEmpty()) {
                put("videoIds", buildJsonArray {
                    videoIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                })
            }
        }
        val resp = api.callSignedIn("playlist/create", body)
        return resp["playlistId"]?.jsonPrimitive?.contentOrNull
            ?: error("YouTube Music tidak mengembalikan ID playlist")
    }

    suspend fun editPlaylist(playlistId: String, title: String, description: String = "") {
        val cleanId = playlistId.removePrefix("VL")
        val actions = buildJsonArray {
            add(buildJsonObject {
                put("action", "ACTION_SET_PLAYLIST_NAME")
                put("playlistName", title.trim())
            })
            add(buildJsonObject {
                put("action", "ACTION_SET_PLAYLIST_DESCRIPTION")
                put("playlistDescription", description.trim())
            })
        }
        api.callSignedIn(
            "browse/edit_playlist",
            buildJsonObject {
                put("playlistId", cleanId)
                put("actions", actions)
            },
        )
    }

    suspend fun deletePlaylist(playlistId: String) {
        val cleanId = playlistId.removePrefix("VL")
        api.callSignedIn("playlist/delete", buildJsonObject { put("playlistId", cleanId) })
    }

    suspend fun addTracksToPlaylist(playlistId: String, videoIds: List<String>) {
        if (videoIds.isEmpty()) return
        val cleanId = playlistId.removePrefix("VL")
        val actions = buildJsonArray {
            videoIds.forEach { vid ->
                add(buildJsonObject {
                    put("action", "ACTION_ADD_VIDEO")
                    put("addedVideoId", vid)
                    put("dedupeOption", "DEDUPE_OPTION_DROP_DUPLICATE")
                })
            }
        }
        api.callSignedIn(
            "browse/edit_playlist",
            buildJsonObject {
                put("playlistId", cleanId)
                put("actions", actions)
            },
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, videoId: String, setVideoId: String? = null) {
        val cleanId = playlistId.removePrefix("VL")
        val actionObj = if (!setVideoId.isNullOrBlank()) {
            buildJsonObject {
                put("action", "ACTION_REMOVE_VIDEO")
                put("removedVideoId", videoId)
                put("setVideoId", setVideoId)
            }
        } else {
            buildJsonObject {
                put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put("removedVideoId", videoId)
            }
        }
        api.callSignedIn(
            "browse/edit_playlist",
            buildJsonObject {
                put("playlistId", cleanId)
                put("actions", buildJsonArray { add(actionObj) })
            },
        )
    }

    // ------------------------------------------------------------------ Comments & Heatmap

    suspend fun comments(videoId: String): CommentsPage {
        val watch = callResilient("next", buildJsonObject { put("videoId", videoId) })
        val token = MusicResponseParser.extractCommentsToken(watch)
            ?: return CommentsPage(commentsDisabled = true)
        val firstPage = callResilient("next", buildJsonObject { put("continuation", token) })
        return MusicResponseParser.parseCommentsPage(firstPage, depth = 0)
    }

    suspend fun commentsPage(token: String, depth: Int = 0): CommentsPage {
        val resp = callResilient("next", buildJsonObject { put("continuation", token) })
        return MusicResponseParser.parseCommentsPage(resp, depth = depth)
    }

    suspend fun postComment(createParams: String, text: String) {
        api.callSignedIn(
            "comment/create_comment",
            buildJsonObject {
                put("createCommentParams", createParams)
                put("commentText", text.trim())
            },
        )
    }

    suspend fun postCommentReply(replyParams: String, text: String) {
        api.callSignedIn(
            "comment/create_comment_reply",
            buildJsonObject {
                put("createReplyParams", replyParams)
                put("commentText", text.trim())
            },
        )
    }

    suspend fun performCommentAction(actionToken: String) {
        api.callSignedIn(
            "comment/perform_comment_action",
            buildJsonObject {
                put("actions", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(actionToken)) })
            },
        )
    }

    suspend fun heatmap(videoId: String): TrackHeatmap? {
        return runCatching {
            val resp = api.callYoutube("next", buildJsonObject { put("videoId", videoId) }, auth = false)
            TrackHeatmap.parse(resp)
        }.getOrNull()
    }

    /**
     * Audio Track Switcher (OMV -> Studio ATV): resolves the official studio audio counterpart
     * of a Music Video track (matching ytm-rs's `paired_song` + `searched_song`).
     */
    suspend fun pairedStudioSong(track: Track): Track? {
        if (!track.video && !track.musicVideo) return null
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
                parsePairedStudioSong(next, track.id)?.let { return it }
            }
        }
        val cleanTitle = baseTitleNorm(track.title)
        val leadArtist = track.artists.firstOrNull()?.name.orEmpty()
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanTitle.isBlank() || leadArtist.isBlank()) return null
        val page = runCatching { searchSongsRaw("$cleanTitle $leadArtist") }.getOrNull() ?: return null
        return page.tracks.firstOrNull { cand ->
            !cand.video &&
                baseTitleNorm(cand.title) == cleanTitle &&
                cand.artists.any { ca ->
                    val cn = normalizeSearchText(ca.name)
                    val ln = normalizeSearchText(leadArtist)
                    cn == ln || cn.contains(ln) || ln.contains(cn)
                }
        }
    }

    private fun parsePairedStudioSong(root: JsonObject, videoId: String): Track? {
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
            if (primaryId != videoId) continue
            for (cp in wrapper["counterpart"]?.jsonArray.orEmpty()) {
                val renderer = cp.jsonObject["counterpartRenderer"]?.jsonObject
                    ?.get("playlistPanelVideoRenderer")?.jsonObject ?: continue
                val cpId = renderer["videoId"]?.jsonPrimitive?.contentOrNull ?: continue
                if (cpId == videoId) continue
                val navStr = renderer["navigationEndpoint"]?.toString().orEmpty()
                if (!navStr.contains("MUSIC_VIDEO_TYPE_ATV")) continue
                val title = renderer["title"]?.jsonObject?.get("runs")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull ?: continue
                return Track(id = cpId, title = title, video = false, musicVideo = false)
            }
        }
        return null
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
            val (name, handle, avatar) = MusicResponseParser.parseAccountInfo(menu)
            session = session.copy(
                accountName = name ?: session.accountName,
                accountHandle = handle ?: session.accountHandle,
                avatarUrl = avatar ?: session.avatarUrl,
            )
            api.signIn(session)
        }
        return session
    }

    /** Refreshes account name, handle, and Google profile photo for an existing signed-in session. */
    suspend fun refreshAccountProfile(): GoogleSession? {
        val cur = api.currentSession() ?: return null
        return runCatching {
            val menu = api.callSignedIn("account/account_menu", buildJsonObject { put("deviceTheme", "DEVICE_THEME_SUPPORTED") })
            val (name, handle, avatar) = MusicResponseParser.parseAccountInfo(menu)
            val updated = cur.copy(
                accountName = name?.takeIf { it.isNotBlank() } ?: cur.accountName,
                accountHandle = handle?.takeIf { it.isNotBlank() } ?: cur.accountHandle,
                avatarUrl = avatar?.takeIf { it.isNotBlank() } ?: cur.avatarUrl,
            )
            if (updated != cur) {
                api.signIn(updated)
            }
            updated
        }.getOrNull()
    }

    suspend fun warmPremiumSolver() {
        val acc = api.currentSession()
        if (acc != null && acc.isPremium) {
            runCatching { cipherSolver.warm() }
        }
    }

    suspend fun resolveVideoStream(videoId: String, maxHeight: Int = 720): StreamResolverClient.VideoStreamUrl? {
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

        val hits = MusicResponseParser.parseSearchTrackPage(searchResp).tracks
        val matched = hits.take(8).firstOrNull { hit -> isOfficialVideoMatch(hit, track) }
        return matched?.let { ResolvedMusicVideo(it.id, 0L) }
    }

    suspend fun resolveVideoQualities(
        track: Track,
        maxHeight: Int = 2160,
    ): Pair<ResolvedMusicVideo, List<StreamResolverClient.VideoQualityOption>>? {
        val official = resolveOfficialMusicVideo(track) ?: return null
        val vd = api.fastVisitorData()
        val qualities = runCatching {
            playerClient.resolveVideoQualities(official.videoId, vd, maxHeight)
        }.getOrDefault(emptyList())
        if (qualities.isEmpty()) return null
        return official to qualities
    }

    suspend fun resolveVideoCandidates(
        track: Track,
        maxHeight: Int = 2160,
    ): Pair<ResolvedMusicVideo, List<StreamResolverClient.VideoStreamUrl>>? {
        val (official, qualities) = resolveVideoQualities(track, maxHeight) ?: return null
        return official to qualities.map { it.candidate }
    }

    companion object {
        private val VARIANT_WORDS = setOf(
            "live", "cover", "remix", "acoustic", "karaoke", "nightcore", "instrumental",
            "piano", "guitar", "drum", "bass", "reaction", "tutorial", "amv", "fmv",
            "teaser", "trailer", "short", "sped", "slowed", "reverb", "8d", "mashup",
            "parody", "concert", "fancam", "dance", "practice", "choreography", "lyric", "lyrics",
            "lirik", "koplo", "dj", "jedag", "jedug", "dangdut", "lo-fi", "lofi", "bootleg", "remake",
            "chord", "tiktok", "viral", "party", "arab", "minecraft", "animation", "version", "ver",
        )

        private val TITLE_DECORATOR_REGEX = Regex(
            """\s*[\(\[【「『]\s*(?:feat\.?|ft\.?|featuring|with|official\s*(?:music\s*)?(?:video|audio)|audio|remaster(?:ed)?(?:\s*\d{4})?|lyric(?:s)?(?:\s*video)?|hd|4k|hq|mv|m/v)[^\)\]】」』]*[\)\]】」』]""",
            RegexOption.IGNORE_CASE,
        )

        private val COMBINING_MARKS_REGEX = Regex("""\p{Mn}+""")

        internal fun extractYouTubeVideoId(url: String): String? {
            val patterns = listOf(
                Regex("""(?:youtube\.com|music\.youtube\.com)/watch\?(?:[^#]*&)?v=([A-Za-z0-9_-]{11})"""),
                Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
                Regex("""(?:youtube\.com|music\.youtube\.com)/shorts/([A-Za-z0-9_-]{11})"""),
            )
            return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.get(1) }
        }

        /**
         * Keeps Home shelves in a predictable hierarchy across refreshes so YouTube Music's A/B rotation
         * doesn't randomly swap "Dari koleksi Anda" above and below "Mix lagu" / "Pilihan cepat".
         */
        internal fun stabilizeHomeShelfOrder(shelves: List<Shelf>): List<Shelf> {
            if (shelves.size <= 1) return shelves
            fun priorityFor(shelf: Shelf): Int {
                val t = shelf.title.lowercase().trim()
                return when {
                    t.contains("dengarkan lagi") || t.contains("listen again") || t.contains("dengar semula") || t.contains("もう一度聴く") -> 0
                    t.contains("dari koleksi") || t.contains("from your library") || t.contains("daripada pustaka") || t.contains("ライブラリから") -> 1
                    t.contains("pilihan cepat") || t.contains("quick picks") || t.contains("mix lagu") || t.contains("mixed for you") || t.contains("pilihan pantas") -> 2
                    t.contains("favorit yang terlupakan") || t.contains("forgotten favorites") -> 3
                    else -> 10
                }
            }
            return shelves
                .withIndex()
                .sortedWith(compareBy<IndexedValue<Shelf>> { priorityFor(it.value) }.thenBy { it.index })
                .map { it.value }
        }

        /**
         * Upgrades an unfiltered Top Result card to its official studio audio counterpart (ATV)
         * when YTM returns a Music Video, a slowed/reverb/tiktok spam variant, or an unrelated track
         * while `songs` contains a verified official studio match for `query`.
         */
        internal fun upgradeTopCardToOfficialAudio(
            lead: SearchLead,
            songs: List<Track>,
            query: String = "",
        ): SearchLead {
            val topCard = lead.top ?: return lead
            val topSong = (topCard.target as? Target.Song)?.track ?: return lead
            val queryTokens = normalizeSearchText(query).split(' ').filter { it.isNotBlank() }.toSet()
            val userAskedVariant = queryTokens.any { it in VARIANT_WORDS }
            val topTokens = normalizeSearchText("${topSong.title} ${topSong.artistLine}").split(' ').filter { it.isNotBlank() }.toSet()
            val topIsSpamVariant = !userAskedVariant && (
                topTokens.any { it in VARIANT_WORDS } ||
                    topSong.title.contains("slowed", ignoreCase = true) ||
                    topSong.title.contains("reverb", ignoreCase = true) ||
                    topSong.title.contains("tiktok", ignoreCase = true) ||
                    topSong.title.contains("sped up", ignoreCase = true)
                )
            val topUnrelatedToQuery = queryTokens.isNotEmpty() && queryTokens.none { it in topTokens }

            val studioMatch: Track? = if (topSong.video) {
                val topBase = baseTitleNorm(topSong.title)
                val topArtists = topSong.artists.map { normalizeSearchText(it.name) }.filter { it.isNotBlank() }
                songs.firstOrNull { candidate ->
                    !candidate.video &&
                        baseTitleNorm(candidate.title) == topBase &&
                        (topArtists.isEmpty() || candidate.artists.any { ca ->
                            val cn = normalizeSearchText(ca.name)
                            topArtists.any { ta -> cn == ta || cn.contains(ta) || ta.contains(cn) }
                        })
                }
            } else null

            val replacement = studioMatch ?: if ((topIsSpamVariant || topUnrelatedToQuery) && queryTokens.isNotEmpty()) {
                val bestOfficial = songs.firstOrNull { cand ->
                    val ct = normalizeSearchText("${cand.title} ${cand.artistLine}").split(' ').toSet()
                    !cand.video &&
                        ct.none { it in VARIANT_WORDS } &&
                        queryTokens.any { it in ct }
                }
                bestOfficial
            } else null

            val chosen = replacement ?: return lead
            return lead.copy(
                top = topCard.copy(
                    title = chosen.title,
                    subtitle = listOfNotNull(
                        chosen.artistLine.takeIf { it.isNotBlank() && it != "Unknown Artist" },
                        chosen.album?.name?.takeIf { it.isNotBlank() },
                        chosen.durationLabel.takeIf { it.isNotBlank() },
                    ).joinToString(" • ").ifBlank { topCard.subtitle },
                    thumbs = chosen.thumbs.ifEmpty { topCard.thumbs },
                    target = Target.Song(chosen),
                    links = chosen.artists.ifEmpty { topCard.links },
                )
            )
        }

        internal fun rankSuggestionCards(query: String, cards: List<Card>): List<Card> {
            if (cards.size <= 1) return cards
            val queryTokens = normalizeSearchText(query).split(' ').filter { it.isNotBlank() }.toSet()
            val userAskedVariant = queryTokens.any { it in VARIANT_WORDS }
            return cards.sortedByDescending { card ->
                var s = 0.0
                when (val t = card.target) {
                    is Target.Song -> {
                        val tr = t.track
                        if (!tr.video) s += 20.0
                        if (tr.firstArtistId != null) s += 8.0
                        tr.plays?.let { if (it > 0L) s += kotlin.math.ln(it.toDouble() + 1.0) * 4.0 }
                        if (!userAskedVariant) {
                            val tokens = normalizeSearchText("${tr.title} ${tr.artistLine}").split(' ').toSet()
                            val hits = tokens.count { it in VARIANT_WORDS }
                            if (hits > 0) s -= 55.0 * hits
                        }
                    }
                    is Target.Artist -> s += 18.0
                    is Target.Album -> s += 12.0
                    is Target.Playlist -> s += 6.0
                }
                s
            }
        }

        /**
         * Unified Spotify/YTM-grade search ranker balancing:
         * 1. Authenticity & Official Studio Audio (`MUSIC_VIDEO_TYPE_ATV`, verified artist channel, album, plays)
         * 2. Diacritic-insensitive (`eńau` == `enau`) & feat-stripped base title + artist matching
         * 3. Lyric-search intelligence (preserves YouTube Music's semantic lyric match + LRCLib lyric hits)
         * 4. Strict demotion of unofficial covers, DJ/Koplo/TikTok remixes, and 1-minute clips unless requested
         */
        internal fun rankSearchSongs(
            query: String,
            tracks: List<Track>,
            topCardSong: Track? = null,
            leadSongs: List<Track> = emptyList(),
            lyricMatchedIds: Set<String> = emptySet(),
        ): List<Track> {
            val ytmRankById = HashMap<String, Int>()
            tracks.forEachIndexed { idx, t -> ytmRankById.putIfAbsent(t.id, idx) }

            val merged = LinkedHashMap<String, Track>()
            tracks.forEach { merged.putIfAbsent(it.id, it) }
            if (topCardSong != null) merged.putIfAbsent(topCardSong.id, topCardSong)
            leadSongs.forEach { merged.putIfAbsent(it.id, it) }

            // Drop duplicate Music Video entries when the exact same official studio ATV song is already present
            val studioKeys = merged.values
                .filter { !it.video }
                .map { "${baseTitleNorm(it.title)}|${normalizeSearchText(it.artists.firstOrNull()?.name.orEmpty())}" }
                .toSet()

            val combined = merged.values.filter { t ->
                if (!t.video) true
                else {
                    val key = "${baseTitleNorm(t.title)}|${normalizeSearchText(t.artists.firstOrNull()?.name.orEmpty())}"
                    key !in studioKeys
                }
            }
            if (combined.size <= 1) return combined

            val queryNorm = normalizeSearchText(query)
            val queryTokens = queryNorm.split(' ').filter { it.isNotBlank() }.toSet()
            val userAskedVariant = queryTokens.any { it in VARIANT_WORDS }

            // Detect lyric-based search: 4+ words OR YTM's #1 song shares <= 1 token with the query
            val topYtm = tracks.firstOrNull()
            val topYtmOverlap = if (topYtm != null && queryTokens.isNotEmpty()) {
                val topTokens = normalizeSearchText("${topYtm.title} ${topYtm.artistLine}").split(' ').toSet()
                queryTokens.count { it in topTokens }.toDouble() / queryTokens.size
            } else 1.0
            val isLyricQuery = lyricMatchedIds.isNotEmpty() ||
                (queryTokens.size >= 4 && topYtmOverlap < 0.45) ||
                (queryTokens.size >= 3 && topYtmOverlap == 0.0)

            fun score(track: Track): Double {
                var s = 0.0
                val titleNorm = normalizeSearchText(track.title)
                val baseNorm = baseTitleNorm(track.title)
                val artistNorm = normalizeSearchText(track.artistLine)
                val titleTokens = titleNorm.split(' ').filter { it.isNotBlank() }.toSet()
                val baseTokens = baseNorm.split(' ').filter { it.isNotBlank() }.toSet()
                val artistTokens = artistNorm.split(' ').filter { it.isNotBlank() }.toSet()
                val allTokens = titleTokens + artistTokens
                val ytmIndex = ytmRankById[track.id]

                // 1. Lyric match signal (LRCLib verified + YouTube Music's own top semantic lyric hits)
                if (track.id in lyricMatchedIds) s += 55.0
                if (ytmIndex != null) {
                    s += if (isLyricQuery) {
                        (44.0 - ytmIndex * 6.5).coerceAtLeast(0.0)
                    } else {
                        (18.0 - ytmIndex * 1.4).coerceAtLeast(0.0)
                    }
                }

                // 2. Top Result boost (preferring official studio tracks over UGC video)
                if (topCardSong != null && track.id == topCardSong.id) {
                    s += if (!track.video) 32.0 else 14.0
                }

                // 3. Diacritic-free & feat-stripped Title + Artist matching
                if (!isLyricQuery) {
                    when {
                        titleNorm == queryNorm -> s += 46.0
                        baseNorm == queryNorm -> s += 44.0
                        baseNorm.isNotBlank() && queryNorm.startsWith(baseNorm) && artistTokens.any { it in queryTokens } -> s += 44.0
                        baseNorm.startsWith(queryNorm) || titleNorm.startsWith(queryNorm) -> s += 28.0
                        queryNorm.isNotBlank() && (baseNorm.contains(queryNorm) || titleNorm.contains(queryNorm)) -> s += 18.0
                    }
                    if (queryTokens.isNotEmpty()) {
                        val matchedAll = queryTokens.count { it in allTokens }
                        val matchedTitle = queryTokens.count { it in baseTokens }
                        val matchedArtist = queryTokens.count { it in artistTokens }
                        s += (matchedAll.toDouble() / queryTokens.size) * 26.0
                        if (matchedTitle > 0 && matchedArtist > 0) {
                            // Query specified BOTH song title AND real artist (e.g. "sesi potret enau" -> eńau!)
                            s += 22.0
                        }
                    }
                } else if (queryTokens.isNotEmpty()) {
                    // For lyric queries, give only a tiny title tie-breaker so random title-word collisions never beat the real song
                    val matchedAll = queryTokens.count { it in allTokens }
                    s += (matchedAll.toDouble() / queryTokens.size) * 6.0
                }

                // 4. Authenticity & Official Studio Audio + Popularity
                if (!track.video) s += 24.0
                if (track.firstArtistId != null) s += 8.0
                if (track.album != null) s += 5.0
                val plays = track.plays ?: 0L
                if (plays > 0L) {
                    s += kotlin.math.ln(plays.toDouble() + 1.0) * 4.0
                }

                // 5. Demote short TikTok clips / trailers & spammy unofficial variants unless explicitly requested
                val dur = track.durationSec
                if (!userAskedVariant) {
                    if (dur != null && dur in 1..75) s -= 32.0
                    val variantHits = allTokens.count { it in VARIANT_WORDS }
                    if (variantHits > 0) s -= 55.0 * variantHits
                    if (titleNorm.contains("sped up") || titleNorm.contains("jedag jedug") ||
                        titleNorm.contains("full bass") || titleNorm.contains("lirik lagu") ||
                        titleNorm.contains("party style")
                    ) {
                        s -= 65.0
                    }
                }
                return s
            }

            return combined
                .map { t -> t to score(t) }
                .sortedByDescending { it.second }
                .map { it.first }
        }

        internal fun normalizeSearchText(raw: String): String {
            val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
            val asciiFolded = COMBINING_MARKS_REGEX.replace(decomposed, "")
            return asciiFolded
                .lowercase()
                .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        internal fun baseTitleNorm(raw: String): String {
            val stripped = TITLE_DECORATOR_REGEX.replace(raw, "")
            return normalizeSearchText(stripped)
        }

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

        private fun cleanNorm(s: String): String {
            val decomposed = Normalizer.normalize(s, Normalizer.Form.NFD)
            return COMBINING_MARKS_REGEX.replace(decomposed, "")
                .lowercase()
                .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
                .trim()
        }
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
        backupStreamHls: Boolean = false,
        want: StreamWant = StreamWant.Play,
        allowHls: Boolean = true,
        qualityTier: com.dmusic.app.core.vault.AudioQualityTier = com.dmusic.app.core.vault.AudioQualityTier.Ultra,
    ): ResolvedStream {
        val session = api.currentSession()
        val wantPremium256 = qualityTier == com.dmusic.app.core.vault.AudioQualityTier.Ultra && highQualityPremium
        if (!backupStreamHls && wantPremium256 && session != null && session.isPremium && cipherSolver.isReady()) {
            withTimeoutOrNull(7_000L) {
                runCatching { playerClient.webMusicPremiumStream(session, cipherSolver, videoId, want, qualityTier) }.getOrNull()
            }?.let { return it }
        }

        // Fast non-blocking visitorData; fetch swiftly ONLY if empty (VISIONOS requires non-empty visitorData!)
        var vd = api.fastVisitorData()
        if (vd.isBlank()) {
            vd = withTimeoutOrNull(2_500L) { runCatching { api.visitorData(fresh = false) }.getOrNull() }.orEmpty()
        }

        if (allowHls && (backupStreamHls || System.currentTimeMillis() < preferVisionOsHlsUntilMs)) {
            runCatching {
                return playerClient.visionOsHlsStream(videoId, vd)
            }
        }

        var visionRes = runCatching { playerClient.visionOsStream(videoId, vd, want, qualityTier) }
        if (visionRes.isSuccess) return visionRes.getOrThrow()
        var visionErr = visionRes.exceptionOrNull()
        runCatching { Log.w("DMusicStream", "VISIONOS failed for $videoId: ${visionErr?.message}") }

        // If VISIONOS refused with LOGIN_REQUIRED (often stale/missing visitorData), refresh visitorData once & retry!
        if ((visionErr as? PlayerRefusedException)?.status.equals("LOGIN_REQUIRED", ignoreCase = true)) {
            val freshVd = withTimeoutOrNull(2_500L) { runCatching { api.visitorData(fresh = true) }.getOrNull() }.orEmpty()
            if (freshVd.isNotBlank() && freshVd != vd) {
                vd = freshVd
                visionRes = runCatching { playerClient.visionOsStream(videoId, vd, want, qualityTier) }
                if (visionRes.isSuccess) return visionRes.getOrThrow()
                visionErr = visionRes.exceptionOrNull()
            }
        }

        // Fast Made-for-Kids / alternate mobile client fallback (<200ms)
        runCatching {
            return playerClient.iosProducerStream(videoId, vd, qualityTier)
        }.onFailure { e ->
            runCatching { Log.w("DMusicStream", "IOS_PRODUCER failed for $videoId: ${e.message}") }
        }

        // Fast VISIONOS HLS 234 fallback (<250ms, works even when progressive URLs are cut off)
        if (allowHls) {
            runCatching {
                return playerClient.visionOsHlsStream(videoId, vd)
            }.onFailure { e ->
                runCatching { Log.w("DMusicStream", "VISIONOS_HLS failed for $videoId: ${e.message}") }
            }
        }

        // Only invoke V8 EJS cipher solver when signed in AND track specifically requires login/age/Premium (bounded 10s!)
        if (session != null && (session.isPremium || visionErr is PlayerRefusedException)) {
            withTimeoutOrNull(10_000L) {
                runCatching { playerClient.webMusicPremiumStream(session, cipherSolver, videoId, want, qualityTier) }.getOrNull()
            }?.let { return it }
        }

        throw (visionErr ?: IllegalStateException("Tidak dapat memuat stream audio untuk lagu ini"))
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

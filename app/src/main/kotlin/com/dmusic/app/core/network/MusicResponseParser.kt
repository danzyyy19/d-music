package com.dmusic.app.core.network

import com.dmusic.app.core.model.AccountChannel
import com.dmusic.app.core.model.ArtistDetail
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Charts
import com.dmusic.app.core.model.Chip
import com.dmusic.app.core.model.CollectionDetail
import com.dmusic.app.core.model.CommentsPage
import com.dmusic.app.core.model.HomePage
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Mood
import com.dmusic.app.core.model.MoodGroup
import com.dmusic.app.core.model.SearchLead
import com.dmusic.app.core.model.SearchPage
import com.dmusic.app.core.model.Shelf
import com.dmusic.app.core.model.ShelfKind
import com.dmusic.app.core.model.SpellingCorrection
import com.dmusic.app.core.model.Suggestion
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.TrackComment
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 1:1 Kotlin port of ytm-rs's `src/ytm.rs` InnerTube response parsers.
 */
object MusicResponseParser {

    fun parseHome(root: JsonObject, includeVideos: Boolean = false): HomePage {
        val sec = root.obj("contents")
            ?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()
            ?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer") ?: return HomePage()

        val chips = sec.obj("header")?.obj("chipCloudRenderer")?.arr("chips").orEmpty()
            .mapNotNull { it.asObj()?.obj("chipCloudChipRenderer") }
            .mapNotNull { c ->
                val title = runsText(c["text"]) ?: return@mapNotNull null
                val selected = c.bool("isSelected") == true
                val ep = if (selected) c.obj("onDeselectedCommand") else c.obj("navigationEndpoint")
                val params = ep?.obj("browseEndpoint")?.str("params")
                Chip(title = title, params = params, selected = selected)
            }
        return HomePage(
            chips = chips,
            shelves = parseShelves(sec["contents"], includeVideos),
            continuation = extractContinuation(sec),
        )
    }

    fun parseHomeMore(root: JsonObject, includeVideos: Boolean = false): HomePage {
        val sec = root.obj("continuationContents")?.obj("sectionListContinuation") ?: return HomePage()
        return HomePage(
            shelves = parseShelves(sec["contents"], includeVideos),
            continuation = extractContinuation(sec),
        )
    }

    fun parseMoods(root: JsonObject): List<MoodGroup> {
        val sec = root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer") ?: return emptyList()
        return sec.arr("contents").orEmpty().mapNotNull { s ->
            val g = s.asObj()?.obj("gridRenderer") ?: return@mapNotNull null
            val title = runsText(g.obj("header")?.obj("gridHeaderRenderer")?.get("title")) ?: return@mapNotNull null
            val moods = g.arr("items").orEmpty().mapNotNull { item ->
                val b = item.asObj()?.obj("musicNavigationButtonRenderer") ?: return@mapNotNull null
                val params = b.obj("clickCommand")?.obj("browseEndpoint")?.str("params") ?: return@mapNotNull null
                val label = runsText(b["buttonText"]) ?: return@mapNotNull null
                val color = b.obj("solid")?.get("leftStripeColor")?.asPrim()?.longOrNull ?: 0L
                Mood(title = label, params = params, colorArgb = color)
            }
            if (moods.isEmpty()) null else MoodGroup(title, moods)
        }
    }

    fun parseCharts(root: JsonObject): Charts {
        val sections = root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.arr("contents").orEmpty()
        val top = mutableListOf<Track>()
        val playlists = mutableListOf<Card>()
        val artists = mutableListOf<String>()
        for (s in sections) {
            val items = s.asObj()?.obj("musicCarouselShelfRenderer")?.arr("contents").orEmpty()
            for (item in items) {
                val obj = item.asObj() ?: continue
                if (isVideoItem(obj)) continue
                obj.obj("musicTwoRowItemRenderer")?.let { two ->
                    parseTwoRow(two)?.takeIf { it.target is Target.Playlist }?.let(playlists::add)
                    continue
                }
                obj.obj("musicResponsiveListItemRenderer")?.let { row ->
                    val card = parseListCard(row)
                    if (card?.target is Target.Artist) {
                        artists.add(card.target.id)
                    } else if (top.size < 100) {
                        parseListItem(row)?.let(top::add)
                    }
                }
            }
        }
        return Charts(topSongs = top, playlists = playlists, artistIds = artists)
    }

    fun parseGridCards(root: JsonObject): List<Card> {
        val sections = root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.arr("contents")
            ?: root.obj("continuationContents")?.obj("sectionListContinuation")?.arr("contents")
            ?: return emptyList()
        return sections.flatMap { s ->
            s.asObj()?.obj("gridRenderer")?.arr("items").orEmpty()
                .mapNotNull { it.asObj()?.obj("musicTwoRowItemRenderer")?.let(::parseTwoRow) }
        }
    }

    fun parseSearchLead(root: JsonObject): SearchLead {
        val tabs = root.obj("contents")?.obj("tabbedSearchResultsRenderer")?.arr("tabs").orEmpty()
            .mapNotNull { it.asObj()?.obj("tabRenderer") }
        val tab = tabs.firstOrNull { it.bool("selected") == true } ?: tabs.firstOrNull() ?: return SearchLead()
        var top: Card? = null
        var spelling: SpellingCorrection? = null
        val leadSongs = mutableListOf<Track>()
        val artists = mutableListOf<Card>()
        val albums = mutableListOf<Card>()
        val playlists = mutableListOf<Card>()
        for (sec in tab.obj("content")?.obj("sectionListRenderer")?.arr("contents").orEmpty()) {
            val sObj = sec.asObj() ?: continue
            sObj.obj("musicCardShelfRenderer")?.let { cardShelf ->
                if (top == null) {
                    top = parseTopCard(cardShelf)
                }
                for (sub in cardShelf.arr("contents").orEmpty()) {
                    val row = sub.asObj()?.obj("musicResponsiveListItemRenderer") ?: continue
                    parseListItem(row)?.let(leadSongs::add)
                }
            }
            for (item in sObj.obj("itemSectionRenderer")?.arr("contents").orEmpty()) {
                val iObj = item.asObj() ?: continue
                runsText(iObj.obj("showingResultsForRenderer")?.get("correctedQuery"))?.let {
                    spelling = SpellingCorrection.ShowingFor(it)
                }
                runsText(iObj.obj("didYouMeanRenderer")?.get("correctedQuery"))?.let {
                    if (spelling == null) spelling = SpellingCorrection.DidYouMean(it)
                }
                val row = iObj.obj("musicResponsiveListItemRenderer") ?: continue
                val card = parseListCard(row)
                if (card != null) {
                    when (card.target) {
                        is Target.Artist -> artists.add(card)
                        is Target.Album -> albums.add(card)
                        is Target.Playlist -> playlists.add(card)
                        else -> {}
                    }
                } else {
                    parseListItem(row)?.let(leadSongs::add)
                }
            }
            sObj.obj("musicShelfRenderer")?.let { shelf ->
                for (item in shelf.arr("contents").orEmpty()) {
                    val row = item.asObj()?.obj("musicResponsiveListItemRenderer") ?: continue
                    val card = parseListCard(row)
                    if (card != null) {
                        when (card.target) {
                            is Target.Artist -> artists.add(card)
                            is Target.Album -> albums.add(card)
                            is Target.Playlist -> playlists.add(card)
                            else -> {}
                        }
                    } else {
                        parseListItem(row)?.let(leadSongs::add)
                    }
                }
            }
        }
        return SearchLead(
            top = top,
            spelling = spelling,
            leadSongs = leadSongs.distinctBy { it.id },
            artists = artists.distinctBy { (it.target as? Target.Artist)?.id ?: it.title },
            albums = albums.distinctBy { (it.target as? Target.Album)?.id ?: it.title },
            playlists = playlists.distinctBy { (it.target as? Target.Playlist)?.id ?: it.title },
        )
    }

    fun parseSearchTrackPage(root: JsonObject): SearchPage {
        val (rows, token) = extractSearchRows(root)
        val tracks = rows.mapNotNull { it.obj("musicResponsiveListItemRenderer")?.let(::parseListItem) }
            .distinctBy { it.id }
        return SearchPage(tracks = tracks, continuation = token)
    }

    fun parseSearchCards(root: JsonObject): List<Card> =
        extractSearchRows(root).first.mapNotNull { it.obj("musicResponsiveListItemRenderer")?.let(::parseListCard) }

    fun parseSuggestions(root: JsonObject): Pair<List<Suggestion>, List<Card>> {
        val items = mutableListOf<JsonObject>()
        for (section in root.arr("contents").orEmpty()) {
            val sObj = section.asObj() ?: continue
            sObj.obj("searchSuggestionsSectionRenderer")?.arr("contents").orEmpty()
                .mapNotNullTo(items) { it.asObj() }
            sObj.obj("sectionListRenderer")?.arr("contents").orEmpty()
                .flatMap { it.asObj()?.obj("musicShelfRenderer")?.arr("contents").orEmpty() }
                .mapNotNullTo(items) { it.asObj() }
        }
        val suggestions = items.mapNotNull { item ->
            val past = item.obj("historySuggestionRenderer")
            val r = past ?: item.obj("searchSuggestionRenderer") ?: return@mapNotNull null
            val text = runsText(r["suggestion"]) ?: return@mapNotNull null
            val forget = past?.obj("serviceEndpoint")?.obj("feedbackEndpoint")?.str("feedbackToken")
            Suggestion(text = text, forgetToken = forget)
        }.distinctBy { it.text.lowercase() }
        val cards = items.mapNotNull { item ->
            val row = item.obj("musicResponsiveListItemRenderer") ?: return@mapNotNull null
            parseListCard(row) ?: parseListItem(row)?.let { t ->
                Card(
                    title = t.title,
                    subtitle = listOfNotNull(
                        t.artistLine.takeIf { it.isNotBlank() && it != "Unknown Artist" },
                        t.durationLabel.takeIf { it.isNotBlank() },
                    ).joinToString(" • "),
                    thumbs = t.thumbs,
                    target = Target.Song(t),
                    links = t.artists,
                )
            }
        }
        return suggestions to cards
    }

    fun parseCollection(root: JsonObject, id: String, isAlbum: Boolean): CollectionDetail {
        val twoCol = root.obj("contents")?.obj("twoColumnBrowseResultsRenderer")
        val headerObj = twoCol?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")
            ?.obj("content")?.obj("sectionListRenderer")?.arr("contents")?.firstOrNull()?.asObj()
            ?.let { it.obj("musicResponsiveHeaderRenderer") ?: it.obj("musicEditablePlaylistDetailHeaderRenderer")?.obj("header")?.obj("musicResponsiveHeaderRenderer") }
            ?: root.obj("header")?.obj("musicDetailHeaderRenderer")

        val title = runsText(headerObj?.get("title")) ?: if (isAlbum) "Album" else "Playlist"
        val subtitle = listOfNotNull(
            runsText(headerObj?.get("straplineTextOne")),
            runsText(headerObj?.get("subtitle")),
            runsText(headerObj?.get("secondSubtitle")),
        ).joinToString(" • ")
        val description = runsText(headerObj?.obj("description")?.obj("musicDescriptionShelfRenderer")?.get("description"))
            ?: runsText(headerObj?.get("description"))
        val headerThumbs = parseThumbs(
            headerObj?.obj("thumbnail")?.obj("musicThumbnailRenderer")
                ?: headerObj?.obj("thumbnail")?.obj("croppedSquareThumbnailRenderer")
        )

        val isEditable = twoCol?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")
            ?.obj("content")?.obj("sectionListRenderer")?.arr("contents")?.firstOrNull()?.asObj()
            ?.obj("musicEditablePlaylistDetailHeaderRenderer") != null

        val secondarySections = twoCol?.obj("secondaryContents")?.obj("sectionListRenderer")?.arr("contents")
            ?: root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")?.arr("tabs")?.firstOrNull()?.asObj()
                ?.obj("tabRenderer")?.obj("content")?.obj("sectionListRenderer")?.arr("contents")
            ?: emptyList()

        val tracks = mutableListOf<Track>()
        var continuation: String? = null
        for (sec in secondarySections) {
            val sObj = sec.asObj() ?: continue
            val shelf = sObj.obj("musicPlaylistShelfRenderer") ?: sObj.obj("musicShelfRenderer") ?: continue
            val items = shelf.arr("contents").orEmpty()
            items.forEachIndexed { idx, elem ->
                val elemObj = elem.asObj() ?: return@forEachIndexed
                val row = elemObj.obj("musicResponsiveListItemRenderer")
                val parsed = row?.let(::parseListItem)
                    ?: elemObj.obj("musicMultiRowListItemRenderer")?.let(::parseMultiRowItem)
                    ?: return@forEachIndexed
                val setVideoId = row?.obj("playlistItemData")?.str("playlistSetVideoId")
                val merged = parsed.copy(
                    thumbs = parsed.thumbs.ifEmpty { headerThumbs },
                    trackNr = parsed.trackNr ?: if (isAlbum) idx + 1 else null,
                    album = parsed.album ?: if (isAlbum) Link(title, id) else null,
                    setVideoId = setVideoId ?: parsed.setVideoId,
                )
                tracks.add(merged)
            }
            if (continuation == null) {
                continuation = extractContinuation(shelf) ?: extractItemContinuation(items)
            }
        }
        return CollectionDetail(
            id = id,
            title = title,
            subtitle = subtitle,
            description = description,
            thumbs = headerThumbs,
            tracks = tracks,
            isAlbum = isAlbum,
            isEditable = isEditable,
            continuation = continuation,
        )
    }

    fun parseArtist(root: JsonObject, id: String): ArtistDetail {
        val header = root.obj("header")?.obj("musicImmersiveHeaderRenderer")
            ?: root.obj("header")?.obj("musicVisualHeaderRenderer")
            ?: root.obj("header")?.obj("musicHeaderRenderer")
        val name = runsText(header?.get("title")) ?: "Artist"
        val desc = runsText(header?.get("description"))
        val subs = runsText(header?.obj("subscriptionButton")?.obj("subscribeButtonRenderer")?.get("subscriberCountText"))
            ?: runsText(header?.obj("subscriptionButton")?.obj("subscribeButtonRenderer")?.get("shortSubscriberCountText"))
        val thumbs = parseThumbs(header?.obj("thumbnail")?.obj("musicThumbnailRenderer"))

        val sections = root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.arr("contents").orEmpty()

        val topSongs = mutableListOf<Track>()
        val shelves = mutableListOf<Shelf>()
        for (sec in sections) {
            val sObj = sec.asObj() ?: continue
            sObj.obj("musicShelfRenderer")?.let { shelf ->
                shelf.arr("contents").orEmpty()
                    .mapNotNull { it.asObj()?.obj("musicResponsiveListItemRenderer")?.let(::parseListItem) }
                    .let(topSongs::addAll)
            }
            parseShelf(sObj, includeVideos = false)?.let(shelves::add)
        }
        return ArtistDetail(
            id = id,
            name = name,
            description = desc,
            subscribers = subs,
            thumbs = thumbs,
            topSongs = topSongs,
            shelves = shelves,
        )
    }

    fun parseRadioPanel(root: JsonObject): Pair<List<Track>, String?> {
        val panel = root.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
            ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("musicQueueRenderer")?.obj("content")?.obj("playlistPanelRenderer")
            ?: root.obj("continuationContents")?.obj("playlistPanelContinuation")
            ?: return emptyList<Track>() to null

        val items = panel.arr("contents").orEmpty().mapNotNull { elem ->
            val obj = elem.asObj() ?: return@mapNotNull null
            val r = obj.obj("playlistPanelVideoWrapperRenderer")?.obj("primaryRenderer")?.obj("playlistPanelVideoRenderer")
                ?: obj.obj("playlistPanelVideoRenderer")
                ?: return@mapNotNull null
            parsePanelItem(r)
        }
        val token = panel.arr("continuations")?.firstOrNull()?.asObj()
            ?.obj("nextRadioContinuationData")?.str("continuation")
        return items to token
    }

    fun extractRelatedBrowseId(nextResp: JsonObject): String? {
        val tabs = nextResp.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
            ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs").orEmpty()
        return tabs.firstNotNullOfOrNull { t ->
            t.asObj()?.obj("tabRenderer")?.obj("endpoint")?.obj("browseEndpoint")?.str("browseId")
                ?.takeIf { it.startsWith("MPTR") }
        }
    }

    fun parseRelatedShelves(browseResp: JsonObject): List<Shelf> {
        val sec = browseResp.obj("contents")?.obj("sectionListRenderer") ?: return emptyList()
        return parseShelves(sec["contents"], includeVideos = false)
    }

    fun extractLyricsBrowseId(nextResp: JsonObject): String? {
        val tabs = nextResp.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
            ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs").orEmpty()
        return tabs.firstNotNullOfOrNull { t ->
            t.asObj()?.obj("tabRenderer")?.obj("endpoint")?.obj("browseEndpoint")?.str("browseId")
                ?.takeIf { it.startsWith("MPLY") }
        }
    }

    fun parseYoutubePlainLyrics(browseResp: JsonObject): String? {
        val sections = browseResp.obj("contents")?.obj("sectionListRenderer")?.arr("contents").orEmpty()
        val text = sections.mapNotNull { sec ->
            runsText(sec.asObj()?.obj("musicDescriptionShelfRenderer")?.get("description"))
        }.joinToString("\n")
        return text.trim().takeIf { it.isNotEmpty() }
    }

    fun parseAccountInfo(menuResp: JsonObject): Triple<String?, String?, String?> {
        val header = menuResp.arr("actions")
            ?.firstNotNullOfOrNull { el ->
                el.asObj()?.obj("openPopupAction")?.obj("popup")?.obj("multiPageMenuRenderer")
                    ?.obj("header")?.obj("activeAccountHeaderRenderer")
            }
            ?: findObjectByKey(menuResp, "activeAccountHeaderRenderer")
            ?: return Triple(null, null, null)
        val name = runsText(header["accountName"])
        val handle = runsText(header["channelHandle"]) ?: runsText(header["email"])
        val rawAvatar = header.obj("accountPhoto")?.arr("thumbnails")?.lastOrNull()?.asObj()?.str("url")
            ?: header.obj("accountPhoto")?.arr("thumbnails")?.firstOrNull()?.asObj()?.str("url")
        val normalizedAvatar = normalizeAvatarUrl(rawAvatar)
        return Triple(name, handle, normalizedAvatar)
    }

    private fun normalizeAvatarUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val withHttps = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
            else -> trimmed
        }
        return if (withHttps.contains("googleusercontent.com") || withHttps.contains("ggpht.com")) {
            val eqIdx = withHttps.lastIndexOf('=')
            if (eqIdx > 0) "${withHttps.substring(0, eqIdx)}=s256-c-k-c0x00ffffff-no-rj" else withHttps
        } else withHttps
    }

    private fun findObjectByKey(elem: JsonElement?, targetKey: String): JsonObject? {
        when (elem) {
            is JsonObject -> {
                elem[targetKey]?.asObj()?.let { return it }
                for (v in elem.values) {
                    findObjectByKey(v, targetKey)?.let { return it }
                }
            }
            is JsonArray -> {
                for (item in elem) {
                    findObjectByKey(item, targetKey)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    // ------------------------------------------------------------------ Comments, Channels & Uploads Parsers

    fun extractCommentsToken(watchResp: JsonObject): String? {
        val tabs = watchResp.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
            ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs").orEmpty().mapNotNull { it.asObj()?.obj("tabRenderer") }
        val tab = tabs.firstOrNull { it.str("title").equals("Comments", ignoreCase = true) }
            ?: tabs.firstOrNull { it.obj("content")?.obj("sectionListRenderer") != null }
            ?: return null
        return findFirstStringByKey(tab["content"], "continuation")
    }

    fun parseCommentsPage(root: JsonObject, depth: Int = 0): CommentsPage {
        val items = mutableListOf<JsonObject>()
        for (ep in root.arr("onResponseReceivedEndpoints").orEmpty()) {
            val eObj = ep.asObj() ?: continue
            for (k in listOf("reloadContinuationItemsCommand", "appendContinuationItemsAction")) {
                eObj.obj(k)?.arr("continuationItems").orEmpty().mapNotNullTo(items) { it.asObj() }
            }
        }
        val mutations = root.obj("frameworkUpdates")?.obj("entityBatchUpdate")?.arr("mutations").orEmpty()
            .mapNotNull { it.asObj() }
        val payloadByKey = HashMap<String, JsonObject>(mutations.size)
        for (m in mutations) {
            val key = m.str("entityKey") ?: continue
            m.obj("payload")?.let { payloadByKey[key] = it }
        }

        var countText = ""
        var createParams: String? = null
        var sortTopToken: String? = null
        var sortNewestToken: String? = null
        var nextToken: String? = null
        val comments = mutableListOf<TrackComment>()

        fun parseCommentVm(vmRaw: JsonObject?, repliesToken: String?, d: Int): TrackComment? {
            if (vmRaw == null) return null
            val vm = if (vmRaw["commentKey"] == null && vmRaw.obj("commentViewModel") != null) {
                vmRaw.obj("commentViewModel")!!
            } else vmRaw
            val cKey = vm.str("commentKey") ?: return null
            val e = payloadByKey[cKey]?.obj("commentEntityPayload") ?: return null
            val state = vm.str("toolbarStateKey")?.let { payloadByKey[it]?.obj("engagementToolbarStateEntityPayload") }
            val surface = vm.str("toolbarSurfaceKey")?.let { payloadByKey[it]?.obj("engagementToolbarSurfaceEntityPayload") }
            val authorObj = e.obj("author")
            val propsObj = e.obj("properties")
            val toolbarObj = e.obj("toolbar")
            val text = propsObj?.obj("content")?.str("content").orEmpty()
            if (text.isBlank()) return null

            fun surfaceAction(key: String): String? =
                surface?.obj(key)?.obj("innertubeCommand")?.obj("performCommentActionEndpoint")?.str("action")

            return TrackComment(
                id = vm.str("commentId") ?: cKey,
                author = authorObj?.str("displayName").orEmpty().ifBlank { "Anonim" },
                avatarUrl = authorObj?.str("avatarThumbnailUrl").orEmpty(),
                publishedTime = propsObj?.str("publishedTime").orEmpty(),
                text = text,
                likesText = toolbarObj?.str("likeCountNotliked").orEmpty(),
                likesLikedText = toolbarObj?.str("likeCountLiked").orEmpty(),
                repliesCountText = toolbarObj?.str("replyCount").orEmpty(),
                isCreator = authorObj?.bool("isCreator") == true,
                isHearted = state?.str("heartState") == "TOOLBAR_HEART_STATE_HEARTED",
                isLiked = state?.str("likeState") == "TOOLBAR_LIKE_STATE_LIKED",
                repliesToken = repliesToken,
                replyParams = findFirstStringByKey(surface?.get("replyCommand"), "createReplyParams"),
                likeAction = surfaceAction("likeCommand"),
                unlikeAction = surfaceAction("unlikeCommand"),
                depth = d,
            )
        }

        fun extractTokenFromCir(cir: JsonObject?): String? =
            cir?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")
                ?: cir?.obj("button")?.obj("buttonRenderer")?.obj("command")?.obj("continuationCommand")?.str("token")

        for (item in items) {
            item.obj("commentsHeaderRenderer")?.let { h ->
                countText = runsText(h["countText"]).orEmpty()
                createParams = findFirstStringByKey(h["createRenderer"], "createCommentParams")
                val subs = h.obj("sortMenu")?.obj("sortFilterSubMenuRenderer")?.arr("subMenuItems").orEmpty()
                sortTopToken = subs.getOrNull(0)?.asObj()?.let {
                    findFirstStringByKey(it["continuation"], "continuation") ?: findFirstStringByKey(it["serviceEndpoint"], "token")
                }
                sortNewestToken = subs.getOrNull(1)?.asObj()?.let {
                    findFirstStringByKey(it["continuation"], "continuation") ?: findFirstStringByKey(it["serviceEndpoint"], "token")
                }
            }
            val thread = item.obj("commentThreadRenderer")
            if (thread != null) {
                val subs = thread.obj("replies")?.obj("commentRepliesRenderer")?.arr("subThreads").orEmpty()
                val repToken = if (depth == 0) {
                    subs.firstNotNullOfOrNull { extractTokenFromCir(it.asObj()?.obj("continuationItemRenderer")) }
                } else null
                val vm = thread.obj("commentViewModel")?.obj("commentViewModel") ?: thread.obj("commentViewModel")
                parseCommentVm(vm, repToken, depth)?.let(comments::add)
                if (depth > 0) {
                    subs.forEach { s ->
                        val sVm = s.asObj()?.obj("commentViewModel")
                        parseCommentVm(sVm, null, depth + 1)?.let(comments::add)
                    }
                }
            } else if (item.obj("commentViewModel") != null) {
                parseCommentVm(item.obj("commentViewModel"), null, depth)?.let(comments::add)
            } else if (item.obj("continuationItemRenderer") != null && nextToken == null) {
                nextToken = extractTokenFromCir(item.obj("continuationItemRenderer"))
            }
        }

        return CommentsPage(
            comments = comments,
            countText = countText,
            createParams = createParams,
            nextToken = nextToken,
            sortTopToken = sortTopToken,
            sortNewestToken = sortNewestToken,
            commentsDisabled = comments.isEmpty() && countText.isEmpty() && nextToken == null && items.isEmpty(),
        )
    }

    fun parseChannels(root: JsonObject): List<AccountChannel> {
        val found = mutableListOf<JsonObject>()
        fun walk(e: JsonElement?) {
            when (e) {
                is JsonObject -> {
                    e.obj("accountItem")?.let(found::add)
                    e.values.forEach(::walk)
                }
                is JsonArray -> e.forEach(::walk)
                else -> {}
            }
        }
        walk(root)
        val out = mutableListOf<AccountChannel>()
        val seenPageIds = HashSet<String>()
        for (item in found) {
            val name = runsText(item["accountName"])?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val tokens = item.obj("serviceEndpoint")?.obj("selectActiveIdentityEndpoint")?.arr("supportedTokens").orEmpty()
            val pageId = tokens.firstNotNullOfOrNull { it.asObj()?.obj("pageIdToken")?.str("pageId") }
            val handle = runsText(item["channelHandle"])?.trim()
                ?: runsText(item["accountByline"])?.trim()?.takeIf { it.startsWith("@") }
            val key = pageId ?: "own:$name"
            if (seenPageIds.add(key)) {
                out.add(
                    AccountChannel(
                        name = name,
                        handle = handle,
                        pageId = pageId,
                        isSelected = item.bool("isSelected") == true,
                    )
                )
            }
        }
        return out
    }

    fun parseUploads(root: JsonObject): Pair<List<Track>, String?> {
        val tabs = root.obj("contents")?.obj("singleColumnBrowseResultsRenderer")?.arr("tabs").orEmpty()
            .mapNotNull { it.asObj()?.obj("tabRenderer") }
        val activeTab = tabs.firstOrNull { it.bool("selected") == true } ?: tabs.firstOrNull()
        val sections = activeTab?.obj("content")?.obj("sectionListRenderer")?.arr("contents").orEmpty()
        val tracks = mutableListOf<Track>()
        var continuation: String? = null
        for (s in sections) {
            val shelf = s.asObj()?.obj("musicShelfRenderer") ?: continue
            val items = shelf.arr("contents").orEmpty()
            items.mapNotNullTo(tracks) { it.asObj()?.obj("musicResponsiveListItemRenderer")?.let(::parseListItem) }
            if (continuation == null) continuation = extractContinuation(shelf) ?: extractItemContinuation(items)
        }
        val contShelf = root.obj("continuationContents")?.obj("musicShelfContinuation")
        if (contShelf != null) {
            val items = contShelf.arr("contents").orEmpty()
            items.mapNotNullTo(tracks) { it.asObj()?.obj("musicResponsiveListItemRenderer")?.let(::parseListItem) }
            continuation = extractContinuation(contShelf) ?: extractItemContinuation(items)
        }
        return tracks.distinctBy { it.id } to continuation
    }

    private fun findFirstStringByKey(elem: JsonElement?, key: String): String? = when (elem) {
        is JsonObject -> elem.str(key) ?: elem.values.firstNotNullOfOrNull { findFirstStringByKey(it, key) }
        is JsonArray -> elem.firstNotNullOfOrNull { findFirstStringByKey(it, key) }
        else -> null
    }

    // ------------------------------------------------------------------ Shelf & Item Parsers

    private fun parseShelves(contentsElem: JsonElement?, includeVideos: Boolean): List<Shelf> {
        val list = contentsElem as? JsonArray ?: return emptyList()
        val parsed = list.mapNotNull { elem ->
            val obj = elem.asObj() ?: return@mapNotNull null
            val grid = obj.obj("musicGridCarouselShelfViewModel")
            if (grid != null) {
                parseGridShelf(grid, includeVideos)?.let { true to it }
            } else {
                parseShelf(obj, includeVideos)?.let { false to it }
            }
        }
        val hasGridSpeedDial = parsed.any { it.first && it.second.speedDial }
        return parsed.filter { (isGrid, shelf) -> isGrid || !(hasGridSpeedDial && shelf.speedDial) }
            .map { it.second }
    }

    private fun parseGridShelf(g: JsonObject, includeVideos: Boolean): Shelf? {
        val headline = g.obj("header")?.obj("sectionHeaderViewModel")?.obj("headline")?.str("content")
        val speedDial = headline.equals("speed dial", ignoreCase = true) ||
            g.arr("contents").orEmpty().any {
                it.asObj()?.obj("lockupViewModel")?.str("contentType") == "LOCKUP_CONTENT_TYPE_SPEED_DIAL"
            }
        val title = headline?.takeIf { it.isNotBlank() } ?: if (speedDial) "Speed dial" else return null
        val allCards = g.arr("contents").orEmpty().mapNotNull { it.asObj()?.obj("lockupViewModel")?.let(::parseLockupCard) }
        val cards = if (includeVideos) allCards else {
            val kept = allCards.filterNot { it.target is Target.Song && it.target.track.hasVideo }
            if (kept.isNotEmpty() || !speedDial) kept else allCards
        }
        if (cards.isEmpty()) return null
        return Shelf(title = title, speedDial = speedDial, kind = ShelfKind.Cards(cards))
    }

    private fun parseLockupCard(r: JsonObject): Card? {
        val meta = r.obj("metadata")?.obj("lockupMetadataViewModel") ?: return null
        val title = meta.obj("title")?.str("content")?.takeIf { it.isNotBlank() } ?: return null
        val tap = r.obj("rendererContext")?.obj("commandContext")?.obj("onTap")?.obj("innertubeCommand") ?: return null
        val parts = meta.obj("metadata")?.obj("contentMetadataViewModel")?.arr("metadataRows").orEmpty()
            .flatMap { it.asObj()?.arr("metadataParts").orEmpty() }
            .mapNotNull { it.asObj() }
        val subtitle = parts.mapNotNull { it.obj("text")?.str("content")?.takeIf(String::isNotBlank) }.joinToString(" • ")
        val links = parts.flatMap { parseLockupLinks(it.obj("text")) }
        val thumbs = parseLockupThumbs(r)
        val videoId = tap.obj("watchEndpoint")?.str("videoId")?.takeIf { it.isNotBlank() }
        val target = when {
            videoId != null -> Target.Song(
                Track(
                    id = videoId,
                    title = title,
                    artists = links,
                    thumbs = thumbs,
                    musicVideo = isMusicVideo(listOf(tap)),
                    video = hasVideoType(listOf(tap)),
                    explicit = containsString(r["metadata"], "MUSIC_EXPLICIT_BADGE"),
                )
            )
            else -> tap.obj("watchPlaylistEndpoint")?.str("playlistId")?.takeIf { it.isNotBlank() }?.let(Target::Playlist)
                ?: parseBrowseTarget(tap)
                ?: return null
        }
        return Card(
            title = title,
            subtitle = subtitle,
            thumbs = thumbs,
            target = target,
            round = target is Target.Artist,
            links = links,
        )
    }

    private fun parseLockupLinks(textObj: JsonObject?): List<Link> {
        val content = textObj?.str("content") ?: return emptyList()
        val runs = textObj.arr("commandRuns").orEmpty()
        return runs.mapNotNull { runElem ->
            val run = runElem.asObj() ?: return@mapNotNull null
            val be = run.obj("onTap")?.obj("innertubeCommand")?.obj("browseEndpoint") ?: return@mapNotNull null
            val pt = be.obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")?.str("pageType")
            if (pt != "MUSIC_PAGE_TYPE_ARTIST" && pt != "MUSIC_PAGE_TYPE_USER_CHANNEL") return@mapNotNull null
            val start = run["startIndex"]?.asPrim()?.intOrNull
            val len = run["length"]?.asPrim()?.intOrNull
            val name = if (start != null && len != null && start >= 0 && start + len <= content.length) {
                content.substring(start, start + len)
            } else if (runs.size == 1) content else return@mapNotNull null
            Link(name = name, id = be.str("browseId"))
        }
    }

    private fun parseLockupThumbs(r: JsonObject): List<Thumb> {
        val img = r.obj("contentImage") ?: return emptyList()
        val sources = img.obj("thumbnailViewModel")?.obj("image")?.arr("sources")
            ?: img.obj("collectionThumbnailViewModel")?.obj("primaryThumbnail")?.obj("thumbnailViewModel")?.obj("image")?.arr("sources")
            ?: return emptyList()
        return sources.mapNotNull { s ->
            val o = s.asObj() ?: return@mapNotNull null
            val url = o.str("url") ?: return@mapNotNull null
            Thumb(url, o["width"]?.asPrim()?.intOrNull ?: 0, o["height"]?.asPrim()?.intOrNull ?: 0)
        }
    }

    private fun parseShelf(s: JsonObject, includeVideos: Boolean): Shelf? {
        // Also support vertical musicShelfRenderer (used by Podcast & Mood pages!)
        s.obj("musicShelfRenderer")?.let { shelf ->
            val title = runsText(shelf["title"]) ?: return null
            val rawItems = shelf.arr("contents").orEmpty().mapNotNull { it.asObj() }
            val tracks = rawItems.mapNotNull { obj ->
                obj.obj("musicResponsiveListItemRenderer")?.let(::parseListItem)
                    ?: obj.obj("musicMultiRowListItemRenderer")?.let(::parseMultiRowItem)
            }
            if (tracks.isEmpty()) return null
            return Shelf(title = title, kind = ShelfKind.Songs(tracks = tracks, rows = tracks.size.coerceIn(1, 5)))
        }

        val r = s.obj("musicCarouselShelfRenderer") ?: return null
        val h = r.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")
        val title = runsText(h?.get("title")) ?: return null
        val strapline = runsText(h?.get("strapline"))
        val strapThumb = parseThumbs(h?.obj("thumbnail")?.obj("musicThumbnailRenderer")).firstOrNull()?.url
        val own = extractPageType(h?.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("onTap")) == "MUSIC_PAGE_TYPE_USER_CHANNEL"
        fun isListenAgain(ep: JsonObject?) = ep?.obj("browseEndpoint")?.str("browseId") == "FEmusic_listen_again"
        val speedDial = own ||
            isListenAgain(h?.obj("moreContentButton")?.obj("buttonRenderer")?.obj("navigationEndpoint")) ||
            isListenAgain(h?.obj("title")?.arr("runs")?.firstOrNull()?.asObj()?.obj("navigationEndpoint"))

        val raw = r.arr("contents").orEmpty().mapNotNull { it.asObj() }
        var items = raw.filter {
            includeVideos ||
                !isVideoItem(it) ||
                it.obj("musicResponsiveListItemRenderer") != null ||
                it.obj("musicMultiRowListItemRenderer") != null
        }
        if (items.isEmpty() && speedDial) items = raw

        val kind = if (items.any { it.obj("musicResponsiveListItemRenderer") != null || it.obj("musicMultiRowListItemRenderer") != null }) {
            val tracks = items.mapNotNull { obj ->
                obj.obj("musicResponsiveListItemRenderer")?.let(::parseListItem)
                    ?: obj.obj("musicMultiRowListItemRenderer")?.let(::parseMultiRowItem)
            }
            val rows = r.str("numItemsPerColumn")?.toIntOrNull() ?: 4
            if (tracks.isEmpty()) return null
            ShelfKind.Songs(tracks = tracks, rows = rows)
        } else {
            val cards = items.mapNotNull { it.obj("musicTwoRowItemRenderer")?.let(::parseTwoRow) }
            if (cards.isEmpty()) return null
            ShelfKind.Cards(cards)
        }
        return Shelf(
            title = title,
            strapline = strapline,
            strapThumb = strapThumb,
            own = own,
            speedDial = speedDial && kind is ShelfKind.Cards,
            kind = kind,
        )
    }

    /**
     * Parses YouTube Music Podcast episode rows (`musicMultiRowListItemRenderer`) used on the Podcast
     * Home feed and inside Podcast Show detail pages (`MPSP...`).
     */
    fun parseMultiRowItem(r: JsonObject): Track? {
        val title = runsText(r["title"]) ?: return null
        val vid = r.obj("onTap")?.obj("watchEndpoint")?.str("videoId")
            ?: r.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
                ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: r.obj("thumbnail")?.obj("musicThumbnailRenderer")?.obj("onTap")?.obj("watchEndpoint")?.str("videoId")
            ?: r.obj("menu")?.obj("menuRenderer")?.arr("items").orEmpty().firstNotNullOfOrNull {
                it.asObj()?.obj("menuNavigationItemRenderer")?.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            }
            ?: return null

        val subtitleText = runsText(r["subtitle"]).orEmpty()
        val secondTitle = runsText(r["secondTitle"]).orEmpty()
        val showLinks = parseArtistLinks(r["secondTitle"]).ifEmpty {
            parseArtistLinks(r["subtitle"])
        }.ifEmpty {
            val fallbackName = secondTitle.ifBlank { subtitleText.substringBefore("•").trim() }.ifBlank { "Podcast" }
            listOf(Link(fallbackName, extractBrowseId(r["secondTitle"]?.asObj())))
        }
        val duration = runsList(r["subtitle"]).firstNotNullOfOrNull { run ->
            val t = run.str("text").orEmpty()
            parseDurationSec(t) ?: parseHumanDurationSec(t)
        } ?: parseHumanDurationSec(subtitleText)

        return Track(
            id = vid,
            title = title,
            artists = showLinks,
            durationSec = duration,
            thumbs = parseThumbs(r.obj("thumbnail")?.obj("musicThumbnailRenderer")),
            explicit = hasExplicitBadge(r["badges"]),
        )
    }

    private fun parseTwoRow(r: JsonObject): Card? {
        val title = runsText(r["title"]) ?: return null
        val subtitle = runsText(r["subtitle"]).orEmpty()
        val thumbs = parseThumbs(r.obj("thumbnailRenderer")?.obj("musicThumbnailRenderer"))
        val nav = r.obj("navigationEndpoint") ?: return null
        val target = when {
            nav.obj("watchEndpoint")?.str("videoId") != null -> {
                val vid = nav.obj("watchEndpoint")!!.str("videoId")!!
                Target.Song(
                    Track(
                        id = vid,
                        title = title,
                        artists = parseArtistLinks(r["subtitle"]),
                        thumbs = thumbs,
                        musicVideo = isMusicVideo(listOf(nav)),
                        video = hasVideoType(listOf(nav)),
                        explicit = hasExplicitBadge(r["subtitleBadges"]),
                    )
                )
            }
            nav.obj("watchPlaylistEndpoint")?.str("playlistId") != null ->
                Target.Playlist(nav.obj("watchPlaylistEndpoint")!!.str("playlistId")!!)
            else -> parseBrowseTarget(nav) ?: return null
        }
        return Card(
            title = title,
            subtitle = subtitle,
            thumbs = thumbs,
            target = target,
            round = target is Target.Artist,
            links = parseArtistLinks(r["subtitle"]),
        )
    }

    private fun parseTopCard(r: JsonObject): Card? {
        val title = runsText(r["title"]) ?: return null
        val nav = r.obj("title")?.arr("runs")?.firstOrNull()?.asObj()?.obj("navigationEndpoint")
            ?: r.obj("onTap")
            ?: return null
        val sub = r["subtitle"]
        val subRuns = runsList(sub)
        val thumbs = parseThumbs(r.obj("thumbnail")?.obj("musicThumbnailRenderer"))
        val vid = nav.obj("watchEndpoint")?.str("videoId")
        val parsedArtists = parseArtistLinks(sub).ifEmpty { extractUnlinkedArtists(subRuns) }
        val target = if (vid != null) {
            Target.Song(
                Track(
                    id = vid,
                    title = title,
                    artists = parsedArtists,
                    durationSec = subRuns.mapNotNull { it.str("text") }.firstNotNullOfOrNull(::parseDurationSec),
                    plays = subRuns.mapNotNull { it.str("text") }.firstNotNullOfOrNull(::parsePlaysCount),
                    thumbs = thumbs,
                    musicVideo = isMusicVideo(listOf(nav)),
                    video = hasVideoType(listOf(nav)),
                    explicit = hasExplicitBadge(r["subtitleBadges"]),
                )
            )
        } else {
            parseBrowseTarget(nav) ?: return null
        }
        return Card(
            title = title,
            subtitle = runsText(sub).orEmpty(),
            thumbs = thumbs,
            target = target,
            round = target is Target.Artist,
            links = parsedArtists,
        )
    }

    private fun extractUnlinkedArtists(runs: List<JsonObject>): List<Link> {
        val out = mutableListOf<Link>()
        var sawArtist = false
        for (run in runs) {
            val trimmed = run.str("text").orEmpty().trim()
            val kind = extractPageType(run)
            val browseId = extractBrowseId(run)
            if (trimmed == "•") {
                if (sawArtist) break else continue
            }
            if (trimmed in IGNORED_TYPE_PREFIXES || trimmed in ARTIST_SEPARATORS) continue
            if (parseDurationSec(trimmed) != null || parsePlaysCount(trimmed) != null) continue
            if (YEAR_REGEX.matches(trimmed)) continue
            if (kind == null || kind == "MUSIC_PAGE_TYPE_ARTIST" || kind == "MUSIC_PAGE_TYPE_USER_CHANNEL") {
                out.add(Link(trimmed, browseId))
                sawArtist = true
            }
        }
        return out
    }

    private fun parseListCard(r: JsonObject): Card? {
        val target = parseBrowseTarget(r.obj("navigationEndpoint")) ?: return null
        val cols = r.arr("flexColumns").orEmpty()
        val title = runsText(cols.getOrNull(0)?.asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text"))
            ?: return null
        val detail = cols.getOrNull(1)?.asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text")
        val subtitle = runsText(detail).orEmpty()
        return Card(
            title = title,
            subtitle = subtitle,
            thumbs = parseThumbs(r.obj("thumbnail")?.obj("musicThumbnailRenderer")),
            target = target,
            round = target is Target.Artist,
            links = parseArtistLinks(detail),
        )
    }

    fun parseListItem(r: JsonObject): Track? {
        val cols = r.arr("flexColumns").orEmpty()
        val col0 = cols.getOrNull(0)?.asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text") ?: return null
        val title = runsText(col0) ?: return null
        val id = r.obj("playlistItemData")?.str("videoId")
            ?: runsList(col0).firstNotNullOfOrNull { it.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId") }
            ?: r.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
                ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.str("videoId")
            ?: return null

        val artists = mutableListOf<Link>()
        var album: Link? = null
        var duration: Int? = null
        var plays: Long? = null
        var inArtists = true
        var sawArtist = false

        for (c in 1 until cols.size) {
            val colText = cols[c].asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text") ?: continue
            val colRuns = runsList(colText)
            colRuns.forEachIndexed { idx, run ->
                val name = run.str("text").orEmpty()
                val trimmed = name.trim()
                val kind = extractPageType(run)
                val browseId = extractBrowseId(run)
                if (plays == null) {
                    parsePlaysCount(name)?.let { plays = it }
                }
                if (duration == null) {
                    parseDurationSec(name)?.let { duration = it }
                }
                if (c == 1 && inArtists) {
                    when {
                        trimmed == "•" -> if (sawArtist) inArtists = false
                        trimmed in ARTIST_SEPARATORS -> {}
                        trimmed in IGNORED_TYPE_PREFIXES && idx == 0 -> {}
                        parseDurationSec(trimmed) != null || parsePlaysCount(trimmed) != null || YEAR_REGEX.matches(trimmed) -> {}
                        kind == "MUSIC_PAGE_TYPE_ALBUM" -> {
                            album = Link(trimmed, browseId)
                            inArtists = false
                        }
                        kind == null || kind == "MUSIC_PAGE_TYPE_ARTIST" || kind == "MUSIC_PAGE_TYPE_USER_CHANNEL" -> {
                            if (artists.none { it.name.equals(trimmed, ignoreCase = true) }) {
                                artists.add(Link(trimmed, browseId))
                            }
                            sawArtist = true
                        }
                    }
                    if (inArtists) return@forEachIndexed
                }
                when (kind) {
                    "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> {
                        if (artists.none { it.name.equals(trimmed, ignoreCase = true) }) {
                            artists.add(Link(trimmed, browseId))
                        }
                    }
                    "MUSIC_PAGE_TYPE_ALBUM" -> album = Link(trimmed, browseId)
                    else -> {
                        if (duration == null) duration = parseDurationSec(name)
                    }
                }
            }
            inArtists = false
        }

        val fixedDur = r.arr("fixedColumns")?.firstOrNull()?.asObj()
            ?.obj("musicResponsiveListItemFixedColumnRenderer")?.get("text")
            ?.let(::runsText)?.let(::parseDurationSec)
        if (fixedDur != null) duration = fixedDur

        val trackNr = runsText(r["index"])?.toIntOrNull()
        val parts = listOfNotNull(r["overlay"], cols.getOrNull(0))
        return Track(
            id = id,
            title = title,
            artists = artists,
            album = album,
            durationSec = duration,
            thumbs = parseThumbs(r.obj("thumbnail")?.obj("musicThumbnailRenderer")),
            trackNr = trackNr,
            plays = plays,
            musicVideo = isMusicVideo(parts),
            video = hasVideoType(parts),
            explicit = hasExplicitBadge(r["badges"]),
        )
    }

    private fun parsePanelItem(r: JsonObject): Track? {
        val id = r.str("videoId") ?: return null
        val title = runsText(r["title"]) ?: return null
        val byline = r["longBylineText"]
        val artists = parseArtistLinks(byline).ifEmpty {
            runsList(byline).firstOrNull()?.str("text")?.let { listOf(Link(it, null)) }.orEmpty()
        }
        val album = runsList(byline).firstOrNull { extractPageType(it) == "MUSIC_PAGE_TYPE_ALBUM" }?.let {
            Link(it.str("text").orEmpty(), extractBrowseId(it))
        }
        return Track(
            id = id,
            title = title,
            artists = artists,
            album = album,
            durationSec = runsText(r["lengthText"])?.let(::parseDurationSec),
            thumbs = parseThumbs(r),
            musicVideo = isMusicVideo(listOfNotNull(r["navigationEndpoint"])),
            video = hasVideoType(listOfNotNull(r["navigationEndpoint"])),
            explicit = hasExplicitBadge(r["badges"]),
        )
    }

    private fun extractSearchRows(root: JsonObject): Pair<List<JsonObject>, String?> {
        val rows = mutableListOf<JsonObject>()
        var token: String? = null
        val tabs = root.obj("contents")?.obj("tabbedSearchResultsRenderer")?.arr("tabs").orEmpty()
            .mapNotNull { it.asObj()?.obj("tabRenderer") }
        val activeTab = tabs.firstOrNull { it.bool("selected") == true } ?: tabs.firstOrNull()
        val sections = activeTab?.obj("content")?.obj("sectionListRenderer")?.arr("contents").orEmpty()
        if (sections.isNotEmpty()) {
            for (s in sections) {
                val shelf = s.asObj()?.obj("musicShelfRenderer") ?: continue
                val items = shelf.arr("contents").orEmpty()
                items.mapNotNullTo(rows) { it.asObj() }
                if (token == null) token = extractContinuation(shelf) ?: extractItemContinuation(items)
            }
            return rows to token
        }
        val appended = root.arr("onResponseReceivedActions")?.firstOrNull()?.asObj()
            ?.obj("appendContinuationItemsAction")?.arr("continuationItems").orEmpty()
        if (appended.isNotEmpty()) {
            appended.mapNotNullTo(rows) { it.asObj() }
            return rows to extractItemContinuation(appended)
        }
        val shelf = root.obj("continuationContents")?.obj("musicShelfContinuation")
        if (shelf != null) {
            val items = shelf.arr("contents").orEmpty()
            items.mapNotNullTo(rows) { it.asObj() }
            return rows to (extractContinuation(shelf) ?: extractItemContinuation(items))
        }
        return rows to null
    }

    // ------------------------------------------------------------------ JSON Helpers

    private fun parseBrowseTarget(nav: JsonObject?): Target? {
        val id = nav?.obj("browseEndpoint")?.str("browseId") ?: return null
        return when (extractPageType(nav)) {
            "MUSIC_PAGE_TYPE_ALBUM", "MUSIC_PAGE_TYPE_AUDIOBOOK" -> Target.Album(id)
            "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> Target.Artist(id)
            "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" -> Target.Artist(id.removePrefix("MPLA"))
            "MUSIC_PAGE_TYPE_PLAYLIST" -> Target.Playlist(id.removePrefix("VL"))
            "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" -> Target.Playlist(id)
            else -> when {
                id.startsWith("MPSP") || id.startsWith("VL") -> Target.Playlist(id)
                id.startsWith("MPRE") -> Target.Album(id)
                else -> null
            }
        }
    }

    private fun parseArtistLinks(elem: JsonElement?): List<Link> =
        runsList(elem)
            .filter {
                val pt = extractPageType(it)
                pt == "MUSIC_PAGE_TYPE_ARTIST" || pt == "MUSIC_PAGE_TYPE_USER_CHANNEL"
            }
            .map { Link(it.str("text").orEmpty(), extractBrowseId(it)) }

    private fun parseThumbs(obj: JsonObject?): List<Thumb> {
        val list = obj?.obj("thumbnail")?.arr("thumbnails") ?: obj?.arr("thumbnails") ?: return emptyList()
        return list.mapNotNull { t ->
            val o = t.asObj() ?: return@mapNotNull null
            val url = o.str("url") ?: return@mapNotNull null
            Thumb(url, o["width"]?.asPrim()?.intOrNull ?: 0, o["height"]?.asPrim()?.intOrNull ?: 0)
        }
    }

    private fun extractContinuation(obj: JsonObject): String? =
        obj.arr("continuations")?.firstOrNull()?.asObj()
            ?.obj("nextContinuationData")?.str("continuation")

    private fun extractItemContinuation(items: List<JsonElement>): String? =
        items.lastOrNull()?.asObj()?.obj("continuationItemRenderer")
            ?.obj("continuationEndpoint")?.obj("continuationCommand")?.str("token")

    private fun extractPageType(obj: JsonObject?): String? {
        val ep = obj?.obj("navigationEndpoint")?.obj("browseEndpoint") ?: obj?.obj("browseEndpoint") ?: return null
        return ep.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")
            ?.str("pageType")
    }

    private fun extractBrowseId(obj: JsonObject?): String? =
        obj?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            ?: obj?.obj("browseEndpoint")?.str("browseId")

    private fun runsList(elem: JsonElement?): List<JsonObject> =
        elem?.asObj()?.arr("runs").orEmpty().mapNotNull { it.asObj() }

    private fun runsText(elem: JsonElement?): String? {
        val obj = elem?.asObj() ?: return null
        obj.str("simpleText")?.let { return it }
        val joined = runsList(obj).mapNotNull { it.str("text") }.joinToString("")
        return joined.takeIf { it.isNotEmpty() }
    }

    private fun isVideoItem(item: JsonObject): Boolean {
        val two = item.obj("musicTwoRowItemRenderer")
        val row = item.obj("musicResponsiveListItemRenderer")
        val parts = listOfNotNull(
            two?.get("navigationEndpoint"),
            row?.get("overlay"),
            row?.arr("flexColumns")?.firstOrNull(),
            item["navigationEndpoint"],
        )
        return hasVideoType(parts)
    }

    private fun hasVideoType(parts: List<JsonElement>): Boolean =
        findVideoType(parts) in setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")

    private fun isMusicVideo(parts: List<JsonElement>): Boolean =
        findVideoType(parts) == "MUSIC_VIDEO_TYPE_OMV"

    private fun findVideoType(parts: List<JsonElement>): String? {
        fun walk(e: JsonElement): String? = when (e) {
            is JsonObject -> e.str("musicVideoType") ?: e.values.firstNotNullOfOrNull(::walk)
            is JsonArray -> e.firstNotNullOfOrNull(::walk)
            else -> null
        }
        return parts.firstNotNullOfOrNull(::walk)
    }

    private fun hasExplicitBadge(elem: JsonElement?): Boolean =
        (elem as? JsonArray)?.any {
            it.asObj()?.obj("musicInlineBadgeRenderer")?.obj("icon")?.str("iconType") == "MUSIC_EXPLICIT_BADGE"
        } == true

    private fun containsString(elem: JsonElement?, target: String): Boolean = when (elem) {
        is JsonPrimitive -> elem.contentOrNull == target
        is JsonObject -> elem.values.any { containsString(it, target) }
        is JsonArray -> elem.any { containsString(it, target) }
        null -> false
    }

    private val IGNORED_TYPE_PREFIXES = setOf(
        "Song", "Video", "Episode", "Lagu", "Podcast", "Single", "Album", "EP",
    )
    private val ARTIST_SEPARATORS = setOf(",", "&", "and", "dan", "feat.", "ft.", "x", "")
    private val YEAR_REGEX = Regex("""^(19|20)\d{2}$""")
    private val UNICODE_WS_REGEX = Regex("[\\s\u00A0\u202F\u2009\u2007]+")

    /**
     * Parses both standard colon durations (`4:03`, `1:02:05`) and Indonesian dot durations (`4.03`, `1.02.05`),
     * strictly validating 2-digit seconds/minutes so plain decimals like `4.5` are never misparsed as durations.
     */
    internal fun parseDurationSec(raw: String): Int? {
        val trimmed = raw.trim()
        val sep = when {
            ':' in trimmed -> ':'
            '.' in trimmed -> '.'
            else -> return null
        }
        val parts = trimmed.split(sep)
        if (parts.size !in 2..3) return null
        if (parts.drop(1).any { it.length != 2 }) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        if (nums.first() < 0 || nums.drop(1).any { it !in 0..59 }) return null
        return if (nums.size == 2) nums[0] * 60 + nums[1] else nums[0] * 3600 + nums[1] * 60 + nums[2]
    }

    internal fun parseHumanDurationSec(raw: String): Int? {
        val s = UNICODE_WS_REGEX.replace(raw.lowercase(), " ")
        var total = 0
        Regex("""(\d+)\s*(?:hr|hrs|hour|hours|jam|j)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 3600 }
        Regex("""(\d+)\s*(?:min|mins|minute|minutes|mnt|menit)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 60 }
        Regex("""(\d+)\s*(?:sec|secs|detik|dtk)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it }
        return total.takeIf { it > 0 }
    }

    /**
     * Parses localized YouTube Music play/view counts including Indonesian non-breaking spaces
     * such as `"335\u00A0jt pemutaran"`, `"1,7\u00A0rb pemutaran"`, `"113\u00A0jt x ditonton"`, `"45M plays"`.
     */
    internal fun parsePlaysCount(raw: String): Long? {
        val s = UNICODE_WS_REGEX.replace(raw.trim().lowercase(), " ")
        if (!s.contains("play") && !s.contains("view") && !s.contains("putar") &&
            !s.contains("mutar") && !s.contains("tonton") && !s.contains("reproduc") && !s.contains("vue")
        ) return null
        val match = Regex("""(\d+(?:[.,]\d+)?)\s*(miliar|juta|ribu|jt|rb|b|m|k)?\b""").find(s) ?: return null
        val num = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val mul = when (match.groupValues[2]) {
            "b", "miliar" -> 1_000_000_000.0
            "m", "jt", "juta" -> 1_000_000.0
            "k", "rb", "ribu" -> 1_000.0
            else -> 1.0
        }
        return (num * mul).toLong().takeIf { it > 0L }
    }

    private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement.asPrim(): JsonPrimitive? = this as? JsonPrimitive
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}

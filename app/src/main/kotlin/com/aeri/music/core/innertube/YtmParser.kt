package com.aeri.music.core.innertube

import com.aeri.music.core.model.ArtistDetail
import com.aeri.music.core.model.Card
import com.aeri.music.core.model.Charts
import com.aeri.music.core.model.Chip
import com.aeri.music.core.model.CollectionDetail
import com.aeri.music.core.model.HomePage
import com.aeri.music.core.model.Link
import com.aeri.music.core.model.Mood
import com.aeri.music.core.model.MoodGroup
import com.aeri.music.core.model.SearchLead
import com.aeri.music.core.model.SearchPage
import com.aeri.music.core.model.Shelf
import com.aeri.music.core.model.ShelfKind
import com.aeri.music.core.model.Suggestion
import com.aeri.music.core.model.Target
import com.aeri.music.core.model.Thumb
import com.aeri.music.core.model.Track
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
object YtmParser {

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
        val artists = mutableListOf<Card>()
        val albums = mutableListOf<Card>()
        val playlists = mutableListOf<Card>()
        for (sec in tab.obj("content")?.obj("sectionListRenderer")?.arr("contents").orEmpty()) {
            val sObj = sec.asObj() ?: continue
            if (top == null) {
                sObj.obj("musicCardShelfRenderer")?.let { top = parseTopCard(it) }
            }
            for (item in sObj.obj("itemSectionRenderer")?.arr("contents").orEmpty()) {
                val row = item.asObj()?.obj("musicResponsiveListItemRenderer") ?: continue
                val card = parseListCard(row) ?: continue
                when (card.target) {
                    is Target.Artist -> artists.add(card)
                    is Target.Album -> albums.add(card)
                    is Target.Playlist -> playlists.add(card)
                    else -> {}
                }
            }
        }
        return SearchLead(top = top, artists = artists, albums = albums, playlists = playlists)
    }

    fun parseSearchTrackPage(root: JsonObject): SearchPage {
        val (rows, token) = extractSearchRows(root)
        val tracks = rows.mapNotNull { it.obj("musicResponsiveListItemRenderer")?.let(::parseListItem) }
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
        }
        val cards = items.mapNotNull { item ->
            val row = item.obj("musicResponsiveListItemRenderer") ?: return@mapNotNull null
            parseListCard(row) ?: parseListItem(row)?.let { t ->
                Card(
                    title = t.title,
                    subtitle = t.artistLine,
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
                val parsed = elemObj.obj("musicResponsiveListItemRenderer")?.let(::parseListItem)
                    ?: elemObj.obj("musicMultiRowListItemRenderer")?.let(::parseMultiRowItem)
                    ?: return@forEachIndexed
                val merged = parsed.copy(
                    thumbs = parsed.thumbs.ifEmpty { headerThumbs },
                    trackNr = parsed.trackNr ?: if (isAlbum) idx + 1 else null,
                    album = parsed.album ?: if (isAlbum) Link(title, id) else null,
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

    fun extractLyricsBrowseId(nextResp: JsonObject): String? {
        val tabs = nextResp.obj("contents")?.obj("singleColumnMusicWatchNextResultsRenderer")
            ?.obj("tabbedRenderer")?.obj("watchNextTabbedResultsRenderer")
            ?.arr("tabs").orEmpty()
        return tabs.firstNotNullOfOrNull { t ->
            t.asObj()?.obj("tabRenderer")?.obj("endpoint")?.obj("browseEndpoint")?.str("browseId")
                ?.takeIf { it.startsWith("MPLY") }
        }
    }

    fun parseYtmPlainLyrics(browseResp: JsonObject): String? {
        val sections = browseResp.obj("contents")?.obj("sectionListRenderer")?.arr("contents").orEmpty()
        val text = sections.mapNotNull { sec ->
            runsText(sec.asObj()?.obj("musicDescriptionShelfRenderer")?.get("description"))
        }.joinToString("\n")
        return text.trim().takeIf { it.isNotEmpty() }
    }

    fun parseAccountInfo(menuResp: JsonObject): Triple<String?, String?, String?> {
        val header = menuResp.arr("actions")?.firstOrNull()?.asObj()
            ?.obj("openPopupAction")?.obj("popup")?.obj("multiPageMenuRenderer")
            ?.obj("header")?.obj("activeAccountHeaderRenderer")
            ?: return Triple(null, null, null)
        val name = runsText(header["accountName"])
        val handle = runsText(header["channelHandle"]) ?: runsText(header["email"])
        val avatar = header.obj("accountPhoto")?.arr("thumbnails")?.lastOrNull()?.asObj()?.str("url")
        return Triple(name, handle, avatar)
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
        val thumbs = parseThumbs(r.obj("thumbnail")?.obj("musicThumbnailRenderer"))
        val vid = nav.obj("watchEndpoint")?.str("videoId")
        val target = if (vid != null) {
            Target.Song(
                Track(
                    id = vid,
                    title = title,
                    artists = parseArtistLinks(sub),
                    durationSec = runsList(sub).mapNotNull { it.str("text") }.firstNotNullOfOrNull(::parseDurationSec),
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
            links = parseArtistLinks(sub),
        )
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

        for (c in 1 until cols.size) {
            val colText = cols[c].asObj()?.obj("musicResponsiveListItemFlexColumnRenderer")?.get("text") ?: continue
            val colRuns = runsList(colText)
            colRuns.forEachIndexed { idx, run ->
                val name = run.str("text").orEmpty()
                val kind = extractPageType(run)
                val browseId = extractBrowseId(run)
                if (plays == null) {
                    parsePlaysCount(name)?.let { plays = it }
                }
                if (c == 1 && inArtists) {
                    when (name.trim()) {
                        "•" -> inArtists = false
                        ",", "&", "and", "feat.", "ft.", "" -> {}
                        "Song", "Video", "Episode", "Lagu", "Podcast" -> if (idx != 0) artists.add(Link(name, browseId))
                        else -> if ((kind == null || kind == "MUSIC_PAGE_TYPE_ARTIST" || kind == "MUSIC_PAGE_TYPE_USER_CHANNEL") &&
                            parseDurationSec(name) == null && parsePlaysCount(name) == null
                        ) {
                            artists.add(Link(name.trim(), browseId))
                        }
                    }
                    if (inArtists) return@forEachIndexed
                }
                when (kind) {
                    "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> {
                        if (artists.none { it.name == name }) artists.add(Link(name.trim(), browseId))
                    }
                    "MUSIC_PAGE_TYPE_ALBUM" -> album = Link(name.trim(), browseId)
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
        val sections = root.obj("contents")?.obj("tabbedSearchResultsRenderer")
            ?.arr("tabs")?.firstOrNull()?.asObj()?.obj("tabRenderer")?.obj("content")
            ?.obj("sectionListRenderer")?.arr("contents").orEmpty()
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

    internal fun parseDurationSec(raw: String): Int? {
        val trimmed = raw.trim()
        val parts = trimmed.split(':')
        if (parts.size !in 2..3) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        return if (nums.size == 2) nums[0] * 60 + nums[1] else nums[0] * 3600 + nums[1] * 60 + nums[2]
    }

    internal fun parseHumanDurationSec(raw: String): Int? {
        val s = raw.lowercase()
        var total = 0
        Regex("""(\d+)\s*(?:hr|hrs|hour|hours|jam|j)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 3600 }
        Regex("""(\d+)\s*(?:min|mins|minute|minutes|mnt|menit)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it * 60 }
        Regex("""(\d+)\s*(?:sec|secs|detik|dtk)""").find(s)?.groupValues?.get(1)?.toIntOrNull()?.let { total += it }
        return total.takeIf { it > 0 }
    }

    internal fun parsePlaysCount(raw: String): Long? {
        val s = raw.trim().lowercase()
        if (!s.contains("play") && !s.contains("view") && !s.contains("putar") && !s.contains("tonton")) return null
        val match = Regex("""(\d+(?:[.,]\d+)?)\s*(b|m|k|jt|juta|rb|ribu|miliar)?""").find(s) ?: return null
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

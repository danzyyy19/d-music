package com.dmusic.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Thumb(
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
)

@Serializable
data class Link(
    val name: String,
    val id: String? = null,
)

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artists: List<Link> = emptyList(),
    val album: Link? = null,
    val durationSec: Int? = null,
    val thumbs: List<Thumb> = emptyList(),
    val trackNr: Int? = null,
    val plays: Long? = null,
    val musicVideo: Boolean = false,
    val video: Boolean = false,
    val explicit: Boolean = false,
    val standsFor: String? = null,
    val setVideoId: String? = null,
    val localUri: String? = null,
) {
    val artistLine: String
        get() = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }

    val hasVideo: Boolean
        get() = video || musicVideo

    val firstArtistId: String?
        get() = artists.firstNotNullOfOrNull { it.id }

    fun bestThumbUrl(minPx: Int = 544): String? {
        val raw = pickThumb(thumbs, minPx)?.url ?: return null
        return sizedImageUrl(raw, minPx)
    }

    val durationLabel: String
        get() {
            val sec = durationSec ?: return ""
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
}

sealed interface Target {
    data class Song(val track: Track) : Target
    data class Album(val id: String) : Target
    data class Playlist(val id: String) : Target
    data class Artist(val id: String) : Target
}

data class Card(
    val title: String,
    val subtitle: String = "",
    val thumbs: List<Thumb> = emptyList(),
    val target: Target,
    val round: Boolean = false,
    val links: List<Link> = emptyList(),
    val album: String? = null,
) {
    fun bestThumbUrl(minPx: Int = 400): String? {
        val raw = pickThumb(thumbs, minPx)?.url ?: return null
        return sizedImageUrl(raw, minPx)
    }
}

sealed interface ShelfKind {
    data class Cards(val cards: List<Card>) : ShelfKind
    data class Songs(
        val tracks: List<Track>,
        val rows: Int = 4,
        val episodes: Boolean = false,
    ) : ShelfKind
}

data class Shelf(
    val title: String,
    val strapline: String? = null,
    val strapThumb: String? = null,
    val own: Boolean = false,
    val speedDial: Boolean = false,
    val kind: ShelfKind,
)

data class Chip(
    val title: String,
    val params: String? = null,
    val selected: Boolean = false,
)

data class HomePage(
    val chips: List<Chip> = emptyList(),
    val shelves: List<Shelf> = emptyList(),
    val continuation: String? = null,
)

data class Mood(
    val title: String,
    val params: String,
    val colorArgb: Long = 0L,
)

data class MoodGroup(
    val title: String,
    val moods: List<Mood>,
)

data class Charts(
    val topSongs: List<Track> = emptyList(),
    val playlists: List<Card> = emptyList(),
    val artistIds: List<String> = emptyList(),
)

data class SearchPage(
    val tracks: List<Track> = emptyList(),
    val continuation: String? = null,
)

sealed interface SpellingCorrection {
    data class ShowingFor(val query: String) : SpellingCorrection
    data class DidYouMean(val query: String) : SpellingCorrection
}

data class SearchLead(
    val top: Card? = null,
    val spelling: SpellingCorrection? = null,
    val leadSongs: List<Track> = emptyList(),
    val artists: List<Card> = emptyList(),
    val albums: List<Card> = emptyList(),
    val playlists: List<Card> = emptyList(),
)

data class Suggestion(
    val text: String,
    val forgetToken: String? = null,
)

data class CollectionDetail(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val description: String? = null,
    val thumbs: List<Thumb> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val isAlbum: Boolean = false,
    val isEditable: Boolean = false,
    val continuation: String? = null,
) {
    fun bestThumbUrl(minPx: Int = 544): String? =
        pickThumb(thumbs, minPx)?.url?.let { sizedImageUrl(it, minPx) }
}

data class ArtistDetail(
    val id: String,
    val name: String,
    val description: String? = null,
    val subscribers: String? = null,
    val thumbs: List<Thumb> = emptyList(),
    val topSongs: List<Track> = emptyList(),
    val shelves: List<Shelf> = emptyList(),
) {
    fun bestThumbUrl(minPx: Int = 720): String? =
        pickThumb(thumbs, minPx)?.url?.let { sizedImageUrl(it, minPx, wide = true) }
}

// ------------------------------------------------------------------ Streaming

enum class StreamWant { Play, Aac, Opus }

enum class AudioCodec { Opus, Aac, Mp3, Unknown }

enum class StreamOrigin { VisionOs, VisionOsHls, WebMusicPremium, IosProducer, RssFeed, Local }

data class ResolvedStream(
    val url: String,
    val isHls: Boolean = false,
    val userAgent: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val loudnessDb: Float? = null,
    val codec: AudioCodec = AudioCodec.Opus,
    val itag: Int = 0,
    val bitrateBps: Long? = null,
    val origin: StreamOrigin = StreamOrigin.VisionOs,
) {
    val qualityBadge: String
        get() {
            val kbps = bitrateBps?.let { "${it / 1000} kbps" }
                ?: if (sizeBytes > 0 && durationMs > 0) "${(sizeBytes * 8) / durationMs} kbps" else null
            val codecName = when (codec) {
                AudioCodec.Opus -> "Opus"
                AudioCodec.Aac -> "AAC"
                AudioCodec.Mp3 -> "MP3"
                AudioCodec.Unknown -> "Audio"
            }
            val tag = when (origin) {
                StreamOrigin.WebMusicPremium -> "HQ • "
                StreamOrigin.Local -> if (url.startsWith("content://")) "Lokal • " else "Offline • "
                else -> ""
            }
            return listOfNotNull(tag + codecName, kbps).joinToString(" ")
        }
}

// ------------------------------------------------------------------ Auth Session

@Serializable
data class GoogleSession(
    val cookie: String,
    val sessionIndex: Int = 0,
    val pageId: String? = null,
    val visitorData: String? = null,
    val userId: String? = null,
    val accountName: String? = null,
    val accountHandle: String? = null,
    val avatarUrl: String? = null,
    val isPremium: Boolean = false,
) {
    fun cookieValue(name: String): String? =
        cookie.split(';')
            .asSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }

    val hasAuthCookie: Boolean
        get() = cookieValue("SAPISID") != null || cookieValue("__Secure-1PAPISID") != null
}

// ------------------------------------------------------------------ Lyrics

@Serializable
enum class LyricProvider(val key: String, val displayName: String, val syncKind: LyricSync) {
    UnisonRich("unison-richsynced", "Unison", LyricSync.Word),
    UnisonWord("unison-wordsynced", "Unison", LyricSync.Word),
    BLyricsRich("bLyrics-richsynced", "Better Lyrics", LyricSync.Word),
    BinimumRich("binimum-richsynced", "BiniLyrics", LyricSync.Word),
    UnisonSynced("unison-synced", "Unison", LyricSync.Line),
    BLyricsSynced("bLyrics-synced", "Better Lyrics", LyricSync.Line),
    LrclibSynced("lrclib-synced", "LRCLib", LyricSync.Line),
    UnisonPlain("unison-plain", "Unison", LyricSync.None),
    LrclibPlain("lrclib-plain", "LRCLib", LyricSync.None),
    YoutubePlain("yt-lyrics", "YouTube Music", LyricSync.None),
}

@Serializable
enum class LyricSync { None, Line, Word }

@Serializable
data class LyricPart(
    val startMs: Int,
    val durationMs: Int,
    val text: String,
    val isBackground: Boolean = false,
) {
    val endMs: Int get() = startMs + durationMs
}

@Serializable
data class LyricLine(
    val startMs: Int,
    val durationMs: Int,
    val text: String,
    val parts: List<LyricPart> = emptyList(),
    val agent: String? = null,
    val isInstrumental: Boolean = false,
    val romanization: String? = null,
    val translation: String? = null,
    val section: String? = null,
) {
    val endMs: Int get() = startMs + durationMs
}

@Serializable
data class UnisonCredit(
    val videoId: String,
    val submitterName: String? = null,
    val submitterKeyId: String? = null,
)

@Serializable
data class LyricsData(
    val lines: List<LyricLine>,
    val sync: LyricSync,
    val provider: LyricProvider,
    val language: String? = null,
    val songwriters: List<String> = emptyList(),
    val unisonCredit: UnisonCredit? = null,
)

data class LyricsBundle(
    val sources: List<LyricsData> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

// ------------------------------------------------------------------ Comments & Channels

data class TrackComment(
    val id: String,
    val author: String,
    val avatarUrl: String = "",
    val publishedTime: String = "",
    val text: String,
    val likesText: String = "",
    val likesLikedText: String = "",
    val repliesCountText: String = "",
    val isCreator: Boolean = false,
    val isHearted: Boolean = false,
    val isLiked: Boolean = false,
    val repliesToken: String? = null,
    val replyParams: String? = null,
    val likeAction: String? = null,
    val unlikeAction: String? = null,
    val depth: Int = 0,
)

data class CommentsPage(
    val comments: List<TrackComment> = emptyList(),
    val countText: String = "",
    val createParams: String? = null,
    val nextToken: String? = null,
    val sortTopToken: String? = null,
    val sortNewestToken: String? = null,
    val commentsDisabled: Boolean = false,
)

data class AccountChannel(
    val name: String,
    val handle: String? = null,
    val pageId: String? = null,
    val isSelected: Boolean = false,
)

// ------------------------------------------------------------------ Image Helpers (1:1 ytm-rs model.rs)

fun pickThumb(thumbs: List<Thumb>, minPx: Int): Thumb? {
    if (thumbs.isEmpty()) return null
    fun squareSide(t: Thumb): Int {
        val ratio = if (t.height > 0) t.width.toFloat() / t.height else 1f
        return when {
            ratio > 1.6f -> t.height
            ratio > 1.2f -> (t.height * 0.75f).toInt()
            else -> t.width
        }
    }
    return thumbs.filter { squareSide(it) >= minPx }.minByOrNull(::squareSide)
        ?: thumbs.maxByOrNull(::squareSide)
}

fun sizedImageUrl(url: String, px: Int, wide: Boolean = false): String {
    if ((url.contains("googleusercontent.com") || url.contains("ggpht.com"))) {
        val idx = url.lastIndexOf('=')
        if (idx > 0) {
            val opts = url.substring(idx + 1)
            val crop = !wide && asksSquareCrop(opts)
            val suffix = if (crop) "-p" else ""
            return "${url.substring(0, idx)}=w$px-h$px$suffix-l90-rj"
        }
    }
    return url
}

private fun asksSquareCrop(opts: String): Boolean {
    val parts = opts.split('-')
    if (parts.none { it == "p" || it == "c" }) return false
    fun num(prefix: Char): Int? = parts.firstOrNull { it.startsWith(prefix) }?.drop(1)?.toIntOrNull()
    val w = num('w')
    val h = num('h')
    return parts.any { it.startsWith('s') && it.drop(1).toIntOrNull() != null } || (w != null && h != null && w == h)
}

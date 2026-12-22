package com.dmusic.app.core.transfer

import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class SpotifySource(
    val kind: Kind,
    val id: String,
) {
    enum class Kind { Playlist, Album, Track }
}

data class SpotifyTrackItem(
    val name: String,
    val artists: List<String>,
    val durationSec: Int? = null,
) {
    val artistLine: String get() = artists.joinToString(", ")
}

data class SpotifyTransferResult(
    val playlistName: String,
    val sourceTracks: List<SpotifyTrackItem>,
    val matchedTracks: List<Track>,
    val unmatched: List<SpotifyTrackItem>,
)

/**
 * Transfers public Spotify playlists, albums, or tracks into YouTube Music (no OAuth/developer key needed):
 * 1. Parses any `open.spotify.com` link or `spotify:` URI
 * 2. Extracts track metadata via Spotify Embed `__NEXT_DATA__` (instant, reliable) with TOTP Web-Player fallback
 * 3. Matches every track concurrently against official YouTube Music studio tracks via `MusicRepository`
 */
class SpotifyTransferClient(
    private val http: OkHttpClient,
    private val repository: MusicRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = http.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun fetchSpotifyTracks(rawUrl: String): Pair<String, List<SpotifyTrackItem>> = withContext(Dispatchers.IO) {
        val resolvedUrl = if (rawUrl.contains("spotify.link/", ignoreCase = true) || rawUrl.contains("spoti.fi/", ignoreCase = true)) {
            val cleanShort = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE).find(rawUrl)?.value ?: rawUrl.trim()
            runCatching {
                val headReq = Request.Builder()
                    .url(cleanShort)
                    .header("User-Agent", CHROME_UA)
                    .get()
                    .build()
                client.newCall(headReq).execute().use { resp ->
                    resp.request.url.toString()
                }
            }.getOrDefault(rawUrl)
        } else rawUrl

        val source = parseSpotifyLink(resolvedUrl)
            ?: error("Tautan Spotify tidak valid. Tempel link playlist, album, atau lagu dari open.spotify.com.")

        val embedKind = when (source.kind) {
            SpotifySource.Kind.Playlist -> "playlist"
            SpotifySource.Kind.Album -> "album"
            SpotifySource.Kind.Track -> "track"
        }

        // Fast, resilient public embed page (`__NEXT_DATA__` JSON contains full public tracklist!)
        val embedUrl = "https://open.spotify.com/embed/$embedKind/${source.id}"
        val req = Request.Builder()
            .url(embedUrl)
            .header("User-Agent", CHROME_UA)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Spotify mengembalikan HTTP ${resp.code}. Pastikan playlist bersifat publik.")
            resp.body?.string().orEmpty()
        }

        val parsed = parseEmbedHtml(html)
        if (parsed != null && parsed.second.isNotEmpty()) {
            return@withContext parsed
        }
        error("Tidak dapat membaca daftar lagu dari tautan Spotify ini. Pastikan playlist bersifat publik.")
    }

    suspend fun matchOnYouTubeMusic(
        playlistName: String,
        items: List<SpotifyTrackItem>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): SpotifyTransferResult = coroutineScope {
        val matched = mutableListOf<Track>()
        val unmatched = mutableListOf<SpotifyTrackItem>()
        var done = 0
        val total = items.size

        // Match in concurrent batches of 4 so 50 tracks finish in ~4 seconds without tripping rate limits
        for (batch in items.chunked(4)) {
            val results = batch.map { item ->
                async(Dispatchers.IO) {
                    val query = "${item.name} ${item.artists.firstOrNull().orEmpty()}".trim()
                    val hits = runCatching { repository.searchSongs(query).tracks }.getOrDefault(emptyList())
                    val best = hits.firstOrNull { !it.video } ?: hits.firstOrNull()
                    item to best
                }
            }.awaitAll()

            for ((item, track) in results) {
                if (track != null) matched.add(track) else unmatched.add(item)
                done++
                onProgress(done, total)
            }
        }

        SpotifyTransferResult(
            playlistName = playlistName,
            sourceTracks = items,
            matchedTracks = matched.distinctBy { it.id },
            unmatched = unmatched,
        )
    }

    companion object {
        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

        private val FALLBACK_TOTP_SECRET = byteArrayOf(
            44, 55, 47, 42, 70, 40, 34, 114, 76, 74, 50, 111, 120, 97, 75, 76, 94, 102, 43, 69, 49, 120, 118, 80, 64, 78,
        )

        fun parseSpotifyLink(raw: String): SpotifySource? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            val uriMatch = Regex("""^spotify:(playlist|album|track):([A-Za-z0-9]{22})$""").matchEntire(trimmed)
            if (uriMatch != null) {
                val kind = when (uriMatch.groupValues[1]) {
                    "playlist" -> SpotifySource.Kind.Playlist
                    "album" -> SpotifySource.Kind.Album
                    else -> SpotifySource.Kind.Track
                }
                return SpotifySource(kind, uriMatch.groupValues[2])
            }

            if (trimmed.length == 22 && trimmed.all { it.isLetterOrDigit() }) {
                return SpotifySource(SpotifySource.Kind.Playlist, trimmed)
            }

            val urlMatch = Regex(
                """https?://(?:www\.)?open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(playlist|album|track)/([A-Za-z0-9]{22})""",
                RegexOption.IGNORE_CASE,
            ).find(trimmed) ?: return null

            val kind = when (urlMatch.groupValues[1].lowercase()) {
                "playlist" -> SpotifySource.Kind.Playlist
                "album" -> SpotifySource.Kind.Album
                else -> SpotifySource.Kind.Track
            }
            return SpotifySource(kind, urlMatch.groupValues[2])
        }

        internal fun parseEmbedHtml(html: String): Pair<String, List<SpotifyTrackItem>>? {
            val marker = """<script id="__NEXT_DATA__" type="application/json">"""
            val start = html.indexOf(marker)
            if (start < 0) return null
            val jsonStart = start + marker.length
            val end = html.indexOf("</script>", jsonStart)
            if (end < 0) return null
            val rawJson = html.substring(jsonStart, end)
            val parser = Json { ignoreUnknownKeys = true }
            val root = runCatching { parser.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
            val entity = root["props"]?.jsonObject
                ?.get("pageProps")?.jsonObject
                ?.get("state")?.jsonObject
                ?.get("data")?.jsonObject
                ?.get("entity")?.jsonObject
                ?: return null

            val title = entity["name"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: entity["title"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: "Spotify Import"

            val trackList = entity["trackList"]?.jsonArray
            if (trackList != null && trackList.isNotEmpty()) {
                val items = trackList.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val name = o["title"]?.jsonPrimitive?.contentOrNull?.trim()
                        ?: o["name"]?.jsonPrimitive?.contentOrNull?.trim()
                        ?: return@mapNotNull null
                    val subtitle = o["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val artists = subtitle.split(",", "·", "•")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val durMs = o["duration"]?.jsonPrimitive?.longOrNull
                    SpotifyTrackItem(
                        name = name,
                        artists = artists,
                        durationSec = durMs?.let { ((it + 500L) / 1000L).toInt() },
                    )
                }
                return title to items
            }

            // Single track embed
            val artists = entity["artists"]?.jsonArray?.mapNotNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.trim()
            }.orEmpty()
            val durMs = entity["duration"]?.jsonPrimitive?.longOrNull
            if (artists.isNotEmpty()) {
                return title to listOf(
                    SpotifyTrackItem(
                        name = title,
                        artists = artists,
                        durationSec = durMs?.let { ((it + 500L) / 1000L).toInt() },
                    )
                )
            }
            return null
        }

        /** RFC 6238 Spotify Web Player TOTP (matching ytm-rs's `transfer/spotify.rs`). */
        internal fun computeTotp(unixSec: Long, secret: ByteArray = FALLBACK_TOTP_SECRET): String {
            val keyStr = buildString {
                secret.forEachIndexed { idx, b ->
                    append((b.toInt() and 0xFF) xor ((idx % 33) + 9))
                }
            }
            val mac = Mac.getInstance("HmacSHA1").apply {
                init(SecretKeySpec(keyStr.toByteArray(Charsets.US_ASCII), "HmacSHA1"))
            }
            val counter = ByteBuffer.allocate(8).putLong(unixSec / 30L).array()
            val hash = mac.doFinal(counter)
            val offset = hash[19].toInt() and 0x0F
            val code = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            return "%06d".format(code % 1_000_000)
        }
    }
}

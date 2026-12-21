package com.aeri.music.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.aeri.music.core.model.Link
import com.aeri.music.core.model.Thumb
import com.aeri.music.core.model.Track
import kotlin.math.min

data class DownloadedTrack(
    val track: Track,
    val audioPath: String,
    val thumbPath: String?,
    val lyricsPath: String?,
    val format: String,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
)

data class HistoryEntry(
    val id: Long,
    val track: Track,
    val startedAtMs: Long,
    val heardMs: Long,
    val durationMs: Long,
    val endedReason: String,
)

data class RankedStat(
    val name: String,
    val subtitle: String,
    val playCount: Int,
    val totalHeardMs: Long,
    val thumbUrl: String?,
    val track: Track? = null,
)

data class ListeningStats(
    val totalPlays: Int = 0,
    val totalHeardMs: Long = 0L,
    val topSongs: List<RankedStat> = emptyList(),
    val topArtists: List<RankedStat> = emptyList(),
    val recent: List<HistoryEntry> = emptyList(),
)

/**
 * Lightweight native SQLite database for Danzy Music:
 * - `downloads`: offline audio files (.m4a / .opus), cover art, and LRC sidecar paths
 * - `listening_history`: play tracking matching ytm-rs's `src/history.rs` counting rules
 */
class DanzyDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS downloads (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artists TEXT NOT NULL,
                album TEXT,
                thumb_url TEXT,
                duration_sec INTEGER,
                audio_path TEXT NOT NULL,
                thumb_path TEXT,
                lyrics_path TEXT,
                format TEXT NOT NULL,
                bitrate_kbps INTEGER NOT NULL,
                size_bytes INTEGER NOT NULL,
                downloaded_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS listening_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artists TEXT NOT NULL,
                album TEXT,
                thumb_url TEXT,
                started_at_ms INTEGER NOT NULL,
                heard_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                ended_reason TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_started ON listening_history(started_at_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_video ON listening_history(video_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                searched_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_search_history_time ON search_history(searched_at_ms DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // ------------------------------------------------------------------ Downloads

    @Synchronized
    fun upsertDownload(item: DownloadedTrack) {
        val cv = ContentValues().apply {
            put("video_id", item.track.id)
            put("title", item.track.title)
            put("artists", item.track.artistLine)
            put("album", item.track.album?.name)
            put("thumb_url", item.track.bestThumbUrl(360))
            put("duration_sec", item.track.durationSec ?: 0)
            put("audio_path", item.audioPath)
            put("thumb_path", item.thumbPath)
            put("lyrics_path", item.lyricsPath)
            put("format", item.format)
            put("bitrate_kbps", item.bitrateKbps)
            put("size_bytes", item.sizeBytes)
            put("downloaded_at_ms", item.downloadedAtMs)
        }
        writableDatabase.insertWithOnConflict("downloads", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun deleteDownload(videoId: String) {
        writableDatabase.delete("downloads", "video_id = ?", arrayOf(videoId))
    }

    @Synchronized
    fun getDownload(videoId: String): DownloadedTrack? {
        readableDatabase.rawQuery("SELECT * FROM downloads WHERE video_id = ? LIMIT 1", arrayOf(videoId)).use { c ->
            return if (c.moveToFirst()) readDownload(c) else null
        }
    }

    @Synchronized
    fun listDownloads(): List<DownloadedTrack> {
        val out = mutableListOf<DownloadedTrack>()
        readableDatabase.rawQuery("SELECT * FROM downloads ORDER BY downloaded_at_ms DESC", null).use { c ->
            while (c.moveToNext()) out.add(readDownload(c))
        }
        return out
    }

    private fun readDownload(c: android.database.Cursor): DownloadedTrack {
        val vid = c.getString(c.getColumnIndexOrThrow("video_id"))
        val title = c.getString(c.getColumnIndexOrThrow("title"))
        val artistsStr = c.getString(c.getColumnIndexOrThrow("artists"))
        val albumStr = c.getString(c.getColumnIndexOrThrow("album"))
        val thumbUrl = c.getString(c.getColumnIndexOrThrow("thumb_url"))
        val durSec = c.getInt(c.getColumnIndexOrThrow("duration_sec")).takeIf { it > 0 }
        val track = Track(
            id = vid,
            title = title,
            artists = artistsStr.split(", ").filter { it.isNotBlank() }.map { Link(it) },
            album = albumStr?.takeIf { it.isNotBlank() }?.let { Link(it) },
            durationSec = durSec,
            thumbs = thumbUrl?.let { listOf(Thumb(it, 360, 360)) }.orEmpty(),
        )
        return DownloadedTrack(
            track = track,
            audioPath = c.getString(c.getColumnIndexOrThrow("audio_path")),
            thumbPath = c.getString(c.getColumnIndexOrThrow("thumb_path")),
            lyricsPath = c.getString(c.getColumnIndexOrThrow("lyrics_path")),
            format = c.getString(c.getColumnIndexOrThrow("format")),
            bitrateKbps = c.getInt(c.getColumnIndexOrThrow("bitrate_kbps")),
            sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes")),
            downloadedAtMs = c.getLong(c.getColumnIndexOrThrow("downloaded_at_ms")),
        )
    }

    // ------------------------------------------------------------------ Listening History & Stats

    @Synchronized
    fun recordPlay(track: Track, startedAtMs: Long, heardMs: Long, durationMs: Long, endedReason: String) {
        if (heardMs < 3_000L) return
        val cv = ContentValues().apply {
            put("video_id", track.id)
            put("title", track.title)
            put("artists", track.artistLine)
            put("album", track.album?.name)
            put("thumb_url", track.bestThumbUrl(240))
            put("started_at_ms", startedAtMs)
            put("heard_ms", heardMs)
            put("duration_ms", durationMs)
            put("ended_reason", endedReason)
        }
        writableDatabase.insert("listening_history", null, cv)
    }

    @Synchronized
    fun clearHistory() {
        writableDatabase.delete("listening_history", null, null)
    }

    // ------------------------------------------------------------------ Search History

    @Synchronized
    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val cv = ContentValues().apply {
            put("query", clean)
            put("searched_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.execSQL(
            "DELETE FROM search_history WHERE query NOT IN (SELECT query FROM search_history ORDER BY searched_at_ms DESC LIMIT 25)"
        )
    }

    @Synchronized
    fun listSearchHistory(limit: Int = 20): List<String> {
        val out = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT query FROM search_history ORDER BY searched_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    @Synchronized
    fun deleteSearchHistoryItem(query: String) {
        writableDatabase.delete("search_history", "query = ?", arrayOf(query))
    }

    @Synchronized
    fun clearSearchHistory() {
        writableDatabase.delete("search_history", null, null)
    }

    @Synchronized
    fun getListeningStats(): ListeningStats {
        val entries = mutableListOf<HistoryEntry>()
        readableDatabase.rawQuery("SELECT * FROM listening_history ORDER BY started_at_ms DESC LIMIT 1000", null).use { c ->
            while (c.moveToNext()) {
                val vid = c.getString(c.getColumnIndexOrThrow("video_id"))
                val title = c.getString(c.getColumnIndexOrThrow("title"))
                val artistsStr = c.getString(c.getColumnIndexOrThrow("artists"))
                val albumStr = c.getString(c.getColumnIndexOrThrow("album"))
                val thumbUrl = c.getString(c.getColumnIndexOrThrow("thumb_url"))
                val durMs = c.getLong(c.getColumnIndexOrThrow("duration_ms"))
                val track = Track(
                    id = vid,
                    title = title,
                    artists = artistsStr.split(", ").filter { it.isNotBlank() }.map { Link(it) },
                    album = albumStr?.takeIf { it.isNotBlank() }?.let { Link(it) },
                    durationSec = (durMs / 1000L).toInt().takeIf { it > 0 },
                    thumbs = thumbUrl?.let { listOf(Thumb(it, 240, 240)) }.orEmpty(),
                )
                entries.add(
                    HistoryEntry(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        track = track,
                        startedAtMs = c.getLong(c.getColumnIndexOrThrow("started_at_ms")),
                        heardMs = c.getLong(c.getColumnIndexOrThrow("heard_ms")),
                        durationMs = durMs,
                        endedReason = c.getString(c.getColumnIndexOrThrow("ended_reason")),
                    )
                )
            }
        }

        val counted = entries.filter { countsAsPlay(it.heardMs, it.durationMs) }
        val totalHeard = entries.sumOf { it.heardMs }

        val topSongs = counted.groupBy { it.track.id }.values
            .map { group ->
                val sample = group.first().track
                RankedStat(
                    name = sample.title,
                    subtitle = sample.artistLine,
                    playCount = group.size,
                    totalHeardMs = group.sumOf { it.heardMs },
                    thumbUrl = sample.bestThumbUrl(240),
                    track = sample,
                )
            }
            .sortedByDescending { it.playCount }
            .take(10)

        val topArtists = counted.groupBy { it.track.artists.firstOrNull()?.name ?: "Unknown Artist" }.values
            .map { group ->
                val sample = group.first().track
                RankedStat(
                    name = sample.artists.firstOrNull()?.name ?: "Unknown Artist",
                    subtitle = "${group.size} plays",
                    playCount = group.size,
                    totalHeardMs = group.sumOf { it.heardMs },
                    thumbUrl = sample.bestThumbUrl(240),
                )
            }
            .sortedByDescending { it.playCount }
            .take(8)

        return ListeningStats(
            totalPlays = counted.size,
            totalHeardMs = totalHeard,
            topSongs = topSongs,
            topArtists = topArtists,
            recent = entries.take(30),
        )
    }

    companion object {
        private const val DB_NAME = "danzy_music.db"
        private const val DB_VERSION = 2

        /**
         * Exact ytm-rs `src/history.rs::counts` rule:
         * A song >= 30s heard for at least half its length or 4 minutes, whichever is less.
         */
        fun countsAsPlay(heardMs: Long, durationMs: Long): Boolean {
            constValMinLen
            return if (durationMs > 0L) {
                durationMs >= 30_000L && heardMs >= min(durationMs / 2L, 240_000L)
            } else {
                heardMs >= 240_000L
            }
        }

        private const val constValMinLen = 30_000L
    }
}

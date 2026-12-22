package com.dmusic.app.core.database

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.min

data class DownloadedTrack(
    val track: Track,
    val audioPath: String,
    val thumbPath: String?,
    val lyricsPath: String?,
    val exportedUri: String? = null,
    val format: String,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
)

data class OfflinePlaylistRecord(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbUrl: String? = null,
    val isAlbum: Boolean = false,
    val tracks: List<DownloadedTrack> = emptyList(),
    val updatedAtMs: Long = 0L,
)

enum class SearchHistoryKind { Query, Song, Album, Artist, Playlist }

data class SearchHistoryEntry(
    val key: String,
    val kind: SearchHistoryKind,
    val title: String,
    val subtitle: String = "",
    val thumbUrl: String? = null,
    val targetId: String? = null,
    val track: Track? = null,
    val searchedAtMs: Long = 0L,
)

data class MonthlyCapsuleData(
    val yearMonthKey: String,
    val year: Int,
    val month: Int,
    val monthLabel: String,
    val totalPlays: Int,
    val totalHeardMs: Long,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    val listeningDays: Int,
    val peakVibeLabel: String,
    val peakVibeSubtitle: String,
    val topSongs: List<RankedStat>,
    val topArtists: List<RankedStat>,
)

@Serializable
data class HistoryBackupRow(
    val videoId: String,
    val title: String,
    val artists: String,
    val album: String? = null,
    val thumbUrl: String? = null,
    val startedAtMs: Long,
    val heardMs: Long,
    val durationMs: Long,
    val endedReason: String,
)

@Serializable
data class OfflinePlaylistBackupRow(
    val playlistId: String,
    val title: String,
    val subtitle: String = "",
    val thumbUrl: String? = null,
    val isAlbum: Boolean = false,
    val videoIds: List<String> = emptyList(),
)

data class LocalPlaylistRecord(
    val id: String,
    val title: String,
    val description: String = "",
    val tracks: List<Track> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val thumbUrl: String?
        get() = tracks.firstNotNullOfOrNull { it.bestThumbUrl(360) }
}

@Serializable
data class LocalPlaylistExportTrack(
    val id: String,
    val title: String,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val durationSec: Int? = null,
    val thumbUrl: String? = null,
    val localUri: String? = null,
)

@Serializable
data class LocalPlaylistExportPayload(
    val format: String = "dmusic-playlist-v1",
    val id: String = "",
    val title: String,
    val description: String = "",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val tracks: List<LocalPlaylistExportTrack> = emptyList(),
)

data class SavedMelodyFingerprint(
    val id: Long = 0L,
    val videoId: String,
    val title: String,
    val artists: String,
    val thumbUrl: String? = null,
    val intervals: List<Int>,
    val parsonsCode: String,
    val bpm: Int = 0,
    val createdAtMs: Long = 0L,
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
    val todayHeardMs: Long = 0L,
    val topSongs: List<RankedStat> = emptyList(),
    val topArtists: List<RankedStat> = emptyList(),
    val recent: List<HistoryEntry> = emptyList(),
)

/**
 * Local listening DNA derived from SQLite history for Spotify-style Smart Autoplay:
 * captures which artists/tracks the user finishes & replays vs. which ones they skip quickly.
 */
data class TasteProfile(
    val artistAffinity: Map<String, Double> = emptyMap(),
    val trackAffinity: Map<String, Double> = emptyMap(),
    val skippedTrackIds: Set<String> = emptySet(),
    val recentTrackIds: Set<String> = emptySet(),
    val favoriteTracks: List<Track> = emptyList(),
)

/**
 * Lightweight native SQLite database for Danzy Music:
 * - `downloads`: offline audio files (.m4a / .opus), cover art, and LRC sidecar paths
 * - `listening_history`: play tracking matching ytm-rs's `src/history.rs` counting rules
 */
class MusicDatabase(private val appContext: Context) : SQLiteOpenHelper(appContext, DB_NAME, null, DB_VERSION) {

    private val _historyVersion = MutableStateFlow(0L)
    val historyVersion: StateFlow<Long> = _historyVersion.asStateFlow()
    private val backupJson = Json { ignoreUnknownKeys = true }
    private val backupExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "dmusic-history-backup").apply { isDaemon = true }
    }
    @Volatile
    private var lastBackupMs: Long = 0L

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
                exported_uri TEXT,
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
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS lyric_offsets (
                video_id TEXT PRIMARY KEY,
                offset_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS synced_playlists (
                playlist_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                enabled INTEGER NOT NULL,
                last_synced_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS offline_playlists (
                playlist_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                subtitle TEXT,
                thumb_url TEXT,
                is_album INTEGER NOT NULL DEFAULT 0,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS offline_playlist_tracks (
                playlist_id TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, video_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history_items (
                entry_key TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                subtitle TEXT,
                thumb_url TEXT,
                target_id TEXT,
                payload_json TEXT,
                searched_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_search_items_time ON search_history_items(searched_at_ms DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS melody_fingerprints (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artists TEXT NOT NULL,
                thumb_url TEXT,
                intervals_csv TEXT NOT NULL,
                parsons_code TEXT NOT NULL,
                bpm INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_melody_video ON melody_fingerprints(video_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS liked_tracks (
                video_id TEXT PRIMARY KEY,
                liked_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_playlists (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_playlist_tracks (
                playlist_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                video_id TEXT NOT NULL,
                track_json TEXT NOT NULL,
                added_at_ms INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, position)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_local_pl_tracks_pl ON local_playlist_tracks(playlist_id, position)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE downloads ADD COLUMN exported_uri TEXT") }
        }
        if (oldVersion < 5) {
            runCatching {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO search_history_items (entry_key, kind, title, subtitle, thumb_url, target_id, payload_json, searched_at_ms)
                    SELECT 'query:' || lower(query), 'Query', query, '', NULL, NULL, NULL, searched_at_ms
                    FROM search_history
                    """.trimIndent()
                )
            }
        }
    }

    // ------------------------------------------------------------------ Local Offline Playlists (Zero Google Sign-In Required!)

    @Synchronized
    fun listLocalPlaylists(): List<LocalPlaylistRecord> {
        val playlists = mutableListOf<LocalPlaylistRecord>()
        readableDatabase.rawQuery(
            "SELECT id, title, description, created_at_ms, updated_at_ms FROM local_playlists ORDER BY updated_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val tracks = readLocalPlaylistTracksLocked(id)
                playlists.add(
                    LocalPlaylistRecord(
                        id = id,
                        title = c.getString(1),
                        description = c.getString(2).orEmpty(),
                        tracks = tracks,
                        createdAtMs = c.getLong(3),
                        updatedAtMs = c.getLong(4),
                    )
                )
            }
        }
        return playlists
    }

    @Synchronized
    fun getLocalPlaylist(id: String): LocalPlaylistRecord? {
        readableDatabase.rawQuery(
            "SELECT id, title, description, created_at_ms, updated_at_ms FROM local_playlists WHERE id = ? LIMIT 1",
            arrayOf(id),
        ).use { c ->
            if (!c.moveToFirst()) return null
            return LocalPlaylistRecord(
                id = c.getString(0),
                title = c.getString(1),
                description = c.getString(2).orEmpty(),
                tracks = readLocalPlaylistTracksLocked(id),
                createdAtMs = c.getLong(3),
                updatedAtMs = c.getLong(4),
            )
        }
    }

    @Synchronized
    fun createLocalPlaylist(
        title: String,
        description: String = "",
        initialTracks: List<Track> = emptyList(),
        forcedId: String? = null,
    ): LocalPlaylistRecord {
        val cleanTitle = title.trim().ifBlank { "Playlist Lokal" }
        val cleanDesc = description.trim()
        val now = System.currentTimeMillis()
        val id = forcedId?.takeIf { it.startsWith("local:") }
            ?: "local:${now}_${(Math.random() * 100_000).toInt()}"
        writableDatabase.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("id", id)
                put("title", cleanTitle)
                put("description", cleanDesc)
                put("created_at_ms", now)
                put("updated_at_ms", now)
            }
            writableDatabase.insertWithOnConflict("local_playlists", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            writeLocalPlaylistTracksLocked(id, initialTracks, now)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        return LocalPlaylistRecord(
            id = id,
            title = cleanTitle,
            description = cleanDesc,
            tracks = initialTracks,
            createdAtMs = now,
            updatedAtMs = now,
        )
    }

    @Synchronized
    fun renameLocalPlaylist(id: String, newTitle: String, newDescription: String) {
        val cleanTitle = newTitle.trim().ifBlank { return }
        val cv = ContentValues().apply {
            put("title", cleanTitle)
            put("description", newDescription.trim())
            put("updated_at_ms", System.currentTimeMillis())
        }
        writableDatabase.update("local_playlists", cv, "id = ?", arrayOf(id))
    }

    @Synchronized
    fun deleteLocalPlaylist(id: String) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("local_playlist_tracks", "playlist_id = ?", arrayOf(id))
            writableDatabase.delete("local_playlists", "id = ?", arrayOf(id))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    @Synchronized
    fun addTrackToLocalPlaylist(playlistId: String, track: Track): Boolean {
        val current = readLocalPlaylistTracksLocked(playlistId)
        if (current.any { it.id == track.id }) return false
        val updated = current + track
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            writeLocalPlaylistTracksLocked(playlistId, updated, now)
            writableDatabase.update(
                "local_playlists",
                ContentValues().apply { put("updated_at_ms", now) },
                "id = ?",
                arrayOf(playlistId),
            )
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        return true
    }

    @Synchronized
    fun removeTrackFromLocalPlaylist(playlistId: String, videoId: String) {
        val current = readLocalPlaylistTracksLocked(playlistId)
        val idx = current.indexOfFirst { it.id == videoId }
        if (idx < 0) return
        val updated = current.toMutableList().apply { removeAt(idx) }
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            writeLocalPlaylistTracksLocked(playlistId, updated, now)
            writableDatabase.update(
                "local_playlists",
                ContentValues().apply { put("updated_at_ms", now) },
                "id = ?",
                arrayOf(playlistId),
            )
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    @Synchronized
    fun moveLocalPlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int): List<Track> {
        val current = readLocalPlaylistTracksLocked(playlistId)
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return current
        val updated = current.toMutableList().apply {
            val moved = removeAt(fromIndex)
            add(toIndex, moved)
        }
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            writeLocalPlaylistTracksLocked(playlistId, updated, now)
            writableDatabase.update(
                "local_playlists",
                ContentValues().apply { put("updated_at_ms", now) },
                "id = ?",
                arrayOf(playlistId),
            )
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        return updated
    }

    @Synchronized
    fun exportLocalPlaylistsForBackup(): List<LocalPlaylistExportPayload> {
        return listLocalPlaylists().map { toExportPayload(it) }
    }

    @Synchronized
    fun importLocalPlaylistsFromBackup(items: List<LocalPlaylistExportPayload>): Int {
        var count = 0
        items.forEach { pl ->
            val tracks = pl.tracks.map { fromExportTrack(it) }
            createLocalPlaylist(
                title = pl.title,
                description = pl.description,
                initialTracks = tracks,
                forcedId = pl.id.takeIf { it.startsWith("local:") },
            )
            count++
        }
        return count
    }

    private fun readLocalPlaylistTracksLocked(playlistId: String): List<Track> {
        val out = mutableListOf<Track>()
        readableDatabase.rawQuery(
            "SELECT track_json FROM local_playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
            arrayOf(playlistId),
        ).use { c ->
            while (c.moveToNext()) {
                val raw = c.getString(0).orEmpty()
                val dto = runCatching { backupJson.decodeFromString<LocalPlaylistExportTrack>(raw) }.getOrNull()
                if (dto != null) out.add(fromExportTrack(dto))
            }
        }
        return out
    }

    private fun writeLocalPlaylistTracksLocked(playlistId: String, tracks: List<Track>, now: Long) {
        writableDatabase.delete("local_playlist_tracks", "playlist_id = ?", arrayOf(playlistId))
        tracks.forEachIndexed { idx, track ->
            val dto = toExportTrack(track)
            val cv = ContentValues().apply {
                put("playlist_id", playlistId)
                put("position", idx)
                put("video_id", track.id)
                put("track_json", backupJson.encodeToString(dto))
                put("added_at_ms", now)
            }
            writableDatabase.insert("local_playlist_tracks", null, cv)
        }
    }

    // ------------------------------------------------------------------ Persistent Favorites (Likes)

    @Synchronized
    fun listLikedIds(): Set<String> {
        val out = LinkedHashSet<String>()
        readableDatabase.rawQuery(
            "SELECT video_id FROM liked_tracks ORDER BY liked_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                if (!id.isNullOrBlank()) out.add(id)
            }
        }
        return out
    }

    @Synchronized
    fun setTrackLiked(videoId: String, liked: Boolean) {
        if (videoId.isBlank()) return
        if (liked) {
            val cv = ContentValues().apply {
                put("video_id", videoId)
                put("liked_at_ms", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("liked_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            writableDatabase.delete("liked_tracks", "video_id = ?", arrayOf(videoId))
        }
    }

    @Synchronized
    fun mergeLikedIds(videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            videoIds.forEach { id ->
                if (id.isNotBlank()) {
                    val cv = ContentValues().apply {
                        put("video_id", id)
                        put("liked_at_ms", now)
                    }
                    writableDatabase.insertWithOnConflict("liked_tracks", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    // ------------------------------------------------------------------ Acoustic Hum Melody Fingerprints

    @Synchronized
    fun saveMelodyFingerprint(
        track: Track,
        intervals: List<Int>,
        parsonsCode: String,
        bpm: Int,
    ) {
        if (intervals.size < 3) return
        val csv = intervals.joinToString(",")
        writableDatabase.delete("melody_fingerprints", "video_id = ? AND parsons_code = ?", arrayOf(track.id, parsonsCode))
        val cv = ContentValues().apply {
            put("video_id", track.id)
            put("title", track.title)
            put("artists", track.artistLine)
            put("thumb_url", track.bestThumbUrl(300))
            put("intervals_csv", csv)
            put("parsons_code", parsonsCode)
            put("bpm", bpm.coerceIn(0, 260))
            put("created_at_ms", System.currentTimeMillis())
        }
        writableDatabase.insert("melody_fingerprints", null, cv)
    }

    @Synchronized
    fun listMelodyFingerprints(): List<SavedMelodyFingerprint> {
        val out = mutableListOf<SavedMelodyFingerprint>()
        readableDatabase.rawQuery(
            "SELECT id, video_id, title, artists, thumb_url, intervals_csv, parsons_code, bpm, created_at_ms FROM melody_fingerprints ORDER BY created_at_ms DESC LIMIT 500",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val csv = c.getString(5).orEmpty()
                val ints = csv.split(',').mapNotNull { it.trim().toIntOrNull() }
                if (ints.size >= 3) {
                    out.add(
                        SavedMelodyFingerprint(
                            id = c.getLong(0),
                            videoId = c.getString(1),
                            title = c.getString(2),
                            artists = c.getString(3),
                            thumbUrl = c.getString(4),
                            intervals = ints,
                            parsonsCode = c.getString(6).orEmpty(),
                            bpm = c.getInt(7),
                            createdAtMs = c.getLong(8),
                        )
                    )
                }
            }
        }
        return out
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
            put("exported_uri", item.exportedUri)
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
        val thumbPath = c.getString(c.getColumnIndexOrThrow("thumb_path"))
        val durSec = c.getInt(c.getColumnIndexOrThrow("duration_sec")).takeIf { it > 0 }
        val localThumbUri = thumbPath?.takeIf { it.isNotBlank() && java.io.File(it).exists() }?.let { "file://$it" }
        val thumbsList = buildList {
            if (localThumbUri != null) add(Thumb(localThumbUri, 544, 544))
            if (!thumbUrl.isNullOrBlank()) add(Thumb(thumbUrl, 360, 360))
        }
        val track = Track(
            id = vid,
            title = title,
            artists = artistsStr.split(", ").filter { it.isNotBlank() }.map { Link(it) },
            album = albumStr?.takeIf { it.isNotBlank() }?.let { Link(it) },
            durationSec = durSec,
            thumbs = thumbsList,
        )
        val exportedIdx = c.getColumnIndex("exported_uri")
        return DownloadedTrack(
            track = track,
            audioPath = c.getString(c.getColumnIndexOrThrow("audio_path")),
            thumbPath = thumbPath,
            lyricsPath = c.getString(c.getColumnIndexOrThrow("lyrics_path")),
            exportedUri = if (exportedIdx >= 0) c.getString(exportedIdx) else null,
            format = c.getString(c.getColumnIndexOrThrow("format")),
            bitrateKbps = c.getInt(c.getColumnIndexOrThrow("bitrate_kbps")),
            sizeBytes = c.getLong(c.getColumnIndexOrThrow("size_bytes")),
            downloadedAtMs = c.getLong(c.getColumnIndexOrThrow("downloaded_at_ms")),
        )
    }

    // ------------------------------------------------------------------ Listening History & Stats

    @Synchronized
    fun recordPlay(track: Track, startedAtMs: Long, heardMs: Long, durationMs: Long, endedReason: String): Long {
        return upsertPlaySession(null, track, startedAtMs, heardMs, durationMs, endedReason)
    }

    @Synchronized
    fun upsertPlaySession(
        existingRowId: Long?,
        track: Track,
        startedAtMs: Long,
        heardMs: Long,
        durationMs: Long,
        endedReason: String,
    ): Long {
        if (heardMs < 3_000L) return existingRowId ?: -1L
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
        val rowId = if (existingRowId != null && existingRowId > 0L) {
            val updated = writableDatabase.update("listening_history", cv, "id = ?", arrayOf(existingRowId.toString()))
            if (updated > 0) existingRowId else writableDatabase.insert("listening_history", null, cv)
        } else {
            writableDatabase.insert("listening_history", null, cv)
        }
        _historyVersion.value = System.nanoTime()
        val now = System.currentTimeMillis()
        if (endedReason == "quit" || now - lastBackupMs > 60_000L) {
            lastBackupMs = now
            // Always offload MediaStore I/O off the DB monitor & main thread so onTaskRemoved never ANRs!
            val snapshot = snapshotHistoryRowsLocked()
            if (snapshot.isNotEmpty()) {
                backupExecutor.execute { runCatching { writeHistoryBackupFile(snapshot) } }
            }
        }
        return rowId
    }

    private fun snapshotHistoryRowsLocked(): List<HistoryBackupRow> {
        val rows = mutableListOf<HistoryBackupRow>()
        readableDatabase.rawQuery("SELECT * FROM listening_history ORDER BY started_at_ms DESC LIMIT 1000", null).use { c ->
            while (c.moveToNext()) {
                rows.add(
                    HistoryBackupRow(
                        videoId = c.getString(c.getColumnIndexOrThrow("video_id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        artists = c.getString(c.getColumnIndexOrThrow("artists")),
                        album = c.getString(c.getColumnIndexOrThrow("album")),
                        thumbUrl = c.getString(c.getColumnIndexOrThrow("thumb_url")),
                        startedAtMs = c.getLong(c.getColumnIndexOrThrow("started_at_ms")),
                        heardMs = c.getLong(c.getColumnIndexOrThrow("heard_ms")),
                        durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                        endedReason = c.getString(c.getColumnIndexOrThrow("ended_reason")),
                    )
                )
            }
        }
        return rows
    }

    // ------------------------------------------------------------------ Per-Song Lyric Offsets

    @Synchronized
    fun getLyricOffsetMs(videoId: String): Int? {
        readableDatabase.rawQuery("SELECT offset_ms FROM lyric_offsets WHERE video_id = ? LIMIT 1", arrayOf(videoId)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else null
        }
    }

    @Synchronized
    fun setLyricOffsetMs(videoId: String, offsetMs: Int) {
        if (offsetMs == 0) {
            writableDatabase.delete("lyric_offsets", "video_id = ?", arrayOf(videoId))
            return
        }
        val cv = ContentValues().apply {
            put("video_id", videoId)
            put("offset_ms", offsetMs.coerceIn(-10_000, 10_000))
        }
        writableDatabase.insertWithOnConflict("lyric_offsets", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ------------------------------------------------------------------ Auto-Synced Offline Playlists

    @Synchronized
    fun isPlaylistAutoSynced(playlistId: String): Boolean {
        readableDatabase.rawQuery(
            "SELECT enabled FROM synced_playlists WHERE playlist_id = ? LIMIT 1",
            arrayOf(playlistId),
        ).use { c ->
            return c.moveToFirst() && c.getInt(0) == 1
        }
    }

    @Synchronized
    fun setPlaylistAutoSync(playlistId: String, title: String, enabled: Boolean) {
        if (!enabled) {
            writableDatabase.delete("synced_playlists", "playlist_id = ?", arrayOf(playlistId))
            return
        }
        val cv = ContentValues().apply {
            put("playlist_id", playlistId)
            put("title", title)
            put("enabled", 1)
            put("last_synced_ms", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("synced_playlists", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun listSyncedPlaylistIds(): Set<String> {
        val out = linkedSetOf<String>()
        readableDatabase.rawQuery("SELECT playlist_id FROM synced_playlists WHERE enabled = 1", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    @Synchronized
    fun clearHistory() {
        writableDatabase.delete("listening_history", null, null)
        _historyVersion.value = System.nanoTime()
        runCatching { deleteHistoryBackupLocked() }
    }

    /**
     * Auto-restores listening history from `Download/DMusic/dmusic_history_backup.json` if the local
     * SQLite table is empty (e.g., after uninstall/reinstall across signing changes).
     */
    @Synchronized
    fun restoreBackupIfEmpty(): Boolean {
        val count = readableDatabase.rawQuery("SELECT COUNT(*) FROM listening_history", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count > 0) return false
        val raw = readHistoryBackupTextLocked() ?: return false
        val rows = runCatching { backupJson.decodeFromString<List<HistoryBackupRow>>(raw) }.getOrNull().orEmpty()
        if (rows.isEmpty()) return false
        writableDatabase.beginTransaction()
        try {
            rows.forEach { r ->
                val cv = ContentValues().apply {
                    put("video_id", r.videoId)
                    put("title", r.title)
                    put("artists", r.artists)
                    put("album", r.album)
                    put("thumb_url", r.thumbUrl)
                    put("started_at_ms", r.startedAtMs)
                    put("heard_ms", r.heardMs)
                    put("duration_ms", r.durationMs)
                    put("ended_reason", r.endedReason)
                }
                writableDatabase.insert("listening_history", null, cv)
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        _historyVersion.value = System.nanoTime()
        return true
    }

    private fun exportHistoryBackupLocked() {
        val rows = snapshotHistoryRowsLocked()
        if (rows.isEmpty()) return
        writeHistoryBackupFile(rows)
    }

    private fun writeHistoryBackupFile(rows: List<HistoryBackupRow>) {
        if (rows.isEmpty()) return
        val payload = backupJson.encodeToString(rows)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val existingUri = findBackupMediaStoreUri()
            val targetUri = existingUri ?: resolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, BACKUP_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DMusic")
                },
            ) ?: return
            resolver.openOutputStream(targetUri, "wt")?.use { it.write(payload.toByteArray()) }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DMusic").apply { mkdirs() }
            File(dir, BACKUP_FILE_NAME).writeText(payload)
        }
    }

    private fun readHistoryBackupTextLocked(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = findBackupMediaStoreUri() ?: return null
            return runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
        }
        val file = File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DMusic"), BACKUP_FILE_NAME)
        return if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    private fun deleteHistoryBackupLocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findBackupMediaStoreUri()?.let { runCatching { appContext.contentResolver.delete(it, null, null) } }
        } else {
            File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DMusic"), BACKUP_FILE_NAME).delete()
        }
    }

    private fun findBackupMediaStoreUri(): android.net.Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val proj = arrayOf(MediaStore.Downloads._ID)
        val sel = "${MediaStore.Downloads.DISPLAY_NAME} = ?"
        return appContext.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            proj,
            sel,
            arrayOf(BACKUP_FILE_NAME),
            "${MediaStore.Downloads.DATE_MODIFIED} DESC",
        )?.use { c ->
            if (c.moveToFirst()) ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
            else null
        }
    }

    // ------------------------------------------------------------------ Offline Playlists

    @Synchronized
    fun saveOfflinePlaylist(
        playlistId: String,
        title: String,
        subtitle: String = "",
        thumbUrl: String? = null,
        isAlbum: Boolean = false,
        videoIds: List<String>,
    ) {
        if (playlistId.isBlank() || videoIds.isEmpty()) return
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("playlist_id", playlistId)
                put("title", title.ifBlank { "Playlist Offline" })
                put("subtitle", subtitle)
                put("thumb_url", thumbUrl)
                put("is_album", if (isAlbum) 1 else 0)
                put("updated_at_ms", now)
            }
            writableDatabase.insertWithOnConflict("offline_playlists", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            writableDatabase.delete("offline_playlist_tracks", "playlist_id = ?", arrayOf(playlistId))
            videoIds.distinct().forEachIndexed { idx, vid ->
                val row = ContentValues().apply {
                    put("playlist_id", playlistId)
                    put("video_id", vid)
                    put("position", idx)
                }
                writableDatabase.insertWithOnConflict("offline_playlist_tracks", null, row, SQLiteDatabase.CONFLICT_REPLACE)
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    @Synchronized
    fun deleteOfflinePlaylist(playlistId: String) {
        writableDatabase.delete("offline_playlist_tracks", "playlist_id = ?", arrayOf(playlistId))
        writableDatabase.delete("offline_playlists", "playlist_id = ?", arrayOf(playlistId))
    }

    @Synchronized
    fun listOfflinePlaylists(): List<OfflinePlaylistRecord> {
        val downloadsById = listDownloads().associateBy { it.track.id }
        val result = mutableListOf<OfflinePlaylistRecord>()
        readableDatabase.rawQuery(
            "SELECT playlist_id, title, subtitle, thumb_url, is_album, updated_at_ms FROM offline_playlists ORDER BY updated_at_ms DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val pid = c.getString(0)
                val title = c.getString(1)
                val subtitle = c.getString(2).orEmpty()
                val thumbUrl = c.getString(3)
                val isAlbum = c.getInt(4) == 1
                val updatedAt = c.getLong(5)
                val tracks = mutableListOf<DownloadedTrack>()
                readableDatabase.rawQuery(
                    "SELECT video_id FROM offline_playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
                    arrayOf(pid),
                ).use { tc ->
                    while (tc.moveToNext()) {
                        val vid = tc.getString(0)
                        downloadsById[vid]?.let { dl ->
                            if (File(dl.audioPath).exists()) tracks.add(dl)
                        }
                    }
                }
                if (tracks.isNotEmpty()) {
                    val cover = thumbUrl?.takeIf { it.isNotBlank() }
                        ?: tracks.firstOrNull()?.thumbPath?.takeIf { File(it).exists() }?.let { "file://$it" }
                        ?: tracks.firstOrNull()?.track?.bestThumbUrl(360)
                    result.add(
                        OfflinePlaylistRecord(
                            id = pid,
                            title = title,
                            subtitle = subtitle.ifBlank { "${tracks.size} lagu offline" },
                            thumbUrl = cover,
                            isAlbum = isAlbum,
                            tracks = tracks,
                            updatedAtMs = updatedAt,
                        )
                    )
                }
            }
        }
        return result
    }

    // ------------------------------------------------------------------ Search History

    @Synchronized
    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val cvLegacy = ContentValues().apply {
            put("query", clean)
            put("searched_at_ms", now)
        }
        writableDatabase.insertWithOnConflict("search_history", null, cvLegacy, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.execSQL(
            "DELETE FROM search_history WHERE query NOT IN (SELECT query FROM search_history ORDER BY searched_at_ms DESC LIMIT 25)"
        )
        upsertSearchItemLocked(
            entryKey = "query:${clean.lowercase()}",
            kind = SearchHistoryKind.Query,
            title = clean,
            subtitle = "",
            thumbUrl = null,
            targetId = null,
            payloadJson = null,
            now = now,
        )
    }

    @Synchronized
    fun addSearchHistoryTrack(track: Track) {
        if (track.id.isBlank() || track.title.isBlank()) return
        val now = System.currentTimeMillis()
        val payload = runCatching { backupJson.encodeToString(Track.serializer(), track) }.getOrNull()
        val thumb = track.bestThumbUrl(240)
            ?: if (track.localUri == null && track.id.length == 11) "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg" else null
        upsertSearchItemLocked(
            entryKey = "song:${track.id}",
            kind = SearchHistoryKind.Song,
            title = track.title,
            subtitle = track.artistLine,
            thumbUrl = thumb,
            targetId = track.id,
            payloadJson = payload,
            now = now,
        )
    }

    @Synchronized
    fun addSearchHistoryCard(card: Card) {
        when (val t = card.target) {
            is Target.Song -> addSearchHistoryTrack(t.track)
            is Target.Artist -> upsertSearchItemLocked(
                entryKey = "artist:${t.id}",
                kind = SearchHistoryKind.Artist,
                title = card.title,
                subtitle = card.subtitle.ifBlank { "Artis" },
                thumbUrl = card.bestThumbUrl(240),
                targetId = t.id,
                payloadJson = null,
                now = System.currentTimeMillis(),
            )
            is Target.Album -> upsertSearchItemLocked(
                entryKey = "album:${t.id}",
                kind = SearchHistoryKind.Album,
                title = card.title,
                subtitle = card.subtitle.ifBlank { "Album" },
                thumbUrl = card.bestThumbUrl(240),
                targetId = t.id,
                payloadJson = null,
                now = System.currentTimeMillis(),
            )
            is Target.Playlist -> upsertSearchItemLocked(
                entryKey = "playlist:${t.id}",
                kind = SearchHistoryKind.Playlist,
                title = card.title,
                subtitle = card.subtitle.ifBlank { "Playlist" },
                thumbUrl = card.bestThumbUrl(240),
                targetId = t.id,
                payloadJson = null,
                now = System.currentTimeMillis(),
            )
        }
    }

    private fun upsertSearchItemLocked(
        entryKey: String,
        kind: SearchHistoryKind,
        title: String,
        subtitle: String,
        thumbUrl: String?,
        targetId: String?,
        payloadJson: String?,
        now: Long,
    ) {
        val cv = ContentValues().apply {
            put("entry_key", entryKey)
            put("kind", kind.name)
            put("title", title)
            put("subtitle", subtitle)
            put("thumb_url", thumbUrl)
            put("target_id", targetId)
            put("payload_json", payloadJson)
            put("searched_at_ms", now)
        }
        writableDatabase.insertWithOnConflict("search_history_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.execSQL(
            "DELETE FROM search_history_items WHERE entry_key NOT IN (SELECT entry_key FROM search_history_items ORDER BY searched_at_ms DESC LIMIT 30)"
        )
    }

    @Synchronized
    fun listSearchHistoryEntries(limit: Int = 25): List<SearchHistoryEntry> {
        val out = mutableListOf<SearchHistoryEntry>()
        readableDatabase.rawQuery(
            "SELECT entry_key, kind, title, subtitle, thumb_url, target_id, payload_json, searched_at_ms FROM search_history_items ORDER BY searched_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val key = c.getString(0)
                val kind = SearchHistoryKind.entries.firstOrNull { it.name == c.getString(1) } ?: SearchHistoryKind.Query
                val title = c.getString(2)
                val subtitle = c.getString(3).orEmpty()
                val thumbUrl = c.getString(4)
                val targetId = c.getString(5)
                val payload = c.getString(6)
                val track = payload?.let { runCatching { backupJson.decodeFromString(Track.serializer(), it) }.getOrNull() }
                val ts = c.getLong(7)
                out.add(
                    SearchHistoryEntry(
                        key = key,
                        kind = kind,
                        title = title,
                        subtitle = subtitle,
                        thumbUrl = thumbUrl,
                        targetId = targetId,
                        track = track,
                        searchedAtMs = ts,
                    )
                )
            }
        }
        return out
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
        writableDatabase.delete("search_history_items", "entry_key = ? OR entry_key = ?", arrayOf(query, "query:${query.trim().lowercase()}"))
    }

    @Synchronized
    fun deleteSearchHistoryEntry(entryKey: String) {
        writableDatabase.delete("search_history_items", "entry_key = ?", arrayOf(entryKey))
        if (entryKey.startsWith("query:")) {
            val q = entryKey.removePrefix("query:")
            writableDatabase.delete("search_history", "lower(query) = ?", arrayOf(q))
        }
    }

    @Synchronized
    fun clearSearchHistory() {
        writableDatabase.delete("search_history", null, null)
        writableDatabase.delete("search_history_items", null, null)
    }

    @Synchronized
    fun getListeningStats(): ListeningStats {
        val entries = readAllHistoryEntriesLocked()
        val counted = entries.filter { countsAsPlay(it.heardMs, it.durationMs) }
        val totalHeard = entries.sumOf { it.heardMs }
        val startOfTodayMs = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayHeard = entries.filter { it.startedAtMs >= startOfTodayMs }.sumOf { it.heardMs }

        val topSongs = counted.groupBy { it.track.id }.values
            .map { group ->
                val sample = group.first().track
                val bestThumb = group.firstNotNullOfOrNull { it.track.bestThumbUrl(240) }
                    ?: fallbackThumbFor(sample)
                RankedStat(
                    name = sample.title,
                    subtitle = sample.artistLine,
                    playCount = group.size,
                    totalHeardMs = group.sumOf { it.heardMs },
                    thumbUrl = bestThumb,
                    track = if (sample.thumbs.isEmpty() && bestThumb != null) sample.copy(thumbs = listOf(Thumb(bestThumb, 240, 240))) else sample,
                )
            }
            .sortedWith(compareByDescending<RankedStat> { it.playCount }.thenByDescending { it.totalHeardMs })
            .take(12)

        val topArtists = counted.groupBy { it.track.artists.firstOrNull()?.name ?: "Unknown Artist" }.values
            .map { group ->
                val sample = group.first().track
                val bestThumb = group.firstNotNullOfOrNull { it.track.bestThumbUrl(240) }
                    ?: fallbackThumbFor(sample)
                RankedStat(
                    name = sample.artists.firstOrNull()?.name ?: "Unknown Artist",
                    subtitle = "${group.size}× diputar",
                    playCount = group.size,
                    totalHeardMs = group.sumOf { it.heardMs },
                    thumbUrl = bestThumb,
                )
            }
            .sortedWith(compareByDescending<RankedStat> { it.playCount }.thenByDescending { it.totalHeardMs })
            .take(8)

        return ListeningStats(
            totalPlays = counted.size,
            totalHeardMs = totalHeard,
            todayHeardMs = todayHeard,
            topSongs = topSongs,
            topArtists = topArtists,
            recent = entries.take(40),
        )
    }

    @Synchronized
    fun getTrackListeningSummary(videoId: String): Pair<Int, Long> {
        var plays = 0
        var heard = 0L
        readableDatabase.rawQuery(
            "SELECT heard_ms, duration_ms FROM listening_history WHERE video_id = ?",
            arrayOf(videoId),
        ).use { c ->
            while (c.moveToNext()) {
                val h = c.getLong(0)
                val d = c.getLong(1)
                heard += h
                if (countsAsPlay(h, d)) plays++
            }
        }
        return plays to heard
    }

    @Synchronized
    fun exportHistoryForBackup(limit: Int = 2000): List<HistoryBackupRow> {
        val rows = mutableListOf<HistoryBackupRow>()
        readableDatabase.rawQuery("SELECT * FROM listening_history ORDER BY started_at_ms DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) {
                rows.add(
                    HistoryBackupRow(
                        videoId = c.getString(c.getColumnIndexOrThrow("video_id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        artists = c.getString(c.getColumnIndexOrThrow("artists")),
                        album = c.getString(c.getColumnIndexOrThrow("album")),
                        thumbUrl = c.getString(c.getColumnIndexOrThrow("thumb_url")),
                        startedAtMs = c.getLong(c.getColumnIndexOrThrow("started_at_ms")),
                        heardMs = c.getLong(c.getColumnIndexOrThrow("heard_ms")),
                        durationMs = c.getLong(c.getColumnIndexOrThrow("duration_ms")),
                        endedReason = c.getString(c.getColumnIndexOrThrow("ended_reason")),
                    )
                )
            }
        }
        return rows
    }

    @Synchronized
    fun importHistoryFromBackup(rows: List<HistoryBackupRow>): Int {
        if (rows.isEmpty()) return 0
        val existingKeys = HashSet<String>()
        readableDatabase.rawQuery("SELECT video_id, started_at_ms FROM listening_history", null).use { c ->
            while (c.moveToNext()) existingKeys.add("${c.getString(0)}@${c.getLong(1)}")
        }
        var inserted = 0
        writableDatabase.beginTransaction()
        try {
            rows.forEach { r ->
                val key = "${r.videoId}@${r.startedAtMs}"
                if (existingKeys.add(key)) {
                    val cv = ContentValues().apply {
                        put("video_id", r.videoId)
                        put("title", r.title)
                        put("artists", r.artists)
                        put("album", r.album)
                        put("thumb_url", r.thumbUrl)
                        put("started_at_ms", r.startedAtMs)
                        put("heard_ms", r.heardMs)
                        put("duration_ms", r.durationMs)
                        put("ended_reason", r.endedReason)
                    }
                    writableDatabase.insert("listening_history", null, cv)
                    inserted++
                }
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        if (inserted > 0) _historyVersion.value = System.nanoTime()
        return inserted
    }

    @Synchronized
    fun exportLyricOffsetsForBackup(): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        readableDatabase.rawQuery("SELECT video_id, offset_ms FROM lyric_offsets", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getInt(1)
        }
        return out
    }

    @Synchronized
    fun importLyricOffsetsFromBackup(offsets: Map<String, Int>) {
        if (offsets.isEmpty()) return
        writableDatabase.beginTransaction()
        try {
            offsets.forEach { (vid, off) ->
                val cv = ContentValues().apply {
                    put("video_id", vid)
                    put("offset_ms", off.coerceIn(-10_000, 10_000))
                }
                writableDatabase.insertWithOnConflict("lyric_offsets", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    @Synchronized
    fun exportOfflinePlaylistsMetaForBackup(): List<OfflinePlaylistBackupRow> {
        val out = mutableListOf<OfflinePlaylistBackupRow>()
        readableDatabase.rawQuery("SELECT playlist_id, title, subtitle, thumb_url, is_album FROM offline_playlists", null).use { c ->
            while (c.moveToNext()) {
                val pid = c.getString(0)
                val vids = mutableListOf<String>()
                readableDatabase.rawQuery("SELECT video_id FROM offline_playlist_tracks WHERE playlist_id = ? ORDER BY position ASC", arrayOf(pid)).use { tc ->
                    while (tc.moveToNext()) vids.add(tc.getString(0))
                }
                out.add(
                    OfflinePlaylistBackupRow(
                        playlistId = pid,
                        title = c.getString(1),
                        subtitle = c.getString(2).orEmpty(),
                        thumbUrl = c.getString(3),
                        isAlbum = c.getInt(4) == 1,
                        videoIds = vids,
                    )
                )
            }
        }
        return out
    }

    @Synchronized
    fun importOfflinePlaylistsMetaFromBackup(items: List<OfflinePlaylistBackupRow>) {
        items.forEach { p ->
            if (p.videoIds.isNotEmpty()) {
                saveOfflinePlaylist(p.playlistId, p.title, p.subtitle, p.thumbUrl, p.isAlbum, p.videoIds)
            }
        }
    }

    @Synchronized
    fun getMonthlyCapsules(): List<MonthlyCapsuleData> {
        val entries = readAllHistoryEntriesLocked()
        if (entries.isEmpty()) return emptyList()
        return buildMonthlyCapsulesFromEntries(entries)
    }

    private fun readAllHistoryEntriesLocked(): List<HistoryEntry> {
        val entries = mutableListOf<HistoryEntry>()
        readableDatabase.rawQuery("SELECT * FROM listening_history ORDER BY started_at_ms DESC", null).use { c ->
            while (c.moveToNext()) {
                val vid = c.getString(c.getColumnIndexOrThrow("video_id"))
                val title = c.getString(c.getColumnIndexOrThrow("title"))
                val artistsStr = c.getString(c.getColumnIndexOrThrow("artists"))
                val albumStr = c.getString(c.getColumnIndexOrThrow("album"))
                val rawThumb = c.getString(c.getColumnIndexOrThrow("thumb_url"))
                val thumbUrl = rawThumb?.takeIf { it.isNotBlank() }
                    ?: if (!vid.startsWith("local_") && vid.length == 11) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else null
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
        return entries
    }

    private fun fallbackThumbFor(track: Track): String? =
        if (track.localUri == null && !track.id.startsWith("local_") && track.id.length == 11) {
            "https://i.ytimg.com/vi/${track.id}/hqdefault.jpg"
        } else null

    @Synchronized
    fun getTasteProfile(): TasteProfile {
        val entries = mutableListOf<HistoryEntry>()
        readableDatabase.rawQuery("SELECT * FROM listening_history ORDER BY started_at_ms DESC LIMIT 300", null).use { c ->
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
        if (entries.isEmpty()) return TasteProfile()

        val now = System.currentTimeMillis()
        val weekMs = 7L * 24L * 3600L * 1000L
        val artistScores = HashMap<String, Double>()
        val trackScores = HashMap<String, Double>()
        val trackById = LinkedHashMap<String, Track>()
        val skippedIds = HashSet<String>()

        entries.forEachIndexed { idx, e ->
            trackById.putIfAbsent(e.track.id, e.track)
            val artistKey = e.track.artists.firstOrNull()?.name?.trim()?.lowercase().orEmpty()
            val recencyMul = if (now - e.startedAtMs <= weekMs) 1.5 else 1.0
            val counted = countsAsPlay(e.heardMs, e.durationMs)
            val isFastSkip = e.endedReason == "changed" &&
                e.durationMs >= 45_000L &&
                e.heardMs < min(25_000L, e.durationMs / 5L)

            if (counted) {
                trackScores[e.track.id] = (trackScores[e.track.id] ?: 0.0) + 2.5 * recencyMul
                if (artistKey.isNotBlank()) {
                    artistScores[artistKey] = (artistScores[artistKey] ?: 0.0) + 2.0 * recencyMul
                }
            } else if (isFastSkip) {
                trackScores[e.track.id] = (trackScores[e.track.id] ?: 0.0) - 3.5
                if (artistKey.isNotBlank()) {
                    artistScores[artistKey] = (artistScores[artistKey] ?: 0.0) - 1.2
                }
                if (idx < 40) skippedIds.add(e.track.id)
            }
        }

        val favorites = trackScores.entries
            .filter { it.value >= 2.0 }
            .sortedByDescending { it.value }
            .mapNotNull { trackById[it.key] }
            .take(15)

        return TasteProfile(
            artistAffinity = artistScores,
            trackAffinity = trackScores,
            skippedTrackIds = skippedIds,
            recentTrackIds = entries.map { it.track.id }.distinct().take(25).toSet(),
            favoriteTracks = favorites,
        )
    }

    companion object {
        private const val DB_NAME = "danzy_music.db"
        private const val DB_VERSION = 8
        private const val BACKUP_FILE_NAME = "dmusic_history_backup.json"
        private val exportJsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

        internal fun toExportTrack(track: Track): LocalPlaylistExportTrack = LocalPlaylistExportTrack(
            id = track.id,
            title = track.title,
            artists = track.artists.map { it.name }.filter { it.isNotBlank() },
            album = track.album?.name,
            durationSec = track.durationSec,
            thumbUrl = track.bestThumbUrl(360),
            localUri = track.localUri,
        )

        internal fun fromExportTrack(dto: LocalPlaylistExportTrack): Track = Track(
            id = dto.id,
            title = dto.title,
            artists = dto.artists.map { Link(it) },
            album = dto.album?.takeIf { it.isNotBlank() }?.let { Link(it) },
            durationSec = dto.durationSec,
            thumbs = dto.thumbUrl?.takeIf { it.isNotBlank() }?.let { listOf(Thumb(it, 360, 360)) }.orEmpty(),
            localUri = dto.localUri,
        )

        internal fun toExportPayload(record: LocalPlaylistRecord): LocalPlaylistExportPayload =
            LocalPlaylistExportPayload(
                id = record.id,
                title = record.title,
                description = record.description,
                tracks = record.tracks.map { toExportTrack(it) },
            )

        /** Exports a Local Offline Playlist as portable D'Music JSON (preserves artwork, IDs & local paths). */
        fun exportLocalPlaylistJson(record: LocalPlaylistRecord): String =
            exportJsonCodec.encodeToString(toExportPayload(record))

        /** Exports a Local Offline Playlist as universal Extended M3U8 (works in VLC, Poweramp, foobar2000 & D'Music). */
        fun exportLocalPlaylistM3u8(record: LocalPlaylistRecord, downloadsById: Map<String, DownloadedTrack> = emptyMap()): String =
            buildString {
                append("#EXTM3U\n")
                append("#PLAYLIST:${record.title.replace("\n", " ").trim()}\n")
                record.tracks.forEach { t ->
                    val dur = t.durationSec ?: -1
                    val label = if (t.artistLine.isNotBlank()) "${t.artistLine} - ${t.title}" else t.title
                    append("#EXTINF:$dur,$label\n")
                    val dl = downloadsById[t.id]
                    val target = when {
                        !t.localUri.isNullOrBlank() -> t.localUri
                        dl != null -> dl.audioPath
                        else -> "https://music.youtube.com/watch?v=${t.id}"
                    }
                    append("$target\n")
                }
            }

        /** Parses an imported `.json` OR `.m3u8` / `.m3u` playlist text back into a title + Track list. */
        fun parseImportedPlaylist(fallbackTitle: String, rawContent: String): Pair<String, List<Track>> {
            val trimmed = rawContent.trim()
            if (trimmed.startsWith("{")) {
                val payload = exportJsonCodec.decodeFromString<LocalPlaylistExportPayload>(trimmed)
                val title = payload.title.trim().ifBlank { fallbackTitle }
                return title to payload.tracks.map { fromExportTrack(it) }
            }
            // Extended M3U / M3U8 parser
            var plTitle = fallbackTitle.substringBeforeLast('.').ifBlank { "Playlist Impor" }
            var pendingTitle = ""
            var pendingArtist = ""
            var pendingDur: Int? = null
            val tracks = mutableListOf<Track>()
            val ytIdRegex = Regex("""(?:[?&]v=|youtu\.be/)([A-Za-z0-9_-]{11})""")
            trimmed.lines().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isBlank()) return@forEach
                when {
                    line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                        val name = line.substringAfter(':').trim()
                        if (name.isNotBlank()) plTitle = name
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val rest = line.substringAfter(':')
                        val durPart = rest.substringBefore(',').trim().toIntOrNull()
                        pendingDur = durPart?.takeIf { it > 0 }
                        val info = rest.substringAfter(',', "").trim()
                        if (" - " in info) {
                            pendingArtist = info.substringBefore(" - ").trim()
                            pendingTitle = info.substringAfter(" - ").trim()
                        } else {
                            pendingArtist = ""
                            pendingTitle = info
                        }
                    }
                    !line.startsWith("#") -> {
                        val ytId = ytIdRegex.find(line)?.groupValues?.get(1)
                        val track = if (ytId != null) {
                            Track(
                                id = ytId,
                                title = pendingTitle.ifBlank { "Lagu $ytId" },
                                artists = if (pendingArtist.isNotBlank()) listOf(Link(pendingArtist)) else emptyList(),
                                durationSec = pendingDur,
                                thumbs = listOf(Thumb("https://i.ytimg.com/vi/$ytId/hqdefault.jpg", 480, 360)),
                            )
                        } else {
                            val localKey = "local_${line.hashCode().toUInt().toString(16)}"
                            val fileName = line.substringAfterLast('/').substringBeforeLast('.')
                            Track(
                                id = localKey,
                                title = pendingTitle.ifBlank { fileName.ifBlank { "Audio Lokal" } },
                                artists = if (pendingArtist.isNotBlank()) listOf(Link(pendingArtist)) else emptyList(),
                                durationSec = pendingDur,
                                localUri = line,
                            )
                        }
                        tracks.add(track)
                        pendingTitle = ""
                        pendingArtist = ""
                        pendingDur = null
                    }
                }
            }
            return plTitle to tracks
        }

        private val MONTH_NAMES_ID = arrayOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember",
        )

        /**
         * Groups listening history entries into Monthly Recap Capsules (like Spotify Sound Capsule),
         * newest month first.
         */
        internal fun buildMonthlyCapsulesFromEntries(entries: List<HistoryEntry>): List<MonthlyCapsuleData> {
            val cal = Calendar.getInstance()
            val byMonth = entries.groupBy { e ->
                cal.timeInMillis = e.startedAtMs
                val y = cal.get(Calendar.YEAR)
                val m = cal.get(Calendar.MONTH) + 1
                String.format(Locale.US, "%04d-%02d", y, m)
            }
            return byMonth.entries
                .sortedByDescending { it.key }
                .mapNotNull { (key, list) ->
                    val totalHeard = list.sumOf { it.heardMs }
                    if (totalHeard < 10_000L) return@mapNotNull null
                    val counted = list.filter { countsAsPlay(it.heardMs, it.durationMs) }
                    val sourceForRanks = if (counted.isNotEmpty()) counted else list
                    val parts = key.split('-')
                    val year = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                    val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: return@mapNotNull null
                    val monthLabel = "${MONTH_NAMES_ID[month - 1]} $year"

                    val days = HashSet<Int>()
                    var morningMs = 0L
                    var afternoonMs = 0L
                    var eveningMs = 0L
                    var nightMs = 0L
                    list.forEach { e ->
                        cal.timeInMillis = e.startedAtMs
                        days.add(cal.get(Calendar.DAY_OF_MONTH))
                        val h = cal.get(Calendar.HOUR_OF_DAY)
                        when (h) {
                            in 5..10 -> morningMs += e.heardMs
                            in 11..15 -> afternoonMs += e.heardMs
                            in 16..20 -> eveningMs += e.heardMs
                            else -> nightMs += e.heardMs
                        }
                    }
                    val (vibeLabel, vibeSub) = when (maxOf(morningMs, afternoonMs, eveningMs, nightMs)) {
                        morningMs -> "Pagi Produktif" to "Kamu paling sering memutar musik di pagi hari"
                        afternoonMs -> "Siang Berenergi" to "Musik menemani aktivitas siangmu sepanjang bulan"
                        eveningMs -> "Senja Syahdu" to "Sore hingga petang jadi waktu dengar favoritmu"
                        else -> "Pendengar Malam" to "Malam hari jadi momen terbaikmu menikmati musik"
                    }

                    val topSongs = sourceForRanks.groupBy { it.track.id }.values
                        .map { grp ->
                            val sample = grp.first().track
                            val thumb = grp.firstNotNullOfOrNull { it.track.bestThumbUrl(240) }
                                ?: if (!sample.id.startsWith("local_") && sample.id.length == 11) {
                                    "https://i.ytimg.com/vi/${sample.id}/hqdefault.jpg"
                                } else null
                            RankedStat(
                                name = sample.title,
                                subtitle = sample.artistLine,
                                playCount = grp.size,
                                totalHeardMs = grp.sumOf { it.heardMs },
                                thumbUrl = thumb,
                                track = if (sample.thumbs.isEmpty() && thumb != null) sample.copy(thumbs = listOf(Thumb(thumb, 240, 240))) else sample,
                            )
                        }
                        .sortedWith(compareByDescending<RankedStat> { it.playCount }.thenByDescending { it.totalHeardMs })
                        .take(5)

                    val topArtists = sourceForRanks.groupBy { it.track.artists.firstOrNull()?.name ?: "Unknown Artist" }.values
                        .map { grp ->
                            val sample = grp.first().track
                            val thumb = grp.firstNotNullOfOrNull { it.track.bestThumbUrl(240) }
                                ?: if (!sample.id.startsWith("local_") && sample.id.length == 11) {
                                    "https://i.ytimg.com/vi/${sample.id}/hqdefault.jpg"
                                } else null
                            RankedStat(
                                name = sample.artists.firstOrNull()?.name ?: "Unknown Artist",
                                subtitle = "${grp.size}× diputar",
                                playCount = grp.size,
                                totalHeardMs = grp.sumOf { it.heardMs },
                                thumbUrl = thumb,
                            )
                        }
                        .sortedWith(compareByDescending<RankedStat> { it.playCount }.thenByDescending { it.totalHeardMs })
                        .take(5)

                    MonthlyCapsuleData(
                        yearMonthKey = key,
                        year = year,
                        month = month,
                        monthLabel = monthLabel,
                        totalPlays = counted.size.coerceAtLeast(if (totalHeard >= 30_000L) 1 else 0),
                        totalHeardMs = totalHeard,
                        uniqueSongs = list.map { it.track.id }.distinct().size,
                        uniqueArtists = list.map { it.track.artists.firstOrNull()?.name ?: "Unknown" }.distinct().size,
                        listeningDays = days.size,
                        peakVibeLabel = vibeLabel,
                        peakVibeSubtitle = vibeSub,
                        topSongs = topSongs,
                        topArtists = topArtists,
                    )
                }
        }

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

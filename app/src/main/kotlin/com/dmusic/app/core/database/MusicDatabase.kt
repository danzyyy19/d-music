package com.dmusic.app.core.database

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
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

@Serializable
private data class HistoryBackupRow(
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE downloads ADD COLUMN exported_uri TEXT") }
        }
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
        private const val DB_VERSION = 4
        private const val BACKUP_FILE_NAME = "dmusic_history_backup.json"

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

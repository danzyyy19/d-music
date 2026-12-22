package com.dmusic.app.core.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalAudioFolder(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val isVoiceOrSystem: Boolean,
)

/**
 * Scans device local music files via Android MediaStore with:
 * - Folder discovery (`discoverAudioFolders`) so users can pick exact folders to scan
 * - Automatic exclusion of WhatsApp Voice Notes, Call Recordings, Notifications, Alarms,
 *   Ringtones, and D'Music's own offline export folder when no custom folder filter is set
 */
object LocalMusicScanner {
    private val ALBUM_ART_BASE: Uri by lazy { Uri.parse("content://media/external/audio/albumart") }

    private val JUNK_FOLDER_MARKERS = listOf(
        "whatsapp voice notes",
        "whatsapp audio",
        "whatsapp/media",
        "com.whatsapp",
        "telegram audio",
        "telegram/telegram audio",
        "voice notes",
        "voicenote",
        "voice recorder",
        "sound_recorder",
        "soundrecorder",
        "call recording",
        "callrecordings",
        "call_rec",
        "recordings/call",
        "recordings/voice",
        "miui/sound_recorder",
        "/alarms",
        "alarms/",
        "/notifications",
        "notifications/",
        "/ringtones",
        "ringtones/",
        "d'music",
        "dmusic",
        "jp.naver.line",
        "viber/",
        "wechat/",
    )

    internal fun normalizeFolderPath(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val clean = raw.replace('\\', '/').trim().trim('/')
        // Strip leading /storage/emulated/0/ or /sdcard/ on API < 29 so paths look like "Music/Indie"
        val stripped = clean
            .removePrefix("storage/emulated/0/")
            .removePrefix("sdcard/")
            .trim('/')
        return stripped.ifBlank { "Penyimpanan Internal" }
    }

    internal fun isVoiceOrSystemFolder(normalizedPath: String): Boolean {
        val lower = normalizedPath.lowercase()
        if (lower.isBlank()) return false
        if (lower == "alarms" || lower == "notifications" || lower == "ringtones" || lower == "recordings" || lower == "line") return true
        // Boundary-safe LINE messenger folder check so "Music/Offline/Pop" or "Music/Online/Hits" are NEVER excluded!
        if (lower.startsWith("line/") || lower.contains("/line/")) return true
        return JUNK_FOLDER_MARKERS.any { lower.contains(it) }
    }

    private fun extractFolderFromCursor(cursor: android.database.Cursor, relCol: Int, dataCol: Int): String {
        if (relCol >= 0) {
            val rel = cursor.getString(relCol)
            if (!rel.isNullOrBlank()) return normalizeFolderPath(rel)
        }
        if (dataCol >= 0) {
            val fullPath = cursor.getString(dataCol)
            if (!fullPath.isNullOrBlank()) {
                val parent = File(fullPath).parent
                if (!parent.isNullOrBlank()) return normalizeFolderPath(parent)
            }
        }
        return "Penyimpanan Internal"
    }

    suspend fun discoverAudioFolders(context: Context): List<LocalAudioFolder> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>()
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} >= 15000"
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                null,
            )?.use { cursor ->
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                while (cursor.moveToNext()) {
                    val folder = extractFolderFromCursor(cursor, relCol, dataCol)
                    counts[folder] = (counts[folder] ?: 0) + 1
                }
            }
        }

        counts.entries
            .map { (path, count) ->
                val display = path.substringAfterLast('/').ifBlank { path }
                LocalAudioFolder(
                    path = path,
                    displayName = display,
                    trackCount = count,
                    isVoiceOrSystem = isVoiceOrSystemFolder(path),
                )
            }
            .sortedWith(
                compareBy<LocalAudioFolder> { it.isVoiceOrSystem }
                    .thenByDescending { it.trackCount }
                    .thenBy { it.path.lowercase() }
            )
    }

    suspend fun scanDeviceMusic(
        context: Context,
        allowedFolders: Set<String> = emptySet(),
    ): List<Track> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Track>()
        val normalizedAllowed = allowedFolders.map { normalizeFolderPath(it).lowercase() }.toSet()
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
        }.toTypedArray()

        val minDurationMs = if (normalizedAllowed.isNotEmpty()) 10_000 else 25_000
        val selection = if (normalizedAllowed.isNotEmpty()) {
            "${MediaStore.Audio.Media.DURATION} >= $minDurationMs"
        } else {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= $minDurationMs"
        }
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val folder = extractFolderFromCursor(cursor, relCol, dataCol)
                    if (normalizedAllowed.isNotEmpty()) {
                        if (folder.lowercase() !in normalizedAllowed) continue
                    } else {
                        if (isVoiceOrSystemFolder(folder)) continue
                    }

                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (title.isBlank()) continue
                    // Skip raw WhatsApp PTT voice note filenames even if moved
                    if (normalizedAllowed.isEmpty() && title.startsWith("PTT-", ignoreCase = true) && title.contains("-WA", ignoreCase = true)) {
                        continue
                    }

                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.equals("<unknown>", ignoreCase = true) || rawArtist.isBlank()) {
                        "Artis Lokal"
                    } else rawArtist
                    val album = cursor.getString(albumCol)?.trim()?.takeIf {
                        it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
                    }
                    val albumId = cursor.getLong(albumIdCol)
                    val durMs = cursor.getLong(durCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
                    val artUri = if (albumId > 0L) ContentUris.withAppendedId(ALBUM_ART_BASE, albumId).toString() else null

                    out.add(
                        Track(
                            id = "local_$mediaId",
                            title = title,
                            artists = listOf(Link(artist)),
                            album = album?.let { Link(it) },
                            durationSec = ((durMs + 500L) / 1000L).toInt().takeIf { it > 0 },
                            thumbs = artUri?.let { listOf(Thumb(it, 360, 360)) }.orEmpty(),
                            localUri = contentUri.toString(),
                        )
                    )
                }
            }
        }
        out
    }
}

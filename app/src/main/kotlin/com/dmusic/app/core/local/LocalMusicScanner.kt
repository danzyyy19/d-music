package com.dmusic.app.core.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device local music files via Android MediaStore (`MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`),
 * converting them into playable `Track` entries with `localUri` and embedded album artwork URIs.
 */
object LocalMusicScanner {
    private val ALBUM_ART_BASE = Uri.parse("content://media/external/audio/albumart")

    suspend fun scanDeviceMusic(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 15000"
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

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (title.isBlank()) continue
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

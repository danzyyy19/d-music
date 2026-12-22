package com.dmusic.app.core.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dmusic.app.core.database.DownloadedTrack
import com.dmusic.app.core.database.ListeningStats
import com.dmusic.app.core.database.LocalPlaylistRecord
import com.dmusic.app.core.database.OfflinePlaylistRecord
import com.dmusic.app.core.model.Track

/**
 * Browsable Android Auto & Google Assistant Media Tree Builder:
 * Exposes D'Music's Recent, Offline Downloads, Offline & Local Playlists, and Top Songs cleanly
 * to car head units and voice search with bounded LRU registry and parent-scoped queue contexts.
 */
class AndroidAutoLibraryTree {
    data class AutoTrackContext(
        val track: Track,
        val queue: List<Track>,
    )

    private val registryLock = Any()
    private val trackRegistry = object : LinkedHashMap<String, AutoTrackContext>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AutoTrackContext>?): Boolean = size > 250
    }
    private val lastSearchResults = object : LinkedHashMap<String, List<MediaItem>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<MediaItem>>?): Boolean = size > 10
    }

    fun rootItem(): MediaItem = folderItem(
        id = ROOT_ID,
        title = "D'Music",
        subtitle = "Pemutar Musik",
        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
    )

    fun rootTabs(): List<MediaItem> = listOf(
        folderItem(TAB_RECENT, "Terakhir Diputar", "Riwayat lagu terbaru", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
        folderItem(TAB_OFFLINE, "Musik Offline", "Lagu tersimpan tanpa internet", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
        folderItem(TAB_PLAYLISTS, "Playlist", "Playlist lokal & offline", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
        folderItem(TAB_TOP, "Sering Diputar", "Lagu favorit teratas Anda", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
    )

    fun childrenFor(
        parentId: String,
        stats: ListeningStats,
        downloads: List<DownloadedTrack>,
        offlinePlaylists: List<OfflinePlaylistRecord>,
        localPlaylists: List<LocalPlaylistRecord> = emptyList(),
    ): List<MediaItem> = when {
        parentId == ROOT_ID -> rootTabs()
        parentId == TAB_RECENT -> {
            val tracks = stats.recent.map { it.track }.distinctBy { it.id }.take(40)
            tracks.map { t -> playableItem(t, tracks, parentId) }
        }
        parentId == TAB_OFFLINE -> {
            val tracks = downloads.map { it.track }
            tracks.map { t -> playableItem(t, tracks, parentId) }
        }
        parentId == TAB_TOP -> {
            val tracks = stats.topSongs.mapNotNull { it.track }.distinctBy { it.id }
            tracks.map { t -> playableItem(t, tracks, parentId) }
        }
        parentId == TAB_PLAYLISTS -> {
            buildList {
                if (downloads.isNotEmpty()) {
                    add(
                        folderItem(
                            id = "${PLAYLIST_PREFIX}all",
                            title = "Semua Lagu Offline",
                            subtitle = "${downloads.size} lagu",
                            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                            artUrl = downloads.firstOrNull()?.track?.bestThumbUrl(300),
                        )
                    )
                }
                localPlaylists.forEach { pl ->
                    add(
                        folderItem(
                            id = "${LOCAL_PLAYLIST_PREFIX}${pl.id}",
                            title = pl.title,
                            subtitle = "${pl.tracks.size} lagu · Lokal",
                            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                            artUrl = pl.thumbUrl,
                        )
                    )
                }
                offlinePlaylists.forEach { pl ->
                    add(
                        folderItem(
                            id = "$PLAYLIST_PREFIX${pl.id}",
                            title = pl.title,
                            subtitle = "${pl.tracks.size} lagu",
                            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                            artUrl = pl.thumbUrl ?: pl.tracks.firstOrNull()?.track?.bestThumbUrl(300),
                        )
                    )
                }
            }
        }
        parentId.startsWith(LOCAL_PLAYLIST_PREFIX) -> {
            val plId = parentId.removePrefix(LOCAL_PLAYLIST_PREFIX)
            val tracks = localPlaylists.firstOrNull { it.id == plId }?.tracks.orEmpty()
            tracks.map { t -> playableItem(t, tracks, parentId) }
        }
        parentId.startsWith(PLAYLIST_PREFIX) -> {
            val plId = parentId.removePrefix(PLAYLIST_PREFIX)
            val tracks = if (plId == "all") {
                downloads.map { it.track }
            } else {
                offlinePlaylists.firstOrNull { it.id == plId }?.tracks?.map { it.track }.orEmpty()
            }
            tracks.map { t -> playableItem(t, tracks, parentId) }
        }
        else -> emptyList()
    }

    fun registerSearchResults(query: String, tracks: List<Track>): List<MediaItem> {
        val key = query.trim().lowercase()
        val items = tracks.map { t -> playableItem(t, tracks, "search:$key") }
        synchronized(registryLock) { lastSearchResults[key] = items }
        return items
    }

    fun getSearchResults(query: String): List<MediaItem> =
        synchronized(registryLock) { lastSearchResults[query.trim().lowercase()].orEmpty() }

    fun lookupTrackContext(mediaId: String): AutoTrackContext? = synchronized(registryLock) {
        val cleanId = mediaId.removePrefix(TRACK_PREFIX)
        trackRegistry[cleanId]
            ?: trackRegistry[mediaId]
            ?: trackRegistry[cleanId.substringAfterLast(':')]
    }

    fun playableItem(track: Track, contextQueue: List<Track>, parentScope: String = "default"): MediaItem {
        val scopedKey = "$parentScope:${track.id}"
        synchronized(registryLock) {
            trackRegistry[scopedKey] = AutoTrackContext(track = track, queue = contextQueue)
            trackRegistry[track.id] = AutoTrackContext(track = track, queue = contextQueue)
        }
        val meta = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artistLine)
            .setAlbumTitle(track.album?.name)
            .setArtworkUri(track.bestThumbUrl(300)?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder()
            .setMediaId("$TRACK_PREFIX$scopedKey")
            .setMediaMetadata(meta)
            .build()
    }

    private fun folderItem(
        id: String,
        title: String,
        subtitle: String,
        mediaType: Int,
        artUrl: String? = null,
    ): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtworkUri(artUrl?.let(Uri::parse))
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(meta)
            .build()
    }

    companion object {
        const val ROOT_ID = "dmusic_root"
        const val TAB_RECENT = "auto_recent"
        const val TAB_OFFLINE = "auto_offline"
        const val TAB_PLAYLISTS = "auto_playlists"
        const val TAB_TOP = "auto_top"
        const val PLAYLIST_PREFIX = "auto_pl:"
        const val LOCAL_PLAYLIST_PREFIX = "auto_local_pl:"
        const val TRACK_PREFIX = "auto_track:"

        fun <T> paginate(list: List<T>, page: Int, pageSize: Int): List<T> {
            if (list.isEmpty() || page < 0 || pageSize <= 0) return emptyList()
            val from = page * pageSize
            if (from >= list.size) return emptyList()
            return list.subList(from, minOf(from + pageSize, list.size))
        }
    }
}

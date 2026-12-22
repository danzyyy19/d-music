package com.dmusic.app.core.downloads

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.database.DownloadedTrack
import com.dmusic.app.core.database.OfflinePlaylistRecord
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.lyrics.LyricsParser
import com.dmusic.app.core.lyrics.LyricsRepository
import com.dmusic.app.core.model.AudioCodec
import com.dmusic.app.core.model.CollectionDetail
import com.dmusic.app.core.model.LyricProvider
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.model.StreamWant
import com.dmusic.app.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class DownloadTaskState(
    val videoId: String,
    val title: String,
    val progress: Float = 0f,
    val failed: Boolean = false,
    val error: String? = null,
)

/**
 * Complete Offline Music & Karaoke Lyrics Manager for D'Music:
 * - Downloads YouTube's original AAC (.m4a) or Opus (.opus) audio without re-encoding
 * - Saves local cover art (.jpg), standard .lrc sidecar, AND full word-synced karaoke .lyrics.json
 *   (including word parts, Romanji, and Translation for 100% offline karaoke!)
 * - Exports clean audio copies to Music/D'Music via MediaStore
 * - Supports syncing offline lyrics for existing downloads, dismissing failed tasks, & bulk clear
 */
class OfflineDownloadManager(
    private val context: Context,
    private val http: OkHttpClient,
    private val ytm: MusicRepository,
    private val lyricsRepo: LyricsRepository,
    private val db: MusicDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadSemaphore = Semaphore(permits = 3)
    private val dir = File(context.filesDir, "downloads").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _downloads = MutableStateFlow<List<DownloadedTrack>>(emptyList())
    val downloads: StateFlow<List<DownloadedTrack>> = _downloads.asStateFlow()

    private val _offlinePlaylists = MutableStateFlow<List<OfflinePlaylistRecord>>(emptyList())
    val offlinePlaylists: StateFlow<List<OfflinePlaylistRecord>> = _offlinePlaylists.asStateFlow()

    private val _activeTasks = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val activeTasks: StateFlow<Map<String, DownloadTaskState>> = _activeTasks.asStateFlow()

    private val _syncingLyrics = MutableStateFlow(false)
    val syncingLyrics: StateFlow<Boolean> = _syncingLyrics.asStateFlow()

    private val _events = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 12)
    val events: SharedFlow<Pair<String, Boolean>> = _events.asSharedFlow()

    init {
        scope.launch {
            runCatching { refreshDownloadStates() }
        }
    }

    private fun refreshDownloadStates() {
        _downloads.value = db.listDownloads()
        _offlinePlaylists.value = db.listOfflinePlaylists()
    }

    fun registerOfflinePlaylist(collection: CollectionDetail) {
        if (collection.tracks.isEmpty()) return
        scope.launch {
            db.saveOfflinePlaylist(
                playlistId = collection.id,
                title = collection.title,
                subtitle = collection.subtitle,
                thumbUrl = collection.bestThumbUrl(360),
                isAlbum = collection.isAlbum,
                videoIds = collection.tracks.map { it.id },
            )
            _offlinePlaylists.value = db.listOfflinePlaylists()
        }
    }

    fun deleteOfflinePlaylist(playlistId: String) {
        scope.launch {
            db.deleteOfflinePlaylist(playlistId)
            _offlinePlaylists.value = db.listOfflinePlaylists()
            _events.tryEmit("Daftar playlist offline dihapus" to false)
        }
    }

    fun isDownloaded(videoId: String): Boolean =
        _downloads.value.any { it.track.id == videoId && File(it.audioPath).exists() }

    fun getDownloadedFile(videoId: String): DownloadedTrack? =
        db.getDownload(videoId)?.takeIf { File(it.audioPath).exists() }

    fun hasOfflineLyrics(videoId: String): Boolean =
        File(dir, "$videoId.lyrics.json").exists() || File(dir, "$videoId.lrc").exists()

    fun loadOfflineLyrics(videoId: String, durationMs: Int = 0): LyricsData? {
        val richFile = File(dir, "$videoId.lyrics.json")
        if (richFile.exists()) {
            val decoded = runCatching { json.decodeFromString<LyricsData>(richFile.readText()) }.getOrNull()
            if (decoded != null && decoded.lines.isNotEmpty()) return decoded
        }
        val lrcFile = File(dir, "$videoId.lrc")
        if (lrcFile.exists()) {
            val raw = runCatching { lrcFile.readText() }.getOrNull()
            if (!raw.isNullOrBlank()) {
                return LyricsParser.buildLyricsData(
                    LyricProvider.LrclibSynced,
                    LyricsParser.parseLrc(raw, durationMs),
                )
            }
        }
        return null
    }

    fun saveOfflineLyrics(videoId: String, lyrics: LyricsData) {
        if (!isDownloaded(videoId)) return
        scope.launch {
            runCatching {
                val jsonFile = File(dir, "$videoId.lyrics.json")
                jsonFile.writeText(json.encodeToString(LyricsData.serializer(), lyrics))
                val lrcText = exportToLrc(lyrics)
                val lrcFile = if (lrcText.isNotBlank()) File(dir, "$videoId.lrc").apply { writeText(lrcText) } else null
                db.getDownload(videoId)?.let { cur ->
                    db.upsertDownload(cur.copy(lyricsPath = jsonFile.absolutePath.takeIf { jsonFile.exists() } ?: lrcFile?.absolutePath))
                    _downloads.value = db.listDownloads()
                }
            }
        }
    }

    fun syncMissingOfflineLyrics(
        targetLang: String = "id",
        wantRomanization: Boolean = true,
        wantTranslation: Boolean = true,
        onlyVideoId: String? = null,
    ) {
        if (_syncingLyrics.value) return
        _syncingLyrics.value = true
        scope.launch {
            try {
                val targets = if (onlyVideoId != null) {
                    _downloads.value.filter { it.track.id == onlyVideoId }
                } else {
                    _downloads.value.filter { !hasOfflineLyrics(it.track.id) }
                }
                if (targets.isEmpty()) {
                    _events.tryEmit("Semua lagu offline sudah punya lirik tersimpan" to false)
                    return@launch
                }
                var syncedCount = 0
                for (item in targets) {
                    runCatching {
                        val durMs = (item.track.durationSec ?: 0) * 1000
                        val bundle = lyricsRepo.fetchAll(item.track, durMs)
                        val best = bundle.sources.firstOrNull() ?: return@runCatching
                        val enriched = lyricsRepo.enrichWithExtras(
                            lyrics = best,
                            wantRomanization = wantRomanization,
                            wantTranslation = wantTranslation,
                            targetLang = targetLang,
                        )
                        val jsonFile = File(dir, "${item.track.id}.lyrics.json")
                        jsonFile.writeText(json.encodeToString(LyricsData.serializer(), enriched))
                        val lrcText = exportToLrc(enriched)
                        if (lrcText.isNotBlank()) {
                            File(dir, "${item.track.id}.lrc").writeText(lrcText)
                        }
                        db.upsertDownload(item.copy(lyricsPath = jsonFile.absolutePath))
                        syncedCount++
                    }
                }
                _downloads.value = db.listDownloads()
                if (syncedCount > 0) {
                    _events.tryEmit("Lirik offline disinkronkan ($syncedCount/${targets.size} lagu)" to false)
                } else {
                    _events.tryEmit("Tidak ada lirik baru yang ditemukan saat ini" to true)
                }
            } finally {
                _syncingLyrics.value = false
            }
        }
    }

    fun downloadTrack(
        track: Track,
        preferOpus: Boolean = false,
        exportToMusicFolder: Boolean = true,
        customFolderUri: String = "",
        folderLabel: String = "Music/D'Music",
        wantRomanization: Boolean = true,
        wantTranslation: Boolean = false,
        translationTargetLang: String = "id",
    ) {
        if (_activeTasks.value[track.id]?.failed == false) return
        _activeTasks.update { it + (track.id to DownloadTaskState(track.id, track.title, 0f)) }
        _events.tryEmit("Mengunduh ${track.title}..." to false)

        scope.launch {
            downloadSemaphore.withPermit {
                runCatching {
                    val want = if (preferOpus) StreamWant.Opus else StreamWant.Aac
                    val stream = ytm.resolveStream(track.id, highQualityPremium = true, want = want, allowHls = false)
                    if (stream.isHls) error("Format HLS tidak didukung untuk unduhan offline")
                    val ext = if (stream.codec == AudioCodec.Opus) "opus" else "m4a"
                    val safeName = sanitizeFilename("${track.artistLine} - ${track.title}")
                    val audioFile = File(dir, "${track.id}.$ext")

                    // Remove any previous format file or prior export if re-downloading in a different format
                    db.getDownload(track.id)?.let { prev ->
                        if (prev.audioPath != audioFile.absolutePath) {
                            runCatching { File(prev.audioPath).delete() }
                        }
                        runCatching { deleteExportedPublicFile(prev, customFolderUri) }
                    }

                    downloadBinary(stream.url, stream.userAgent, audioFile, stream.sizeBytes) { frac ->
                        _activeTasks.update { map ->
                            val cur = map[track.id] ?: return@update map
                            map + (track.id to cur.copy(progress = frac))
                        }
                    }

                    // Save cover art locally
                    val thumbFile = track.bestThumbUrl(544)?.let { url ->
                        val f = File(dir, "${track.id}.jpg")
                        runCatching { downloadBinary(url, stream.userAgent, f, 0L) {} }.getOrNull()
                        f.takeIf { it.exists() }
                    }

                    // Save full rich offline karaoke lyrics (.lyrics.json + .lrc sidecar)
                    val lyricsPath = runCatching {
                        val bundle = lyricsRepo.fetchAll(track, stream.durationMs.toInt())
                        val best = bundle.sources.firstOrNull() ?: return@runCatching null
                        val enriched = lyricsRepo.enrichWithExtras(
                            lyrics = best,
                            wantRomanization = wantRomanization,
                            wantTranslation = wantTranslation,
                            targetLang = translationTargetLang,
                        )
                        val jsonFile = File(dir, "${track.id}.lyrics.json").apply {
                            writeText(json.encodeToString(LyricsData.serializer(), enriched))
                        }
                        val lrcText = exportToLrc(enriched)
                        if (lrcText.isNotBlank()) {
                            File(dir, "${track.id}.lrc").writeText(lrcText)
                        }
                        jsonFile.absolutePath
                    }.getOrNull()

                    var exportedUri: String? = null
                    var actualFolderLabel = folderLabel
                    if (exportToMusicFolder) {
                        if (customFolderUri.isNotBlank()) {
                            exportedUri = runCatching { exportToSafFolder(audioFile, customFolderUri, "$safeName.$ext", ext) }.getOrNull()
                        }
                        if (exportedUri == null) {
                            exportedUri = runCatching { exportToPublicMusic(audioFile, "$safeName.$ext", ext) }.getOrNull()
                            if (exportedUri != null) actualFolderLabel = "Music/D'Music"
                        }
                    }

                    val kbps = ((stream.bitrateBps ?: 128_000L) / 1000L).toInt()
                    val item = DownloadedTrack(
                        track = track,
                        audioPath = audioFile.absolutePath,
                        thumbPath = thumbFile?.absolutePath,
                        lyricsPath = lyricsPath,
                        exportedUri = exportedUri,
                        format = ext.uppercase(),
                        bitrateKbps = kbps,
                        sizeBytes = audioFile.length(),
                        downloadedAtMs = System.currentTimeMillis(),
                    )
                    db.upsertDownload(item)
                    refreshDownloadStates()
                    _activeTasks.update { it - track.id }
                    _events.tryEmit("Berhasil mengunduh ${track.title} ($actualFolderLabel)" to false)
                }.onFailure { err ->
                    _activeTasks.update { map ->
                        map + (track.id to DownloadTaskState(track.id, track.title, 0f, failed = true, error = err.message))
                    }
                    _events.tryEmit("Gagal mengunduh ${track.title}" to true)
                }
            }
        }
    }

    fun dismissTask(videoId: String) {
        _activeTasks.update { it - videoId }
    }

    fun deleteDownload(videoId: String, customFolderUri: String = "") {
        scope.launch {
            db.getDownload(videoId)?.let { item ->
                File(item.audioPath).delete()
                item.thumbPath?.let { File(it).delete() }
                item.lyricsPath?.let { File(it).delete() }
                deleteExportedPublicFile(item, customFolderUri)
            }
            File(dir, "$videoId.lyrics.json").delete()
            File(dir, "$videoId.lrc").delete()
            db.deleteDownload(videoId)
            refreshDownloadStates()
            _events.tryEmit("Lagu & file unduhan dihapus" to false)
        }
    }

    fun deleteAllDownloads(customFolderUri: String = "") {
        scope.launch {
            val all = db.listDownloads()
            all.forEach { item ->
                File(item.audioPath).delete()
                item.thumbPath?.let { File(it).delete() }
                item.lyricsPath?.let { File(it).delete() }
                deleteExportedPublicFile(item, customFolderUri)
                File(dir, "${item.track.id}.lyrics.json").delete()
                File(dir, "${item.track.id}.lrc").delete()
                db.deleteDownload(item.track.id)
            }
            refreshDownloadStates()
            _events.tryEmit("Semua lagu & file unduhan dihapus" to false)
        }
    }

    private fun deleteExportedPublicFile(item: DownloadedTrack, customFolderUri: String) {
        val resolver = context.contentResolver
        var deleted = false

        // 1. Delete exact saved exportedUri (SAF document URI, MediaStore URI, or direct path)
        item.exportedUri?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.startsWith("content://")) {
                val uri = Uri.parse(raw)
                deleted = runCatching {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentsContract.deleteDocument(resolver, uri)
                    } else {
                        resolver.delete(uri, null, null) > 0
                    }
                }.getOrDefault(false)
            } else {
                deleted = runCatching { File(raw).delete() }.getOrDefault(false)
            }
        }
        if (deleted) return

        // 2. Fallback for older downloads (before exportedUri was saved): match exact filename in folder!
        val ext = item.format.lowercase().ifBlank { "m4a" }
        val displayName = "${sanitizeFilename("${item.track.artistLine} - ${item.track.title}")}.$ext"

        // 2a. Check custom SAF folder if configured
        if (customFolderUri.isNotBlank()) {
            runCatching {
                val treeUri = Uri.parse(customFolderUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri),
                )
                resolver.query(
                    childrenUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(1)
                        if (name.equals(displayName, ignoreCase = true)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
                            DocumentsContract.deleteDocument(resolver, docUri)
                            deleted = true
                        }
                    }
                }
            }
        }

        // 2b. Check public Music/D'Music via MediaStore (API 29+)
        if (!deleted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                resolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.RELATIVE_PATH),
                    "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
                    arrayOf(displayName),
                    null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val rel = c.getString(1).orEmpty()
                        if (rel.contains("D'Music", ignoreCase = true) || rel.contains("DMusic", ignoreCase = true)) {
                            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
                            if (resolver.delete(uri, null, null) > 0) deleted = true
                        }
                    }
                }
            }
        }

        // 2c. Direct filesystem fallback (API 26–28)
        if (!deleted) {
            runCatching {
                val f = File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "D'Music"), displayName)
                if (f.exists()) f.delete()
            }
        }
    }

    private suspend fun downloadBinary(
        url: String,
        ua: String,
        target: File,
        expectedBytes: Long,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val tmp = File(target.parentFile, "${target.name}.part")
        try {
            if (com.dmusic.app.core.player.ChunkedStreamDataSource.isChunkableGoogleVideo(url)) {
                // Bounded 512 KB &range= chunks bypass YouTube's open-ended throttle & prevent readTimeout cutoffs!
                val cleanBase = com.dmusic.app.core.player.ChunkedStreamDataSource.stripRangeParam(url)
                val total = com.dmusic.app.core.player.ChunkedStreamDataSource.extractContentLength(cleanBase)
                    ?: expectedBytes.takeIf { it > 0L }
                    ?: -1L
                var activeUrl = cleanBase
                var pos = 0L
                FileOutputStream(tmp).use { output ->
                    while (true) {
                        if (total > 0L && pos >= total) break
                        val chunkSize = 512L * 1024L
                        val end = if (total > 0L) minOf(pos + chunkSize - 1L, total - 1L) else pos + chunkSize - 1L
                        var chunkBytes: ByteArray? = null
                        for (attempt in 0 until 3) {
                            val ranged = com.dmusic.app.core.player.ChunkedStreamDataSource.buildRangeUrl(activeUrl, pos, end)
                            val req = Request.Builder().url(ranged).header("User-Agent", ua).get().build()
                            val res = runCatching {
                                http.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                                    resp.body?.bytes() ?: ByteArray(0)
                                }
                            }
                            if (res.isSuccess) {
                                chunkBytes = res.getOrThrow()
                                break
                            }
                            if (attempt == 0) {
                                com.dmusic.app.core.player.ChunkedStreamDataSource.secondHost(activeUrl)?.let { activeUrl = it }
                            }
                            if (attempt < 2) {
                                kotlinx.coroutines.delay(if (attempt == 0) 250L else 650L)
                            } else {
                                throw res.exceptionOrNull() ?: IllegalStateException("Gagal mengunduh segmen audio")
                            }
                        }
                        val data = chunkBytes ?: ByteArray(0)
                        if (data.isEmpty()) break
                        output.write(data)
                        pos += data.size
                        if (total > 0L) onProgress((pos.toFloat() / total).coerceIn(0f, 1f))
                        if (data.size < chunkSize && total <= 0L) break
                    }
                }
            } else {
                val req = Request.Builder().url(url).header("User-Agent", ua).get().build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} downloading file")
                    val body = resp.body ?: error("Empty download body")
                    val total = body.contentLength().takeIf { it > 0 } ?: expectedBytes
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var readTotal = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                output.write(buf, 0, n)
                                readTotal += n
                                if (total > 0) onProgress((readTotal.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            onProgress(1f)
        } catch (e: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            throw e
        }
    }

    private fun exportToSafFolder(source: File, treeUriString: String, displayName: String, ext: String): String? {
        val treeUri = Uri.parse(treeUriString)
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val mime = if (ext == "opus") "audio/ogg" else "audio/mp4"
        val createdUri = DocumentsContract.createDocument(context.contentResolver, parentDocUri, mime, displayName)
            ?: return null
        context.contentResolver.openOutputStream(createdUri)?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        } ?: return null
        return createdUri.toString()
    }

    private fun exportToPublicMusic(source: File, displayName: String, ext: String): String? {
        val mime = if (ext == "opus") "audio/ogg" else "audio/mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/D'Music")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
                    ?: error("OutputStream null")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return uri.toString()
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "D'Music").apply { mkdirs() }
            val dest = File(pubDir, displayName)
            source.copyTo(dest, overwrite = true)
            return dest.absolutePath
        }
    }

    internal fun exportToLrc(lyrics: LyricsData): String = buildString {
        lyrics.lines.filter { !it.isInstrumental && it.text.isNotBlank() }.forEach { line ->
            val min = line.startMs / 60_000
            val sec = (line.startMs % 60_000) / 1000
            val cs = (line.startMs % 1000) / 10
            append("[%02d:%02d.%02d]%s\n".format(min, sec, cs, line.text))
        }
    }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("""[\\/:*?"<>|]"""), "_").take(80).ifBlank { "track" }
}

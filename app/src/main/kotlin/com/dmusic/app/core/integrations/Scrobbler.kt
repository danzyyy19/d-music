package com.dmusic.app.core.integrations

import com.dmusic.app.core.model.Track
import com.dmusic.app.core.vault.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.TreeMap

/**
 * ListenBrainz (`api.listenbrainz.org` or self-hosted) and Last.fm (`ws.audioscrobbler.com/2.0/`)
 * scrobblers ported from ytm-rs's `src/listenbrainz.rs` and `src/lastfm.rs`.
 */
class Scrobbler(private val http: OkHttpClient) {

    suspend fun updateNowPlaying(track: Track, settings: UserSettings) = withContext(Dispatchers.IO) {
        if (settings.listenBrainzToken.isNotBlank()) {
            runCatching { submitListenBrainz(track, settings, listenType = "playing_now", listenedAtSec = null) }
        }
        if (settings.lastFmSessionKey.isNotBlank() && settings.lastFmApiKey.isNotBlank() && settings.lastFmApiSecret.isNotBlank()) {
            runCatching { submitLastFm(track, settings, method = "track.updateNowPlaying", timestampSec = null) }
        }
    }

    suspend fun scrobble(track: Track, startedAtSec: Long, settings: UserSettings) = withContext(Dispatchers.IO) {
        if (settings.listenBrainzToken.isNotBlank()) {
            runCatching { submitListenBrainz(track, settings, listenType = "single", listenedAtSec = startedAtSec) }
        }
        if (settings.lastFmSessionKey.isNotBlank() && settings.lastFmApiKey.isNotBlank() && settings.lastFmApiSecret.isNotBlank()) {
            runCatching { submitLastFm(track, settings, method = "track.scrobble", timestampSec = startedAtSec) }
        }
    }

    private fun submitListenBrainz(
        track: Track,
        settings: UserSettings,
        listenType: String,
        listenedAtSec: Long?,
    ) {
        val base = settings.listenBrainzServer.trimEnd('/').ifBlank { "https://api.listenbrainz.org" }
        val payload = buildJsonObject {
            put("listen_type", listenType)
            put("payload", buildJsonArray {
                add(buildJsonObject {
                    if (listenedAtSec != null) put("listened_at", listenedAtSec)
                    put("track_metadata", buildJsonObject {
                        put("artist_name", track.artistLine)
                        put("track_name", track.title)
                        track.album?.name?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                        put("additional_info", buildJsonObject {
                            put("media_player", "D'Music")
                            put("submission_client", "D'Music Android")
                            if (track.localUri == null && track.id.length == 11) {
                                put("origin_url", "https://music.youtube.com/watch?v=${track.id}")
                            }
                            track.durationSec?.let { put("duration_ms", it * 1000) }
                        })
                    })
                })
            })
        }
        val req = Request.Builder()
            .url("$base/1/submit-listens")
            .header("Authorization", "Token ${settings.listenBrainzToken}")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().close()
    }

    private fun submitLastFm(
        track: Track,
        settings: UserSettings,
        method: String,
        timestampSec: Long?,
    ) {
        val params = TreeMap<String, String>()
        params["method"] = method
        params["api_key"] = settings.lastFmApiKey
        params["sk"] = settings.lastFmSessionKey
        params["artist"] = track.artists.firstOrNull()?.name ?: track.artistLine
        params["track"] = track.title
        track.album?.name?.takeIf { it.isNotBlank() }?.let { params["album"] = it }
        track.durationSec?.let { params["duration"] = it.toString() }
        if (timestampSec != null) params["timestamp"] = timestampSec.toString()

        val sigInput = buildString {
            params.forEach { (k, v) -> append(k).append(v) }
            append(settings.lastFmApiSecret)
        }
        val apiSig = MessageDigest.getInstance("MD5")
            .digest(sigInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
            add("api_sig", apiSig)
            add("format", "json")
        }.build()

        val req = Request.Builder()
            .url("https://ws.audioscrobbler.com/2.0/")
            .post(form)
            .build()
        http.newCall(req).execute().close()
    }
}

package com.dmusic.app.core.lyrics

import android.util.Log
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.executeCancellable
import com.dmusic.app.core.model.LyricProvider
import com.dmusic.app.core.model.LyricsBundle
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.UnisonCredit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Fast, resilient multi-provider synced karaoke lyrics + 1-to-1 aligned romanization & translation client:
 * - Streams Better Lyrics SSE incrementally (never hangs waiting for EOF!)
 * - Queries Better Lyrics, Unison, LRCLib (with ASCII-folded + relaxed-duration fallback), and YouTube Music in parallel
 * - Uses Form POST for Google Translate / Romanization (eliminates URL truncation & 400 errors!) with concurrent chunking
 */
class LyricsRepository(
    private val http: OkHttpClient,
    private val ytm: MusicRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = http.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()
    private val memCache = ConcurrentHashMap<String, List<LyricsData>>()
    private val romanCache = ConcurrentHashMap<String, String>()
    private val transCache = ConcurrentHashMap<String, String>()

    // Circuit-breakers so down/rate-limited translation APIs (e.g. Unison 503 or Google 429)
    // NEVER pile up zombie requests or stall the app during long listening sessions!
    @Volatile private var unisonBackoffUntilMs: Long = 0L
    @Volatile private var googleBackoffUntilMs: Long = 0L
    @Volatile private var myMemoryBackoffUntilMs: Long = 0L

    private fun trimCachesIfNeeded() {
        if (memCache.size > 60) memCache.clear()
        if (romanCache.size > 1500) romanCache.clear()
        if (transCache.size > 1500) transCache.clear()
    }

    suspend fun fetchAll(track: Track, durationMs: Int): LyricsBundle = coroutineScope {
        memCache[track.id]?.let { cached ->
            return@coroutineScope LyricsBundle(sources = cached, loading = false)
        }
        val durSec = (durationMs / 1000).takeIf { it > 0 } ?: track.durationSec ?: 0
        val effectiveMs = if (durationMs > 0) durationMs else durSec * 1000

        // Bounded per-provider timeouts so one slow server NEVER stalls lyrics!
        val betterDeferred = async {
            withTimeoutOrNull(5_500L) {
                runCatching { fetchBetterLyricsProxy(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val unisonDeferred = async {
            withTimeoutOrNull(4_500L) {
                runCatching { fetchUnison(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val lrclibDeferred = async {
            withTimeoutOrNull(5_500L) {
                runCatching { fetchLrclib(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val ytmDeferred = async {
            withTimeoutOrNull(5_000L) {
                runCatching {
                    val plain = ytm.youtubePlainLyrics(track.id) ?: return@runCatching null
                    LyricsParser.buildLyricsData(LyricProvider.YoutubePlain, LyricsParser.parsePlain(plain))
                }.getOrNull()
            }
        }

        val combined = buildList {
            addAll(betterDeferred.await())
            addAll(unisonDeferred.await())
            addAll(lrclibDeferred.await())
            ytmDeferred.await()?.let(::add)
        }.distinctBy { it.provider }.sortedBy { it.provider.ordinal }

        if (combined.isNotEmpty()) {
            trimCachesIfNeeded()
            memCache[track.id] = combined
        }
        LyricsBundle(sources = combined, loading = false)
    }

    suspend fun enrichWithExtras(
        lyrics: LyricsData,
        wantRomanization: Boolean,
        wantTranslation: Boolean,
        targetLang: String,
    ): LyricsData = withContext(Dispatchers.IO) {
        if (!wantRomanization && !wantTranslation) {
            return@withContext lyrics.copy(lines = lyrics.lines.map { it.copy(romanization = null, translation = null) })
        }
        val sungTexts = lyrics.lines
            .filter { !it.isInstrumental && it.text.isNotBlank() && it.text.trim() != "♪" }
            .map { it.text.trim() }
            .distinct()
        if (sungTexts.isEmpty()) return@withContext lyrics

        val romanMap = HashMap<String, String>()
        val transMap = HashMap<String, String>()

        // Populate from memory cache first
        for (line in sungTexts) {
            if (wantRomanization && hasNonLatin(line)) {
                romanCache[line]?.let { romanMap[line] = it }
            }
            if (wantTranslation) {
                transCache["${targetLang}_$line"]?.let { transMap[line] = it }
            }
        }

        // 1. Try Unison /translate FIRST using exact ytm-rs schema (`lines`, `to`, optional `from`)!
        //    Skip temporarily for 45s if Unison just returned 502/503 so we never spam a down server.
        val needUnison = sungTexts.any { (wantRomanization && hasNonLatin(it) && it !in romanMap) || (wantTranslation && it !in transMap) }
        val nowMs = System.currentTimeMillis()
        if (needUnison && nowMs >= unisonBackoffUntilMs) {
            try {
                currentCoroutineContext().ensureActive()
                val payload = buildJsonObject {
                    put("lines", buildJsonArray { sungTexts.forEach { add(JsonPrimitive(it)) } })
                    put("to", targetLang)
                    lyrics.language?.takeIf { it.isNotBlank() }?.let { put("from", it) }
                }
                val req = Request.Builder()
                    .url("https://unison.betterlyrics.org/translate")
                    .header("User-Agent", USER_AGENT)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.executeCancellable(req).use { resp ->
                    if (resp.isSuccessful) {
                        val arr = json.parseToJsonElement(resp.body?.string().orEmpty())
                            .jsonObject["lines"]?.jsonArray ?: JsonArray(emptyList())
                        if (arr.size == sungTexts.size) {
                            arr.forEachIndexed { i, elem ->
                                val src = sungTexts[i]
                                val o = elem.jsonObject
                                val needsTrans = o["needsTranslation"]?.jsonPrimitive?.contentOrNull != "false"
                                if (wantTranslation && needsTrans) {
                                    val t = o["translation"]?.jsonPrimitive?.contentOrNull?.trim()
                                    if (!t.isNullOrBlank() && !t.equals(src, true)) {
                                        transMap[src] = t
                                        transCache["${targetLang}_$src"] = t
                                    }
                                }
                                if (wantRomanization && hasNonLatin(src)) {
                                    val r = o["romanization"]?.jsonPrimitive?.contentOrNull?.trim()
                                    if (!r.isNullOrBlank() && !r.equals(src, true)) {
                                        romanMap[src] = r
                                        romanCache[src] = r
                                    }
                                }
                            }
                        }
                    } else {
                        if (resp.code >= 500 || resp.code == 429) {
                            unisonBackoffUntilMs = System.currentTimeMillis() + 45_000L
                        }
                        runCatching { Log.w("DMusicLyrics", "Unison /translate HTTP ${resp.code}") }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                unisonBackoffUntilMs = System.currentTimeMillis() + 30_000L
                runCatching { Log.w("DMusicLyrics", "Unison /translate failed: ${e.message}") }
            }
        }

        // 2. Missing Romanization: single-batch numeric separator (`0000`) with hard 6s cap
        val missingRoman = if (wantRomanization) sungTexts.filter { hasNonLatin(it) && it !in romanMap } else emptyList()
        if (missingRoman.isNotEmpty() && System.currentTimeMillis() >= googleBackoffUntilMs) {
            currentCoroutineContext().ensureActive()
            val langHint = detectRomanizationLang(lyrics.language, missingRoman)
            val resolved = withTimeoutOrNull(6_000L) {
                batchGoogleRomanize(missingRoman, langHint)
            }.orEmpty()
            resolved.forEach { (src, rom) ->
                if (rom.isNotBlank() && !rom.equals(src, true)) {
                    romanMap[src] = rom
                    romanCache[src] = rom
                }
            }
        }

        // 3. Missing Translation: skip if lyrics are already in target language; bounded 7s total budget!
        val alreadyTargetLang = sameLanguage(lyrics.language, targetLang) ||
            (lyrics.language.isNullOrBlank() && sameLanguage(detectDominantLanguage(sungTexts), targetLang))
        val missingTrans = if (wantTranslation && !alreadyTargetLang) {
            sungTexts.filter { it !in transMap }
        } else emptyList()
        if (missingTrans.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val resolved = withTimeoutOrNull(7_000L) {
                batchGoogleTranslate(missingTrans, targetLang, lyrics.language)
            }.orEmpty()
            resolved.forEach { (src, tr) ->
                if (tr.isNotBlank() && !tr.equals(src, true)) {
                    transMap[src] = tr
                    transCache["${targetLang}_$src"] = tr
                }
            }
        }
        trimCachesIfNeeded()

        val updated = lyrics.lines.map { line ->
            val key = line.text.trim()
            if (line.isInstrumental || key.isEmpty()) line
            else line.copy(
                romanization = if (wantRomanization && hasNonLatin(key)) romanMap[key] else null,
                translation = if (wantTranslation) transMap[key] else null,
            )
        }
        lyrics.copy(lines = updated)
    }

    private suspend fun batchGoogleRomanize(lines: List<String>, sourceLang: String): Map<String, String> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String>()
        var sep = "0000"
        while (lines.any { sep in it }) sep += "0"
        val targetLatn = if (sourceLang == "auto") "en" else "$sourceLang-Latn"
        for (chunk in lines.chunked(24)) {
            currentCoroutineContext().ensureActive()
            if (System.currentTimeMillis() < googleBackoffUntilMs) break
            val joined = chunk.joinToString(" $sep ")
            val res = callGoogleTranslateRaw(joined, sourceLang, targetLang = targetLatn, wantRoman = true)
            val raw = res?.roman?.takeIf { it.isNotBlank() }
            val parts = raw?.split(sep)?.map { it.trim() }
            if (parts != null && parts.size == chunk.size) {
                chunk.forEachIndexed { idx, src ->
                    parts[idx].takeIf { it.isNotEmpty() }?.let { out[src] = it }
                }
            }
        }
        out
    }

    private suspend fun batchGoogleTranslate(
        lines: List<String>,
        targetLang: String,
        sourceLangHint: String? = null,
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String>()
        var googleBlocked = System.currentTimeMillis() < googleBackoffUntilMs
        val detectedFallbackLang = sourceLangHint?.takeIf { it.isNotBlank() } ?: detectDominantLanguage(lines)

        // 1. Try Google Translate in 20-line batches first (when not rate-limited)
        if (!googleBlocked) {
            for (chunk in lines.chunked(20)) {
                currentCoroutineContext().ensureActive()
                val joined = chunk.joinToString(BATCH_SEPARATOR)
                val res = callGoogleTranslateRaw(joined, sourceLang = "auto", targetLang = targetLang, wantRoman = false)
                if (res == null) {
                    googleBlocked = true
                    break
                }
                if (sameLanguage(res.detectedLang, targetLang) && chunk.none { hasNonLatin(it) }) {
                    continue
                }
                val parts = splitBatchResult(res.translation)
                if (parts.size == chunk.size) {
                    chunk.forEachIndexed { idx, src ->
                        parts[idx].trim().takeIf { it.isNotEmpty() }?.let { out[src] = it }
                    }
                    continue
                }
                val byLine = res.translation.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && it != ";" }.toList()
                if (byLine.size == chunk.size) {
                    chunk.forEachIndexed { idx, src -> out[src] = byLine[idx] }
                }
            }
        }

        // 2. Compact batched MyMemory fallback (MAX 5 requests of <=420 chars each instead of 60 per-line requests!)
        val remaining = lines.filter { it !in out }
        if (remaining.isNotEmpty() && !sameLanguage(detectedFallbackLang, targetLang) && System.currentTimeMillis() >= myMemoryBackoffUntilMs) {
            val charBatches = mutableListOf<List<String>>()
            var currentBatch = mutableListOf<String>()
            var currentLen = 0
            for (line in remaining) {
                val addLen = line.length + 3
                if (currentBatch.isNotEmpty() && (currentLen + addLen > 420 || currentBatch.size >= 8)) {
                    charBatches.add(currentBatch)
                    currentBatch = mutableListOf()
                    currentLen = 0
                }
                currentBatch.add(line)
                currentLen += addLen
            }
            if (currentBatch.isNotEmpty()) charBatches.add(currentBatch)

            for (batch in charBatches.take(5)) {
                currentCoroutineContext().ensureActive()
                if (System.currentTimeMillis() < myMemoryBackoffUntilMs) break
                val translatedBatch = callMyMemoryBatch(batch, detectedFallbackLang, targetLang)
                out.putAll(translatedBatch)
            }
        }
        out
    }

    private suspend fun callMyMemoryBatch(
        batch: List<String>,
        sourceLang: String,
        targetLang: String,
    ): Map<String, String> {
        val srcGuess = detectRomanizationLang(null, batch).takeIf { it != "auto" }
            ?: sourceLang.takeIf { it.isNotBlank() && it != "auto" }
            ?: "en"
        if (sameLanguage(srcGuess, targetLang)) return emptyMap()

        val joined = batch.joinToString("\n")
        val url = "https://api.mymemory.translated.net/get".toHttpUrl().newBuilder()
            .addQueryParameter("q", joined)
            .addQueryParameter("langpair", "$srcGuess|$targetLang")
            .build()
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
        return try {
            client.executeCancellable(req).use { resp ->
                if (resp.code == 429 || resp.code >= 500) {
                    myMemoryBackoffUntilMs = System.currentTimeMillis() + 60_000L
                    return emptyMap()
                }
                if (!resp.isSuccessful) return emptyMap()
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                if (root["quotaFinished"]?.jsonPrimitive?.contentOrNull == "true") {
                    myMemoryBackoffUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    return emptyMap()
                }
                val raw = root["responseData"]?.jsonObject?.get("translatedText")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (raw.isBlank() || raw.startsWith("MYMEMORY WARNING", true)) {
                    if (raw.startsWith("MYMEMORY WARNING", true)) {
                        myMemoryBackoffUntilMs = System.currentTimeMillis() + 5 * 60_000L
                    }
                    return emptyMap()
                }
                val parts = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                val mapped = HashMap<String, String>()
                if (parts.size == batch.size) {
                    batch.forEachIndexed { idx, src ->
                        if (!parts[idx].equals(src, true)) mapped[src] = parts[idx]
                    }
                } else if (batch.size == 1 && !raw.equals(batch[0], true)) {
                    mapped[batch[0]] = raw
                }
                mapped
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private data class GoogleTransResult(val translation: String, val roman: String, val detectedLang: String?)

    private suspend fun callGoogleTranslateRaw(
        text: String,
        sourceLang: String,
        targetLang: String,
        wantRoman: Boolean,
    ): GoogleTransResult? {
        val dtParams = if (wantRoman) "dt=t&dt=rm" else "dt=t"
        val endpoints = listOf(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceLang&tl=$targetLang&$dtParams",
            "https://clients5.google.com/translate_a/single?client=dict-chrome-ex&sl=$sourceLang&tl=$targetLang&$dtParams",
        )
        var hitRateLimit = false
        for (url in endpoints) {
            currentCoroutineContext().ensureActive()
            val formBody = FormBody.Builder().add("q", text).build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0 Mobile Safari/537.36")
                .post(formBody)
                .build()
            val res = try {
                client.executeCancellable(req).use { resp ->
                    if (resp.code == 429) {
                        hitRateLimit = true
                        return@use null
                    }
                    if (!resp.isSuccessful) return@use null
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                    val sentences = arr.getOrNull(0)?.jsonArray ?: return@use null
                    val detected = arr.getOrNull(2)?.jsonPrimitive?.contentOrNull
                    val trans = StringBuilder()
                    val roman = StringBuilder()
                    for (seg in sentences) {
                        val sArr = seg.jsonArray
                        sArr.getOrNull(0)?.jsonPrimitive?.contentOrNull?.let { trans.append(it) }
                        (sArr.getOrNull(3)?.jsonPrimitive?.contentOrNull ?: sArr.getOrNull(2)?.jsonPrimitive?.contentOrNull)
                            ?.let { roman.append(it) }
                    }
                    GoogleTransResult(trans.toString(), roman.toString(), detected)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            if (res != null && (res.translation.isNotBlank() || res.roman.isNotBlank())) {
                return res
            }
        }
        if (hitRateLimit) {
            googleBackoffUntilMs = System.currentTimeMillis() + 90_000L
        }
        return null
    }

    /**
     * Streams Better Lyrics SSE incrementally with a hard 4.5s read budget so already-arrived
     * karaoke lyrics are NEVER discarded when a slow upstream provider keeps the SSE socket open!
     */
    private suspend fun fetchBetterLyricsProxy(track: Track, durSec: Int, durMs: Int): List<LyricsData> =
        withContext(Dispatchers.IO) {
            val song = cleanTitle(track.title)
            val artist = cleanArtist(track.artists.firstOrNull()?.name.orEmpty())
            val formBuilder = FormBody.Builder()
                .add("videoId", track.id)
                .add("alwaysFetchMetadata", "false")
            if (song.isNotBlank()) formBuilder.add("song", song)
            if (artist.isNotBlank()) formBuilder.add("artist", artist)
            if (durSec > 0) formBuilder.add("duration", durSec.toString())
            track.album?.name?.takeIf { it.isNotBlank() }?.let { formBuilder.add("album", it) }

            val req = Request.Builder()
                .url("https://lyrics.aerimusic.app/v2/lyrics")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/event-stream")
                .post(formBuilder.build())
                .build()
            val sseClient = http.newBuilder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS)
                .build()
            val collected = StringBuilder()
            try {
                sseClient.executeCancellable(req).use { resp ->
                    if (!resp.isSuccessful) return@use
                    val reader = resp.body?.charStream()?.buffered() ?: return@use
                    val deadline = System.currentTimeMillis() + 4_500L
                    while (System.currentTimeMillis() < deadline && currentCoroutineContext().isActive) {
                        val line = runCatching { reader.readLine() }.getOrNull() ?: break
                        collected.append(line).append('\n')
                        if (line.trim() == "data: [DONE]") break
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
            if (collected.isEmpty()) emptyList() else parseBetterLyricsSse(collected.toString(), durMs)
        }

    private suspend fun fetchUnison(track: Track, durSec: Int, durMs: Int): List<LyricsData> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://unison.betterlyrics.org/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("v", track.id)
            .addQueryParameter("song", cleanTitle(track.title))
            .addQueryParameter("artist", cleanArtist(track.artists.firstOrNull()?.name.orEmpty()))
            .addQueryParameter("duration", durSec.toString())
        track.album?.name?.takeIf { it.isNotBlank() }?.let { urlBuilder.addQueryParameter("album", it) }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.executeCancellable(req).use { resp ->
            if (resp.code == 404 || !resp.isSuccessful) return@withContext emptyList()
            val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val data = root["data"]?.jsonObject ?: return@withContext emptyList()
            val format = data["format"]?.jsonPrimitive?.contentOrNull ?: return@withContext emptyList()
            val rawLyrics = data["lyrics"]?.jsonPrimitive?.contentOrNull ?: return@withContext emptyList()
            val lang = data["language"]?.jsonPrimitive?.contentOrNull
            val sub = data["submitter"]?.jsonObject
            val credit = UnisonCredit(
                videoId = data["videoId"]?.jsonPrimitive?.contentOrNull ?: track.id,
                submitterName = sub?.get("displayName")?.jsonPrimitive?.contentOrNull,
                submitterKeyId = sub?.get("keyId")?.jsonPrimitive?.contentOrNull,
            )

            val parsed = when (format) {
                "ttml" -> {
                    val t = LyricsParser.parseTtml(rawLyrics, durMs)
                    val prov = if (t.wordSynced) LyricProvider.UnisonRich else LyricProvider.UnisonSynced
                    LyricsParser.buildLyricsData(prov, t.lines, t.language ?: lang, t.songwriters)
                }
                "lrc" -> {
                    val prov = if (data["syncType"]?.jsonPrimitive?.contentOrNull == "richsync") {
                        LyricProvider.UnisonWord
                    } else LyricProvider.UnisonSynced
                    LyricsParser.buildLyricsData(prov, LyricsParser.parseLrc(rawLyrics, durMs), lang)
                }
                "plain" -> LyricsParser.buildLyricsData(LyricProvider.UnisonPlain, LyricsParser.parsePlain(rawLyrics), lang)
                else -> null
            }
            listOfNotNull(parsed?.copy(unisonCredit = credit))
        }
    }

    private suspend fun fetchLrclib(track: Track, durSec: Int, durMs: Int): List<LyricsData> = withContext(Dispatchers.IO) {
        val title = cleanTitle(track.title)
        val artist = cleanArtist(track.artists.firstOrNull()?.name.orEmpty())
        val asciiTitle = foldAscii(title)
        val asciiArtist = foldAscii(artist)
        if (title.isBlank()) return@withContext emptyList()

        val queries = buildList {
            if (artist.isNotBlank()) {
                add(
                    "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                        .addQueryParameter("track_name", title)
                        .addQueryParameter("artist_name", artist)
                        .build()
                )
                add(
                    "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                        .addQueryParameter("q", "$title $artist")
                        .build()
                )
                if (asciiTitle != title || asciiArtist != artist) {
                    add(
                        "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                            .addQueryParameter("q", "$asciiTitle $asciiArtist")
                            .build()
                    )
                }
            }
            add(
                "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", title)
                    .build()
            )
        }.distinctBy { it.toString() }

        for (url in queries) {
            currentCoroutineContext().ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val found: List<LyricsData> = try {
                client.executeCancellable(req).use { resp ->
                    if (!resp.isSuccessful) return@use emptyList<LyricsData>()
                    val allHits = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                        .mapNotNull { it.jsonObject }
                    if (allHits.isEmpty()) return@use emptyList<LyricsData>()

                    // Strict <= 8s duration match first, then relaxed <= 22s match (handles intro/outro differences!)
                    val strictHits = if (durSec <= 0) allHits else allHits.filter { hit ->
                        val d = hit["duration"]?.jsonPrimitive?.doubleOrNull ?: return@filter false
                        abs(d - durSec) <= 8.0
                    }
                    val hits = strictHits.ifEmpty {
                        if (durSec <= 0) allHits else allHits.filter { hit ->
                            val d = hit["duration"]?.jsonPrimitive?.doubleOrNull ?: return@filter false
                            abs(d - durSec) <= 22.0
                        }
                    }.ifEmpty { allHits.take(1) }

                    val syncedBest = hits
                        .filter { !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
                        .minByOrNull { abs((it["duration"]?.jsonPrimitive?.doubleOrNull ?: durSec.toDouble()) - durSec) }
                    val plainBest = hits
                        .filter { !it["plainLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
                        .minByOrNull { abs((it["duration"]?.jsonPrimitive?.doubleOrNull ?: durSec.toDouble()) - durSec) }

                    buildList {
                        syncedBest?.get("syncedLyrics")?.jsonPrimitive?.contentOrNull?.let { lrc ->
                            LyricsParser.buildLyricsData(LyricProvider.LrclibSynced, LyricsParser.parseLrc(lrc, durMs))?.let(::add)
                        }
                        plainBest?.get("plainLyrics")?.jsonPrimitive?.contentOrNull?.let { plain ->
                            LyricsParser.buildLyricsData(LyricProvider.LrclibPlain, LyricsParser.parsePlain(plain))?.let(::add)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
            if (found.isNotEmpty()) return@withContext found
        }
        emptyList()
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(Regex("""\s*[\(\[【「『](?:official\s*(?:music\s*)?video|lyric(?:s)?\s*video|audio|mv|m/v|hd|4k|remaster(?:ed)?[^\)\]】」』]*|feat\.?[^\)\]】」』]*|ft\.?[^\)\]】」』]*)[\)\]】」』]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*~[^~]+~\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun cleanArtist(raw: String): String =
        raw.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .substringBefore(",")
            .substringBefore("&")
            .trim()

    private fun foldAscii(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return Regex("""\p{Mn}+""").replace(decomposed, "")
    }

    companion object {
        private const val USER_AGENT = "DMusicAndroid/0.4.0"
        private const val BATCH_SEPARATOR = "\n\n;\n\n"
        private val sseJson = Json { ignoreUnknownKeys = true }

        internal fun parseBetterLyricsSse(body: String, initialDurMs: Int): List<LyricsData> {
            val out = mutableListOf<LyricsData>()
            var durMs = initialDurMs
            var currentEvent = ""
            val dataLines = StringBuilder()

            fun flushEvent() {
                val payload = dataLines.toString().trim()
                dataLines.setLength(0)
                if (payload.isEmpty() || payload == "[DONE]") return
                val v = runCatching { sseJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
                if (currentEvent == "metadata") {
                    val d = v["duration"]?.jsonPrimitive?.doubleOrNull
                        ?: v["duration"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                    if (d != null && d > 0) durMs = (d * 1000.0).toInt()
                    return
                }
                val r = v["results"]?.jsonObject ?: return
                fun str(k: String): String? = r[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                fun push(data: LyricsData?) {
                    if (data == null) return
                    out.removeAll { it.provider == data.provider }
                    out.add(data)
                }
                when (v["provider"]?.jsonPrimitive?.contentOrNull.orEmpty()) {
                    "golyrics" -> str("lyrics")?.let { raw ->
                        val ttml = runCatching { sseJson.parseToJsonElement(raw).jsonObject["ttml"]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: raw
                        val t = LyricsParser.parseTtml(ttml, durMs)
                        val p = if (t.wordSynced) LyricProvider.BLyricsRich else LyricProvider.BLyricsSynced
                        push(LyricsParser.buildLyricsData(p, t.lines, t.language, t.songwriters))
                    }
                    "binimum" -> str("lyrics")?.let { raw ->
                        val t = LyricsParser.parseTtml(raw, durMs)
                        val word = when (str("timingType")) {
                            "syllable" -> true
                            "line" -> false
                            else -> t.wordSynced
                        }
                        val p = if (word) LyricProvider.BinimumRich else LyricProvider.BLyricsSynced
                        push(LyricsParser.buildLyricsData(p, t.lines, t.language, t.songwriters))
                    }
                    "kugou" -> str("lyrics")?.let { raw ->
                        val lrc = runCatching { sseJson.parseToJsonElement(raw).jsonObject["lyrics"]?.jsonPrimitive?.contentOrNull }.getOrNull() ?: raw
                        push(LyricsParser.buildLyricsData(LyricProvider.LrclibSynced, LyricsParser.parseLrc(lrc, durMs)))
                    }
                    "lrclib" -> {
                        str("synced")?.let { t ->
                            push(LyricsParser.buildLyricsData(LyricProvider.LrclibSynced, LyricsParser.parseLrc(t, durMs)))
                        }
                        str("plain")?.let { t ->
                            push(LyricsParser.buildLyricsData(LyricProvider.LrclibPlain, LyricsParser.parsePlain(t)))
                        }
                    }
                }
            }

            for (rawLine in body.lineSequence()) {
                val line = rawLine.trimEnd('\r')
                when {
                    line.isEmpty() -> {
                        flushEvent()
                        currentEvent = ""
                    }
                    line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> {
                        if (dataLines.isNotEmpty()) dataLines.append('\n')
                        dataLines.append(line.removePrefix("data:").trim())
                    }
                }
            }
            flushEvent()
            return out
        }

        internal fun splitBatchResult(raw: String): List<String> =
            raw.split(Regex("""\s*[;；]\s*""")).map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }

        internal fun sameLanguage(a: String?, b: String?): Boolean {
            if (a.isNullOrBlank() || b.isNullOrBlank()) return false
            val baseA = a.lowercase().substringBefore('-').substringBefore('_')
            val baseB = b.lowercase().substringBefore('-').substringBefore('_')
            return baseA == baseB || (baseA == "in" && baseB == "id") || (baseA == "id" && baseB == "in")
        }

        internal fun hasNonLatin(text: String): Boolean =
            text.any { ch ->
                val block = Character.UnicodeBlock.of(ch)
                block == Character.UnicodeBlock.HIRAGANA ||
                    block == Character.UnicodeBlock.KATAKANA ||
                    block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                    block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                    block == Character.UnicodeBlock.HANGUL_JAMO ||
                    block == Character.UnicodeBlock.CYRILLIC ||
                    block == Character.UnicodeBlock.ARABIC ||
                    block == Character.UnicodeBlock.THAI ||
                    block == Character.UnicodeBlock.DEVANAGARI ||
                    block == Character.UnicodeBlock.GREEK
            }

        internal fun detectDominantLanguage(lines: List<String>): String {
            val nonLatinLang = detectRomanizationLang(null, lines)
            if (nonLatinLang != "auto") return nonLatinLang
            val tokens = lines.joinToString(" ").lowercase()
                .split(Regex("""[^\p{L}']+"""))
                .filter { it.length >= 2 }
            if (tokens.isEmpty()) return "en"
            val idHits = tokens.count { it in ID_STOPWORDS }
            val enHits = tokens.count { it in EN_STOPWORDS }
            return when {
                idHits >= 2 && idHits >= enHits -> "id"
                enHits >= 2 && enHits > idHits -> "en"
                idHits > 0 && enHits == 0 -> "id"
                else -> "en"
            }
        }

        private val ID_STOPWORDS = setOf(
            "aku", "kamu", "kau", "yang", "dan", "tidak", "tak", "ini", "itu", "dengan", "untuk",
            "dari", "pada", "padamu", "untukmu", "cinta", "hati", "hatiku", "rindu", "malam", "bintang",
            "selalu", "seperti", "pernah", "pergi", "jangan", "bisa", "lagi", "kita", "semua", "hanya",
            "akan", "sudah", "belum", "karna", "karena", "dirimu", "diriku", "bersama", "dalam", "ku",
        )

        private val EN_STOPWORDS = setOf(
            "the", "and", "you", "your", "that", "this", "with", "for", "from", "have", "will",
            "never", "gonna", "love", "heart", "night", "when", "what", "where", "there", "they",
            "just", "know", "like", "time", "don't", "can't", "won't", "i'm", "you're", "we're",
        )

        internal fun detectRomanizationLang(hint: String?, lines: List<String>): String {
            val all = lines.joinToString(" ")
            return when {
                all.any { Character.UnicodeBlock.of(it) in setOf(Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA) } -> "ja"
                all.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.HANGUL_SYLLABLES } -> "ko"
                all.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS } -> "zh-CN"
                all.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.CYRILLIC } -> "ru"
                all.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.ARABIC } -> "ar"
                all.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.THAI } -> "th"
                !hint.isNullOrBlank() -> hint
                else -> "auto"
            }
        }
    }
}

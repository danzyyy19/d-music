package com.aeri.music.core.lyrics

import com.aeri.music.core.innertube.YtmRepository
import com.aeri.music.core.model.LyricProvider
import com.aeri.music.core.model.LyricsBundle
import com.aeri.music.core.model.LyricsData
import com.aeri.music.core.model.Track
import com.aeri.music.core.model.UnisonCredit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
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
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Multi-provider synced karaoke lyrics + 1-to-1 aligned romanization & translation client
 * mirroring ytm-rs's `src/lyrics.rs` & `src/translate.rs` (including `BATCH_SEPARATOR = "\n\n;\n\n"`
 * and per-line fallback so romanization NEVER stacks onto line 1).
 */
class LyricsRepository(
    private val http: OkHttpClient,
    private val ytm: YtmRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = http.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
    private val memCache = ConcurrentHashMap<String, List<LyricsData>>()
    private val romanCache = ConcurrentHashMap<String, String>()
    private val transCache = ConcurrentHashMap<String, String>()

    suspend fun fetchAll(track: Track, durationMs: Int): LyricsBundle = coroutineScope {
        memCache[track.id]?.let { cached ->
            return@coroutineScope LyricsBundle(sources = cached, loading = false)
        }
        val durSec = (durationMs / 1000).takeIf { it > 0 } ?: track.durationSec ?: 0
        val effectiveMs = if (durationMs > 0) durationMs else durSec * 1000

        val betterDeferred = async { runCatching { fetchBetterLyricsProxy(track, durSec, effectiveMs) }.getOrDefault(emptyList()) }
        val unisonDeferred = async { runCatching { fetchUnison(track, durSec, effectiveMs) }.getOrDefault(emptyList()) }
        val lrclibDeferred = async { runCatching { fetchLrclib(track, durSec, effectiveMs) }.getOrDefault(emptyList()) }
        val ytmDeferred = async {
            runCatching {
                val plain = ytm.ytmPlainLyrics(track.id) ?: return@runCatching null
                LyricsParser.buildLyricsData(LyricProvider.YoutubePlain, LyricsParser.parsePlain(plain))
            }.getOrNull()
        }

        val combined = buildList {
            addAll(betterDeferred.await())
            addAll(unisonDeferred.await())
            addAll(lrclibDeferred.await())
            ytmDeferred.await()?.let(::add)
        }.distinctBy { it.provider }.sortedBy { it.provider.ordinal }

        if (combined.isNotEmpty()) {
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

        // 1. Try Unison translate/romanize endpoint first (returns exact 1-to-1 per-line array!)
        val needUnison = sungTexts.any { (wantRomanization && hasNonLatin(it) && it !in romanMap) || (wantTranslation && it !in transMap) }
        if (needUnison) {
            runCatching {
                val payload = buildJsonObject {
                    put("texts", buildJsonArray { sungTexts.forEach { add(JsonPrimitive(it)) } })
                    put("targetLang", targetLang)
                    lyrics.language?.let { put("sourceLang", it) }
                }
                val req = Request.Builder()
                    .url("https://unison.betterlyrics.org/translate")
                    .header("User-Agent", USER_AGENT)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = json.parseToJsonElement(resp.body?.string().orEmpty())
                            .jsonObject["translations"]?.jsonArray ?: JsonArray(emptyList())
                        if (arr.size == sungTexts.size) {
                            arr.forEachIndexed { i, elem ->
                                val src = sungTexts[i]
                                val o = elem.jsonObject
                                if (wantTranslation && !sameLanguage(lyrics.language, targetLang)) {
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
                    }
                }
            }
        }

        // 2. Missing Romanization: use ytm-rs BATCH_SEPARATOR ("\n\n;\n\n") with strict count verification + per-line fallback!
        val missingRoman = if (wantRomanization) sungTexts.filter { hasNonLatin(it) && it !in romanMap } else emptyList()
        if (missingRoman.isNotEmpty()) {
            val langHint = detectRomanizationLang(lyrics.language, missingRoman)
            val resolved = batchGoogleRomanize(missingRoman, langHint)
            resolved.forEach { (src, rom) ->
                if (rom.isNotBlank() && !rom.equals(src, true)) {
                    romanMap[src] = rom
                    romanCache[src] = rom
                }
            }
        }

        // 3. Missing Translation: skip if song is already in targetLang!
        val missingTrans = if (wantTranslation && !sameLanguage(lyrics.language, targetLang)) {
            sungTexts.filter { it !in transMap }
        } else emptyList()
        if (missingTrans.isNotEmpty()) {
            val resolved = batchGoogleTranslate(missingTrans, targetLang)
            resolved.forEach { (src, tr) ->
                if (tr.isNotBlank() && !tr.equals(src, true)) {
                    transMap[src] = tr
                    transCache["${targetLang}_$src"] = tr
                }
            }
        }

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

    private suspend fun batchGoogleRomanize(lines: List<String>, sourceLang: String): Map<String, String> = coroutineScope {
        val out = ConcurrentHashMap<String, String>()
        // Chunk in groups of 8 using ytm-rs's exact BATCH_SEPARATOR ("\n\n;\n\n")
        for (chunk in lines.chunked(8)) {
            val joined = chunk.joinToString(BATCH_SEPARATOR)
            val raw = callGoogleTranslateRaw(joined, sourceLang, targetLang = "en", wantRoman = true)?.roman
            val parts = raw?.let(::splitBatchResult)
            if (parts != null && parts.size == chunk.size) {
                chunk.forEachIndexed { idx, src ->
                    parts[idx].trim().takeIf { it.isNotEmpty() }?.let { out[src] = it }
                }
            } else {
                // Guaranteed 1-to-1 per-line fallback (concurrent in small group) so lines NEVER stack!
                chunk.map { src ->
                    async(Dispatchers.IO) {
                        val single = callGoogleTranslateRaw(src, sourceLang, targetLang = "en", wantRoman = true)?.roman?.trim()
                        if (!single.isNullOrBlank()) out[src] = single
                    }
                }.awaitAll()
            }
        }
        out
    }

    private suspend fun batchGoogleTranslate(lines: List<String>, targetLang: String): Map<String, String> = coroutineScope {
        val out = ConcurrentHashMap<String, String>()
        for (chunk in lines.chunked(10)) {
            val joined = chunk.joinToString(BATCH_SEPARATOR)
            val res = callGoogleTranslateRaw(joined, sourceLang = "auto", targetLang = targetLang, wantRoman = false)
            // Skip redundant translation when song is already in the target language!
            if (res != null && sameLanguage(res.detectedLang, targetLang) && chunk.none { hasNonLatin(it) }) {
                continue
            }
            val parts = res?.translation?.let(::splitBatchResult)
            if (parts != null && parts.size == chunk.size) {
                chunk.forEachIndexed { idx, src ->
                    parts[idx].trim().takeIf { it.isNotEmpty() }?.let { out[src] = it }
                }
            } else {
                chunk.map { src ->
                    async(Dispatchers.IO) {
                        val single = callGoogleTranslateRaw(src, sourceLang = "auto", targetLang = targetLang, wantRoman = false)
                        if (single != null && !sameLanguage(single.detectedLang, targetLang)) {
                            single.translation.trim().takeIf { it.isNotEmpty() }?.let { out[src] = it }
                        }
                    }
                }.awaitAll()
            }
        }
        out
    }

    private data class GoogleTransResult(val translation: String, val roman: String, val detectedLang: String?)

    private fun callGoogleTranslateRaw(
        text: String,
        sourceLang: String,
        targetLang: String,
        wantRoman: Boolean,
    ): GoogleTransResult? {
        val dt = if (wantRoman) "dt=rm" else "dt=t"
        val encoded = URLEncoder.encode(text, "UTF-8")
        val endpoints = listOf(
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceLang&tl=$targetLang&$dt&q=$encoded",
            "https://clients5.google.com/translate_a/single?client=dict-chrome-ex&sl=$sourceLang&tl=$targetLang&$dt&q=$encoded",
        )
        for (url in endpoints) {
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                    val sentences = arr.getOrNull(0)?.jsonArray ?: return@runCatching
                    val detected = arr.getOrNull(2)?.jsonPrimitive?.contentOrNull
                    val trans = StringBuilder()
                    val roman = StringBuilder()
                    for (seg in sentences) {
                        val sArr = seg.jsonArray
                        sArr.getOrNull(0)?.jsonPrimitive?.contentOrNull?.let { trans.append(it) }
                        sArr.getOrNull(3)?.jsonPrimitive?.contentOrNull?.let { roman.append(it) }
                    }
                    return GoogleTransResult(trans.toString(), roman.toString(), detected)
                }
            }
        }
        return null
    }

    /**
     * Queries ytm-rs's Better Lyrics caching proxy (`https://lyrics.aerimusic.app/v2/lyrics`)
     * returning SSE streams with Apple Music syllable-level TTML (`golyrics`, `binimum`),
     * KuGou (`kugou`), and LRCLib — giving true per-character/per-syllable karaoke for
     * Japanese, Chinese, Russian, Korean, Indonesian, and English tracks!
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
                .post(formBuilder.build())
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                parseBetterLyricsSse(body, durMs)
            }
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
        client.newCall(req).execute().use { resp ->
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
        if (title.isBlank()) return@withContext emptyList()

        // Try exact track+artist first, then fuzzy q="title artist", then bare title (fixes Russian/CJK multi-artist tracks!)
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
            }
            add(
                "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", title)
                    .build()
            )
        }

        for (url in queries) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val found = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val hits = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                        .mapNotNull { it.jsonObject }
                        .filter { hit ->
                            if (durSec <= 0) true
                            else {
                                val d = hit["duration"]?.jsonPrimitive?.doubleOrNull ?: return@filter false
                                abs(d - durSec) <= 6.0
                            }
                        }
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
            }.getOrDefault(emptyList())
            if (found.isNotEmpty()) return@withContext found
        }
        emptyList()
    }

    private fun cleanTitle(raw: String): String =
        raw.replace(Regex("""\s*[\(\[](?:official\s*(?:music\s*)?video|lyric\s*video|audio|mv|hd|4k|feat\.?[^\)\]]*|ft\.?[^\)\]]*)[\)\]]""", RegexOption.IGNORE_CASE), "")
            .trim()

    private fun cleanArtist(raw: String): String =
        raw.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .substringBefore(",")
            .substringBefore("&")
            .trim()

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

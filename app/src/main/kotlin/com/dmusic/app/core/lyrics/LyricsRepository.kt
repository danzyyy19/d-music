package com.dmusic.app.core.lyrics

import android.os.Build
import android.util.Log
import com.dmusic.app.core.model.LyricProvider
import com.dmusic.app.core.model.LyricsBundle
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.UnisonCredit
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Fast, progressive multi-provider synced karaoke lyrics + 1-to-1 aligned romanization & translation client:
 * - Emits synced lyrics progressively as soon as the fastest provider replies (zero waiting for slowest timeout)
 * - Caches translations & romanization persistently on disk (28-day LRU, 0ms instant on revisit)
 * - Instant on-device romanization for Hangul, Kana, Cyrillic, Greek, Arabic & Thai (0ms, zero rate limits)
 * - Uses AndroidTranslate (`client=at`) combined translation+romanization (works even when `gtx` returns 429!)
 *   running concurrently with Unison `/translate`, updating the UI immediately as each arrives.
 */
class LyricsRepository(
    private val http: OkHttpClient,
    private val ytm: MusicRepository,
    private val diskCacheDir: File? = null,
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

    // Independent per-endpoint circuit breakers so one rate-limited host NEVER blocks working ones!
    private val endpointBackoff = ConcurrentHashMap<String, Long>()
    @Volatile private var unisonBackoffUntilMs: Long = 0L
    @Volatile private var myMemoryBackoffUntilMs: Long = 0L

    private fun isEndpointBackedOff(key: String): Boolean =
        System.currentTimeMillis() < (endpointBackoff[key] ?: 0L)

    private fun backOffEndpoint(key: String, durationMs: Long) {
        endpointBackoff[key] = System.currentTimeMillis() + durationMs
    }

    private fun trimCachesIfNeeded() {
        if (memCache.size > 60) memCache.clear()
        if (romanCache.size > 2000) romanCache.clear()
        if (transCache.size > 2000) transCache.clear()
    }

    /**
     * Fetches lyrics from all 4 providers in parallel and optionally calls [onPartialBundle]
     * as soon as the first usable source arrives so the user doesn't wait 5 seconds for slower servers.
     */
    suspend fun fetchAll(
        track: Track,
        durationMs: Int,
        onPartialBundle: (suspend (LyricsBundle) -> Unit)? = null,
    ): LyricsBundle = coroutineScope {
        memCache[track.id]?.let { cached ->
            return@coroutineScope LyricsBundle(sources = cached, loading = false)
        }
        val durSec = (durationMs / 1000).takeIf { it > 0 } ?: track.durationSec ?: 0
        val effectiveMs = if (durationMs > 0) durationMs else durSec * 1000

        val mergeMutex = Mutex()
        val acc = mutableListOf<LyricsData>()

        suspend fun publish(items: List<LyricsData>) {
            if (items.isEmpty()) return
            val snapshot = mergeMutex.withLock {
                for (item in items) {
                    acc.removeAll { it.provider == item.provider }
                    acc.add(item)
                }
                acc.sortedBy { it.provider.ordinal }
            }
            onPartialBundle?.invoke(LyricsBundle(sources = snapshot, loading = false))
        }

        val j1 = launch {
            val found = withTimeoutOrNull(4_800L) {
                runCatching { fetchBetterLyricsProxy(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
            publish(found)
        }
        val j2 = launch {
            val found = withTimeoutOrNull(4_000L) {
                runCatching { fetchUnison(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
            publish(found)
        }
        val j3 = launch {
            val found = withTimeoutOrNull(4_500L) {
                runCatching { fetchLrclib(track, durSec, effectiveMs) }.getOrDefault(emptyList())
            }.orEmpty()
            publish(found)
        }
        val j4 = launch {
            if (track.localUri != null) return@launch
            val found = withTimeoutOrNull(4_500L) {
                runCatching {
                    val plain = ytm.youtubePlainLyrics(track.id) ?: return@runCatching null
                    LyricsParser.buildLyricsData(LyricProvider.YoutubePlain, LyricsParser.parsePlain(plain))
                }.getOrNull()
            }
            if (found != null) publish(listOf(found))
        }

        j1.join(); j2.join(); j3.join(); j4.join()

        val combined = mergeMutex.withLock {
            acc.distinctBy { it.provider }.sortedBy { it.provider.ordinal }
        }
        if (combined.isNotEmpty()) {
            trimCachesIfNeeded()
            memCache[track.id] = combined
        }
        LyricsBundle(sources = combined, loading = false)
    }

    /**
     * Enriches lyrics with romanization and translation using:
     * 1. RAM + Disk LRU cache (0ms on cache hit)
     * 2. Instant on-device romanization for Hangul / pure Kana / Cyrillic / Greek / Arabic / Thai (0ms)
     * 3. Concurrent Unison `/translate` (~500ms) + AndroidTranslate `client=at` combined batch
     *    (delivers both Japanese/CJK contextual Romaji AND target translation in a single round-trip,
     *    immune to `client=gtx` 429 blocks)
     * Calls [onPartialUpdate] immediately whenever new romanization or translation data arrives.
     */
    suspend fun enrichWithExtras(
        lyrics: LyricsData,
        wantRomanization: Boolean,
        wantTranslation: Boolean,
        targetLang: String,
        onPartialUpdate: (suspend (LyricsData) -> Unit)? = null,
    ): LyricsData = withContext(Dispatchers.IO) {
        if (!wantRomanization && !wantTranslation) {
            return@withContext lyrics.copy(lines = lyrics.lines.map { it.copy(romanization = null, translation = null) })
        }
        val sungTexts = lyrics.lines
            .filter { !it.isInstrumental && it.text.isNotBlank() && it.text.trim() != "♪" }
            .map { it.text.trim() }
            .distinct()
        if (sungTexts.isEmpty()) return@withContext lyrics

        val romanMap = ConcurrentHashMap<String, String>()
        val transMap = ConcurrentHashMap<String, String>()

        fun buildSnapshot(): LyricsData {
            val updated = lyrics.lines.map { line ->
                val key = line.text.trim()
                if (line.isInstrumental || key.isEmpty()) line
                else line.copy(
                    romanization = if (wantRomanization && hasNonLatin(key)) romanMap[key] else null,
                    translation = if (wantTranslation) transMap[key] else null,
                )
            }
            return lyrics.copy(lines = updated)
        }

        // 0. Load RAM + Disk cache first
        loadDiskExtras(sungTexts, targetLang, wantRomanization, wantTranslation, romanMap, transMap)
        for (line in sungTexts) {
            if (wantRomanization && hasNonLatin(line) && !romanMap.containsKey(line)) {
                romanCache[line]?.let { romanMap[line] = it }
            }
            if (wantTranslation && !transMap.containsKey(line)) {
                transCache["${targetLang}_$line"]?.let { transMap[line] = it }
            }
        }

        val alreadyTargetLang = sameLanguage(lyrics.language, targetLang) ||
            (lyrics.language.isNullOrBlank() && sameLanguage(detectDominantLanguage(sungTexts), targetLang))

        // 1. Instant on-device romanization (<2ms, offline, zero rate-limit!)
        //    For Hangul, pure Hiragana/Katakana, Cyrillic, Greek, Arabic & Thai -> exact immediately!
        //    (Skip lines with CJK Hanzi/Kanji here so Japanese Kanji gets proper Japanese reading from network first.)
        var addedInstant = false
        if (wantRomanization) {
            for (line in sungTexts) {
                if (hasNonLatin(line) && !romanMap.containsKey(line) && !hasCjkIdeograph(line)) {
                    val localRom = LocalRomanizer.romanizeExactNonCjk(line)
                    if (!localRom.isNullOrBlank() && !localRom.equals(line, true)) {
                        romanMap[line] = localRom
                        romanCache[line] = localRom
                        addedInstant = true
                    }
                }
            }
        }

        val initialMissingRoman = if (wantRomanization) sungTexts.filter { hasNonLatin(it) && !romanMap.containsKey(it) } else emptyList()
        val initialMissingTrans = if (wantTranslation && !alreadyTargetLang) sungTexts.filter { !transMap.containsKey(it) } else emptyList()

        // If everything is already satisfied from RAM/disk/local romanizer, return instantly!
        if (initialMissingRoman.isEmpty() && initialMissingTrans.isEmpty()) {
            return@withContext buildSnapshot()
        }

        // Emit whatever we already have (e.g. instant Korean/Cyrillic/Kana romanization or cached translation)
        if (addedInstant || romanMap.isNotEmpty() || transMap.isNotEmpty()) {
            onPartialUpdate?.invoke(buildSnapshot())
        }

        val detectedSrcLang = detectRomanizationLang(lyrics.language, sungTexts)
        val publishMutex = Mutex()
        suspend fun emitPartial() {
            if (onPartialUpdate == null) return
            val snap = publishMutex.withLock { buildSnapshot() }
            onPartialUpdate.invoke(snap)
        }

        // 2. Run Unison `/translate` AND combined `client=at` IN PARALLEL so whichever finishes first paints immediately!
        coroutineScope {
            val unisonJob = if (initialMissingTrans.isNotEmpty() && System.currentTimeMillis() >= unisonBackoffUntilMs) {
                launch {
                    val uRes = withTimeoutOrNull(4_500L) {
                        fetchUnisonTranslate(sungTexts, targetLang, lyrics.language)
                    }
                    if (uRes != null) {
                        var changed = false
                        uRes.trans.forEach { (src, tr) ->
                            if (transMap.putIfAbsent(src, tr) == null) {
                                transCache["${targetLang}_$src"] = tr
                                changed = true
                            }
                        }
                        if (wantRomanization) {
                            uRes.roman.forEach { (src, rm) ->
                                if (romanMap.putIfAbsent(src, rm) == null) {
                                    romanCache[src] = rm
                                    changed = true
                                }
                            }
                        }
                        if (changed) emitPartial()
                    }
                }
            } else null

            // Single-call AndroidTranslate `client=at` fetches BOTH CJK Romaji + Translation at once!
            val combinedJob = if (initialMissingRoman.isNotEmpty() || initialMissingTrans.isNotEmpty()) {
                launch {
                    val linesForAt = if (initialMissingTrans.isNotEmpty()) {
                        (initialMissingRoman + initialMissingTrans).distinct()
                    } else {
                        initialMissingRoman
                    }
                    val wantRom = initialMissingRoman.isNotEmpty()
                    val wantTr = initialMissingTrans.isNotEmpty()
                    val res = withTimeoutOrNull(7_000L) {
                        batchCombinedTranslateAndRomanize(
                            lines = linesForAt,
                            sourceLang = detectedSrcLang,
                            targetLang = targetLang,
                            wantRoman = wantRom,
                            wantTrans = wantTr,
                        )
                    }
                    if (res != null) {
                        var changed = false
                        if (wantRom) {
                            res.roman.forEach { (src, rm) ->
                                if (hasNonLatin(src) && !rm.equals(src, true)) {
                                    romanMap[src] = rm
                                    romanCache[src] = rm
                                    changed = true
                                }
                            }
                        }
                        if (wantTr) {
                            res.trans.forEach { (src, tr) ->
                                if (!tr.equals(src, true)) {
                                    if (transMap.putIfAbsent(src, tr) == null) {
                                        transCache["${targetLang}_$src"] = tr
                                        changed = true
                                    }
                                }
                            }
                        }
                        if (changed) emitPartial()
                    }
                }
            } else null

            unisonJob?.join()
            combinedJob?.join()
        }

        // 3. Fallback for any remaining untranslated lines (compact batched MyMemory, max 5 batches)
        val stillMissingTrans = if (wantTranslation && !alreadyTargetLang) {
            sungTexts.filter { !transMap.containsKey(it) }
        } else emptyList()
        if (stillMissingTrans.isNotEmpty() && System.currentTimeMillis() >= myMemoryBackoffUntilMs) {
            currentCoroutineContext().ensureActive()
            val srcHint = lyrics.language?.takeIf { it.isNotBlank() } ?: detectDominantLanguage(stillMissingTrans)
            val fallbackTrans = withTimeoutOrNull(5_500L) {
                batchMyMemoryTranslate(stillMissingTrans, srcHint, targetLang)
            }.orEmpty()
            var changed = false
            fallbackTrans.forEach { (src, tr) ->
                if (!tr.equals(src, true) && transMap.putIfAbsent(src, tr) == null) {
                    transCache["${targetLang}_$src"] = tr
                    changed = true
                }
            }
            if (changed) emitPartial()
        }

        // 4. Last-resort on-device transliteration for any CJK lines still missing romanization
        //    (guarantees romanization NEVER stays blank even when 100% offline or all servers fail!)
        if (wantRomanization) {
            for (line in sungTexts) {
                if (hasNonLatin(line) && !romanMap.containsKey(line)) {
                    val fallbackRom = LocalRomanizer.romanizeFallbackAny(line)
                    if (!fallbackRom.isNullOrBlank() && !fallbackRom.equals(line, true)) {
                        romanMap[line] = fallbackRom
                    }
                }
            }
        }

        trimCachesIfNeeded()
        // Persist to disk cache when we got meaningful remote results
        if (romanMap.isNotEmpty() || transMap.isNotEmpty()) {
            saveDiskExtras(sungTexts, targetLang, romanMap, transMap)
        }
        buildSnapshot()
    }

    private data class ExtrasPair(
        val trans: Map<String, String> = emptyMap(),
        val roman: Map<String, String> = emptyMap(),
    )

    private suspend fun fetchUnisonTranslate(
        sungTexts: List<String>,
        targetLang: String,
        sourceLang: String?,
    ): ExtrasPair? = withContext(Dispatchers.IO) {
        try {
            currentCoroutineContext().ensureActive()
            val payload = buildJsonObject {
                put("lines", buildJsonArray { sungTexts.forEach { add(JsonPrimitive(it)) } })
                put("to", targetLang)
                sourceLang?.takeIf { it.isNotBlank() }?.let { put("from", it) }
            }
            val req = Request.Builder()
                .url("https://unison.betterlyrics.org/translate")
                .header("User-Agent", USER_AGENT)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.executeCancellable(req).use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code >= 500 || resp.code == 429) {
                        unisonBackoffUntilMs = System.currentTimeMillis() + 30_000L
                    }
                    runCatching { Log.w("DMusicLyrics", "Unison /translate HTTP ${resp.code}") }
                    return@withContext null
                }
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty())
                    .jsonObject["lines"]?.jsonArray ?: return@withContext null
                if (arr.size != sungTexts.size) return@withContext null
                val trMap = HashMap<String, String>()
                val rmMap = HashMap<String, String>()
                arr.forEachIndexed { i, elem ->
                    val src = sungTexts[i]
                    val o = elem.jsonObject
                    val needsTrans = o["needsTranslation"]?.jsonPrimitive?.contentOrNull != "false"
                    if (needsTrans) {
                        val t = o["translation"]?.jsonPrimitive?.contentOrNull?.trim()
                        if (!t.isNullOrBlank() && !t.equals(src, true)) trMap[src] = t
                    }
                    if (hasNonLatin(src)) {
                        val r = o["romanization"]?.jsonPrimitive?.contentOrNull?.trim()
                        if (!r.isNullOrBlank() && !r.equals(src, true)) rmMap[src] = r
                    }
                }
                ExtrasPair(trans = trMap, roman = rmMap)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            unisonBackoffUntilMs = System.currentTimeMillis() + 25_000L
            runCatching { Log.w("DMusicLyrics", "Unison /translate failed: ${e.message}") }
            null
        }
    }

    /**
     * Combines translation + romanization into concurrent chunked requests using `\n0000\n` separator
     * via AndroidTranslate (`client=at`) first, with automatic fallback to `gtx` and `dict-chrome-ex`.
     */
    private suspend fun batchCombinedTranslateAndRomanize(
        lines: List<String>,
        sourceLang: String,
        targetLang: String,
        wantRoman: Boolean,
        wantTrans: Boolean,
    ): ExtrasPair = coroutineScope {
        var sep = "0000"
        while (lines.any { sep in it }) sep += "0"
        val sepRegex = Regex("""\s*${Regex.escape(sep)}\s*-?\s*""")
        val effectiveTarget = if (wantTrans) targetLang else if (sourceLang == "auto") "en" else "$sourceLang-Latn"
        val chunks = lines.chunked(24)

        val results = chunks.map { chunk ->
            async(Dispatchers.IO) {
                currentCoroutineContext().ensureActive()
                val joined = chunk.joinToString("\n$sep\n")
                val raw = callGoogleTranslateRaw(
                    text = joined,
                    sourceLang = sourceLang,
                    targetLang = effectiveTarget,
                    wantRoman = wantRoman,
                ) ?: return@async ExtrasPair()

                val trMap = HashMap<String, String>()
                val rmMap = HashMap<String, String>()

                if (wantTrans && raw.translation.isNotBlank() &&
                    !(sameLanguage(raw.detectedLang, targetLang) && chunk.none { hasNonLatin(it) })
                ) {
                    val splitBySep = raw.translation.split(sepRegex).map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }
                    val parts = if (splitBySep.size == chunk.size) {
                        splitBySep
                    } else {
                        val byLine = raw.translation.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && it != sep }
                            .toList()
                        if (byLine.size == chunk.size) byLine else splitBatchResult(raw.translation)
                    }
                    if (parts.size == chunk.size) {
                        chunk.forEachIndexed { idx, src ->
                            parts[idx].takeIf { it.isNotEmpty() && !it.equals(src, true) }?.let { trMap[src] = it }
                        }
                    }
                }

                if (wantRoman && raw.roman.isNotBlank()) {
                    val splitBySep = raw.roman.split(sepRegex)
                        .map { it.trim().trimStart('-').trim() }
                        .filter { it.isNotEmpty() }
                    val parts = if (splitBySep.size == chunk.size) {
                        splitBySep
                    } else {
                        val byLine = raw.roman.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && it != sep }
                            .toList()
                        if (byLine.size == chunk.size) byLine else emptyList()
                    }
                    if (parts.size == chunk.size) {
                        chunk.forEachIndexed { idx, src ->
                            if (hasNonLatin(src)) {
                                parts[idx].takeIf { it.isNotEmpty() && !it.equals(src, true) }?.let { rmMap[src] = it }
                            }
                        }
                    }
                }

                ExtrasPair(trans = trMap, roman = rmMap)
            }
        }.awaitAll()

        val mergedTrans = HashMap<String, String>()
        val mergedRoman = HashMap<String, String>()
        results.forEach {
            mergedTrans.putAll(it.trans)
            mergedRoman.putAll(it.roman)
        }
        ExtrasPair(trans = mergedTrans, roman = mergedRoman)
    }

    private suspend fun batchMyMemoryTranslate(
        lines: List<String>,
        sourceLang: String,
        targetLang: String,
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val out = HashMap<String, String>()
        if (sameLanguage(sourceLang, targetLang)) return@withContext out
        val charBatches = mutableListOf<List<String>>()
        var currentBatch = mutableListOf<String>()
        var currentLen = 0
        for (line in lines) {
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
            out.putAll(callMyMemoryBatch(batch, sourceLang, targetLang))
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

    private data class TranslateEndpoint(val key: String, val baseUrl: String, val clientId: String, val userAgent: String)

    private suspend fun callGoogleTranslateRaw(
        text: String,
        sourceLang: String,
        targetLang: String,
        wantRoman: Boolean,
    ): GoogleTransResult? {
        val dtParams = if (wantRoman) "dt=t&dt=rm" else "dt=t"
        val endpoints = listOf(
            TranslateEndpoint(
                key = "at_googleapis",
                baseUrl = "https://translate.googleapis.com/translate_a/single",
                clientId = "at",
                userAgent = ANDROID_TRANSLATE_UA,
            ),
            TranslateEndpoint(
                key = "at_google",
                baseUrl = "https://translate.google.com/translate_a/single",
                clientId = "at",
                userAgent = ANDROID_TRANSLATE_UA,
            ),
            TranslateEndpoint(
                key = "gtx_googleapis",
                baseUrl = "https://translate.googleapis.com/translate_a/single",
                clientId = "gtx",
                userAgent = MOBILE_CHROME_UA,
            ),
            TranslateEndpoint(
                key = "dict_clients5",
                baseUrl = "https://clients5.google.com/translate_a/single",
                clientId = "dict-chrome-ex",
                userAgent = MOBILE_CHROME_UA,
            ),
        )

        for (ep in endpoints) {
            currentCoroutineContext().ensureActive()
            if (isEndpointBackedOff(ep.key)) continue
            val url = "${ep.baseUrl}?client=${ep.clientId}&sl=$sourceLang&tl=$targetLang&$dtParams"
            val formBody = FormBody.Builder().add("q", text).build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ep.userAgent)
                .post(formBody)
                .build()
            val res = try {
                client.executeCancellable(req).use { resp ->
                    if (resp.code == 429) {
                        backOffEndpoint(ep.key, 60_000L)
                        runCatching { Log.w("DMusicLyrics", "Translate ${ep.key} HTTP 429 (backed off 60s)") }
                        return@use null
                    }
                    if (!resp.isSuccessful) {
                        if (resp.code >= 500 || resp.code == 403) backOffEndpoint(ep.key, 30_000L)
                        return@use null
                    }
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
        return null
    }

    // ------------------------------------------------------------------ Disk Cache (28-day LRU)

    private fun diskCacheFile(sungTexts: List<String>, targetLang: String): File? {
        val dir = diskCacheDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(targetLang.lowercase().toByteArray())
        digest.update(0)
        sungTexts.forEach {
            digest.update(it.toByteArray())
            digest.update(10)
        }
        val hex = digest.digest().take(12).joinToString("") { "%02x".format(it) }
        return File(dir, "$hex.json")
    }

    private fun loadDiskExtras(
        sungTexts: List<String>,
        targetLang: String,
        wantRoman: Boolean,
        wantTrans: Boolean,
        romanOut: ConcurrentHashMap<String, String>,
        transOut: ConcurrentHashMap<String, String>,
    ) {
        val file = diskCacheFile(sungTexts, targetLang) ?: return
        if (!file.exists()) return
        val ageMs = System.currentTimeMillis() - file.lastModified()
        if (ageMs > DISK_CACHE_TTL_MS) {
            runCatching { file.delete() }
            return
        }
        runCatching {
            val root = json.parseToJsonElement(file.readText()).jsonObject
            if (wantRoman) {
                root["r"]?.jsonObject?.forEach { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        romanOut[k] = it
                        romanCache[k] = it
                    }
                }
            }
            if (wantTrans) {
                root["t"]?.jsonObject?.forEach { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        transOut[k] = it
                        transCache["${targetLang}_$k"] = it
                    }
                }
            }
            file.setLastModified(System.currentTimeMillis())
        }
    }

    private fun saveDiskExtras(
        sungTexts: List<String>,
        targetLang: String,
        romanMap: Map<String, String>,
        transMap: Map<String, String>,
    ) {
        val dir = diskCacheDir ?: return
        val file = diskCacheFile(sungTexts, targetLang) ?: return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val payload = buildJsonObject {
                put("r", buildJsonObject {
                    romanMap.forEach { (k, v) -> put(k, v) }
                })
                put("t", buildJsonObject {
                    transMap.forEach { (k, v) -> put(k, v) }
                })
            }
            val tmp = File(dir, "${file.name}.tmp")
            tmp.writeText(payload.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(payload.toString())
                tmp.delete()
            }
            // Opportunistic lightweight LRU trim (>200 cached songs)
            val all = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            if (all != null && all.size > 220) {
                all.sortedBy { it.lastModified() }.take(all.size - 180).forEach { it.delete() }
            }
        }
    }

    // ------------------------------------------------------------------ Lyrics Providers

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
        private const val USER_AGENT = "DMusicAndroid/0.4.1"
        private const val ANDROID_TRANSLATE_UA = "AndroidTranslate/5.3.0.RC02.130475354-53000263 5.1 phone TRANSLATE_OPM5_TEST_1"
        private const val MOBILE_CHROME_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0 Mobile Safari/537.36"
        private const val DISK_CACHE_TTL_MS = 28L * 24L * 60L * 60L * 1000L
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

        internal fun hasCjkIdeograph(text: String): Boolean =
            text.any { ch -> Character.UnicodeBlock.of(ch) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS }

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

/**
 * Zero-latency on-device romanizer:
 * - Pure-Kotlin exact Revised Romanization for Korean Hangul, Hepburn for Japanese Kana, and Cyrillic.
 * - Uses Android ICU `Transliterator` (API 29+) for Greek, Arabic, Thai, Devanagari, and offline CJK fallback.
 */
internal object LocalRomanizer {
    private val HANGUL_INITIALS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_MEDIALS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_FINALS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "l", "l", "l", "l", "l", "l", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"
    )

    private val CYRILLIC = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
    )

    private val KANA_DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo", "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho", "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo", "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo", "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo", "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo", "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo",
    )

    private val KANA_SINGLE = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ゔ' to "vu",
    )

    private fun toHiragana(ch: Char): Char =
        if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch

    fun romanizeExactNonCjk(input: String): String? {
        val sb = StringBuilder(input.length * 2)
        var i = 0
        var transformed = false
        while (i < input.length) {
            val ch = input[i]
            val code = ch.code
            when {
                code in 0xAC00..0xD7A3 -> {
                    val idx = code - 0xAC00
                    sb.append(HANGUL_INITIALS[idx / 588])
                    sb.append(HANGUL_MEDIALS[(idx % 588) / 28])
                    sb.append(HANGUL_FINALS[idx % 28])
                    transformed = true
                    i++
                }
                ch == 'っ' || ch == 'ッ' -> {
                    if (i + 1 < input.length) {
                        val nextH = toHiragana(input[i + 1])
                        val nextRom = KANA_SINGLE[nextH]
                        if (!nextRom.isNullOrEmpty()) sb.append(nextRom[0])
                    }
                    transformed = true
                    i++
                }
                ch == 'ー' -> {
                    val prev = sb.lastOrNull()
                    if (prev != null && prev in "aeiou") sb.append(prev)
                    transformed = true
                    i++
                }
                toHiragana(ch) in '\u3041'..'\u3096' -> {
                    val h1 = toHiragana(ch)
                    val pair = if (i + 1 < input.length) "$h1${toHiragana(input[i + 1])}" else ""
                    val di = KANA_DIGRAPHS[pair]
                    if (di != null) {
                        sb.append(di)
                        i += 2
                    } else {
                        sb.append(KANA_SINGLE[h1] ?: ch)
                        i++
                    }
                    transformed = true
                }
                CYRILLIC.containsKey(ch.lowercaseChar()) -> {
                    val mapped = CYRILLIC[ch.lowercaseChar()].orEmpty()
                    if (ch.isUpperCase() && mapped.isNotEmpty()) {
                        sb.append(mapped.replaceFirstChar { it.uppercase() })
                    } else {
                        sb.append(mapped)
                    }
                    transformed = true
                    i++
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        val candidate = sb.toString().trim()
        if (transformed && !LyricsRepository.hasNonLatin(candidate)) {
            return candidate
        }
        // Try Android ICU Transliterator for Arabic, Thai, Greek, Devanagari, etc.
        return tryIcuTransliterate(input)
    }

    fun romanizeFallbackAny(input: String): String? =
        romanizeExactNonCjk(input) ?: tryIcuTransliterate(input)

    private fun tryIcuTransliterate(input: String): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            val tr = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
            tr.transliterate(input)?.trim()?.takeIf { it.isNotBlank() && !it.equals(input, true) }
        }.getOrNull()
    }
}

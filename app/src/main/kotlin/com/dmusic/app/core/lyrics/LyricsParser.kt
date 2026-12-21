package com.dmusic.app.core.lyrics

import com.dmusic.app.core.model.LyricLine
import com.dmusic.app.core.model.LyricPart
import com.dmusic.app.core.model.LyricProvider
import com.dmusic.app.core.model.LyricSync
import com.dmusic.app.core.model.LyricsData
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import kotlin.math.roundToInt

/**
 * Parses Apple-style TTML (syllable/word-synced with preserved inter-span whitespace,
 * background vocals `x-bg`, multi-agent `v1`/`v2`/`v1000`), Enhanced LRC (`<mm:ss.xx>`),
 * Standard LRC (`[mm:ss.xx]`), and plain text lyrics.
 */
object LyricsParser {
    private const val INSTRUMENTAL_GAP_MS = 5000
    private val LINE_TAG_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG_REGEX = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    data class TtmlResult(
        val lines: List<LyricLine>,
        val wordSynced: Boolean,
        val language: String?,
        val songwriters: List<String>,
    )

    fun parseTtml(xml: String, songDurationMs: Int): TtmlResult {
        val lines = mutableListOf<LyricLine>()
        val songwriters = mutableListOf<String>()
        var language: String? = null

        runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var currentSection: String? = null
            var inSongwriter = false
            var inP = false
            var pStartMs = 0
            var pEndMs = 0
            var pAgent: String? = null
            val pText = StringBuilder()
            val pParts = mutableListOf<LyricPart>()

            var spanDepth = 0
            var bgDepth = 0
            var activeSpanStart: Int? = null
            var activeSpanEnd: Int? = null
            var activeSpanBg = false
            val spanBuf = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':').lowercase()
                        when (tag) {
                            "tt" -> {
                                language = attr(parser, "xml:lang") ?: attr(parser, "lang")
                            }
                            "songwriter" -> inSongwriter = true
                            "div" -> {
                                currentSection = attr(parser, "itunes:songPart") ?: attr(parser, "songPart") ?: currentSection
                            }
                            "p" -> {
                                inP = true
                                pStartMs = parseTtmlTimeMs(attr(parser, "begin")) ?: 0
                                pEndMs = parseTtmlTimeMs(attr(parser, "end")) ?: -1
                                pAgent = attr(parser, "ttm:agent") ?: attr(parser, "agent")
                                pText.clear()
                                pParts.clear()
                                spanDepth = 0
                                bgDepth = 0
                                activeSpanStart = null
                                activeSpanEnd = null
                            }
                            "span" -> if (inP) {
                                spanDepth++
                                val role = attr(parser, "ttm:role") ?: attr(parser, "role")
                                if (role == "x-bg") {
                                    bgDepth++
                                }
                                val b = parseTtmlTimeMs(attr(parser, "begin"))
                                val e = parseTtmlTimeMs(attr(parser, "end"))
                                if (b != null) {
                                    activeSpanStart = b
                                    activeSpanEnd = e ?: b
                                    activeSpanBg = bgDepth > 0
                                    spanBuf.clear()
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val txt = parser.text.orEmpty()
                        if (inSongwriter && txt.isNotBlank()) {
                            songwriters.add(txt.trim())
                        } else if (inP) {
                            if (activeSpanStart != null) {
                                spanBuf.append(txt)
                            } else if (txt.isNotEmpty()) {
                                // CRITICAL FIX: Preserve spaces between </span> and <span>!
                                // Apple TTML places spaces OUTSIDE timed spans: `<span>Siapakah</span> <span>aku</span>`
                                val hasSpace = txt.any { it.isWhitespace() }
                                if (hasSpace && pParts.isNotEmpty()) {
                                    val lastIdx = pParts.lastIndex
                                    val last = pParts[lastIdx]
                                    if (!last.text.endsWith(" ")) {
                                        pParts[lastIdx] = last.copy(text = last.text + " ")
                                    }
                                }
                                if (txt.isNotBlank()) {
                                    pText.append(txt)
                                } else if (hasSpace && pText.isNotEmpty() && !pText.endsWith(" ")) {
                                    pText.append(' ')
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':').lowercase()
                        when (tag) {
                            "songwriter" -> inSongwriter = false
                            "span" -> if (inP) {
                                if (activeSpanStart != null) {
                                    val word = spanBuf.toString()
                                    if (word.isNotEmpty()) {
                                        val start = activeSpanStart
                                        val end = activeSpanEnd ?: start
                                        pParts.add(
                                            LyricPart(
                                                startMs = start,
                                                durationMs = (end - start).coerceAtLeast(0),
                                                text = word,
                                                isBackground = activeSpanBg,
                                            )
                                        )
                                        if (!activeSpanBg) {
                                            pText.append(word)
                                        }
                                    }
                                    activeSpanStart = null
                                    activeSpanEnd = null
                                    spanBuf.clear()
                                }
                                if (bgDepth > 0 && spanDepth == bgDepth) {
                                    bgDepth--
                                }
                                spanDepth = (spanDepth - 1).coerceAtLeast(0)
                            }
                            "p" -> if (inP) {
                                inP = false
                                val cleanText = pText.toString().replace(Regex("\\s+"), " ").trim()
                                    .ifEmpty { pParts.joinToString("") { it.text }.replace(Regex("\\s+"), " ").trim() }
                                if (cleanText.isNotEmpty()) {
                                    val dur = if (pEndMs >= pStartMs) pEndMs - pStartMs else -1
                                    val fixedParts = ensurePartSpaces(pParts, cleanText)
                                    lines.add(
                                        LyricLine(
                                            startMs = pStartMs,
                                            durationMs = dur,
                                            text = cleanText,
                                            parts = fixedParts,
                                            agent = pAgent,
                                            section = currentSection,
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }

        val sorted = lines.sortedBy { it.startMs }
        val finalLines = insertInstrumentals(sorted, songDurationMs)
        val wordSynced = finalLines.any { !it.isInstrumental && it.parts.any { p -> p.durationMs > 0 } }
        return TtmlResult(finalLines, wordSynced, language, songwriters.distinct())
    }

    /**
     * Double-checks that word-level parts preserve whitespace boundaries found in `cleanText`,
     * while never inserting artificial spaces inside syllable splits or CJK text.
     */
    internal fun ensurePartSpaces(parts: List<LyricPart>, cleanText: String): List<LyricPart> {
        if (parts.size <= 1) return parts
        val out = parts.toMutableList()
        var cursor = 0
        for (i in 0 until out.size - 1) {
            val p = out[i]
            if (p.isBackground) continue
            val trimmed = p.text.trim()
            if (trimmed.isEmpty()) continue
            val found = cleanText.indexOf(trimmed, cursor)
            if (found >= 0) {
                cursor = found + trimmed.length
                val nextCharIsSpace = cursor < cleanText.length && cleanText[cursor].isWhitespace()
                val nextPart = out[i + 1]
                if (nextCharIsSpace && !p.text.endsWith(" ") && !nextPart.text.startsWith(" ")) {
                    out[i] = p.copy(text = p.text + " ")
                }
            }
        }
        return out
    }

    /**
     * Generates script-aware karaoke timing parts so BOTH line-synced lyrics (Japanese,
     * Chinese, Russian, Korean, Latin) AND romanization sweep smoothly in Karaoke Wave:
     * - CJK / Japanese / Chinese lines (with no inter-word spaces) split into fine 1–2 char
     *   glyph clusters so every character sweeps smoothly left-to-right!
     * - Space-delimited scripts (Russian, Korean, Indonesian, English, etc.) split per word
     *   while preserving exact spacing.
     */
    fun buildTimedPartsForText(text: String, startMs: Int, durationMs: Int): List<LyricPart> {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || durationMs <= 0) return emptyList()

        val cjkCount = trimmed.count { isCjkChar(it) }
        val spaceCount = trimmed.count { it.isWhitespace() }
        val useCharClusters = cjkCount >= 3 && spaceCount < (trimmed.length / 6).coerceAtLeast(1)

        val chunks: List<String> = if (useCharClusters) {
            buildCjkClusters(trimmed)
        } else {
            val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
            words.mapIndexed { idx, w -> if (idx < words.lastIndex) "$w " else w }
        }
        if (chunks.isEmpty()) return emptyList()

        val totalWeight = chunks.sumOf { it.trim().length.coerceAtLeast(1) }.coerceAtLeast(1)
        var elapsed = 0
        return chunks.mapIndexed { idx, chunk ->
            val w = chunk.trim().length.coerceAtLeast(1)
            val remaining = (durationMs - elapsed).coerceAtLeast(60)
            val partDur = if (idx == chunks.lastIndex) {
                remaining
            } else {
                ((w.toDouble() / totalWeight) * durationMs).roundToInt().coerceAtLeast(65)
            }
            val partStart = startMs + elapsed
            elapsed += partDur
            LyricPart(startMs = partStart, durationMs = partDur, text = chunk)
        }
    }

    private fun isCjkChar(ch: Char): Boolean {
        val block = Character.UnicodeBlock.of(ch)
        return block == Character.UnicodeBlock.HIRAGANA ||
            block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS
    }

    private fun buildCjkClusters(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (isCjkChar(ch)) {
                // Keep small kana / prolonged sound mark / punctuation attached to preceding glyph
                val sb = StringBuilder().append(ch)
                i++
                while (i < text.length && isAttachableKanaOrPunct(text[i])) {
                    sb.append(text[i])
                    i++
                }
                out.add(sb.toString())
            } else if (ch.isWhitespace()) {
                if (out.isNotEmpty() && !out.last().endsWith(" ")) {
                    out[out.lastIndex] = out.last() + " "
                }
                i++
            } else {
                // Keep contiguous Latin/number word together inside mixed Japanese lines (e.g. "welcome")
                val sb = StringBuilder()
                while (i < text.length && !isCjkChar(text[i]) && !text[i].isWhitespace()) {
                    sb.append(text[i])
                    i++
                }
                if (i < text.length && text[i].isWhitespace()) {
                    sb.append(' ')
                    i++
                }
                out.add(sb.toString())
            }
        }
        return out
    }

    private fun isAttachableKanaOrPunct(ch: Char): Boolean =
        ch in "ゃゅょぁぃぅぇぉっャュョァィゥェォッー〜、。！？!?.,)）」』"

    fun parseLrc(text: String, songDurationMs: Int): List<LyricLine> {
        val raw = mutableListOf<LyricLine>()
        for (rawLine in text.lineSequence()) {
            val matches = LINE_TAG_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val contentStart = matches.last().range.last + 1
            val content = rawLine.substring(contentStart).trim()
            if (content.isEmpty()) continue

            val wordMatches = WORD_TAG_REGEX.findAll(content).toList()
            for (m in matches) {
                val lineStart = matchToMs(m)
                if (wordMatches.isNotEmpty()) {
                    val parts = mutableListOf<LyricPart>()
                    val plain = StringBuilder()
                    wordMatches.forEachIndexed { idx, wm ->
                        val start = matchToMs(wm)
                        val textStart = wm.range.last + 1
                        val textEnd = wordMatches.getOrNull(idx + 1)?.range?.first ?: content.length
                        val wordText = content.substring(textStart, textEnd)
                        val nextStart = wordMatches.getOrNull(idx + 1)?.let(::matchToMs) ?: (start + 450)
                        if (wordText.isNotEmpty()) {
                            parts.add(LyricPart(start, (nextStart - start).coerceAtLeast(0), wordText))
                            plain.append(wordText)
                        }
                    }
                    val lineEnd = parts.maxOfOrNull { it.endMs } ?: (lineStart + 4000)
                    raw.add(
                        LyricLine(
                            startMs = lineStart,
                            durationMs = (lineEnd - lineStart).coerceAtLeast(0),
                            text = plain.toString().trim(),
                            parts = parts,
                        )
                    )
                } else {
                    raw.add(LyricLine(startMs = lineStart, durationMs = -1, text = content))
                }
            }
        }
        val sorted = raw.sortedBy { it.startMs }
        return insertInstrumentals(sorted, songDurationMs)
    }

    fun parsePlain(text: String): List<LyricLine> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(startMs = 0, durationMs = 0, text = it) }
            .toList()

    fun buildLyricsData(
        provider: LyricProvider,
        lines: List<LyricLine>,
        language: String? = null,
        songwriters: List<String> = emptyList(),
    ): LyricsData? {
        if (lines.none { !it.isInstrumental && it.text.isNotBlank() }) return null
        val sync = when {
            lines.any { !it.isInstrumental && it.parts.any { p -> p.durationMs > 0 } } -> LyricSync.Word
            lines.all { it.startMs == 0 } -> LyricSync.None
            else -> LyricSync.Line
        }
        return LyricsData(lines = lines, sync = sync, provider = provider, language = language, songwriters = songwriters)
    }

    internal fun insertInstrumentals(input: List<LyricLine>, songMs: Int): List<LyricLine> {
        if (input.isEmpty()) return emptyList()
        val fixed = input.mapIndexed { idx, line ->
            if (line.durationMs < 0) {
                val nextStart = input.getOrNull(idx + 1)?.startMs ?: songMs.coerceAtLeast(line.startMs + 4000)
                line.copy(durationMs = (nextStart - line.startMs).coerceAtLeast(0))
            } else line
        }
        val out = ArrayList<LyricLine>(fixed.size + 4)
        if (fixed.first().startMs > INSTRUMENTAL_GAP_MS) {
            out.add(LyricLine(startMs = 0, durationMs = fixed.first().startMs, text = "", isInstrumental = true))
        }
        val lastEnd = fixed.maxOf { it.endMs }
        for (i in fixed.indices) {
            out.add(fixed[i])
            if (i + 1 < fixed.size) {
                val gapStart = fixed[i].endMs
                val gapDur = fixed[i + 1].startMs - gapStart
                if (gapDur > INSTRUMENTAL_GAP_MS) {
                    out.add(LyricLine(startMs = gapStart, durationMs = gapDur, text = "", isInstrumental = true))
                }
            }
        }
        if (songMs - lastEnd > INSTRUMENTAL_GAP_MS) {
            out.add(LyricLine(startMs = lastEnd, durationMs = songMs - lastEnd, text = "", isInstrumental = true))
        }
        return out
    }

    internal fun parseTtmlTimeMs(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        if (s.endsWith("ms")) return s.dropLast(2).toDoubleOrNull()?.roundToInt()
        if (s.endsWith("s")) return s.dropLast(1).toDoubleOrNull()?.times(1000.0)?.roundToInt()
        val parts = s.split(':')
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1000.0)?.roundToInt()
            2 -> {
                val min = parts[0].toIntOrNull() ?: return null
                val sec = parts[1].toDoubleOrNull() ?: return null
                ((min * 60.0 + sec) * 1000.0).roundToInt()
            }
            3 -> {
                val hr = parts[0].toIntOrNull() ?: return null
                val min = parts[1].toIntOrNull() ?: return null
                val sec = parts[2].toDoubleOrNull() ?: return null
                ((hr * 3600.0 + min * 60.0 + sec) * 1000.0).roundToInt()
            }
            else -> null
        }
    }

    private fun matchToMs(m: MatchResult): Int {
        val min = m.groupValues[1].toIntOrNull() ?: 0
        val sec = m.groupValues[2].toIntOrNull() ?: 0
        val fracRaw = m.groupValues[3]
        val ms = when (fracRaw.length) {
            0 -> 0
            1 -> fracRaw.toInt() * 100
            2 -> fracRaw.toInt() * 10
            else -> fracRaw.take(3).toInt()
        }
        return (min * 60 + sec) * 1000 + ms
    }

    private fun attr(parser: XmlPullParser, name: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i) == name) return parser.getAttributeValue(i)
        }
        return null
    }
}

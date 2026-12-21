package com.aeri.music

import com.aeri.music.core.cipher.EjsCipherSolver
import com.aeri.music.core.database.DanzyDatabase
import com.aeri.music.core.designsystem.AeriFonts
import com.aeri.music.core.designsystem.AeriThemeCatalog
import com.aeri.music.core.designsystem.BackdropMode
import com.aeri.music.core.designsystem.CoverShape
import com.aeri.music.core.designsystem.TranslationLanguages
import com.aeri.music.core.designsystem.parseHexColor
import com.aeri.music.core.innertube.InnerTubePlayerClient
import com.aeri.music.core.innertube.YtmApiClient
import com.aeri.music.core.innertube.YtmParser
import com.aeri.music.core.innertube.YtmRepository
import com.aeri.music.core.jam.JamClient
import com.aeri.music.core.lyrics.LyricsParser
import com.aeri.music.core.lyrics.LyricsRepository
import com.aeri.music.core.model.GoogleSession
import com.aeri.music.core.model.Link
import com.aeri.music.core.model.LyricLine
import com.aeri.music.core.model.LyricPart
import com.aeri.music.core.model.LyricProvider
import com.aeri.music.core.model.LyricSync
import com.aeri.music.core.model.LyricsData
import com.aeri.music.core.model.Thumb
import com.aeri.music.core.model.Track
import com.aeri.music.core.model.pickThumb
import com.aeri.music.core.model.sizedImageUrl
import com.aeri.music.core.player.TenBandEqAudioProcessor
import com.aeri.music.core.updater.AppUpdater
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parity tests mirroring ytm-rs's core unit tests across InnerTube, Auth, Cipher,
 * Lyrics, Jam, and Theme preset parsing.
 */
class YtmParityTest {

    @Test
    fun sapisidHashAndCookieRotationMatchYtmRs() {
        val session = GoogleSession(cookie = "SID=a; __Secure-1PSIDTS=old; SAPISID=test_key")
        assertTrue(session.hasAuthCookie)
        val auth = YtmApiClient.buildSapisidAuth(session, "https://music.youtube.com", timestampSec = 1_700_000_000L)
        assertTrue(auth.startsWith("SAPISIDHASH 1700000000_"))

        val updated = YtmApiClient.updateCookies(
            session,
            listOf(
                "__Secure-1PSIDTS=newval; Domain=.youtube.com; Path=/; Expires=Thu, 28-Oct-2029 02:22:00 GMT; Secure",
                "SIDCC=fresh; Domain=.youtube.com; Expires=Thu, 28-Oct-2029 02:22:00 GMT",
                "SID=gone; Domain=.youtube.com; Expires=Fri, 02-Feb-2020 02:22:00 GMT",
                "SAPISID=; Domain=.youtube.com",
                "SAPISID=x; Domain=.youtube.com; Max-Age=0",
                "YSC=hostonly; Path=/",
            ),
        )
        assertNotNull(updated)
        assertEquals("SID=a; __Secure-1PSIDTS=newval; SAPISID=test_key; SIDCC=fresh", updated!!.cookie)
    }

    @Test
    fun extractsPlayerIdAndSignatureTimestamp() {
        val iframe = """var a='https:\/\/www.youtube.com\/s\/player\/5203c085\/www-widgetapi.vflset';"""
        assertEquals("5203c085", EjsCipherSolver.extractPlayerId(iframe))
        assertEquals(20732, EjsCipherSolver.extractSignatureTimestamp("x={a:1,signatureTimestamp:20732,b:2}"))
        assertEquals(20733, EjsCipherSolver.extractSignatureTimestamp("sts:123,sts:20733"))
    }

    @Test
    fun picksOriginalTrackFromDubbedHlsMasterPlaylist() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:URI="https://m/234/ar",TYPE=AUDIO,GROUP-ID="234",LANGUAGE="ar",NAME="Arabic - dubbed",YT-EXT-AUDIO-CONTENT-ID="ar.3",DEFAULT=NO
            #EXT-X-MEDIA:URI="https://m/234/en",TYPE=AUDIO,GROUP-ID="234",LANGUAGE="en-US",NAME="American English - original",YT-EXT-AUDIO-CONTENT-ID="en-US.4",DEFAULT=NO
        """.trimIndent()
        assertEquals("https://m/234/en", InnerTubePlayerClient.pickHlsAudioPlaylist(master, "234", "en-US.4"))
        assertEquals("https://m/234/ar", InnerTubePlayerClient.pickHlsAudioPlaylist(master, "234", null))
    }

    @Test
    fun parsesLrcWithWordTimingAndInstrumentalGaps() {
        val lrc = """
            [00:10.00]<00:10.00>Hello <00:10.50>world
            [00:25.00]Second line after long break
        """.trimIndent()
        val lines = LyricsParser.parseLrc(lrc, songDurationMs = 35_000)
        // Intro gap (0..10s), line 1, mid gap, line 2
        assertTrue(lines.first().isInstrumental)
        val firstSung = lines.first { !it.isInstrumental }
        assertEquals(10_000, firstSung.startMs)
        assertEquals(2, firstSung.parts.size)
        assertEquals("Hello ", firstSung.parts[0].text)
        assertTrue(lines.count { it.isInstrumental } >= 2)
    }

    @Test
    fun parsesTtmlTimestamps() {
        assertEquals(12_340, LyricsParser.parseTtmlTimeMs("00:12.340"))
        assertEquals(3_661_500, LyricsParser.parseTtmlTimeMs("1:01:01.5"))
        assertEquals(4_200, LyricsParser.parseTtmlTimeMs("4.2s"))
    }

    @Test
    fun normalizesJamRoomCodesAndValidatesVideoIds() {
        assertEquals("ABC234", JamClient.normalizeCode("abc-234"))
        assertEquals("ABC234", JamClient.normalizeCode("JMAB-C234"))
        assertNull(JamClient.normalizeCode("0O1ILX"))
        assertTrue(JamClient.isValidVideoId("dQw4w9WgXcQ"))
        assertFalse(JamClient.isValidVideoId("short"))
    }

    @Test
    fun parsesThemePresetJsonAndColors() {
        val sample = """
            {
              "id": "spinning-record",
              "name": "Spinning Record",
              "accent": "#fa586a",
              "background": { "mode": "kawarp", "solid": "#0c0a0e" },
              "cover": { "shape": "record", "spin_secs": 45 }
            }
        """.trimIndent()
        val preset = AeriThemeCatalog.parsePreset(Json.parseToJsonElement(sample).jsonObject)
        assertEquals("spinning-record", preset.id)
        assertEquals(BackdropMode.Kawarp, preset.bgMode)
        assertEquals(CoverShape.Record, preset.coverShape)
        assertEquals(45f, preset.coverSpinSecs)
        assertNotNull(parseHexColor("#fa586a"))
        assertNotNull(parseHexColor("#fa586a80"))
    }

    @Test
    fun imageHelpersMatchYtmRsSizing() {
        val thumbs = listOf(
            Thumb("small", 480, 480),
            Thumb("wide", 1280, 720),
        )
        assertEquals("wide", pickThumb(thumbs, 600)?.url)
        assertEquals(
            "https://yt3.ggpht.com/abc=w544-h544-p-l90-rj",
            sizedImageUrl("https://yt3.ggpht.com/abc=w120-h120-p-l90-rj", 544),
        )
        assertEquals(205, YtmParser.parseDurationSec("3:25"))
        assertEquals(3665, YtmParser.parseDurationSec("1:01:05"))
    }

    @Test
    fun historyPlayCountAndEqPresetsMatchRules() {
        // 3-minute song: 90s counts, 80s does not; short 20s clip never counts
        assertTrue(DanzyDatabase.countsAsPlay(heardMs = 95_000L, durationMs = 180_000L))
        assertFalse(DanzyDatabase.countsAsPlay(heardMs = 80_000L, durationMs = 180_000L))
        assertFalse(DanzyDatabase.countsAsPlay(heardMs = 20_000L, durationMs = 20_000L))
        // 10-minute song: 4 minutes (240s) is enough
        assertTrue(DanzyDatabase.countsAsPlay(heardMs = 240_000L, durationMs = 600_000L))

        assertEquals(10, TenBandEqAudioProcessor.BAND_FREQS_HZ.size)
        assertTrue(TenBandEqAudioProcessor.PRESETS.all { it.gainsDb.size == 10 })
    }

    @Test
    fun preservesInterWordSpacesInTtmlPartsAndBuildsRomanjiWave() {
        // Reproduces Screenshot 2 ("Siapakahakusebenarnya" -> "Siapakah aku sebenarnya")
        val rawParts = listOf(
            LyricPart(1000, 400, "Siapakah"),
            LyricPart(1400, 300, "aku"),
            LyricPart(1700, 600, "sebenarnya"),
        )
        val fixed = LyricsParser.ensurePartSpaces(rawParts, "Siapakah aku sebenarnya")
        assertEquals("Siapakah aku sebenarnya", fixed.joinToString("") { it.text })

        // Verify proportional Karaoke Wave timing parts for Romanji line
        val romParts = LyricsParser.buildTimedPartsForText("Mata dareka ga totsuzen", 10_000, 4_000)
        assertEquals(4, romParts.size)
        assertEquals("Mata dareka ga totsuzen", romParts.joinToString("") { it.text })
        assertEquals(10_000, romParts.first().startMs)
        assertTrue(romParts.all { it.durationMs >= 80 })
    }

    @Test
    fun splitsBatchRomanizationOneToOneAndDetectsSameLanguage() {
        // Reproduces Screenshot 1 (batch delimiter must preserve 1-to-1 line alignment)
        val raw = "Mata dareka ga ; Jiken no yokan ； Kono machi ni wa"
        val split = LyricsRepository.splitBatchResult(raw)
        assertEquals(listOf("Mata dareka ga", "Jiken no yokan", "Kono machi ni wa"), split)

        // Strict non-Latin detection so Indonesian/English lines aren't sent for romanization
        assertFalse(LyricsRepository.hasNonLatin("Siapakah aku sebenarnya"))
        assertTrue(LyricsRepository.hasNonLatin("また誰かが突然ドアをたたく"))
        assertTrue(LyricsRepository.hasNonLatin("사랑해요"))

        // Prevent redundant id -> id translation
        assertTrue(LyricsRepository.sameLanguage("id", "id"))
        assertTrue(LyricsRepository.sameLanguage("in-ID", "id"))
        assertFalse(LyricsRepository.sameLanguage("ja", "id"))
    }

    @Test
    fun offlineKaraokeLyricsJsonRoundTripAndTranslationCatalog() {
        val original = LyricsData(
            lines = listOf(
                LyricLine(
                    startMs = 12_000,
                    durationMs = 3_500,
                    text = "また誰かが突然ドアをたたく",
                    parts = listOf(LyricPart(12_000, 1_500, "また誰かが"), LyricPart(13_500, 2_000, "突然ドアをたたく")),
                    romanization = "Mata dareka ga totsuzen doa o tataku",
                    translation = "Seseorang tiba-tiba mengetuk pintu lagi",
                ),
            ),
            sync = LyricSync.Word,
            provider = LyricProvider.UnisonWord,
            language = "ja",
        )
        val encoded = Json.encodeToString(LyricsData.serializer(), original)
        val decoded = Json.decodeFromString(LyricsData.serializer(), encoded)
        assertEquals(original, decoded)

        assertTrue(TranslationLanguages.ALL.size >= 35)
        assertTrue(TranslationLanguages.labelFor("jv").contains("Basa Jawa"))
        assertEquals(androidx.compose.ui.text.font.FontFamily.Serif, AeriFonts.resolve("Serif"))
        assertEquals(androidx.compose.ui.text.font.FontFamily.Monospace, AeriFonts.resolve("Monospace"))
        assertEquals(androidx.compose.ui.text.font.FontFamily.Cursive, AeriFonts.resolve("Cursive"))
    }

    @Test
    fun buildsPerCharacterKaraokeForCjkAndPerWordForRussianAndParsesSse() {
        // Japanese without spaces MUST split into fine character clusters (not 1 single static chunk!)
        val jpParts = LyricsParser.buildTimedPartsForText("迷わずに今矛盾だらけの世界を", 10_000, 4_000)
        assertTrue(jpParts.size >= 10)
        assertEquals("迷わずに今矛盾だらけの世界を", jpParts.joinToString("") { it.text })

        // Russian splits cleanly word-by-word preserving spaces
        val ruParts = LyricsParser.buildTimedPartsForText("Ты мне снилась этой ночью", 20_000, 3_000)
        assertEquals(5, ruParts.size)
        assertEquals("Ты мне снилась этой ночью", ruParts.joinToString("") { it.text })

        // Better Lyrics SSE parser decodes LRCLib & metadata events
        val sse = """
            event: metadata
            data: {"duration": 240}

            event: lyrics
            data: {"provider":"lrclib","results":{"synced":"[00:10.00]Ignite\n[00:15.00]迷わずに今"}}
        """.trimIndent()
        val parsed = LyricsRepository.parseBetterLyricsSse(sse, 200_000)
        assertEquals(1, parsed.size)
        assertEquals(LyricProvider.LrclibSynced, parsed.first().provider)
    }

    @Test
    fun comparesReleaseVersionsAndSoftLimitsAudioCleanly() {
        assertTrue(AppUpdater.isNewerVersion("v0.2-beta", "0.1-beta"))
        assertTrue(AppUpdater.isNewerVersion("v0.1.0", "0.1-beta"))
        assertTrue(AppUpdater.isNewerVersion("v1.0.0", "0.1-beta"))
        assertFalse(AppUpdater.isNewerVersion("v0.1-beta", "0.1-beta"))
        assertFalse(AppUpdater.isNewerVersion("v0.1-alpha", "0.1-beta"))

        // Soft-limiter keeps normal audio untouched and prevents clipping on loud peaks
        assertEquals(0.5, TenBandEqAudioProcessor.softLimit(0.5), 1e-6)
        assertTrue(TenBandEqAudioProcessor.softLimit(2.5) in 0.95..0.999)
        assertTrue(TenBandEqAudioProcessor.softLimit(-2.5) in -0.999..-0.95)
    }

    @Test
    fun officialMusicVideoMatcherRejectsShortTrailersCoversAndUgc() {
        val song = Track(
            id = "song0000001",
            title = "Innocence",
            artists = listOf(Link("Eir Aoi", "UC123")),
            durationSec = 277, // 4:37
            musicVideo = false,
        )
        val officialFullMv = Track(
            id = "mv000000001",
            title = "Eir Aoi - Innocence (Official Music Video)",
            artists = listOf(Link("Eir Aoi", "UC123")),
            durationSec = 285, // 4:45
            musicVideo = true,
        )
        val shortTrailer = Track(
            id = "mv000000002",
            title = "Innocence (Short Ver.)",
            artists = listOf(Link("Eir Aoi", "UC123")),
            durationSec = 97, // 1:37
            musicVideo = true,
        )
        val unofficialCover = Track(
            id = "mv000000003",
            title = "Innocence (Piano Cover)",
            artists = listOf(Link("Eir Aoi", "UC123")),
            durationSec = 275,
            musicVideo = true,
        )
        val ugcUpload = Track(
            id = "mv000000004",
            title = "Innocence",
            artists = listOf(Link("Eir Aoi", "UC123")),
            durationSec = 277,
            musicVideo = false, // UGC, NOT MUSIC_VIDEO_TYPE_OMV
        )
        val wrongArtist = Track(
            id = "mv000000005",
            title = "Innocence (Official Music Video)",
            artists = listOf(Link("Someone Else", "UC999")),
            durationSec = 277,
            musicVideo = true,
        )

        assertTrue(YtmRepository.isOfficialVideoMatch(officialFullMv, song))
        assertFalse(YtmRepository.isOfficialVideoMatch(shortTrailer, song))
        assertFalse(YtmRepository.isOfficialVideoMatch(unofficialCover, song))
        assertFalse(YtmRepository.isOfficialVideoMatch(ugcUpload, song))
        assertFalse(YtmRepository.isOfficialVideoMatch(wrongArtist, song))
    }

    @Test
    fun searchRankingPrioritizesPopularOriginalOverRemixesAndCovers() {
        val remix = Track(
            id = "rem001",
            title = "Saat Kau Pergi (DJ Remix Full Bass Koplo)",
            artists = listOf(Link("DJ Remix ID")),
            plays = 15_000_000L,
        )
        val cover = Track(
            id = "cov002",
            title = "Saat Kau Pergi (Acoustic Cover)",
            artists = listOf(Link("Cover Band")),
            plays = 4_000_000L,
        )
        val original = Track(
            id = "orig003",
            title = "Saat Kau Pergi",
            artists = listOf(Link("Vagetoz")),
            plays = 32_000_000L,
        )
        val ranked = YtmRepository.rankSearchSongs("saat kau pergi", listOf(remix, cover, original))
        assertEquals("orig003", ranked.first().id)

        // And if the user explicitly searches for "remix", keep remix prioritized!
        val rankedRemix = YtmRepository.rankSearchSongs("saat kau pergi remix", listOf(original, remix))
        assertEquals("rem001", rankedRemix.first().id)
    }

    @Test
    fun parsesPodcastMultiRowEpisodesAndPlaysCounts() {
        val epJson = """
            {
              "title": { "runs": [{ "text": "Episode 12: Teknologi AI" }] },
              "subtitle": { "runs": [{ "text": "42 min" }] },
              "secondTitle": { "runs": [{ "text": "Tech Talk ID" }] },
              "onTap": { "watchEndpoint": { "videoId": "podEp123456" } }
            }
        """.trimIndent()
        val track = YtmParser.parseMultiRowItem(Json.parseToJsonElement(epJson).jsonObject)
        assertNotNull(track)
        assertEquals("podEp123456", track!!.id)
        assertEquals("Episode 12: Teknologi AI", track.title)
        assertEquals("Tech Talk ID", track.artistLine)
        assertEquals(2520, track.durationSec)

        assertEquals(45_000_000L, YtmParser.parsePlaysCount("45M plays"))
        assertEquals(12_000_000L, YtmParser.parsePlaysCount("12 jt kali diputar"))
        assertEquals(850_000L, YtmParser.parsePlaysCount("850K views"))

        assertTrue(com.aeri.music.core.updater.AppUpdater.isNewerVersion("v0.3.1-beta", "0.3-beta"))
        assertTrue(com.aeri.music.core.updater.AppUpdater.isNewerVersion("v0.3-beta", "0.2-beta"))
        assertFalse(com.aeri.music.core.updater.AppUpdater.isNewerVersion("v0.3.1-beta", "0.3.1-beta"))
    }
}

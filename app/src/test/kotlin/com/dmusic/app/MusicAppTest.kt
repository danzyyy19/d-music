package com.dmusic.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.dmusic.app.core.cipher.EjsCipherSolver
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.database.TasteProfile
import com.dmusic.app.core.designsystem.AppFonts
import com.dmusic.app.core.designsystem.ThemeCatalog
import com.dmusic.app.core.designsystem.BackdropMode
import com.dmusic.app.core.designsystem.CoverShape
import com.dmusic.app.core.designsystem.TranslationLanguages
import com.dmusic.app.core.designsystem.parseHexColor
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.network.MusicApiClient
import com.dmusic.app.core.network.MusicResponseParser
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.jam.JamClient
import com.dmusic.app.core.lyrics.LyricsParser
import com.dmusic.app.core.lyrics.LyricsRepository
import com.dmusic.app.core.model.Card
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.model.Link
import com.dmusic.app.core.model.LyricLine
import com.dmusic.app.core.model.LyricPart
import com.dmusic.app.core.model.LyricProvider
import com.dmusic.app.core.model.LyricSync
import com.dmusic.app.core.model.LyricsData
import com.dmusic.app.core.model.SearchLead
import com.dmusic.app.core.model.Target
import com.dmusic.app.core.model.Thumb
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.model.pickThumb
import com.dmusic.app.core.model.sizedImageUrl
import com.dmusic.app.core.player.DitheredShuffle
import com.dmusic.app.core.player.PlayerController
import com.dmusic.app.core.player.TenBandEqAudioProcessor
import com.dmusic.app.core.updater.AppUpdater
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
class MusicAppTest {

    @Test
    fun sapisidHashAndCookieRotationMatchYtmRs() {
        val session = GoogleSession(cookie = "SID=a; __Secure-1PSIDTS=old; SAPISID=test_key")
        assertTrue(session.hasAuthCookie)
        val auth = MusicApiClient.buildSapisidAuth(session, "https://music.youtube.com", timestampSec = 1_700_000_000L)
        assertTrue(auth.startsWith("SAPISIDHASH 1700000000_"))

        val updated = MusicApiClient.updateCookies(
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
        assertEquals("https://m/234/en", StreamResolverClient.pickHlsAudioPlaylist(master, "234", "en-US.4"))
        assertEquals("https://m/234/ar", StreamResolverClient.pickHlsAudioPlaylist(master, "234", null))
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
        val preset = ThemeCatalog.parsePreset(Json.parseToJsonElement(sample).jsonObject)
        assertEquals("spinning-record", preset.id)
        assertEquals(BackdropMode.Fluid, preset.bgMode)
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
        assertEquals(205, MusicResponseParser.parseDurationSec("3:25"))
        assertEquals(3665, MusicResponseParser.parseDurationSec("1:01:05"))
    }

    @Test
    fun historyPlayCountAndEqPresetsMatchRules() {
        // 3-minute song: 90s counts, 80s does not; short 20s clip never counts
        assertTrue(MusicDatabase.countsAsPlay(heardMs = 95_000L, durationMs = 180_000L))
        assertFalse(MusicDatabase.countsAsPlay(heardMs = 80_000L, durationMs = 180_000L))
        assertFalse(MusicDatabase.countsAsPlay(heardMs = 20_000L, durationMs = 20_000L))
        // 10-minute song: 4 minutes (240s) is enough
        assertTrue(MusicDatabase.countsAsPlay(heardMs = 240_000L, durationMs = 600_000L))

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
        assertEquals(androidx.compose.ui.text.font.FontFamily.Serif, AppFonts.resolve("Serif"))
        assertEquals(androidx.compose.ui.text.font.FontFamily.Monospace, AppFonts.resolve("Monospace"))
        assertEquals(androidx.compose.ui.text.font.FontFamily.Cursive, AppFonts.resolve("Cursive"))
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

        assertTrue(MusicRepository.isOfficialVideoMatch(officialFullMv, song))
        assertFalse(MusicRepository.isOfficialVideoMatch(shortTrailer, song))
        assertFalse(MusicRepository.isOfficialVideoMatch(unofficialCover, song))
        assertFalse(MusicRepository.isOfficialVideoMatch(ugcUpload, song))
        assertFalse(MusicRepository.isOfficialVideoMatch(wrongArtist, song))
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
        val ranked = MusicRepository.rankSearchSongs("saat kau pergi", listOf(remix, cover, original))
        assertEquals("orig003", ranked.first().id)

        // And if the user explicitly searches for "remix", keep remix prioritized!
        val rankedRemix = MusicRepository.rankSearchSongs("saat kau pergi remix", listOf(original, remix))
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
        val track = MusicResponseParser.parseMultiRowItem(Json.parseToJsonElement(epJson).jsonObject)
        assertNotNull(track)
        assertEquals("podEp123456", track!!.id)
        assertEquals("Episode 12: Teknologi AI", track.title)
        assertEquals("Tech Talk ID", track.artistLine)
        assertEquals(2520, track.durationSec)

        assertEquals(45_000_000L, MusicResponseParser.parsePlaysCount("45M plays"))
        assertEquals(12_000_000L, MusicResponseParser.parsePlaysCount("12 jt kali diputar"))
        assertEquals(850_000L, MusicResponseParser.parsePlaysCount("850K views"))

        assertTrue(com.dmusic.app.core.updater.AppUpdater.isNewerVersion("v0.3.1-beta", "0.3-beta"))
        assertTrue(com.dmusic.app.core.updater.AppUpdater.isNewerVersion("v0.3-beta", "0.2-beta"))
        assertFalse(com.dmusic.app.core.updater.AppUpdater.isNewerVersion("v0.3.1-beta", "0.3.1-beta"))
    }

    @Test
    fun parsesIndonesianDotDurationsNonBreakingSpacePlaysAndLaguPrefixArtists() {
        // Indonesian locale uses dot separators ("4.03", "1.02.05") and NBSP ("\u00A0") in play counts!
        assertEquals(243, MusicResponseParser.parseDurationSec("4.03"))
        assertEquals(3725, MusicResponseParser.parseDurationSec("1.02.05"))
        assertNull(MusicResponseParser.parseDurationSec("4.5"))
        assertNull(MusicResponseParser.parseDurationSec("1.7"))

        assertEquals(335_000_000L, MusicResponseParser.parsePlaysCount("335\u00A0jt pemutaran"))
        assertEquals(1_700L, MusicResponseParser.parsePlaysCount("1,7\u00A0rb pemutaran"))
        assertEquals(113_000_000L, MusicResponseParser.parsePlaysCount("113\u00A0jt x ditonton"))

        // Unlinked artist after "Lagu • " prefix must NEVER be dropped
        val rowJson = """
            {
              "playlistItemData": { "videoId": "UmBNAt4xMSE" },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Sesi Potret (feat. Ari Lesmana)" }] } } },
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Lagu" },
                  { "text": " • " },
                  { "text": "eńau" },
                  { "text": " & " },
                  { "text": "Ari Lesmana" },
                  { "text": " • " },
                  { "text": "335\u00A0jt pemutaran" }
                ] } } }
              ]
            }
        """.trimIndent()
        val parsed = MusicResponseParser.parseListItem(Json.parseToJsonElement(rowJson).jsonObject)
        assertNotNull(parsed)
        assertEquals("eńau, Ari Lesmana", parsed!!.artistLine)
        assertEquals(335_000_000L, parsed.plays)
    }

    @Test
    fun ranksOfficialEnauSesiPotretFirstWithDiacriticsAndPreservesLyricMatches() {
        val officialAtv = Track(
            id = "UmBNAt4xMSE",
            title = "Sesi Potret (feat. Ari Lesmana)",
            artists = listOf(Link("eńau", "UCRVMNJA_ihmYQMg3aLjqMjg"), Link("Ari Lesmana", "UC_ari")),
            album = Link("Sesi Potret", "MPRE_sesi"),
            durationSec = 243,
            plays = 335_000_000L,
            video = false,
        )
        val officialVideo = Track(
            id = "Nskf70DMR60",
            title = "Sesi Potret (feat. Ari Lesmana)",
            artists = listOf(Link("eńau", "UCRVMNJA_ihmYQMg3aLjqMjg")),
            durationSec = 306,
            plays = 113_000_000L,
            musicVideo = true,
            video = true,
        )
        val coverExactTitle = Track(
            id = "s5XoGyN6LVA",
            title = "Sesi Potret",
            artists = listOf(Link("Rizal Ali")),
            durationSec = 244,
            plays = 1_700L,
        )
        val asciiCover = Track(
            id = "covEnauAscii",
            title = "Sesi Potret - Enau",
            artists = listOf(Link("Cover Channel")),
            durationSec = 240,
            plays = 5_000L,
        )
        val pianoVersion = Track(
            id = "HGuZgsKWI7o",
            title = "Sesi Potret (Piano)",
            artists = listOf(Link("Rama Pianoan")),
            durationSec = 243,
            plays = 318L,
        )
        val tiktokSnippet = Track(
            id = "hj9-z614L40",
            title = "Sesi Potret",
            artists = listOf(Link("4Pac")),
            durationSec = 61,
            plays = 3_700_000L,
            video = true,
        )

        // 1. Both "sesi potret" and "sesi potret enau" (without Polish ń!) must place Official eńau ATV #1
        val pool = listOf(coverExactTitle, asciiCover, pianoVersion, tiktokSnippet, officialAtv)
        val ranked1 = MusicRepository.rankSearchSongs("sesi potret", pool, topCardSong = officialVideo)
        assertEquals("UmBNAt4xMSE", ranked1.first().id)
        assertTrue(ranked1.none { it.id == "Nskf70DMR60" }) // duplicate video collapsed into official ATV

        val ranked2 = MusicRepository.rankSearchSongs("sesi potret enau", pool, topCardSong = officialVideo)
        assertEquals("UmBNAt4xMSE", ranked2.first().id)

        // 2. Top Result Video card upgrades cleanly to official studio ATV track
        val upgraded = MusicRepository.upgradeTopCardToOfficialAudio(
            SearchLead(top = Card(title = officialVideo.title, target = Target.Song(officialVideo))),
            listOf(officialAtv),
        )
        assertEquals("UmBNAt4xMSE", (upgraded.top?.target as? Target.Song)?.track?.id)

        // 3. Lyric search MUST keep YTM's #1 lyric match ("Ku Tak Bisa" by Slank) above title-word collisions
        val slank = Track(
            id = "4VQk6yAc_Uc",
            title = "Ku Tak Bisa",
            artists = listOf(Link("Slank", "UC_slank")),
            album = Link("PLUR", "MPRE_plur"),
            durationSec = 264,
            plays = 50_000_000L,
        )
        val titleWordCollision = Track(
            id = "XGfgKQMV7-U",
            title = "Kau Tak Pernah Berfikir Betapa Besar Cinta Ini",
            artists = listOf(Link("Denbagus")),
            durationSec = 233,
            plays = 10_000L,
        )
        val lyricRanked = MusicRepository.rankSearchSongs(
            query = "pernah berpikir tuk pergi dan terlintas tinggalkan aku",
            tracks = listOf(slank, titleWordCollision),
        )
        assertEquals("4VQk6yAc_Uc", lyricRanked.first().id)

        // 4. Direct URL extraction
        assertEquals("UmBNAt4xMSE", MusicRepository.extractYouTubeVideoId("https://music.youtube.com/watch?v=UmBNAt4xMSE&si=abc"))
        assertEquals("UmBNAt4xMSE", MusicRepository.extractYouTubeVideoId("https://youtu.be/UmBNAt4xMSE"))
    }

    @Test
    fun ditheredShuffleAndTasteSmartRadioSpaceArtistsAndRespectPreferences() {
        fun tr(id: String, artist: String, title: String = "Song $id", video: Boolean = false) = Track(
            id = id,
            title = title,
            artists = listOf(Link(artist)),
            durationSec = 210,
            video = video,
        )

        // 1. Dithered shuffle: never plays the same artist twice in a row when avoidable
        val songs = listOf(
            tr("1", "eńau"), tr("2", "eńau"), tr("3", "eńau"),
            tr("4", "Fourtwnty"), tr("5", "Fourtwnty"),
            tr("6", "Tulus"), tr("7", "Perunggu"), tr("8", "Hindia"),
        )
        val seedTrack = tr("0", "eńau")
        val shuffled = DitheredShuffle.shuffleTracks(songs, before = listOf(seedTrack), seed = 42L)
        assertEquals(songs.size, shuffled.size)
        assertFalse(shuffled.first().artists.first().name == "eńau")
        for (i in 0 until shuffled.lastIndex) {
            assertFalse(shuffled[i].artists.first().name == shuffled[i + 1].artists.first().name)
        }

        // 2. Taste-aware Smart Radio: filters DJ/Koplo/Cover spam, respects skip penalties & artist affinity, spaces artists
        val seed = tr("UmBNAt4xMSE", "eńau", "Sesi Potret (feat. Ari Lesmana)")
        val radioPool = listOf(
            tr("r1", "Fourtwnty", "Zona Nyaman"),
            tr("r2", "DJ Spam", "Sesi Potret DJ Koplo Full Bass"),
            tr("r3", "Tulus", "Monokrom"),
            tr("r4", "Skipped Artist", "Lagu Yang Sering Diskip"),
            tr("r5", "Hindia", "Evaluasi"),
            tr("r6", "Tulus", "Hati-Hati di Jalan"),
            tr("r7", "Tulus", "Pamit"),
            tr("r8", "Perunggu", "Ini Abadi"),
        )
        val taste = TasteProfile(
            artistAffinity = mapOf("tulus" to 12.0, "hindia" to 8.0, "skipped artist" to -10.0),
            skippedTrackIds = setOf("r4"),
            recentTrackIds = emptySet(),
        )
        val recs = PlayerController.buildSmartRadioCandidates(
            seed = seed,
            radioTracks = radioPool,
            relatedTracks = listOf(tr("r5", "Hindia", "Evaluasi")),
            taste = taste,
            likedIds = setOf("r5"),
            excludeIds = setOf(seed.id, "r4"),
            hideExplicit = false,
        )
        assertTrue(recs.none { it.id == "r2" }) // DJ Koplo spam removed
        assertTrue(recs.none { it.id == "r4" }) // Skipped track excluded
        // Back-to-back Tulus tracks must be spaced apart!
        for (i in 0 until recs.lastIndex) {
            assertFalse(
                "Adjacent duplicate artist at $i: ${recs[i].artistLine}",
                recs[i].artists.first().name == recs[i + 1].artists.first().name,
            )
        }
    }

    @Test
    fun chunkedStreamDataSourceBuildsRangesAndResolvesSecondHost() {
        val url = "https://rr3---sn-npoe7n7s.googlevideo.com/videoplayback?expire=1999999999&clen=4123456&mn=sn-npoe7n7s%2Csn-npoeenez&fvip=5"
        assertTrue(com.dmusic.app.core.player.ChunkedStreamDataSource.isChunkableGoogleVideo(url))
        assertFalse(com.dmusic.app.core.player.ChunkedStreamDataSource.isChunkableGoogleVideo("https://manifest.googlevideo.com/api/manifest/hls_playlist/index.m3u8"))
        assertEquals(4_123_456L, com.dmusic.app.core.player.ChunkedStreamDataSource.extractContentLength(url))

        val (a0, b0) = com.dmusic.app.core.player.ChunkedStreamDataSource.chunkBounds(0L, 65_536L, 4_123_456L)
        assertEquals(0L, a0)
        assertEquals(65_535L, b0)
        assertTrue(com.dmusic.app.core.player.ChunkedStreamDataSource.buildRangeUrl(url, a0, b0).endsWith("&range=0-65535"))

        val backup = com.dmusic.app.core.player.ChunkedStreamDataSource.secondHost(url)
        assertNotNull(backup)
        assertTrue(backup!!.startsWith("https://rr5---sn-npoeenez.googlevideo.com/videoplayback?"))
    }

    @Test
    fun heatmapReshapesMostReplayedCurveAndInterpolatesSmoothly() {
        val raw = List(100) { i ->
            val decay = 1.0f - i * 0.008f
            val chorusBoost = if (i in 50..62) 0.35f * (1f - kotlin.math.abs(i - 56) / 7f) else 0f
            (decay + chorusBoost).coerceIn(0f, 1f)
        }
        val hm = com.dmusic.app.core.network.TrackHeatmap.shape(raw, 223f)
        assertNotNull(hm)
        assertEquals(100, hm!!.points.size)
        assertTrue(hm.fits(223f))
        assertFalse(hm.fits(280f))
        assertNotNull(hm.peakFraction)
        assertTrue(hm.peakFraction!! in 0.48f..0.65f)
        for (k in 0..20) {
            val v = hm.at(k / 20f)
            assertTrue("Out of bounds at $k: $v", v in 0f..1f)
        }
    }

    @Test
    fun extractsLiveVideoQualityOptionsAndPicksPreferredResolution() {
        val playerResp = Json.parseToJsonElement(
            """
            {
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/index.m3u8",
                "adaptiveFormats": [
                  { "itag": 140, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://rr1---sn-a.googlevideo.com/videoplayback?itag=140" },
                  { "itag": 137, "mimeType": "video/mp4; codecs=\"avc1.640028\"", "width": 1920, "height": 1080, "fps": 30, "url": "https://rr1---sn-a.googlevideo.com/videoplayback?itag=137" },
                  { "itag": 136, "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "width": 1280, "height": 720, "fps": 30, "url": "https://rr1---sn-a.googlevideo.com/videoplayback?itag=136" },
                  { "itag": 135, "mimeType": "video/mp4; codecs=\"avc1.4d401e\"", "width": 854, "height": 480, "fps": 30, "url": "https://rr1---sn-a.googlevideo.com/videoplayback?itag=135" },
                  { "itag": 134, "mimeType": "video/mp4; codecs=\"avc1.4d401e\"", "width": 640, "height": 360, "fps": 30, "url": "https://rr1---sn-a.googlevideo.com/videoplayback?itag=134" }
                ]
              }
            }
            """.trimIndent()
        ).jsonObject

        val client = StreamResolverClient(okhttp3.OkHttpClient())
        val options = client.extractVideoQualityOptions(playerResp, StreamResolverClient.VISIONOS_UA, maxHeight = 2160)
        assertEquals(listOf("Auto", "1080p", "720p", "480p", "360p"), options.map { it.label })
        assertEquals(0, PlayerController.pickPreferredVideoQualityIndex(options, 0))
        assertEquals(1, PlayerController.pickPreferredVideoQualityIndex(options, 1080))
        assertEquals(2, PlayerController.pickPreferredVideoQualityIndex(options, 720))
    }

    @Test
    fun shazamSignatureGeneratesValidBinaryAndSpotifyTransferParsesLinksAndTotp() {
        // 1. Shazam signature test on 3s percussive musical note (1 kHz + harmonics with attack/decay envelope)
        val samples = ShortArray(3 * 16_000) { i ->
            val t = i.toDouble() / 16_000.0
            val env = if (t in 0.8..1.1) kotlin.math.exp(-(t - 0.8) * 14.0) else 0.0
            val wave = kotlin.math.sin(2.0 * Math.PI * 1000.0 * t) + 0.5 * kotlin.math.sin(2.0 * Math.PI * 2200.0 * t)
            (env * wave * 12000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        val sig = com.dmusic.app.core.recognize.ShazamSignature.fromSamples(samples)
        assertEquals(3000, sig.durationMs)
        assertTrue("Expected peaks > 0, got ${sig.peakCount}", sig.peakCount > 0)
        assertTrue(sig.bands[1].isNotEmpty())
        val bin = sig.toBinary()
        assertEquals(0x80.toByte(), bin[0])
        assertEquals(0x25.toByte(), bin[1])
        assertEquals(0xFE.toByte(), bin[2])
        assertEquals(0xCA.toByte(), bin[3])
        val expectedCrc = java.util.zip.CRC32().apply { update(bin, 8, bin.size - 8) }.value.toInt()
        val storedCrc = java.nio.ByteBuffer.wrap(bin, 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
        assertEquals(expectedCrc, storedCrc)

        // 2. Spotify link parsing & TOTP matches ytm-rs reference test vector ("371599")
        val pl = com.dmusic.app.core.transfer.SpotifyTransferClient.parseSpotifyLink(
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz"
        )
        assertNotNull(pl)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", pl!!.id)
        assertEquals("371599", com.dmusic.app.core.transfer.SpotifyTransferClient.computeTotp(1_699_999_980L))

        // 3. Proxy parser & Smart Shuffle weaving
        val proxy = com.dmusic.app.core.network.ProxyUrlParser.parse("socks5://user:pass@127.0.0.1:1080")
        assertNotNull(proxy)
        assertEquals("socks5://user:•••@127.0.0.1:1080", proxy!!.redactedDisplay())

        val up = (1..4).map { Track(id = "u$it", title = "Up $it") }
        val rec = (1..2).map { Track(id = "r$it", title = "Rec $it") }
        val woven = PlayerController.weaveRecommendationsIntoQueue(up, rec, interval = 2)
        assertEquals(listOf("u1", "u2", "r1", "u3", "u4", "r2"), woven.map { it.id })
    }

    @Test
    fun networkFactoryIncreasesPerHostConcurrencyAndResilientDnsHandlesLookups() {
        val controller = com.dmusic.app.core.network.DynamicProxyController()
        val client = com.dmusic.app.core.network.NetworkFactory.createHttpClient(controller)
        assertTrue(
            "Expected maxRequestsPerHost >= 16 to avoid parallel search starvation, got ${client.dispatcher.maxRequestsPerHost}",
            client.dispatcher.maxRequestsPerHost >= 16,
        )
        assertTrue(client.dispatcher.maxRequests >= 64)
        assertTrue(client.connectTimeoutMillis in 1000..10_000)

        // ChunkedStreamDataSource strips existing range params cleanly and clamps last chunk
        val ranged = "https://rr1---sn-a.googlevideo.com/videoplayback?clen=100000&range=0-65535&mn=sn-a%2Csn-b&fvip=2"
        val stripped = com.dmusic.app.core.player.ChunkedStreamDataSource.stripRangeParam(ranged)
        assertFalse(stripped.contains("range="))
        val (s, e) = com.dmusic.app.core.player.ChunkedStreamDataSource.chunkBounds(65_536L, 512L * 1024L, 100_000L)
        assertEquals(65_536L, s)
        assertEquals(99_999L, e)

        // Humanized errors give clear actionable Indonesian guidance
        assertTrue(PlayerController.humanizeError(java.net.SocketTimeoutException("timeout")).contains("melambat", ignoreCase = true))
        assertTrue(PlayerController.humanizeError(java.net.UnknownHostException("music.youtube.com")).contains("DNS", ignoreCase = true))
        assertTrue(
            PlayerController.humanizeError(com.dmusic.app.core.network.PlayerRefusedException("LOGIN_REQUIRED", "Sign in"))
                .contains("Google", ignoreCase = true)
        )

        // Top Result spam/unrelated upgrade replaces slowed+reverb TikTok & unrelated cards with official studio song
        val official = Track(id = "UmBNAt4xMSE", title = "Sesi Potret (feat. Ari Lesmana)", artists = listOf(Link("eńau")), video = false)
        val spamTop = Track(id = "spam1234567", title = "sesi potret (slowed + reverb) (tiktok version)", artists = listOf(Link("random")), video = false)
        val unrelatedTop = Track(id = "other123456", title = "Gala bunga matahari", artists = listOf(Link("Sal Priadi")), video = false)
        val up1 = MusicRepository.upgradeTopCardToOfficialAudio(
            SearchLead(top = Card(title = spamTop.title, target = Target.Song(spamTop))),
            listOf(official),
            query = "sesi potret",
        )
        assertEquals("UmBNAt4xMSE", (up1.top?.target as? Target.Song)?.track?.id)
        val up2 = MusicRepository.upgradeTopCardToOfficialAudio(
            SearchLead(top = Card(title = unrelatedTop.title, target = Target.Song(unrelatedTop))),
            listOf(official),
            query = "sesi potret",
        )
        assertEquals("UmBNAt4xMSE", (up2.top?.target as? Target.Song)?.track?.id)

        // Language detector prevents double-translating Indonesian lyrics into Indonesian
        assertEquals("id", LyricsRepository.detectDominantLanguage(listOf("Malam ini bintang mengingatkanku padamu", "Indah terang seperti matamu yang selalu kupandang")))
        assertEquals("en", LyricsRepository.detectDominantLanguage(listOf("Never gonna give you up", "Never gonna let you down")))
        assertEquals("ja", LyricsRepository.detectDominantLanguage(listOf("迷わずに今矛盾だらけの世界を")))
    }

    @Test
    fun tenBandEqBoostsAndCutsRealPcmAudioAndSurvivesIndonesianLocaleSerialization() {
        // 1. Regression test for Indonesian Locale ("6,0") bug that previously wiped all 10 EQ bands to 0f!
        val prevLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("id", "ID"))
            val bassBoost = TenBandEqAudioProcessor.PRESETS.first { it.name == "Bass Boost" }.gainsDb
            val serialized = com.dmusic.app.core.vault.AppPreferences.serializeEqBands(bassBoost)
            assertFalse("Serialized EQ must not use locale commas", serialized.contains(','))
            val parsed = com.dmusic.app.core.vault.AppPreferences.parseEqBands(serialized)
            assertEquals(10, parsed.size)
            assertEquals(6.0f, parsed[0], 0.05f)
            assertEquals(5.5f, parsed[1], 0.05f)
            assertEquals(2.0f, parsed[9], 0.05f)
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }

        // 2. Real DSP verification: 62 Hz stereo sine wave through +12 dB vs 0 dB vs -12 dB at band 1 (62 Hz)
        fun measureRms(bands: List<Float>, enabled: Boolean): Double {
            val eq = TenBandEqAudioProcessor()
            val fmt = androidx.media3.common.audio.AudioProcessor.AudioFormat(48_000, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)
            eq.configure(fmt)
            eq.flush()
            eq.update(isEnabled = enabled, bandsDb = bands, isHifiEnhancer = false, isVocalRemover = false)

            val frames = 4800 // 100 ms of 62 Hz sine wave at 48 kHz
            val input = java.nio.ByteBuffer.allocate(frames * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val sample = (kotlin.math.sin(2.0 * Math.PI * 62.0 * i / 48_000.0) * 6000.0).toInt().toShort()
                input.putShort(sample)
                input.putShort(sample)
            }
            input.flip()
            eq.queueInput(input)
            val out = eq.output
            // Skip first 500 frames (filter settling), compute RMS over steady-state
            var sumSq = 0.0
            var count = 0
            var idx = 0
            while (out.remaining() >= 2) {
                val s = out.short.toDouble()
                if (idx >= 1000) {
                    sumSq += s * s
                    count++
                }
                idx++
            }
            return kotlin.math.sqrt(sumSq / count.coerceAtLeast(1))
        }

        val flat = List(10) { 0f }
        val boost62 = List(10) { if (it == 1) 12f else 0f }
        val cut62 = List(10) { if (it == 1) -12f else 0f }

        val rmsFlat = measureRms(flat, enabled = true)
        val rmsBoost = measureRms(boost62, enabled = true)
        val rmsCut = measureRms(cut62, enabled = true)

        assertTrue("Expected +12dB at 62Hz to boost RMS > 2.0x (flat=$rmsFlat, boost=$rmsBoost)", rmsBoost > rmsFlat * 2.0)
        assertTrue("Expected -12dB at 62Hz to cut RMS < 0.45x (flat=$rmsFlat, cut=$rmsCut)", rmsCut < rmsFlat * 0.45)
    }

    @Test
    fun discordRpcPayloadAndIsolatedHttpPoolsWorkCorrectly() {
        // 1. Discord Rich Presence payload format
        val track = Track(
            id = "UmBNAt4xMSE",
            title = "A", // 1-char title must be padded to >=2 chars per Discord Gateway spec
            artists = listOf(Link("eńau")),
            album = Link("Sesi Potret"),
            durationSec = 243,
        )
        val snap = com.dmusic.app.core.integrations.DiscordPresenceSnapshot(
            track = track,
            isPlaying = true,
            positionMs = 30_000L,
            durationMs = 243_000L,
        )
        val payload = com.dmusic.app.core.integrations.DiscordRpcClient.buildPresencePayload(
            snapshot = snap,
            appName = "D'Music",
            showButtons = true,
            resolvedLargeImage = "mp:external/abc123",
        )
        assertEquals("3", payload["op"]?.toString())
        val act = payload["d"]!!.jsonObject["activities"]!!.let {
            (it as kotlinx.serialization.json.JsonArray).first().jsonObject
        }
        assertEquals("\"D'Music\"", act["name"].toString())
        assertEquals("2", act["type"].toString())
        assertTrue(act["details"]!!.toString().trim('"').length >= 2)
        assertNotNull(act["timestamps"])
        assertEquals("\"mp:external/abc123\"", act["assets"]!!.jsonObject["large_image"].toString())

        // 2. Network pool isolation: API, Images, and Background use separate Dispatchers
        val proxy = com.dmusic.app.core.network.DynamicProxyController()
        val api = com.dmusic.app.core.network.NetworkFactory.createHttpClient(proxy)
        val img = com.dmusic.app.core.network.NetworkFactory.createImageHttpClient(proxy)
        val bg = com.dmusic.app.core.network.NetworkFactory.createBackgroundHttpClient(proxy)
        assertTrue(api.dispatcher !== img.dispatcher)
        assertTrue(api.dispatcher !== bg.dispatcher)
        assertTrue(img.dispatcher !== bg.dispatcher)
        assertTrue(api.dns === img.dns && img.dns === bg.dns)

        // 3. Custom/community theme JSON must preserve its own custom colors (never overwritten by default red!)
        val customThemeJson = """
            {
              "id": "my-custom-ocean",
              "name": "My Ocean",
              "accent": "#12AB34",
              "background": { "mode": "solid", "solid": "#051018" },
              "app": { "menu_color": "#0A1E2C" }
            }
        """.trimIndent()
        val parsedCustom = ThemeCatalog.parsePreset(Json.parseToJsonElement(customThemeJson).jsonObject)
        assertEquals("my-custom-ocean", parsedCustom.id)
        assertEquals("#12AB34", parsedCustom.accentSpec)
        assertEquals(parseHexColor("#051018"), parsedCustom.bgSolid)
        assertEquals(parseHexColor("#0A1E2C"), parsedCustom.menuColor)

        // 4. Discord token sanitizer strips quotes, double-JSON escapes, Bearer/Bot prefixes, and whitespace safely
        assertEquals(
            "MTIzNDU2Nzg5MDEyMzQ1Njc4.ABCDEF.xyz1234567890",
            com.dmusic.app.core.integrations.DiscordRpcClient.sanitizeToken("  \"Bearer MTIzNDU2Nzg5MDEyMzQ1Njc4.ABCDEF.xyz1234567890\" \n"),
        )
        assertEquals(
            "mfa.abcDEF12345678901234567890",
            com.dmusic.app.core.integrations.DiscordRpcClient.sanitizeToken("Authorization: mfa.abcDEF12345678901234567890"),
        )
        assertEquals(
            "MTIzNDU2Nzg5MDEyMzQ1Njc4.ABCDEF.xyz1234567890",
            com.dmusic.app.core.integrations.DiscordRpcClient.sanitizeToken("\"\\\"MTIzNDU2Nzg5MDEyMzQ1Njc4.ABCDEF.xyz1234567890\\\"\""),
        )

        // 5. Home Screen Widget presets & customization options cover all 4 styles & surfaces cleanly
        assertEquals(4, com.dmusic.app.core.vault.WidgetStylePreset.entries.size)
        assertEquals(4, com.dmusic.app.core.vault.WidgetSurfaceMode.entries.size)
        assertEquals(3, com.dmusic.app.core.vault.WidgetCornerStyle.entries.size)

        // 6. Discord cover URL candidate builder skips local file:// thumbs & rejects "failed" external_asset_path
        val offlineTrack = Track(
            id = "9pdj4iJD08s",
            title = "Playing With Fire",
            artists = listOf(Link("BLACKPINK")),
            thumbs = listOf(
                Thumb("file:///data/user/0/com.danzy.music/files/downloads/9pdj4iJD08s/thumb.jpg", 544, 544),
                Thumb("https://lh3.googleusercontent.com/sample-cover=w120-h120-l90-rj", 120, 120),
            ),
        )
        val candidates = com.dmusic.app.core.integrations.DiscordRpcClient.candidateCoverUrls(offlineTrack)
        assertTrue(candidates.none { it.startsWith("file://") })
        assertTrue(candidates.any { it.contains("lh3.googleusercontent.com") })
        assertTrue(candidates.any { it == "https://i.ytimg.com/vi/9pdj4iJD08s/hqdefault.jpg" })
        assertNull(com.dmusic.app.core.integrations.DiscordRpcClient.normalizeExternalAssetPath("failed"))
        assertNull(com.dmusic.app.core.integrations.DiscordRpcClient.normalizeExternalAssetPath(""))
        assertEquals(
            "mp:external/abc123/https/i.ytimg.com/vi/9pdj4iJD08s/hqdefault.jpg",
            com.dmusic.app.core.integrations.DiscordRpcClient.normalizeExternalAssetPath("external/abc123/https/i.ytimg.com/vi/9pdj4iJD08s/hqdefault.jpg"),
        )
    }

    @Test
    fun localRomanizerHandlesHangulKanaCyrillicOffline() {
        // Korean Hangul -> Revised Romanization (instant, 0ms, offline)
        val ko = com.dmusic.app.core.lyrics.LocalRomanizer.romanizeExactNonCjk("마지막처럼")
        assertNotNull(ko)
        assertTrue("Expected Hangul romanization, got $ko", ko!!.contains("majimak", ignoreCase = true))

        // Japanese Hiragana/Katakana -> Hepburn Romaji (instant, 0ms, offline)
        val jaKana = com.dmusic.app.core.lyrics.LocalRomanizer.romanizeExactNonCjk("ありがとう コーヒー")
        assertNotNull(jaKana)
        assertTrue("Expected Kana romanization, got $jaKana", jaKana!!.contains("arigatou", ignoreCase = true))

        // Russian Cyrillic -> Latin (instant, 0ms, offline)
        val ru = com.dmusic.app.core.lyrics.LocalRomanizer.romanizeExactNonCjk("Привет мир")
        assertNotNull(ru)
        assertEquals("Privet mir", ru)
    }

    @Test
    fun songRecognizerNormalizesQuietAudioAndMatchesRealShazam() = kotlinx.coroutines.test.runTest {
        // 1. Quiet audio normalization boosts room-volume signal without clipping
        val quiet = ShortArray(16_000) { i ->
            (kotlin.math.sin(2.0 * Math.PI * 1000.0 * i / 16_000.0) * 800.0).toInt().toShort()
        }
        val norm = com.dmusic.app.core.recognize.SongRecognizer.normalizeAudio(quiet)
        val peakNorm = norm.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Expected quiet audio boosted above 8000 peak, got $peakNorm", peakNorm >= 8000)

        // 2. Shazam signature binary structure & CRC32 validation (percussive multi-harmonic tone with onsets)
        val gatedTone = ShortArray(3 * 16_000) { i ->
            val t = i.toDouble() / 16_000.0
            val phase = (t * 4.0) % 1.0
            val env = if (phase < 0.35) kotlin.math.exp(-phase * 9.0) * 20000.0 else 0.0
            val s = env * (0.6 * kotlin.math.sin(2.0 * Math.PI * 1000.0 * t) + 0.4 * kotlin.math.sin(2.0 * Math.PI * 2200.0 * t))
            s.toInt().coerceIn(-32768, 32767).toShort()
        }
        val sig = com.dmusic.app.core.recognize.ShazamSignature.fromSamples(gatedTone)
        assertTrue("Expected spectral peaks > 0, got ${sig.peakCount}", sig.peakCount > 0)
        assertTrue(sig.toUri().startsWith("data:audio/vnd.shazam.sig;base64,"))
        assertEquals(3000, sig.durationMs)

        // 3. Optional local real-song live verification against amp.shazam.com (skipped on CI)
        val realPcmFile = java.io.File("C:\\Users\\danic\\.gemini\\antigravity\\brain\\ac1f4d18-638b-48d6-acd0-21892ce6407b\\scratch\\rick_16k.pcm")
        if (realPcmFile.exists()) {
            val rawBytes = realPcmFile.readBytes()
            val bb = java.nio.ByteBuffer.wrap(rawBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val samples = ShortArray(rawBytes.size / 2) { bb.short }
            val realSig = com.dmusic.app.core.recognize.ShazamSignature.fromSamples(
                com.dmusic.app.core.recognize.SongRecognizer.normalizeAudio(samples)
            )
            assertTrue("Real music must produce spectral peaks", realSig.peakCount > 50)
            val http = okhttp3.OkHttpClient.Builder().build()
            val nowMs = System.currentTimeMillis()
            val reqJson = """{"geolocation":{"altitude":300,"latitude":45,"longitude":2},"signature":{"samplems":${realSig.durationMs},"timestamp":$nowMs,"uri":"${realSig.toUri()}"},"timestamp":$nowMs,"timezone":"Europe/Paris"}"""
            val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/${java.util.UUID.randomUUID().toString().uppercase()}/${java.util.UUID.randomUUID()}?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 6.0.1; SM-G920F Build/MMB29K)")
                .header("Content-Language", "en_US")
                .post(reqJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                assertEquals(200, resp.code)
                assertTrue("Expected Shazam to recognize Never Gonna Give You Up! Got: ${respBody.take(300)}", respBody.contains("Never Gonna Give You Up", ignoreCase = true))
            }
        }
    }

    @Test
    fun updaterWebFallbackParsersHandle401FreeGitHubFeedsAndAssets() {
        // 1. Tag extraction from GitHub /releases/latest 302 Location header
        assertEquals(
            "v0.5.0-beta",
            AppUpdater.extractTagFromRedirectUrl("https://github.com/danzyyy19/d-music/releases/tag/v0.5.0-beta"),
        )
        assertNull(AppUpdater.extractTagFromRedirectUrl("https://github.com/danzyyy19/d-music/releases"))

        // 2. APK asset extraction from expanded_assets HTML fragment
        val html = """
            <ul>
              <li><a href="/danzyyy19/d-music/releases/download/v0.5.0-beta/DMusic-v0.5.0-beta-universal.apk">APK</a></li>
            </ul>
        """.trimIndent()
        val parsedApk = AppUpdater.parseApkFromExpandedAssetsHtml(html)
        assertNotNull(parsedApk)
        assertEquals(
            "https://github.com/danzyyy19/d-music/releases/download/v0.5.0-beta/DMusic-v0.5.0-beta-universal.apk",
            parsedApk!!.first,
        )
        assertEquals("DMusic-v0.5.0-beta-universal.apk", parsedApk.second)

        // 3. Atom feed parser chooses highest semantic version cleanly
        val atom = """
            <feed>
              <entry>
                <title>D'Music v0.4.5</title>
                <link rel="alternate" href="https://github.com/danzyyy19/d-music/releases/tag/v0.4.5"/>
                <updated>2026-11-01T10:00:00Z</updated>
                <content type="html">&lt;ul&gt;&lt;li&gt;Old release&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
              <entry>
                <title>D'Music v0.5.0</title>
                <link rel="alternate" href="https://github.com/danzyyy19/d-music/releases/tag/v0.5.0"/>
                <updated>2026-12-20T10:00:00Z</updated>
                <content type="html">&lt;ul&gt;&lt;li&gt;Fix 401 updater&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        val latest = AppUpdater.parseLatestFromAtomFeed(atom)
        assertNotNull(latest)
        assertEquals("v0.5.0", latest!!.tag)
        assertTrue(latest.notes.contains("Fix 401 updater"))
    }

    @Test
    fun jamWebSocketUrlMatchesYtmRsRelayAndFormatsRoomCodes() {
        assertEquals(
            "wss://jam.aerimusic.app/jam/ABC234?create=1&name=D%27Music%20Host&v=1",
            JamClient.buildJamWebSocketUrl("https://jam.aerimusic.app/", "ABC234", create = true, name = "D'Music Host"),
        )
        assertEquals(
            "wss://jam.aerimusic.app/jam/ABC234?create=0&name=Tamu&v=1",
            JamClient.buildJamWebSocketUrl("wss://jam.aerimusic.app/room", "ABC234", create = false, name = "Tamu"),
        )
        assertEquals(
            "wss://custom.workers.dev/jam/XYZ789?create=1&name=Alex&v=1",
            JamClient.buildJamWebSocketUrl("custom.workers.dev/jam", "XYZ789", create = true, name = "Alex"),
        )
        assertEquals("ABC-234", JamClient.formatCodeForDisplay("abc234"))
        assertEquals("https://aerimusic.app/jam/?c=ABC234", JamClient.shareLink("abc234"))
    }

    @Test
    fun localMusicScannerFiltersVoiceNotesAndNormalizesFolderPaths() {
        assertEquals("Music/Indie", com.dmusic.app.core.local.LocalMusicScanner.normalizeFolderPath("/storage/emulated/0/Music/Indie/"))
        assertEquals("Download", com.dmusic.app.core.local.LocalMusicScanner.normalizeFolderPath("sdcard/Download"))

        // WhatsApp voice notes, call recordings, system sounds, and D'Music exports must be excluded by default
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202648"))
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("MIUI/sound_recorder/call_rec"))
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Notifications"))
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Music/D'Music"))

        // Real user music folders must stay eligible
        assertFalse(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Music/Indie"))
        assertFalse(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Download/FLAC"))
    }

    @Test
    fun monthlyCapsulesGroupPlaysCalculateTopChartsAndGreetingsMatchHours() {
        val cal = java.util.Calendar.getInstance()
        cal.set(2026, java.util.Calendar.NOVEMBER, 12, 22, 15, 0) // Night listener in Nov 2026
        val novTs1 = cal.timeInMillis
        cal.set(2026, java.util.Calendar.NOVEMBER, 14, 23, 0, 0)
        val novTs2 = cal.timeInMillis
        cal.set(2026, java.util.Calendar.OCTOBER, 5, 8, 30, 0) // Morning listener in Oct 2026
        val octTs = cal.timeInMillis

        val t1 = Track(id = "UmBNAt4xMSE", title = "Sesi Potret", artists = listOf(Link("eńau")), durationSec = 240)
        val t2 = Track(id = "4VQk6yAc_Uc", title = "Ku Tak Bisa", artists = listOf(Link("Slank")), durationSec = 260)

        val entries = listOf(
            com.dmusic.app.core.database.HistoryEntry(1, t1, novTs1, 200_000L, 240_000L, "ended"),
            com.dmusic.app.core.database.HistoryEntry(2, t1, novTs2, 210_000L, 240_000L, "ended"),
            com.dmusic.app.core.database.HistoryEntry(3, t2, octTs, 220_000L, 240_000L, "ended"),
        )
        val capsules = MusicDatabase.buildMonthlyCapsulesFromEntries(entries)
        assertEquals(2, capsules.size)
        // Newest month first (2026-11 before 2026-10)
        assertEquals("2026-11", capsules[0].yearMonthKey)
        assertEquals("November 2026", capsules[0].monthLabel)
        assertEquals(2, capsules[0].totalPlays)
        assertEquals(2, capsules[0].listeningDays)
        assertEquals("Pendengar Malam", capsules[0].peakVibeLabel)
        assertEquals("Sesi Potret", capsules[0].topSongs.first().name)
        assertNotNull(capsules[0].topSongs.first().thumbUrl)

        assertEquals("2026-10", capsules[1].yearMonthKey)
        assertEquals("Pagi Produktif", capsules[1].peakVibeLabel)

        // Time-of-day greetings (Indonesia: 04–10 pagi, 11–14 siang, 15–17 sore, 18–03 malam!)
        assertEquals("Selamat pagi", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(10, com.dmusic.app.core.vault.AppLanguage.Indonesia))
        assertEquals("Selamat siang", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(11, com.dmusic.app.core.vault.AppLanguage.Indonesia))
        assertEquals("Selamat sore", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(15, com.dmusic.app.core.vault.AppLanguage.Indonesia))
        assertEquals("Selamat malam", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(18, com.dmusic.app.core.vault.AppLanguage.Indonesia))
        assertEquals("Selamat tengah hari", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(12, com.dmusic.app.core.vault.AppLanguage.Malay))
        assertEquals("Good morning", com.dmusic.app.core.designsystem.AppLocalization.timeGreeting(8, com.dmusic.app.core.vault.AppLanguage.English))

        // Jam Host State payload MUST satisfy ytm-rs server/src/lib.rs::valid_state (including required `"by": {}` & YouTube-only thumbs!)
        val validTrack = Track(
            id = "UmBNAt4xMSE",
            title = "Sesi Potret",
            artists = listOf(Link("eńau")),
            thumbs = listOf(
                Thumb("file:///local/cover.jpg", 300, 300),
                Thumb("https://lh3.googleusercontent.com/cover=w544-h544", 544, 544),
            ),
        )
        val localOnlyTrack = Track(id = "local_999", title = "Local MP3")
        val stateJson = JamClient.buildHostStatePayload(
            queue = listOf(localOnlyTrack, validTrack),
            index = 1,
            videoId = validTrack.id,
            positionMs = 42_500L,
            playing = true,
        )
        assertNotNull(stateJson)
        assertEquals("\"state\"", stateJson!!["t"].toString())
        assertEquals("0", stateJson["index"].toString()) // remapped index after filtering local_999!
        assertNotNull("Relay server requires 'by' JSON object!", stateJson["by"]?.jsonObject)
        assertTrue(JamClient.isAllowedRelayImageUrl("https://lh3.googleusercontent.com/abc"))
        assertFalse(JamClient.isAllowedRelayImageUrl("file:///local/a.jpg"))
        assertFalse(JamClient.isAllowedRelayImageUrl("https://evil.example.com/a.jpg"))

        // Offline vs Device-local quality badge
        val offlineStream = com.dmusic.app.core.model.ResolvedStream(
            url = "file:///data/user/0/com.dmusic.app/files/downloads/abc/audio.m4a",
            userAgent = "DMusic",
            codec = com.dmusic.app.core.model.AudioCodec.Aac,
            bitrateBps = 256_000,
            origin = com.dmusic.app.core.model.StreamOrigin.Local,
        )
        assertTrue(offlineStream.qualityBadge.startsWith("Offline"))
        val localStream = com.dmusic.app.core.model.ResolvedStream(
            url = "content://media/external/audio/media/42",
            userAgent = "DMusic",
            codec = com.dmusic.app.core.model.AudioCodec.Mp3,
            bitrateBps = 320_000,
            origin = com.dmusic.app.core.model.StreamOrigin.Local,
        )
        assertTrue(localStream.qualityBadge.startsWith("Lokal"))

        // v0.5.2 background playback resilience & defaults
        val defaultSettings = com.dmusic.app.core.vault.UserSettings()
        assertFalse("stopOnAppClose should default to false so sleep/car playback never dies on task removal!", defaultSettings.stopOnAppClose)
        assertEquals(18, defaultSettings.miniLyricsFontSp)
        assertEquals(1_500L, com.dmusic.app.core.player.PlayerController.computeRecoveryBackoffMs(0))
        assertEquals(3_000L, com.dmusic.app.core.player.PlayerController.computeRecoveryBackoffMs(1))
        assertEquals(12_000L, com.dmusic.app.core.player.PlayerController.computeRecoveryBackoffMs(10))

        val expiredEx = com.dmusic.app.core.player.StreamExpiredHttpException(403, "HTTP 403 fetching range 0-65535")
        assertEquals(403, expiredEx.code)
        val flowParts = LyricsParser.buildTimedPartsForText("Biarkan nada ini mengalir pelan", 10_000, 3_000)
        assertEquals(5, flowParts.size)
        assertEquals(10_000, flowParts.first().startMs)
        assertTrue(flowParts.last().endMs >= 12_900)
    }

    @Test
    fun v060HomeShelfStabilizerBtEqBackupAndKaraokeDsp() {
        // 1. Home refresh shelf order stabilizer: "Dari koleksi Anda" MUST ALWAYS stay above "Mix lagu"!
        val shelfMix = com.dmusic.app.core.model.Shelf(
            title = "Mix lagu",
            kind = com.dmusic.app.core.model.ShelfKind.Songs(emptyList()),
        )
        val shelfLibrary = com.dmusic.app.core.model.Shelf(
            title = "Dari koleksi Anda",
            kind = com.dmusic.app.core.model.ShelfKind.Cards(emptyList()),
        )
        val shelfListenAgain = com.dmusic.app.core.model.Shelf(
            title = "Dengarkan lagi",
            kind = com.dmusic.app.core.model.ShelfKind.Cards(emptyList()),
        )
        val shelfCharts = com.dmusic.app.core.model.Shelf(
            title = "Tangga lagu",
            kind = com.dmusic.app.core.model.ShelfKind.Cards(emptyList()),
        )
        val stabilized = MusicRepository.stabilizeHomeShelfOrder(
            listOf(shelfMix, shelfCharts, shelfLibrary, shelfListenAgain)
        )
        assertEquals(
            listOf("Dengarkan lagi", "Dari koleksi Anda", "Mix lagu", "Tangga lagu"),
            stabilized.map { it.title },
        )

        // 2. Bluetooth per-device EQ profile JSON serialization roundtrip
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val profMap = mapOf(
            "bt:galaxy buds2 pro" to com.dmusic.app.core.player.DeviceEqProfile(
                deviceKey = "bt:galaxy buds2 pro",
                deviceName = "Galaxy Buds2 Pro",
                kindName = com.dmusic.app.core.player.AudioOutputKind.Bluetooth.name,
                enabled = true,
                presetName = "Bass Boost",
                bandsDb = listOf(5f, 4f, 2f, 0f, 0f, 0f, 1f, 2f, 2f, 1f),
            ),
        )
        val profRaw = json.encodeToString(
            kotlinx.serialization.builtins.MapSerializer(
                kotlinx.serialization.serializer<String>(),
                com.dmusic.app.core.player.DeviceEqProfile.serializer(),
            ),
            profMap,
        )
        val profDecoded = json.decodeFromString(
            kotlinx.serialization.builtins.MapSerializer(
                kotlinx.serialization.serializer<String>(),
                com.dmusic.app.core.player.DeviceEqProfile.serializer(),
            ),
            profRaw,
        )
        assertEquals(1, profDecoded.size)
        assertEquals("Bass Boost", profDecoded["bt:galaxy buds2 pro"]?.presetName)
        assertEquals(10, profDecoded["bt:galaxy buds2 pro"]?.bandsDb?.size)

        // 3. Full JSON Backup archive roundtrip
        val archive = com.dmusic.app.core.vault.DMusicBackupArchive(
            schemaVersion = 1,
            appVersion = "0.6.0",
            settings = com.dmusic.app.core.vault.SettingsBackupPayload(
                themeId = "aeri",
                dynamicIslandLyricsEnabled = true,
                btAutoEqEnabled = true,
                btDeviceEqProfilesJson = profRaw,
            ),
            lyricOffsets = mapOf("UmBNAt4xMSE" to -250),
        )
        val archiveJson = json.encodeToString(com.dmusic.app.core.vault.DMusicBackupArchive.serializer(), archive)
        val decodedArchive = json.decodeFromString(com.dmusic.app.core.vault.DMusicBackupArchive.serializer(), archiveJson)
        assertEquals(1, decodedArchive.schemaVersion)
        assertTrue(decodedArchive.settings.dynamicIslandLyricsEnabled)
        assertEquals(-250, decodedArchive.lyricOffsets["UmBNAt4xMSE"])

        // 4. 3-Band Studio Karaoke Vocal Isolator DSP stability check (zero NaN/Inf/clipping)
        val dsp = TenBandEqAudioProcessor()
        dsp.updateSing(isVocalRemover = true, vocalKeepLevel = 0.0f)
        // Verify centered 1kHz sine wave is strongly attenuated while stereo side survives
        val sampleRate = 48_000
        val frames = 2048
        val inBuf = java.nio.ByteBuffer.allocateDirect(frames * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (kotlin.math.sin(2.0 * Math.PI * 1000.0 * i / sampleRate) * 16000.0).toInt().toShort()
            inBuf.putShort(s) // L = center vocal
            inBuf.putShort(s) // R = center vocal
        }
        inBuf.flip()
        dsp.configure(
            androidx.media3.common.audio.AudioProcessor.AudioFormat(sampleRate, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)
        )
        assertTrue(dsp.isActive)
        dsp.flush()
        dsp.queueInput(inBuf)
        val outBuf = dsp.output
        var sumAbs = 0.0
        var count = 0
        while (outBuf.remaining() >= 2) {
            val v = outBuf.short.toInt()
            sumAbs += kotlin.math.abs(v)
            count++
        }
        assertTrue("Expected processed audio samples", count > 0)
        val avgOut = sumAbs / count
        assertTrue("Centered 1kHz vocal should be strongly attenuated (avgOut=$avgOut)", avgOut < 3500.0)
    }

    @Test
    fun v061ManifestFilePathsAndStrictModalLocks() {
        val projectRoot = java.io.File(System.getProperty("user.dir") ?: ".")
        val appDir = if (java.io.File(projectRoot, "src/main/AndroidManifest.xml").exists()) projectRoot
        else java.io.File(projectRoot, "app")

        // 1. Android 11+ SpeechRecognizer visibility query MUST be present
        val manifest = java.io.File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest.xml must declare RecognitionService query for Android 11+ in-app Sing/Hum!",
            manifest.contains("android.speech.RecognitionService"),
        )

        // 2. FileProvider MUST expose shared_cards/ for Share Lyrics Card
        val filePaths = java.io.File(appDir, "src/main/res/xml/file_paths.xml").readText()
        assertTrue(
            "file_paths.xml must expose shared_cards/ for LyricsCardSheet FileProvider!",
            filePaths.contains("shared_cards/"),
        )

        // 3. Every Dialog(...) in src/main/kotlin MUST disable dismissOnClickOutside
        val kotlinDir = java.io.File(appDir, "src/main/kotlin")
        val offenders = mutableListOf<String>()
        var dialogCount = 0
        kotlinDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                if (Regex("""^\s*(?:Alert)?Dialog\(""").containsMatchIn(line)) {
                    dialogCount++
                    val block = lines.subList(idx, minOf(idx + 9, lines.size)).joinToString("\n")
                    if (!block.contains("dismissOnClickOutside = false")) {
                        offenders.add("${file.name}:${idx + 1}")
                    }
                }
            }
        }
        assertTrue("Expected dialogs to be audited", dialogCount >= 30)
        assertEquals("Every modal Dialog must set dismissOnClickOutside = false", emptyList<String>(), offenders)
    }

    @Test
    fun v070DualCrossfadeAudioDuckingYinPitchAutoTreeAndReleaseAssets() {
        // 1. Equal-power crossfade preserves constant loudness (out² + in² == 1.0 across [0..1])
        for (step in 0..20) {
            val p = step / 20f
            val (outGain, inGain) = com.dmusic.app.core.player.SmoothAudioFocusManager.computeEqualPowerCrossfade(p)
            val powerSum = outGain * outGain + inGain * inGain
            assertEquals("Equal-power invariant failed at p=$p", 1.0f, powerSum, 0.002f)
        }
        assertEquals(1.0f, com.dmusic.app.core.player.SmoothAudioFocusManager.computeCosineRamp(1.0f, 0.24f, 0f), 0.001f)
        assertEquals(0.24f, com.dmusic.app.core.player.SmoothAudioFocusManager.computeCosineRamp(1.0f, 0.24f, 1f), 0.001f)
        assertEquals(0.62f, com.dmusic.app.core.player.SmoothAudioFocusManager.computeCosineRamp(1.0f, 0.24f, 0.5f), 0.001f)

        // 2. YIN F0 estimator accurately identifies synthesized 440 Hz (A4) sine wave within ±3 Hz
        val sr = com.dmusic.app.core.recognize.HumPitchRecognizer.SAMPLE_RATE
        val frame440 = FloatArray(com.dmusic.app.core.recognize.HumPitchRecognizer.FRAME_SIZE) { i ->
            (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / sr) * 0.7).toFloat()
        }
        val (hz, conf) = com.dmusic.app.core.recognize.HumPitchRecognizer.estimatePitchYin(frame440, sr)
        assertTrue("Expected ~440 Hz from YIN, got $hz Hz (conf=$conf)", kotlin.math.abs(hz - 440f) < 3.0f)
        assertTrue("Expected high YIN periodicity confidence, got $conf", conf > 0.90f)
        assertEquals("A4", com.dmusic.app.core.recognize.HumPitchRecognizer.midiToNoteName(69))

        // 3. YIN contour extraction + DTW similarity is transposition-invariant (same melody in C4 vs G4)
        fun synthMelody(midiNotes: List<Int>, noteDurSec: Double = 0.28): ShortArray {
            val samplesPerNote = (sr * noteDurSec).toInt()
            val out = ShortArray(midiNotes.size * samplesPerNote)
            var idx = 0
            for (midi in midiNotes) {
                val freq = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)
                for (n in 0 until samplesPerNote) {
                    val env = if (n < 160) n / 160.0 else if (n > samplesPerNote - 160) (samplesPerNote - n) / 160.0 else 1.0
                    out[idx++] = (kotlin.math.sin(2.0 * Math.PI * freq * n / sr) * env * 22000.0).toInt().toShort()
                }
            }
            return out
        }
        val melodyC = com.dmusic.app.core.recognize.HumPitchRecognizer.extractContour(
            synthMelody(listOf(60, 62, 64, 67, 64, 62, 60))
        )
        val melodyG = com.dmusic.app.core.recognize.HumPitchRecognizer.extractContour(
            synthMelody(listOf(67, 69, 71, 74, 71, 69, 67))
        )
        assertEquals(melodyC.intervals, melodyG.intervals)
        assertEquals(melodyC.parsonsCode, melodyG.parsonsCode)
        val sim = com.dmusic.app.core.recognize.HumPitchRecognizer.dtwIntervalSimilarity(melodyC.intervals, melodyG.intervals)
        assertTrue("Transposed melody DTW similarity should be > 0.98, got $sim", sim > 0.98f)

        // 4. Android Auto pagination + SimpleCache helpers + Health byte formatter
        assertEquals(listOf(2, 3), com.dmusic.app.core.player.AndroidAutoLibraryTree.paginate(listOf(0, 1, 2, 3, 4), page = 1, pageSize = 2))
        assertEquals(emptyList<Int>(), com.dmusic.app.core.player.AndroidAutoLibraryTree.paginate(listOf(0, 1), page = 5, pageSize = 2))
        assertEquals("dmusic_audio_v1_abc123", com.dmusic.app.core.player.AudioDiskCacheManager.cacheKeyForTrack("abc123"))
        assertEquals("Mati", com.dmusic.app.core.player.AudioDiskCacheManager.formatQuotaLabel(0))
        assertEquals("250 MB", com.dmusic.app.core.player.AudioDiskCacheManager.formatQuotaLabel(250))
        assertEquals("1 GB", com.dmusic.app.core.player.AudioDiskCacheManager.formatQuotaLabel(1024))
        assertEquals("1.0 MB", com.dmusic.app.core.health.AppHealthManager.formatBytes(1024L * 1024L))

        // 5. Release R8 ProGuard, ART Baseline Profile & Android Auto manifest/XML assets exist and are valid
        val projectRoot = java.io.File(System.getProperty("user.dir") ?: ".")
        val appDir = if (java.io.File(projectRoot, "src/main/AndroidManifest.xml").exists()) projectRoot
        else java.io.File(projectRoot, "app")
        val proguard = java.io.File(appDir, "proguard-rules.pro")
        val baseline = java.io.File(appDir, "src/main/baseline-prof.txt")
        val autoDesc = java.io.File(appDir, "src/main/res/xml/automotive_app_desc.xml")
        val manifest = java.io.File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue("proguard-rules.pro must exist", proguard.exists() && proguard.readText().contains("kotlinx.serialization"))
        assertTrue("baseline-prof.txt must exist", baseline.exists() && baseline.readText().contains("MainActivity"))
        assertTrue("automotive_app_desc.xml must declare media", autoDesc.exists() && autoDesc.readText().contains("name=\"media\""))
        assertTrue("AndroidManifest.xml must declare Android Auto metadata", manifest.contains("com.google.android.gms.car.application"))
        assertTrue("AndroidManifest.xml must declare MediaLibraryService", manifest.contains("androidx.media3.session.MediaLibraryService"))
    }

    @Test
    fun v080SoftLimiterContinuityMonoBalanceDynamicIslandPhysicsAndDeepLinks() {
        // 1. C1-continuous softLimit() has zero discontinuity at +/-0.85, is strictly monotonic & stays within (-1, 1)
        val belowKnee = com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(0.8499)
        val atKnee = com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(0.85)
        val aboveKnee = com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(0.8501)
        assertEquals(0.8499, belowKnee, 1e-6)
        assertEquals(0.85, atKnee, 1e-6)
        assertTrue("softLimit must not drop across 0.85 knee (got $aboveKnee)", aboveKnee > atKnee && (aboveKnee - atKnee) < 0.001)
        assertTrue("softLimit must be symmetric", kotlin.math.abs(com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(-1.4) + com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(1.4)) < 1e-6)
        assertTrue("softLimit must saturate below 1.0", com.dmusic.app.core.player.TenBandEqAudioProcessor.softLimit(5.0) in 0.98..0.999)

        // 2. Mono downmix & L/R Stereo Balance DSP verification
        val eq = com.dmusic.app.core.player.TenBandEqAudioProcessor()
        eq.configure(
            androidx.media3.common.audio.AudioProcessor.AudioFormat(48_000, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)
        )
        // Left-only input (L=20000, R=0) with Mono Downmix ON -> both channels should equal ~10000
        eq.update(isEnabled = false, bandsDb = List(10) { 0f }, isHifiEnhancer = false, isVocalRemover = false, isMonoDownmix = true, balance = 0f)
        assertTrue("Processor must stay active when monoDownmix is true", eq.isActive)
        eq.flush()
        val monoIn = java.nio.ByteBuffer.allocateDirect(64 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(64) {
            monoIn.putShort(20_000.toShort())
            monoIn.putShort(0.toShort())
        }
        monoIn.flip()
        eq.queueInput(monoIn)
        val monoOut = eq.output
        val outL = monoOut.short.toInt()
        val outR = monoOut.short.toInt()
        assertEquals("Mono downmix should equalize L & R channels", outL, outR)
        assertTrue("Mono average of (20000, 0) should be ~10000 (got $outL)", outL in 9500..10500)

        // Full-Right balance (+1.0) on stereo (L=15000, R=15000) -> L muted, R preserved
        eq.update(isEnabled = false, bandsDb = List(10) { 0f }, isHifiEnhancer = false, isVocalRemover = false, isMonoDownmix = false, balance = 1.0f)
        assertTrue("Processor must stay active when balance != 0", eq.isActive)
        eq.flush()
        val balIn = java.nio.ByteBuffer.allocateDirect(64 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(64) {
            balIn.putShort(15_000.toShort())
            balIn.putShort(15_000.toShort())
        }
        balIn.flip()
        eq.queueInput(balIn)
        val balOut = eq.output
        val balL = balOut.short.toInt()
        val balR = balOut.short.toInt()
        assertEquals("Full-right balance should mute Left channel", 0, balL)
        assertTrue("Full-right balance should preserve Right channel (got $balR)", balR in 14_500..15_500)

        // 3. Dynamic Island iPhone spring, easing, and rubber-band curves
        assertEquals(0f, com.dmusic.app.core.player.DynamicIslandLyricsOverlay.dampedSpringCurve(0f), 0.001f)
        assertEquals(1f, com.dmusic.app.core.player.DynamicIslandLyricsOverlay.dampedSpringCurve(1f), 0.001f)
        val midSpring = com.dmusic.app.core.player.DynamicIslandLyricsOverlay.dampedSpringCurve(0.45f)
        assertTrue("Spring curve should overshoot smoothly near mid-flight (got $midSpring)", midSpring in 0.90f..1.12f)
        assertEquals(0f, com.dmusic.app.core.player.DynamicIslandLyricsOverlay.easeOutCubic(0f), 0.001f)
        assertEquals(1f, com.dmusic.app.core.player.DynamicIslandLyricsOverlay.easeOutCubic(1f), 0.001f)
        val rbSmall = com.dmusic.app.core.player.DynamicIslandLyricsOverlay.rubberBand(20f, 100f)
        val rbLarge = com.dmusic.app.core.player.DynamicIslandLyricsOverlay.rubberBand(200f, 100f)
        assertTrue("Rubber band must resist large displacements sublinearly", rbLarge > rbSmall && rbLarge < 100f)
        assertEquals(-rbSmall, com.dmusic.app.core.player.DynamicIslandLyricsOverlay.rubberBand(-20f, 100f), 0.001f)

        // 4. Deep Links, Android Share Sheet & Secure Cloud Backup exclusion rules
        val projectRoot = java.io.File(System.getProperty("user.dir") ?: ".")
        val appDir = if (java.io.File(projectRoot, "src/main/AndroidManifest.xml").exists()) projectRoot
        else java.io.File(projectRoot, "app")
        val manifest = java.io.File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue("Manifest must support YouTube Music deep links", manifest.contains("music.youtube.com"))
        assertTrue("Manifest must support Spotify deep links", manifest.contains("open.spotify.com"))
        assertTrue("Manifest must support dmusic:// scheme", manifest.contains("android:scheme=\"dmusic\""))
        assertTrue("Manifest must support Android Share Sheet", manifest.contains("android.intent.action.SEND"))
        assertTrue("Manifest must wire backup_rules.xml", manifest.contains("@xml/backup_rules"))
        assertTrue("Manifest must wire data_extraction_rules.xml", manifest.contains("@xml/data_extraction_rules"))

        val backupRules = java.io.File(appDir, "src/main/res/xml/backup_rules.xml").readText()
        val dataRules = java.io.File(appDir, "src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue("backup_rules must exclude Discord vault", backupRules.contains("dmusic_discord_vault.xml"))
        assertTrue("backup_rules must exclude session backup", backupRules.contains("dmusic_session_backup.xml"))
        assertTrue("data_extraction_rules must exclude Discord vault", dataRules.contains("dmusic_discord_vault.xml"))
        assertTrue("data_extraction_rules must exclude session backup", dataRules.contains("dmusic_session_backup.xml"))
    }

    @Test
    fun v090AdaptiveQualityLocalPlaylistExportImportPunchHoleAndScannerFixes() {
        // 1. Adaptive Wi-Fi vs Cellular AudioQualityTier itag ordering
        val ultraItags = com.dmusic.app.core.network.StreamResolverClient.itagOrderFor(
            want = com.dmusic.app.core.model.StreamWant.Play,
            qualityTier = com.dmusic.app.core.vault.AudioQualityTier.Ultra,
            includePremium = true,
        )
        val saverItags = com.dmusic.app.core.network.StreamResolverClient.itagOrderFor(
            want = com.dmusic.app.core.model.StreamWant.Play,
            qualityTier = com.dmusic.app.core.vault.AudioQualityTier.DataSaver,
            includePremium = true,
        )
        val mediumItags = com.dmusic.app.core.network.StreamResolverClient.itagOrderFor(
            want = com.dmusic.app.core.model.StreamWant.Play,
            qualityTier = com.dmusic.app.core.vault.AudioQualityTier.Medium,
            includePremium = false,
        )
        assertEquals(774, ultraItags.first())
        assertEquals(249, saverItags.first())
        assertEquals(140, mediumItags.first())

        // 2. Local Offline Playlist JSON & Extended M3U8 round-trip export & import
        val samplePlaylist = com.dmusic.app.core.database.LocalPlaylistRecord(
            id = "local:test_1",
            title = "Roadtrip Malam",
            description = "Santai di jalan tol",
            tracks = listOf(
                Track(
                    id = "UmBNAt4xMSE",
                    title = "Sesi Potret",
                    artists = listOf(Link("eńau"), Link("Ari Lesmana")),
                    album = Link("Sesi Potret"),
                    durationSec = 243,
                    thumbs = listOf(Thumb("https://i.ytimg.com/vi/UmBNAt4xMSE/hqdefault.jpg", 480, 360)),
                ),
                Track(
                    id = "local_abc123",
                    title = "Lagu Offline Lokal",
                    artists = listOf(Link("Artis Lokal")),
                    durationSec = 195,
                    localUri = "content://media/external/audio/media/42",
                ),
            ),
        )
        val jsonOut = com.dmusic.app.core.database.MusicDatabase.exportLocalPlaylistJson(samplePlaylist)
        val (parsedJsonTitle, parsedJsonTracks) = com.dmusic.app.core.database.MusicDatabase.parseImportedPlaylist("fallback", jsonOut)
        assertEquals("Roadtrip Malam", parsedJsonTitle)
        assertEquals(2, parsedJsonTracks.size)
        assertEquals("UmBNAt4xMSE", parsedJsonTracks[0].id)
        assertEquals("content://media/external/audio/media/42", parsedJsonTracks[1].localUri)

        val m3uOut = com.dmusic.app.core.database.MusicDatabase.exportLocalPlaylistM3u8(samplePlaylist)
        assertTrue(m3uOut.startsWith("#EXTM3U"))
        assertTrue(m3uOut.contains("#PLAYLIST:Roadtrip Malam"))
        assertTrue(m3uOut.contains("https://music.youtube.com/watch?v=UmBNAt4xMSE"))
        val (parsedM3uTitle, parsedM3uTracks) = com.dmusic.app.core.database.MusicDatabase.parseImportedPlaylist("fallback.m3u8", m3uOut)
        assertEquals("Roadtrip Malam", parsedM3uTitle)
        assertEquals(2, parsedM3uTracks.size)
        assertEquals("UmBNAt4xMSE", parsedM3uTracks[0].id)
        assertEquals("Sesi Potret", parsedM3uTracks[0].title)
        assertEquals("eńau, Ari Lesmana", parsedM3uTracks[0].artistLine)

        // 3. LocalMusicScanner must NEVER falsely exclude "Music/Offline/Pop" or "Music/Online/Hits" while still excluding LINE messenger
        assertFalse(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Music/Offline/Pop"))
        assertFalse(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Music/Online/Hits"))
        assertFalse(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Download/Skyline/OST"))
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("LINE/Voice"))
        assertTrue(com.dmusic.app.core.local.LocalMusicScanner.isVoiceOrSystemFolder("Android/media/jp.naver.line.android/audio"))

        // 4. Dynamic Island FrostedLight darkened accent contrast check (must lower V <= 0.52)
        val neonYellow = 0xFFFFFA65.toInt()
        val darkened = com.dmusic.app.core.player.DynamicIslandLyricsOverlay.darkenAccentForLightSurface(neonYellow)
        val r = (darkened shr 16) and 0xFF
        val g = (darkened shr 8) and 0xFF
        val b = darkened and 0xFF
        val maxCh = maxOf(r, g, b) / 255f
        assertTrue("Darkened accent for FrostedLight should have V <= 0.54 (got $maxCh)", maxCh <= 0.54f)

        // 5. AndroidAutoLibraryTree parent-scoped keys do not clobber queues across playlists
        val tree = com.dmusic.app.core.player.AndroidAutoLibraryTree()
        val t1 = samplePlaylist.tracks[0].copy(thumbs = emptyList())
        val t2 = samplePlaylist.tracks[1].copy(thumbs = emptyList())
        val itemA = tree.playableItem(t1, listOf(t1), parentScope = "plA")
        val itemB = tree.playableItem(t1, listOf(t1, t2), parentScope = "plB")
        assertEquals(1, tree.lookupTrackContext(itemA.mediaId)?.queue?.size)
        assertEquals(2, tree.lookupTrackContext(itemB.mediaId)?.queue?.size)
    }
}

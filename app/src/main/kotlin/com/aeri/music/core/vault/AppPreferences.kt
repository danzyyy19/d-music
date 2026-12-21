package com.aeri.music.core.vault

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.danzyDataStore by preferencesDataStore(name = "danzy_settings")

enum class LyricDisplayMode(val label: String, val subtitle: String) {
    KaraokeWave("Karaoke Wave", "Word-by-word sweep with float & glow"),
    AppleFocus("Apple Focus", "Bold active line with soft depth blur"),
    ClassicLine("Classic Line", "Clean line-by-line highlight"),
    MinimalCenter("Minimal Center", "Centered lyrics with subtle fade"),
}

enum class ThemeAppearanceMode(val label: String) {
    System("Follow System"),
    Dark("Dark"),
    Light("Light"),
    SongDynamic("Match Song"),
}

enum class AppLanguage(val code: String, val label: String, val gl: String) {
    Indonesia("id", "Bahasa Indonesia", "ID"),
    English("en", "English", "US"),
    Japanese("ja", "日本語", "JP"),
    Korean("ko", "한국어", "KR"),
    Spanish("es", "Español", "ES"),
}

enum class LogoStyle(val label: String) {
    Danzy("D'Music Wave"),
    VinylEmblem("D'Music Vinyl"),
    MinimalMono("D'Music Minimal"),
}

enum class AppFontChoice(val label: String, val fontKey: String) {
    FollowTheme("Ikuti Tema", "theme"),
    Inter("Inter Modern", "Inter"),
    DmSans("DM Sans Clean", "DM Sans"),
    Figtree("Figtree Rounded", "Figtree"),
    GoogleSansFlex("Google Sans", "Google Sans Flex"),
    InstrumentSans("Instrument Sans", "Instrument Sans"),
    SystemSans("System Default", "SansSerif"),
    Serif("Editorial Serif", "Serif"),
    Monospace("Studio Mono", "Monospace"),
    Cursive("Aesthetic Script", "Cursive"),
}

enum class LyricAlignChoice(val label: String) {
    FollowTheme("Ikuti Tema"),
    Left("Rata Kiri"),
    Center("Tengah"),
    Right("Rata Kanan"),
}

enum class LyricWeightChoice(val label: String, val weight: Int) {
    Regular("Regular", 400),
    Medium("Medium", 500),
    SemiBold("SemiBold", 600),
    Bold("Bold", 700),
    ExtraBold("ExtraBold", 800),
}

enum class SeekbarWaveStyle(val label: String) {
    Squiggly("Squiggly Wave"),
    SleekLine("Straight Sleek"),
    WaveformBars("Bar Waveform"),
    GlowLine("Neon Glow"),
}

enum class VisualizerStyle(val label: String) {
    Off("Off"),
    Bars("Spectrum Bars"),
    Ribbon("Flowing Wave"),
    Pulse("Album Pulse"),
    Dots("Orbit Dots"),
}

enum class BannerStyle(val label: String) {
    AlbumDynamic("Dynamic Album"),
    AuroraViolet("Aurora Violet"),
    MidnightCrimson("Midnight Crimson"),
    CyberTeal("Cyber Teal"),
    SunsetGold("Sunset Gold"),
    CustomImage("Custom Photo"),
    Hidden("Hidden"),
}

enum class NotificationArtStyle(val label: String, val subtitle: String) {
    Original("Original Penuh", "Sampul album asli penuh"),
    RoundedCard("Kartu Membulat", "Sampul dengan bingkai membulat & latar gelap"),
    VinylDisc("Piringan Vinyl", "Piringan hitam dengan sampul album di tengah"),
    BlurredGlow("Poster + Glow", "Sampul melayang di atas latar blur lembut"),
    MinimalBadge("Minimalis D'Music", "Ikon bersih D'Music tanpa foto sampul"),
}

enum class NotificationActionChoice(val label: String) {
    Like("Favorit (♥)"),
    Shuffle("Acak"),
    Repeat("Ulangi"),
    Rewind10("Mundur 10d"),
    Forward10("Maju 10d"),
    Stop("Tutup / Stop"),
    None("Kosong"),
}

enum class NotificationSubtitleMode(val label: String) {
    ArtistOnly("Artis saja"),
    ArtistAndAlbum("Artis • Album"),
    ArtistAndQuality("Artis • Kualitas Audio"),
}

data class UserSettings(
    val themeId: String = "aeri",
    val appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.System,
    val appLanguage: AppLanguage = AppLanguage.Indonesia,
    val logoStyle: LogoStyle = LogoStyle.Danzy,
    val seekbarStyle: SeekbarWaveStyle = SeekbarWaveStyle.Squiggly,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.Bars,
    val bannerStyle: BannerStyle = BannerStyle.AlbumDynamic,
    val customBannerPath: String = "",
    val appFontChoice: AppFontChoice = AppFontChoice.FollowTheme,
    val lyricFontChoice: AppFontChoice = AppFontChoice.FollowTheme,
    val lyricAlignChoice: LyricAlignChoice = LyricAlignChoice.FollowTheme,
    val lyricWeightChoice: LyricWeightChoice = LyricWeightChoice.Bold,
    val dynamicAlbumAccent: Boolean = true,
    val animatedBackdrop: Boolean = true,
    val keepScreenOn: Boolean = true,
    val offlineMode: Boolean = false,
    val hideExplicit: Boolean = false,
    val autoplayRadio: Boolean = true,
    val stopOnAppClose: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val hifiEnhancer: Boolean = false,
    // Lyrics
    val lyricDisplayMode: LyricDisplayMode = LyricDisplayMode.KaraokeWave,
    val lyricFontScale: Float = 1.0f,
    val lyricOffsetMs: Int = 0,
    val showRomanization: Boolean = true,
    val karaokeRomanization: Boolean = true,
    val showTranslation: Boolean = false,
    val translationTargetLang: String = "id",
    // Playback & DSP
    val highQualityPremium: Boolean = true,
    val volumeNormalization: Boolean = true,
    val skipSilence: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqPresetName: String = "Flat",
    val eqBandsDb: List<Float> = List(10) { 0f },
    val crossfadeSec: Int = 0,
    // Downloads
    val downloadOpus: Boolean = false,
    val downloadFolderUri: String = "",
    val downloadFolderLabel: String = "Music/D'Music",
    // Notification customization
    val notifArtStyle: NotificationArtStyle = NotificationArtStyle.Original,
    val notifActionLeft: NotificationActionChoice = NotificationActionChoice.Like,
    val notifActionRight: NotificationActionChoice = NotificationActionChoice.Repeat,
    val notifSubtitleMode: NotificationSubtitleMode = NotificationSubtitleMode.ArtistAndAlbum,
    // Scrobbling & Relay
    val listenBrainzToken: String = "",
    val listenBrainzServer: String = "https://api.listenbrainz.org",
    val lastFmApiKey: String = "",
    val lastFmApiSecret: String = "",
    val lastFmSessionKey: String = "",
    val lyricsProxyUrl: String = "",
    val jamServerUrl: String = "wss://jam.aerimusic.app",
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val APPEARANCE_MODE = stringPreferencesKey("appearance_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val LOGO_STYLE = stringPreferencesKey("logo_style")
        val SEEKBAR_STYLE = stringPreferencesKey("seekbar_style")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val BANNER_STYLE = stringPreferencesKey("banner_style")
        val CUSTOM_BANNER_PATH = stringPreferencesKey("custom_banner_path")
        val APP_FONT = stringPreferencesKey("app_font_choice")
        val LYRIC_FONT = stringPreferencesKey("lyric_font_choice")
        val LYRIC_ALIGN = stringPreferencesKey("lyric_align_choice")
        val LYRIC_WEIGHT = stringPreferencesKey("lyric_weight_choice")
        val DYNAMIC_ACCENT = booleanPreferencesKey("dynamic_accent")
        val ANIMATED_BACKDROP = booleanPreferencesKey("animated_backdrop")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        val HIDE_EXPLICIT = booleanPreferencesKey("hide_explicit")
        val AUTOPLAY_RADIO = booleanPreferencesKey("autoplay_radio")
        val STOP_ON_APP_CLOSE = booleanPreferencesKey("stop_on_app_close")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val HIFI_ENHANCER = booleanPreferencesKey("hifi_enhancer")
        val LYRIC_MODE = stringPreferencesKey("lyric_mode")
        val LYRIC_SCALE_PCT = intPreferencesKey("lyric_scale_pct")
        val LYRIC_OFFSET_MS = intPreferencesKey("lyric_offset_ms")
        val SHOW_ROMAN = booleanPreferencesKey("show_roman")
        val KARAOKE_ROMAN = booleanPreferencesKey("karaoke_roman")
        val SHOW_TRANS = booleanPreferencesKey("show_trans")
        val TRANS_LANG = stringPreferencesKey("trans_lang")
        val HQ_PREMIUM = booleanPreferencesKey("hq_premium")
        val NORMALIZATION = booleanPreferencesKey("normalization")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val DOWNLOAD_OPUS = booleanPreferencesKey("download_opus")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val NOTIF_ART_STYLE = stringPreferencesKey("notif_art_style")
        val NOTIF_ACTION_LEFT = stringPreferencesKey("notif_action_left")
        val NOTIF_ACTION_RIGHT = stringPreferencesKey("notif_action_right")
        val NOTIF_SUBTITLE_MODE = stringPreferencesKey("notif_subtitle_mode")
        val LB_TOKEN = stringPreferencesKey("lb_token")
        val LB_SERVER = stringPreferencesKey("lb_server")
        val LFM_KEY = stringPreferencesKey("lfm_key")
        val LFM_SECRET = stringPreferencesKey("lfm_secret")
        val LFM_SK = stringPreferencesKey("lfm_sk")
        val LYRICS_PROXY = stringPreferencesKey("lyrics_proxy")
        val JAM_SERVER = stringPreferencesKey("jam_server")
    }

    val settings: Flow<UserSettings> = context.danzyDataStore.data.map { p ->
        val bands = p[Keys.EQ_BANDS]?.split(',')?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 } ?: List(10) { 0f }
        UserSettings(
            themeId = p[Keys.THEME_ID] ?: "aeri",
            appearanceMode = ThemeAppearanceMode.entries.firstOrNull { it.name == p[Keys.APPEARANCE_MODE] }
                ?: ThemeAppearanceMode.System,
            appLanguage = AppLanguage.entries.firstOrNull { it.name == p[Keys.APP_LANGUAGE] }
                ?: AppLanguage.Indonesia,
            logoStyle = LogoStyle.entries.firstOrNull { it.name == p[Keys.LOGO_STYLE] }
                ?: LogoStyle.Danzy,
            seekbarStyle = SeekbarWaveStyle.entries.firstOrNull { it.name == p[Keys.SEEKBAR_STYLE] }
                ?: SeekbarWaveStyle.Squiggly,
            visualizerStyle = VisualizerStyle.entries.firstOrNull { it.name == p[Keys.VISUALIZER_STYLE] }
                ?: VisualizerStyle.Bars,
            bannerStyle = BannerStyle.entries.firstOrNull { it.name == p[Keys.BANNER_STYLE] }
                ?: BannerStyle.AlbumDynamic,
            customBannerPath = p[Keys.CUSTOM_BANNER_PATH] ?: "",
            appFontChoice = AppFontChoice.entries.firstOrNull { it.name == p[Keys.APP_FONT] }
                ?: AppFontChoice.FollowTheme,
            lyricFontChoice = AppFontChoice.entries.firstOrNull { it.name == p[Keys.LYRIC_FONT] }
                ?: AppFontChoice.FollowTheme,
            lyricAlignChoice = LyricAlignChoice.entries.firstOrNull { it.name == p[Keys.LYRIC_ALIGN] }
                ?: LyricAlignChoice.FollowTheme,
            lyricWeightChoice = LyricWeightChoice.entries.firstOrNull { it.name == p[Keys.LYRIC_WEIGHT] }
                ?: LyricWeightChoice.Bold,
            dynamicAlbumAccent = p[Keys.DYNAMIC_ACCENT] ?: true,
            animatedBackdrop = p[Keys.ANIMATED_BACKDROP] ?: true,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            offlineMode = p[Keys.OFFLINE_MODE] ?: false,
            hideExplicit = p[Keys.HIDE_EXPLICIT] ?: false,
            autoplayRadio = p[Keys.AUTOPLAY_RADIO] ?: true,
            stopOnAppClose = p[Keys.STOP_ON_APP_CLOSE] ?: true,
            autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: true,
            hifiEnhancer = p[Keys.HIFI_ENHANCER] ?: false,
            lyricDisplayMode = LyricDisplayMode.entries.firstOrNull { it.name == p[Keys.LYRIC_MODE] }
                ?: LyricDisplayMode.KaraokeWave,
            lyricFontScale = (p[Keys.LYRIC_SCALE_PCT] ?: 100) / 100f,
            lyricOffsetMs = p[Keys.LYRIC_OFFSET_MS] ?: 0,
            showRomanization = p[Keys.SHOW_ROMAN] ?: true,
            karaokeRomanization = p[Keys.KARAOKE_ROMAN] ?: true,
            showTranslation = p[Keys.SHOW_TRANS] ?: false,
            translationTargetLang = p[Keys.TRANS_LANG] ?: "id",
            highQualityPremium = p[Keys.HQ_PREMIUM] ?: true,
            volumeNormalization = p[Keys.NORMALIZATION] ?: true,
            skipSilence = p[Keys.SKIP_SILENCE] ?: false,
            sponsorBlockEnabled = p[Keys.SPONSOR_BLOCK] ?: true,
            eqEnabled = p[Keys.EQ_ENABLED] ?: false,
            eqPresetName = p[Keys.EQ_PRESET] ?: "Flat",
            eqBandsDb = bands,
            crossfadeSec = (p[Keys.CROSSFADE_SEC] ?: 0).coerceIn(0, 12),
            downloadOpus = p[Keys.DOWNLOAD_OPUS] ?: false,
            downloadFolderUri = p[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            downloadFolderLabel = p[Keys.DOWNLOAD_FOLDER_LABEL]?.takeIf { it.isNotBlank() } ?: "Music/D'Music",
            notifArtStyle = NotificationArtStyle.entries.firstOrNull { it.name == p[Keys.NOTIF_ART_STYLE] }
                ?: NotificationArtStyle.Original,
            notifActionLeft = NotificationActionChoice.entries.firstOrNull { it.name == p[Keys.NOTIF_ACTION_LEFT] }
                ?: NotificationActionChoice.Like,
            notifActionRight = NotificationActionChoice.entries.firstOrNull { it.name == p[Keys.NOTIF_ACTION_RIGHT] }
                ?: NotificationActionChoice.Repeat,
            notifSubtitleMode = NotificationSubtitleMode.entries.firstOrNull { it.name == p[Keys.NOTIF_SUBTITLE_MODE] }
                ?: NotificationSubtitleMode.ArtistAndAlbum,
            listenBrainzToken = p[Keys.LB_TOKEN] ?: "",
            listenBrainzServer = p[Keys.LB_SERVER] ?: "https://api.listenbrainz.org",
            lastFmApiKey = p[Keys.LFM_KEY] ?: "",
            lastFmApiSecret = p[Keys.LFM_SECRET] ?: "",
            lastFmSessionKey = p[Keys.LFM_SK] ?: "",
            lyricsProxyUrl = p[Keys.LYRICS_PROXY] ?: "",
            jamServerUrl = p[Keys.JAM_SERVER] ?: "wss://jam.aerimusic.app",
        )
    }

    suspend fun setThemeId(id: String) = context.danzyDataStore.edit { it[Keys.THEME_ID] = id }
    suspend fun setAppearanceMode(mode: ThemeAppearanceMode) = context.danzyDataStore.edit { it[Keys.APPEARANCE_MODE] = mode.name }
    suspend fun setAppLanguage(lang: AppLanguage) = context.danzyDataStore.edit { it[Keys.APP_LANGUAGE] = lang.name }
    suspend fun setLogoStyle(style: LogoStyle) = context.danzyDataStore.edit { it[Keys.LOGO_STYLE] = style.name }
    suspend fun setSeekbarStyle(style: SeekbarWaveStyle) = context.danzyDataStore.edit { it[Keys.SEEKBAR_STYLE] = style.name }
    suspend fun setVisualizerStyle(style: VisualizerStyle) = context.danzyDataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    suspend fun setBannerStyle(style: BannerStyle) = context.danzyDataStore.edit { it[Keys.BANNER_STYLE] = style.name }
    suspend fun setCustomBannerPath(path: String) = context.danzyDataStore.edit { it[Keys.CUSTOM_BANNER_PATH] = path }
    suspend fun setAppFontChoice(font: AppFontChoice) = context.danzyDataStore.edit { it[Keys.APP_FONT] = font.name }
    suspend fun setLyricFontChoice(font: AppFontChoice) = context.danzyDataStore.edit { it[Keys.LYRIC_FONT] = font.name }
    suspend fun setLyricAlignChoice(align: LyricAlignChoice) = context.danzyDataStore.edit { it[Keys.LYRIC_ALIGN] = align.name }
    suspend fun setLyricWeightChoice(weight: LyricWeightChoice) = context.danzyDataStore.edit { it[Keys.LYRIC_WEIGHT] = weight.name }
    suspend fun setDynamicAccent(on: Boolean) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ACCENT] = on }
    suspend fun setAnimatedBackdrop(on: Boolean) = context.danzyDataStore.edit { it[Keys.ANIMATED_BACKDROP] = on }
    suspend fun setKeepScreenOn(on: Boolean) = context.danzyDataStore.edit { it[Keys.KEEP_SCREEN_ON] = on }
    suspend fun setOfflineMode(on: Boolean) = context.danzyDataStore.edit { it[Keys.OFFLINE_MODE] = on }
    suspend fun setHideExplicit(on: Boolean) = context.danzyDataStore.edit { it[Keys.HIDE_EXPLICIT] = on }
    suspend fun setAutoplayRadio(on: Boolean) = context.danzyDataStore.edit { it[Keys.AUTOPLAY_RADIO] = on }
    suspend fun setStopOnAppClose(on: Boolean) = context.danzyDataStore.edit { it[Keys.STOP_ON_APP_CLOSE] = on }
    suspend fun setAutoCheckUpdates(on: Boolean) = context.danzyDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = on }
    suspend fun setHifiEnhancer(on: Boolean) = context.danzyDataStore.edit { it[Keys.HIFI_ENHANCER] = on }
    suspend fun setLyricDisplayMode(mode: LyricDisplayMode) = context.danzyDataStore.edit { it[Keys.LYRIC_MODE] = mode.name }
    suspend fun setLyricFontScale(scale: Float) = context.danzyDataStore.edit { it[Keys.LYRIC_SCALE_PCT] = (scale * 100).toInt().coerceIn(75, 145) }
    suspend fun setLyricOffsetMs(ms: Int) = context.danzyDataStore.edit { it[Keys.LYRIC_OFFSET_MS] = ms.coerceIn(-5000, 5000) }
    suspend fun setShowRomanization(on: Boolean) = context.danzyDataStore.edit { it[Keys.SHOW_ROMAN] = on }
    suspend fun setKaraokeRomanization(on: Boolean) = context.danzyDataStore.edit { it[Keys.KARAOKE_ROMAN] = on }
    suspend fun setShowTranslation(on: Boolean) = context.danzyDataStore.edit { it[Keys.SHOW_TRANS] = on }
    suspend fun setTranslationLang(lang: String) = context.danzyDataStore.edit { it[Keys.TRANS_LANG] = lang }
    suspend fun setHighQualityPremium(on: Boolean) = context.danzyDataStore.edit { it[Keys.HQ_PREMIUM] = on }
    suspend fun setVolumeNormalization(on: Boolean) = context.danzyDataStore.edit { it[Keys.NORMALIZATION] = on }
    suspend fun setSkipSilence(on: Boolean) = context.danzyDataStore.edit { it[Keys.SKIP_SILENCE] = on }
    suspend fun setSponsorBlock(on: Boolean) = context.danzyDataStore.edit { it[Keys.SPONSOR_BLOCK] = on }
    suspend fun setEqEnabled(on: Boolean) = context.danzyDataStore.edit { it[Keys.EQ_ENABLED] = on }
    suspend fun setEqBands(presetName: String, bands: List<Float>) = context.danzyDataStore.edit {
        it[Keys.EQ_PRESET] = presetName
        it[Keys.EQ_BANDS] = bands.joinToString(",") { v -> "%.1f".format(v) }
    }
    suspend fun setCrossfadeSec(sec: Int) = context.danzyDataStore.edit { it[Keys.CROSSFADE_SEC] = sec.coerceIn(0, 12) }
    suspend fun setDownloadOpus(on: Boolean) = context.danzyDataStore.edit { it[Keys.DOWNLOAD_OPUS] = on }
    suspend fun setDownloadFolder(uri: String, label: String) = context.danzyDataStore.edit {
        it[Keys.DOWNLOAD_FOLDER_URI] = uri.trim()
        it[Keys.DOWNLOAD_FOLDER_LABEL] = label.trim().ifBlank { "Music/D'Music" }
    }
    suspend fun setNotifArtStyle(style: NotificationArtStyle) = context.danzyDataStore.edit { it[Keys.NOTIF_ART_STYLE] = style.name }
    suspend fun setNotifActionLeft(action: NotificationActionChoice) = context.danzyDataStore.edit { it[Keys.NOTIF_ACTION_LEFT] = action.name }
    suspend fun setNotifActionRight(action: NotificationActionChoice) = context.danzyDataStore.edit { it[Keys.NOTIF_ACTION_RIGHT] = action.name }
    suspend fun setNotifSubtitleMode(mode: NotificationSubtitleMode) = context.danzyDataStore.edit { it[Keys.NOTIF_SUBTITLE_MODE] = mode.name }
    suspend fun setListenBrainz(token: String, server: String) = context.danzyDataStore.edit {
        it[Keys.LB_TOKEN] = token.trim()
        it[Keys.LB_SERVER] = server.trim().ifBlank { "https://api.listenbrainz.org" }
    }
    suspend fun setLastFm(apiKey: String, apiSecret: String, sessionKey: String) = context.danzyDataStore.edit {
        it[Keys.LFM_KEY] = apiKey.trim()
        it[Keys.LFM_SECRET] = apiSecret.trim()
        it[Keys.LFM_SK] = sessionKey.trim()
    }
    suspend fun setJamServerUrl(url: String) = context.danzyDataStore.edit {
        it[Keys.JAM_SERVER] = url.trim().ifBlank { "wss://jam.aerimusic.app" }
    }
}

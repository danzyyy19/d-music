package com.dmusic.app.core.vault

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dmusic.app.core.network.ProxyMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.danzyDataStore by preferencesDataStore(name = "danzy_settings")

enum class LyricDisplayMode(val label: String, val subtitle: String) {
    KaraokeWave("Karaoke Wave", "Sorotan kata demi kata halus & mengambang"),
    AppleFocus("Apple Focus", "Baris aktif tebal dengan blur kedalaman lembut"),
    ClassicLine("Baris Klasik", "Sorotan bersih baris demi baris"),
    MinimalCenter("Minimal Tengah", "Lirik rata tengah dengan pudar halus"),
}

enum class ThemeAppearanceMode(val label: String) {
    System("Ikuti Sistem"),
    Dark("Gelap"),
    Light("Terang"),
    SongDynamic("Ikuti Lagu"),
}

enum class AppLanguage(val code: String, val label: String, val gl: String) {
    Indonesia("id", "Bahasa Indonesia", "ID"),
    English("en", "English", "US"),
    Malay("ms", "Bahasa Melayu", "MY"),
    Japanese("ja", "日本語", "JP"),
    Korean("ko", "한국어", "KR"),
    Spanish("es", "Español", "ES"),
}

enum class LockscreenStyle(val label: String, val subtitle: String) {
    BlurCover("Blur Sampul", "Latar belakang warna sampul blur atmosferik"),
    FullPoster("Poster Penuh", "Foto sampul layar penuh dengan gradasi elegan"),
    MinimalDark("Gelap Minimal", "Hitam pekat hemat baterai AMOLED"),
}

enum class LockscreenClockStyle(val label: String) {
    LargeCenter("Jam Besar"),
    CompactTop("Jam Ringkas"),
    Hidden("Sembunyikan"),
}

enum class LockscreenLyricMode(val label: String) {
    Off("Mati"),
    SingleLine("1 Baris Aktif"),
    MultiLine("3 Baris Karaoke"),
}

enum class LogoStyle(val label: String) {
    Wave("D'Music Wave"),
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
    Squiggly("Gelombang"),
    SleekLine("Garis Halus"),
    WaveformBars("Waveform"),
    GlowLine("Aksen Halus"),
}

enum class VisualizerStyle(val label: String) {
    Off("Mati"),
    Bars("Spektrum Bar"),
    Ribbon("Pita Gelombang"),
    Pulse("Pulsa"),
    Dots("Titik"),
}

enum class BannerStyle(val label: String) {
    AlbumDynamic("Sampul Lagu"),
    ThemeMatch("Ikuti Tema"),
    AuroraViolet("Studio Violet"),
    MidnightCrimson("Crimson Redup"),
    CyberTeal("Biru Samudra"),
    SunsetGold("Hangat Amber"),
    CustomImage("Foto Galeri"),
    Hidden("Sembunyikan"),
}

enum class NotificationArtStyle(val label: String, val subtitle: String) {
    Original("Original Penuh", "Sampul album asli penuh"),
    RoundedCard("Kartu Membulat", "Sampul dengan bingkai membulat & latar gelap"),
    VinylDisc("Piringan Vinyl", "Piringan hitam dengan sampul album di tengah"),
    BlurredGlow("Poster + Glow", "Sampul melayang di atas latar blur lembut"),
    MinimalBadge("Minimalis D'Music", "Ikon bersih D'Music tanpa foto sampul"),
}

enum class NotificationActionChoice(val label: String) {
    Like("Favorit"),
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

enum class WidgetStylePreset(val label: String, val subtitle: String, val sizeHint: String) {
    EditorialCard("Kartu Album", "Sampul besar, kontrol & progres", "4×2"),
    CompactPill("Kapsul Ringkas", "Bilah ramping hemat ruang layar", "4×1"),
    VinylTurntable("Piringan Vinyl", "Piringan hitam + sampul tengah", "2×2"),
    PosterFull("Poster Penuh", "Sampul penuh & gradasi halus", "4×2"),
}

enum class WidgetSurfaceMode(val label: String) {
    AlbumAdaptive("Sampul"),
    DarkGraphite("Grafit"),
    LightPaper("Kertas"),
    FrostedGlass("Kaca"),
}

enum class WidgetCornerStyle(val label: String, val radiusDp: Int) {
    Soft("Lembut", 24),
    Pill("Bulat", 32),
    Crisp("Tegas", 12),
}

enum class DynamicIslandStyle(val label: String, val subtitle: String) {
    Lyrics("Lirik", "Sampul, lirik sinkron & gelombang"),
    Minimal("Ringkas", "Gaya iPhone murni tanpa teks"),
    TrackInfo("Judul", "Sampul, judul lagu & gelombang"),
}

enum class DynamicIslandSurface(val label: String) {
    OledBlack("OLED"),
    FrostedDark("Kaca"),
    AlbumAdaptive("Sampul"),
    FrostedLight("Terang"),
}

enum class DynamicIslandSize(val label: String, val widthFactor: Float) {
    Compact("Kecil", 0.88f),
    Medium("Sedang", 1.0f),
    Wide("Lebar", 1.14f),
}

enum class DynamicIslandCameraMode(val label: String, val subtitle: String) {
    WrapCenter("Tengah", "Bungkus lubang kamera tengah (Samsung A56 / Pixel)"),
    WrapLeft("Kiri", "Bungkus lubang kamera sudut kiri"),
    WrapRight("Kanan", "Bungkus lubang kamera sudut kanan"),
    BelowCamera("Bawah", "Melayang tepat di bawah kamera depan"),
}

enum class AudioQualityTier(val label: String, val shortLabel: String, val subtitle: String) {
    Ultra("Ultra (256k+)", "256k+", "Opus/AAC tertinggi & Premium 256 kbps"),
    High("Tinggi (160k)", "160k", "Opus 160 kbps jernih & seimbang"),
    Medium("Sedang (128k)", "128k", "AAC/Opus stabil hemat baterai & kuota"),
    DataSaver("Hemat (64k)", "64k", "Opus 48–64 kbps super hemat data seluler"),
}

data class UserSettings(
    val themeId: String = "aeri",
    val appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.System,
    val appLanguage: AppLanguage = AppLanguage.Indonesia,
    val logoStyle: LogoStyle = LogoStyle.Wave,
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
    val stopOnAppClose: Boolean = false,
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
    // Inline flowing karaoke mini lyrics directly under album art on Player screen
    val showMiniLyricsOnPlayer: Boolean = false,
    val miniLyricsShowOriginal: Boolean = true,
    val miniLyricsShowRomanization: Boolean = false,
    val miniLyricsShowTranslation: Boolean = true,
    val miniLyricsFontSp: Int = 18,
    // Customizable Lockscreen Player
    val lockscreenEnabled: Boolean = false,
    val lockscreenStyle: LockscreenStyle = LockscreenStyle.BlurCover,
    val lockscreenClockStyle: LockscreenClockStyle = LockscreenClockStyle.LargeCenter,
    val lockscreenLyricMode: LockscreenLyricMode = LockscreenLyricMode.SingleLine,
    val lockscreenShowRomanization: Boolean = false,
    val lockscreenShowTranslation: Boolean = true,
    // Dynamic Island floating lyrics overlay (iPhone-style fluid & customizable + punch-hole calibration)
    val dynamicIslandLyricsEnabled: Boolean = false,
    val dynamicIslandStyle: DynamicIslandStyle = DynamicIslandStyle.Lyrics,
    val dynamicIslandSurface: DynamicIslandSurface = DynamicIslandSurface.OledBlack,
    val dynamicIslandSize: DynamicIslandSize = DynamicIslandSize.Medium,
    val dynamicIslandCameraMode: DynamicIslandCameraMode = DynamicIslandCameraMode.WrapCenter,
    val dynamicIslandCutoutGapDp: Int = 30,
    val dynamicIslandCompactHeightDp: Int = 34,
    val dynamicIslandShowWaveform: Boolean = true,
    val dynamicIslandHideInApp: Boolean = true,
    val dynamicIslandHideWhenPaused: Boolean = true,
    val dynamicIslandOffsetX: Int = 0,
    val dynamicIslandOffsetY: Int = 6,
    // Playback & DSP + Adaptive Wi-Fi / Cellular quality
    val highQualityPremium: Boolean = true,
    val wifiAudioQuality: AudioQualityTier = AudioQualityTier.Ultra,
    val cellularAudioQuality: AudioQualityTier = AudioQualityTier.Medium,
    val volumeNormalization: Boolean = true,
    val skipSilence: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val preferStudioAudio: Boolean = true,
    val showSeekbarHeatmap: Boolean = true,
    val preferredVideoHeight: Int = 0, // 0 = Auto (HLS), else 1080/720/480/360
    val eqEnabled: Boolean = false,
    val eqPresetName: String = "Flat",
    val eqBandsDb: List<Float> = List(10) { 0f },
    val monoAudio: Boolean = false,
    val audioBalance: Float = 0f, // -1f Left .. 0f Center .. +1f Right
    val btAutoEqEnabled: Boolean = true,
    val btDeviceEqProfilesJson: String = "{}",
    val crossfadeSec: Int = 0,
    val smoothAudioDucking: Boolean = true,
    val autoResumeAfterMedia: Boolean = true,
    val audioCacheLimitMb: Int = 250, // 0 = Off, 100..2048 MB SimpleCache LRU quota
    // Network & Proxy
    val proxyMode: ProxyMode = ProxyMode.System,
    val proxyCustomUrl: String = "",
    val backupStreamHls: Boolean = false,
    // Downloads & External Local Music
    val downloadOpus: Boolean = false,
    val downloadWifiOnly: Boolean = false,
    val downloadFolderUri: String = "",
    val downloadFolderLabel: String = "Music/D'Music",
    val localMusicEnabled: Boolean = true,
    val localMusicFolders: Set<String> = emptySet(),
    val dismissedCapsuleMonthKey: String = "",
    // Notification customization
    val notifArtStyle: NotificationArtStyle = NotificationArtStyle.Original,
    val notifActionLeft: NotificationActionChoice = NotificationActionChoice.Like,
    val notifActionRight: NotificationActionChoice = NotificationActionChoice.Repeat,
    val notifSubtitleMode: NotificationSubtitleMode = NotificationSubtitleMode.ArtistAndAlbum,
    // Home Screen Widget customization
    val widgetStylePreset: WidgetStylePreset = WidgetStylePreset.EditorialCard,
    val widgetSurfaceMode: WidgetSurfaceMode = WidgetSurfaceMode.AlbumAdaptive,
    val widgetCornerStyle: WidgetCornerStyle = WidgetCornerStyle.Soft,
    val widgetShowFavorite: Boolean = true,
    // Scrobbling, Discord RPC & Relay
    val discordRpcEnabled: Boolean = false,
    val discordAppName: String = "D'Music",
    val discordShowWhenPaused: Boolean = false,
    val discordShowButtons: Boolean = true,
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
        val SHOW_MINI_LYRICS = booleanPreferencesKey("show_mini_lyrics_player")
        val MINI_LYRICS_ORIG = booleanPreferencesKey("mini_lyrics_orig")
        val MINI_LYRICS_ROMAN = booleanPreferencesKey("mini_lyrics_roman")
        val MINI_LYRICS_TRANS = booleanPreferencesKey("mini_lyrics_trans")
        val MINI_LYRICS_FONT_SP = intPreferencesKey("mini_lyrics_font_sp")
        val LOCKSCREEN_ENABLED = booleanPreferencesKey("lockscreen_enabled")
        val LOCKSCREEN_STYLE = stringPreferencesKey("lockscreen_style")
        val LOCKSCREEN_CLOCK = stringPreferencesKey("lockscreen_clock")
        val LOCKSCREEN_LYRIC_MODE = stringPreferencesKey("lockscreen_lyric_mode")
        val LOCKSCREEN_ROMAN = booleanPreferencesKey("lockscreen_roman")
        val LOCKSCREEN_TRANS = booleanPreferencesKey("lockscreen_trans")
        val DYNAMIC_ISLAND_LYRICS = booleanPreferencesKey("dynamic_island_lyrics")
        val DYNAMIC_ISLAND_STYLE = stringPreferencesKey("dynamic_island_style")
        val DYNAMIC_ISLAND_SURFACE = stringPreferencesKey("dynamic_island_surface")
        val DYNAMIC_ISLAND_SIZE = stringPreferencesKey("dynamic_island_size")
        val DYNAMIC_ISLAND_CAMERA_MODE = stringPreferencesKey("dynamic_island_camera_mode")
        val DYNAMIC_ISLAND_CUTOUT_GAP_DP = intPreferencesKey("dynamic_island_cutout_gap_dp")
        val DYNAMIC_ISLAND_COMPACT_H_DP = intPreferencesKey("dynamic_island_compact_h_dp")
        val DYNAMIC_ISLAND_WAVEFORM = booleanPreferencesKey("dynamic_island_waveform")
        val DYNAMIC_ISLAND_HIDE_IN_APP = booleanPreferencesKey("dynamic_island_hide_in_app")
        val DYNAMIC_ISLAND_HIDE_PAUSED = booleanPreferencesKey("dynamic_island_hide_paused")
        val DYNAMIC_ISLAND_OFFSET_X = intPreferencesKey("dynamic_island_offset_x")
        val DYNAMIC_ISLAND_OFFSET_Y = intPreferencesKey("dynamic_island_offset_y")
        val HQ_PREMIUM = booleanPreferencesKey("hq_premium")
        val WIFI_AUDIO_QUALITY = stringPreferencesKey("wifi_audio_quality")
        val CELLULAR_AUDIO_QUALITY = stringPreferencesKey("cellular_audio_quality")
        val NORMALIZATION = booleanPreferencesKey("normalization")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block")
        val PREFER_STUDIO_AUDIO = booleanPreferencesKey("prefer_studio_audio")
        val SHOW_HEATMAP = booleanPreferencesKey("show_heatmap")
        val PREFERRED_VIDEO_HEIGHT = intPreferencesKey("preferred_video_height")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val MONO_AUDIO = booleanPreferencesKey("mono_audio")
        val AUDIO_BALANCE_PCT = intPreferencesKey("audio_balance_pct")
        val BT_AUTO_EQ = booleanPreferencesKey("bt_auto_eq")
        val BT_EQ_PROFILES = stringPreferencesKey("bt_eq_profiles_json")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val SMOOTH_AUDIO_DUCKING = booleanPreferencesKey("smooth_audio_ducking")
        val AUTO_RESUME_AFTER_MEDIA = booleanPreferencesKey("auto_resume_after_media")
        val AUDIO_CACHE_LIMIT_MB = intPreferencesKey("audio_cache_limit_mb")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_CUSTOM_URL = stringPreferencesKey("proxy_custom_url")
        val BACKUP_STREAM_HLS = booleanPreferencesKey("backup_stream_hls")
        val DOWNLOAD_OPUS = booleanPreferencesKey("download_opus")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val LOCAL_MUSIC_ENABLED = booleanPreferencesKey("local_music_enabled")
        val LOCAL_MUSIC_FOLDERS = stringPreferencesKey("local_music_folders")
        val DISMISSED_CAPSULE_MONTH = stringPreferencesKey("dismissed_capsule_month")
        val NOTIF_ART_STYLE = stringPreferencesKey("notif_art_style")
        val NOTIF_ACTION_LEFT = stringPreferencesKey("notif_action_left")
        val NOTIF_ACTION_RIGHT = stringPreferencesKey("notif_action_right")
        val NOTIF_SUBTITLE_MODE = stringPreferencesKey("notif_subtitle_mode")
        val WIDGET_STYLE = stringPreferencesKey("widget_style_preset")
        val WIDGET_SURFACE = stringPreferencesKey("widget_surface_mode")
        val WIDGET_CORNER = stringPreferencesKey("widget_corner_style")
        val WIDGET_SHOW_FAV = booleanPreferencesKey("widget_show_favorite")
        val DISCORD_ENABLED = booleanPreferencesKey("discord_rpc_enabled")
        val DISCORD_APP_NAME = stringPreferencesKey("discord_app_name")
        val DISCORD_SHOW_PAUSED = booleanPreferencesKey("discord_show_paused")
        val DISCORD_SHOW_BUTTONS = booleanPreferencesKey("discord_show_buttons")
        val LB_TOKEN = stringPreferencesKey("lb_token")
        val LB_SERVER = stringPreferencesKey("lb_server")
        val LFM_KEY = stringPreferencesKey("lfm_key")
        val LFM_SECRET = stringPreferencesKey("lfm_secret")
        val LFM_SK = stringPreferencesKey("lfm_sk")
        val LYRICS_PROXY = stringPreferencesKey("lyrics_proxy")
        val JAM_SERVER = stringPreferencesKey("jam_server")
    }

    val settings: Flow<UserSettings> = context.danzyDataStore.data.map { p ->
        val bands = parseEqBands(p[Keys.EQ_BANDS])
        UserSettings(
            themeId = p[Keys.THEME_ID] ?: "aeri",
            appearanceMode = ThemeAppearanceMode.entries.firstOrNull { it.name == p[Keys.APPEARANCE_MODE] }
                ?: ThemeAppearanceMode.System,
            appLanguage = AppLanguage.entries.firstOrNull { it.name == p[Keys.APP_LANGUAGE] }
                ?: AppLanguage.Indonesia,
            logoStyle = LogoStyle.entries.firstOrNull { it.name == p[Keys.LOGO_STYLE] }
                ?: LogoStyle.Wave,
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
            stopOnAppClose = p[Keys.STOP_ON_APP_CLOSE] ?: false,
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
            showMiniLyricsOnPlayer = p[Keys.SHOW_MINI_LYRICS] ?: false,
            miniLyricsShowOriginal = p[Keys.MINI_LYRICS_ORIG] ?: true,
            miniLyricsShowRomanization = p[Keys.MINI_LYRICS_ROMAN] ?: false,
            miniLyricsShowTranslation = p[Keys.MINI_LYRICS_TRANS] ?: true,
            miniLyricsFontSp = (p[Keys.MINI_LYRICS_FONT_SP] ?: 18).coerceIn(14, 28),
            lockscreenEnabled = p[Keys.LOCKSCREEN_ENABLED] ?: false,
            lockscreenStyle = LockscreenStyle.entries.firstOrNull { it.name == p[Keys.LOCKSCREEN_STYLE] }
                ?: LockscreenStyle.BlurCover,
            lockscreenClockStyle = LockscreenClockStyle.entries.firstOrNull { it.name == p[Keys.LOCKSCREEN_CLOCK] }
                ?: LockscreenClockStyle.LargeCenter,
            lockscreenLyricMode = LockscreenLyricMode.entries.firstOrNull { it.name == p[Keys.LOCKSCREEN_LYRIC_MODE] }
                ?: LockscreenLyricMode.SingleLine,
            lockscreenShowRomanization = p[Keys.LOCKSCREEN_ROMAN] ?: false,
            lockscreenShowTranslation = p[Keys.LOCKSCREEN_TRANS] ?: true,
            dynamicIslandLyricsEnabled = p[Keys.DYNAMIC_ISLAND_LYRICS] ?: false,
            dynamicIslandStyle = DynamicIslandStyle.entries.firstOrNull { it.name == p[Keys.DYNAMIC_ISLAND_STYLE] }
                ?: DynamicIslandStyle.Lyrics,
            dynamicIslandSurface = DynamicIslandSurface.entries.firstOrNull { it.name == p[Keys.DYNAMIC_ISLAND_SURFACE] }
                ?: DynamicIslandSurface.OledBlack,
            dynamicIslandSize = DynamicIslandSize.entries.firstOrNull { it.name == p[Keys.DYNAMIC_ISLAND_SIZE] }
                ?: DynamicIslandSize.Medium,
            dynamicIslandCameraMode = DynamicIslandCameraMode.entries.firstOrNull { it.name == p[Keys.DYNAMIC_ISLAND_CAMERA_MODE] }
                ?: DynamicIslandCameraMode.WrapCenter,
            dynamicIslandCutoutGapDp = (p[Keys.DYNAMIC_ISLAND_CUTOUT_GAP_DP] ?: 30).coerceIn(0, 64),
            dynamicIslandCompactHeightDp = (p[Keys.DYNAMIC_ISLAND_COMPACT_H_DP] ?: 34).coerceIn(28, 48),
            dynamicIslandShowWaveform = p[Keys.DYNAMIC_ISLAND_WAVEFORM] ?: true,
            dynamicIslandHideInApp = p[Keys.DYNAMIC_ISLAND_HIDE_IN_APP] ?: true,
            dynamicIslandHideWhenPaused = p[Keys.DYNAMIC_ISLAND_HIDE_PAUSED] ?: true,
            dynamicIslandOffsetX = (p[Keys.DYNAMIC_ISLAND_OFFSET_X] ?: 0).coerceIn(-120, 120),
            dynamicIslandOffsetY = (p[Keys.DYNAMIC_ISLAND_OFFSET_Y] ?: 6).coerceIn(-12, 160),
            highQualityPremium = p[Keys.HQ_PREMIUM] ?: true,
            wifiAudioQuality = AudioQualityTier.entries.firstOrNull { it.name == p[Keys.WIFI_AUDIO_QUALITY] }
                ?: AudioQualityTier.Ultra,
            cellularAudioQuality = AudioQualityTier.entries.firstOrNull { it.name == p[Keys.CELLULAR_AUDIO_QUALITY] }
                ?: AudioQualityTier.Medium,
            volumeNormalization = p[Keys.NORMALIZATION] ?: true,
            skipSilence = p[Keys.SKIP_SILENCE] ?: false,
            sponsorBlockEnabled = p[Keys.SPONSOR_BLOCK] ?: true,
            preferStudioAudio = p[Keys.PREFER_STUDIO_AUDIO] ?: true,
            showSeekbarHeatmap = p[Keys.SHOW_HEATMAP] ?: true,
            preferredVideoHeight = p[Keys.PREFERRED_VIDEO_HEIGHT] ?: 0,
            eqEnabled = p[Keys.EQ_ENABLED] ?: false,
            eqPresetName = p[Keys.EQ_PRESET] ?: "Flat",
            eqBandsDb = bands,
            monoAudio = p[Keys.MONO_AUDIO] ?: false,
            audioBalance = ((p[Keys.AUDIO_BALANCE_PCT] ?: 0).coerceIn(-100, 100)) / 100f,
            btAutoEqEnabled = p[Keys.BT_AUTO_EQ] ?: true,
            btDeviceEqProfilesJson = p[Keys.BT_EQ_PROFILES]?.takeIf { it.isNotBlank() } ?: "{}",
            crossfadeSec = (p[Keys.CROSSFADE_SEC] ?: 0).coerceIn(0, 12),
            smoothAudioDucking = p[Keys.SMOOTH_AUDIO_DUCKING] ?: true,
            autoResumeAfterMedia = p[Keys.AUTO_RESUME_AFTER_MEDIA] ?: true,
            audioCacheLimitMb = (p[Keys.AUDIO_CACHE_LIMIT_MB] ?: 250).coerceIn(0, 2048),
            proxyMode = ProxyMode.entries.firstOrNull { it.name == p[Keys.PROXY_MODE] } ?: ProxyMode.System,
            proxyCustomUrl = p[Keys.PROXY_CUSTOM_URL] ?: "",
            backupStreamHls = p[Keys.BACKUP_STREAM_HLS] ?: false,
            downloadOpus = p[Keys.DOWNLOAD_OPUS] ?: false,
            downloadWifiOnly = p[Keys.DOWNLOAD_WIFI_ONLY] ?: false,
            downloadFolderUri = p[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            downloadFolderLabel = p[Keys.DOWNLOAD_FOLDER_LABEL]?.takeIf { it.isNotBlank() } ?: "Music/D'Music",
            localMusicEnabled = p[Keys.LOCAL_MUSIC_ENABLED] ?: true,
            localMusicFolders = p[Keys.LOCAL_MUSIC_FOLDERS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty(),
            dismissedCapsuleMonthKey = p[Keys.DISMISSED_CAPSULE_MONTH] ?: "",
            notifArtStyle = NotificationArtStyle.entries.firstOrNull { it.name == p[Keys.NOTIF_ART_STYLE] }
                ?: NotificationArtStyle.Original,
            notifActionLeft = NotificationActionChoice.entries.firstOrNull { it.name == p[Keys.NOTIF_ACTION_LEFT] }
                ?: NotificationActionChoice.Like,
            notifActionRight = NotificationActionChoice.entries.firstOrNull { it.name == p[Keys.NOTIF_ACTION_RIGHT] }
                ?: NotificationActionChoice.Repeat,
            notifSubtitleMode = NotificationSubtitleMode.entries.firstOrNull { it.name == p[Keys.NOTIF_SUBTITLE_MODE] }
                ?: NotificationSubtitleMode.ArtistAndAlbum,
            widgetStylePreset = WidgetStylePreset.entries.firstOrNull { it.name == p[Keys.WIDGET_STYLE] }
                ?: WidgetStylePreset.EditorialCard,
            widgetSurfaceMode = WidgetSurfaceMode.entries.firstOrNull { it.name == p[Keys.WIDGET_SURFACE] }
                ?: WidgetSurfaceMode.AlbumAdaptive,
            widgetCornerStyle = WidgetCornerStyle.entries.firstOrNull { it.name == p[Keys.WIDGET_CORNER] }
                ?: WidgetCornerStyle.Soft,
            widgetShowFavorite = p[Keys.WIDGET_SHOW_FAV] ?: true,
            discordRpcEnabled = p[Keys.DISCORD_ENABLED] ?: false,
            discordAppName = p[Keys.DISCORD_APP_NAME]?.takeIf { it.isNotBlank() } ?: "D'Music",
            discordShowWhenPaused = p[Keys.DISCORD_SHOW_PAUSED] ?: false,
            discordShowButtons = p[Keys.DISCORD_SHOW_BUTTONS] ?: true,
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
    suspend fun setShowMiniLyricsOnPlayer(on: Boolean) = context.danzyDataStore.edit { it[Keys.SHOW_MINI_LYRICS] = on }
    suspend fun setMiniLyricsOptions(showOriginal: Boolean, showRoman: Boolean, showTrans: Boolean) = context.danzyDataStore.edit {
        it[Keys.MINI_LYRICS_ORIG] = showOriginal
        it[Keys.MINI_LYRICS_ROMAN] = showRoman
        it[Keys.MINI_LYRICS_TRANS] = showTrans
    }
    suspend fun setMiniLyricsFontSp(sp: Int) = context.danzyDataStore.edit {
        it[Keys.MINI_LYRICS_FONT_SP] = sp.coerceIn(14, 28)
    }
    suspend fun setLockscreenEnabled(on: Boolean) = context.danzyDataStore.edit { it[Keys.LOCKSCREEN_ENABLED] = on }
    suspend fun setLockscreenStyle(style: LockscreenStyle) = context.danzyDataStore.edit { it[Keys.LOCKSCREEN_STYLE] = style.name }
    suspend fun setLockscreenClockStyle(style: LockscreenClockStyle) = context.danzyDataStore.edit { it[Keys.LOCKSCREEN_CLOCK] = style.name }
    suspend fun setLockscreenLyricMode(mode: LockscreenLyricMode) = context.danzyDataStore.edit { it[Keys.LOCKSCREEN_LYRIC_MODE] = mode.name }
    suspend fun setLockscreenLyricExtras(showRoman: Boolean, showTrans: Boolean) = context.danzyDataStore.edit {
        it[Keys.LOCKSCREEN_ROMAN] = showRoman
        it[Keys.LOCKSCREEN_TRANS] = showTrans
    }
    suspend fun setDynamicIslandLyricsEnabled(on: Boolean) = context.danzyDataStore.edit {
        it[Keys.DYNAMIC_ISLAND_LYRICS] = on
    }
    suspend fun setBtAutoEqEnabled(on: Boolean) = context.danzyDataStore.edit {
        it[Keys.BT_AUTO_EQ] = on
    }
    suspend fun setBtDeviceEqProfilesJson(rawJson: String) = context.danzyDataStore.edit {
        it[Keys.BT_EQ_PROFILES] = rawJson.ifBlank { "{}" }
    }

    /** Bulk-restores preferences from a verified D'Music JSON backup without touching sensitive tokens. */
    suspend fun restoreFromBackup(s: UserSettings) = context.danzyDataStore.edit { p ->
        p[Keys.THEME_ID] = s.themeId
        p[Keys.APPEARANCE_MODE] = s.appearanceMode.name
        p[Keys.APP_LANGUAGE] = s.appLanguage.name
        p[Keys.LOGO_STYLE] = s.logoStyle.name
        p[Keys.SEEKBAR_STYLE] = s.seekbarStyle.name
        p[Keys.VISUALIZER_STYLE] = s.visualizerStyle.name
        p[Keys.BANNER_STYLE] = s.bannerStyle.name
        p[Keys.APP_FONT] = s.appFontChoice.name
        p[Keys.LYRIC_FONT] = s.lyricFontChoice.name
        p[Keys.LYRIC_ALIGN] = s.lyricAlignChoice.name
        p[Keys.LYRIC_WEIGHT] = s.lyricWeightChoice.name
        p[Keys.DYNAMIC_ACCENT] = s.dynamicAlbumAccent
        p[Keys.ANIMATED_BACKDROP] = s.animatedBackdrop
        p[Keys.KEEP_SCREEN_ON] = s.keepScreenOn
        p[Keys.HIDE_EXPLICIT] = s.hideExplicit
        p[Keys.AUTOPLAY_RADIO] = s.autoplayRadio
        p[Keys.STOP_ON_APP_CLOSE] = s.stopOnAppClose
        p[Keys.AUTO_CHECK_UPDATES] = s.autoCheckUpdates
        p[Keys.HIFI_ENHANCER] = s.hifiEnhancer
        p[Keys.LYRIC_MODE] = s.lyricDisplayMode.name
        p[Keys.LYRIC_SCALE_PCT] = (s.lyricFontScale * 100).toInt().coerceIn(75, 145)
        p[Keys.LYRIC_OFFSET_MS] = s.lyricOffsetMs.coerceIn(-5000, 5000)
        p[Keys.SHOW_ROMAN] = s.showRomanization
        p[Keys.KARAOKE_ROMAN] = s.karaokeRomanization
        p[Keys.SHOW_TRANS] = s.showTranslation
        p[Keys.TRANS_LANG] = s.translationTargetLang
        p[Keys.SHOW_MINI_LYRICS] = s.showMiniLyricsOnPlayer
        p[Keys.MINI_LYRICS_ORIG] = s.miniLyricsShowOriginal
        p[Keys.MINI_LYRICS_ROMAN] = s.miniLyricsShowRomanization
        p[Keys.MINI_LYRICS_TRANS] = s.miniLyricsShowTranslation
        p[Keys.MINI_LYRICS_FONT_SP] = s.miniLyricsFontSp.coerceIn(14, 28)
        p[Keys.LOCKSCREEN_ENABLED] = s.lockscreenEnabled
        p[Keys.LOCKSCREEN_STYLE] = s.lockscreenStyle.name
        p[Keys.LOCKSCREEN_CLOCK] = s.lockscreenClockStyle.name
        p[Keys.LOCKSCREEN_LYRIC_MODE] = s.lockscreenLyricMode.name
        p[Keys.LOCKSCREEN_ROMAN] = s.lockscreenShowRomanization
        p[Keys.LOCKSCREEN_TRANS] = s.lockscreenShowTranslation
        p[Keys.DYNAMIC_ISLAND_LYRICS] = s.dynamicIslandLyricsEnabled
        p[Keys.DYNAMIC_ISLAND_STYLE] = s.dynamicIslandStyle.name
        p[Keys.DYNAMIC_ISLAND_SURFACE] = s.dynamicIslandSurface.name
        p[Keys.DYNAMIC_ISLAND_SIZE] = s.dynamicIslandSize.name
        p[Keys.DYNAMIC_ISLAND_CAMERA_MODE] = s.dynamicIslandCameraMode.name
        p[Keys.DYNAMIC_ISLAND_CUTOUT_GAP_DP] = s.dynamicIslandCutoutGapDp.coerceIn(0, 64)
        p[Keys.DYNAMIC_ISLAND_COMPACT_H_DP] = s.dynamicIslandCompactHeightDp.coerceIn(28, 48)
        p[Keys.DYNAMIC_ISLAND_WAVEFORM] = s.dynamicIslandShowWaveform
        p[Keys.DYNAMIC_ISLAND_HIDE_IN_APP] = s.dynamicIslandHideInApp
        p[Keys.DYNAMIC_ISLAND_HIDE_PAUSED] = s.dynamicIslandHideWhenPaused
        p[Keys.DYNAMIC_ISLAND_OFFSET_X] = s.dynamicIslandOffsetX.coerceIn(-120, 120)
        p[Keys.DYNAMIC_ISLAND_OFFSET_Y] = s.dynamicIslandOffsetY.coerceIn(-12, 160)
        p[Keys.HQ_PREMIUM] = s.highQualityPremium
        p[Keys.WIFI_AUDIO_QUALITY] = s.wifiAudioQuality.name
        p[Keys.CELLULAR_AUDIO_QUALITY] = s.cellularAudioQuality.name
        p[Keys.DOWNLOAD_WIFI_ONLY] = s.downloadWifiOnly
        p[Keys.NORMALIZATION] = s.volumeNormalization
        p[Keys.SKIP_SILENCE] = s.skipSilence
        p[Keys.SPONSOR_BLOCK] = s.sponsorBlockEnabled
        p[Keys.PREFER_STUDIO_AUDIO] = s.preferStudioAudio
        p[Keys.SHOW_HEATMAP] = s.showSeekbarHeatmap
        p[Keys.EQ_ENABLED] = s.eqEnabled
        p[Keys.EQ_PRESET] = s.eqPresetName
        p[Keys.EQ_BANDS] = serializeEqBands(s.eqBandsDb)
        p[Keys.MONO_AUDIO] = s.monoAudio
        p[Keys.AUDIO_BALANCE_PCT] = (s.audioBalance * 100f).toInt().coerceIn(-100, 100)
        p[Keys.BT_AUTO_EQ] = s.btAutoEqEnabled
        p[Keys.BT_EQ_PROFILES] = s.btDeviceEqProfilesJson.ifBlank { "{}" }
        p[Keys.CROSSFADE_SEC] = s.crossfadeSec.coerceIn(0, 12)
        p[Keys.SMOOTH_AUDIO_DUCKING] = s.smoothAudioDucking
        p[Keys.AUTO_RESUME_AFTER_MEDIA] = s.autoResumeAfterMedia
        p[Keys.AUDIO_CACHE_LIMIT_MB] = s.audioCacheLimitMb.coerceIn(0, 2048)
        p[Keys.NOTIF_ART_STYLE] = s.notifArtStyle.name
        p[Keys.NOTIF_ACTION_LEFT] = s.notifActionLeft.name
        p[Keys.NOTIF_ACTION_RIGHT] = s.notifActionRight.name
        p[Keys.NOTIF_SUBTITLE_MODE] = s.notifSubtitleMode.name
        p[Keys.WIDGET_STYLE] = s.widgetStylePreset.name
        p[Keys.WIDGET_SURFACE] = s.widgetSurfaceMode.name
        p[Keys.WIDGET_CORNER] = s.widgetCornerStyle.name
        p[Keys.WIDGET_SHOW_FAV] = s.widgetShowFavorite
        p[Keys.LOCAL_MUSIC_ENABLED] = s.localMusicEnabled
        p[Keys.LOCAL_MUSIC_FOLDERS] = s.localMusicFolders.sorted().joinToString("\n")
    }
    suspend fun setHighQualityPremium(on: Boolean) = context.danzyDataStore.edit { it[Keys.HQ_PREMIUM] = on }
    suspend fun setVolumeNormalization(on: Boolean) = context.danzyDataStore.edit { it[Keys.NORMALIZATION] = on }
    suspend fun setSkipSilence(on: Boolean) = context.danzyDataStore.edit { it[Keys.SKIP_SILENCE] = on }
    suspend fun setSponsorBlock(on: Boolean) = context.danzyDataStore.edit { it[Keys.SPONSOR_BLOCK] = on }
    suspend fun setPreferStudioAudio(on: Boolean) = context.danzyDataStore.edit { it[Keys.PREFER_STUDIO_AUDIO] = on }
    suspend fun setShowSeekbarHeatmap(on: Boolean) = context.danzyDataStore.edit { it[Keys.SHOW_HEATMAP] = on }
    suspend fun setPreferredVideoHeight(height: Int) = context.danzyDataStore.edit { it[Keys.PREFERRED_VIDEO_HEIGHT] = height }
    suspend fun setProxy(mode: ProxyMode, customUrl: String) = context.danzyDataStore.edit {
        it[Keys.PROXY_MODE] = mode.name
        it[Keys.PROXY_CUSTOM_URL] = customUrl.trim()
    }
    suspend fun setBackupStreamHls(on: Boolean) = context.danzyDataStore.edit { it[Keys.BACKUP_STREAM_HLS] = on }
    suspend fun setEqEnabled(on: Boolean) = context.danzyDataStore.edit { it[Keys.EQ_ENABLED] = on }
    suspend fun setEqBands(presetName: String, bands: List<Float>) = context.danzyDataStore.edit {
        it[Keys.EQ_PRESET] = presetName
        it[Keys.EQ_BANDS] = serializeEqBands(bands)
    }
    suspend fun setDiscordRpc(
        enabled: Boolean,
        appName: String,
        showWhenPaused: Boolean,
        showButtons: Boolean,
    ) = context.danzyDataStore.edit {
        it[Keys.DISCORD_ENABLED] = enabled
        it[Keys.DISCORD_APP_NAME] = appName.trim().ifBlank { "D'Music" }
        it[Keys.DISCORD_SHOW_PAUSED] = showWhenPaused
        it[Keys.DISCORD_SHOW_BUTTONS] = showButtons
    }
    suspend fun setCrossfadeSec(sec: Int) = context.danzyDataStore.edit { it[Keys.CROSSFADE_SEC] = sec.coerceIn(0, 12) }
    suspend fun setSmoothAudioDucking(on: Boolean) = context.danzyDataStore.edit { it[Keys.SMOOTH_AUDIO_DUCKING] = on }
    suspend fun setAutoResumeAfterMedia(on: Boolean) = context.danzyDataStore.edit { it[Keys.AUTO_RESUME_AFTER_MEDIA] = on }
    suspend fun setMonoAudio(on: Boolean) = context.danzyDataStore.edit { it[Keys.MONO_AUDIO] = on }
    suspend fun setAudioBalance(balance: Float) = context.danzyDataStore.edit {
        it[Keys.AUDIO_BALANCE_PCT] = (balance.coerceIn(-1f, 1f) * 100f).toInt()
    }
    suspend fun setDynamicIslandStyle(style: DynamicIslandStyle) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_STYLE] = style.name }
    suspend fun setDynamicIslandSurface(surface: DynamicIslandSurface) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_SURFACE] = surface.name }
    suspend fun setDynamicIslandSize(size: DynamicIslandSize) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_SIZE] = size.name }
    suspend fun setDynamicIslandCameraMode(mode: DynamicIslandCameraMode) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_CAMERA_MODE] = mode.name }
    suspend fun setDynamicIslandCutoutGapDp(gapDp: Int) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_CUTOUT_GAP_DP] = gapDp.coerceIn(0, 64) }
    suspend fun setDynamicIslandCompactHeightDp(heightDp: Int) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_COMPACT_H_DP] = heightDp.coerceIn(28, 48) }
    suspend fun setDynamicIslandShowWaveform(on: Boolean) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_WAVEFORM] = on }
    suspend fun setDynamicIslandHideInApp(on: Boolean) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_HIDE_IN_APP] = on }
    suspend fun setDynamicIslandHideWhenPaused(on: Boolean) = context.danzyDataStore.edit { it[Keys.DYNAMIC_ISLAND_HIDE_PAUSED] = on }
    suspend fun setDynamicIslandOffset(offsetX: Int, offsetY: Int) = context.danzyDataStore.edit {
        it[Keys.DYNAMIC_ISLAND_OFFSET_X] = offsetX.coerceIn(-120, 120)
        it[Keys.DYNAMIC_ISLAND_OFFSET_Y] = offsetY.coerceIn(-12, 160)
    }
    suspend fun applyDynamicIslandCutoutCalibration(
        cameraMode: DynamicIslandCameraMode,
        cutoutGapDp: Int,
        compactHeightDp: Int,
        offsetX: Int,
        offsetY: Int,
    ) = context.danzyDataStore.edit {
        it[Keys.DYNAMIC_ISLAND_CAMERA_MODE] = cameraMode.name
        it[Keys.DYNAMIC_ISLAND_CUTOUT_GAP_DP] = cutoutGapDp.coerceIn(0, 64)
        it[Keys.DYNAMIC_ISLAND_COMPACT_H_DP] = compactHeightDp.coerceIn(28, 48)
        it[Keys.DYNAMIC_ISLAND_OFFSET_X] = offsetX.coerceIn(-120, 120)
        it[Keys.DYNAMIC_ISLAND_OFFSET_Y] = offsetY.coerceIn(-12, 160)
    }
    suspend fun setWifiAudioQuality(tier: AudioQualityTier) = context.danzyDataStore.edit { it[Keys.WIFI_AUDIO_QUALITY] = tier.name }
    suspend fun setCellularAudioQuality(tier: AudioQualityTier) = context.danzyDataStore.edit { it[Keys.CELLULAR_AUDIO_QUALITY] = tier.name }
    suspend fun setDownloadWifiOnly(on: Boolean) = context.danzyDataStore.edit { it[Keys.DOWNLOAD_WIFI_ONLY] = on }
    suspend fun setAudioCacheLimitMb(mb: Int) = context.danzyDataStore.edit { it[Keys.AUDIO_CACHE_LIMIT_MB] = mb.coerceIn(0, 2048) }
    suspend fun setDownloadOpus(on: Boolean) = context.danzyDataStore.edit { it[Keys.DOWNLOAD_OPUS] = on }
    suspend fun setDownloadFolder(uri: String, label: String) = context.danzyDataStore.edit {
        it[Keys.DOWNLOAD_FOLDER_URI] = uri.trim()
        it[Keys.DOWNLOAD_FOLDER_LABEL] = label.trim().ifBlank { "Music/D'Music" }
    }
    suspend fun setLocalMusicEnabled(on: Boolean) = context.danzyDataStore.edit { it[Keys.LOCAL_MUSIC_ENABLED] = on }
    suspend fun setLocalMusicFolders(folders: Set<String>) = context.danzyDataStore.edit {
        it[Keys.LOCAL_MUSIC_FOLDERS] = folders.map { f -> f.trim() }.filter { f -> f.isNotBlank() }.sorted().joinToString("\n")
    }
    suspend fun setDismissedCapsuleMonth(monthKey: String) = context.danzyDataStore.edit {
        it[Keys.DISMISSED_CAPSULE_MONTH] = monthKey.trim()
    }
    suspend fun setNotifArtStyle(style: NotificationArtStyle) = context.danzyDataStore.edit { it[Keys.NOTIF_ART_STYLE] = style.name }
    suspend fun setNotifActionLeft(action: NotificationActionChoice) = context.danzyDataStore.edit { it[Keys.NOTIF_ACTION_LEFT] = action.name }
    suspend fun setNotifActionRight(action: NotificationActionChoice) = context.danzyDataStore.edit { it[Keys.NOTIF_ACTION_RIGHT] = action.name }
    suspend fun setNotifSubtitleMode(mode: NotificationSubtitleMode) = context.danzyDataStore.edit { it[Keys.NOTIF_SUBTITLE_MODE] = mode.name }
    suspend fun setWidgetStylePreset(style: WidgetStylePreset) = context.danzyDataStore.edit { it[Keys.WIDGET_STYLE] = style.name }
    suspend fun setWidgetSurfaceMode(mode: WidgetSurfaceMode) = context.danzyDataStore.edit { it[Keys.WIDGET_SURFACE] = mode.name }
    suspend fun setWidgetCornerStyle(corner: WidgetCornerStyle) = context.danzyDataStore.edit { it[Keys.WIDGET_CORNER] = corner.name }
    suspend fun setWidgetShowFavorite(show: Boolean) = context.danzyDataStore.edit { it[Keys.WIDGET_SHOW_FAV] = show }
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

    companion object {
        /** Always serialize with Locale.US & semicolon delimiter so Indonesian commas (`6,0`) NEVER break 10-band EQ! */
        internal fun serializeEqBands(bands: List<Float>): String =
            List(10) { idx -> (bands.getOrNull(idx) ?: 0f).coerceIn(-12f, 12f) }
                .joinToString(";") { v -> String.format(java.util.Locale.US, "%.1f", v) }

        internal fun parseEqBands(raw: String?): List<Float> {
            if (raw.isNullOrBlank()) return List(10) { 0f }
            val bySemi = raw.split(';').mapNotNull { it.trim().replace(',', '.').toFloatOrNull() }
            if (bySemi.size == 10) return bySemi.map { it.coerceIn(-12f, 12f) }
            val byComma = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
            if (byComma.size == 10) return byComma.map { it.coerceIn(-12f, 12f) }
            return List(10) { 0f }
        }
    }
}

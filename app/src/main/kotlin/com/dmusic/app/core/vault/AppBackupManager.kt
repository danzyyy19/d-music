package com.dmusic.app.core.vault

import android.content.Context
import android.net.Uri
import com.dmusic.app.BuildConfig
import com.dmusic.app.core.database.HistoryBackupRow
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.database.OfflinePlaylistBackupRow
import com.dmusic.app.core.network.ProxyMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SettingsBackupPayload(
    val themeId: String = "aeri",
    val appearanceMode: String = ThemeAppearanceMode.System.name,
    val appLanguage: String = AppLanguage.Indonesia.name,
    val logoStyle: String = LogoStyle.Wave.name,
    val seekbarStyle: String = SeekbarWaveStyle.Squiggly.name,
    val visualizerStyle: String = VisualizerStyle.Bars.name,
    val bannerStyle: String = BannerStyle.AlbumDynamic.name,
    val appFontChoice: String = AppFontChoice.FollowTheme.name,
    val lyricFontChoice: String = AppFontChoice.FollowTheme.name,
    val lyricAlignChoice: String = LyricAlignChoice.FollowTheme.name,
    val lyricWeightChoice: String = LyricWeightChoice.Bold.name,
    val dynamicAlbumAccent: Boolean = true,
    val animatedBackdrop: Boolean = true,
    val keepScreenOn: Boolean = true,
    val hideExplicit: Boolean = false,
    val autoplayRadio: Boolean = true,
    val stopOnAppClose: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val hifiEnhancer: Boolean = false,
    val lyricDisplayMode: String = LyricDisplayMode.KaraokeWave.name,
    val lyricFontScale: Float = 1.0f,
    val lyricOffsetMs: Int = 0,
    val showRomanization: Boolean = true,
    val karaokeRomanization: Boolean = true,
    val showTranslation: Boolean = false,
    val translationTargetLang: String = "id",
    val showMiniLyricsOnPlayer: Boolean = false,
    val miniLyricsShowOriginal: Boolean = true,
    val miniLyricsShowRomanization: Boolean = false,
    val miniLyricsShowTranslation: Boolean = true,
    val miniLyricsFontSp: Int = 18,
    val lockscreenEnabled: Boolean = false,
    val lockscreenStyle: String = LockscreenStyle.BlurCover.name,
    val lockscreenClockStyle: String = LockscreenClockStyle.LargeCenter.name,
    val lockscreenLyricMode: String = LockscreenLyricMode.SingleLine.name,
    val lockscreenShowRomanization: Boolean = false,
    val lockscreenShowTranslation: Boolean = true,
    val dynamicIslandLyricsEnabled: Boolean = false,
    val highQualityPremium: Boolean = true,
    val volumeNormalization: Boolean = true,
    val skipSilence: Boolean = false,
    val sponsorBlockEnabled: Boolean = true,
    val preferStudioAudio: Boolean = true,
    val showSeekbarHeatmap: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqPresetName: String = "Flat",
    val eqBandsDb: List<Float> = List(10) { 0f },
    val btAutoEqEnabled: Boolean = true,
    val btDeviceEqProfilesJson: String = "{}",
    val crossfadeSec: Int = 0,
    val smoothAudioDucking: Boolean = true,
    val audioCacheLimitMb: Int = 250,
    val notifArtStyle: String = NotificationArtStyle.Original.name,
    val notifActionLeft: String = NotificationActionChoice.Like.name,
    val notifActionRight: String = NotificationActionChoice.Repeat.name,
    val notifSubtitleMode: String = NotificationSubtitleMode.ArtistAndAlbum.name,
    val widgetStylePreset: String = WidgetStylePreset.EditorialCard.name,
    val widgetSurfaceMode: String = WidgetSurfaceMode.AlbumAdaptive.name,
    val widgetCornerStyle: String = WidgetCornerStyle.Soft.name,
    val widgetShowFavorite: Boolean = true,
    val localMusicEnabled: Boolean = true,
    val localMusicFolders: List<String> = emptyList(),
)

@Serializable
data class DMusicBackupArchive(
    val schemaVersion: Int = 1,
    val appVersion: String = BuildConfig.VERSION_NAME,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val settings: SettingsBackupPayload = SettingsBackupPayload(),
    val history: List<HistoryBackupRow> = emptyList(),
    val lyricOffsets: Map<String, Int> = emptyMap(),
    val offlinePlaylists: List<OfflinePlaylistBackupRow> = emptyList(),
)

data class BackupRestoreSummary(
    val historyRestored: Int,
    val offsetsRestored: Int,
    val playlistsRestored: Int,
    val languageChanged: Boolean,
)

/**
 * Full-state JSON Backup & Restore manager for D'Music:
 * Exports and restores theme/appearance, 10-Band EQ + Bluetooth EQ profiles, lyrics & lockscreen prefs,
 * listening history, per-song lyric offsets, and local offline playlist mappings into a single portable `.json` file.
 */
class AppBackupManager(
    private val context: Context,
    private val preferences: AppPreferences,
    private val database: MusicDatabase,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun exportBackupJsonString(): String = withContext(Dispatchers.IO) {
        val s = preferences.settings.first()
        val payload = SettingsBackupPayload(
            themeId = s.themeId,
            appearanceMode = s.appearanceMode.name,
            appLanguage = s.appLanguage.name,
            logoStyle = s.logoStyle.name,
            seekbarStyle = s.seekbarStyle.name,
            visualizerStyle = s.visualizerStyle.name,
            bannerStyle = s.bannerStyle.name,
            appFontChoice = s.appFontChoice.name,
            lyricFontChoice = s.lyricFontChoice.name,
            lyricAlignChoice = s.lyricAlignChoice.name,
            lyricWeightChoice = s.lyricWeightChoice.name,
            dynamicAlbumAccent = s.dynamicAlbumAccent,
            animatedBackdrop = s.animatedBackdrop,
            keepScreenOn = s.keepScreenOn,
            hideExplicit = s.hideExplicit,
            autoplayRadio = s.autoplayRadio,
            stopOnAppClose = s.stopOnAppClose,
            autoCheckUpdates = s.autoCheckUpdates,
            hifiEnhancer = s.hifiEnhancer,
            lyricDisplayMode = s.lyricDisplayMode.name,
            lyricFontScale = s.lyricFontScale,
            lyricOffsetMs = s.lyricOffsetMs,
            showRomanization = s.showRomanization,
            karaokeRomanization = s.karaokeRomanization,
            showTranslation = s.showTranslation,
            translationTargetLang = s.translationTargetLang,
            showMiniLyricsOnPlayer = s.showMiniLyricsOnPlayer,
            miniLyricsShowOriginal = s.miniLyricsShowOriginal,
            miniLyricsShowRomanization = s.miniLyricsShowRomanization,
            miniLyricsShowTranslation = s.miniLyricsShowTranslation,
            miniLyricsFontSp = s.miniLyricsFontSp,
            lockscreenEnabled = s.lockscreenEnabled,
            lockscreenStyle = s.lockscreenStyle.name,
            lockscreenClockStyle = s.lockscreenClockStyle.name,
            lockscreenLyricMode = s.lockscreenLyricMode.name,
            lockscreenShowRomanization = s.lockscreenShowRomanization,
            lockscreenShowTranslation = s.lockscreenShowTranslation,
            dynamicIslandLyricsEnabled = s.dynamicIslandLyricsEnabled,
            highQualityPremium = s.highQualityPremium,
            volumeNormalization = s.volumeNormalization,
            skipSilence = s.skipSilence,
            sponsorBlockEnabled = s.sponsorBlockEnabled,
            preferStudioAudio = s.preferStudioAudio,
            showSeekbarHeatmap = s.showSeekbarHeatmap,
            eqEnabled = s.eqEnabled,
            eqPresetName = s.eqPresetName,
            eqBandsDb = s.eqBandsDb,
            btAutoEqEnabled = s.btAutoEqEnabled,
            btDeviceEqProfilesJson = s.btDeviceEqProfilesJson,
            crossfadeSec = s.crossfadeSec,
            smoothAudioDucking = s.smoothAudioDucking,
            audioCacheLimitMb = s.audioCacheLimitMb,
            notifArtStyle = s.notifArtStyle.name,
            notifActionLeft = s.notifActionLeft.name,
            notifActionRight = s.notifActionRight.name,
            notifSubtitleMode = s.notifSubtitleMode.name,
            widgetStylePreset = s.widgetStylePreset.name,
            widgetSurfaceMode = s.widgetSurfaceMode.name,
            widgetCornerStyle = s.widgetCornerStyle.name,
            widgetShowFavorite = s.widgetShowFavorite,
            localMusicEnabled = s.localMusicEnabled,
            localMusicFolders = s.localMusicFolders.sorted(),
        )
        val archive = DMusicBackupArchive(
            schemaVersion = 1,
            appVersion = BuildConfig.VERSION_NAME,
            exportedAtMs = System.currentTimeMillis(),
            settings = payload,
            history = database.exportHistoryForBackup(),
            lyricOffsets = database.exportLyricOffsetsForBackup(),
            offlinePlaylists = database.exportOfflinePlaylistsMetaForBackup(),
        )
        json.encodeToString(archive)
    }

    suspend fun exportToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val text = exportBackupJsonString()
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("Tidak dapat menulis ke berkas tujuan")
        text.length
    }

    suspend fun importFromUri(uri: Uri): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("Tidak dapat membaca berkas cadangan")
        importFromJsonString(raw)
    }

    suspend fun importFromJsonString(rawJson: String): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val archive = json.decodeFromString<DMusicBackupArchive>(rawJson)
        val curSettings = preferences.settings.first()
        val p = archive.settings
        val restoredLang = AppLanguage.entries.firstOrNull { it.name == p.appLanguage } ?: curSettings.appLanguage
        val restored = curSettings.copy(
            themeId = p.themeId.ifBlank { curSettings.themeId },
            appearanceMode = ThemeAppearanceMode.entries.firstOrNull { it.name == p.appearanceMode } ?: curSettings.appearanceMode,
            appLanguage = restoredLang,
            logoStyle = LogoStyle.entries.firstOrNull { it.name == p.logoStyle } ?: curSettings.logoStyle,
            seekbarStyle = SeekbarWaveStyle.entries.firstOrNull { it.name == p.seekbarStyle } ?: curSettings.seekbarStyle,
            visualizerStyle = VisualizerStyle.entries.firstOrNull { it.name == p.visualizerStyle } ?: curSettings.visualizerStyle,
            bannerStyle = BannerStyle.entries.firstOrNull { it.name == p.bannerStyle } ?: curSettings.bannerStyle,
            appFontChoice = AppFontChoice.entries.firstOrNull { it.name == p.appFontChoice } ?: curSettings.appFontChoice,
            lyricFontChoice = AppFontChoice.entries.firstOrNull { it.name == p.lyricFontChoice } ?: curSettings.lyricFontChoice,
            lyricAlignChoice = LyricAlignChoice.entries.firstOrNull { it.name == p.lyricAlignChoice } ?: curSettings.lyricAlignChoice,
            lyricWeightChoice = LyricWeightChoice.entries.firstOrNull { it.name == p.lyricWeightChoice } ?: curSettings.lyricWeightChoice,
            dynamicAlbumAccent = p.dynamicAlbumAccent,
            animatedBackdrop = p.animatedBackdrop,
            keepScreenOn = p.keepScreenOn,
            hideExplicit = p.hideExplicit,
            autoplayRadio = p.autoplayRadio,
            stopOnAppClose = p.stopOnAppClose,
            autoCheckUpdates = p.autoCheckUpdates,
            hifiEnhancer = p.hifiEnhancer,
            lyricDisplayMode = LyricDisplayMode.entries.firstOrNull { it.name == p.lyricDisplayMode } ?: curSettings.lyricDisplayMode,
            lyricFontScale = p.lyricFontScale.coerceIn(0.75f, 1.45f),
            lyricOffsetMs = p.lyricOffsetMs.coerceIn(-5000, 5000),
            showRomanization = p.showRomanization,
            karaokeRomanization = p.karaokeRomanization,
            showTranslation = p.showTranslation,
            translationTargetLang = p.translationTargetLang.ifBlank { "id" },
            showMiniLyricsOnPlayer = p.showMiniLyricsOnPlayer,
            miniLyricsShowOriginal = p.miniLyricsShowOriginal,
            miniLyricsShowRomanization = p.miniLyricsShowRomanization,
            miniLyricsShowTranslation = p.miniLyricsShowTranslation,
            miniLyricsFontSp = p.miniLyricsFontSp.coerceIn(14, 28),
            lockscreenEnabled = p.lockscreenEnabled,
            lockscreenStyle = LockscreenStyle.entries.firstOrNull { it.name == p.lockscreenStyle } ?: curSettings.lockscreenStyle,
            lockscreenClockStyle = LockscreenClockStyle.entries.firstOrNull { it.name == p.lockscreenClockStyle } ?: curSettings.lockscreenClockStyle,
            lockscreenLyricMode = LockscreenLyricMode.entries.firstOrNull { it.name == p.lockscreenLyricMode } ?: curSettings.lockscreenLyricMode,
            lockscreenShowRomanization = p.lockscreenShowRomanization,
            lockscreenShowTranslation = p.lockscreenShowTranslation,
            dynamicIslandLyricsEnabled = p.dynamicIslandLyricsEnabled,
            highQualityPremium = p.highQualityPremium,
            volumeNormalization = p.volumeNormalization,
            skipSilence = p.skipSilence,
            sponsorBlockEnabled = p.sponsorBlockEnabled,
            preferStudioAudio = p.preferStudioAudio,
            showSeekbarHeatmap = p.showSeekbarHeatmap,
            eqEnabled = p.eqEnabled,
            eqPresetName = p.eqPresetName.ifBlank { "Flat" },
            eqBandsDb = if (p.eqBandsDb.size == 10) p.eqBandsDb else curSettings.eqBandsDb,
            btAutoEqEnabled = p.btAutoEqEnabled,
            btDeviceEqProfilesJson = p.btDeviceEqProfilesJson.ifBlank { "{}" },
            crossfadeSec = p.crossfadeSec.coerceIn(0, 12),
            smoothAudioDucking = p.smoothAudioDucking,
            audioCacheLimitMb = p.audioCacheLimitMb.coerceIn(0, 2048),
            notifArtStyle = NotificationArtStyle.entries.firstOrNull { it.name == p.notifArtStyle } ?: curSettings.notifArtStyle,
            notifActionLeft = NotificationActionChoice.entries.firstOrNull { it.name == p.notifActionLeft } ?: curSettings.notifActionLeft,
            notifActionRight = NotificationActionChoice.entries.firstOrNull { it.name == p.notifActionRight } ?: curSettings.notifActionRight,
            notifSubtitleMode = NotificationSubtitleMode.entries.firstOrNull { it.name == p.notifSubtitleMode } ?: curSettings.notifSubtitleMode,
            widgetStylePreset = WidgetStylePreset.entries.firstOrNull { it.name == p.widgetStylePreset } ?: curSettings.widgetStylePreset,
            widgetSurfaceMode = WidgetSurfaceMode.entries.firstOrNull { it.name == p.widgetSurfaceMode } ?: curSettings.widgetSurfaceMode,
            widgetCornerStyle = WidgetCornerStyle.entries.firstOrNull { it.name == p.widgetCornerStyle } ?: curSettings.widgetCornerStyle,
            widgetShowFavorite = p.widgetShowFavorite,
            localMusicEnabled = p.localMusicEnabled,
            localMusicFolders = p.localMusicFolders.toSet(),
            proxyMode = curSettings.proxyMode,
        )
        preferences.restoreFromBackup(restored)
        val histCount = database.importHistoryFromBackup(archive.history)
        database.importLyricOffsetsFromBackup(archive.lyricOffsets)
        database.importOfflinePlaylistsMetaFromBackup(archive.offlinePlaylists)
        BackupRestoreSummary(
            historyRestored = histCount,
            offsetsRestored = archive.lyricOffsets.size,
            playlistsRestored = archive.offlinePlaylists.size,
            languageChanged = restoredLang != curSettings.appLanguage,
        )
    }
}

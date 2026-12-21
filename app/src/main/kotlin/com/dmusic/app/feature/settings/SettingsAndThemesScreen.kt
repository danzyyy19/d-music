package com.dmusic.app.feature.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.dmusic.app.CommunityThemesUiState
import com.dmusic.app.core.database.DownloadedTrack
import com.dmusic.app.core.designsystem.AppFonts
import com.dmusic.app.core.designsystem.ThemePreset
import com.dmusic.app.core.designsystem.BackdropMode
import com.dmusic.app.core.designsystem.CoverShape
import com.dmusic.app.core.designsystem.AppBrandLogo
import com.dmusic.app.core.designsystem.LocalAppVisuals
import com.dmusic.app.core.designsystem.LocalAppStrings
import com.dmusic.app.core.designsystem.TranslationLanguages
import com.dmusic.app.core.integrations.DiscordRpcUiState
import com.dmusic.app.core.jam.JamUiState
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.network.ProxyMode
import com.dmusic.app.core.network.ProxyUrlParser
import com.dmusic.app.core.player.TenBandEqAudioProcessor
import com.dmusic.app.core.updater.AppUpdater
import com.dmusic.app.core.updater.ReleaseInfo
import com.dmusic.app.core.updater.UpdateUiState
import com.dmusic.app.core.vault.AppFontChoice
import com.dmusic.app.core.vault.AppLanguage
import com.dmusic.app.core.vault.BannerStyle
import com.dmusic.app.core.vault.LogoStyle
import com.dmusic.app.core.vault.LyricAlignChoice
import com.dmusic.app.core.vault.LyricDisplayMode
import com.dmusic.app.core.vault.LyricWeightChoice
import com.dmusic.app.core.vault.NotificationActionChoice
import com.dmusic.app.core.vault.NotificationArtStyle
import com.dmusic.app.core.vault.NotificationSubtitleMode
import com.dmusic.app.core.vault.SeekbarWaveStyle
import com.dmusic.app.core.vault.ThemeAppearanceMode
import com.dmusic.app.core.vault.UserSettings
import com.dmusic.app.core.vault.VisualizerStyle

private enum class ActiveSettingsPicker {
    AppearanceMode,
    LogoStyle,
    BannerStyle,
    AppFont,
    SeekbarStyle,
    VisualizerStyle,
    AppLanguage,
    LyricMode,
    LyricFont,
    LyricWeight,
    LyricAlign,
    TranslationLang,
    Equalizer,
    DiscordRpc,
    DiscordLogin,
    Jam,
    Scrobble,
    Notification,
    Changelog,
}

/**
 * Clean, quiet, Apple Music / Aeri-grade Settings screen built on a strict 4dp spacing grid,
 * grouped inset lists with hairline dividers, and focused modal pickers (zero chip clutter).
 */
@Composable
fun SettingsAndThemesScreen(
    themes: List<ThemePreset>,
    settings: UserSettings,
    session: GoogleSession?,
    authMessage: String?,
    jamState: JamUiState,
    discordState: DiscordRpcUiState = DiscordRpcUiState(),
    currentTrack: com.dmusic.app.core.model.Track? = null,
    downloads: List<DownloadedTrack>,
    updateState: UpdateUiState,
    currentVersion: String,
    onOpenThemeGallery: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onSetAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onSetAppLanguage: (AppLanguage) -> Unit,
    onSetLogoStyle: (LogoStyle) -> Unit,
    onSetBannerStyle: (BannerStyle) -> Unit,
    onPickCustomBannerPhoto: () -> Unit,
    onSetAppFont: (AppFontChoice) -> Unit,
    onSetLyricFont: (AppFontChoice) -> Unit,
    onSetLyricAlign: (LyricAlignChoice) -> Unit,
    onSetLyricWeight: (LyricWeightChoice) -> Unit,
    onSetSeekbarStyle: (SeekbarWaveStyle) -> Unit,
    onSetVisualizerStyle: (VisualizerStyle) -> Unit,
    onSetDynamicAccent: (Boolean) -> Unit,
    onSetAnimatedBackdrop: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetOfflineMode: (Boolean) -> Unit,
    onSetHideExplicit: (Boolean) -> Unit,
    onSetAutoplayRadio: (Boolean) -> Unit,
    onSetStopOnAppClose: (Boolean) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onSetHifiEnhancer: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onSetLyricMode: (LyricDisplayMode) -> Unit,
    onSetLyricFontScale: (Float) -> Unit,
    onSetLyricOffsetMs: (Int) -> Unit,
    onSetShowRomanization: (Boolean) -> Unit,
    onSetKaraokeRomanization: (Boolean) -> Unit,
    onSetShowTranslation: (Boolean) -> Unit,
    onSetTranslationLang: (String) -> Unit,
    onSetHighQuality: (Boolean) -> Unit,
    onSetNormalization: (Boolean) -> Unit,
    onSetSkipSilence: (Boolean) -> Unit,
    onSetSponsorBlock: (Boolean) -> Unit,
    onSetPreferStudioAudio: (Boolean) -> Unit = {},
    onSetShowSeekbarHeatmap: (Boolean) -> Unit = {},
    onSetBackupStreamHls: (Boolean) -> Unit = {},
    onOpenProxySettings: () -> Unit = {},
    onOpenChannelSwitcher: () -> Unit = {},
    onOpenSpotifyTransfer: () -> Unit = {},
    onOpenSongRecognition: () -> Unit = {},
    onSetEqEnabled: (Boolean) -> Unit,
    onPreviewEqBands: (Boolean, List<Float>) -> Unit = { _, _ -> },
    onSetEqBands: (String, List<Float>) -> Unit,
    onSetDiscordRpc: (Boolean, String, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onSaveDiscordToken: (String) -> Unit = {},
    onClearDiscordToken: () -> Unit = {},
    onReconnectDiscordRpc: () -> Unit = {},
    onSetCrossfadeSec: (Int) -> Unit,
    onSetDownloadOpus: (Boolean) -> Unit,
    onPickDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onSetNotifArtStyle: (NotificationArtStyle) -> Unit,
    onSetNotifActionLeft: (NotificationActionChoice) -> Unit,
    onSetNotifActionRight: (NotificationActionChoice) -> Unit,
    onSetNotifSubtitleMode: (NotificationSubtitleMode) -> Unit,
    onClearHistory: () -> Unit,
    onSaveJamServerUrl: (String) -> Unit,
    onSaveListenBrainz: (String, String) -> Unit,
    onSaveLastFm: (String, String, String) -> Unit,
    onOpenGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onCreateJam: (String) -> Unit,
    onJoinJam: (String, String) -> Unit,
    onLeaveJam: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val availableCovers = rememberAvailableThemeCovers()
    var activePicker by remember { mutableStateOf<ActiveSettingsPicker?>(null) }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    val totalMb = remember(downloads) { downloads.sumOf { it.sizeBytes } / (1024f * 1024f) }
    val previewThemes = remember(themes) { themes.take(10) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.settings,
                        color = visuals.text,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "D'Music · ${visuals.preset.name}",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                    )
                }
                AppBrandLogo(style = settings.logoStyle, size = 36.dp, accent = visuals.accent)
            }
        }

        // 1. Account
        item(key = "account", contentType = "group") {
            SettingsGroup(title = "Akun") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AccountCircle, null, tint = visuals.textDim, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = session?.accountName ?: "Belum masuk",
                            color = visuals.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (session != null) {
                                buildString {
                                    session.accountHandle?.let { append("$it · ") }
                                    append(if (session.isPremium) "YouTube Premium 256 kbps" else "YouTube Music")
                                }
                            } else "Masuk Google untuk playlist, lagu disukai & 256 kbps",
                            color = visuals.textDim,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (session != null) {
                        TextButton(onClick = onSignOut) {
                            Text(strings.signOut, color = visuals.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Button(
                            onClick = onOpenGoogleSignIn,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Masuk", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (session != null) {
                    GroupDivider()
                    NavRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = "Ganti channel akun",
                        value = session.accountHandle ?: session.accountName ?: "Utama",
                    ) {
                        onOpenChannelSwitcher()
                    }
                }
                if (!authMessage.isNullOrBlank()) {
                    GroupDivider()
                    Text(
                        text = authMessage,
                        color = visuals.accent,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        // 2. Theme Carousel + Appearance Group
        item(key = "appearance", contentType = "appearance") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tema (${themes.size})", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Lihat semua",
                        color = visuals.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenThemeGallery)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(previewThemes, key = { it.id }, contentType = { "theme_card" }) { theme ->
                        ThemePresetCard(
                            preset = theme,
                            selected = theme.id == settings.themeId,
                            hasCoverAsset = availableCovers.contains(theme.id),
                            onClick = { onSelectTheme(theme.id) },
                            modifier = Modifier.width(140.dp),
                        )
                    }
                }

                SettingsGroup(title = "Tampilan & personalisasi") {
                    NavRow(Icons.Rounded.Palette, "Mode tampilan", settings.appearanceMode.label) {
                        activePicker = ActiveSettingsPicker.AppearanceMode
                    }
                    GroupDivider()
                    NavRow(Icons.Rounded.FontDownload, "Font sistem & aplikasi", settings.appFontChoice.label) {
                        activePicker = ActiveSettingsPicker.AppFont
                    }
                    GroupDivider()
                    NavRow(Icons.Rounded.Tune, "Gaya logo", settings.logoStyle.label) {
                        activePicker = ActiveSettingsPicker.LogoStyle
                    }
                    GroupDivider()
                    NavRow(Icons.Rounded.Image, "Banner beranda", settings.bannerStyle.label) {
                        activePicker = ActiveSettingsPicker.BannerStyle
                    }
                    GroupDivider()
                    NavRow(Icons.Rounded.Waves, "Gaya wave seekbar", settings.seekbarStyle.label) {
                        activePicker = ActiveSettingsPicker.SeekbarStyle
                    }
                    GroupDivider()
                    NavRow(Icons.Rounded.GraphicEq, "Visualizer musik", settings.visualizerStyle.label) {
                        activePicker = ActiveSettingsPicker.VisualizerStyle
                    }
                    GroupDivider()
                    SwitchRow("Aksen dinamis album", "Ambil warna utama dari sampul lagu", settings.dynamicAlbumAccent, onSetDynamicAccent)
                    GroupDivider()
                    SwitchRow("Latar animasi dinamis", "Efek latar bergerak di Now Playing", settings.animatedBackdrop, onSetAnimatedBackdrop)
                }
            }
        }

        // 3. Language
        item(key = "language", contentType = "group") {
            SettingsGroup(title = "Bahasa & wilayah") {
                NavRow(Icons.Rounded.Language, "Bahasa aplikasi", settings.appLanguage.label) {
                    activePicker = ActiveSettingsPicker.AppLanguage
                }
            }
        }

        // 4. Lyrics & Translation
        item(key = "lyrics", contentType = "group") {
            SettingsGroup(title = "Lirik & karaoke") {
                NavRow(Icons.Rounded.Lyrics, "Model tampilan lirik", settings.lyricDisplayMode.label) {
                    activePicker = ActiveSettingsPicker.LyricMode
                }
                GroupDivider()
                NavRow(Icons.Rounded.FontDownload, "Font lirik", settings.lyricFontChoice.label) {
                    activePicker = ActiveSettingsPicker.LyricFont
                }
                GroupDivider()
                NavRow(Icons.Rounded.FormatBold, "Ketebalan lirik", settings.lyricWeightChoice.label) {
                    activePicker = ActiveSettingsPicker.LyricWeight
                }
                GroupDivider()
                NavRow(Icons.Rounded.FormatAlignCenter, "Perataan lirik", settings.lyricAlignChoice.label) {
                    activePicker = ActiveSettingsPicker.LyricAlign
                }
                GroupDivider()
                SliderRow(
                    label = "Ukuran teks lirik",
                    valueText = "${(settings.lyricFontScale * 100).toInt()}%",
                    value = settings.lyricFontScale,
                    range = 0.75f..1.45f,
                    onValueChange = onSetLyricFontScale,
                )
                GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Geser waktu lirik", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (settings.lyricOffsetMs == 0) "Tepat (0 ms)" else "%+d ms".format(settings.lyricOffsetMs),
                            color = visuals.textDim,
                            fontSize = 12.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-250 to "-0.25s", 0 to "0", 250 to "+0.25s").forEach { (delta, lbl) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = visuals.surfaceElevated,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSetLyricOffsetMs(if (delta == 0) 0 else settings.lyricOffsetMs + delta) },
                            ) {
                                Text(lbl, color = visuals.text, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
                GroupDivider()
                SwitchRow("Romanisasi (Romaji / Pinyin / KR)", "Tampilkan bacaan latin di bawah lirik", settings.showRomanization, onSetShowRomanization)
                GroupDivider()
                SwitchRow("Karaoke wave di Romanji", "Animasi sapuan sinkron pada teks Romanji", settings.karaokeRomanization, onSetKaraokeRomanization)
                GroupDivider()
                SwitchRow("Terjemahan otomatis", "Terjemahkan lirik bahasa asing per baris", settings.showTranslation, onSetShowTranslation)
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Translate,
                    title = "Bahasa terjemahan",
                    value = TranslationLanguages.shortCode(settings.translationTargetLang),
                ) {
                    activePicker = ActiveSettingsPicker.TranslationLang
                }
            }
        }

        // 5. Audio & Equalizer
        item(key = "audio", contentType = "group") {
            SettingsGroup(title = "Audio & equalizer") {
                NavRow(
                    icon = Icons.Rounded.Equalizer,
                    title = "10-Band Equalizer",
                    value = if (settings.eqEnabled) settings.eqPresetName else "Mati",
                ) {
                    activePicker = ActiveSettingsPicker.Equalizer
                }
                GroupDivider()
                SwitchRow(
                    "Studio Hi-Fi Enhancer",
                    "DSP kejernihan 48kHz + soft-limiter anti-distorsi (gratis tanpa Premium)",
                    settings.hifiEnhancer,
                    onSetHifiEnhancer,
                )
                GroupDivider()
                SliderRow(
                    label = "Crossfade antar lagu",
                    valueText = if (settings.crossfadeSec == 0) "Mati" else "${settings.crossfadeSec} detik",
                    value = settings.crossfadeSec.toFloat(),
                    range = 0f..12f,
                    steps = 11,
                    onValueChange = { onSetCrossfadeSec(it.toInt()) },
                )
                GroupDivider()
                SwitchRow("Prioritas 256 kbps Premium", "Audio bitrate tinggi khusus akun YouTube Premium", settings.highQualityPremium, onSetHighQuality)
                GroupDivider()
                SwitchRow("Normalisasi volume", "Setarakan kenyaringan ke -14 LUFS", settings.volumeNormalization, onSetNormalization)
                GroupDivider()
                SwitchRow("Lewati keheningan", "Potong jeda sunyi otomatis", settings.skipSilence, onSetSkipSilence)
            }
        }

        // 6. Playback & Media Notification
        item(key = "playback", contentType = "group") {
            SettingsGroup(title = "Pemutaran & notifikasi") {
                NavRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Kustomisasi notifikasi media",
                    value = settings.notifArtStyle.label,
                ) {
                    activePicker = ActiveSettingsPicker.Notification
                }
                GroupDivider()
                SwitchRow("Berhenti saat aplikasi ditutup", "Hentikan musik & notifikasi saat aplikasi di-swipe tutup", settings.stopOnAppClose, onSetStopOnAppClose)
                GroupDivider()
                SwitchRow("Autoplay radio", "Tambahkan lagu serupa saat antrean habis", settings.autoplayRadio, onSetAutoplayRadio)
                GroupDivider()
                SwitchRow("Audio studio otomatis", "Utamakan audio studio resmi saat memutar lagu dari video musik", settings.preferStudioAudio, onSetPreferStudioAudio)
                GroupDivider()
                SwitchRow("Heatmap seekbar", "Tampilkan grafik bagian paling sering diputar di atas seekbar", settings.showSeekbarHeatmap, onSetShowSeekbarHeatmap)
                GroupDivider()
                SwitchRow("SponsorBlock", "Lewati intro non-musik & segmen sponsor", settings.sponsorBlockEnabled, onSetSponsorBlock)
                GroupDivider()
                SwitchRow("Sembunyikan lagu eksplisit", "Filter lagu bertanda Explicit di Beranda", settings.hideExplicit, onSetHideExplicit)
                GroupDivider()
                SwitchRow("Layar tetap menyala", "Jangan matikan layar saat karaoke aktif", settings.keepScreenOn, onSetKeepScreenOn)
            }
        }

        // 7. Offline & Storage
        item(key = "offline", contentType = "group") {
            SettingsGroup(title = "Offline & penyimpanan") {
                SwitchRow("Mode offline", "Putar lagu & lirik lokal tanpa internet", settings.offlineMode, onSetOfflineMode)
                GroupDivider()
                SwitchRow("Unduh format .opus", "Mati = .m4a (AAC), Aktif = .opus (lebih hemat)", settings.downloadOpus, onSetDownloadOpus)
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Folder hasil unduhan",
                    value = settings.downloadFolderLabel,
                ) {
                    onPickDownloadFolder()
                }
                if (settings.downloadFolderUri.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = "Kembalikan ke Music/D'Music",
                            color = visuals.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onResetDownloadFolder)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Penyimpanan musik offline", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${downloads.size} lagu · ${"%.1f".format(totalMb)} MB (${settings.downloadFolderLabel})", color = visuals.textDim, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.CloudOff, null, tint = visuals.textFaint, modifier = Modifier.size(18.dp))
                }
                GroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClearHistory)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Hapus riwayat & statistik putar", color = visuals.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 8. Connections (Discord RPC, Jam & Scrobbling)
        item(key = "connections", contentType = "group") {
            SettingsGroup(title = "Koneksi & sosial") {
                NavRow(
                    icon = Icons.Rounded.Public,
                    title = "Discord Rich Presence",
                    value = when {
                        discordState.connected -> discordState.username ?: "Aktif"
                        discordState.connecting -> "Menghubungkan..."
                        settings.discordRpcEnabled && !discordState.hasToken -> "Perlu masuk"
                        else -> "Mati"
                    },
                ) {
                    activePicker = ActiveSettingsPicker.DiscordRpc
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Groups,
                    title = "Listen Together (Jam)",
                    value = if (jamState.connected) "Room ${jamState.roomCode}" else "Tidak aktif",
                ) {
                    activePicker = ActiveSettingsPicker.Jam
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Public,
                    title = "ListenBrainz & Last.fm",
                    value = if (settings.listenBrainzToken.isNotBlank() || settings.lastFmSessionKey.isNotBlank()) "Terhubung" else "Atur",
                ) {
                    activePicker = ActiveSettingsPicker.Scrobble
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.SwapHoriz,
                    title = "Transfer dari Spotify",
                    value = "Playlist / Lagu",
                ) {
                    onOpenSpotifyTransfer()
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Mic,
                    title = "Kenali lagu (Mikrofon)",
                    value = "Shazam",
                ) {
                    onOpenSongRecognition()
                }
            }
        }

        // 8b. Network & Proxy
        item(key = "network_proxy", contentType = "group") {
            SettingsGroup(title = "Jaringan & stream cadangan") {
                val proxyLabel = when (settings.proxyMode) {
                    ProxyMode.Custom -> ProxyUrlParser.parse(settings.proxyCustomUrl)?.redactedDisplay() ?: "Kustom"
                    else -> settings.proxyMode.label
                }
                NavRow(
                    icon = Icons.Rounded.VpnKey,
                    title = "Proxy jaringan",
                    value = proxyLabel,
                ) {
                    onOpenProxySettings()
                }
                GroupDivider()
                SwitchRow(
                    "Backup Stream (HLS / VPN)",
                    "Gunakan segmen HLS jika jaringan membatasi stream progresif",
                    settings.backupStreamHls,
                    onSetBackupStreamHls,
                )
            }
        }

        // 9. About & GitHub Auto-Updates
        item(key = "about_updates", contentType = "group") {
            SettingsGroup(title = "Tentang & pembaruan") {
                SwitchRow(
                    "Periksa pembaruan otomatis",
                    "Cek rilis terbaru dari github.com/danzyyy19/d-music saat aplikasi dibuka",
                    settings.autoCheckUpdates,
                    onSetAutoCheckUpdates,
                )
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = if (updateState.available != null) "Unduh pembaruan ${updateState.available.tagName}" else "Periksa pembaruan sekarang",
                    value = when {
                        updateState.checking -> "Memeriksa..."
                        updateState.downloading -> "${(updateState.downloadProgress * 100).toInt()}%"
                        updateState.available != null -> "Tersedia"
                        else -> "v$currentVersion"
                    },
                ) {
                    if (updateState.available != null) onDownloadUpdate() else onCheckForUpdate()
                }
                if (updateState.downloading) {
                    LinearProgressIndicator(
                        progress = { updateState.downloadProgress },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).height(4.dp).clip(CircleShape),
                        color = visuals.accent,
                        trackColor = visuals.surfaceElevated,
                    )
                }
                if (!updateState.statusMessage.isNullOrBlank()) {
                    Text(
                        text = updateState.statusMessage,
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Info,
                    title = "Catatan rilis & pembaruan (GitHub)",
                    value = "v$currentVersion",
                ) {
                    openUrl(updateState.latestKnown?.htmlUrl ?: AppUpdater.RELEASES_PAGE)
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Code,
                    title = "Lihat ringkasan lokal",
                    value = "Changelog",
                ) {
                    activePicker = ActiveSettingsPicker.Changelog
                }
                GroupDivider()
                NavRow(
                    icon = Icons.Rounded.Favorite,
                    title = "Dukung developer di Saweria",
                    value = "saweria.co/danzyyy19",
                ) {
                    openUrl("https://saweria.co/danzyyy19")
                }
            }
        }

        // 10. Clean Copyright & Legal Disclaimer Footer
        item(key = "copyright_footer", contentType = "footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "D'Music v$currentVersion · GPL-3.0",
                    color = visuals.textDim,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Copyright © 2026 danzyyy",
                    color = visuals.textFaint,
                    fontSize = 11.sp,
                )
                Text(
                    text = "Klien open-source independen. Tidak berafiliasi dengan Google LLC atau YouTube.",
                    color = visuals.textFaint.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Text(
                    text = "github.com/danzyyy19/d-music",
                    color = visuals.accent.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { openUrl("https://github.com/danzyyy19/d-music") }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }

    // Focused Modal Pickers — clean, quiet, zero UI clutter!
    when (activePicker) {
        ActiveSettingsPicker.AppearanceMode -> SingleChoicePickerDialog(
            title = "Mode tampilan",
            options = ThemeAppearanceMode.entries,
            selected = settings.appearanceMode,
            labelOf = { it.label },
            onSelect = { onSetAppearanceMode(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.LogoStyle -> LogoPickerDialog(
            selected = settings.logoStyle,
            onSelect = { onSetLogoStyle(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.BannerStyle -> BannerPickerDialog(
            selected = settings.bannerStyle,
            hasCustomPhoto = settings.customBannerPath.isNotBlank(),
            onSelect = { onSetBannerStyle(it); activePicker = null },
            onPickPhoto = { activePicker = null; onPickCustomBannerPhoto() },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.AppFont -> FontPickerDialog(
            title = "Font sistem & aplikasi",
            selected = settings.appFontChoice,
            onSelect = { onSetAppFont(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.SeekbarStyle -> SingleChoicePickerDialog(
            title = "Gaya wave seekbar",
            options = SeekbarWaveStyle.entries,
            selected = settings.seekbarStyle,
            labelOf = { it.label },
            onSelect = { onSetSeekbarStyle(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.VisualizerStyle -> SingleChoicePickerDialog(
            title = "Visualizer musik",
            options = VisualizerStyle.entries,
            selected = settings.visualizerStyle,
            labelOf = { it.label },
            onSelect = { onSetVisualizerStyle(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.AppLanguage -> SingleChoicePickerDialog(
            title = "Bahasa aplikasi",
            options = AppLanguage.entries,
            selected = settings.appLanguage,
            labelOf = { it.label },
            onSelect = { onSetAppLanguage(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.LyricMode -> SingleChoicePickerDialog(
            title = "Model tampilan lirik",
            options = LyricDisplayMode.entries,
            selected = settings.lyricDisplayMode,
            labelOf = { it.label },
            subtitleOf = { it.subtitle },
            onSelect = { onSetLyricMode(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.LyricFont -> FontPickerDialog(
            title = "Font lirik",
            selected = settings.lyricFontChoice,
            onSelect = { onSetLyricFont(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.LyricWeight -> SingleChoicePickerDialog(
            title = "Ketebalan font lirik",
            options = LyricWeightChoice.entries,
            selected = settings.lyricWeightChoice,
            labelOf = { it.label },
            onSelect = { onSetLyricWeight(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.LyricAlign -> SingleChoicePickerDialog(
            title = "Perataan lirik",
            options = LyricAlignChoice.entries,
            selected = settings.lyricAlignChoice,
            labelOf = { it.label },
            onSelect = { onSetLyricAlign(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.TranslationLang -> TranslationLanguagePickerDialog(
            selectedCode = settings.translationTargetLang,
            onSelect = { onSetTranslationLang(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Equalizer -> com.dmusic.app.feature.player.EqualizerDialog(
            enabled = settings.eqEnabled,
            presetName = settings.eqPresetName,
            bands = settings.eqBandsDb,
            onToggleEnabled = onSetEqEnabled,
            onPreviewBands = onPreviewEqBands,
            onUpdateBands = onSetEqBands,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.DiscordRpc -> DiscordRpcSettingsDialog(
            state = discordState,
            settings = settings,
            currentTrack = currentTrack,
            onSaveSettings = onSetDiscordRpc,
            onOpenDiscordLogin = { activePicker = ActiveSettingsPicker.DiscordLogin },
            onSaveToken = onSaveDiscordToken,
            onClearToken = onClearDiscordToken,
            onReconnect = onReconnectDiscordRpc,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.DiscordLogin -> DiscordLoginWebViewDialog(
            onTokenCaptured = { tok ->
                onSaveDiscordToken(tok)
                activePicker = ActiveSettingsPicker.DiscordRpc
            },
            onDismiss = { activePicker = ActiveSettingsPicker.DiscordRpc },
        )
        ActiveSettingsPicker.Jam -> JamSettingsDialog(
            jamState = jamState,
            defaultName = session?.accountName ?: "D'Music Listener",
            serverUrl = settings.jamServerUrl,
            onCreateJam = onCreateJam,
            onJoinJam = onJoinJam,
            onLeaveJam = onLeaveJam,
            onSaveServerUrl = onSaveJamServerUrl,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Scrobble -> ScrobbleSettingsDialog(
            settings = settings,
            onSaveListenBrainz = onSaveListenBrainz,
            onSaveLastFm = onSaveLastFm,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Notification -> NotificationCustomizerDialog(
            settings = settings,
            onSetArtStyle = onSetNotifArtStyle,
            onSetActionLeft = onSetNotifActionLeft,
            onSetActionRight = onSetNotifActionRight,
            onSetSubtitleMode = onSetNotifSubtitleMode,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Changelog -> ChangelogDialog(
            version = "v$currentVersion",
            changelog = AppUpdater.BUNDLED_CHANGELOG,
            onOpenGitHub = { openUrl(AppUpdater.RELEASES_PAGE) },
            onDismiss = { activePicker = null },
        )
        null -> Unit
    }
}

// ------------------------------------------------------------------ Grouped Inset Primitives

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val radius = visuals.preset.cardRadiusDp.coerceIn(10f, 22f).dp
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = visuals.textDim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(radius),
            color = visuals.surface.copy(alpha = 0.96f),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(radius)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun GroupDivider() {
    val visuals = LocalAppVisuals.current
    HorizontalDivider(
        thickness = 0.5.dp,
        color = visuals.text.copy(alpha = 0.08f),
        modifier = Modifier.padding(start = 16.dp),
    )
}

@Composable
private fun NavRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = visuals.textDim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = visuals.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = visuals.textDim,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            null,
            tint = visuals.textFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = visuals.textDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = visuals.accent,
                uncheckedTrackColor = visuals.surfaceElevated,
            ),
        )
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var localValue by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = visuals.textDim, fontSize = 13.sp)
        }
        Slider(
            value = localValue,
            onValueChange = { localValue = it },
            onValueChangeFinished = { onValueChange(localValue) },
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = visuals.accent, activeTrackColor = visuals.accent),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordRpcSettingsDialog(
    state: DiscordRpcUiState,
    settings: UserSettings,
    currentTrack: com.dmusic.app.core.model.Track? = null,
    onSaveSettings: (Boolean, String, Boolean, Boolean) -> Unit,
    onOpenDiscordLogin: () -> Unit,
    onSaveToken: (String) -> Unit,
    onClearToken: () -> Unit,
    onReconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var enabled by remember(settings.discordRpcEnabled) { mutableStateOf(settings.discordRpcEnabled) }
    var appName by remember(settings.discordAppName) { mutableStateOf(settings.discordAppName) }
    var showPaused by remember(settings.discordShowWhenPaused) { mutableStateOf(settings.discordShowWhenPaused) }
    var showButtons by remember(settings.discordShowButtons) { mutableStateOf(settings.discordShowButtons) }
    var manualToken by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 620.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(20.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialogHeader("Discord Rich Presence", onDismiss)

                // Live status indicator
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.connected) Color(0xFF1D3B2A) else visuals.surfaceElevated,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.connected -> Color(0xFF43B581)
                                        state.connecting -> Color(0xFFFAA61A)
                                        else -> visuals.textFaint
                                    }
                                ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.statusMessage,
                                color = if (state.connected) Color(0xFFA7F3D0) else visuals.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Tampilkan status \"Listening to ${appName.ifBlank { "D'Music" }}\" lengkap dengan sampul album & durasi di profil Discord.",
                                color = visuals.textDim,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }

                // Live Discord activity preview
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF111214),
                    modifier = Modifier.fillMaxWidth().border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "LISTENING TO ${appName.ifBlank { "D'Music" }.uppercase()}",
                            color = Color(0xFFB5BAC1),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val thumbUrl = currentTrack?.bestThumbUrl(256)
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(visuals.accent.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!thumbUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = currentTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Rounded.MusicNote, null, tint = visuals.accent, modifier = Modifier.size(24.dp))
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = currentTrack?.title ?: "Belum ada lagu diputar",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = currentTrack?.artistLine?.ifBlank { "D'Music" } ?: "Putar lagu untuk tampil di profil Discord",
                                    color = Color(0xFFB5BAC1),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val dur = currentTrack?.durationSec?.takeIf { it > 0 }?.let { sec ->
                                    "00:00 / %02d:%02d".format(sec / 60, sec % 60)
                                } ?: if (currentTrack != null) "Sedang diputar" else "Siap terhubung"
                                Text(dur, color = Color(0xFF949BA4), fontSize = 11.sp)
                            }
                        }
                    }
                }

                // Account login / token section
                if (!state.hasToken) {
                    Button(
                        onClick = onOpenDiscordLogin,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5865F2)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Masuk ke Akun Discord", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "Catatan Android: berbeda dengan PC (Discord Desktop punya IPC lokal tanpa login), aplikasi Discord Android tidak menyediakan IPC lokal untuk pemutar musik. Login 1 kali di sini agar D'Music bisa memperbarui status langsung, atau pakai aplikasi bridge MediaSession seperti Kizzy.",
                        color = visuals.textDim,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                    OutlinedTextField(
                        value = manualToken,
                        onValueChange = { manualToken = it },
                        label = { Text("Token Discord (opsional)", maxLines = 1) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (manualToken.trim().length >= 20) {
                        OutlinedButton(
                            onClick = {
                                onSaveToken(manualToken)
                                manualToken = ""
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Simpan Token & Hubungkan", color = visuals.accent)
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onReconnect,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Hubungkan Ulang", color = visuals.text, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onClearToken,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Putuskan Akun", color = Color(0xFFFF8A80), fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Aktifkan Discord RPC", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            onSaveSettings(it, appName, showPaused, showButtons)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                    )
                }

                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("Nama aplikasi di profil") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tetap tampil saat dijeda", color = visuals.text, fontSize = 13.sp)
                    Switch(
                        checked = showPaused,
                        onCheckedChange = {
                            showPaused = it
                            onSaveSettings(enabled, appName, it, showButtons)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tampilkan tombol buka lagu", color = visuals.text, fontSize = 13.sp)
                    Switch(
                        checked = showButtons,
                        onCheckedChange = {
                            showButtons = it
                            onSaveSettings(enabled, appName, showPaused, it)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = visuals.accent),
                    )
                }

                Button(
                    onClick = {
                        onSaveSettings(enabled, appName, showPaused, showButtons)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Simpan Pengaturan", color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordLoginWebViewDialog(
    onTokenCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var captured by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val pollJs = remember {
        """
        (function() {
          try {
            var direct = window.localStorage && window.localStorage.getItem('token');
            if (direct) return direct;
          } catch (e) {}
          try {
            var f = document.createElement('iframe');
            f.style.display = 'none';
            document.body.appendChild(f);
            var ft = f.contentWindow && f.contentWindow.localStorage && f.contentWindow.localStorage.getItem('token');
            f.remove();
            if (ft) return ft;
          } catch (e) {}
          return '';
        })();
        """.trimIndent()
    }

    fun tryCaptureRaw(raw: String?) {
        if (captured) return
        val clean = raw?.replace("\\\"", "")?.trim('"', ' ', '\n', '\r') ?: return
        if (clean.length >= 25 && clean != "null" && !clean.startsWith("Bearer ", true)) {
            captured = true
            onTokenCaptured(clean)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF111214)) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E1F22))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Masuk ke Discord",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                webViewRef?.evaluateJavascript(pollJs) { raw -> tryCaptureRaw(raw) }
                            },
                        ) {
                            Text("Ambil Sesi", color = Color(0xFF8EA1E1), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = Color.White)
                        }
                    }
                }
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        color = Color(0xFF5865F2),
                        trackColor = Color(0xFF2B2D31),
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }
                pageError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF3B1D22))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(err, color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            pageError = null
                            webViewRef?.loadUrl("https://discord.com/login")
                        }) {
                            Text("Muat Ulang", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = { wv ->
                        webViewRef = null
                        runCatching {
                            wv.stopLoading()
                            wv.destroy()
                        }
                    },
                    factory = { ctx ->
                        runCatching { WebStorage.getInstance().deleteOrigin("https://discord.com") }
                        WebView(ctx).apply {
                            webViewRef = this
                            layoutParams = android.view.ViewGroup.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            isFocusable = true
                            isFocusableInTouchMode = true
                            setBackgroundColor(android.graphics.Color.parseColor("#313338"))
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            // Clean modern Chrome Mobile UA (without "Version/4.0" or "; wv" which Discord treats as legacy Android Browser 4.0!)
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    val isAuthedApiPath = reqUrl.contains("discord.com/api/") && (
                                        reqUrl.contains("/users/@me") ||
                                            reqUrl.contains("/guilds") ||
                                            reqUrl.contains("/read-states") ||
                                            reqUrl.contains("/settings") ||
                                            reqUrl.contains("/relationships") ||
                                            reqUrl.contains("/affinities")
                                        )
                                    if (!captured && isAuthedApiPath) {
                                        val auth = request?.requestHeaders?.entries
                                            ?.firstOrNull { it.key.equals("authorization", ignoreCase = true) }
                                            ?.value
                                            ?.trim()
                                        if (!auth.isNullOrBlank() && auth.length >= 25 &&
                                            !auth.equals("undefined", true) &&
                                            !auth.startsWith("Bearer ", true) &&
                                            !auth.startsWith("Basic ", true)
                                        ) {
                                            view?.post { tryCaptureRaw(auth) }
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val urlStr = request?.url?.toString().orEmpty()
                                    // Keep discord.com navigation inside WebView; block discord:// deep-link hijacking
                                    if (urlStr.startsWith("discord://") || urlStr.startsWith("intent://")) {
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (captured || view == null || url == null) return
                                    if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                                        view.evaluateJavascript(pollJs) { raw -> tryCaptureRaw(raw) }
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (captured || view == null || url == null) return
                                    if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                                        view.evaluateJavascript(pollJs) { raw -> tryCaptureRaw(raw) }
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        pageError = "Gagal memuat halaman Discord: ${error?.description ?: "periksa koneksi internet"}"
                                    }
                                }
                            }
                            loadUrl("https://discord.com/login")
                        }
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Focused Picker Dialogs

@Composable
private fun <T> SingleChoicePickerDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    subtitleOf: ((T) -> String)? = null,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                DialogHeader(title, onDismiss)
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    options.forEach { opt ->
                        val picked = opt == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(opt) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = labelOf(opt),
                                    color = if (picked) visuals.accent else visuals.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                subtitleOf?.invoke(opt)?.let { sub ->
                                    Text(sub, color = visuals.textDim, fontSize = 12.sp)
                                }
                            }
                            if (picked) {
                                Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontPickerDialog(
    title: String,
    selected: AppFontChoice,
    onSelect: (AppFontChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                DialogHeader(title, onDismiss)
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(AppFontChoice.entries, key = { it.name }) { font ->
                        val picked = font == selected
                        val fam: FontFamily = if (font == AppFontChoice.FollowTheme) visuals.appFont else AppFonts.resolve(font.fontKey)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(font) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(visuals.surfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Aa", fontFamily = fam, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = font.label,
                                    fontFamily = fam,
                                    color = if (picked) visuals.accent else visuals.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(
                                    text = "Contoh lirik & judul lagu 123",
                                    fontFamily = fam,
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                )
                            }
                            if (picked) {
                                Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogoPickerDialog(
    selected: LogoStyle,
    onSelect: (LogoStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogHeader("Gaya logo", onDismiss)
                LogoStyle.entries.forEach { logo ->
                    val picked = logo == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (picked) visuals.accent.copy(alpha = 0.14f) else visuals.surfaceElevated.copy(alpha = 0.5f))
                            .clickable { onSelect(logo) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppBrandLogo(style = logo, size = 36.dp, accent = visuals.accent)
                        Spacer(Modifier.width(12.dp))
                        Text(logo.label, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (picked) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerPickerDialog(
    selected: BannerStyle,
    hasCustomPhoto: Boolean,
    onSelect: (BannerStyle) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogHeader("Banner beranda", onDismiss)
                BannerStyle.entries.forEach { style ->
                    val picked = style == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (picked) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelect(style) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(style.label, color = if (picked) visuals.accent else visuals.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (picked) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onPickPhoto,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Image, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (hasCustomPhoto) "Ganti foto banner dari galeri" else "Pilih foto dari galeri", color = visuals.text, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun JamSettingsDialog(
    jamState: JamUiState,
    defaultName: String,
    serverUrl: String,
    onCreateJam: (String) -> Unit,
    onJoinJam: (String, String) -> Unit,
    onLeaveJam: () -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var name by remember { mutableStateOf(defaultName) }
    var code by remember { mutableStateOf("") }
    var relay by remember(serverUrl) { mutableStateOf(serverUrl) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogHeader("Listen Together (Jam)", onDismiss)
                if (jamState.connected) {
                    Text("Kode room: ${jamState.roomCode} (${if (jamState.isHost) "Host" else "Tamu"})", color = visuals.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Pendengar (${jamState.members.size}): ${jamState.members.joinToString(", ") { it.name }}", color = visuals.textDim, fontSize = 12.sp)
                    OutlinedButton(onClick = onLeaveJam, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Keluar room", color = visuals.accent)
                    }
                } else {
                    Text("Dengarkan musik bareng teman secara real-time lewat kode room.", color = visuals.textDim, fontSize = 12.sp)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama tampilan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.uppercase().take(8) },
                            label = { Text("Kode room") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onJoinJam(code, name) },
                            enabled = code.length >= 6,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        ) {
                            Text("Gabung", color = Color.White)
                        }
                    }
                    OutlinedButton(onClick = { onCreateJam(name) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Buat room baru", color = visuals.text)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = relay, onValueChange = { relay = it }, label = { Text("Server relay") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSaveServerUrl(relay) }) { Text("Simpan", color = visuals.accent) }
                    }
                    jamState.statusMessage?.let { Text(it, color = visuals.textDim, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun ScrobbleSettingsDialog(
    settings: UserSettings,
    onSaveListenBrainz: (String, String) -> Unit,
    onSaveLastFm: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var lbToken by remember(settings.listenBrainzToken) { mutableStateOf(settings.listenBrainzToken) }
    var lbServer by remember(settings.listenBrainzServer) { mutableStateOf(settings.listenBrainzServer) }
    var lfmKey by remember(settings.lastFmApiKey) { mutableStateOf(settings.lastFmApiKey) }
    var lfmSecret by remember(settings.lastFmApiSecret) { mutableStateOf(settings.lastFmApiSecret) }
    var lfmSession by remember(settings.lastFmSessionKey) { mutableStateOf(settings.lastFmSessionKey) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DialogHeader("ListenBrainz & Last.fm", onDismiss)
                Text("ListenBrainz", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = lbToken, onValueChange = { lbToken = it }, label = { Text("User token") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lbServer, onValueChange = { lbServer = it }, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSaveListenBrainz(lbToken, lbServer) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                ) { Text("Simpan ListenBrainz", color = Color.White) }

                Spacer(Modifier.height(8.dp))
                Text("Last.fm", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = lfmKey, onValueChange = { lfmKey = it }, label = { Text("API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lfmSecret, onValueChange = { lfmSecret = it }, label = { Text("API Secret") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lfmSession, onValueChange = { lfmSession = it }, label = { Text("Session Key (sk)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { onSaveLastFm(lfmKey, lfmSecret, lfmSession) }, shape = RoundedCornerShape(10.dp)) {
                    Text("Simpan Last.fm", color = visuals.text)
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(title: String, onDismiss: () -> Unit) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = visuals.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, "Tutup", tint = visuals.textDim, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ChangelogDialog(
    version: String,
    changelog: String,
    onOpenGitHub: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogHeader("Ringkasan Rilis $version", onDismiss)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(visuals.surfaceElevated)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    FormattedReleaseNotes(markdown = changelog)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenGitHub,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Buka GitHub", color = visuals.text, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Tutup", color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    release: ReleaseInfo,
    downloading: Boolean,
    alreadyDownloaded: Boolean,
    downloadedLabel: String?,
    signatureMismatch: Boolean,
    progress: Float,
    statusMessage: String?,
    onDownload: () -> Unit,
    onUninstallOld: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(onDismissRequest = { if (!downloading) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogHeader("Pembaruan D'Music ${release.tagName}", onDismiss)
                val sizeMb = if (release.apkSizeBytes > 0) " · %.1f MB".format(release.apkSizeBytes / (1024f * 1024f)) else ""
                Text(
                    text = "${release.title}$sizeMb",
                    color = visuals.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (alreadyDownloaded && !downloadedLabel.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = visuals.accent.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "✓ Tersimpan di $downloadedLabel (tidak perlu unduh ulang)",
                            color = visuals.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(visuals.surfaceElevated)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    FormattedReleaseNotes(markdown = release.changelog)
                }
                if (downloading) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = visuals.accent,
                        trackColor = visuals.surfaceElevated,
                    )
                    Text(
                        text = statusMessage ?: "Mengunduh ${(progress * 100).toInt()}%",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                    )
                } else if (!statusMessage.isNullOrBlank() && signatureMismatch) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF44161D).copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = statusMessage,
                                color = Color(0xFFFFDAD6),
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            OutlinedButton(
                                onClick = onUninstallOld,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Hapus versi lama (sekali saja)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !downloading,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Nanti", color = visuals.text)
                    }
                    Button(
                        onClick = onDownload,
                        enabled = !downloading && (alreadyDownloaded || !release.apkDownloadUrl.isNullOrBlank()),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = when {
                                downloading -> "Mengunduh..."
                                alreadyDownloaded -> "Pasang APK"
                                else -> "Unduh & Pasang"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                val ctx = LocalContext.current
                TextButton(
                    onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Lihat detail rilis di GitHub ↗", color = visuals.accent, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Renders GitHub Markdown release notes cleanly in Compose without raw `#`, `**`, `---`, `<sub>`, or raw URLs.
 */
@Composable
private fun FormattedReleaseNotes(markdown: String) {
    val visuals = LocalAppVisuals.current
    val lines = remember(markdown) { markdown.replace("\r\n", "\n").lines() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> Spacer(Modifier.height(2.dp))
                trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 0.7.dp,
                        color = visuals.text.copy(alpha = 0.10f),
                    )
                }
                trimmed.startsWith("#### ") || trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                    val isMain = trimmed.startsWith("# ") || trimmed.startsWith("## ")
                    val heading = trimmed.trimStart('#').trim()
                    Text(
                        text = parseInlineMarkdown(heading, visuals.accent, visuals.text),
                        color = if (isMain) visuals.accent else visuals.text,
                        fontSize = if (isMain) 14.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                trimmed.startsWith("<sub>") -> {
                    val cleaned = trimmed.removePrefix("<sub>").removeSuffix("</sub>").trim()
                    Text(
                        text = parseInlineMarkdown(cleaned, visuals.accent, visuals.textDim),
                        color = visuals.textFaint,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val content = trimmed.drop(2).trim()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text("•", color = visuals.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = parseInlineMarkdown(content, visuals.accent, visuals.text),
                            color = visuals.text,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                else -> {
                    Text(
                        text = parseInlineMarkdown(trimmed, visuals.accent, visuals.text),
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

private fun parseInlineMarkdown(raw: String, accent: Color, base: Color): AnnotatedString {
    val cleaned = raw
        .replace(Regex("</?sub>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1")
        .replace("`", "")
    return buildAnnotatedString {
        var i = 0
        var bold = false
        while (i < cleaned.length) {
            if (i + 1 < cleaned.length && cleaned[i] == '*' && cleaned[i + 1] == '*') {
                bold = !bold
                i += 2
            } else {
                val nextStar = cleaned.indexOf("**", i).let { if (it < 0) cleaned.length else it }
                val chunk = cleaned.substring(i, nextStar)
                if (bold) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = base)) { append(chunk) }
                } else {
                    append(chunk)
                }
                i = nextStar
            }
        }
    }
}

@Composable
private fun NotificationCustomizerDialog(
    settings: UserSettings,
    onSetArtStyle: (NotificationArtStyle) -> Unit,
    onSetActionLeft: (NotificationActionChoice) -> Unit,
    onSetActionRight: (NotificationActionChoice) -> Unit,
    onSetSubtitleMode: (NotificationSubtitleMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current

    fun iconFor(action: NotificationActionChoice): ImageVector? = when (action) {
        NotificationActionChoice.Like -> Icons.Rounded.Favorite
        NotificationActionChoice.Shuffle -> Icons.Rounded.Shuffle
        NotificationActionChoice.Repeat -> Icons.Rounded.Repeat
        NotificationActionChoice.Rewind10 -> Icons.Rounded.Replay10
        NotificationActionChoice.Forward10 -> Icons.Rounded.Forward10
        NotificationActionChoice.Stop -> Icons.Rounded.Close
        NotificationActionChoice.None -> null
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.12f), RoundedCornerShape(20.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialogHeader("Kustomisasi notifikasi media", onDismiss)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = visuals.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .background(visuals.surfaceElevated)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(
                                        when (settings.notifArtStyle) {
                                            NotificationArtStyle.VinylDisc -> CircleShape
                                            NotificationArtStyle.Original -> RoundedCornerShape(6.dp)
                                            else -> RoundedCornerShape(12.dp)
                                        }
                                    )
                                    .background(
                                        if (settings.notifArtStyle == NotificationArtStyle.VinylDisc) Color(0xFF0B0B0E)
                                        else visuals.accent.copy(alpha = 0.35f)
                                    )
                                    .border(
                                        width = if (settings.notifArtStyle == NotificationArtStyle.Original) 0.dp else 1.5.dp,
                                        color = Color.White.copy(alpha = 0.38f),
                                        shape = if (settings.notifArtStyle == NotificationArtStyle.VinylDisc) CircleShape else RoundedCornerShape(12.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (settings.notifArtStyle == NotificationArtStyle.VinylDisc) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(visuals.accent.copy(alpha = 0.75f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
                                    }
                                } else {
                                    Icon(
                                        if (settings.notifArtStyle == NotificationArtStyle.MinimalBadge) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote,
                                        null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("D'Music · Pratinjau", color = visuals.textFaint, fontSize = 10.sp)
                                Text("Sesi Potret", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(
                                    text = when (settings.notifSubtitleMode) {
                                        NotificationSubtitleMode.ArtistOnly -> "eńau & Ari Lesmana"
                                        NotificationSubtitleMode.ArtistAndAlbum -> "eńau & Ari Lesmana · Sesi Potret"
                                        NotificationSubtitleMode.ArtistAndQuality -> "eńau & Ari Lesmana · Opus 130 kbps"
                                    },
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            iconFor(settings.notifActionLeft)?.let { ic ->
                                Icon(ic, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                            }
                            Icon(Icons.Rounded.SkipPrevious, null, tint = visuals.text, modifier = Modifier.size(24.dp))
                            Surface(shape = CircleShape, color = visuals.accent, modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Icon(Icons.Rounded.SkipNext, null, tint = visuals.text, modifier = Modifier.size(24.dp))
                            iconFor(settings.notifActionRight)?.let { ic ->
                                Icon(ic, null, tint = visuals.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                Text("Gaya sampul album di notifikasi", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NotificationArtStyle.entries.forEach { style ->
                        val picked = settings.notifArtStyle == style
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else visuals.surfaceElevated.copy(alpha = 0.45f))
                                .clickable { onSetArtStyle(style) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(style.label, color = if (picked) visuals.accent else visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(style.subtitle, color = visuals.textDim, fontSize = 11.sp)
                            }
                            if (picked) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Text("Tombol tambahan kiri", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationActionChoice.entries.forEach { choice ->
                        val picked = settings.notifActionLeft == choice
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (picked) visuals.accent else visuals.surfaceElevated,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onSetActionLeft(choice) },
                        ) {
                            Text(
                                text = choice.label,
                                color = if (picked) Color.White else visuals.text,
                                fontSize = 11.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Text("Tombol tambahan kanan", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationActionChoice.entries.forEach { choice ->
                        val picked = settings.notifActionRight == choice
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (picked) visuals.accent else visuals.surfaceElevated,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onSetActionRight(choice) },
                        ) {
                            Text(
                                text = choice.label,
                                color = if (picked) Color.White else visuals.text,
                                fontSize = 11.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Text("Format teks subjudul", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationSubtitleMode.entries.forEach { mode ->
                        val picked = settings.notifSubtitleMode == mode
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (picked) visuals.accent else visuals.surfaceElevated,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onSetSubtitleMode(mode) },
                        ) {
                            Text(
                                text = mode.label,
                                color = if (picked) Color.White else visuals.text,
                                fontSize = 11.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = visuals.accent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Selesai", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 38-Language Translation Picker

@Composable
fun TranslationLanguagePickerDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) TranslationLanguages.ALL
        else TranslationLanguages.ALL.filter {
            it.name.lowercase().contains(q) ||
                it.nativeName.lowercase().contains(q) ||
                it.code.lowercase().contains(q)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                DialogHeader("Bahasa terjemahan (${TranslationLanguages.ALL.size})", onDismiss)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari bahasa", color = visuals.textDim, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = visuals.textDim, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.code }) { lang ->
                        val picked = lang.code.equals(selectedCode, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(lang.code) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    lang.nativeName,
                                    color = if (picked) visuals.accent else visuals.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text("${lang.name} · ${lang.code.uppercase()}", color = visuals.textDim, fontSize = 11.sp)
                            }
                            if (picked) {
                                Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Unslopped Theme Gallery

@Volatile
private var cachedThemeCoverAssetIds: Set<String>? = null

@Composable
private fun rememberAvailableThemeCovers(): Set<String> {
    val ctx = LocalContext.current
    return remember {
        cachedThemeCoverAssetIds ?: runCatching {
            ctx.assets.list("themes/covers")
                ?.map { it.substringBeforeLast('.') }
                ?.toSet()
                .orEmpty()
        }.getOrDefault(emptySet()).also { cachedThemeCoverAssetIds = it }
    }
}

@Composable
fun ThemePresetCard(
    preset: ThemePreset,
    selected: Boolean,
    hasCoverAsset: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAppVisuals.current
    val previewAccent = preset.staticAccentColor ?: visuals.accent

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(visuals.surface)
            .border(
                width = if (selected) 1.5.dp else 0.8.dp,
                color = if (selected) visuals.accent else visuals.text.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        // Exact nested radius: outer 14dp - padding 6dp = inner 8dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.55f)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            preset.bgSolid,
                            previewAccent.copy(alpha = 0.45f),
                            preset.menuColor ?: preset.bgSolid,
                        )
                    )
                ),
        ) {
            if (hasCoverAsset) {
                AsyncImage(
                    model = "file:///android_asset/themes/covers/${preset.id}.jpg",
                    contentDescription = preset.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(if (preset.coverShape == CoverShape.Record) CircleShape else RoundedCornerShape(6.dp))
                            .background(previewAccent),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.width(52.dp).height(4.dp).clip(CircleShape).background(Color.White))
                        Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
                    }
                }
            }

            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = visuals.accent,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CheckCircle, "Aktif", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = preset.name,
                color = if (selected) visuals.accent else visuals.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(preset.lyricFontName)
                    if (preset.coverShape == CoverShape.Record) append(" · Vinyl")
                },
                color = visuals.textDim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private enum class ThemeFilter(val label: String) {
    All("Semua"),
    Animated("Animasi"),
    Vinyl("Vinyl"),
    Minimal("Minimal"),
    Fullbleed("Cover"),
}

/**
 * Unslopped full-screen Theme Gallery:
 * Quiet header with expandable search, clean segmented appearance bar, compact filter row,
 * and spacious 2-column grid of real visual theme previews.
 */
@Composable
fun FullThemeGalleryDialog(
    themes: List<ThemePreset>,
    activeThemeId: String,
    appearanceMode: ThemeAppearanceMode,
    communityState: CommunityThemesUiState = CommunityThemesUiState(),
    onSelectTheme: (String) -> Unit,
    onSetAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onLoadCommunityThemes: () -> Unit = {},
    onInstallCommunityTheme: (String) -> Unit = {},
    onImportThemeJson: () -> Unit = {},
    onDeleteCustomTheme: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val availableCovers = rememberAvailableThemeCovers()
    var galleryTab by remember { mutableStateOf(0) } // 0 = Koleksi, 1 = Komunitas
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ThemeFilter.All) }

    androidx.compose.runtime.LaunchedEffect(galleryTab) {
        if (galleryTab == 1 && communityState.items.isEmpty() && !communityState.loading) {
            onLoadCommunityThemes()
        }
    }

    val filtered = remember(themes, query, filter) {
        val q = query.trim().lowercase()
        themes.filter { t ->
            val matchesFilter = when (filter) {
                ThemeFilter.All -> true
                ThemeFilter.Animated -> t.bgMode == BackdropMode.Fluid || t.bgMode == BackdropMode.AccentGradient
                ThemeFilter.Vinyl -> t.coverShape == CoverShape.Record
                ThemeFilter.Minimal -> t.bgMode == BackdropMode.Solid
                ThemeFilter.Fullbleed -> t.bgMode == BackdropMode.CoverStatic || t.bgMode == BackdropMode.CoverFullbleed
            }
            val matchesQuery = q.isEmpty() ||
                t.name.lowercase().contains(q) ||
                t.lyricFontName.lowercase().contains(q) ||
                t.creators.any { it.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = visuals.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tema",
                            color = visuals.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (galleryTab == 0) "${filtered.size}" else "${communityState.items.size}",
                            color = visuals.textDim,
                            fontSize = 14.sp,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onImportThemeJson) {
                            Icon(Icons.Rounded.FileUpload, "Impor JSON Tema", tint = visuals.accent, modifier = Modifier.size(20.dp))
                        }
                        if (galleryTab == 0) {
                            IconButton(onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) query = ""
                            }) {
                                Icon(Icons.Rounded.Search, "Cari", tint = visuals.textDim, modifier = Modifier.size(20.dp))
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = visuals.text, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Segmented Koleksi | Komunitas switcher
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = visuals.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(3.dp)) {
                        listOf("Koleksi", "Komunitas").forEachIndexed { idx, lbl ->
                            val picked = galleryTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (picked) visuals.accent else Color.Transparent)
                                    .clickable { galleryTab = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    lbl,
                                    color = if (picked) Color.White else visuals.textDim,
                                    fontSize = 12.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                if (galleryTab == 1) {
                    when {
                        communityState.loading -> {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = visuals.accent)
                            }
                        }
                        communityState.error != null -> {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(communityState.error, color = visuals.textDim, fontSize = 13.sp)
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(onClick = onLoadCommunityThemes, shape = RoundedCornerShape(10.dp)) {
                                    Text("Coba Lagi", color = visuals.text)
                                }
                            }
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 24.dp),
                            ) {
                                items(communityState.items, key = { it.slug }) { item ->
                                    val installed = item.slug in communityState.installedIds
                                    val installing = communityState.installingSlug == item.slug
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(visuals.surface)
                                            .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        AsyncImage(
                                            model = item.imageUrl,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1.55f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(visuals.surfaceElevated),
                                        )
                                        Text(item.name, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${item.owner.ifBlank { "Komunitas" }} · ${item.downloads} unduhan",
                                            color = visuals.textDim,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Button(
                                            onClick = { if (installed) onSelectTheme(item.slug) else onInstallCommunityTheme(item.slug) },
                                            enabled = !installing,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (installed) visuals.surfaceElevated else visuals.accent,
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            if (installing) {
                                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                            } else {
                                                Icon(
                                                    if (installed) Icons.Rounded.Check else Icons.Rounded.Download,
                                                    null,
                                                    tint = if (installed) visuals.accent else Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    if (installed) "Terapkan" else "Pasang",
                                                    color = if (installed) visuals.text else Color.White,
                                                    fontSize = 12.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    return@Column
                }

                AnimatedVisibility(visible = searchOpen) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Cari tema atau font", color = visuals.textDim, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = visuals.surfaceElevated,
                            unfocusedContainerColor = visuals.surface,
                            focusedBorderColor = visuals.accent,
                            unfocusedBorderColor = visuals.text.copy(alpha = 0.08f),
                            focusedTextColor = visuals.text,
                            unfocusedTextColor = visuals.text,
                        ),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    )
                }

                // Clean segmented Appearance Mode track (nested radius: 10dp outer, 3dp pad, 7dp inner)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = visuals.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, visuals.text.copy(alpha = 0.08f), RoundedCornerShape(10.dp)),
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(3.dp)) {
                        val shortLabels = mapOf(
                            ThemeAppearanceMode.System to "Sistem",
                            ThemeAppearanceMode.Dark to "Gelap",
                            ThemeAppearanceMode.Light to "Terang",
                            ThemeAppearanceMode.SongDynamic to "Lagu",
                        )
                        ThemeAppearanceMode.entries.forEach { mode ->
                            val picked = appearanceMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (picked) visuals.surfaceElevated else Color.Transparent)
                                    .clickable { onSetAppearanceMode(mode) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = shortLabels[mode] ?: mode.label,
                                    color = if (picked) visuals.text else visuals.textDim,
                                    fontSize = 12.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quiet category filter strip
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeFilter.entries.forEach { f ->
                        val picked = filter == f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (picked) visuals.accent.copy(alpha = 0.16f) else Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { filter = f },
                        ) {
                            Text(
                                text = f.label,
                                color = if (picked) visuals.accent else visuals.textDim,
                                fontSize = 12.sp,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Spacious 2-column theme grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(filtered, key = { it.id }) { preset ->
                        Box {
                            ThemePresetCard(
                                preset = preset,
                                selected = preset.id == activeThemeId,
                                hasCoverAsset = availableCovers.contains(preset.id),
                                onClick = { onSelectTheme(preset.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (preset.id in communityState.installedIds) {
                                IconButton(
                                    onClick = { onDeleteCustomTheme(preset.id) },
                                    modifier = Modifier.align(Alignment.TopStart).padding(2.dp).size(26.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Hapus tema kustom", tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Native Android WebView Google Sign-In dialog matching ytm-rs's `src/login.rs`:
 * Loads Google ServiceLogin -> music.youtube.com, waits for SAPISID cookie, returns full Cookie header.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleSignInDialog(
    onCookieCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var captured by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0C0A0E)) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF16131B))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Masuk ke YouTube Music", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Tutup", tint = Color.White)
                    }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onRelease = { wv ->
                        runCatching {
                            wv.stopLoading()
                            wv.destroy()
                        }
                    },
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (captured || url == null) return
                                    if (url.startsWith("https://music.youtube.com")) {
                                        val cookies = cm.getCookie("https://music.youtube.com").orEmpty()
                                        if (cookies.contains("SAPISID=") || cookies.contains("__Secure-1PAPISID=")) {
                                            captured = true
                                            onCookieCaptured(cookies)
                                        }
                                    }
                                }
                            }
                            loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                        }
                    },
                )
            }
        }
    }
}

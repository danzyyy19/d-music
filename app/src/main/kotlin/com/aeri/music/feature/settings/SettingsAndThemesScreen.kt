package com.aeri.music.feature.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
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
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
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
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.aeri.music.core.database.DownloadedTrack
import com.aeri.music.core.designsystem.AeriFonts
import com.aeri.music.core.designsystem.AeriThemePreset
import com.aeri.music.core.designsystem.BackdropMode
import com.aeri.music.core.designsystem.CoverShape
import com.aeri.music.core.designsystem.DanzyBrandLogo
import com.aeri.music.core.designsystem.LocalAeriVisuals
import com.aeri.music.core.designsystem.LocalDanzyStrings
import com.aeri.music.core.designsystem.TranslationLanguages
import com.aeri.music.core.jam.JamUiState
import com.aeri.music.core.model.GoogleSession
import com.aeri.music.core.player.TenBandEqAudioProcessor
import com.aeri.music.core.updater.AppUpdater
import com.aeri.music.core.updater.ReleaseInfo
import com.aeri.music.core.updater.UpdateUiState
import com.aeri.music.core.vault.AppFontChoice
import com.aeri.music.core.vault.AppLanguage
import com.aeri.music.core.vault.BannerStyle
import com.aeri.music.core.vault.LogoStyle
import com.aeri.music.core.vault.LyricAlignChoice
import com.aeri.music.core.vault.LyricDisplayMode
import com.aeri.music.core.vault.LyricWeightChoice
import com.aeri.music.core.vault.NotificationActionChoice
import com.aeri.music.core.vault.NotificationArtStyle
import com.aeri.music.core.vault.NotificationSubtitleMode
import com.aeri.music.core.vault.SeekbarWaveStyle
import com.aeri.music.core.vault.ThemeAppearanceMode
import com.aeri.music.core.vault.UserSettings
import com.aeri.music.core.vault.VisualizerStyle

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
    themes: List<AeriThemePreset>,
    settings: UserSettings,
    session: GoogleSession?,
    authMessage: String?,
    jamState: JamUiState,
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
    onSetEqEnabled: (Boolean) -> Unit,
    onSetEqBands: (String, List<Float>) -> Unit,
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
    val visuals = LocalAeriVisuals.current
    val strings = LocalDanzyStrings.current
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
                DanzyBrandLogo(style = settings.logoStyle, size = 36.dp, accent = visuals.accent)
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
                    SwitchRow("Latar animasi Kawarp", "Efek latar bergerak di Now Playing", settings.animatedBackdrop, onSetAnimatedBackdrop)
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

        // 8. Connections (Jam & Scrobbling)
        item(key = "connections", contentType = "group") {
            SettingsGroup(title = "Koneksi & sosial") {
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
        ActiveSettingsPicker.Equalizer -> com.aeri.music.feature.player.EqualizerDialog(
            enabled = settings.eqEnabled,
            presetName = settings.eqPresetName,
            bands = settings.eqBandsDb,
            onToggleEnabled = onSetEqEnabled,
            onUpdateBands = onSetEqBands,
            onDismiss = { activePicker = null },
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
    val visuals = LocalAeriVisuals.current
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
            color = visuals.surface.copy(alpha = 0.94f),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.85.dp, visuals.accent.copy(alpha = visuals.preset.borderAlpha.coerceIn(0.08f, 0.28f)), RoundedCornerShape(radius)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun GroupDivider() {
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = visuals.textDim, fontSize = 13.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = visuals.accent, activeTrackColor = visuals.accent),
        )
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
                        val fam: FontFamily = if (font == AppFontChoice.FollowTheme) visuals.appFont else AeriFonts.resolve(font.fontKey)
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
    val visuals = LocalAeriVisuals.current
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
                        DanzyBrandLogo(style = logo, size = 36.dp, accent = visuals.accent)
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
                    Text("Dengarkan musik bareng teman secara real-time (kompatibel dengan Aeri desktop).", color = visuals.textDim, fontSize = 12.sp)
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current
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
    val visuals = LocalAeriVisuals.current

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
                    shape = RoundedCornerShape(16.dp),
                    color = visuals.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.8.dp, visuals.accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(visuals.accent.copy(alpha = 0.22f), visuals.surfaceElevated.copy(alpha = 0.9f))
                                )
                            )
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
                                Text("Innocence", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(
                                    text = when (settings.notifSubtitleMode) {
                                        NotificationSubtitleMode.ArtistOnly -> "Eir Aoi"
                                        NotificationSubtitleMode.ArtistAndAlbum -> "Eir Aoi • BLAU"
                                        NotificationSubtitleMode.ArtistAndQuality -> "Eir Aoi • Opus 129 kbps"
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
    val visuals = LocalAeriVisuals.current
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
    preset: AeriThemePreset,
    selected: Boolean,
    hasCoverAsset: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visuals = LocalAeriVisuals.current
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
    themes: List<AeriThemePreset>,
    activeThemeId: String,
    appearanceMode: ThemeAppearanceMode,
    onSelectTheme: (String) -> Unit,
    onSetAppearanceMode: (ThemeAppearanceMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAeriVisuals.current
    val availableCovers = rememberAvailableThemeCovers()
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ThemeFilter.All) }

    val filtered = remember(themes, query, filter) {
        val q = query.trim().lowercase()
        themes.filter { t ->
            val matchesFilter = when (filter) {
                ThemeFilter.All -> true
                ThemeFilter.Animated -> t.bgMode == BackdropMode.Kawarp || t.bgMode == BackdropMode.AccentGradient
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
                // Quiet single-row header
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
                            text = "${filtered.size}",
                            color = visuals.textDim,
                            fontSize = 14.sp,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        }) {
                            Icon(Icons.Rounded.Search, "Cari", tint = visuals.textDim, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = visuals.text, modifier = Modifier.size(20.dp))
                        }
                    }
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
                        ThemePresetCard(
                            preset = preset,
                            selected = preset.id == activeThemeId,
                            hasCoverAsset = availableCovers.contains(preset.id),
                            onClick = { onSelectTheme(preset.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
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

package com.dmusic.app.feature.settings

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.alpha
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Widgets
import coil3.compose.SubcomposeAsyncImage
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.dmusic.app.core.health.AppHealthManager
import com.dmusic.app.core.health.AppHealthSnapshot
import com.dmusic.app.core.integrations.DiscordRpcUiState
import com.dmusic.app.core.integrations.DiscordTokenVerification
import com.dmusic.app.core.jam.JamUiState
import com.dmusic.app.core.model.GoogleSession
import com.dmusic.app.core.network.ProxyMode
import com.dmusic.app.core.network.ProxyUrlParser
import com.dmusic.app.core.player.AudioDiskCacheManager
import com.dmusic.app.core.player.AudioOutputDevice
import com.dmusic.app.core.player.DeviceEqProfile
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
import com.dmusic.app.core.vault.WidgetCornerStyle
import com.dmusic.app.core.vault.WidgetStylePreset
import com.dmusic.app.core.vault.WidgetSurfaceMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SettingsPage(val title: String) {
    Root("Setelan"),
    Appearance("Tampilan & tema"),
    WidgetAndNotif("Widget & notifikasi"),
    Audio("Audio & equalizer"),
    Playback("Pemutaran"),
    Lyrics("Lirik & terjemahan"),
    Offline("Offline & penyimpanan"),
    Health("Kesehatan & memori"),
    Connections("Koneksi & sosial"),
    LanguageAndNetwork("Bahasa & jaringan"),
    About("Tentang D'Music"),
}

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
    AudioCacheQuota,
    Equalizer,
    DiscordRpc,
    DiscordLogin,
    Jam,
    Scrobble,
    Notification,
    Lockscreen,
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
    onVerifyDiscordToken: suspend (String) -> DiscordTokenVerification = { DiscordTokenVerification(valid = true, httpCode = 200) },
    onSaveDiscordToken: (String) -> Unit = {},
    onClearDiscordToken: () -> Unit = {},
    onReconnectDiscordRpc: () -> Unit = {},
    onSetCrossfadeSec: (Int) -> Unit,
    onSetDownloadOpus: (Boolean) -> Unit,
    onPickDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onSetLocalMusicEnabled: (Boolean) -> Unit = {},
    onOpenLocalFolderPicker: () -> Unit = {},
    onSetNotifArtStyle: (NotificationArtStyle) -> Unit,
    onSetNotifActionLeft: (NotificationActionChoice) -> Unit,
    onSetNotifActionRight: (NotificationActionChoice) -> Unit,
    onSetNotifSubtitleMode: (NotificationSubtitleMode) -> Unit,
    onSetShowMiniLyricsOnPlayer: (Boolean) -> Unit = {},
    onSetMiniLyricsOptions: (Boolean, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onSetMiniLyricsFontSp: (Int) -> Unit = {},
    onSetLockscreenEnabled: (Boolean) -> Unit = {},
    onSetLockscreenStyle: (com.dmusic.app.core.vault.LockscreenStyle) -> Unit = {},
    onSetLockscreenClockStyle: (com.dmusic.app.core.vault.LockscreenClockStyle) -> Unit = {},
    onSetLockscreenLyricMode: (com.dmusic.app.core.vault.LockscreenLyricMode) -> Unit = {},
    onSetLockscreenLyricExtras: (Boolean, Boolean) -> Unit = { _, _ -> },
    onPreviewLockscreen: () -> Unit = {},
    onStartJamKaraoke: () -> Unit = {},
    onSetWidgetStylePreset: (WidgetStylePreset) -> Unit = {},
    onSetWidgetSurfaceMode: (WidgetSurfaceMode) -> Unit = {},
    onSetWidgetCornerStyle: (WidgetCornerStyle) -> Unit = {},
    onSetWidgetShowFavorite: (Boolean) -> Unit = {},
    onPinHomeWidget: (WidgetStylePreset) -> Unit = {},
    onClearHistory: () -> Unit,
    onSaveJamServerUrl: (String) -> Unit,
    onSaveListenBrainz: (String, String) -> Unit,
    onSaveLastFm: (String, String, String) -> Unit,
    onOpenGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onCreateJam: (String) -> Unit,
    onJoinJam: (String, String) -> Unit,
    onLeaveJam: () -> Unit,
    onEndJam: () -> Unit = onLeaveJam,
    onSetJamPermissions: (Boolean, Boolean) -> Unit = { _, _ -> },
    activeAudioDevice: AudioOutputDevice = AudioOutputDevice(),
    savedBtEqProfiles: List<DeviceEqProfile> = emptyList(),
    isNetworkMetered: Boolean = false,
    backHandlerEnabled: Boolean = true,
    onSetDynamicIslandLyrics: (Boolean) -> Unit = {},
    onSetDynamicIslandStyle: (com.dmusic.app.core.vault.DynamicIslandStyle) -> Unit = {},
    onSetDynamicIslandSurface: (com.dmusic.app.core.vault.DynamicIslandSurface) -> Unit = {},
    onSetDynamicIslandSize: (com.dmusic.app.core.vault.DynamicIslandSize) -> Unit = {},
    onSetDynamicIslandCameraMode: (com.dmusic.app.core.vault.DynamicIslandCameraMode) -> Unit = {},
    onSetDynamicIslandCutoutGapDp: (Int) -> Unit = {},
    onSetDynamicIslandCompactHeightDp: (Int) -> Unit = {},
    onAutoCalibrateDynamicIslandCutout: () -> Unit = {},
    onSetDynamicIslandShowWaveform: (Boolean) -> Unit = {},
    onSetDynamicIslandHideInApp: (Boolean) -> Unit = {},
    onSetDynamicIslandHideWhenPaused: (Boolean) -> Unit = {},
    onSetDynamicIslandOffset: (Int, Int) -> Unit = { _, _ -> },
    onSetWifiAudioQuality: (com.dmusic.app.core.vault.AudioQualityTier) -> Unit = {},
    onSetCellularAudioQuality: (com.dmusic.app.core.vault.AudioQualityTier) -> Unit = {},
    onSetDownloadWifiOnly: (Boolean) -> Unit = {},
    onSetBtAutoEqEnabled: (Boolean) -> Unit = {},
    onSaveEqProfileForDevice: (Boolean, String, List<Float>) -> Unit = { _, _, _ -> },
    onDeleteBtEqProfile: (String) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onOpenCarMode: () -> Unit = {},
    healthSnapshot: AppHealthSnapshot = AppHealthSnapshot(),
    onRefreshHealth: () -> Unit = {},
    onSetSmoothAudioDucking: (Boolean) -> Unit = {},
    onSetAutoResumeAfterMedia: (Boolean) -> Unit = {},
    onSetMonoAudio: (Boolean) -> Unit = {},
    onSetAudioBalance: (Float) -> Unit = {},
    onSetAudioCacheLimitMb: (Int) -> Unit = {},
    onClearAudioCache: () -> Unit = {},
    onClearImageCache: () -> Unit = {},
    onClearLyricsCache: () -> Unit = {},
    onClearOkHttpCache: () -> Unit = {},
    onOptimizeHealthNow: () -> Unit = {},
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
    var activePage by remember { mutableStateOf(SettingsPage.Root) }
    var discordLoginClearSession by remember { mutableStateOf(false) }

    BackHandler(enabled = backHandlerEnabled && activePage != SettingsPage.Root) {
        activePage = SettingsPage.Root
    }

    LaunchedEffect(activePage) {
        if (activePage == SettingsPage.Root || activePage == SettingsPage.Offline || activePage == SettingsPage.Health) {
            onRefreshHealth()
        }
    }

    val discordShort = when {
        discordState.connected -> discordState.username ?: "Terhubung"
        discordState.connecting -> "Menghubungkan"
        discordState.authInvalid -> "Masuk ulang"
        settings.discordRpcEnabled && !discordState.hasToken -> "Perlu masuk"
        else -> "Mati"
    }
    val proxyLabel = when (settings.proxyMode) {
        ProxyMode.Custom -> ProxyUrlParser.parse(settings.proxyCustomUrl)?.redactedDisplay() ?: "Kustom"
        else -> settings.proxyMode.label
    }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
        label = "settings_page_nav",
        modifier = modifier.fillMaxSize(),
    ) { page ->
        when (page) {
            SettingsPage.Root -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 108.dp),
                ) {
                    // Quiet native title header matching Home / Explore / Library
                    item(key = "root_header") {
                        Text(
                            text = strings.settings,
                            color = visuals.text,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }

                    // Clean borderless Account row displaying real Google profile photo
                    item(key = "root_account") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (session != null) onOpenChannelSwitcher() else onOpenGoogleSignIn()
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(visuals.text.copy(alpha = 0.08f))
                                    .border(0.8.dp, visuals.text.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                val avatar = session?.avatarUrl?.takeIf { it.isNotBlank() }
                                val initial = session?.accountName?.firstOrNull()?.uppercaseChar()?.toString()
                                if (avatar != null) {
                                    SubcomposeAsyncImage(
                                        model = avatar,
                                        contentDescription = session.accountName ?: "Foto akun Google",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                        error = {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                if (initial != null) {
                                                    Text(initial, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                                } else {
                                                    Icon(Icons.Rounded.AccountCircle, null, tint = visuals.textDim, modifier = Modifier.size(24.dp))
                                                }
                                            }
                                        },
                                    )
                                } else if (initial != null) {
                                    Text(initial, color = visuals.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                } else {
                                    Icon(Icons.Rounded.AccountCircle, null, tint = visuals.textDim, modifier = Modifier.size(24.dp))
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = session?.accountName ?: "Masuk ke YouTube Music",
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
                                            append(if (session.isPremium) "YouTube Premium" else "Akun Google")
                                        }
                                    } else "Sinkron playlist, favorit & audio 256 kbps",
                                    color = visuals.textDim,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (session != null) {
                                Text(
                                    text = strings.signOut,
                                    color = visuals.danger,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onSignOut)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    null,
                                    tint = visuals.textFaint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (!authMessage.isNullOrBlank()) {
                            Text(
                                text = authMessage,
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 78.dp, end = 20.dp, bottom = 8.dp),
                            )
                        }
                        FlatDivider()
                    }

                    // 9 calm, borderless, perfectly aligned localized category rows
                    item(key = "cat_appearance") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Palette,
                            title = strings.appearance,
                            subtitle = "${visuals.preset.name} · ${strings.appearanceLabel(settings.appearanceMode)}",
                            onClick = { activePage = SettingsPage.Appearance },
                        )
                    }
                    item(key = "cat_widget_notif") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Widgets,
                            title = strings.widgetsNotif,
                            subtitle = "${settings.widgetStylePreset.label} · ${settings.notifArtStyle.label}${if (settings.lockscreenEnabled) " · Layar Kunci" else ""}",
                            onClick = { activePage = SettingsPage.WidgetAndNotif },
                        )
                    }
                    item(key = "cat_audio") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Equalizer,
                            title = strings.soundEq,
                            subtitle = buildString {
                                append(if (settings.eqEnabled) "EQ ${settings.eqPresetName}" else "Equalizer mati")
                                if (settings.hifiEnhancer) append(" · Hi-Fi")
                                if (settings.crossfadeSec > 0) append(" · Crossfade ${settings.crossfadeSec}d")
                            },
                            onClick = { activePage = SettingsPage.Audio },
                        )
                    }
                    item(key = "cat_playback") {
                        HubCategoryRow(
                            icon = Icons.Rounded.PlayArrow,
                            title = strings.playback,
                            subtitle = buildString {
                                append(if (settings.autoplayRadio) "Putar otomatis aktif" else "Putar otomatis mati")
                                if (settings.sponsorBlockEnabled) append(" · SponsorBlock")
                            },
                            onClick = { activePage = SettingsPage.Playback },
                        )
                    }
                    item(key = "cat_lyrics") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Lyrics,
                            title = strings.lyrics,
                            subtitle = buildString {
                                append(settings.lyricDisplayMode.label)
                                if (settings.showMiniLyricsOnPlayer) append(" · ${strings.miniLyricsLabel}")
                                if (settings.showTranslation) {
                                    append(" · ${TranslationLanguages.shortCode(settings.translationTargetLang)}")
                                }
                            },
                            onClick = { activePage = SettingsPage.Lyrics },
                        )
                    }
                    item(key = "cat_offline") {
                        HubCategoryRow(
                            icon = Icons.Rounded.CloudOff,
                            title = strings.offlineStorage,
                            subtitle = "${downloads.size} lagu · ${"%.1f".format(totalMb)} MB · Cache ${AudioDiskCacheManager.formatQuotaLabel(settings.audioCacheLimitMb)}",
                            onClick = { activePage = SettingsPage.Offline },
                        )
                    }
                    item(key = "cat_health") {
                        HubCategoryRow(
                            icon = Icons.Rounded.MonitorHeart,
                            title = "Kesehatan & memori",
                            subtitle = "RAM ${"%.0f".format(healthSnapshot.heapUsedMb)} MB · Cache ${AppHealthManager.formatBytes(healthSnapshot.totalCacheBytes)}",
                            onClick = { activePage = SettingsPage.Health },
                        )
                    }
                    item(key = "cat_connections") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Forum,
                            title = strings.connections,
                            subtitle = "Discord $discordShort · ${strings.listenTogetherLabel} · ${strings.recognizeSongTitle}",
                            onClick = { activePage = SettingsPage.Connections },
                        )
                    }
                    item(key = "cat_network") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Language,
                            title = strings.languageNetwork,
                            subtitle = "${settings.appLanguage.label} · Proxy $proxyLabel",
                            onClick = { activePage = SettingsPage.LanguageAndNetwork },
                        )
                    }
                    item(key = "cat_about") {
                        HubCategoryRow(
                            icon = Icons.Rounded.Info,
                            title = strings.aboutApp,
                            subtitle = if (updateState.available != null) {
                                "Pembaruan ${updateState.available.tagName} tersedia"
                            } else {
                                "Versi $currentVersion"
                            },
                            highlightSubtitle = updateState.available != null,
                            onClick = { activePage = SettingsPage.About },
                        )
                    }
                }
            }

            SettingsPage.Appearance -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "theme_strip_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tema (${themes.size})", color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Lihat semua",
                                color = visuals.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onOpenThemeGallery)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(previewThemes, key = { it.id }, contentType = { "theme_card" }) { theme ->
                                ThemePresetCard(
                                    preset = theme,
                                    selected = theme.id == settings.themeId,
                                    hasCoverAsset = availableCovers.contains(theme.id),
                                    onClick = { onSelectTheme(theme.id) },
                                    modifier = Modifier.width(136.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FlatDivider()
                    }
                    item(key = "app_mode") {
                        FlatNavRow("Mode tampilan", strings.appearanceLabel(settings.appearanceMode)) {
                            activePicker = ActiveSettingsPicker.AppearanceMode
                        }
                    }
                    item(key = "app_font") {
                        FlatNavRow("Font aplikasi", settings.appFontChoice.label) {
                            activePicker = ActiveSettingsPicker.AppFont
                        }
                    }
                    item(key = "app_logo") {
                        FlatNavRow("Gaya logo", settings.logoStyle.label) {
                            activePicker = ActiveSettingsPicker.LogoStyle
                        }
                    }
                    item(key = "app_banner") {
                        FlatNavRow("Banner beranda", settings.bannerStyle.label) {
                            activePicker = ActiveSettingsPicker.BannerStyle
                        }
                    }
                    item(key = "app_seekbar") {
                        FlatNavRow("Gaya wave seekbar", settings.seekbarStyle.label) {
                            activePicker = ActiveSettingsPicker.SeekbarStyle
                        }
                    }
                    item(key = "app_viz") {
                        FlatNavRow("Visualizer musik", settings.visualizerStyle.label) {
                            activePicker = ActiveSettingsPicker.VisualizerStyle
                        }
                    }
                    item(key = "app_div") { FlatDivider() }
                    item(key = "app_dyn_accent") {
                        FlatSwitchRow("Aksen dinamis album", "Ambil warna utama dari sampul lagu", settings.dynamicAlbumAccent, onSetDynamicAccent)
                    }
                    item(key = "app_backdrop") {
                        FlatSwitchRow("Latar animasi dinamis", "Efek latar bergerak di Now Playing", settings.animatedBackdrop, onSetAnimatedBackdrop)
                    }
                }
            }

            SettingsPage.WidgetAndNotif -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "sec_widget") {
                        SubSectionTitle("Widget layar utama")
                        WidgetStudioSection(
                            settings = settings,
                            currentTrack = currentTrack,
                            onSetStyle = onSetWidgetStylePreset,
                            onSetSurface = onSetWidgetSurfaceMode,
                            onSetCorner = onSetWidgetCornerStyle,
                            onSetShowFavorite = onSetWidgetShowFavorite,
                            onPinWidget = onPinHomeWidget,
                        )
                        Spacer(Modifier.height(18.dp))
                        FlatDivider()
                    }
                    item(key = "sec_notif") {
                        SubSectionTitle("Notifikasi media")
                        FlatNavRow(
                            title = "Sampul & tombol",
                            value = settings.notifArtStyle.label,
                            subtitle = "Kiri: ${settings.notifActionLeft.label} · Kanan: ${settings.notifActionRight.label}",
                        ) {
                            activePicker = ActiveSettingsPicker.Notification
                        }
                        Spacer(Modifier.height(10.dp))
                        FlatDivider()
                    }
                    item(key = "sec_lockscreen") {
                        SubSectionTitle(strings.lockscreenTitle)
                        FlatNavRow(
                            title = "Pemutar Layar Kunci",
                            value = if (settings.lockscreenEnabled) "Aktif" else "Mati",
                            subtitle = "${settings.lockscreenStyle.label} · Lirik: ${settings.lockscreenLyricMode.label}",
                        ) {
                            activePicker = ActiveSettingsPicker.Lockscreen
                        }
                        Spacer(Modifier.height(10.dp))
                        FlatDivider()
                    }
                    item(key = "sec_dynamic_island") {
                        val needsOverlay = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M &&
                            !android.provider.Settings.canDrawOverlays(context)
                        SubSectionTitle("Dynamic Island")
                        FlatSwitchRow(
                            title = "Aktifkan Dynamic Island",
                            subtitle = "Pil bergaya iPhone di sekitar kamera depan. Ketuk untuk kontrol penuh, geser kiri/kanan untuk ganti lagu.",
                            checked = settings.dynamicIslandLyricsEnabled,
                            onCheckedChange = onSetDynamicIslandLyrics,
                        )
                        if (settings.dynamicIslandLyricsEnabled && needsOverlay) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(visuals.accent.copy(alpha = 0.12f))
                                    .border(0.8.dp, visuals.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}"),
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Izinkan 'Tampil di atas aplikasi lain' agar Dynamic Island tampil di semua layar",
                                    color = visuals.text,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Izinkan", color = visuals.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        DynamicIslandStudioSection(
                            settings = settings,
                            currentTrack = currentTrack,
                            onSetStyle = onSetDynamicIslandStyle,
                            onSetSurface = onSetDynamicIslandSurface,
                            onSetSize = onSetDynamicIslandSize,
                            onSetCameraMode = onSetDynamicIslandCameraMode,
                            onSetCutoutGapDp = onSetDynamicIslandCutoutGapDp,
                            onSetCompactHeightDp = onSetDynamicIslandCompactHeightDp,
                            onAutoCalibrateCutout = onAutoCalibrateDynamicIslandCutout,
                            onSetShowWaveform = onSetDynamicIslandShowWaveform,
                            onSetHideInApp = onSetDynamicIslandHideInApp,
                            onSetHideWhenPaused = onSetDynamicIslandHideWhenPaused,
                            onSetOffset = onSetDynamicIslandOffset,
                        )
                    }
                }
            }

            SettingsPage.Audio -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "aud_eq") {
                        FlatNavRow(
                            title = "10-Band Equalizer",
                            value = if (settings.eqEnabled) settings.eqPresetName else "Mati",
                            subtitle = "Output aktif: ${activeAudioDevice.name} · Kurva frekuensi & fader vertikal",
                        ) {
                            activePicker = ActiveSettingsPicker.Equalizer
                        }
                    }
                    item(key = "aud_bt_auto_eq") {
                        FlatSwitchRow(
                            title = "Profil EQ otomatis per perangkat Bluetooth",
                            subtitle = "Simpan preset EQ berbeda untuk TWS, audio mobil, dan speaker HP — berganti otomatis saat tersambung",
                            checked = settings.btAutoEqEnabled,
                            onCheckedChange = onSetBtAutoEqEnabled,
                        )
                    }
                    if (savedBtEqProfiles.isNotEmpty()) {
                        item(key = "aud_bt_profiles") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "Profil perangkat tersimpan (${savedBtEqProfiles.size})",
                                    color = visuals.textDim,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                savedBtEqProfiles.forEach { prof ->
                                    val isCurrent = prof.deviceKey == activeAudioDevice.key
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isCurrent) visuals.accent.copy(alpha = 0.12f) else visuals.text.copy(alpha = 0.045f))
                                            .border(
                                                0.7.dp,
                                                if (isCurrent) visuals.accent.copy(alpha = 0.40f) else visuals.text.copy(alpha = 0.08f),
                                                RoundedCornerShape(12.dp),
                                            )
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isCurrent) "${prof.deviceName} · Aktif" else prof.deviceName,
                                                color = if (isCurrent) visuals.accent else visuals.text,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = if (prof.enabled) "EQ: ${prof.presetName}" else "EQ nonaktif",
                                                color = visuals.textDim,
                                                fontSize = 11.sp,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteBtEqProfile(prof.deviceKey) },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, "Hapus profil", tint = visuals.textDim, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "aud_hifi") {
                        FlatSwitchRow(
                            "Studio Hi-Fi Enhancer",
                            "DSP kejernihan 48kHz + soft-limiter anti-distorsi",
                            settings.hifiEnhancer,
                            onSetHifiEnhancer,
                        )
                    }
                    item(key = "aud_crossfade") {
                        FlatSliderRow(
                            label = "Crossfade dual-player halus",
                            valueText = if (settings.crossfadeSec == 0) "Mati" else "${settings.crossfadeSec} detik",
                            value = settings.crossfadeSec.toFloat(),
                            range = 0f..12f,
                            steps = 11,
                            onValueChange = { onSetCrossfadeSec(it.toInt()) },
                        )
                    }
                    item(key = "aud_ducking") {
                        FlatSwitchRow(
                            "Audio Focus Ducking halus",
                            "Turunkan & naikkan volume secara mulus saat navigasi Maps atau notifikasi berbunyi",
                            settings.smoothAudioDucking,
                            onSetSmoothAudioDucking,
                        )
                    }
                    item(key = "aud_auto_resume") {
                        FlatSwitchRow(
                            "Lanjutkan otomatis setelah telpon & video",
                            "Musik otomatis lanjut halus begitu telpon, voice note, atau video WhatsApp/Reels/YouTube selesai",
                            settings.autoResumeAfterMedia,
                            onSetAutoResumeAfterMedia,
                        )
                    }
                    item(key = "aud_div") { FlatDivider() }
                    item(key = "aud_mono") {
                        FlatSwitchRow(
                            "Audio Mono",
                            "Gabungkan kanal kiri & kanan — cocok saat memakai satu earbud saja",
                            settings.monoAudio,
                            onSetMonoAudio,
                        )
                    }
                    item(key = "aud_balance") {
                        val balPct = kotlin.math.round(settings.audioBalance * 100f).toInt()
                        val balLabel = when {
                            balPct == 0 -> "Tengah"
                            balPct < 0 -> "Kiri ${-balPct}%"
                            else -> "Kanan $balPct%"
                        }
                        FlatSliderRow(
                            label = "Keseimbangan kiri / kanan",
                            valueText = balLabel,
                            value = settings.audioBalance,
                            range = -1f..1f,
                            steps = 19,
                            onValueChange = onSetAudioBalance,
                        )
                    }
                    item(key = "aud_div2") { FlatDivider() }
                    item(key = "aud_adaptive_quality") {
                        val activeTier = if (isNetworkMetered) settings.cellularAudioQuality else settings.wifiAudioQuality
                        val netLabel = if (isNetworkMetered) "Data Seluler (4G/5G)" else "Wi-Fi"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Kualitas streaming adaptif", color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "Aktif sekarang: $netLabel · ${activeTier.label}",
                                    color = visuals.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Saat tersambung Wi-Fi", color = visuals.textDim, fontSize = 12.5.sp)
                                DMusicSegmentedBar(
                                    options = com.dmusic.app.core.vault.AudioQualityTier.entries,
                                    selected = settings.wifiAudioQuality,
                                    labelOf = { it.shortLabel },
                                    onSelect = onSetWifiAudioQuality,
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Saat pakai Data Seluler (4G/5G)", color = visuals.textDim, fontSize = 12.5.sp)
                                DMusicSegmentedBar(
                                    options = com.dmusic.app.core.vault.AudioQualityTier.entries,
                                    selected = settings.cellularAudioQuality,
                                    labelOf = { it.shortLabel },
                                    onSelect = onSetCellularAudioQuality,
                                )
                                Text(
                                    settings.cellularAudioQuality.subtitle,
                                    color = visuals.textFaint,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }
                    item(key = "aud_hq") {
                        FlatSwitchRow("Prioritas 256 kbps Premium", "Audio bitrate tinggi untuk akun YouTube Premium saat tier 256k+", settings.highQualityPremium, onSetHighQuality)
                    }
                    item(key = "aud_norm") {
                        FlatSwitchRow("Normalisasi volume", "Setarakan kenyaringan ke -14 LUFS", settings.volumeNormalization, onSetNormalization)
                    }
                    item(key = "aud_silence") {
                        FlatSwitchRow("Lewati keheningan", "Potong jeda sunyi otomatis di awal dan akhir lagu", settings.skipSilence, onSetSkipSilence)
                    }
                }
            }

            SettingsPage.Playback -> {
                val pm = remember(context) { context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager }
                var isBatteryUnrestricted by remember {
                    mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true)
                }
                val lifeOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                androidx.compose.runtime.DisposableEffect(lifeOwner) {
                    val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
                        if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                            isBatteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                        }
                    }
                    lifeOwner.lifecycle.addObserver(obs)
                    onDispose { lifeOwner.lifecycle.removeObserver(obs) }
                }
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "pb_battery") {
                        FlatNavRow(
                            title = "Bebas penghemat baterai",
                            value = if (isBatteryUnrestricted) "Aktif" else "Atur sekarang",
                            subtitle = if (isBatteryUnrestricted) {
                                "D'Music bebas dari pembatasan tidur latar belakang (aman saat layar mati & menyetir)"
                            } else {
                                "Sangat disarankan di HP Samsung agar musik tidak pernah berhenti atau tertutup saat layar terkunci"
                            },
                        ) {
                            runCatching {
                                @Suppress("BatteryLife")
                                val reqIntent = Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(reqIntent)
                            }.onFailure {
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        }
                    }
                    item(key = "pb_car_mode") {
                        FlatNavRow(
                            title = "Mode Berkendara (Car Mode)",
                            value = "Buka",
                            subtitle = "Tombol ekstra besar berkontras tinggi + kontrol gestur geser tanpa melihat layar",
                        ) {
                            onOpenCarMode()
                        }
                    }
                    item(key = "pb_div_top") { FlatDivider() }
                    item(key = "pb_stop") {
                        FlatSwitchRow("Berhenti saat aplikasi ditutup", "Hentikan musik & notifikasi saat aplikasi di-swipe tutup", settings.stopOnAppClose, onSetStopOnAppClose)
                    }
                    item(key = "pb_auto") {
                        FlatSwitchRow("Autoplay radio", "Tambahkan lagu serupa secara otomatis saat antrean habis", settings.autoplayRadio, onSetAutoplayRadio)
                    }
                    item(key = "pb_studio") {
                        FlatSwitchRow("Audio studio otomatis", "Utamakan audio studio resmi saat memutar lagu dari video musik", settings.preferStudioAudio, onSetPreferStudioAudio)
                    }
                    item(key = "pb_div") { FlatDivider() }
                    item(key = "pb_heatmap") {
                        FlatSwitchRow("Heatmap seekbar", "Tampilkan grafik bagian paling sering diputar di atas seekbar", settings.showSeekbarHeatmap, onSetShowSeekbarHeatmap)
                    }
                    item(key = "pb_sb") {
                        FlatSwitchRow("SponsorBlock", "Lewati intro non-musik & segmen sponsor otomatis", settings.sponsorBlockEnabled, onSetSponsorBlock)
                    }
                    item(key = "pb_explicit") {
                        FlatSwitchRow("Sembunyikan lagu eksplisit", "Filter lagu bertanda Explicit di Beranda", settings.hideExplicit, onSetHideExplicit)
                    }
                    item(key = "pb_screen") {
                        FlatSwitchRow(
                            "Layar tetap menyala saat lirik",
                            "Layar tetap menyala hanya saat membuka lirik atau video; halaman lain mengikuti waktu tidur sistem",
                            settings.keepScreenOn,
                            onSetKeepScreenOn,
                        )
                    }
                }
            }

            SettingsPage.Lyrics -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "lyr_mode") {
                        FlatNavRow("Model tampilan lirik", settings.lyricDisplayMode.label) {
                            activePicker = ActiveSettingsPicker.LyricMode
                        }
                    }
                    item(key = "lyr_font") {
                        FlatNavRow("Font lirik", settings.lyricFontChoice.label) {
                            activePicker = ActiveSettingsPicker.LyricFont
                        }
                    }
                    item(key = "lyr_weight") {
                        FlatNavRow("Ketebalan lirik", settings.lyricWeightChoice.label) {
                            activePicker = ActiveSettingsPicker.LyricWeight
                        }
                    }
                    item(key = "lyr_align") {
                        FlatNavRow("Perataan lirik", settings.lyricAlignChoice.label) {
                            activePicker = ActiveSettingsPicker.LyricAlign
                        }
                    }
                    item(key = "lyr_scale") {
                        FlatSliderRow(
                            label = "Ukuran teks lirik",
                            valueText = "${(settings.lyricFontScale * 100).toInt()}%",
                            value = settings.lyricFontScale,
                            range = 0.75f..1.45f,
                            onValueChange = onSetLyricFontScale,
                        )
                    }
                    item(key = "lyr_offset") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Geser waktu lirik", color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Normal)
                                Text(
                                    text = if (settings.lyricOffsetMs == 0) "Tepat (0 ms)" else "%+d ms".format(settings.lyricOffsetMs),
                                    color = visuals.textDim,
                                    fontSize = 13.sp,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(-250 to "-0.25s", 0 to "0", 250 to "+0.25s").forEach { (delta, lbl) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(visuals.text.copy(alpha = 0.07f))
                                            .clickable { onSetLyricOffsetMs(if (delta == 0) 0 else settings.lyricOffsetMs + delta) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(lbl, color = visuals.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                    item(key = "lyr_div") { FlatDivider() }
                    item(key = "lyr_roman") {
                        FlatSwitchRow("Romanisasi (Romaji / Pinyin / KR)", "Tampilkan bacaan latin di bawah lirik", settings.showRomanization, onSetShowRomanization)
                    }
                    item(key = "lyr_kroman") {
                        FlatSwitchRow("Karaoke wave di Romanji", "Animasi sapuan sinkron pada teks Romanji", settings.karaokeRomanization, onSetKaraokeRomanization)
                    }
                    item(key = "lyr_trans") {
                        FlatSwitchRow("Terjemahan otomatis", "Terjemahkan lirik bahasa asing per baris", settings.showTranslation, onSetShowTranslation)
                    }
                    item(key = "lyr_lang") {
                        FlatNavRow("Bahasa terjemahan", TranslationLanguages.shortCode(settings.translationTargetLang)) {
                            activePicker = ActiveSettingsPicker.TranslationLang
                        }
                    }
                    item(key = "lyr_mini_div") { FlatDivider() }
                    item(key = "lyr_mini_toggle") {
                        FlatSwitchRow(
                            "Lirik karaoke transparan di pemutar",
                            "Angkat sampul album sedikit & tampilkan lirik mengalir per huruf tanpa kotak",
                            settings.showMiniLyricsOnPlayer,
                            onSetShowMiniLyricsOnPlayer,
                        )
                    }
                    if (settings.showMiniLyricsOnPlayer) {
                        item(key = "lyr_mini_size") {
                            FlatSliderRow(
                                label = "Ukuran teks Lirik Mini",
                                valueText = "${settings.miniLyricsFontSp} sp",
                                value = settings.miniLyricsFontSp.toFloat(),
                                range = 14f..28f,
                                onValueChange = { onSetMiniLyricsFontSp(kotlin.math.round(it).toInt()) },
                            )
                        }
                        item(key = "lyr_mini_orig") {
                            FlatSwitchRow(
                                "Tampilkan lirik asli (Lirik Mini)",
                                "Baris teks asli lagu di bawah sampul",
                                settings.miniLyricsShowOriginal,
                            ) { onSetMiniLyricsOptions(it, settings.miniLyricsShowRomanization, settings.miniLyricsShowTranslation) }
                        }
                        item(key = "lyr_mini_roman") {
                            FlatSwitchRow(
                                "Tampilkan romanisasi (Lirik Mini)",
                                "Teks romaji / latin di bawah sampul",
                                settings.miniLyricsShowRomanization,
                            ) { onSetMiniLyricsOptions(settings.miniLyricsShowOriginal, it, settings.miniLyricsShowTranslation) }
                        }
                        item(key = "lyr_mini_trans") {
                            FlatSwitchRow(
                                "Tampilkan terjemahan (Lirik Mini)",
                                "Arti lirik di bawah sampul album",
                                settings.miniLyricsShowTranslation,
                            ) { onSetMiniLyricsOptions(settings.miniLyricsShowOriginal, settings.miniLyricsShowRomanization, it) }
                        }
                    }
                }
            }

            SettingsPage.Offline -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "off_mode") {
                        FlatSwitchRow("Mode offline", "Putar lagu & lirik lokal tanpa internet", settings.offlineMode, onSetOfflineMode)
                    }
                    item(key = "off_wifi_only") {
                        FlatSwitchRow(
                            "Hanya unduh lewat Wi-Fi",
                            "Jeda otomatis unduhan saat memakai 4G/5G dan lanjutkan begitu tersambung Wi-Fi",
                            settings.downloadWifiOnly,
                            onSetDownloadWifiOnly,
                        )
                    }
                    item(key = "off_opus") {
                        FlatSwitchRow("Unduh format .opus", "Mati = .m4a (AAC), Aktif = .opus lebih hemat ruang", settings.downloadOpus, onSetDownloadOpus)
                    }
                    item(key = "off_folder") {
                        FlatNavRow("Folder hasil unduhan", settings.downloadFolderLabel) {
                            onPickDownloadFolder()
                        }
                        if (settings.downloadFolderUri.isNotBlank()) {
                            Text(
                                text = "Kembalikan ke Music/D'Music",
                                color = visuals.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .padding(horizontal = 20.dp, vertical = 4.dp)
                                    .clickable(onClick = onResetDownloadFolder),
                            )
                        }
                    }
                    item(key = "off_div_local") { FlatDivider() }
                    item(key = "off_local_toggle") {
                        FlatSwitchRow(
                            "Musik lokal di luar D'Music",
                            "Aktifkan untuk memutar berkas audio dari penyimpanan HP di luar unduhan D'Music",
                            settings.localMusicEnabled,
                            onSetLocalMusicEnabled,
                        )
                    }
                    if (settings.localMusicEnabled) {
                        item(key = "off_local_folders") {
                            FlatNavRow(
                                title = "Folder musik eksternal",
                                value = if (settings.localMusicFolders.isEmpty()) "Otomatis" else "${settings.localMusicFolders.size} folder",
                                subtitle = "Pilih folder khusus agar voice note WhatsApp tidak ikut terbaca",
                            ) {
                                onOpenLocalFolderPicker()
                            }
                        }
                    }
                    item(key = "off_div") { FlatDivider() }
                    item(key = "off_audio_cache") {
                        FlatNavRow(
                            title = "Cache audio disk (SimpleCache)",
                            value = AudioDiskCacheManager.formatQuotaLabel(settings.audioCacheLimitMb),
                            subtitle = "Lagu yang baru diputar disimpan otomatis agar terbuka 0ms & hemat data (${AppHealthManager.formatBytes(healthSnapshot.audioCacheUsedBytes)} terpakai)",
                        ) {
                            activePicker = ActiveSettingsPicker.AudioCacheQuota
                        }
                    }
                    item(key = "off_health_jump") {
                        FlatNavRow(
                            title = "Diagnostik memori & bersihkan cache",
                            value = AppHealthManager.formatBytes(healthSnapshot.totalCacheBytes),
                            subtitle = "Pantau RAM, cache sampul, lirik & jaringan OkHttp secara real-time",
                        ) {
                            activePage = SettingsPage.Health
                        }
                    }
                    item(key = "off_usage") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("Penyimpanan musik offline", color = visuals.text, fontSize = 15.sp)
                            Text(
                                "${downloads.size} lagu · ${"%.1f".format(totalMb)} MB di ${settings.downloadFolderLabel}",
                                color = visuals.textDim,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    item(key = "off_backup_div") { FlatDivider() }
                    item(key = "off_backup_hdr") { SubSectionTitle("Cadangkan & pulihkan") }
                    item(key = "off_export_json") {
                        FlatNavRow(
                            title = "Ekspor cadangan (.json)",
                            value = "Ekspor",
                            subtitle = "Simpan tema, EQ, profil Bluetooth, riwayat putar, offset lirik & playlist lokal ke satu berkas .json",
                        ) {
                            onExportBackup()
                        }
                    }
                    item(key = "off_import_json") {
                        FlatNavRow(
                            title = "Pulihkan dari cadangan (.json)",
                            value = "Impor",
                            subtitle = "Kembalikan seluruh setelan dan riwayat saat ganti HP atau pasang ulang aplikasi",
                        ) {
                            onImportBackup()
                        }
                    }
                    item(key = "off_clear") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onClearHistory)
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Hapus riwayat & statistik putar", color = visuals.danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            SettingsPage.Health -> {
                val tnumStyle = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "hlth_ram_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Memory, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                                    Text("Memori JVM (RAM)", color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "${"%.1f".format(healthSnapshot.heapUsedMb)} / ${"%.0f".format(healthSnapshot.heapMaxMb)} MB",
                                        color = visuals.textDim,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = tnumStyle,
                                    )
                                    IconButton(onClick = onRefreshHealth, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Refresh, "Segarkan", tint = visuals.textDim, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { healthSnapshot.heapUsageRatio.coerceIn(0.03f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                color = if (healthSnapshot.heapUsageRatio > 0.80f) visuals.danger else visuals.accent,
                                trackColor = visuals.text.copy(alpha = 0.10f),
                            )
                            Text(
                                text = "Auto-Recovery: ${healthSnapshot.autoRecoveryCount}× · ${healthSnapshot.lastRecoveryNote}",
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            DMusicPrimaryButton(
                                text = "Optimalkan Memori & Jaringan Sekarang",
                                icon = Icons.Rounded.CleaningServices,
                                onClick = onOptimizeHealthNow,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        FlatDivider()
                    }

                    item(key = "hlth_cache_hdr") { SubSectionTitle("Rincian cache terkelola") }

                    item(key = "hlth_audio_cache") {
                        HealthCacheRow(
                            title = "Cache Audio Disk (SimpleCache)",
                            detail = "${AppHealthManager.formatBytes(healthSnapshot.audioCacheUsedBytes)} / ${AudioDiskCacheManager.formatQuotaLabel(settings.audioCacheLimitMb)} · ${healthSnapshot.audioCacheTrackCount} berkas",
                            actionLabel = "Bersihkan",
                            onAction = onClearAudioCache,
                            onRowClick = { activePicker = ActiveSettingsPicker.AudioCacheQuota },
                        )
                    }
                    item(key = "hlth_image_cache") {
                        HealthCacheRow(
                            title = "Cache Sampul Album (Coil 3)",
                            detail = "${AppHealthManager.formatBytes(healthSnapshot.imageCacheBytes)} / 128 MB",
                            actionLabel = "Bersihkan",
                            onAction = onClearImageCache,
                        )
                    }
                    item(key = "hlth_lyrics_cache") {
                        HealthCacheRow(
                            title = "Cache Lirik & Terjemahan",
                            detail = AppHealthManager.formatBytes(healthSnapshot.lyricsCacheBytes),
                            actionLabel = "Bersihkan",
                            onAction = onClearLyricsCache,
                        )
                    }
                    item(key = "hlth_okhttp_cache") {
                        HealthCacheRow(
                            title = "Cache Jaringan OkHttp (32 MB)",
                            detail = "${AppHealthManager.formatBytes(healthSnapshot.okhttpCacheBytes)} · ${healthSnapshot.activeConnections} soket (${healthSnapshot.idleConnections} idle) · ${healthSnapshot.dnsCachedHosts} DNS",
                            actionLabel = "Bersihkan",
                            onAction = onClearOkHttpCache,
                        )
                    }

                    item(key = "hlth_perm_div") { FlatDivider() }
                    item(key = "hlth_perm_hdr") { SubSectionTitle("Kesehatan latar belakang & Android Auto") }

                    item(key = "hlth_perm_battery") {
                        HealthStatusRow(
                            title = "Bebas penghemat baterai",
                            ok = healthSnapshot.batteryUnrestricted,
                            okText = "Bebas",
                            warnText = "Atur sekarang",
                            subtitle = if (healthSnapshot.batteryUnrestricted) "Aman saat layar mati, menyetir & Android Auto" else "Ketuk agar OS tidak menutup pemutar musik saat sleep",
                            onClick = {
                                runCatching {
                                    @Suppress("BatteryLife")
                                    context.startActivity(
                                        Intent(
                                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                        )
                    }
                    item(key = "hlth_perm_overlay") {
                        HealthStatusRow(
                            title = "Izin Overlay (Dynamic Island)",
                            ok = healthSnapshot.overlayGranted,
                            okText = "Diizinkan",
                            warnText = "Belum",
                            subtitle = "Diperlukan untuk menampilkan pil lirik Dynamic Island di atas aplikasi lain",
                            onClick = {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}"),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                        )
                    }
                    item(key = "hlth_perm_notif") {
                        HealthStatusRow(
                            title = "Notifikasi media & kontrol layar kunci",
                            ok = healthSnapshot.notificationsGranted,
                            okText = "Aktif",
                            warnText = "Periksa",
                            subtitle = "Menjaga layanan foreground MediaLibraryService & Android Auto tetap stabil",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                        )
                    }
                }
            }

            SettingsPage.Connections -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "con_discord") {
                        FlatNavRow(
                            title = "Discord Rich Presence",
                            value = discordShort,
                            subtitle = discordState.statusMessage,
                        ) {
                            activePicker = ActiveSettingsPicker.DiscordRpc
                        }
                    }
                    item(key = "con_jam") {
                        FlatNavRow(
                            title = "Listen Together (Jam)",
                            value = if (jamState.connected) "Room ${jamState.roomCode}" else "Tidak aktif",
                            subtitle = "Dengarkan musik bareng teman secara sinkron",
                        ) {
                            activePicker = ActiveSettingsPicker.Jam
                        }
                    }
                    item(key = "con_scrobble") {
                        FlatNavRow(
                            title = "ListenBrainz & Last.fm",
                            value = if (settings.listenBrainzToken.isNotBlank() || settings.lastFmSessionKey.isNotBlank()) "Terhubung" else "Atur",
                            subtitle = "Catat riwayat dengar otomatis ke profil scrobble",
                        ) {
                            activePicker = ActiveSettingsPicker.Scrobble
                        }
                    }
                    item(key = "con_div") { FlatDivider() }
                    item(key = "con_spotify") {
                        FlatNavRow(
                            title = "Transfer dari Spotify",
                            value = "Impor",
                            subtitle = "Pindahkan playlist atau tautan lagu Spotify",
                        ) {
                            onOpenSpotifyTransfer()
                        }
                    }
                    item(key = "con_shazam") {
                        FlatNavRow(
                            title = "Kenali lagu (Mikrofon)",
                            value = "Shazam",
                            subtitle = "Cari judul lagu dari suara di sekitar",
                        ) {
                            onOpenSongRecognition()
                        }
                    }
                }
            }

            SettingsPage.LanguageAndNetwork -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "net_lang") {
                        FlatNavRow("Bahasa aplikasi", settings.appLanguage.label) {
                            activePicker = ActiveSettingsPicker.AppLanguage
                        }
                    }
                    item(key = "net_div") { FlatDivider() }
                    item(key = "net_proxy") {
                        FlatNavRow("Proxy jaringan", proxyLabel, subtitle = "Atur proxy HTTP/SOCKS untuk jaringan terbatas") {
                            onOpenProxySettings()
                        }
                    }
                    item(key = "net_hls") {
                        FlatSwitchRow(
                            "Backup Stream (HLS / VPN)",
                            "Gunakan segmen HLS jika jaringan membatasi stream progresif",
                            settings.backupStreamHls,
                            onSetBackupStreamHls,
                        )
                    }
                }
            }

            SettingsPage.About -> {
                SettingsSubPageScaffold(
                    title = page.title,
                    onBack = { activePage = SettingsPage.Root },
                ) {
                    item(key = "abt_brand") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AppBrandLogo(style = settings.logoStyle, size = 44.dp, accent = visuals.accent)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("D'Music", color = visuals.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Text("Versi $currentVersion · GPL-3.0", color = visuals.textDim, fontSize = 13.sp)
                            }
                        }
                        FlatDivider()
                    }
                    item(key = "abt_autocheck") {
                        FlatSwitchRow(
                            "Periksa pembaruan otomatis",
                            "Cek rilis terbaru dari GitHub saat aplikasi dibuka",
                            settings.autoCheckUpdates,
                            onSetAutoCheckUpdates,
                        )
                    }
                    item(key = "abt_check") {
                        FlatNavRow(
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
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).height(3.dp).clip(CircleShape),
                                color = visuals.accent,
                                trackColor = visuals.text.copy(alpha = 0.12f),
                            )
                        }
                        if (!updateState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = updateState.statusMessage,
                                color = visuals.textDim,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item(key = "abt_div") { FlatDivider() }
                    item(key = "abt_changelog") {
                        FlatNavRow("Ringkasan pembaruan lokal", "Changelog") {
                            activePicker = ActiveSettingsPicker.Changelog
                        }
                    }
                    item(key = "abt_github") {
                        FlatNavRow("Catatan rilis di GitHub", "github.com") {
                            openUrl(updateState.latestKnown?.htmlUrl ?: AppUpdater.RELEASES_PAGE)
                        }
                    }
                    item(key = "abt_saweria") {
                        FlatNavRow("Dukung developer", "saweria.co/danzyyy19") {
                            openUrl("https://saweria.co/danzyyy19")
                        }
                    }
                    item(key = "abt_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Copyright © 2026 danzyyy", color = visuals.textFaint, fontSize = 12.sp)
                            Text(
                                "Klien open-source independen. Tidak berafiliasi dengan Google LLC atau YouTube.",
                                color = visuals.textFaint,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    // Focused Modal Pickers
    when (activePicker) {
        ActiveSettingsPicker.AppearanceMode -> SingleChoicePickerDialog(
            title = "Mode tampilan",
            options = ThemeAppearanceMode.entries,
            selected = settings.appearanceMode,
            labelOf = { strings.appearanceLabel(it) },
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
            title = "Font aplikasi",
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
            subtitleOf = { strings.lyricModeSubtitle(it) },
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
        ActiveSettingsPicker.AudioCacheQuota -> SingleChoicePickerDialog(
            title = "Batas cache audio disk",
            options = AudioDiskCacheManager.QUOTA_PRESETS_MB,
            selected = settings.audioCacheLimitMb,
            labelOf = { AudioDiskCacheManager.formatQuotaLabel(it) },
            subtitleOf = { mb ->
                when (mb) {
                    0 -> "Streaming langsung tanpa menyimpan cache sementara"
                    100 -> "Hemat ruang (~20 lagu terbaru)"
                    250 -> "Rekomendasi (~50 lagu terbaru)"
                    500 -> "Cukup besar (~100 lagu terbaru)"
                    1024 -> "Besar (~200 lagu, instan saat diputar ulang)"
                    else -> "Maksimal (~400 lagu tersimpan di cache LRU)"
                }
            },
            onSelect = { onSetAudioCacheLimitMb(it); activePicker = null },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Equalizer -> com.dmusic.app.feature.player.EqualizerDialog(
            enabled = settings.eqEnabled,
            presetName = settings.eqPresetName,
            bands = settings.eqBandsDb,
            activeAudioDevice = activeAudioDevice,
            btAutoEqEnabled = settings.btAutoEqEnabled,
            hasSavedDeviceProfile = savedBtEqProfiles.any { it.deviceKey == activeAudioDevice.key },
            onToggleEnabled = onSetEqEnabled,
            onPreviewBands = onPreviewEqBands,
            onUpdateBands = onSetEqBands,
            onToggleBtAutoEq = onSetBtAutoEqEnabled,
            onSaveProfileForDevice = onSaveEqProfileForDevice,
            onDeleteProfileForDevice = { onDeleteBtEqProfile(activeAudioDevice.key) },
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.DiscordRpc -> DiscordRpcSettingsDialog(
            state = discordState,
            settings = settings,
            currentTrack = currentTrack,
            onSaveSettings = onSetDiscordRpc,
            onOpenDiscordLogin = { forceFresh ->
                discordLoginClearSession = forceFresh
                activePicker = ActiveSettingsPicker.DiscordLogin
            },
            onSaveToken = onSaveDiscordToken,
            onClearToken = onClearDiscordToken,
            onReconnect = onReconnectDiscordRpc,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.DiscordLogin -> DiscordLoginWebViewDialog(
            clearSession = discordLoginClearSession,
            onVerifyToken = onVerifyDiscordToken,
            onTokenCaptured = { tok ->
                onSaveDiscordToken(tok)
                activePicker = ActiveSettingsPicker.DiscordRpc
            },
            onDismiss = { activePicker = ActiveSettingsPicker.DiscordRpc },
        )
        ActiveSettingsPicker.Jam -> JamSettingsDialog(
            jamState = jamState,
            defaultName = session?.accountName ?: "Pendengar D'Music",
            serverUrl = settings.jamServerUrl,
            onCreateJam = onCreateJam,
            onJoinJam = onJoinJam,
            onLeaveJam = onLeaveJam,
            onEndJam = onEndJam,
            onSetPermissions = onSetJamPermissions,
            onStartKaraoke = {
                activePicker = null
                onStartJamKaraoke()
            },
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
            currentTrack = currentTrack,
            onSetArtStyle = onSetNotifArtStyle,
            onSetActionLeft = onSetNotifActionLeft,
            onSetActionRight = onSetNotifActionRight,
            onSetSubtitleMode = onSetNotifSubtitleMode,
            onDismiss = { activePicker = null },
        )
        ActiveSettingsPicker.Lockscreen -> LockScreenCustomizerDialog(
            settings = settings,
            onSetEnabled = onSetLockscreenEnabled,
            onSetStyle = onSetLockscreenStyle,
            onSetClockStyle = onSetLockscreenClockStyle,
            onSetLyricMode = onSetLockscreenLyricMode,
            onSetLyricExtras = onSetLockscreenLyricExtras,
            onPreview = {
                activePicker = null
                onPreviewLockscreen()
            },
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

// ------------------------------------------------------------------ Pure Native Borderless Settings Primitives

@Composable
private fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = visuals.text, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = title,
                color = visuals.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FlatDivider()
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 108.dp),
            content = content,
        )
    }
}

@Composable
private fun HubCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlightSubtitle: Boolean = false,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.CenterStart) {
            Icon(icon, null, tint = visuals.textDim, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = visuals.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = if (highlightSubtitle) visuals.accent else visuals.textDim,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            null,
            tint = visuals.textFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SubSectionTitle(text: String) {
    val visuals = LocalAppVisuals.current
    Text(
        text = text,
        color = visuals.textDim,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp),
    )
}

@Composable
private fun FlatDivider() {
    val visuals = LocalAppVisuals.current
    HorizontalDivider(
        thickness = 0.5.dp,
        color = visuals.text.copy(alpha = 0.08f),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun FlatNavRow(
    title: String,
    value: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = visuals.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = visuals.textDim,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = visuals.textDim,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 144.dp),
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
private fun HealthCacheRow(
    title: String,
    detail: String,
    actionLabel: String,
    onAction: () -> Unit,
    onRowClick: (() -> Unit)? = null,
) {
    val visuals = LocalAppVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onRowClick != null) Modifier.clickable(onClick = onRowClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            Text(
                text = detail,
                color = visuals.textDim,
                fontSize = 12.sp,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = actionLabel,
            color = visuals.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(visuals.accent.copy(alpha = 0.10f))
                .clickable(onClick = onAction)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun HealthStatusRow(
    title: String,
    ok: Boolean,
    okText: String,
    warnText: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val badgeColor = if (ok) {
        if (visuals.isLight) Color(0xFF15803D) else Color(0xFF34D399)
    } else {
        if (visuals.isLight) Color(0xFFB45309) else Color(0xFFFBBF24)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            Text(subtitle, color = visuals.textDim, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (ok) okText else warnText,
            color = badgeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun FlatSwitchRow(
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            Text(subtitle, color = visuals.textDim, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(16.dp))
        DMusicToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun FlatSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var localValue by remember(value) { mutableStateOf(value) }
    val liveDisplay = remember(localValue, value, valueText) {
        if (kotlin.math.abs(localValue - value) < 0.001f) {
            valueText
        } else if (valueText.endsWith("sp")) {
            "${kotlin.math.round(localValue).toInt()} sp"
        } else if (valueText == "Tengah" || valueText.startsWith("Kiri ") || valueText.startsWith("Kanan ")) {
            val pct = kotlin.math.round(localValue * 100f).toInt()
            when {
                pct == 0 -> "Tengah"
                pct < 0 -> "Kiri ${-pct}%"
                else -> "Kanan $pct%"
            }
        } else if (valueText.endsWith("%")) {
            "${(localValue * 100).toInt()}%"
        } else if (valueText.contains("detik") || valueText == "Mati") {
            val sec = kotlin.math.round(localValue).toInt()
            if (sec <= 0) "Mati" else "$sec detik"
        } else valueText
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = visuals.text, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            Text(liveDisplay, color = visuals.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(6.dp))
        DMusicSlider(
            value = localValue,
            range = range,
            steps = steps,
            onValueChange = { localValue = it },
            onValueChangeFinished = { onValueChange(localValue) },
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
    onOpenDiscordLogin: (Boolean) -> Unit,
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DialogHeader("Discord Rich Presence", onDismiss)

                // Calm semantic status card (adapts cleanly to Light and Dark mode)
                val statusDotColor = when {
                    state.connected -> if (visuals.isLight) Color(0xFF15803D) else Color(0xFF34D399)
                    state.connecting -> if (visuals.isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
                    state.authInvalid -> visuals.danger
                    else -> visuals.textFaint
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                state.connected -> if (visuals.isLight) Color(0xFFE7F6EE) else Color(0xFF132A20)
                                state.authInvalid -> if (visuals.isLight) Color(0xFFFDECEE) else Color(0xFF2E171B)
                                else -> visuals.text.copy(alpha = 0.05f)
                            },
                        )
                        .border(
                            0.8.dp,
                            when {
                                state.connected -> (if (visuals.isLight) Color(0xFF15803D) else Color(0xFF34D399)).copy(alpha = 0.28f)
                                state.authInvalid -> visuals.danger.copy(alpha = 0.30f)
                                else -> visuals.text.copy(alpha = 0.08f)
                            },
                            RoundedCornerShape(14.dp),
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = state.statusMessage,
                            color = when {
                                state.connected -> if (visuals.isLight) Color(0xFF14532D) else Color(0xFFA7F3D0)
                                state.authInvalid -> if (visuals.isLight) Color(0xFF991B1B) else Color(0xFFFECACA)
                                else -> visuals.text
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Status \"Listening to ${appName.ifBlank { "D'Music" }}\" beserta sampul album di profil Discord",
                            color = visuals.textDim,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }

                // Real live Discord activity card preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF111214))
                        .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Listening to ${appName.ifBlank { "D'Music" }}",
                        color = Color(0xFFB5BAC1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val thumbUrl = currentTrack?.bestThumbUrl(256)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF23252C)),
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
                                Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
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

                // Account login / recovery section
                if (!state.hasToken) {
                    DMusicPrimaryButton(
                        text = "Masuk ke Akun Discord",
                        containerColor = Color(0xFF5865F2),
                        onClick = { onOpenDiscordLogin(false) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Android tidak memiliki IPC Discord lokal seperti PC. Masuk sekali di sini agar D'Music terhubung langsung ke profil Discord Anda.",
                        color = visuals.textDim,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                    DMusicInputField(
                        label = "Atau tempel token Discord (opsional)",
                        value = manualToken,
                        onValueChange = { manualToken = it },
                        placeholder = "Tempel token akun Discord",
                    )
                    if (manualToken.trim().length >= 20) {
                        DMusicSecondaryButton(
                            text = "Simpan Token & Hubungkan",
                            onClick = {
                                onSaveToken(manualToken)
                                manualToken = ""
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else if (state.authInvalid) {
                    // 1-tap clean re-login whenever token failed 401/403/4004!
                    DMusicPrimaryButton(
                        text = "Masuk Ulang Discord",
                        containerColor = Color(0xFF5865F2),
                        onClick = {
                            onClearToken()
                            onOpenDiscordLogin(true)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DMusicSecondaryButton(
                        text = "Putuskan Akun",
                        textColor = visuals.danger,
                        onClick = onClearToken,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DMusicSecondaryButton(
                            text = "Hubungkan Ulang",
                            onClick = onReconnect,
                            modifier = Modifier.weight(1f),
                        )
                        DMusicSecondaryButton(
                            text = "Putuskan Akun",
                            textColor = visuals.danger,
                            onClick = onClearToken,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            enabled = !enabled
                            onSaveSettings(enabled, appName, showPaused, showButtons)
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Aktifkan Discord RPC", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    DMusicToggle(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            onSaveSettings(it, appName, showPaused, showButtons)
                        },
                    )
                }

                DMusicInputField(
                    label = "Nama aplikasi di profil",
                    value = appName,
                    onValueChange = { appName = it },
                    placeholder = "D'Music",
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showPaused = !showPaused
                            onSaveSettings(enabled, appName, showPaused, showButtons)
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tetap tampil saat dijeda", color = visuals.text, fontSize = 13.sp)
                    DMusicToggle(
                        checked = showPaused,
                        onCheckedChange = {
                            showPaused = it
                            onSaveSettings(enabled, appName, it, showButtons)
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showButtons = !showButtons
                            onSaveSettings(enabled, appName, showPaused, showButtons)
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tampilkan tombol buka lagu", color = visuals.text, fontSize = 13.sp)
                    DMusicToggle(
                        checked = showButtons,
                        onCheckedChange = {
                            showButtons = it
                            onSaveSettings(enabled, appName, showPaused, it)
                        },
                    )
                }

                DMusicPrimaryButton(
                    text = "Simpan Pengaturan",
                    onClick = {
                        onSaveSettings(enabled, appName, showPaused, showButtons)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DiscordLoginWebViewDialog(
    clearSession: Boolean,
    onVerifyToken: suspend (String) -> DiscordTokenVerification,
    onTokenCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var captured by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var currentUrl by remember { mutableStateOf("https://discord.com/login") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val rejectedTokens = remember { mutableSetOf<String>() }
    val checkingTokens = remember { mutableSetOf<String>() }

    // Reads BOTH `token` AND multi-account `tokens` map safely via iframe fallback
    val pollJs = remember {
        """
        (function() {
          function readStore(ls) {
            if (!ls) return '';
            var t = ls.getItem('token');
            if (t && t.length > 20) return t;
            var mapRaw = ls.getItem('tokens');
            if (mapRaw) {
              try {
                var m = JSON.parse(mapRaw);
                var vals = Object.values(m || {});
                for (var i = 0; i < vals.length; i++) {
                  if (typeof vals[i] === 'string' && vals[i].length > 20) return vals[i];
                }
              } catch (e) {}
            }
            return '';
          }
          try {
            var direct = readStore(window.localStorage);
            if (direct) return direct;
          } catch (e) {}
          try {
            var f = document.createElement('iframe');
            f.style.display = 'none';
            document.body.appendChild(f);
            var ft = readStore(f.contentWindow && f.contentWindow.localStorage);
            f.remove();
            if (ft) return ft;
          } catch (e) {}
          return '';
        })();
        """.trimIndent()
    }

    fun tryVerifyAndCapture(raw: String?, userInitiated: Boolean = false) {
        if (captured) return
        val clean = com.dmusic.app.core.integrations.DiscordRpcClient.sanitizeToken(raw.orEmpty())
        if (clean.length < 25 || clean.equals("null", true) || clean.equals("undefined", true) || clean.contains(' ')) {
            if (userInitiated) statusNotice = "Selesaikan login di halaman Discord terlebih dahulu"
            return
        }
        if (clean in rejectedTokens || clean in checkingTokens) {
            if (userInitiated) statusNotice = "Sesi lama kedaluwarsa, silakan login ulang dengan akun Discord Anda"
            return
        }
        checkingTokens.add(clean)
        verifying = true
        statusNotice = "Memverifikasi sesi Discord..."
        scope.launch {
            // Stop WebView's active Discord page BEFORE verifying/connecting via OkHttp so Discord never sees two overlapping clients!
            if (currentUrl.contains("discord.com/channels") || currentUrl.contains("discord.com/app")) {
                runCatching {
                    webViewRef?.stopLoading()
                    webViewRef?.loadUrl("about:blank")
                }
                delay(250L)
            }
            val res = runCatching { onVerifyToken(clean) }.getOrNull()
            checkingTokens.remove(clean)
            if (captured) return@launch
            if (res?.valid == true) {
                captured = true
                verifying = false
                statusNotice = null
                onTokenCaptured(clean)
            } else {
                verifying = false
                if (res?.httpCode == 401 || res?.httpCode == 403) {
                    // Reject stale pre-login or invalid token and reload login page cleanly
                    rejectedTokens.add(clean)
                    if (webViewRef?.url == "about:blank") {
                        runCatching { webViewRef?.loadUrl("https://discord.com/login") }
                    }
                    if (userInitiated) {
                        statusNotice = "Sesi belum aktif (401). Silakan masuk dengan email & kata sandi Discord Anda."
                    } else {
                        statusNotice = null
                    }
                } else if (userInitiated) {
                    statusNotice = "Gagal memverifikasi sementara (${res?.errorMessage ?: "jaringan"}). Coba lagi."
                } else {
                    statusNotice = null
                }
            }
        }
    }

    // Automatic periodic check once Discord navigates into /channels or /app after login
    LaunchedEffect(currentUrl, captured) {
        if (captured) return@LaunchedEffect
        if (currentUrl.contains("discord.com/channels") || currentUrl.contains("discord.com/app")) {
            repeat(10) {
                if (captured) return@LaunchedEffect
                webViewRef?.evaluateJavascript(pollJs) { raw -> tryVerifyAndCapture(raw, userInitiated = false) }
                delay(1200L)
            }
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
                        .background(Color(0xFF1B1C20))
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
                            enabled = !verifying,
                            onClick = {
                                webViewRef?.evaluateJavascript(pollJs) { raw ->
                                    tryVerifyAndCapture(raw, userInitiated = true)
                                }
                            },
                        ) {
                            Text(
                                if (verifying) "Memeriksa..." else "Ambil Sesi",
                                color = Color(0xFF9FB0F5),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Tutup", tint = Color.White)
                        }
                    }
                }
                if (loadProgress in 1..99 || verifying) {
                    LinearProgressIndicator(
                        progress = { if (verifying) 1f else loadProgress / 100f },
                        color = Color(0xFF5865F2),
                        trackColor = Color(0xFF2B2D31),
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                    )
                }
                statusNotice?.let { note ->
                    Text(
                        text = note,
                        color = Color(0xFFD6DCFF),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF232638))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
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
                        val cm = CookieManager.getInstance()
                        if (clearSession) {
                            // Clear ONLY Discord origin storage & cookies (100% preserves Google/YTM Sign-In!)
                            runCatching { WebStorage.getInstance().deleteOrigin("https://discord.com") }
                            runCatching {
                                listOf("__dcfduid", "__sdcfduid", "_cfuvid", "cf_clearance", "__cfruid").forEach { name ->
                                    cm.setCookie("https://discord.com", "$name=; Max-Age=0; Path=/; Domain=.discord.com")
                                }
                                cm.flush()
                            }
                        }
                        WebView(ctx).apply {
                            webViewRef = this
                            if (clearSession) runCatching { clearCache(true) }
                            layoutParams = android.view.ViewGroup.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            isFocusable = true
                            isFocusableInTouchMode = true
                            setBackgroundColor(android.graphics.Color.parseColor("#313338"))
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }

                            var clearedLocalOnce = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    val pastLogin = currentUrl.contains("discord.com/channels") || currentUrl.contains("discord.com/app")
                                    val isAuthedApiPath = pastLogin && reqUrl.contains("discord.com/api/") && (
                                        reqUrl.contains("/users/@me") ||
                                            reqUrl.contains("/guilds") ||
                                            reqUrl.contains("/read-states") ||
                                            reqUrl.contains("/settings")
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
                                            view?.post { tryVerifyAndCapture(auth, userInitiated = false) }
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val urlStr = request?.url?.toString().orEmpty()
                                    if (urlStr.startsWith("discord://") || urlStr.startsWith("intent://")) {
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (captured || view == null || url == null) return
                                    currentUrl = url
                                    if (clearSession && !clearedLocalOnce && url.contains("discord.com/login")) {
                                        clearedLocalOnce = true
                                        view.evaluateJavascript(
                                            "(function(){try{var f=document.createElement('iframe');f.style.display='none';document.body.appendChild(f);f.contentWindow.localStorage.removeItem('token');f.contentWindow.localStorage.removeItem('tokens');f.remove();}catch(e){}})();",
                                            null,
                                        )
                                    }
                                    if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                                        view.evaluateJavascript(pollJs) { raw -> tryVerifyAndCapture(raw, userInitiated = false) }
                                    }
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (captured || view == null || url == null) return
                                    currentUrl = url
                                    if (url.contains("discord.com/channels") || url.contains("discord.com/app")) {
                                        view.evaluateJavascript(pollJs) { raw -> tryVerifyAndCapture(raw, userInitiated = false) }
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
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

/**
 * Editorial Type Specimen Font Picker:
 * - Large live preview stage showcasing Song Title, Artist, and Lyric lines in the previewed typeface
 * - Spacious hairline typeface list with style tags (`Modern`, `Rounded`, `Serif`, `Mono`, `Script`)
 * - Tap any typeface to inspect live before confirming, plus always-accessible `X` close button
 */
@Composable
private fun FontPickerDialog(
    title: String,
    selected: AppFontChoice,
    onSelect: (AppFontChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    var previewChoice by remember(selected) { mutableStateOf(selected) }
    val previewFamily: FontFamily = remember(previewChoice, visuals.appFont) {
        if (previewChoice == AppFontChoice.FollowTheme) visuals.appFont else AppFonts.resolve(previewChoice.fontKey)
    }

    fun categoryTag(font: AppFontChoice): String = when (font) {
        AppFontChoice.FollowTheme -> "Otomatis"
        AppFontChoice.Inter, AppFontChoice.DmSans, AppFontChoice.InstrumentSans -> "Sans Modern"
        AppFontChoice.Figtree, AppFontChoice.GoogleSansFlex -> "Rounded"
        AppFontChoice.SystemSans -> "Sistem"
        AppFontChoice.Serif -> "Editorial"
        AppFontChoice.Monospace -> "Mono"
        AppFontChoice.Cursive -> "Script"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 650.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DialogHeader(title, onDismiss)

                // Live Editorial Type Specimen Stage
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    visuals.accent.copy(alpha = if (visuals.isLight) 0.12f else 0.18f),
                                    visuals.text.copy(alpha = 0.045f),
                                )
                            )
                        )
                        .border(0.8.dp, visuals.text.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = previewChoice.label,
                            color = visuals.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = categoryTag(previewChoice),
                            color = visuals.textFaint,
                            fontSize = 11.sp,
                        )
                    }
                    Text(
                        text = "Biarkan nada ini mengalir pelan",
                        fontFamily = previewFamily,
                        color = visuals.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 25.sp,
                        maxLines = 2,
                    )
                    Text(
                        text = "D'Music Studio · 03:42 · Opus 256 kbps",
                        fontFamily = previewFamily,
                        color = visuals.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                // Clean Spacious Font Catalog
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(AppFontChoice.entries, key = { it.name }) { font ->
                        val picked = font == previewChoice
                        val fam: FontFamily = if (font == AppFontChoice.FollowTheme) visuals.appFont else AppFonts.resolve(font.fontKey)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.13f) else Color.Transparent)
                                .border(
                                    width = if (picked) 0.8.dp else 0.dp,
                                    color = if (picked) visuals.accent.copy(alpha = 0.42f) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { previewChoice = font }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "Aa",
                                fontFamily = fam,
                                color = if (picked) visuals.accent else visuals.text,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(34.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = font.label,
                                    fontFamily = fam,
                                    color = if (picked) visuals.accent else visuals.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                )
                                Text(
                                    text = "${categoryTag(font)} · Musik & lirik 01:23",
                                    fontFamily = fam,
                                    color = visuals.textDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (picked) {
                                Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                DMusicPrimaryButton(
                    text = if (previewChoice == selected) "Pertahankan ${previewChoice.label}" else "Terapkan ${previewChoice.label}",
                    onClick = { onSelect(previewChoice) },
                    modifier = Modifier.fillMaxWidth(),
                )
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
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
fun BannerPickerDialog(
    selected: BannerStyle,
    hasCustomPhoto: Boolean,
    onSelect: (BannerStyle) -> Unit,
    onPickPhoto: () -> Unit,
    onOpenThemeGallery: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(22.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogHeader("Pengaturan Banner Beranda", onDismiss)
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                }
                Spacer(Modifier.height(4.dp))
                DMusicSecondaryButton(
                    text = if (hasCustomPhoto) "Ganti foto banner dari galeri" else "Pilih foto dari galeri",
                    icon = Icons.Rounded.Image,
                    onClick = onPickPhoto,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onOpenThemeGallery != null) {
                    DMusicPrimaryButton(
                        text = "Ubah Tema Aplikasi",
                        icon = Icons.Rounded.Palette,
                        onClick = onOpenThemeGallery,
                        modifier = Modifier.fillMaxWidth(),
                    )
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
    onEndJam: () -> Unit,
    onSetPermissions: (Boolean, Boolean) -> Unit,
    onStartKaraoke: () -> Unit = {},
    onSaveServerUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val context = LocalContext.current
    var name by remember { mutableStateOf(defaultName) }
    var code by remember { mutableStateOf("") }
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Buat Room, 1 = Gabung Room
    var relayExpanded by remember { mutableStateOf(false) }
    var relay by remember(serverUrl) { mutableStateOf(serverUrl) }
    var copiedNotice by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DialogHeader("Dengarkan Bersama", onDismiss)

                if (jamState.connected && !jamState.roomCode.isNullOrBlank()) {
                    val displayCode = com.dmusic.app.core.jam.JamClient.formatCodeForDisplay(jamState.roomCode)
                    val link = com.dmusic.app.core.jam.JamClient.shareLink(jamState.roomCode)

                    // Live room card with big tabular room code (Light & Dark aware)
                    val jamGreenDot = if (visuals.isLight) Color(0xFF15803D) else Color(0xFF34D399)
                    val jamCardBg = if (visuals.isLight) Color(0xFFE7F6EE) else Color(0xFF132A20)
                    val jamCardSub = if (visuals.isLight) Color(0xFF14532D) else Color(0xFFA7F3D0)
                    val jamCodeInk = if (visuals.isLight) Color(0xFF0F291A) else Color.White
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(jamCardBg)
                            .border(0.8.dp, jamGreenDot.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(jamGreenDot))
                                Text(
                                    text = if (jamState.isHost) "Sesi aktif · Host" else "Sesi aktif · Tamu",
                                    color = jamCardSub,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                text = "${jamState.members.size} pendengar",
                                color = jamCardSub.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                            )
                        }
                        Text(
                            text = displayCode,
                            color = jamCodeInk,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 3.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            DMusicSecondaryButton(
                                text = if (copiedNotice) "Kode disalin" else "Salin kode",
                                icon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Kode Room D'Music", jamState.roomCode))
                                    copiedNotice = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DMusicSecondaryButton(
                                text = "Bagikan",
                                icon = Icons.Rounded.Share,
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Gabung sesi Dengarkan Bersama di D'Music!\nKode room: $displayCode\n$link")
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(send, "Bagikan Room").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Members roster
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pendengar di room", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        jamState.members.forEach { member ->
                            val isMemberHost = member.id == jamState.hostId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(visuals.text.copy(alpha = 0.05f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(if (isMemberHost) visuals.accent.copy(alpha = 0.22f) else visuals.text.copy(alpha = 0.10f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            member.name.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                                            color = if (isMemberHost) visuals.accent else visuals.text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Text(
                                        text = if (member.id == jamState.myId) "${member.name} (Anda)" else member.name,
                                        color = visuals.text,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                if (isMemberHost) {
                                    Text("Host", color = visuals.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (jamState.isHost) {
                        HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Izinkan tamu kontrol lagu", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("Tamu dapat jeda, lewati, atau geser lagu", color = visuals.textDim, fontSize = 11.sp)
                            }
                            DMusicToggle(
                                checked = jamState.allowGuestControl,
                                onCheckedChange = { onSetPermissions(it, jamState.allowGuestQueue) },
                            )
                        }
                    }

                    DMusicPrimaryButton(
                        text = "Mulai Karaoke Bersama",
                        icon = Icons.Rounded.Lyrics,
                        onClick = onStartKaraoke,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DMusicSecondaryButton(
                            text = if (jamState.isHost) "Akhiri Room" else "Keluar Room",
                            textColor = visuals.danger,
                            onClick = { if (jamState.isHost) onEndJam() else onLeaveJam() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Text(
                        text = "Putar lagu bersamaan secara sinkron dengan teman. Kompatibel penuh dengan D'Music & ytm-rs (Aeri).",
                        color = visuals.textDim,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )

                    DMusicSegmentedBar(
                        options = listOf(0, 1),
                        selected = modeTab,
                        labelOf = { if (it == 0) "Buat Room" else "Gabung Room" },
                        onSelect = { modeTab = it },
                    )

                    DMusicInputField(
                        label = "Nama tampilan Anda",
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "Nama yang dilihat teman",
                    )

                    if (modeTab == 0) {
                        DMusicPrimaryButton(
                            text = if (jamState.connecting) "Membuat room..." else "Buat Room Baru",
                            icon = Icons.Rounded.Groups,
                            enabled = !jamState.connecting,
                            onClick = { onCreateJam(name) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        DMusicInputField(
                            label = "Kode room (6 huruf)",
                            value = code,
                            onValueChange = { code = it.uppercase().take(9) },
                            placeholder = "Contoh: ABC-234",
                        )
                        DMusicPrimaryButton(
                            text = if (jamState.connecting) "Menghubungkan..." else "Gabung Room",
                            enabled = !jamState.connecting && code.filter { it.isLetterOrDigit() }.length >= 6,
                            onClick = { onJoinJam(code, name) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (!jamState.statusMessage.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (jamState.isError) {
                                        if (visuals.isLight) Color(0xFFFDECEE) else Color(0xFF33181D)
                                    } else visuals.text.copy(alpha = 0.06f)
                                )
                                .border(
                                    0.8.dp,
                                    if (jamState.isError) visuals.danger.copy(alpha = 0.34f) else visuals.text.copy(alpha = 0.08f),
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (jamState.connecting) {
                                CircularProgressIndicator(color = visuals.accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = jamState.statusMessage,
                                color = if (jamState.isError) {
                                    if (visuals.isLight) Color(0xFF991B1B) else Color(0xFFFECACA)
                                } else visuals.textDim,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }

                    HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))

                    // Collapsible Relay Server explanation & configuration
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { relayExpanded = !relayExpanded }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Server Relay (Lanjutan)", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("Apa fungsi server relay & pengaturan URL", color = visuals.textDim, fontSize = 11.sp)
                            }
                            Icon(
                                if (relayExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                null,
                                tint = visuals.textDim,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        AnimatedVisibility(visible = relayExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(visuals.text.copy(alpha = 0.04f))
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        text = "Server relay hanyalah perantara ringan yang mengirim kode room, ID lagu, dan posisi detik pemutaran agar semua perangkat tetap sinkron. Audio tidak melewati server — tiap HP tetap streaming langsung dari YouTube Music. Biarkan bawaan (wss://jam.aerimusic.app) kecuali Anda memakai server sendiri.",
                                        color = visuals.textDim,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                                DMusicInputField(
                                    label = "Alamat server relay",
                                    value = relay,
                                    onValueChange = { relay = it },
                                    placeholder = com.dmusic.app.core.jam.JamClient.DEFAULT_RELAY_URL,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    DMusicSecondaryButton(
                                        text = "Reset bawaan",
                                        onClick = {
                                            relay = com.dmusic.app.core.jam.JamClient.DEFAULT_RELAY_URL
                                            onSaveServerUrl(com.dmusic.app.core.jam.JamClient.DEFAULT_RELAY_URL)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    DMusicPrimaryButton(
                                        text = "Simpan URL",
                                        onClick = { onSaveServerUrl(relay) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DialogHeader("ListenBrainz & Last.fm", onDismiss)
                Text("ListenBrainz", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                DMusicInputField(label = "User token", value = lbToken, onValueChange = { lbToken = it }, placeholder = "Token ListenBrainz")
                DMusicInputField(label = "Server URL", value = lbServer, onValueChange = { lbServer = it }, placeholder = "https://api.listenbrainz.org")
                DMusicPrimaryButton(
                    text = "Simpan ListenBrainz",
                    onClick = { onSaveListenBrainz(lbToken, lbServer) },
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = visuals.text.copy(alpha = 0.08f))
                Text("Last.fm", color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                DMusicInputField(label = "API Key", value = lfmKey, onValueChange = { lfmKey = it })
                DMusicInputField(label = "API Secret", value = lfmSecret, onValueChange = { lfmSecret = it })
                DMusicInputField(label = "Session Key (sk)", value = lfmSession, onValueChange = { lfmSession = it })
                DMusicSecondaryButton(
                    text = "Simpan Last.fm",
                    onClick = { onSaveLastFm(lfmKey, lfmSecret, lfmSession) },
                    modifier = Modifier.fillMaxWidth(),
                )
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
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
                    DMusicSecondaryButton(
                        text = "Buka GitHub",
                        onClick = onOpenGitHub,
                        modifier = Modifier.weight(1f),
                    )
                    DMusicPrimaryButton(
                        text = "Tutup",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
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
    onDownloadBackground: () -> Unit = onDownload,
    onUninstallOld: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    // Always dismissible via X — background download continues in Android notification!
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.8.dp, visuals.text.copy(alpha = 0.1f), RoundedCornerShape(22.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        shape = RoundedCornerShape(10.dp),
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
                        .heightIn(max = 250.dp)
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
                        text = statusMessage ?: "Mengunduh di latar belakang ${(progress * 100).toInt()}%",
                        color = visuals.textDim,
                        fontSize = 12.sp,
                    )
                    DMusicSecondaryButton(
                        text = "Tutup & Lanjutkan di Latar",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    if (!statusMessage.isNullOrBlank() && signatureMismatch) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (visuals.isLight) Color(0xFFFDECEE) else Color(0xFF44161D).copy(alpha = 0.85f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = statusMessage,
                                    color = if (visuals.isLight) Color(0xFF991B1B) else Color(0xFFFFDAD6),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                                OutlinedButton(
                                    onClick = onUninstallOld,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Hapus versi lama (sekali saja)", color = if (visuals.isLight) Color(0xFF991B1B) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DMusicSecondaryButton(
                            text = if (alreadyDownloaded) "Nanti" else "Unduh di Latar",
                            enabled = alreadyDownloaded || !release.apkDownloadUrl.isNullOrBlank(),
                            onClick = if (alreadyDownloaded) onDismiss else onDownloadBackground,
                            modifier = Modifier.weight(1f),
                        )
                        DMusicPrimaryButton(
                            text = if (alreadyDownloaded) "Pasang APK" else "Unduh & Pasang",
                            enabled = alreadyDownloaded || !release.apkDownloadUrl.isNullOrBlank(),
                            onClick = onDownload,
                            modifier = Modifier.weight(1f),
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
    currentTrack: com.dmusic.app.core.model.Track? = null,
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

    val previewTitle = currentTrack?.title ?: "Belum ada lagu diputar"
    val previewArtist = currentTrack?.artistLine?.ifBlank { "D'Music" } ?: "Putar lagu untuk pratinjau"
    val previewAlbum = currentTrack?.album?.name?.takeIf { it.isNotBlank() }
    val previewThumb = currentTrack?.bestThumbUrl(256)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DialogHeader("Notifikasi media", onDismiss)

                // Live wide 2:1 notification card preview (mirrors Samsung One UI & Android 14+ Media Control)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF14151A))
                        .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
                ) {
                    // Wide 2:1 artwork backdrop matching NotificationArtworkStyler
                    if (!previewThumb.isNullOrBlank()) {
                        AsyncImage(
                            model = previewThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(
                                    when (settings.notifArtStyle) {
                                        NotificationArtStyle.MinimalBadge -> 0.18f
                                        NotificationArtStyle.Original -> 0.55f
                                        NotificationArtStyle.BlurredGlow -> 0.45f
                                        else -> 0.28f
                                    }
                                ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xD6101116),
                                        Color(0x99101116),
                                        Color(0xC2101116),
                                    )
                                )
                            ),
                    )
                    // Center-framed artwork motif preview matching One UI 2:1 safe zone
                    if (settings.notifArtStyle != NotificationArtStyle.Original) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp)
                                .size(76.dp)
                                .clip(
                                    when (settings.notifArtStyle) {
                                        NotificationArtStyle.VinylDisc -> CircleShape
                                        else -> RoundedCornerShape(14.dp)
                                    }
                                )
                                .background(
                                    if (settings.notifArtStyle == NotificationArtStyle.VinylDisc) Color(0xFF0E0F13)
                                    else Color(0x33FFFFFF)
                                )
                                .border(
                                    width = if (settings.notifArtStyle == NotificationArtStyle.RoundedCard) 1.5.dp else 1.dp,
                                    color = Color.White.copy(alpha = if (settings.notifArtStyle == NotificationArtStyle.RoundedCard) 0.72f else 0.28f),
                                    shape = if (settings.notifArtStyle == NotificationArtStyle.VinylDisc) CircleShape else RoundedCornerShape(14.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                settings.notifArtStyle == NotificationArtStyle.MinimalBadge -> {
                                    Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                                settings.notifArtStyle == NotificationArtStyle.VinylDisc -> {
                                    Box(
                                        modifier = Modifier.size(40.dp).clip(CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!previewThumb.isNullOrBlank()) {
                                            AsyncImage(model = previewThumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Box(Modifier.fillMaxSize().background(visuals.accent.copy(alpha = 0.6f)))
                                        }
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF0E0F13)).border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape))
                                    }
                                }
                                !previewThumb.isNullOrBlank() -> {
                                    AsyncImage(
                                        model = previewThumb,
                                        contentDescription = previewTitle,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(if (settings.notifArtStyle == NotificationArtStyle.RoundedCard) 4.dp else 0.dp)
                                            .clip(RoundedCornerShape(if (settings.notifArtStyle == NotificationArtStyle.RoundedCard) 10.dp else 14.dp)),
                                    )
                                }
                                else -> Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(24.dp))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(0.72f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("D'Music", color = Color(0x99FFFFFF), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                            Text(previewTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = when (settings.notifSubtitleMode) {
                                    NotificationSubtitleMode.ArtistOnly -> previewArtist
                                    NotificationSubtitleMode.ArtistAndAlbum -> if (previewAlbum != null) "$previewArtist · $previewAlbum" else previewArtist
                                    NotificationSubtitleMode.ArtistAndQuality -> "$previewArtist · Opus"
                                },
                                color = Color(0xCCFFFFFF),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            iconFor(settings.notifActionLeft)?.let { ic ->
                                Icon(ic, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp))
                            }
                            Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(23.dp))
                            Box(
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFF2F3F7)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF121318), modifier = Modifier.size(20.dp))
                            }
                            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(23.dp))
                            iconFor(settings.notifActionRight)?.let { ic ->
                                Icon(ic, null, tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
                Text(
                    "Kanvas sampul otomatis memakai rasio lebar 2:1 agar tidak terpotong di panel notifikasi Samsung One UI & Android 14+.",
                    color = visuals.textFaint,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )

                Text("Gaya sampul album di notifikasi", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NotificationArtStyle.entries.forEach { style ->
                        val picked = settings.notifArtStyle == style
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else visuals.text.copy(alpha = 0.04f))
                                .border(
                                    0.8.dp,
                                    if (picked) visuals.accent.copy(alpha = 0.55f) else visuals.text.copy(alpha = 0.07f),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable { onSetArtStyle(style) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(style.label, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(style.subtitle, color = visuals.textDim, fontSize = 11.sp)
                            }
                            if (picked) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Text("Tombol tambahan kiri", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationActionChoice.entries.forEach { choice ->
                        DMusicOptionChip(
                            label = choice.label,
                            selected = settings.notifActionLeft == choice,
                            onClick = { onSetActionLeft(choice) },
                        )
                    }
                }

                Text("Tombol tambahan kanan", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationActionChoice.entries.forEach { choice ->
                        DMusicOptionChip(
                            label = choice.label,
                            selected = settings.notifActionRight == choice,
                            onClick = { onSetActionRight(choice) },
                        )
                    }
                }

                Text("Format teks subjudul", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NotificationSubtitleMode.entries.forEach { mode ->
                        DMusicOptionChip(
                            label = mode.label,
                            selected = settings.notifSubtitleMode == mode,
                            onClick = { onSetSubtitleMode(mode) },
                        )
                    }
                }

                DMusicPrimaryButton(
                    text = "Selesai",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Customizable Lockscreen Player Dialog

@Composable
private fun LockScreenCustomizerDialog(
    settings: UserSettings,
    onSetEnabled: (Boolean) -> Unit,
    onSetStyle: (com.dmusic.app.core.vault.LockscreenStyle) -> Unit,
    onSetClockStyle: (com.dmusic.app.core.vault.LockscreenClockStyle) -> Unit,
    onSetLyricMode: (com.dmusic.app.core.vault.LockscreenLyricMode) -> Unit,
    onSetLyricExtras: (Boolean, Boolean) -> Unit,
    onPreview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visuals = LocalAppVisuals.current
    val context = LocalContext.current
    val needsOverlayPermission = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
        !android.provider.Settings.canDrawOverlays(context)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = visuals.surface,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .border(0.8.dp, visuals.text.copy(alpha = 0.10f), RoundedCornerShape(24.dp)),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DialogHeader("Layar Kunci D'Music", onDismiss)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(visuals.text.copy(alpha = 0.05f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Aktifkan Layar Kunci D'Music", color = visuals.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Tampilkan pemutar kustom saat layar terkunci & musik berjalan", color = visuals.textDim, fontSize = 11.sp)
                    }
                    DMusicToggle(
                        checked = settings.lockscreenEnabled,
                        onCheckedChange = onSetEnabled,
                    )
                }

                if (settings.lockscreenEnabled && needsOverlayPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (visuals.isLight) Color(0xFFFFF8E1) else Color(0xFF2B2312))
                            .border(0.8.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Android 10+ membutuhkan izin 'Tampil di atas aplikasi lain' agar Layar Kunci D'Music dapat terbuka otomatis saat layar HP dimatikan.",
                            color = if (visuals.isLight) Color(0xFF78350F) else Color(0xFFFDE68A),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        DMusicSecondaryButton(
                            text = "Berikan Izin Layar Kunci",
                            onClick = {
                                runCatching {
                                    val i = Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(i)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Text("Gaya latar belakang", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.dmusic.app.core.vault.LockscreenStyle.entries.forEach { st ->
                        val picked = settings.lockscreenStyle == st
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (picked) visuals.accent.copy(alpha = 0.14f) else visuals.text.copy(alpha = 0.04f))
                                .border(0.8.dp, if (picked) visuals.accent.copy(alpha = 0.55f) else visuals.text.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .clickable { onSetStyle(st) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.label, color = visuals.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(st.subtitle, color = visuals.textDim, fontSize = 11.sp)
                            }
                            if (picked) Icon(Icons.Rounded.Check, null, tint = visuals.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Text("Gaya jam", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    com.dmusic.app.core.vault.LockscreenClockStyle.entries.forEach { c ->
                        DMusicOptionChip(
                            label = c.label,
                            selected = settings.lockscreenClockStyle == c,
                            onClick = { onSetClockStyle(c) },
                        )
                    }
                }

                Text("Lirik di layar kunci", color = visuals.textDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    com.dmusic.app.core.vault.LockscreenLyricMode.entries.forEach { lm ->
                        DMusicOptionChip(
                            label = lm.label,
                            selected = settings.lockscreenLyricMode == lm,
                            onClick = { onSetLyricMode(lm) },
                        )
                    }
                }

                if (settings.lockscreenLyricMode != com.dmusic.app.core.vault.LockscreenLyricMode.Off) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tampilkan Romanisasi", color = visuals.text, fontSize = 13.sp)
                        DMusicToggle(
                            checked = settings.lockscreenShowRomanization,
                            onCheckedChange = { onSetLyricExtras(it, settings.lockscreenShowTranslation) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tampilkan Terjemahan", color = visuals.text, fontSize = 13.sp)
                        DMusicToggle(
                            checked = settings.lockscreenShowTranslation,
                            onCheckedChange = { onSetLyricExtras(settings.lockscreenShowRomanization, it) },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DMusicSecondaryButton(
                        text = "Pratinjau",
                        onClick = onPreview,
                        modifier = Modifier.weight(1f),
                    )
                    DMusicPrimaryButton(
                        text = "Selesai",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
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
                                    Icon(Icons.Rounded.DeleteOutline, "Hapus tema kustom", tint = visuals.danger, modifier = Modifier.size(16.dp))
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
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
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

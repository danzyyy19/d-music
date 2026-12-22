package com.dmusic.app

import android.content.Context
import com.dmusic.app.core.cipher.EjsCipherSolver
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.designsystem.ThemeCatalog
import com.dmusic.app.core.designsystem.ThemeMarketplaceClient
import com.dmusic.app.core.designsystem.ThemePreset
import com.dmusic.app.core.downloads.OfflineDownloadManager
import com.dmusic.app.core.health.AppHealthManager
import com.dmusic.app.core.integrations.DiscordRpcClient
import com.dmusic.app.core.integrations.Scrobbler
import com.dmusic.app.core.jam.JamClient
import com.dmusic.app.core.lyrics.LyricsRepository
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.DynamicProxyController
import com.dmusic.app.core.network.MusicApiClient
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.NetworkFactory
import com.dmusic.app.core.network.NetworkMonitor
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.player.AudioDiskCacheManager
import com.dmusic.app.core.player.BluetoothEqManager
import com.dmusic.app.core.player.PlayerController
import com.dmusic.app.core.player.TenBandEqAudioProcessor
import com.dmusic.app.core.recognize.HumPitchRecognizer
import com.dmusic.app.core.recognize.SongRecognizer
import com.dmusic.app.core.transfer.SpotifyTransferClient
import com.dmusic.app.core.updater.AppUpdater
import com.dmusic.app.core.vault.AppBackupManager
import com.dmusic.app.core.vault.AppPreferences
import com.dmusic.app.core.vault.SessionVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.Cache
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val proxyController: DynamicProxyController = DynamicProxyController()
    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext)

    val okHttpDiskCache: Cache = NetworkFactory.createOkHttpDiskCache(appContext)

    // 3 isolated OkHttp Dispatchers & ConnectionPools sharing one ResilientDns cache:
    // - httpClient: interactive Search, InnerTube API & Audio/Video Streaming
    // - imageHttpClient: Coil 3 album art (30s keep-alive + 15s HTTP/2 ping -> zero NAT-expired blank covers!)
    // - backgroundHttpClient: Lyrics, Translation, Scrobble, Discord, Updater & Themes (backed by 32MB OkHttp disk cache)
    val httpClient: OkHttpClient = NetworkFactory.createHttpClient(proxyController)
    val imageHttpClient: OkHttpClient = NetworkFactory.createImageHttpClient(proxyController)
    val backgroundHttpClient: OkHttpClient = NetworkFactory.createBackgroundHttpClient(proxyController, okHttpDiskCache)

    val database: MusicDatabase = MusicDatabase(appContext)
    val sessionVault: SessionVault = SessionVault(appContext)
    val preferences: AppPreferences = AppPreferences(appContext)
    val backupManager: AppBackupManager = AppBackupManager(appContext, preferences, database)
    val bluetoothEqManager: BluetoothEqManager = BluetoothEqManager(appContext)
    val audioDiskCache: AudioDiskCacheManager = AudioDiskCacheManager(appContext)
    val eqProcessor: TenBandEqAudioProcessor = TenBandEqAudioProcessor()
    val eqProcessorSecondary: TenBandEqAudioProcessor = TenBandEqAudioProcessor()
    val musicApi: MusicApiClient = MusicApiClient(appContext, httpClient, sessionVault)
    val playerClient: StreamResolverClient = StreamResolverClient(httpClient)
    val cipherSolver: EjsCipherSolver = EjsCipherSolver(appContext, backgroundHttpClient)
    val musicRepository: MusicRepository = MusicRepository(musicApi, playerClient, cipherSolver, httpClient)
    val lyricsRepository: LyricsRepository = LyricsRepository(
        http = backgroundHttpClient,
        ytm = musicRepository,
        diskCacheDir = java.io.File(appContext.cacheDir, "lyrics_extras_v2"),
    )
    val downloadManager: OfflineDownloadManager = OfflineDownloadManager(appContext, httpClient, musicRepository, lyricsRepository, database)
    val scrobbler: Scrobbler = Scrobbler(backgroundHttpClient)
    val discordRpc: DiscordRpcClient = DiscordRpcClient(appContext, backgroundHttpClient)
    val updater: AppUpdater = AppUpdater(appContext, backgroundHttpClient)
    val songRecognizer: SongRecognizer = SongRecognizer(backgroundHttpClient, musicRepository)
    val humPitchRecognizer: HumPitchRecognizer = HumPitchRecognizer(database, musicRepository)
    val spotifyTransfer: SpotifyTransferClient = SpotifyTransferClient(backgroundHttpClient, musicRepository)
    val themeMarketplace: ThemeMarketplaceClient = ThemeMarketplaceClient(appContext, backgroundHttpClient)
    val healthManager: AppHealthManager = AppHealthManager(
        context = appContext,
        audioCache = audioDiskCache,
        okHttpCache = okHttpDiskCache,
        httpClients = listOf(httpClient, imageHttpClient, backgroundHttpClient),
        networkMonitor = networkMonitor,
    )

    val playerController: PlayerController = PlayerController(
        context = appContext,
        http = httpClient,
        networkMonitor = networkMonitor,
        ytm = musicRepository,
        lyricsRepo = lyricsRepository,
        db = database,
        downloadManager = downloadManager,
        scrobbler = scrobbler,
        discordRpc = discordRpc,
        eqProcessor = eqProcessor,
        eqProcessorSecondary = eqProcessorSecondary,
        audioDiskCache = audioDiskCache,
    )

    val jamClient: JamClient = JamClient(
        http = backgroundHttpClient,
        onRemoteSync = { sync ->
            playerController.syncFromJam(sync)
        },
        onHostShouldBroadcast = {
            playerController.forceBroadcastJamState()
        },
        onGuestRequestForHost = { req ->
            playerController.handleJamGuestRequest(req)
        },
    )

    init {
        proxyController.registerOnChanged {
            httpClient.connectionPool.evictAll()
            imageHttpClient.connectionPool.evictAll()
            backgroundHttpClient.connectionPool.evictAll()
        }
        networkMonitor.registerListener { prev, cur ->
            // On Wi-Fi <-> 4G/5G handoff or reconnect, drop half-open NAT sockets AND stale ISP/NAT64 DNS entries!
            if (cur.isOnline && (!prev.isOnline || cur.networkGeneration != prev.networkGeneration)) {
                NetworkFactory.sharedDns.clearAll()
                httpClient.connectionPool.evictAll()
                imageHttpClient.connectionPool.evictAll()
                backgroundHttpClient.connectionPool.evictAll()
            }
            downloadManager.onNetworkChanged(isOnline = cur.isOnline, isMetered = cur.isMetered)
            playerController.onNetworkStatusChanged(prev, cur)
        }
        playerController.attachJamHostBridge(
            onStateChange = { queue, idx, vid, posMs, playing ->
                jamClient.sendHostState(queue, idx, vid, posMs, playing)
            },
            onTick = { vid, posMs, playing ->
                jamClient.sendHostTick(vid, posMs, playing)
            },
            onGuestCommand = { kind, posMs, idx ->
                jamClient.sendGuestCommand(kind = kind, posMs = posMs, index = idx)
            },
        )
        // App-scoped Bluetooth Auto-EQ watcher: stays alive in background & never leaks a ViewModel!
        bluetoothEqManager.setOnDeviceChanged { device ->
            appScope.launch {
                val s = runCatching { preferences.settings.first() }.getOrNull() ?: return@launch
                if (!s.btAutoEqEnabled) return@launch
                val matched = bluetoothEqManager.parseProfiles(s.btDeviceEqProfilesJson)[device.key] ?: return@launch
                playerController.previewEq(matched.enabled, matched.bandsDb)
                preferences.setEqEnabled(matched.enabled)
                preferences.setEqBands(matched.presetName, matched.bandsDb)
            }
        }
    }

    private val _themes = MutableStateFlow<List<ThemePreset>>(emptyList())
    val themesFlow: StateFlow<List<ThemePreset>> = _themes.asStateFlow()

    val themes: List<ThemePreset>
        get() = _themes.value.ifEmpty {
            val loaded = ThemeCatalog.loadAll(appContext)
            _themes.value = loaded
            loaded
        }

    fun reloadThemes() {
        _themes.value = ThemeCatalog.loadAll(appContext)
    }
}

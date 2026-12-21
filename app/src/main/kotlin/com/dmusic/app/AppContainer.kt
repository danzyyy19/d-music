package com.dmusic.app

import android.content.Context
import com.dmusic.app.core.cipher.EjsCipherSolver
import com.dmusic.app.core.database.MusicDatabase
import com.dmusic.app.core.designsystem.ThemeCatalog
import com.dmusic.app.core.designsystem.ThemeMarketplaceClient
import com.dmusic.app.core.designsystem.ThemePreset
import com.dmusic.app.core.downloads.OfflineDownloadManager
import com.dmusic.app.core.integrations.DiscordRpcClient
import com.dmusic.app.core.integrations.Scrobbler
import com.dmusic.app.core.jam.JamClient
import com.dmusic.app.core.lyrics.LyricsRepository
import com.dmusic.app.core.model.Track
import com.dmusic.app.core.network.DynamicProxyController
import com.dmusic.app.core.network.MusicApiClient
import com.dmusic.app.core.network.MusicRepository
import com.dmusic.app.core.network.NetworkFactory
import com.dmusic.app.core.network.StreamResolverClient
import com.dmusic.app.core.player.PlayerController
import com.dmusic.app.core.player.TenBandEqAudioProcessor
import com.dmusic.app.core.recognize.SongRecognizer
import com.dmusic.app.core.transfer.SpotifyTransferClient
import com.dmusic.app.core.updater.AppUpdater
import com.dmusic.app.core.vault.AppPreferences
import com.dmusic.app.core.vault.SessionVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val proxyController: DynamicProxyController = DynamicProxyController()

    // 3 isolated OkHttp Dispatchers & ConnectionPools sharing one ResilientDns cache:
    // - httpClient: interactive Search, InnerTube API & Audio/Video Streaming
    // - imageHttpClient: Coil 3 album art (30s keep-alive + 15s HTTP/2 ping -> zero NAT-expired blank covers!)
    // - backgroundHttpClient: Lyrics, Translation, Scrobble, Discord, Updater & Themes
    val httpClient: OkHttpClient = NetworkFactory.createHttpClient(proxyController)
    val imageHttpClient: OkHttpClient = NetworkFactory.createImageHttpClient(proxyController)
    val backgroundHttpClient: OkHttpClient = NetworkFactory.createBackgroundHttpClient(proxyController)

    val database: MusicDatabase = MusicDatabase(appContext)
    val sessionVault: SessionVault = SessionVault(appContext)
    val preferences: AppPreferences = AppPreferences(appContext)
    val eqProcessor: TenBandEqAudioProcessor = TenBandEqAudioProcessor()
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
    val spotifyTransfer: SpotifyTransferClient = SpotifyTransferClient(backgroundHttpClient, musicRepository)
    val themeMarketplace: ThemeMarketplaceClient = ThemeMarketplaceClient(appContext, backgroundHttpClient)

    val playerController: PlayerController = PlayerController(
        context = appContext,
        http = httpClient,
        ytm = musicRepository,
        lyricsRepo = lyricsRepository,
        db = database,
        downloadManager = downloadManager,
        scrobbler = scrobbler,
        discordRpc = discordRpc,
        eqProcessor = eqProcessor,
    )

    val jamClient: JamClient = JamClient(backgroundHttpClient) { videoId, posMs, playing ->
        val cur = playerController.state.value.currentTrack
        if (cur?.id == videoId) {
            if (kotlin.math.abs(playerController.positionMs.value - posMs) > 1500L) {
                playerController.seekTo(posMs)
            }
            if (playerController.state.value.isPlaying != playing) {
                playerController.togglePlayPause()
            }
        } else {
            // Host switched to a new track -> automatically load & sync on Guest!
            val inQueueIdx = playerController.state.value.queue.indexOfFirst { it.id == videoId }
            if (inQueueIdx >= 0) {
                playerController.playQueueIndex(inQueueIdx)
            } else {
                playerController.playTrack(
                    track = Track(id = videoId, title = "Jam Track"),
                    queue = listOf(Track(id = videoId, title = "Jam Track")),
                    startIndex = 0,
                )
            }
        }
    }

    init {
        proxyController.registerOnChanged {
            httpClient.connectionPool.evictAll()
            imageHttpClient.connectionPool.evictAll()
            backgroundHttpClient.connectionPool.evictAll()
        }
        playerController.attachJamHostBridge(
            onStateChange = { queue, idx, vid, posMs, playing ->
                jamClient.sendHostState(queue, idx, vid, posMs, playing)
            },
            onTick = { vid, posMs, playing ->
                jamClient.sendHostTick(vid, posMs, playing)
            },
        )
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

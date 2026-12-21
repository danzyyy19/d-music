package com.aeri.music

import android.content.Context
import com.aeri.music.core.cipher.EjsCipherSolver
import com.aeri.music.core.database.DanzyDatabase
import com.aeri.music.core.designsystem.AeriThemeCatalog
import com.aeri.music.core.designsystem.AeriThemePreset
import com.aeri.music.core.downloads.OfflineDownloadManager
import com.aeri.music.core.innertube.InnerTubePlayerClient
import com.aeri.music.core.innertube.YtmApiClient
import com.aeri.music.core.innertube.YtmRepository
import com.aeri.music.core.integrations.Scrobbler
import com.aeri.music.core.jam.JamClient
import com.aeri.music.core.lyrics.LyricsRepository
import com.aeri.music.core.player.PlayerController
import com.aeri.music.core.player.TenBandEqAudioProcessor
import com.aeri.music.core.updater.AppUpdater
import com.aeri.music.core.vault.AppPreferences
import com.aeri.music.core.vault.SessionVault
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val database: DanzyDatabase = DanzyDatabase(appContext)
    val sessionVault: SessionVault = SessionVault(appContext)
    val preferences: AppPreferences = AppPreferences(appContext)
    val eqProcessor: TenBandEqAudioProcessor = TenBandEqAudioProcessor()
    val ytmApi: YtmApiClient = YtmApiClient(appContext, httpClient, sessionVault)
    val playerClient: InnerTubePlayerClient = InnerTubePlayerClient(httpClient)
    val cipherSolver: EjsCipherSolver = EjsCipherSolver(appContext, httpClient)
    val ytmRepository: YtmRepository = YtmRepository(ytmApi, playerClient, cipherSolver, httpClient)
    val lyricsRepository: LyricsRepository = LyricsRepository(httpClient, ytmRepository)
    val downloadManager: OfflineDownloadManager = OfflineDownloadManager(appContext, httpClient, ytmRepository, lyricsRepository, database)
    val scrobbler: Scrobbler = Scrobbler(httpClient)
    val updater: AppUpdater = AppUpdater(appContext, httpClient)
    val playerController: PlayerController = PlayerController(
        context = appContext,
        http = httpClient,
        ytm = ytmRepository,
        lyricsRepo = lyricsRepository,
        db = database,
        downloadManager = downloadManager,
        scrobbler = scrobbler,
        eqProcessor = eqProcessor,
    )

    val jamClient: JamClient = JamClient(httpClient) { videoId, posMs, playing ->
        val cur = playerController.state.value.currentTrack
        if (cur?.id == videoId) {
            if (kotlin.math.abs(playerController.state.value.positionMs - posMs) > 1500L) {
                playerController.seekTo(posMs)
            }
            if (playerController.state.value.isPlaying != playing) {
                playerController.togglePlayPause()
            }
        }
    }

    val themes: List<AeriThemePreset> by lazy { AeriThemeCatalog.loadAll(appContext) }
}

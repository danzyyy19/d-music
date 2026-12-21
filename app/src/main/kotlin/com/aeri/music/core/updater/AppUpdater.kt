package com.aeri.music.core.updater

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.aeri.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
    val isPrerelease: Boolean,
)

data class UpdateUiState(
    val checking: Boolean = false,
    val available: ReleaseInfo? = null,
    val latestKnown: ReleaseInfo? = null,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String? = null,
    val dismissed: Boolean = false,
)

/**
 * GitHub Releases Auto-Updater for D'Music (`danzyyy19/d-music`):
 * - Checks `https://api.github.com/repos/danzyyy19/d-music/releases` (supports beta & stable)
 * - Compares versions (`0.1-beta` < `0.2-beta` < `1.0.0`)
 * - Shows full release notes / changelog summary before downloading
 * - Downloads the APK asset with live progress and launches Android's Package Installer via FileProvider
 */
class AppUpdater(
    private val context: Context,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(manual: Boolean = false) {
        if (_state.value.checking) return
        _state.update {
            it.copy(
                checking = true,
                statusMessage = if (manual) "Memeriksa pembaruan di GitHub..." else it.statusMessage,
                dismissed = if (manual) false else it.dismissed,
            )
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { fetchLatestRelease() }
        }
        result.onSuccess { release ->
            if (release == null) {
                _state.update {
                    it.copy(
                        checking = false,
                        statusMessage = if (manual) "Belum ada rilis di GitHub (versi saat ini v$currentVersion)" else null,
                    )
                }
                return
            }
            val newer = isNewerVersion(release.tagName, currentVersion)
            _state.update {
                it.copy(
                    checking = false,
                    latestKnown = release,
                    available = if (newer) release else null,
                    dismissed = false,
                    statusMessage = when {
                        newer -> "Pembaruan tersedia: ${release.tagName}"
                        manual -> "D'Music sudah versi terbaru (v$currentVersion)"
                        else -> null
                    },
                )
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    checking = false,
                    statusMessage = if (manual) "Gagal memeriksa pembaruan: ${err.message}" else null,
                )
            }
        }
    }

    suspend fun downloadAndInstall(release: ReleaseInfo) {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = "File APK belum tersedia di rilis ${release.tagName}") }
            return
        }
        if (_state.value.downloading) return
        _state.update { it.copy(downloading = true, downloadProgress = 0f, statusMessage = "Mengunduh ${release.tagName}...") }

        val fileRes = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }
                val target = File(updatesDir, release.apkName?.takeIf { it.endsWith(".apk") } ?: "DMusic-${release.tagName}.apk")
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "DMusicAndroid/$currentVersion")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} saat mengunduh APK")
                    val body = resp.body ?: error("Respons kosong")
                    val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                    body.byteStream().use { input ->
                        FileOutputStream(target).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var read = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                output.write(buf, 0, n)
                                read += n
                                if (total > 0) {
                                    val frac = (read.toFloat() / total).coerceIn(0f, 1f)
                                    _state.update { st -> st.copy(downloadProgress = frac) }
                                }
                            }
                        }
                    }
                }
                target
            }
        }

        fileRes.onSuccess { apkFile ->
            _state.update { it.copy(downloading = false, downloadProgress = 1f, statusMessage = "Membuka pemasang APK...") }
            runCatching { launchApkInstaller(apkFile) }.onFailure { err ->
                _state.update { it.copy(statusMessage = "Gagal membuka installer: ${err.message}") }
            }
        }.onFailure { err ->
            _state.update { it.copy(downloading = false, downloadProgress = 0f, statusMessage = "Gagal mengunduh: ${err.message}") }
        }
    }

    fun dismissPrompt() {
        _state.update { it.copy(dismissed = true) }
    }

    private fun launchApkInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun fetchLatestRelease(): ReleaseInfo? {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=5")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "DMusicAndroid/$currentVersion")
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            if (resp.code == 404) return null
            if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
            val firstNonDraft = arr.firstOrNull { el ->
                el.jsonObject["draft"]?.jsonPrimitive?.booleanOrNull != true
            }?.jsonObject ?: return null

            val tag = firstNonDraft["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
            val name = firstNonDraft["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag
            val body = firstNonDraft["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val htmlUrl = firstNonDraft["html_url"]?.jsonPrimitive?.contentOrNull ?: RELEASES_PAGE
            val published = firstNonDraft["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10)
            val prerelease = firstNonDraft["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false

            val apkAsset = firstNonDraft["assets"]?.jsonArray
                ?.mapNotNull { it.jsonObject }
                ?.firstOrNull { a ->
                    a["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                }
            return ReleaseInfo(
                tagName = tag,
                title = name,
                changelog = body.ifBlank { "Pembaruan performa dan perbaikan bug terbaru." },
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull,
                apkName = apkAsset?.get("name")?.jsonPrimitive?.contentOrNull,
                apkSizeBytes = apkAsset?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                publishedAt = published,
                isPrerelease = prerelease,
            )
        }
    }

    companion object {
        const val REPO_OWNER = "danzyyy19"
        const val REPO_NAME = "d-music"
        const val RELEASES_PAGE = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

        val BUNDLED_CHANGELOG: String = """
            v0.1.1-beta — Penyempurnaan Auto-Updater & Konsistensi APK
            • Konsistensi signing key GitHub Actions & lokal agar pembaruan otomatis berjalan mulus tanpa logout Google
            • Tombol "Lihat detail rilis di GitHub ↗" langsung pada popup pembaruan
            • Verifikasi penuh alur unduh & pasang otomatis dari GitHub Releases

            v0.1-beta — Rilis Awal D'Music
            • Streaming YouTube Music native (Opus 48kHz & 256kbps Premium)
            • 30 tema preset lengkap dengan Galeri preview & mode Sistem / Gelap / Terang / Ikuti Lagu
            • Lirik Karaoke Wave per-huruf & per-kata (Jepang, Mandarin, Korea, Rusia, Indonesia, Inggris)
            • Mode Full-Screen Karaoke bersih dengan menu titik tiga (⋮) & scroll lirik ultra-halus
            • Romanisasi sinkron & Terjemahan 38 bahasa ala Google Translate
            • Pemutar Video musik (VISIONOS HLS & H.264) dengan lookup MV otomatis
            • Unduh & putar 100% Offline lengkap dengan cover, audio, Romanji & lirik terjemahan
            • 10-Band Equalizer + Studio Hi-Fi Enhancer (soft-limiter anti-distorsi), Crossfade & SponsorBlock
            • Gaya font kustom (10 font untuk Sistem & Lirik), logo kustom, banner foto galeri, wave seekbar & visualizer
            • Auto-update langsung dari GitHub Releases dengan ringkasan pembaruan
        """.trimIndent()

        /**
         * Compares version tags such as `v0.1-beta`, `0.2-beta`, `v0.1.0`, `1.0.0`.
         * Stable release of the same numeric tuple (`0.1.0`) is considered newer than prerelease (`0.1-beta`).
         */
        internal fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
            val r = parseVersion(remoteTag)
            val l = parseVersion(localVersion)
            val maxLen = maxOf(r.nums.size, l.nums.size)
            for (i in 0 until maxLen) {
                val rv = r.nums.getOrElse(i) { 0 }
                val lv = l.nums.getOrElse(i) { 0 }
                if (rv != lv) return rv > lv
            }
            if (r.isPrerelease != l.isPrerelease) {
                return !r.isPrerelease && l.isPrerelease
            }
            return r.preRank > l.preRank
        }

        private data class ParsedVer(val nums: List<Int>, val isPrerelease: Boolean, val preRank: Int)

        private fun parseVersion(raw: String): ParsedVer {
            val clean = raw.trim().removePrefix("v").removePrefix("V")
            val main = clean.substringBefore('-').substringBefore(' ')
            val pre = clean.substringAfter('-', "").lowercase()
            val nums = main.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }.ifEmpty { listOf(0) }
            val isPre = pre.isNotEmpty()
            val rank = when {
                !isPre -> Int.MAX_VALUE
                pre.startsWith("rc") -> 300 + (pre.filter(Char::isDigit).toIntOrNull() ?: 0)
                pre.startsWith("beta") -> 200 + (pre.filter(Char::isDigit).toIntOrNull() ?: 0)
                pre.startsWith("alpha") -> 100 + (pre.filter(Char::isDigit).toIntOrNull() ?: 0)
                else -> pre.filter(Char::isDigit).toIntOrNull() ?: 1
            }
            return ParsedVer(nums, isPre, rank)
        }
    }
}

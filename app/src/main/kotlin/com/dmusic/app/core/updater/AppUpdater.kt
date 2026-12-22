package com.dmusic.app.core.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dmusic.app.BuildConfig
import com.dmusic.app.MainActivity
import com.dmusic.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val alreadyDownloaded: Boolean = false,
    val downloadedLabel: String? = null,
    val signatureMismatch: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusMessage: String? = null,
    val dismissed: Boolean = false,
)

/**
 * GitHub Releases Auto-Updater for D'Music (`danzyyy19/d-music`):
 * - Checks `https://api.github.com/repos/danzyyy19/d-music/releases` (supports beta & stable)
 * - Auto-checks on app launch AND app resume (throttled every 3 minutes)
 * - Saves downloaded APKs to internal storage `Download/DMusic/` and NEVER re-downloads an already downloaded APK
 * - Verifies `REQUEST_INSTALL_PACKAGES` permission & APK signing certificate compatibility before launching installer
 */
class AppUpdater(
    private val context: Context,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val apiHttp = http.newBuilder()
        .connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    private val noRedirectHttp = http.newBuilder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
    private val downloadHttp = http.newBuilder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()
    private val updaterScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    @Volatile
    private var lastAutoCheckWallMs: Long = 0L

    @Volatile
    private var lastNotifiedPct: Int = -1

    @Volatile
    private var cachedReleasesEtag: String? = null

    @Volatile
    private var cachedLatestRelease: ReleaseInfo? = null

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun checkForUpdateIfDue() {
        val now = System.currentTimeMillis()
        if (now - lastAutoCheckWallMs < 180_000L && _state.value.latestKnown != null) return
        lastAutoCheckWallMs = now
        checkForUpdate(manual = false)
    }

    suspend fun checkForUpdate(manual: Boolean = false) {
        if (_state.value.checking) return
        if (!manual) lastAutoCheckWallMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                checking = true,
                signatureMismatch = false,
                statusMessage = if (manual) "Memeriksa pembaruan di GitHub..." else it.statusMessage,
                dismissed = if (manual) false else it.dismissed,
            )
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { fetchLatestRelease(forceFresh = manual) }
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
            val existingApk = if (newer) {
                withContext(Dispatchers.IO) { findExistingDownloadedApk(release) }
            } else null

            _state.update { prev ->
                val isNewTag = prev.available?.tagName != release.tagName
                prev.copy(
                    checking = false,
                    latestKnown = release,
                    available = if (newer) release else null,
                    alreadyDownloaded = existingApk != null,
                    downloadedLabel = existingApk?.let { "Download/DMusic/${expectedApkFileName(release)}" },
                    dismissed = if (manual || isNewTag) false else prev.dismissed,
                    statusMessage = when {
                        newer && existingApk != null -> "APK ${release.tagName} sudah tersimpan di Download/DMusic"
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

    /**
     * Launches APK download on the application-scoped background coroutine with live Android
     * notification progress so the user can dismiss the dialog and keep listening uninterrupted.
     */
    fun startBackgroundDownload(release: ReleaseInfo, dismissDialog: Boolean = true) {
        if (dismissDialog) {
            _state.update { it.copy(dismissed = true) }
        }
        if (_state.value.downloading) return
        updaterScope.launch {
            downloadAndInstall(release, backgroundMode = dismissDialog)
        }
    }

    suspend fun downloadAndInstall(release: ReleaseInfo, backgroundMode: Boolean = false) {
        if (_state.value.downloading) return

        // 1. Check "Install unknown apps" permission first so Android doesn't silently reject!
        if (!backgroundMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            _state.update {
                it.copy(statusMessage = "Izinkan 'Pasang aplikasi tak dikenal' untuk D'Music lalu ketuk Pasang lagi.")
            }
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
            }
            return
        }

        // 2. Check if APK already exists in internal Download/DMusic/ — NEVER re-download!
        val existing = withContext(Dispatchers.IO) { findExistingDownloadedApk(release) }
        if (existing != null) {
            _state.update {
                it.copy(
                    alreadyDownloaded = true,
                    downloadedLabel = "Download/DMusic/${expectedApkFileName(release)}",
                    statusMessage = "Memasang dari Download/DMusic (tanpa unduh ulang)...",
                )
            }
            verifyAndLaunchInstaller(existing, release, autoLaunch = !backgroundMode)
            return
        }

        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = "File APK belum tersedia di rilis ${release.tagName}") }
            return
        }

        lastNotifiedPct = -1
        _state.update {
            it.copy(
                downloading = true,
                signatureMismatch = false,
                downloadProgress = 0f,
                statusMessage = "Mengunduh ${release.tagName} di latar belakang...",
            )
        }
        postDownloadProgressNotification(release.tagName, 0, indeterminate = true)

        val downloadedRes = withContext(Dispatchers.IO) {
            runCatching { downloadToPublicDownloads(release, url) }
        }

        downloadedRes.onSuccess { savedApk ->
            _state.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 1f,
                    alreadyDownloaded = true,
                    downloadedLabel = "Download/DMusic/${expectedApkFileName(release)}",
                    statusMessage = "Pembaruan ${release.tagName} siap dipasang",
                )
            }
            verifyAndLaunchInstaller(savedApk, release, autoLaunch = !backgroundMode)
        }.onFailure { err ->
            cancelDownloadNotification()
            _state.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 0f,
                    statusMessage = "Gagal mengunduh: ${err.message}",
                )
            }
        }
    }

    fun dismissPrompt() {
        _state.update { it.copy(dismissed = true) }
    }

    fun openUninstallCurrentApp() {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    private data class SavedApkHandle(
        val contentUri: Uri,
        val readableFile: File?,
    )

    private fun expectedApkFileName(release: ReleaseInfo): String {
        val raw = release.apkName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "DMusic-${release.tagName}.apk"
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    private fun findExistingDownloadedApk(release: ReleaseInfo): SavedApkHandle? {
        val fileName = expectedApkFileName(release)
        val minExpectedBytes = if (release.apkSizeBytes > 0L) (release.apkSizeBytes * 95L) / 100L else 5_000_000L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.SIZE,
                MediaStore.Downloads.RELATIVE_PATH,
                MediaStore.Downloads.IS_PENDING,
            )
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.IS_PENDING} = 0"
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(fileName),
                "${MediaStore.Downloads.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                while (cursor.moveToNext()) {
                    val size = cursor.getLong(sizeCol)
                    if (size >= minExpectedBytes) {
                        val id = cursor.getLong(idCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                        // Verify URI is still readable
                        val ok = runCatching {
                            context.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } == true
                        }.getOrDefault(false)
                        if (ok) {
                            return SavedApkHandle(contentUri = uri, readableFile = null)
                        }
                    }
                }
            }
        }

        // Fallback check on direct public Downloads/DMusic folder (API 26–28 or direct file access)
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DMusic")
        val directFile = File(dir, fileName)
        if (directFile.exists() && directFile.canRead() && directFile.length() >= minExpectedBytes) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", directFile)
            return SavedApkHandle(contentUri = uri, readableFile = directFile)
        }

        // Also check app cache mirror in case MediaStore entry was cleaned
        val cacheFile = File(File(context.cacheDir, "updates"), fileName)
        if (cacheFile.exists() && cacheFile.length() >= minExpectedBytes) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            return SavedApkHandle(contentUri = uri, readableFile = cacheFile)
        }

        return null
    }

    private fun downloadToPublicDownloads(release: ReleaseInfo, url: String): SavedApkHandle {
        val fileName = expectedApkFileName(release)

        fun openDownloadStream(targetUrl: String): okhttp3.Response {
            val req = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", "DMusicAndroid/$currentVersion")
                .header("Accept", "application/octet-stream, */*")
                .get()
                .build()
            val first = downloadHttp.newCall(req).execute()
            if (first.isSuccessful) return first
            val code = first.code
            first.close()
            // On transient 401/403 from GitHub CDN redirect or stale URL, re-resolve fresh release URL via web fallback once
            if (code == 401 || code == 403) {
                val freshUrl = runCatching { fetchLatestReleaseViaWebFallback()?.apkDownloadUrl }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/${release.tagName}/${expectedApkFileName(release)}"
                val retryReq = Request.Builder()
                    .url(freshUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36")
                    .header("Accept", "*/*")
                    .get()
                    .build()
                val second = downloadHttp.newCall(retryReq).execute()
                if (second.isSuccessful) return second
                val code2 = second.code
                second.close()
                error("HTTP $code2 saat mengunduh APK")
            }
            error("HTTP $code saat mengunduh APK")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DMusic")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val insertedUri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (insertedUri != null) {
                try {
                    openDownloadStream(url).use { resp ->
                        val body = resp.body ?: error("Respons kosong")
                        val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                        context.contentResolver.openOutputStream(insertedUri)?.use { output ->
                            body.byteStream().use { input ->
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
                                        val pct = (frac * 100f).toInt()
                                        if (pct >= lastNotifiedPct + 4 || pct == 100) {
                                            lastNotifiedPct = pct
                                            postDownloadProgressNotification(release.tagName, pct, indeterminate = false)
                                        }
                                    }
                                }
                            }
                        } ?: error("Tidak bisa menulis ke folder Download/DMusic")
                    }
                    val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    context.contentResolver.update(insertedUri, doneValues, null, null)
                    return SavedApkHandle(contentUri = insertedUri, readableFile = null)
                } catch (e: Throwable) {
                    runCatching { context.contentResolver.delete(insertedUri, null, null) }
                    throw e
                }
            }
        }

        // Fallback for API 26–28 (or if MediaStore insert unavailable)
        val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DMusic")
        val targetDir = if (publicDir.exists() || publicDir.mkdirs()) publicDir else File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(targetDir, fileName)
        openDownloadStream(url).use { resp ->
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
                            val pct = (frac * 100f).toInt()
                            if (pct >= lastNotifiedPct + 4 || pct == 100) {
                                lastNotifiedPct = pct
                                postDownloadProgressNotification(release.tagName, pct, indeterminate = false)
                            }
                        }
                    }
                }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        return SavedApkHandle(contentUri = uri, readableFile = target)
    }

    private suspend fun verifyAndLaunchInstaller(
        handle: SavedApkHandle,
        release: ReleaseInfo,
        autoLaunch: Boolean = true,
    ) {
        // Prepare a fast local FileProvider mirror (copied locally from Download/DMusic — ZERO network!)
        // so both signature verification AND OEM installers (Vivo/MIUI/Samsung) always work cleanly.
        val installFile = withContext(Dispatchers.IO) {
            if (handle.readableFile != null && handle.readableFile.canRead()) {
                handle.readableFile
            } else {
                runCatching {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    val localCopy = File(dir, expectedApkFileName(release))
                    if (!localCopy.exists() || localCopy.length() < 1_000_000L) {
                        dir.listFiles()?.forEach { if (it.name != localCopy.name) it.delete() }
                        context.contentResolver.openInputStream(handle.contentUri)?.use { input ->
                            FileOutputStream(localCopy).use { output -> input.copyTo(output, 32 * 1024) }
                        }
                    }
                    localCopy.takeIf { it.exists() && it.length() > 1_000_000L }
                }.getOrNull()
            }
        }

        // Check whether installed package signature matches the downloaded APK signature!
        if (installFile != null && hasSignatureConflict(installFile)) {
            cancelDownloadNotification()
            _state.update {
                it.copy(
                    signatureMismatch = true,
                    dismissed = false,
                    statusMessage = "Tanda tangan APK versi lama berbeda (transisi sekali saja). APK sudah tersimpan di Download/DMusic/${expectedApkFileName(release)} — hapus versi lama lalu pasang dari sana.",
                )
            }
            return
        }

        val installUri = if (installFile != null) {
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", installFile)
            }.getOrDefault(handle.contentUri)
        } else {
            handle.contentUri
        }

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        postDownloadReadyNotification(release.tagName, installIntent)

        if (autoLaunch) {
            runCatching {
                context.startActivity(installIntent)
            }.onFailure { err ->
                _state.update { it.copy(statusMessage = "Gagal membuka installer: ${err.message}") }
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureUpdateChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(UPDATE_CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            UPDATE_CHANNEL_ID,
            "Pembaruan D'Music",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progres unduhan pembaruan APK D'Music di latar belakang"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    private fun postDownloadProgressNotification(tag: String, pct: Int, indeterminate: Boolean) {
        if (!canPostNotifications()) return
        ensureUpdateChannel()
        val openApp = PendingIntent.getActivity(
            context,
            801,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mengunduh D'Music $tag")
            .setContentText(if (indeterminate) "Menyiapkan unduhan di latar belakang..." else "$pct% selesai · Download/DMusic")
            .setProgress(100, pct.coerceIn(0, 100), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(UPDATE_NOTIF_ID, notif) }
    }

    private fun postDownloadReadyNotification(tag: String, installIntent: Intent) {
        if (!canPostNotifications()) return
        ensureUpdateChannel()
        val pi = PendingIntent.getActivity(
            context,
            802,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("D'Music $tag siap dipasang")
            .setContentText("Ketuk untuk memasang pembaruan sekarang")
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(UPDATE_NOTIF_ID, notif) }
    }

    private fun cancelDownloadNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(UPDATE_NOTIF_ID) }
    }

    @Suppress("DEPRECATION")
    private fun hasSignatureConflict(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return runCatching {
            val pm = context.packageManager
            val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: return@runCatching false
            val installedSigs = installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
            val archiveSigs = archive.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
            installedSigs.isNotEmpty() && archiveSigs.isNotEmpty() && installedSigs.intersect(archiveSigs).isEmpty()
        }.getOrDefault(false)
    }

    private fun fetchLatestRelease(forceFresh: Boolean = false): ReleaseInfo? {
        if (forceFresh) {
            runCatching { apiHttp.connectionPool.evictAll() }
        }
        // 1. Always try rate-limit-free GitHub Web endpoints FIRST (never 401/403/429 on shared CGNAT mobile IPs!)
        val webRelease = runCatching { fetchLatestReleaseViaWebFallback() }.getOrNull()

        // 2. Also query GitHub API to enrich exact APK byte size & rich Markdown changelog (never fails update check if rate-limited!)
        val reqBuilder = Request.Builder()
            .url("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=8")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36")
            .get()
        if (!forceFresh) {
            cachedReleasesEtag?.let { etag ->
                if (cachedLatestRelease != null) reqBuilder.header("If-None-Match", etag)
            }
        }

        val apiResult = runCatching {
            apiHttp.newCall(reqBuilder.build()).execute().use { resp ->
                when (resp.code) {
                    304 -> return@use cachedLatestRelease
                    404 -> return@use null
                    401, 403, 429 -> error("GITHUB_API_FALLBACK_${resp.code}")
                }
                if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
                resp.header("ETag")?.takeIf { it.isNotBlank() }?.let { cachedReleasesEtag = it }
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                val candidates = arr.mapNotNull { el ->
                    val obj = el.jsonObject
                    if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) return@mapNotNull null
                    val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    tag to obj
                }
                val (_, bestObj) = candidates.reduceOrNull { best, cur ->
                    if (isNewerVersion(cur.first, best.first)) cur else best
                } ?: return@use null

                val tag = bestObj["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@use null
                val name = bestObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag
                val body = bestObj["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val htmlUrl = bestObj["html_url"]?.jsonPrimitive?.contentOrNull ?: RELEASES_PAGE
                val published = bestObj["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty().take(10)
                val prerelease = bestObj["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false

                val apkAsset = bestObj["assets"]?.jsonArray
                    ?.mapNotNull { it.jsonObject }
                    ?.firstOrNull { a ->
                        a["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk", ignoreCase = true) == true
                    }
                ReleaseInfo(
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
        val apiRelease = apiResult.getOrNull()
        val chosen = when {
            apiRelease != null && webRelease != null -> {
                if (isNewerVersion(webRelease.tagName, apiRelease.tagName)) webRelease else apiRelease
            }
            apiRelease != null -> apiRelease
            webRelease != null -> webRelease
            else -> null
        }
        if (chosen != null) {
            cachedLatestRelease = chosen
            return chosen
        }
        cachedLatestRelease?.let { return it }
        error("Periksa koneksi internet Anda lalu coba lagi")
    }

    private fun fetchLatestReleaseViaWebFallback(): ReleaseInfo? {
        // 1. Resolve latest tag via 302 redirect on /releases/latest (zero API quota, never 401!)
        var latestTag: String? = null
        runCatching {
            val req = Request.Builder()
                .url("https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest")
                .header("User-Agent", "DMusicAndroid/$currentVersion")
                .get()
                .build()
            noRedirectHttp.newCall(req).execute().use { resp ->
                val loc = resp.header("Location").orEmpty()
                latestTag = extractTagFromRedirectUrl(loc)
            }
        }

        // 2. Also inspect releases.atom for prerelease/higher semver + changelog text
        var atomTag: String? = null
        var atomTitle: String? = null
        var atomNotes: String? = null
        var atomUpdated: String? = null
        runCatching {
            val req = Request.Builder()
                .url("https://github.com/$REPO_OWNER/$REPO_NAME/releases.atom")
                .header("User-Agent", "DMusicAndroid/$currentVersion")
                .get()
                .build()
            apiHttp.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val xml = resp.body?.string().orEmpty()
                    val parsed = parseLatestFromAtomFeed(xml)
                    if (parsed != null) {
                        atomTag = parsed.tag
                        atomTitle = parsed.title
                        atomNotes = parsed.notes
                        atomUpdated = parsed.published
                    }
                }
            }
        }

        val chosenTag = when {
            latestTag != null && atomTag != null -> if (isNewerVersion(atomTag, latestTag)) atomTag else latestTag
            else -> latestTag ?: atomTag ?: return null
        }

        // 3. Parse APK download URL from /releases/expanded_assets/<tag>
        var apkUrl: String? = null
        var apkName: String? = null
        runCatching {
            val req = Request.Builder()
                .url("https://github.com/$REPO_OWNER/$REPO_NAME/releases/expanded_assets/$chosenTag")
                .header("User-Agent", "DMusicAndroid/$currentVersion")
                .get()
                .build()
            apiHttp.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val pair = parseApkFromExpandedAssetsHtml(resp.body?.string().orEmpty())
                    if (pair != null) {
                        apkUrl = pair.first
                        apkName = pair.second
                    }
                }
            }
        }
        val finalApkName = apkName ?: "DMusic-$chosenTag.apk"
        val finalApkUrl = apkUrl ?: "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/$chosenTag/$finalApkName"

        return ReleaseInfo(
            tagName = chosenTag,
            title = atomTitle?.takeIf { chosenTag == atomTag && it.isNotBlank() } ?: chosenTag,
            changelog = atomNotes?.takeIf { chosenTag == atomTag && it.isNotBlank() }
                ?: "Pembaruan performa dan perbaikan bug terbaru.",
            htmlUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$chosenTag",
            apkDownloadUrl = finalApkUrl,
            apkName = finalApkName,
            apkSizeBytes = 0L,
            publishedAt = atomUpdated.orEmpty(),
            isPrerelease = chosenTag.contains('-'),
        )
    }

    companion object {
        const val REPO_OWNER = "danzyyy19"
        const val REPO_NAME = "d-music"
        const val RELEASES_PAGE = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
        private const val UPDATE_CHANNEL_ID = "dmusic_update_download"
        private const val UPDATE_NOTIF_ID = 4095

        val BUNDLED_CHANGELOG: String = """
            v0.9.0 - Dynamic Island Khusus HP Punch-Hole (Samsung A56 / Pixel), Kualitas Adaptif Wi-Fi vs 4G/5G + Antrean Unduhan Interaktif, Playlist Lokal Offline + Simpan Antrean, dan Perbaikan 25+ Bug Mendalam
            • Dynamic Island Khusus Punch-Hole + Kalibrasi Otomatis: Menambahkan LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS agar pil benar-benar membungkus lubang kamera fisik Samsung Galaxy A56 / Pixel / Xiaomi, deteksi otomatis DisplayCutout lewat tombol Kalibrasi Otomatis, 4 mode posisi kamera (Tengah, Kiri, Kanan, Bawah), slider Ruang lubang kamera (0–64 dp), Tinggi pil ringkas (28–48 dp), Posisi Y (-12..120 dp), pratinjau lensa kamera langsung di Dynamic Island Studio, serta lirik chin terintegrasi di bawah lensa kamera agar teks tidak pernah tertutup kamera
            • Kualitas Streaming Adaptif Wi-Fi vs Data Seluler (4G/5G): Pilih bitrate terpisah untuk Wi-Fi dan Data Seluler (256k+ Ultra, 160k Tinggi, 128k Sedang, 64k Hemat Data) di Setelan › Audio & equalizer lengkap dengan indikator jaringan aktif real-time
            • Antrean Unduhan Interaktif & Hanya Unduh Lewat Wi-Fi: Tambahan sakelar Hanya unduh lewat Wi-Fi di Setelan › Offline & penyimpanan (otomatis lanjut begitu Wi-Fi tersambung), kontrol Jeda / Lanjutkan (resume tepat dari posisi byte .part) / Unduh Paksa Data / Coba Lagi / Batalkan per lagu maupun Jeda Semua / Lanjut Semua di tab Koleksi
            • Playlist Lokal Offline & Simpan Antrean Jadi Playlist: Buat, ubah nama/deskripsi, atur urutan lagu, hapus lagu, impor, dan ekspor playlist lokal (.m3u8 universal & .json D'Music) sepenuhnya offline tanpa wajib login Google, ditambah tombol 1 ketuk Simpan di tab Antrean Now Playing serta dukungan tampil di Android Auto
            • Perbaikan 25+ Bug Mendalam: Memperbaiki crossfade dual-player yang macet setelah jeda/error deck sekunder, wiping playback kosong pada Android Auto/Bluetooth resumption, FGS widget cold-start Android 14/15, DynamicLruCacheEvictor agar ubah kuota SimpleCache langsung efektif, race cold-start Offline Mode/Proxy/Bahasa di ViewModel, penolakan unduhan terpotong premature EOF & penghapusan file lama setelah pengganti sukses, pembersihan 0-byte SAF & ekstensi .opus, Backup JSON v2 lengkap (termasuk semua setelan v0.8/v0.9, Favorit & Playlist Lokal), perbaikan swipe-up/scrubber/kontras FrostedLight/rotasi Dynamic Island, window 60-lagu saveResumeSnapshot, perbaikan unshuffle & addToQueue saat antrean kosong, filter folder Musik Lokal "Offline"/"Online" yang sebelumnya terblokir "line/", perbaikan YIN HumPitchRecognizer & Shazam 48kHz, redirect link pendek spotify.link, perbaikan stack BackHandler Now Playing vs Setelan, perbaikan PosterFull + LightPaper widget, perbaikan TTML nested x-bg, perbaikan kebocoran isolate V8 EJS, dan perlindungan radius 0 pada AmbientBackdrop

            v0.8.0 - Auto-Resume Telpon & Video WhatsApp, Dynamic Island ala iPhone + Studio Kustomisasi, Deep Link / Share Sheet, Mono & Balance Audio, dan Audit 18 Bug Mendalam
            • Perbaikan Tuntas Auto-Resume Setelah Telpon, Video WhatsApp & Media Lain: Memperbaiki bug status pemutaran yang sebelumnya terhapus saat AUDIOFOCUS_LOSS_TRANSIENT, mengarahkan seluruh kontrol notifikasi/Bluetooth/Android Auto ke SmoothAudioFocusManager, menjaga Foreground Service tetap aktif selama jeda fokus audio (Android 15), serta memantau AudioPlaybackCallback (API 26+) agar musik otomatis lanjut halus ~1,6 detik setelah telpon atau video WhatsApp/Reels/TikTok/YouTube selesai (otomatis batal jika dijeda manual atau headset dicabut; dapat diatur di Setelan › Audio & equalizer)
            • Desain Ulang Total Dynamic Island ala iPhone + Studio Kustomisasi Langsung: Mengganti kapsul statis lama dengan animasi pegas organik teredam (damped spring), efek tekan mikro saat disentuh, 5 bilah waveform 60fps berwarna sampul album, seekbar progres interaktif, ikon vektor bulat modern, gestur geser kiri/kanan untuk ganti lagu (rubber-band), geser ke atas untuk menutup, serta tahan & seret yang posisinya tersimpan. Kustomisasi lengkap tersedia di Setelan › Widget & notifikasi › Dynamic Island Studio (3 mode tampilan, 4 permukaan termasuk OLED Hitam & Adaptif Album, 3 ukuran, posisi Y/X presisi, serta sembunyi otomatis di dalam aplikasi & saat jeda)
            • Tautan Langsung (Deep Links) & Bagikan ke D'Music (Android Share Sheet): Ketuk atau bagikan tautan YouTube, YouTube Music, Spotify, maupun undangan room Listen Together (Jam) dari WhatsApp/browser langsung ke D'Music untuk segera diputar
            • Audio Mono & Keseimbangan Kiri/Kanan (L/R Balance): Fitur DSP real-time baru di Setelan › Audio & equalizer untuk pemakaian satu earphone (TWS sebelah) atau kalibrasi balance headset tanpa mematikan Equalizer
            • Audit & Perbaikan 18 Bug Mendalam: Memperbaiki lonjakan distorsi -16% pada soft-limiter 10-Band EQ (kini C1-smooth knee tanpa crackling), bug seekbar WaveSeekbar & DMusicSlider yang menangkap state lama, simpan permanen daftar Favorit di SQLite DB v7, mencegah lirik non-sinkron macet di baris terakhir pada Dynamic Island/Layar Kunci/Mode Berkendara/Lirik Mini/Kartu Lirik, perbaikan tombol coba lagi unduhan gagal, pembatas 3 unduhan paralel + inisialisasi unduhan di luar Main thread, goAsync() pada Widget Layar Utama, kebocoran memori Auto-EQ Bluetooth saat ViewModel ditutup, perlindungan DiskLruCache Coil & soket saat berpindah aplikasi, kontras Mode Terang Info Lagu, serta pengecualian token Discord & sesi Google dari cloud backup Android

            v0.7.0 - R8 Release + Baseline Profiles, Cache Audio Disk SimpleCache, Android Auto Penuh, Crossfade Dual-Player + Ducking Halus, Senandung Nada (YIN) & Diagnostik Memori
            • R8 Minification + Resource Shrinking + Baseline Profiles: Build rilis kini dipangkas dengan R8, resource shrinking, dan ART Baseline Profiles (`baseline-prof.txt` + `androidx.profileinstaller`) sehingga ukuran APK jauh lebih ringkas dan startup/scroll lebih kencang — tetap kompatibel OTA tanpa uninstall dari v0.6.x
            • Cache Audio Disk Terkelola (ExoPlayer SimpleCache): Menyimpan stream lagu yang baru diputar berdasarkan trackId stabil dengan batas kuota LRU yang dapat dipilih (Mati, 100 MB, 250 MB, 500 MB, 1 GB, 2 GB) agar pemutaran ulang terbuka 0ms, hemat data, dan tetap jalan meski URL signed YouTube berotasi atau koneksi turun
            • Android Auto MediaLibraryService Penuh: Mengupgrade layanan pemutaran ke `MediaLibraryService` dengan pohon katalog layar mobil (*Terakhir Diputar*, *Musik Offline*, *Playlist*, *Sering Diputar*), pencarian suara Google Assistant (`onSearch`), dan deklarasi resmi `automotive_app_desc.xml`
            • Crossfade Dual-Player Equal-Power & Audio Focus Ducking Halus: Transisi silang sejati dua deck ExoPlayer (`cos² + sin² = 1`) dengan pertukaran sesi tanpa jeda (`MediaLibrarySession.setPlayer`), plus penurunan/kenaikan volume kosinus halus saat navigasi Maps atau notifikasi berbunyi
            • Pengenalan Senandung Akustik (YIN Pitch Contour Fingerprinting): Tab baru **Senandung** di dialog Kenali Lagu menangkap nada *"hmm-hmm"* / siulan secara langsung lewat estimasi frekuensi dasar YIN, osiloskop kontur nada real-time, pencocokan DTW tahan perubahan kunci nada (*transposition-invariant*) terhadap bank melodi & SQLite lokal offline + hidrasi online, serta tombol 1 ketuk simpan melodi untuk lagu aktif
            • Diagnostik & Auto-Recovery Kesehatan Memori + OkHttp Disk Cache (32 MB): Halaman baru **Setelan › Kesehatan & memori** memantau RAM JVM, cache audio/sampul/lirik/OkHttp, soket & DNS aktif, status izin latar belakang, auto-trim otomatis via `Application.onTrimMemory`, serta tombol **Optimalkan Sekarang** 1 ketuk

            v0.6.1 - Ikon Bawah Pemutar Tanpa Kotak, Kunci Modal Hanya Tutup Lewat X & Perbaikan 9 Bug Kritis
            • Desain Ulang Bilah Ikon Bawah Pemutar (Tanpa Kotak): Menghapus kotak/bingkai di sekeliling 5 ikon bawah Now Playing sehingga ikon melayang bersih dan lega di atas latar album, dengan efek tekan pegas taktil, lencana angka antrean ringkas, dan titik indikator halus saat aktif
            • Seluruh 33 Modal Terkunci dari Ketukan Luar: Seluruh dialog/modal di aplikasi kini menetapkan dismissOnClickOutside = false sehingga hanya bisa ditutup lewat tombol X atau tombol aksi resmi (tidak lagi tertutup tidak sengaja saat tersentuh area luar)
            • Perbaikan Kritis Berbagi Kartu Kutipan Lirik: Menambahkan path shared_cards/ pada file_paths.xml (sebelumnya gagal FileProvider saat klik Bagikan), membersihkan cache PNG sementara otomatis, membungkus bitmap.recycle() dengan try/finally, dan menjalankan intent berbagi di Main thread
            • Perbaikan Kritis Cari Lewat Nyanyi (Android 11–15): Menambahkan deklarasi <queries> RecognitionService di AndroidManifest.xml agar SpeechRecognizer tertanam tidak diblokir visibilitas paket Android modern
            • Perbaikan Race Condition Simpan Profil EQ Bluetooth: Tombol Simpan di Equalizer kini langsung menyimpan nilai fader & preset terkini secara atomik tanpa membaca state DataStore lama, ditambah kalibrasi sentuhan tepat 1:1 pada 10 fader vertikal
            • Perbaikan Gestur Mode Berkendara (Car Mode), Status Bar Mode Terang, Dynamic Island & Lirik Mini: Memperbaiki label ketuk ganda Car Mode yang sempat tertukar akibat state basi, status bar Mode Terang di Car Mode, sinkronisasi offset lirik global & sampul album di Dynamic Island, serta pencegahan ruang kosong Lirik Mini bila semua lapisan teks dimatikan

            v0.6.0 - Rombak Total UI Studio (Zero AI-Slop), Dynamic Island Lirik, Kartu Lirik, Auto-EQ Bluetooth, Backup JSON & Mode Berkendara
            • Pemutar Now Playing Lebih Bersih & Minimalis: Mengganti 12 chip bawah yang padat menjadi 5 tombol simetris (Lirik, Mini, Kartu, Antrean, Lainnya ···) lengkap dengan panel Studio "Kontrol & Alat Pemutar" yang rapi
            • Sampul Album Tetap Statis Saat Lirik Mini Berjalan: Slot tinggi Lirik Mini kini tetap (fixed-height) sehingga sampul album tidak pernah bergeser naik-turun ketika baris lirik berganti
            • Rombak Total UI Modal Tanpa AI-Slop (Selaras Tema Aktif): 10-Band Equalizer Studio baru dengan kurva respons frekuensi Cubic Bezier real-time + 10 fader vertikal, Sleep Timer dengan dial jam analog interaktif + lencana status hitung mundur aktif tepat di sebelah label Opus, Font Picker Editorial Type Specimen dengan pratinjau langsung, Info Lagu bergaya Liner-Notes dengan hero sampul blur + statistik putar pribadi, serta tombol tutup (X) wajib di setiap modal & notifikasi error pemutar
            • Dynamic Island Lirik Mengambang: Pil lirik sinkron elegan di area kamera depan yang tetap tampil di atas aplikasi lain, dapat diketuk untuk membuka kontrol putar & diseret ke posisi mana pun
            • Kartu Kutipan Lirik (Share Lyrics Card): Pilih 1–4 baris lirik favorit, atur 4 tema editorial & rasio Story 9:16 atau Persegi 1:1, lalu bagikan langsung ke WhatsApp Status / IG Story atau simpan ke Galeri (1080px PNG)
            • Profil Equalizer Otomatis per Perangkat Bluetooth: Deteksi otomatis TWS, audio mobil, headset kabel/USB, dan speaker HP tanpa izin tambahan — preset EQ langsung berganti otomatis saat perangkat tersambung
            • Mode Berkendara (Car Mode): Tampilan kokpit kontras tinggi ramah malam dengan tombol ekstra besar + kontrol gestur geser kiri/kanan & ketuk ganda tanpa melihat layar (Portrait & Landscape)
            • Cadangkan & Pulihkan (.json): Ekspor dan impor seluruh setelan tema, EQ, profil Bluetooth, riwayat putar, offset lirik, dan playlist offline ke satu berkas .json agar aman saat ganti HP
            • Peningkatan Karaoke 3-Band DSP & Cari Lewat Nyanyi 100% di Dalam Aplikasi: Vocal isolator 3-band baru menjaga bass & instrumen tetap utuh saat vokal diredam + bar kontrol Karaoke langsung di layar Lirik, dan fitur Nyanyi/Senandung kini menggunakan SpeechRecognizer tertanam langsung di D'Music tanpa melempar ke aplikasi Google
            • Unduhan Pembaruan Latar Belakang & Cek Real-Time Bebas HTTP Error: Dialog update kini bisa ditutup sambil terus mengunduh di latar belakang dengan notifikasi progres Android, serta cek pembaruan real-time langsung lewat jalur web bebas limit
            • Stabilitas Urutan Rak Beranda, Total Waktu Dengar & Prompt Mulai Ulang: Memperbaiki bug posisi "Dari koleksi Anda" yang bertukar dengan "Mix lagu" saat refresh, menampilkan total jam & menit dengar di bawah sapaan Beranda + Koleksi, serta dialog mulai ulang otomatis saat mengganti bahasa atau memulihkan cadangan

            v0.5.2 - Perbaikan Total Pemutaran Mode Sleep / Menyetir, Lirik Mini Karaoke Transparan, Notifikasi Offline & Seret Antrean
            • Perbaikan total akar bug musik macet, gagal lanjut otomatis, & aplikasi/notifikasi hilang saat HP mode sleep (terutama saat menyetir & pindah menara seluler): pre-queue lagu berikutnya secara native gapless di ExoPlayer, buffer penuh 5 menit per lagu, pemulihan koneksi otomatis persisten via ConnectivityManager (anti-menyerah saat sinyal lemah/terputus), Buffering Stall Watchdog 14 detik, deteksi cepat URL IP-bound 403/410, penghapusan clearMediaItems() yang sebelumnya memutus Foreground Service, pengurangan 97% bangun CPU saat layar mati (anti-Freecess Samsung), dukungan Media Resumption Bluetooth mobil, default stopOnAppClose=false, serta tombol 1 ketuk Bebas Penghemat Baterai di Setelan › Pemutaran
            • Desain ulang Lirik Mini di bawah sampul album: 100% transparan tanpa kotak/bingkai, animasi sapuan karaoke mengalir per huruf seperti tampilan penuh, ukuran teks lebih besar dan dapat diatur bebas (14–28 sp lewat slider/preset dengan menahan lirik atau chip Ukuran)
            • Notifikasi & banner status koneksi internet: otomatis menampilkan banner melayang & notifikasi sistem senyap saat HP tidak tersambung internet lalu otomatis hilang & melanjutkan musik begitu sinyal kembali
            • Fitur urutkan antrean baru tanpa klik panah: tombol "Atur" di tab Antrean + tahan & seret (drag & drop) lagu ke atas/bawah dengan umpan balik haptik & auto-scroll tepi layar
            • Audit bug krusial tambahan: pemulihan Widget Layar Utama & Bluetooth dari cold-start, pembersihan berkas .part unduhan gagal + 3x retry chunk, guard metadata notifikasi saat transisi gapless, penerusan perintah tamu Jam untuk Previous & Jump, dan retry otomatis Smart Radio saat kembali online

            v0.5.1 - Landscape Adaptif Tanpa Reload, Perbaikan Total Jam & Shazam, Lirik Mini, Layar Kunci Kustom & Bahasa Lengkap
            • Memperbaiki bug rotasi Portrait ↔ Landscape yang sebelumnya me-reload aplikasi + menambahkan tata letak Landscape adaptif (Now Playing 2 kolom studio & bilah bawah terpadu Mini-Player + Navbar)
            • Memperbaiki akar bug Dengarkan Bersama (Jam): menyertakan objek "by" wajib protokol ytm-rs agar room tidak putus saat ganti/putar lagu, sinkronisasi penuh antrean/judul/sampul/milidetik, auto-reconnect, izin kontrol tamu, serta tombol Karaoke Bersama
            • Memperbaiki bug formula DSP Shazam (ln(max(v, 1/64)) + mikrofon UNPROCESSED + filter anti-aliasing 7-tap + validasi kecocokan YouTube Music) dan menambahkan mode Senandung & Lirik + pintasan Google Hum-to-Search
            • Fitur baru Lirik Mini (1 baris aktif di bawah sampul album dengan pengaturan Asli / Romanisasi / Terjemahan) dan Pemutar Layar Kunci D'Music yang bisa diaktifkan/dinonaktifkan serta dikustomisasi (gaya latar, jam, lirik, dan pratinjau langsung)
            • Animasi splash pembuka lebih halus & organik, lokalisasi 6 bahasa lengkap (bebas campuran bahasa Inggris di UI Bahasa Indonesia), dan jam sapaan real-time otomatis (04.00–10.59 pagi, 11.00–14.59 siang, 15.00–17.59 sore, 18.00–03.59 malam)

            v0.5.0 - Pembaruan Besar UI Kaca, Mode Terang Sempurna, Playlist Offline, Kapsul Bulanan & Perbaikan Kritis
            • Memperbaiki bug Mode Terang yang sebelumnya menampilkan latar belakang hitam dengan teks gelap, menyempurnakan kontras di semua layar/dialog, serta menambahkan backdrop pastel lembut khusus Mode Terang
            • Navbar bawah baru bergaya kaca transparan tebal dengan animasi kapsul liquid-stretch yang lentur, efek tekan taktil, transisi tab direksional halus, dan animasi splash pembuka logo D'Music
            • Playlist Offline otomatis (unduhan satuan ke playlist "Offline", unduhan playlist menjadi playlist offline tersendiri), lagu unduhan otomatis diputar offline meski sedang online, dan lencana hijau penanda unduhan di seluruh daftar lagu
            • Memperbaiki lagu selanjutnya yang macet saat HP terkunci lama (Doze/Sleep) dengan WakeLock & WifiLock transisi, prefetch menjelang akhir lagu, dan pemulihan socket otomatis
            • Memperbaiki error Listen Together (Jam) HTTP 404 → 101 sesuai protokol relay ytm-rs + desain ulang UI & penjelasan Server Relay
            • Memperbaiki bug Updater HTTP 401 dengan caching ETag & jalur cadangan GitHub Web (releases/latest + Atom + expanded_assets)
            • Memperbaiki bug hitung putar statistik (kini akurat saat layar mati & repeat) + sampul album di Lagu Teratas & Terakhir Diputar, serta fitur baru Kapsul Ringkasan Bulanan (ala Spotify)
            • Menambahkan sapaan dinamis (Selamat pagi/siang/sore/malam), foto profil asli akun Google, histori pencarian lagu/rekomendasi yang langsung diketuk, sakelar & pemilih folder Musik Lokal (bebas voice note WhatsApp), layar tetap menyala khusus saat Lirik/Video, notifikasi media kanvas 2:1 khusus Samsung One UI, Banner Beranda yang mengikuti tema & tombol pena langsung ke pengaturan banner, serta desain ulang Sleep Timer, Kecepatan/Pitch & Sing, dan Koleksi transparan

            v0.4.5 - Perbaikan Stabilitas Login & Foto Album Discord RPC
            • Memperbaiki sesi Discord yang sebelumnya ditolak dengan kode 4004 / 401 sesaat setelah login: menghapus header Discord-Android/X-Super-Properties palsu, menyamakan seluruh request REST & Gateway v10 dengan identitas Chrome WebView beserta cookie resmi CookieManager, menghentikan WebView sebelum verifikasi token, melewati pengecekan ganda /users/@me, dan menambahkan pemutus sirkuit 401 pada external-assets
            • Foto sampul album kini tampil langsung di profil Discord Rich Presence (terverifikasi HTTP 200 ok=true) tanpa pernah memutus sesi

            v0.4.4 - Sampul Album Discord RPC & Setelan Native Bersih
            • Memperbaiki sampul album di Discord Rich Presence yang sebelumnya menampilkan ikon default: permintaan external-assets kini menyertakan header Discord Android (X-Super-Properties + application/json murni), melewati jalur file:// lokal pada lagu unduhan dengan fallback i.ytimg.com, menolak path "failed", mendukung fallback app ID, dan mencoba ulang otomatis saat proxy dingin
            • Merombak ulang halaman Setelan menjadi navigasi native datar tanpa kotak kartu maupun grid bento: halaman utama ringkas berisi 9 kategori sejajar rapi yang masuk ke sub-halaman khusus (termasuk studio Widget Layar Utama layar penuh) dengan dukungan tombol Kembali

            v0.4.3 - Widget Layar Utama, Desain Ulang Setelan & Perbaikan Login Discord 401
            • Widget Layar Utama baru dengan 4 gaya (Kartu Album 4x2, Kapsul Ringkas 4x1, Piringan Vinyl 2x2, Poster Penuh 4x2), 4 pilihan permukaan (Warna Sampul, Gelap Grafit, Terang Kertas, Transparan), 3 pilihan sudut, pratinjau langsung memakai lagu aktif, dan pemasangan 1 ketuk ke layar utama
            • Desain ulang menyeluruh halaman Setelan dan dialog: mengganti sakelar, slider, tombol, dan kolom input bawaan dengan kontrol studio D'Music yang rapi, kontras otomatis untuk warna sampul terang, kartu pintasan 2x2 (Tema, Widget, Notifikasi, Equalizer), serta pratinjau notifikasi media menggunakan lagu aktif
            • Perbaikan bug Discord 401 saat login ulang: WebView login kini memverifikasi setiap kandidat token langsung ke /api/v9/users/@me (HTTP 200) sebelum menutup layar, membaca penyimpanan multi-akun Discord, membersihkan sesi lama Discord tanpa mengganggu login Google, serta menyediakan tombol 1 ketuk Masuk Ulang Discord

            v0.4.2 - Perbaikan Discord RPC, Gambar Notifikasi Live & Audit 21 Bug
            • Discord Rich Presence kini memakai koneksi WebSocket khusus tanpa callTimeout (readTimeout=0, callTimeout=0, ping 25d), verifikasi token /users/@me sebelum membuka Gateway, penanganan onClosing + watchdog timeout 15d agar tidak pernah macet di "Menghubungkan ke Discord...", serta pratinjau lagu aktif sungguhan
            • Gaya sampul album & subjudul notifikasi media (Kartu Membulat, Piringan Vinyl, Poster + Glow, Minimalis, Original) kini langsung diperbarui secara live di Android/Samsung One UI tanpa menjeda audio via ExoPlayer replaceMediaItem + EVENT_MEDIA_METADATA_CHANGED
            • Memperbaiki tombol "Tutup" di notifikasi media yang sebelumnya memutus layanan audio permanen hingga aplikasi ditutup paksa
            • Memperbaiki Listen Together (Jam) Guest Sync (kini berjalan di Main thread + WebSocket tanpa callTimeout), Auto-Updater APK (tanpa timeout 10d), stream Podcast/fallback (tanpa putus di 9d), dan unduhan offline (anti-korup HLS .m3u8 + chunked 512 KB + sampul lokal offline)
            • Memperbaiki warna tema kustom/komunitas, kontras teks Mode Terang di Now Playing (Terkait/Antrean/Komentar), sinkronisasi lirik Video MV (videoOffsetMs), Crossfade terhadap Sleep Timer, seekbar drag-cancel, scroll dialog 10-Band EQ, dan izin notifikasi Android 13–15

            v0.4.1 — Lirik Terjemahan & Romanji Instan, Kenali Lagu & Login Discord
            • Lirik terjemahan & Romanji kini memakai cache disk 28 hari (0ms saat diputar ulang), romanisasi on-device instan (Korea, Kana, Sirilik, Arab, Thai), serta endpoint AndroidTranslate (client=at) paralel dengan Unison sehingga tetap lancar meski Google gtx terkena limit 429
            • Lirik & terjemahan muncul bertahap segera setelah penyedia tercepat merespons tanpa menunggu server lain selesai
            • Perbaikan Kenali Lagu (Shazam): proses sidik jari & permintaan server kini berjalan asinkron agar buffer mikrofon tidak pernah terpotong, memakai sumber audio VOICE_RECOGNITION/MIC dengan fallback 48kHz->16kHz, normalisasi volume otomatis untuk musik ruangan, dan pesan error yang jelas
            • Perbaikan menu login Discord: memindahkan DiscordLoginWebViewDialog ke dialog top-level (bebas bug dialog bersarang), menambahkan CookieManager, indikator muat, blokir redirect discord://, dan penyadapan otomatis header Authorization saat login selesai

            v0.4.0 — Stabilitas Jaringan, Equalizer Nyata, Discord RPC & Fitur Lengkap
            • Isolasi 3 jalur jaringan terpisah (Streaming/Cari, Cover Album Coil, Lirik/Terjemahan) + pembatalan HTTP instan agar performa tetap kencang walau memutar musik berjam-jam
            • Perbaikan total sampul album saat auto-next: preloading lagu berikutnya, cache bersama 544px, HTTP/2 keep-alive anti-putus, dan auto-retry dengan fallback YouTube
            • Perbaikan 10-Band Equalizer: memperbaiki bug koma desimal lokal Indonesia yang sebelumnya mereset semua band ke 0 dB, preview audio real-time saat menggeser, serta slider 60fps yang mulus
            • Discord Rich Presence asli untuk Android (status "Listening to", sampul album, durasi berjalan, login langsung atau token)
            • Swipe kiri/kanan pada mini-player bawah untuk Next & Previous lagu dengan umpan balik haptik
            • Pemilih resolusi video langsung saat memutar Video Musik (Auto, 1080p, 720p, 480p, 360p, 240p)
            • Fitur baru: tab Terkait & Komentar di Now Playing, Info Lagu & klik Artis/Album, Smart Shuffle 3 mode, Pitch/Transpose & Vocal Remover (Sing), Heatmap seekbar, Manajemen Playlist & Auto-Sync offline, Kenali Lagu (Shazam), Transfer Spotify, Musik Lokal & Upload, Tema Komunitas + impor JSON, Proxy, Backup Stream HLS, dan sinkronisasi Host Listen Together (Jam)

            v0.3.2-beta — Identitas Logo Orisinal D'Music & Kepatuhan Merek Dagang
            • Mengganti ikon aplikasi (launcher), ikon README, dan badge notifikasi dengan emblem orisinal D'Music (3 bar gelombang harmonik + lengkung D bergradien Indigo-Violet-Rose) yang 100% bebas kemiripan merek dagang pihak ketiga
            • Mengganti pilihan gaya logo menjadi 3 desain orisinal D'Music: D'Music Wave, D'Music Vinyl, dan D'Music Minimal
            • Menambahkan disclaimer independen resmi di dalam aplikasi & README, serta dokumen PRIVACY.md dan NOTICE.md untuk kepatuhan penuh GPL-3.0

            v0.3.1-beta — Scroll 60/120fps, Hapus File Offline & Backup Histori Otomatis
            • Menghilangkan recomposition 30x/detik di seluruh layar saat musik diputar (scroll Setelan, Beranda, Jelajah, Cari, Koleksi super mulus)
            • Optimasi latar belakang Kawarp dengan drawWithCache + contentType & cache asset tema di Setelan
            • Menghapus lagu offline di aplikasi kini otomatis ikut menghapus file fisik hasil unduhan di folder tujuan (Music/D'Music maupun folder kustom)
            • Histori pemutaran & statistik jam dengar kini tersimpan otomatis setiap 15 detik, saat pause/tutup, tampil real-time bersama daftar Terakhir Diputar, serta dibackup otomatis ke Download/DMusic/dmusic_history_backup.json agar tidak hilang saat update/reinstall

            v0.3-beta — Podcast, Pencarian Pintar, Folder Unduhan & Toast Bersih
            • Notifikasi toast mengambang yang simpel & elegan untuk setiap aksi (Download, Favorit, Antrean, Tema, Folder, Riwayat)
            • Pemilih folder hasil unduhan kustom di Setelan (file langsung terlihat di File Manager HP)
            • Perbaikan penuh fitur Podcast: episode & show Podcast kini tampil dan bisa langsung diputar
            • Riwayat Pencarian lokal (ketuk ulang, hapus per item, hapus semua) + peringkat hasil pencarian memprioritaskan lagu Original & Terpopuler di atas remix/cover
            • Smart Autoplay (ala Spotify): rekomendasi lagu selanjutnya otomatis memadukan radio konteks lagu + selera artis & lagu favoritmu tanpa mengulang lagu baru diputar
            • Perbaikan bug ruang kosong berlebih di bagian bawah Setelan, Beranda, Jelajah, Cari, dan Koleksi
            • Perbaikan bug ringkasan changelog lokal agar selalu menampilkan versi terpasang yang benar & pembaruan otomatis memilih versi semver tertinggi

            v0.2-beta — 30 Tema Nyata, Notifikasi Kustom & Auto-Updater Sempurna
            • Auto-Updater simpan APK ke folder Download/DMusic HP dan tidak pernah mengunduh ulang file yang sudah ada
            • Deteksi pembaruan otomatis setiap kali aplikasi dibuka atau kembali aktif (ON_RESUME)
            • Tampilan catatan pembaruan rapi tanpa simbol markdown mentah (#, **, ---, <sub>)
            • Pemeriksaan izin pasang & kompatibilitas tanda tangan APK sebelum instalasi
            • Lirik otomatis berada sedikit di atas tengah layar (agar baris berikutnya mudah terbaca) + tombol Sync cepat saat ter-scroll
            • Seluruh 30 Tema kini punya warna, permukaan, gaya sampul (Vinyl berputar, Full-Bleed, Glass, Neon), dan tata letak yang benar-benar berbeda
            • Kustomisasi Notifikasi Media lengkap: pilih tombol tambahan (Favorit, Acak, Ulangi, -10d/+10d, Tutup) & 5 gaya sampul album notifikasi

            v0.1.1-beta — Penyempurnaan Auto-Updater & Konsistensi APK
            • Konsistensi signing key GitHub Actions & lokal agar pembaruan otomatis berjalan mulus tanpa logout Google
            • Tombol "Lihat detail rilis di GitHub ↗" langsung pada popup pembaruan

            v0.1-beta — Rilis Awal D'Music
            • Streaming YouTube Music native (Opus 48kHz & 256kbps Premium)
            • Lirik Karaoke Wave multi-bahasa, mode Full-Screen Karaoke, Romanisasi & Terjemahan 38 bahasa
            • Mode Video Musik Official (OMV + segmentMap), Mode Offline + Lirik Offline, 10-Band EQ & Studio Hi-Fi
        """.trimIndent()

        internal data class AtomReleaseStub(
            val tag: String,
            val title: String,
            val notes: String,
            val published: String,
        )

        internal fun extractTagFromRedirectUrl(location: String): String? {
            val match = Regex("""/releases/tag/([^/?#\s]+)""").find(location) ?: return null
            return match.groupValues[1].trim().takeIf { it.isNotBlank() }
        }

        internal fun parseApkFromExpandedAssetsHtml(html: String): Pair<String, String>? {
            val match = Regex("""href="(/[^"]+/releases/download/[^"]+/([^"/]+\.apk))"""").find(html) ?: return null
            val path = match.groupValues[1]
            val name = match.groupValues[2]
            return "https://github.com$path" to name
        }

        internal fun parseLatestFromAtomFeed(xml: String): AtomReleaseStub? {
            val entries = Regex("""<entry>([\s\S]*?)</entry>""").findAll(xml).mapNotNull { m ->
                val block = m.groupValues[1]
                val link = Regex("""href="([^"]+/releases/tag/[^"]+)"""").find(block)?.groupValues?.get(1) ?: return@mapNotNull null
                val tag = extractTagFromRedirectUrl(link) ?: return@mapNotNull null
                val title = Regex("""<title>([\s\S]*?)</title>""").find(block)?.groupValues?.get(1)?.trim().orEmpty()
                val updated = Regex("""<updated>([^<]+)</updated>""").find(block)?.groupValues?.get(1)?.take(10).orEmpty()
                val rawContent = Regex("""<content[^>]*>([\s\S]*?)</content>""").find(block)?.groupValues?.get(1).orEmpty()
                val cleanNotes = rawContent
                    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\"")
                    .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("""</li>""", RegexOption.IGNORE_CASE), "\n")
                    .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "• ")
                    .replace(Regex("""<[^>]+>"""), "")
                    .lines().map { it.trim() }.filter { it.isNotBlank() }.joinToString("\n")
                AtomReleaseStub(tag = tag, title = title, notes = cleanNotes, published = updated)
            }.toList()
            return entries.reduceOrNull { best, cur ->
                if (isNewerVersion(cur.tag, best.tag)) cur else best
            }
        }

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

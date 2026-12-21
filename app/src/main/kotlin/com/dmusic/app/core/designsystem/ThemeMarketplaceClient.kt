package com.dmusic.app.core.designsystem

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class CommunityThemeCard(
    val slug: String,
    val name: String,
    val owner: String,
    val imageUrl: String?,
    val downloads: Long,
)

/**
 * Community Theme Marketplace (`themes.aerimusic.app`) & local `.json` theme file importer
 * matching ytm-rs's `src/themes_site.rs` & custom preset installation.
 */
class ThemeMarketplaceClient(
    private val context: Context,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = http.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val customThemesDir: File
        get() = File(context.filesDir, "custom_themes").apply { mkdirs() }

    suspend fun fetchPopularThemes(): List<CommunityThemeCard> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$SITE_BASE/api/themes?sort=popular&official=0&page=0")
            .header("User-Agent", "DMusicAndroid/0.4.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Server tema tidak merespons (HTTP ${resp.code})")
            val body = resp.body?.string().orEmpty()
            parseCommunityCards(body)
        }
    }

    suspend fun installFromMarketplace(slug: String): ThemePreset = withContext(Dispatchers.IO) {
        require(isValidThemeId(slug)) { "ID tema tidak valid" }
        val req = Request.Builder()
            .url("$SITE_BASE/api/themes/$slug/download")
            .header("User-Agent", "DMusicAndroid/0.4.0")
            .get()
            .build()
        val raw = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Gagal mengunduh tema (HTTP ${resp.code})")
            resp.body?.string().orEmpty()
        }
        installThemeJson(raw, fallbackId = slug, preferFallbackId = true)
    }

    suspend fun importFromUri(uri: Uri): ThemePreset = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(MAX_THEME_BYTES + 1)
            var total = 0
            while (total < buf.size) {
                val n = input.read(buf, total, buf.size - total)
                if (n <= 0) break
                total += n
            }
            require(total <= MAX_THEME_BYTES) { "Ukuran berkas tema terlalu besar (maks 512 KB)" }
            buf.copyOf(total)
        } ?: error("Gagal membaca berkas tema")
        installThemeJson(String(bytes, Charsets.UTF_8), fallbackId = "custom-${System.currentTimeMillis()}")
    }

    fun installThemeJson(rawJson: String, fallbackId: String, preferFallbackId: Boolean = false): ThemePreset {
        val obj = json.parseToJsonElement(rawJson).jsonObject
        val parsed = ThemeCatalog.parsePreset(obj)
        val safeFallback = fallbackId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        val safeId = if (preferFallbackId && isValidThemeId(safeFallback)) {
            safeFallback
        } else {
            parsed.id.takeIf(::isValidThemeId) ?: safeFallback
        }
        val finalPreset = parsed.copy(id = safeId)
        val outFile = File(customThemesDir, "$safeId.json")
        outFile.writeText(rawJson)
        return finalPreset
    }

    fun deleteCustomTheme(id: String): Boolean {
        if (!isValidThemeId(id)) return false
        return File(customThemesDir, "$id.json").delete()
    }

    fun installedCustomIds(): Set<String> =
        customThemesDir.listFiles { f -> f.extension == "json" }
            ?.map { it.nameWithoutExtension }
            ?.toSet()
            .orEmpty()

    companion object {
        private const val SITE_BASE = "https://themes.aerimusic.app"
        private const val MAX_THEME_BYTES = 512 * 1024

        internal fun isValidThemeId(id: String): Boolean =
            id.length in 2..64 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }

        internal fun parseCommunityCards(rawJson: String): List<CommunityThemeCard> {
            val parser = Json { ignoreUnknownKeys = true }
            val root = runCatching { parser.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
            val items = root["items"]?.jsonArray ?: return emptyList()
            return items.mapNotNull { el ->
                val o = el.jsonObject
                val slug = o["slug"]?.jsonPrimitive?.contentOrNull?.takeIf(::isValidThemeId) ?: return@mapNotNull null
                val name = o["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: slug
                val ownerObj = o["owner"]?.jsonObject
                val owner = ownerObj?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: ownerObj?.get("login")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val rawImg = o["image"]?.jsonPrimitive?.contentOrNull
                val imgUrl = if (!rawImg.isNullOrBlank() && rawImg.startsWith("/media/")) "$SITE_BASE$rawImg" else null
                val dl = o["downloads"]?.jsonPrimitive?.longOrNull ?: 0L
                CommunityThemeCard(slug = slug, name = name, owner = owner, imageUrl = imgUrl, downloads = dl)
            }.distinctBy { it.slug }.take(24)
        }
    }
}

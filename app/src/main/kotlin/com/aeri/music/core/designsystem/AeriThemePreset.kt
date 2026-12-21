package com.aeri.music.core.designsystem

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.aeri.music.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class BackdropMode { Kawarp, CoverStatic, AccentGradient, Solid, CoverFullbleed }
enum class LyricAlignMode { Left, Center, Right }
enum class AgentAlignMode { Stock, Same, OnlyV1Left }
enum class LyricFillMode { Sweep, Word, Line }
enum class InstrumentalStyle { Note, Dots, Ring, Glyph, Hidden }
enum class CoverShape { Rect, Record }

data class DepthStep(val alpha: Float, val blurDp: Float)

data class AeriThemePreset(
    val id: String,
    val name: String,
    val creators: List<String> = emptyList(),
    val blurb: String = "",
    val accentSpec: String = "cover",
    val bgMode: BackdropMode = BackdropMode.Kawarp,
    val bgSolid: Color = Color(0xFF0C0A0E),
    val bgSolidLight: Color = Color(0xFFF6F4F8),
    val bgNpDim: Float = 0.72f,
    val bgScrim: Float = 0.30f,
    val bgSpeed: Float = 1.0f,
    val bgSaturation: Float = 1.5f,
    // Lyrics tokens
    val lyricFontName: String = "Inter",
    val lyricAlign: LyricAlignMode = LyricAlignMode.Left,
    val agentAlign: AgentAlignMode = AgentAlignMode.Stock,
    val lyricFill: LyricFillMode = LyricFillMode.Sweep,
    val lyricDimAlpha: Float = 0.36f,
    val lyricSungColor: Color? = null,
    val lyricPastSteps: List<DepthStep> = emptyList(),
    val lyricUpcomingSteps: List<DepthStep> = emptyList(),
    val lyricLetterWave: Boolean = true,
    val lyricGlowColor: Color? = null,
    val lyricGlowAlpha: Float = 0.55f,
    val lyricActiveScale: Float = 1.0f,
    val lyricRestScale: Float = 0.96f,
    val lyricRomanPill: Boolean = false,
    val lyricTransPill: Boolean = false,
    val instrumentalStyle: InstrumentalStyle = InstrumentalStyle.Dots,
    // Cover tokens
    val coverShape: CoverShape = CoverShape.Rect,
    val coverRadiusDp: Float = 16f,
    val coverSpinSecs: Float = 0f,
    val coverShadowAlpha: Float = 0.45f,
    // App Chrome tokens
    val appFontName: String = "Inter",
    val cardRadiusDp: Float = 12f,
    val thumbRadiusDp: Float = 8f,
    val panelRadiusDp: Float = 18f,
    val searchRadiusDp: Float = 24f,
    val barAlpha: Float = 0.65f,
    val textColor: Color? = null,
    val textDimColor: Color? = null,
    val menuColor: Color? = null,
    val pageWashColor: Color? = null,
    val pageWashAlpha: Float = 0.0f,
) {
    val staticAccentColor: Color?
        get() = parseHexColor(accentSpec)

    val usesCoverAccent: Boolean
        get() = accentSpec.equals("cover", ignoreCase = true) || staticAccentColor == null
}

object AeriFonts {
    val Inter: FontFamily = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_extrabold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )
    val DmSans: FontFamily = FontFamily(
        Font(R.font.dmsans_regular, FontWeight.Normal),
        Font(R.font.dmsans_medium, FontWeight.Medium),
        Font(R.font.dmsans_semibold, FontWeight.SemiBold),
        Font(R.font.dmsans_bold, FontWeight.Bold),
        Font(R.font.dmsans_bold, FontWeight.ExtraBold),
    )
    val Figtree: FontFamily = FontFamily(
        Font(R.font.figtree_regular, FontWeight.Normal),
        Font(R.font.figtree_medium, FontWeight.Medium),
        Font(R.font.figtree_semibold, FontWeight.SemiBold),
        Font(R.font.figtree_extrabold, FontWeight.Bold),
        Font(R.font.figtree_extrabold, FontWeight.ExtraBold),
    )
    val GoogleSansFlex: FontFamily = FontFamily(
        Font(R.font.googlesansflex_regular, FontWeight.Normal),
        Font(R.font.googlesansflex_medium, FontWeight.Medium),
        Font(R.font.googlesansflex_semibold, FontWeight.SemiBold),
        Font(R.font.googlesansflex_bold, FontWeight.Bold),
        Font(R.font.googlesansflex_bold, FontWeight.ExtraBold),
    )
    val InstrumentSans: FontFamily = FontFamily(
        Font(R.font.instrumentsans_regular, FontWeight.Normal),
        Font(R.font.instrumentsans_medium, FontWeight.Medium),
        Font(R.font.instrumentsans_semibold, FontWeight.SemiBold),
        Font(R.font.instrumentsans_semibold, FontWeight.Bold),
        Font(R.font.instrumentsans_semibold, FontWeight.ExtraBold),
    )

    fun resolve(fontName: String): FontFamily {
        val n = fontName.lowercase()
        return when {
            "serif" in n && "sans" !in n -> FontFamily.Serif
            "mono" in n -> FontFamily.Monospace
            "cursive" in n || "script" in n -> FontFamily.Cursive
            "sansserif" in n || "system" in n -> FontFamily.SansSerif
            "google" in n || "product" in n -> GoogleSansFlex
            "dm sans" in n || "circular" in n || "spotify" in n -> DmSans
            "figtree" in n || "plus jakarta" in n -> Figtree
            "instrument" in n -> InstrumentSans
            "sf pro" in n || "inter" in n || "segoe" in n -> Inter
            else -> Inter
        }
    }
}

object AeriThemeCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val featuredOrder = listOf(
        "aeri", "apple-music", "apple-music-v3", "material3", "spicy-for-ytm",
        "spinning-record", "recover-theme", "expressive", "burn", "glassy-blur",
        "fluent", "lucid", "lyric-glow", "colorful-vocals", "classic",
    )

    fun loadAll(context: Context): List<AeriThemePreset> {
        val files = runCatching { context.assets.list("themes/presets")?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.endsWith(".json") }
        val loaded = files.mapNotNull { fileName ->
            runCatching {
                val raw = context.assets.open("themes/presets/$fileName").bufferedReader().use { it.readText() }
                parsePreset(json.parseToJsonElement(raw).jsonObject)
            }.getOrNull()
        }
        val sorted = loaded.sortedWith(
            compareBy<AeriThemePreset> { p ->
                val idx = featuredOrder.indexOf(p.id)
                if (idx >= 0) idx else 100
            }.thenBy { it.name.lowercase() }
        )
        return sorted.ifEmpty { listOf(AeriThemePreset(id = "aeri", name = "Aeri")) }
    }

    internal fun parsePreset(root: JsonObject): AeriThemePreset {
        val id = root["id"]?.jsonPrimitive?.contentOrNull ?: "aeri"
        val rawName = root["name"]?.jsonPrimitive?.contentOrNull ?: id
        val name = if (id == "aeri") "D'Music" else rawName
        val creators = root["creators"]?.jsonArray?.mapNotNull {
            it.jsonPrimitive.contentOrNull?.let { c -> if (c == "Aeri") "D'Music" else c }
        }.orEmpty()
        val blurb = (root["blurb"]?.jsonPrimitive?.contentOrNull.orEmpty()).replace("Aeri", "D'Music")
        val accentSpec = root["accent"]?.jsonPrimitive?.contentOrNull ?: "cover"

        val bg = root["background"] as? JsonObject
        val bgMode = when (bg?.get("mode")?.jsonPrimitive?.contentOrNull) {
            "kawarp" -> BackdropMode.Kawarp
            "accent_gradient" -> BackdropMode.AccentGradient
            "solid" -> BackdropMode.Solid
            "cover_fullbleed" -> BackdropMode.CoverFullbleed
            "cover_static" -> BackdropMode.CoverStatic
            else -> if (bg?.get("solid") != null && bg["mode"] == null) BackdropMode.Solid else BackdropMode.Kawarp
        }
        val bgSolid = parseHexColor(bg?.get("solid")?.jsonPrimitive?.contentOrNull) ?: Color(0xFF0C0A0E)
        val bgSolidLight = parseHexColor(bg?.get("solid_light")?.jsonPrimitive?.contentOrNull) ?: Color(0xFFF6F4F8)

        val lyr = root["lyrics"] as? JsonObject
        val align = when (lyr?.get("align")?.jsonPrimitive?.contentOrNull) {
            "center" -> LyricAlignMode.Center
            "right" -> LyricAlignMode.Right
            else -> LyricAlignMode.Left
        }
        val agentAlign = when (lyr?.get("agent_align")?.jsonPrimitive?.contentOrNull) {
            "same" -> AgentAlignMode.Same
            "only_v1_left" -> AgentAlignMode.OnlyV1Left
            else -> AgentAlignMode.Stock
        }
        val fill = when (lyr?.get("fill")?.jsonPrimitive?.contentOrNull) {
            "word" -> LyricFillMode.Word
            "line" -> LyricFillMode.Line
            else -> LyricFillMode.Sweep
        }
        val instrumental = when (lyr?.get("instrumental")?.jsonPrimitive?.contentOrNull) {
            "dots" -> InstrumentalStyle.Dots
            "ring" -> InstrumentalStyle.Ring
            "glyph" -> InstrumentalStyle.Glyph
            "hidden" -> InstrumentalStyle.Hidden
            else -> InstrumentalStyle.Dots
        }
        val letterWaveObj = lyr?.get("letter_wave") as? JsonObject
        val letterWaveOn = letterWaveObj?.get("on")?.jsonPrimitive?.booleanOrNull ?: true

        val cov = root["cover"] as? JsonObject
        val coverShape = if (cov?.get("shape")?.jsonPrimitive?.contentOrNull == "record") {
            CoverShape.Record
        } else CoverShape.Rect

        val app = root["app"] as? JsonObject
        val pageWashArr = app?.get("page_wash") as? JsonArray

        return AeriThemePreset(
            id = id,
            name = name,
            creators = creators,
            blurb = blurb,
            accentSpec = accentSpec,
            bgMode = bgMode,
            bgSolid = bgSolid,
            bgSolidLight = bgSolidLight,
            bgNpDim = bg?.get("np_dim")?.jsonPrimitive?.floatOrNull ?: 0.72f,
            bgScrim = bg?.get("scrim")?.jsonPrimitive?.floatOrNull ?: 0.30f,
            bgSpeed = bg?.get("speed")?.jsonPrimitive?.floatOrNull ?: 1.0f,
            bgSaturation = bg?.get("saturation")?.jsonPrimitive?.floatOrNull ?: 1.5f,
            lyricFontName = lyr?.get("font")?.jsonPrimitive?.contentOrNull
                ?: app?.get("font")?.jsonPrimitive?.contentOrNull
                ?: "Inter",
            lyricAlign = align,
            agentAlign = agentAlign,
            lyricFill = fill,
            lyricDimAlpha = lyr?.get("dim_alpha")?.jsonPrimitive?.floatOrNull ?: 0.34f,
            lyricSungColor = parseHexColor(lyr?.get("sung_color")?.jsonPrimitive?.contentOrNull),
            lyricPastSteps = parseDepthSteps(lyr?.get("past") as? JsonArray),
            lyricUpcomingSteps = parseDepthSteps(lyr?.get("upcoming") as? JsonArray),
            lyricLetterWave = letterWaveOn,
            lyricGlowColor = parseHexColor(lyr?.get("glow_color")?.jsonPrimitive?.contentOrNull),
            lyricGlowAlpha = lyr?.get("glow_alpha")?.jsonPrimitive?.floatOrNull ?: 0.55f,
            lyricActiveScale = lyr?.get("active_scale")?.jsonPrimitive?.floatOrNull ?: 1.0f,
            lyricRestScale = lyr?.get("rest_scale")?.jsonPrimitive?.floatOrNull ?: 0.96f,
            lyricRomanPill = lyr?.get("roman_pill")?.jsonPrimitive?.booleanOrNull ?: false,
            lyricTransPill = lyr?.get("trans_pill")?.jsonPrimitive?.booleanOrNull ?: false,
            instrumentalStyle = instrumental,
            coverShape = coverShape,
            coverRadiusDp = cov?.get("radius")?.jsonPrimitive?.floatOrNull ?: 16f,
            coverSpinSecs = cov?.get("spin_secs")?.jsonPrimitive?.floatOrNull ?: 0f,
            coverShadowAlpha = cov?.get("shadow")?.jsonPrimitive?.floatOrNull ?: 0.45f,
            appFontName = app?.get("font")?.jsonPrimitive?.contentOrNull ?: "Inter",
            cardRadiusDp = app?.get("card_radius")?.jsonPrimitive?.floatOrNull ?: 12f,
            thumbRadiusDp = app?.get("thumb_radius")?.jsonPrimitive?.floatOrNull ?: 8f,
            panelRadiusDp = app?.get("panel_radius")?.jsonPrimitive?.floatOrNull ?: 18f,
            searchRadiusDp = app?.get("search_radius")?.jsonPrimitive?.floatOrNull ?: 24f,
            barAlpha = app?.get("bar_alpha")?.jsonPrimitive?.floatOrNull ?: 0.65f,
            textColor = parseHexColor(app?.get("text_color")?.jsonPrimitive?.contentOrNull),
            textDimColor = parseHexColor(app?.get("text_dim")?.jsonPrimitive?.contentOrNull),
            menuColor = parseHexColor(app?.get("menu_color")?.jsonPrimitive?.contentOrNull),
            pageWashColor = parseHexColor(app?.get("page_wash_color")?.jsonPrimitive?.contentOrNull),
            pageWashAlpha = pageWashArr?.firstOrNull()?.jsonPrimitive?.floatOrNull ?: 0f,
        )
    }

    private fun parseDepthSteps(arr: JsonArray?): List<DepthStep> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { elem ->
            val pair = elem as? JsonArray ?: return@mapNotNull null
            val alpha = (pair.getOrNull(0) as? JsonPrimitive)?.floatOrNull ?: return@mapNotNull null
            val blur = (pair.getOrNull(1) as? JsonPrimitive)?.floatOrNull ?: 0f
            DepthStep(alpha = alpha.coerceIn(0f, 1f), blurDp = blur.coerceIn(0f, 12f))
        }
    }
}

fun parseHexColor(raw: String?): Color? {
    if (raw.isNullOrBlank()) return null
    val s = raw.trim().lowercase()
    if (s == "white") return Color.White
    if (s == "black") return Color.Black
    val hex = s.removePrefix("#")
    return when (hex.length) {
        6 -> hex.toLongOrNull(16)?.let { Color(0xFF000000L or it) }
        8 -> hex.toLongOrNull(16)?.let {
            // CSS #RRGGBBAA -> ARGB
            val r = (it shr 24) and 0xFF
            val g = (it shr 16) and 0xFF
            val b = (it shr 8) and 0xFF
            val a = it and 0xFF
            Color((a shl 24) or (r shl 16) or (g shl 8) or b)
        }
        else -> null
    }
}

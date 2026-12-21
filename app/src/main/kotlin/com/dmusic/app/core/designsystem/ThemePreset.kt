package com.dmusic.app.core.designsystem

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.dmusic.app.R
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

enum class BackdropMode { Fluid, CoverStatic, AccentGradient, Solid, CoverFullbleed }
enum class LyricAlignMode { Left, Center, Right }
enum class AgentAlignMode { Stock, Same, OnlyV1Left }
enum class LyricFillMode { Sweep, Word, Line }
enum class InstrumentalStyle { Note, Dots, Ring, Glyph, Hidden }
enum class CoverShape { Rect, Record }
enum class CoverFrameStyle {
    Standard,
    VinylDisc,
    GlassFrame,
    NeonGlow,
    FullBleedCard,
    MaterialExpressive,
    CinemaFrame,
}

data class DepthStep(val alpha: Float, val blurDp: Float)

private data class ThemeVisualSpec(
    val accentHex: String,
    val bgHex: String,
    val surfaceHex: String,
    val lightBgHex: String = "#F6F4F8",
    val frameStyle: CoverFrameStyle = CoverFrameStyle.Standard,
    val backdropOverride: BackdropMode? = null,
    val coverRadiusDp: Float? = null,
    val cardRadiusDp: Float? = null,
    val borderAlpha: Float = 0.08f,
    val secondaryGlowHex: String? = null,
)

data class ThemePreset(
    val id: String,
    val name: String,
    val creators: List<String> = emptyList(),
    val blurb: String = "",
    val accentSpec: String = "cover",
    val bgMode: BackdropMode = BackdropMode.Fluid,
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
    val coverFrameStyle: CoverFrameStyle = CoverFrameStyle.Standard,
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
    val borderAlpha: Float = 0.08f,
    val secondaryGlowColor: Color? = null,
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

object AppFonts {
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

object ThemeCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val featuredOrder = listOf(
        "aeri", "apple-music", "apple-music-v3", "material3", "spicy-for-ytm",
        "spinning-record", "recover-theme", "expressive", "burn", "glassy-blur",
        "fluent", "lucid", "lyric-glow", "colorful-vocals", "classic",
    )

    fun loadAll(context: Context): List<ThemePreset> {
        val assetFiles = runCatching { context.assets.list("themes/presets")?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.endsWith(".json") }
        val builtIns = assetFiles.mapNotNull { fileName ->
            runCatching {
                val raw = context.assets.open("themes/presets/$fileName").bufferedReader().use { it.readText() }
                parsePreset(json.parseToJsonElement(raw).jsonObject)
            }.getOrNull()
        }
        val customDir = java.io.File(context.filesDir, "custom_themes")
        val customPresets = customDir.listFiles { f -> f.extension == "json" }?.mapNotNull { file ->
            runCatching {
                parsePreset(json.parseToJsonElement(file.readText()).jsonObject)
                    .copy(id = file.nameWithoutExtension)
            }.getOrNull()
        }.orEmpty()

        val merged = (builtIns + customPresets).distinctBy { it.id }
        val sorted = merged.sortedWith(
            compareBy<ThemePreset> { p ->
                val idx = featuredOrder.indexOf(p.id)
                if (idx >= 0) idx else 100
            }.thenBy { it.name.lowercase() }
        )
        return sorted.ifEmpty { listOf(ThemePreset(id = "aeri", name = "D'Music")) }
    }

    internal fun parsePreset(root: JsonObject): ThemePreset {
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
            "kawarp" -> BackdropMode.Fluid
            "accent_gradient" -> BackdropMode.AccentGradient
            "solid" -> BackdropMode.Solid
            "cover_fullbleed" -> BackdropMode.CoverFullbleed
            "cover_static" -> BackdropMode.CoverStatic
            else -> if (bg?.get("solid") != null && bg["mode"] == null) BackdropMode.Solid else BackdropMode.Fluid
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
        val spec = visualSignatureFor(id)
        val rawCoverShape = if (cov?.get("shape")?.jsonPrimitive?.contentOrNull == "record" || spec?.frameStyle == CoverFrameStyle.VinylDisc) {
            CoverShape.Record
        } else CoverShape.Rect

        val app = root["app"] as? JsonObject
        val pageWashArr = app?.get("page_wash") as? JsonArray

        // Preserve custom/community JSON theme colors when id isn't one of the 30 curated built-in themes!
        val resolvedAccentSpec = when {
            id == "aeri" || id == "dynamic-background" -> "cover"
            spec != null -> spec.accentHex
            else -> accentSpec
        }
        val resolvedBgSolid = spec?.let { parseHexColor(it.bgHex) } ?: bgSolid
        val resolvedSurface = spec?.let { parseHexColor(it.surfaceHex) } ?: parseHexColor(app?.get("menu_color")?.jsonPrimitive?.contentOrNull)
        val resolvedLightBg = spec?.let { parseHexColor(it.lightBgHex) } ?: bgSolidLight
        val resolvedBgMode = if (bg?.get("mode") != null) bgMode else (spec?.backdropOverride ?: bgMode)

        return ThemePreset(
            id = id,
            name = name,
            creators = creators,
            blurb = blurb,
            accentSpec = resolvedAccentSpec,
            bgMode = resolvedBgMode,
            bgSolid = resolvedBgSolid,
            bgSolidLight = resolvedLightBg,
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
            lyricGlowColor = parseHexColor(lyr?.get("glow_color")?.jsonPrimitive?.contentOrNull) ?: spec?.let { parseHexColor(it.accentHex) } ?: parseHexColor(resolvedAccentSpec),
            lyricGlowAlpha = lyr?.get("glow_alpha")?.jsonPrimitive?.floatOrNull ?: 0.55f,
            lyricActiveScale = lyr?.get("active_scale")?.jsonPrimitive?.floatOrNull ?: 1.0f,
            lyricRestScale = lyr?.get("rest_scale")?.jsonPrimitive?.floatOrNull ?: 0.96f,
            lyricRomanPill = lyr?.get("roman_pill")?.jsonPrimitive?.booleanOrNull ?: false,
            lyricTransPill = lyr?.get("trans_pill")?.jsonPrimitive?.booleanOrNull ?: false,
            instrumentalStyle = instrumental,
            coverShape = rawCoverShape,
            coverFrameStyle = spec?.frameStyle ?: if (rawCoverShape == CoverShape.Record) CoverFrameStyle.VinylDisc else CoverFrameStyle.Standard,
            coverRadiusDp = spec?.coverRadiusDp ?: cov?.get("radius")?.jsonPrimitive?.floatOrNull ?: 16f,
            coverSpinSecs = cov?.get("spin_secs")?.jsonPrimitive?.floatOrNull ?: if (rawCoverShape == CoverShape.Record) 18f else 0f,
            coverShadowAlpha = cov?.get("shadow")?.jsonPrimitive?.floatOrNull ?: 0.45f,
            appFontName = app?.get("font")?.jsonPrimitive?.contentOrNull ?: "Inter",
            cardRadiusDp = spec?.cardRadiusDp ?: app?.get("card_radius")?.jsonPrimitive?.floatOrNull ?: 12f,
            thumbRadiusDp = app?.get("thumb_radius")?.jsonPrimitive?.floatOrNull ?: 8f,
            panelRadiusDp = spec?.cardRadiusDp?.plus(4f) ?: app?.get("panel_radius")?.jsonPrimitive?.floatOrNull ?: 18f,
            searchRadiusDp = app?.get("search_radius")?.jsonPrimitive?.floatOrNull ?: 24f,
            barAlpha = app?.get("bar_alpha")?.jsonPrimitive?.floatOrNull ?: 0.65f,
            borderAlpha = spec?.borderAlpha ?: 0.12f,
            secondaryGlowColor = spec?.let { parseHexColor(it.secondaryGlowHex) },
            textColor = parseHexColor(app?.get("text_color")?.jsonPrimitive?.contentOrNull),
            textDimColor = parseHexColor(app?.get("text_dim")?.jsonPrimitive?.contentOrNull),
            menuColor = resolvedSurface,
            pageWashColor = parseHexColor(app?.get("page_wash_color")?.jsonPrimitive?.contentOrNull),
            pageWashAlpha = pageWashArr?.firstOrNull()?.jsonPrimitive?.floatOrNull ?: 0f,
        )
    }

    /**
     * Curated visual identity for every single one of the 30 themes so switching themes immediately
     * transforms palette, surface tone, backdrop style, corner geometry, glass borders, and cover framing!
     */
    private fun visualSignatureFor(id: String): ThemeVisualSpec? = when (id) {
        "aeri" -> ThemeVisualSpec("#FF3048", "#0C0A0E", "#17141D", "#F7F4F9", CoverFrameStyle.Standard, BackdropMode.Fluid, 18f, 14f, 0.08f, "#7C3AED")
        "apple-music" -> ThemeVisualSpec("#FA2D48", "#09080C", "#1B1720", "#FAF5F6", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 14f, 16f, 0.16f, "#FF6B8A")
        "apple-music-v3" -> ThemeVisualSpec("#FF375F", "#0D0B12", "#201C26", "#F8F6FA", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 22f, 20f, 0.22f, "#BF5AF2")
        "ad-nextgen" -> ThemeVisualSpec("#FA243C", "#050507", "#18181C", "#F6F6F8", CoverFrameStyle.GlassFrame, BackdropMode.CoverStatic, 20f, 16f, 0.14f, "#1DB954")
        "material3" -> ThemeVisualSpec("#FFB4A9", "#1A1110", "#291D1B", "#FFF8F6", CoverFrameStyle.MaterialExpressive, BackdropMode.AccentGradient, 28f, 24f, 0.14f, "#E6BEAC")
        "expressive" -> ThemeVisualSpec("#D0BCFF", "#141022", "#231B38", "#F7F2FF", CoverFrameStyle.MaterialExpressive, BackdropMode.Fluid, 30f, 26f, 0.18f, "#F472B6")
        "spicy-for-ytm" -> ThemeVisualSpec("#FF4D8D", "#120814", "#221126", "#FFF5F8", CoverFrameStyle.NeonGlow, BackdropMode.Fluid, 20f, 18f, 0.22f, "#FFB703")
        "spinning-record" -> ThemeVisualSpec("#F59E0B", "#120E09", "#221A11", "#FDF8F0", CoverFrameStyle.VinylDisc, BackdropMode.AccentGradient, 999f, 16f, 0.14f, "#D97706")
        "recover-theme" -> ThemeVisualSpec("#38BDF8", "#070B12", "#111A26", "#F0F8FF", CoverFrameStyle.FullBleedCard, BackdropMode.CoverFullbleed, 10f, 12f, 0.16f, "#0284C7")
        "burn" -> ThemeVisualSpec("#FF6D00", "#170904", "#281108", "#FFF6F0", CoverFrameStyle.NeonGlow, BackdropMode.Fluid, 16f, 14f, 0.20f, "#DC2626")
        "clarity-theme" -> ThemeVisualSpec("#1DB954", "#08120C", "#112118", "#F2FBF5", CoverFrameStyle.GlassFrame, BackdropMode.AccentGradient, 20f, 18f, 0.16f, "#10B981")
        "classic" -> ThemeVisualSpec("#FF3048", "#0B0B0D", "#161619", "#F5F5F7", CoverFrameStyle.CinemaFrame, BackdropMode.Solid, 10f, 10f, 0.10f, "#991B1B")
        "colorful-vocals" -> ThemeVisualSpec("#C084FC", "#0F0A1A", "#1C1330", "#F8F5FF", CoverFrameStyle.NeonGlow, BackdropMode.Fluid, 22f, 18f, 0.20f, "#38BDF8")
        "darky" -> ThemeVisualSpec("#FF5C77", "#000000", "#111114", "#F4F4F6", CoverFrameStyle.CinemaFrame, BackdropMode.Solid, 12f, 12f, 0.12f, "#881337")
        "dynamic-background" -> ThemeVisualSpec("#60A5FA", "#08101C", "#121F33", "#F0F6FF", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 22f, 18f, 0.16f, "#A78BFA")
        "eblp" -> ThemeVisualSpec("#A78BFA", "#0D0B18", "#19152B", "#F6F3FF", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 20f, 18f, 0.16f, "#EC4899")
        "fluent" -> ThemeVisualSpec("#00B4D8", "#0E1621", "#182433", "#F0F7FC", CoverFrameStyle.GlassFrame, BackdropMode.AccentGradient, 8f, 10f, 0.20f, "#0284C7")
        "glassy-blur" -> ThemeVisualSpec("#7DD3FC", "#09131B", "#142433", "#F0FAFF", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 18f, 18f, 0.26f, "#38BDF8")
        "lucid" -> ThemeVisualSpec("#818CF8", "#0B0E1E", "#161B36", "#F2F4FF", CoverFrameStyle.NeonGlow, BackdropMode.Fluid, 18f, 18f, 0.22f, "#22D3EE")
        "lyric-glow" -> ThemeVisualSpec("#67D9FF", "#050A12", "#0E1826", "#EEF9FF", CoverFrameStyle.NeonGlow, BackdropMode.Fluid, 18f, 16f, 0.24f, "#3B82F6")
        "minimal" -> ThemeVisualSpec("#E4E4E7", "#000000", "#0D0D0F", "#FFFFFF", CoverFrameStyle.FullBleedCard, BackdropMode.Solid, 6f, 8f, 0.14f, "#52525B")
        "minimalism-music" -> ThemeVisualSpec("#A1A1AA", "#09090B", "#141417", "#FAFAFA", CoverFrameStyle.CinemaFrame, BackdropMode.Solid, 8f, 8f, 0.12f, "#3F3F46")
        "modern-player" -> ThemeVisualSpec("#2DD4BF", "#071414", "#102424", "#EFFCF9", CoverFrameStyle.GlassFrame, BackdropMode.AccentGradient, 24f, 20f, 0.18f, "#0D9488")
        "opacity-based-karaoke" -> ThemeVisualSpec("#F472B6", "#140A12", "#241320", "#FFF5FA", CoverFrameStyle.FullBleedCard, BackdropMode.CoverFullbleed, 16f, 16f, 0.15f, "#DB2777")
        "spotifont" -> ThemeVisualSpec("#22C55E", "#0A100C", "#142018", "#F0FDF4", CoverFrameStyle.CinemaFrame, BackdropMode.Solid, 8f, 10f, 0.10f, "#15803D")
        "spotlight" -> ThemeVisualSpec("#FACC15", "#121007", "#211D0E", "#FEFCE8", CoverFrameStyle.NeonGlow, BackdropMode.AccentGradient, 18f, 16f, 0.20f, "#CA8A04")
        "sustain" -> ThemeVisualSpec("#34D399", "#071410", "#10261E", "#ECFDF5", CoverFrameStyle.GlassFrame, BackdropMode.Fluid, 20f, 18f, 0.16f, "#059669")
        "thejosueps-equal-tweaks-id" -> ThemeVisualSpec("#FB7185", "#160A10", "#27131D", "#FFF1F2", CoverFrameStyle.MaterialExpressive, BackdropMode.AccentGradient, 26f, 22f, 0.16f, "#E11D48")
        "wolfthee-theme-bytm" -> ThemeVisualSpec("#F97316", "#080706", "#171411", "#FFF7ED", CoverFrameStyle.CinemaFrame, BackdropMode.Solid, 6f, 8f, 0.14f, "#EA580C")
        "youtube-tv-theme" -> ThemeVisualSpec("#FF0033", "#0B0B0D", "#1A1A1E", "#F8F8FA", CoverFrameStyle.CinemaFrame, BackdropMode.CoverStatic, 18f, 14f, 0.14f, "#B91C1C")
        else -> null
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

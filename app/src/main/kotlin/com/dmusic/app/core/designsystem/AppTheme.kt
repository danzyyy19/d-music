package com.dmusic.app.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dmusic.app.core.vault.AppFontChoice
import com.dmusic.app.core.vault.AppLanguage
import com.dmusic.app.core.vault.ThemeAppearanceMode

data class AppVisuals(
    val preset: ThemePreset,
    val isLight: Boolean,
    val isSongDynamic: Boolean,
    val accent: Color,
    val accentOnDark: Color,
    val onAccent: Color,
    val danger: Color,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val text: Color,
    val textDim: Color,
    val textFaint: Color,
    val appFont: FontFamily,
    val lyricFont: FontFamily,
    val albumColors: AlbumColors,
)

val LocalAppVisuals = staticCompositionLocalOf {
    AppVisuals(
        preset = ThemePreset(id = "aeri", name = "D'Music"),
        isLight = false,
        isSongDynamic = false,
        accent = Color(0xFFFF3048),
        accentOnDark = Color(0xFFFF6B7A),
        onAccent = Color.White,
        danger = Color(0xFFFF8A80),
        background = Color(0xFF0C0A0E),
        surface = Color(0xFF17141B),
        surfaceElevated = Color(0xFF231E29),
        text = Color(0xFFF2F0F5),
        textDim = Color(0xFFB2ACBA),
        textFaint = Color(0xFF827C8C),
        appFont = FontFamily.SansSerif,
        lyricFont = FontFamily.SansSerif,
        albumColors = AlbumColors(),
    )
}

@Composable
fun AppTheme(
    preset: ThemePreset,
    appearanceMode: ThemeAppearanceMode,
    appLanguage: AppLanguage,
    appFontChoice: AppFontChoice = AppFontChoice.FollowTheme,
    lyricFontChoice: AppFontChoice = AppFontChoice.FollowTheme,
    dynamicAlbumAccent: Boolean,
    albumColors: AlbumColors,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val lightMode = when (appearanceMode) {
        ThemeAppearanceMode.Light -> true
        ThemeAppearanceMode.Dark, ThemeAppearanceMode.SongDynamic -> false
        ThemeAppearanceMode.System -> !systemDark
    }
    val songDynamic = appearanceMode == ThemeAppearanceMode.SongDynamic

    val rawAccent = when {
        songDynamic -> albumColors.primary
        preset.staticAccentColor != null -> preset.staticAccentColor!!
        dynamicAlbumAccent && preset.usesCoverAccent -> albumColors.primary
        else -> Color(0xFFFF3048)
    }

    // Ensure high legibility on both dark and light surfaces
    val accentOnDark = if (luminance(rawAccent) < 0.36f) {
        blendColor(rawAccent, Color.White, 0.38f)
    } else rawAccent
    val accentOnLight = if (luminance(rawAccent) > 0.50f) {
        blendColor(rawAccent, Color(0xFF14121A), 0.36f)
    } else rawAccent
    val activeAccent = if (lightMode) accentOnLight else accentOnDark
    val onAccent = if (luminance(activeAccent) > 0.56f) Color(0xFF121016) else Color.White
    val danger = if (lightMode) Color(0xFFC62828) else Color(0xFFFF8A80)

    val bg = when {
        lightMode -> preset.bgSolidLight
        songDynamic -> blendColor(preset.bgSolid, albumColors.deepBase, 0.50f)
        else -> preset.bgSolid
    }
    val surface = when {
        lightMode -> blendColor(Color.White, rawAccent, 0.03f)
        songDynamic -> blendColor(bg, albumColors.secondary, 0.24f)
        else -> preset.menuColor ?: blendColor(bg, rawAccent, 0.10f)
    }
    val surfaceElevated = when {
        lightMode -> blendColor(Color(0xFFEFEDF3), rawAccent, 0.06f)
        songDynamic -> blendColor(surface, albumColors.primary, 0.16f)
        else -> blendColor(surface, rawAccent, 0.14f)
    }
    val text = if (lightMode) Color(0xFF141218) else (preset.textColor ?: Color(0xFFF4F2F8))
    val textDim = if (lightMode) Color(0xFF524E5B) else (preset.textDimColor ?: Color(0xFFB8B2C2))
    val textFaint = if (lightMode) Color(0xFF767080) else Color(0xFF8A8396)

    val appFont = if (appFontChoice == AppFontChoice.FollowTheme) {
        AppFonts.resolve(preset.appFontName)
    } else {
        AppFonts.resolve(appFontChoice.fontKey)
    }
    val lyricFont = if (lyricFontChoice == AppFontChoice.FollowTheme) {
        AppFonts.resolve(preset.lyricFontName)
    } else {
        AppFonts.resolve(lyricFontChoice.fontKey)
    }

    val visuals = AppVisuals(
        preset = preset,
        isLight = lightMode,
        isSongDynamic = songDynamic,
        accent = activeAccent,
        accentOnDark = accentOnDark,
        onAccent = onAccent,
        danger = danger,
        background = bg,
        surface = surface,
        surfaceElevated = surfaceElevated,
        text = text,
        textDim = textDim,
        textFaint = textFaint,
        appFont = appFont,
        lyricFont = lyricFont,
        albumColors = albumColors,
    )

    val colorScheme = if (lightMode) {
        lightColorScheme(
            primary = activeAccent,
            onPrimary = onAccent,
            secondary = activeAccent.copy(alpha = 0.85f),
            background = bg,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textDim,
        )
    } else {
        darkColorScheme(
            primary = accentOnDark,
            onPrimary = onAccent,
            secondary = accentOnDark.copy(alpha = 0.85f),
            background = bg,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textDim,
        )
    }

    val typography = Typography(
        displaySmall = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
        headlineMedium = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
        headlineSmall = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
        titleLarge = TextStyle(fontFamily = appFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
        titleMedium = TextStyle(fontFamily = appFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontFamily = appFont, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        labelMedium = TextStyle(fontFamily = appFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    )

    val strings = AppLocalization.forLanguage(appLanguage)

    CompositionLocalProvider(
        LocalAppVisuals provides visuals,
        LocalAppStrings provides strings,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = appFont),
                content = content,
            )
        }
    }
}

private fun blendColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

private fun luminance(c: Color): Float = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue

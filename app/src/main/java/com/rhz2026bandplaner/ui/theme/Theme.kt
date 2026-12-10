package com.rhz2026bandplaner.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeValidator
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ExtendedFestivalColors(
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val signingSurface: Color,
    val onSigningSurface: Color,
    val pauseContainer: Color,
    val onPauseContainer: Color,
    val conflictBorder: Color,
    val inactiveIcon: Color,
    val linkColor: Color,
    val spotifyBrand: Color = SpotifyBrandGreen,
    val onSpotifyBrand: Color = OnSpotifyBrandGreen,
)

private val DefaultLightExtendedColors = ThemePreset.DEFAULT_ROCKHARZ.lightColors.toExtendedFestivalColors(isDark = false)

val LocalExtendedFestivalColors = staticCompositionLocalOf { DefaultLightExtendedColors }

fun parseHexColorOrFallback(hex: String, fallback: Color): Color {
    if (!ThemeValidator.isValidHexColor(hex)) return fallback
    return try {
        val clean = hex.removePrefix("#")
        val rgb = clean.toLong(16)
        Color(0xFF000000L or rgb)
    } catch (_: Exception) {
        fallback
    }
}

private fun contrastRatio(c1: Color, c2: Color): Float {
    val l1 = c1.luminance()
    val l2 = c2.luminance()
    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
}

fun pickContrastingColor(
    background: Color,
    preferred: Color? = null,
    minContrast: Float = 4.5f,
    lightFallback: Color = Color(0xFFFFFFFF),
    darkFallback: Color = Color(0xFF101010),
): Color {
    if (preferred != null && contrastRatio(preferred, background) >= minContrast) {
        return preferred
    }
    return if (contrastRatio(lightFallback, background) >= contrastRatio(darkFallback, background)) {
        lightFallback
    } else {
        darkFallback
    }
}

fun ColorSet.toMaterialColorScheme(isDark: Boolean): ColorScheme {
    val fallbackSet = if (isDark) ThemePreset.DEFAULT_ROCKHARZ.darkColors else ThemePreset.DEFAULT_ROCKHARZ.lightColors
    val bg = parseHexColorOrFallback(background, parseHexColorOrFallback(fallbackSet.background, Color.Black))
    val sf = parseHexColorOrFallback(surface, parseHexColorOrFallback(fallbackSet.surface, Color.DarkGray))
    val primaryTextColor = parseHexColorOrFallback(primaryText, parseHexColorOrFallback(fallbackSet.primaryText, Color.White))
    val secondaryTextColor = parseHexColorOrFallback(secondaryText, parseHexColorOrFallback(fallbackSet.secondaryText, Color.LightGray))
    val accentColor = parseHexColorOrFallback(accent, parseHexColorOrFallback(fallbackSet.accent, Color.Green))
    val warningColor = parseHexColorOrFallback(warning, parseHexColorOrFallback(fallbackSet.warning, Color.Yellow))
    val errorColor = parseHexColorOrFallback(error, parseHexColorOrFallback(fallbackSet.error, Color.Red))

    val onPrimary = pickContrastingColor(accentColor)
    val primaryContainer = if (isDark) lerp(bg, accentColor, 0.16f) else lerp(sf, accentColor, 0.14f)
    val onPrimaryContainer = pickContrastingColor(primaryContainer, preferred = primaryTextColor)

    val secondaryContainer = if (isDark) lerp(sf, accentColor, 0.20f) else lerp(bg, accentColor, 0.18f)
    val onSecondaryContainer = pickContrastingColor(
        background = secondaryContainer,
        preferred = accentColor,
        lightFallback = primaryTextColor,
        darkFallback = primaryTextColor,
    ).let { candidate ->
        if (contrastRatio(candidate, secondaryContainer) >= 4.5f) candidate
        else pickContrastingColor(secondaryContainer)
    }

    val surfaceVariant = if (isDark) lerp(sf, primaryTextColor, 0.08f) else lerp(bg, accentColor, 0.08f)
    val onSurfaceVariant = pickContrastingColor(surfaceVariant, preferred = secondaryTextColor)

    val tertiaryContainer = if (isDark) lerp(bg, warningColor, 0.24f) else lerp(sf, warningColor, 0.15f)
    val onTertiaryContainer = pickContrastingColor(tertiaryContainer, preferred = primaryTextColor)

    val errorContainer = if (isDark) lerp(bg, errorColor, 0.25f) else lerp(sf, errorColor, 0.14f)
    val onErrorContainer = pickContrastingColor(errorContainer, preferred = primaryTextColor)
    val onError = pickContrastingColor(errorColor)
    val onTertiary = pickContrastingColor(warningColor)

    val containerLow = if (isDark) lerp(bg, sf, 0.55f) else lerp(sf, bg, 0.35f)
    val containerHigh = if (isDark) lerp(sf, accentColor, 0.10f) else lerp(sf, bg, 0.55f)
    val containerHighest = if (isDark) lerp(sf, accentColor, 0.15f) else lerp(bg, accentColor, 0.10f)
    val outline = secondaryTextColor.copy(alpha = 0.45f)
    val outlineVariant = secondaryTextColor.copy(alpha = 0.22f)

    return if (isDark) {
        darkColorScheme(
            primary = accentColor,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accentColor,
            onSecondary = onPrimary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = warningColor,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bg,
            onBackground = primaryTextColor,
            surface = sf,
            onSurface = primaryTextColor,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = bg,
            surfaceContainerLow = containerLow,
            surfaceContainer = sf,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            error = errorColor,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
        )
    } else {
        lightColorScheme(
            primary = accentColor,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = accentColor,
            onSecondary = onPrimary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = warningColor,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = bg,
            onBackground = primaryTextColor,
            surface = sf,
            onSurface = primaryTextColor,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainerLowest = sf,
            surfaceContainerLow = containerLow,
            surfaceContainer = sf,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            error = errorColor,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
        )
    }
}

fun ColorSet.toExtendedFestivalColors(isDark: Boolean): ExtendedFestivalColors {
    val fallbackSet = if (isDark) ThemePreset.DEFAULT_ROCKHARZ.darkColors else ThemePreset.DEFAULT_ROCKHARZ.lightColors
    val bg = parseHexColorOrFallback(background, parseHexColorOrFallback(fallbackSet.background, Color.Black))
    val sf = parseHexColorOrFallback(surface, parseHexColorOrFallback(fallbackSet.surface, Color.DarkGray))
    val primaryTextColor = parseHexColorOrFallback(primaryText, parseHexColorOrFallback(fallbackSet.primaryText, Color.White))
    val secondaryTextColor = parseHexColorOrFallback(secondaryText, parseHexColorOrFallback(fallbackSet.secondaryText, Color.LightGray))
    val accentColor = parseHexColorOrFallback(accent, parseHexColorOrFallback(fallbackSet.accent, Color.Green))
    val warningColor = parseHexColorOrFallback(warning, parseHexColorOrFallback(fallbackSet.warning, Color.Yellow))

    val warningContainer = if (isDark) lerp(bg, warningColor, 0.24f) else lerp(sf, warningColor, 0.15f)
    val onWarningContainer = pickContrastingColor(warningContainer, preferred = primaryTextColor)
    val onWarning = pickContrastingColor(warningColor)

    val signingSurface = if (isDark) lerp(sf, accentColor, 0.10f) else lerp(sf, bg, 0.72f)
    val onSigningSurface = pickContrastingColor(signingSurface, preferred = primaryTextColor)

    val pauseContainer = if (isDark) lerp(bg, accentColor, 0.24f) else accentColor
    val onPauseContainer = pickContrastingColor(
        background = pauseContainer,
        preferred = if (isDark) primaryTextColor else Color.White,
    )

    return ExtendedFestivalColors(
        warning = warningColor,
        onWarning = onWarning,
        warningContainer = warningContainer,
        onWarningContainer = onWarningContainer,
        signingSurface = signingSurface,
        onSigningSurface = onSigningSurface,
        pauseContainer = pauseContainer,
        onPauseContainer = onPauseContainer,
        conflictBorder = warningColor,
        inactiveIcon = secondaryTextColor.copy(alpha = 0.72f),
        linkColor = accentColor,
    )
}

@Composable
fun RockharzPlanerTheme(
    themePreset: ThemePreset = ThemePreset.DEFAULT_ROCKHARZ,
    darkTheme: Boolean = isSystemInDarkTheme(),
    applySystemBars: Boolean = true,
    content: @Composable () -> Unit,
) {
    val activeColorSet = if (darkTheme) themePreset.darkColors else themePreset.lightColors
    val colorScheme = activeColorSet.toMaterialColorScheme(isDark = darkTheme)
    val extendedColors = activeColorSet.toExtendedFestivalColors(isDark = darkTheme)

    if (applySystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        @Suppress("DEPRECATION")
                        window.statusBarColor = colorScheme.primaryContainer.toArgb()
                        @Suppress("DEPRECATION")
                        window.navigationBarColor = colorScheme.background.toArgb()
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalExtendedFestivalColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}

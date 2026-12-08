package com.rhz2026bandplaner.data

import kotlin.math.max
import kotlin.math.min

sealed class ThemeValidationResult {
    data class Success(
        val validTheme: ThemePreset,
        val warnings: List<String> = emptyList(),
    ) : ThemeValidationResult()

    data class Error(
        val errors: List<String>,
        val warnings: List<String> = emptyList(),
    ) : ThemeValidationResult()
}

/**
 * UI-unabhängige Theme-Validierung und Kontrastberechnung nach WCAG (Relative Luminanz).
 *
 * Kontrastverhältnis-Formel (WCAG 2.1):
 * (L1 + 0.05) / (L2 + 0.05), wobei L1 die hellere und L2 die dunklere relative Luminanz ist.
 * Zielkontrast für normalen Text: mindestens 4.5:1.
 *
 * Unterscheidung:
 * - Fehler (Error): Ungültige Hex-Codes, fehlende Pflichtfelder, doppelte Theme-IDs.
 * - Warnung (Warning): Kontrast unter 4.5:1. Warnungen beeinträchtigen die Nutzbarkeit nicht.
 */
object ThemeValidator {

    private val HEX_COLOR_REGEX = Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

    fun isValidHexColor(color: String?): Boolean {
        if (color.isNullOrBlank()) return false
        return HEX_COLOR_REGEX.matches(color)
    }

    private fun parseRgbNormalized(colorHex: String): Triple<Double, Double, Double> {
        require(isValidHexColor(colorHex)) { "Ungültiger Hex-Farbwert: '$colorHex'" }
        val clean = colorHex.removePrefix("#")
        val (rHex, gHex, bHex) = if (clean.length == 6) {
            Triple(clean.substring(0, 2), clean.substring(2, 4), clean.substring(4, 6))
        } else {
            Triple(clean.substring(2, 4), clean.substring(4, 6), clean.substring(6, 8))
        }
        return Triple(
            rHex.toInt(16) / 255.0,
            gHex.toInt(16) / 255.0,
            bHex.toInt(16) / 255.0
        )
    }

    fun calculateRelativeLuminance(colorHex: String): Double {
        val (r, g, b) = parseRgbNormalized(colorHex)
        fun linearize(c: Double): Double {
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val rLin = linearize(r)
        val gLin = linearize(g)
        val bLin = linearize(b)
        return 0.2126 * rLin + 0.7152 * gLin + 0.0722 * bLin
    }

    fun calculateContrastRatio(color1Hex: String, color2Hex: String): Double {
        val l1 = calculateRelativeLuminance(color1Hex)
        val l2 = calculateRelativeLuminance(color2Hex)
        val maxL = max(l1, l2)
        val minL = min(l1, l2)
        val ratio = (maxL + 0.05) / (minL + 0.05)
        // Runden auf 2 Nachkommastellen für präzise WCAG-Vergleiche
        return Math.round(ratio * 100.0) / 100.0
    }

    fun validateColorSet(
        colorSet: ColorSet,
        paletteName: String,
    ): Pair<List<String>, List<String>> {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val colorsMap = mapOf(
            "background" to colorSet.background,
            "surface" to colorSet.surface,
            "primaryText" to colorSet.primaryText,
            "secondaryText" to colorSet.secondaryText,
            "accent" to colorSet.accent,
            "warning" to colorSet.warning,
            "error" to colorSet.error
        )

        for ((role, hex) in colorsMap) {
            if (!isValidHexColor(hex)) {
                errors.add("[$paletteName] Ungültiger Hex-Farbwert für '$role': '$hex'")
            }
        }

        if (errors.isNotEmpty()) {
            return Pair(errors, warnings)
        }

        val textRoles = listOf("primaryText", "secondaryText", "accent", "warning", "error")
        val bgRoles = listOf("background", "surface")

        for (tRole in textRoles) {
            val tHex = colorsMap[tRole]!!
            for (bgRole in bgRoles) {
                val bgHex = colorsMap[bgRole]!!
                val ratio = calculateContrastRatio(tHex, bgHex)
                if (ratio < 4.5) {
                    warnings.add("[$paletteName] Niedriger WCAG-Kontrast ($ratio:1 < 4.5:1) für '$tRole' ($tHex) auf '$bgRole' ($bgHex).")
                }
            }
        }

        return Pair(errors, warnings)
    }

    fun validateTheme(theme: ThemePreset): ThemeValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (theme.themeId.isBlank()) {
            errors.add("Theme hat eine leere 'themeId'.")
        }
        if (theme.name.isBlank()) {
            errors.add("Theme '${theme.themeId}' hat einen leeren Namen.")
        }
        if (theme.festivalYearRef != null && (theme.festivalYearRef < 2000 || theme.festivalYearRef > 2100)) {
            errors.add("Theme '${theme.themeId}' hat ein ungültiges Referenzjahr (${theme.festivalYearRef}).")
        }

        val (lErrors, lWarnings) = validateColorSet(theme.lightColors, "Light Palette")
        errors.addAll(lErrors)
        warnings.addAll(lWarnings)

        val (dErrors, dWarnings) = validateColorSet(theme.darkColors, "Dark Palette")
        errors.addAll(dErrors)
        warnings.addAll(dWarnings)

        return if (errors.isNotEmpty()) {
            ThemeValidationResult.Error(errors = errors, warnings = warnings)
        } else {
            ThemeValidationResult.Success(validTheme = theme, warnings = warnings)
        }
    }

    fun validateThemes(themes: List<ThemePreset>): List<String> {
        val issues = mutableListOf<String>()
        val duplicateIds = themes.map { it.themeId }.groupingBy { it }.eachCount().filter { it.value > 1 }
        duplicateIds.forEach { (id, count) ->
            issues.add("Doppelte Theme-ID '$id' ($count Mal) gefunden.")
        }
        for (theme in themes) {
            val res = validateTheme(theme)
            if (res is ThemeValidationResult.Error) {
                issues.addAll(res.errors.map { "[Theme ${theme.themeId}] $it" })
            }
        }
        return issues
    }

    fun resolveActiveTheme(
        settings: UserThemeSettings,
        viewedYear: Int,
        availableThemes: List<ThemePreset>,
        defaultTheme: ThemePreset = ThemePreset.DEFAULT_ROCKHARZ,
    ): ThemePreset {
        return when (settings.selectionMode) {
            ThemeSelectionMode.CUSTOM_COLORS -> {
                if (settings.customLightColors != null && settings.customDarkColors != null) {
                    ThemePreset(
                        themeId = "theme_custom_user",
                        name = "Benutzerdefiniert",
                        festivalYearRef = null,
                        lightColors = settings.customLightColors,
                        darkColors = settings.customDarkColors
                    )
                } else {
                    defaultTheme
                }
            }
            ThemeSelectionMode.MANUAL_PRESET -> {
                if (!settings.manualPresetId.isNullOrBlank()) {
                    availableThemes.find { it.themeId == settings.manualPresetId } ?: defaultTheme
                } else {
                    defaultTheme
                }
            }
            ThemeSelectionMode.AUTOMATIC -> {
                availableThemes.find { it.festivalYearRef == viewedYear } ?: defaultTheme
            }
        }
    }
}

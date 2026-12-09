package com.rhz2026bandplaner.data

import java.util.Locale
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
 * Vorgaben:
 * - Hex-Farbformat: Ausschließlich 6-stelliges #RRGGBB-Format.
 * - Kontrastverhältnis-Formel (WCAG 2.1): (L1 + 0.05) / (L2 + 0.05).
 * - Zielkontrast für normalen Text: mindestens 4.5:1.
 * - Kontrastverhältnisse werden für den Vergleich mit 4,5 NICHT gerundet; Rundung erfolgt nur für die Anzeige.
 * - Unterscheidung: Formale Farbfehler führen zu Error, während Kontrastunterschreitungen nur Warning erzeugen.
 */
object ThemeValidator {

    private val STRICT_HEX_6_REGEX = Regex("^#[0-9a-fA-F]{6}$")

    fun isValidHexColor(color: String?): Boolean {
        if (color == null) return false
        return STRICT_HEX_6_REGEX.matches(color)
    }

    private fun parseRgbNormalized(colorHex: String): Triple<Double, Double, Double> {
        val clean = colorHex.removePrefix("#")
        require(clean.length == 6) { "Ungültiger Hex-Farbwert: '$colorHex' (erwartet: #RRGGBB)" }
        val r = clean.substring(0, 2).toInt(16) / 255.0
        val g = clean.substring(2, 4).toInt(16) / 255.0
        val b = clean.substring(4, 6).toInt(16) / 255.0
        return Triple(r, g, b)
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
        // Exakter ungerundeter Double-Wert für Vergleiche
        return (maxL + 0.05) / (minL + 0.05)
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
                    val formattedRatio = String.format(Locale.US, "%.2f", ratio)
                    warnings.add("[$paletteName] Niedriger WCAG-Kontrast ($formattedRatio:1 < 4.5:1) für '$tRole' ($tHex) auf '$bgRole' ($bgHex).")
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
        yearThemePresetId: String? = null,
    ): ThemePreset {
        val duplicateThemeIds = availableThemes.map { it.themeId }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        val validThemes = availableThemes.filter { it.themeId !in duplicateThemeIds && validateTheme(it) is ThemeValidationResult.Success }

        return when (settings.selectionMode) {
            ThemeSelectionMode.CUSTOM_COLORS -> {
                val resolvedLight = if (settings.customLightColors != null) {
                    val (lErr, _) = validateColorSet(settings.customLightColors, "Custom Light")
                    if (lErr.isEmpty()) settings.customLightColors else defaultTheme.lightColors
                } else defaultTheme.lightColors

                val resolvedDark = if (settings.customDarkColors != null) {
                    val (dErr, _) = validateColorSet(settings.customDarkColors, "Custom Dark")
                    if (dErr.isEmpty()) settings.customDarkColors else defaultTheme.darkColors
                } else defaultTheme.darkColors

                ThemePreset(
                    themeId = "theme_custom_user",
                    name = "Benutzerdefiniert",
                    festivalYearRef = null,
                    lightColors = resolvedLight,
                    darkColors = resolvedDark
                )
            }
            ThemeSelectionMode.MANUAL_PRESET -> {
                if (!settings.manualPresetId.isNullOrBlank()) {
                    if (settings.manualPresetSnapshot != null &&
                        settings.manualPresetSnapshot.themeId == settings.manualPresetId &&
                        validateTheme(settings.manualPresetSnapshot) is ThemeValidationResult.Success
                    ) {
                        settings.manualPresetSnapshot
                    } else {
                        validThemes.find { it.themeId == settings.manualPresetId } ?: defaultTheme
                    }
                } else {
                    defaultTheme
                }
            }
            ThemeSelectionMode.AUTOMATIC -> {
                if (!yearThemePresetId.isNullOrBlank()) {
                    val explicitTheme = validThemes.find { it.themeId == yearThemePresetId }
                    if (explicitTheme != null) return explicitTheme
                }
                val matching = validThemes.filter { it.festivalYearRef == viewedYear }
                if (matching.size == 1) {
                    matching.first()
                } else {
                    defaultTheme
                }
            }
        }
    }
}

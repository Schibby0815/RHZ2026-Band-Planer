package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeValidationResult
import com.rhz2026bandplaner.data.ThemeValidator
import com.rhz2026bandplaner.data.UserThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeValidationTest {

    // 1. Bekannte gültige und ungültige Farbwerte
    @Test
    fun testHexColorValidation_validAndInvalidHexStrings() {
        assertTrue(ThemeValidator.isValidHexColor("#FFFFFF"))
        assertTrue(ThemeValidator.isValidHexColor("#000000"))
        assertTrue(ThemeValidator.isValidHexColor("#1A241A"))

        assertFalse(ThemeValidator.isValidHexColor("#FF0000FF")) // 8-stelliges ARGB ist ungültig (nur #RRGGBB erlaubt)
        assertFalse(ThemeValidator.isValidHexColor("FFFFFF")) // Missing '#'
        assertFalse(ThemeValidator.isValidHexColor("#FFF")) // 3-digit short hex not allowed
        assertFalse(ThemeValidator.isValidHexColor("#12345")) // 5 digits
        assertFalse(ThemeValidator.isValidHexColor("invalid"))
        assertFalse(ThemeValidator.isValidHexColor(""))
        assertFalse(ThemeValidator.isValidHexColor(null))
    }

    // 2. Schwarz auf Weiß und Weiß auf Schwarz: Kontrast 21:1
    @Test
    fun testContrastRatio_blackOnWhite_andWhiteOnBlack_equals21To1() {
        val blackOnWhite = ThemeValidator.calculateContrastRatio("#000000", "#FFFFFF")
        assertEquals("Schwarz auf Weiß muss exakt Kontrast 21:1 aufweisen", 21.0, blackOnWhite, 0.01)

        val whiteOnBlack = ThemeValidator.calculateContrastRatio("#FFFFFF", "#000000")
        assertEquals("Weiß auf Schwarz muss exakt Kontrast 21:1 aufweisen", 21.0, whiteOnBlack, 0.01)
    }

    // 3. Identische Farben: Kontrast 1:1
    @Test
    fun testContrastRatio_identicalColors_equals1To1() {
        val whiteOnWhite = ThemeValidator.calculateContrastRatio("#FFFFFF", "#FFFFFF")
        assertEquals("Weiß auf Weiß muss exakt Kontrast 1:1 aufweisen", 1.0, whiteOnWhite, 0.01)

        val blackOnBlack = ThemeValidator.calculateContrastRatio("#000000", "#000000")
        assertEquals("Schwarz auf Schwarz muss exakt Kontrast 1:1 aufweisen", 1.0, blackOnBlack, 0.01)
    }

    // 4. Lesbare und nicht ausreichend kontrastreiche Farbpaletten
    @Test
    fun testPaletteValidation_highAndLowContrast() {
        val highContrastLight = ColorSet(
            background = "#FFFFFF",
            surface = "#F4F4F4",
            primaryText = "#000000",
            secondaryText = "#333333",
            accent = "#005500",
            warning = "#883300",
            error = "#880000"
        )
        val (errorsHigh, warningsHigh) = ThemeValidator.validateColorSet(highContrastLight, "High Contrast")
        assertTrue("Keine Fehler bei gültigen Hex-Codes erwartet", errorsHigh.isEmpty())
        assertTrue("Keine Kontrast-Warnungen bei hoher Lesbarkeit erwartet", warningsHigh.isEmpty())

        val lowContrastLight = ColorSet(
            background = "#FFFFFF",
            surface = "#FFFFFF",
            primaryText = "#E0E0E0", // Sehr helles Grau auf Weiß -> Kontrast ca. 1.25:1 < 4.5:1
            secondaryText = "#CCCCCC",
            accent = "#FFFFFF",
            warning = "#FFFFFF",
            error = "#FFFFFF"
        )
        val (errorsLow, warningsLow) = ThemeValidator.validateColorSet(lowContrastLight, "Low Contrast")
        assertTrue("Formale Hex-Codes sind gültig", errorsLow.isEmpty())
        assertFalse("Unzureichender Kontrast muss Warnungen erzeugen", warningsLow.isEmpty())
        assertTrue("Warnung muss geringen Kontrast melden", warningsLow.any { it.contains("Niedriger WCAG-Kontrast") })
    }

    // 5. Automatisches Jahresdesign
    @Test
    fun testThemeSelection_automaticYearDesign() {
        val theme2026 = ThemePreset("theme_2026", "Theme 2026", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val theme2027 = ThemePreset("theme_2027", "Theme 2027", 2027, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themes = listOf(theme2026, theme2027)

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC)

        val active2026 = ThemeValidator.resolveActiveTheme(settings, 2026, themes)
        assertEquals("In 2026 muss theme_2026 automatisch gewählt werden", "theme_2026", active2026.themeId)

        val active2027 = ThemeValidator.resolveActiveTheme(settings, 2027, themes)
        assertEquals("In 2027 muss theme_2027 automatisch gewählt werden", "theme_2027", active2027.themeId)
    }

    // 6. Manuelles Preset über mehrere Jahreswechsel hinweg
    @Test
    fun testThemeSelection_manualPresetPersistsAcrossYearSwitches() {
        val theme2026 = ThemePreset("theme_2026", "Theme 2026", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val theme2027 = ThemePreset("theme_2027", "Theme 2027", 2027, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themes = listOf(theme2026, theme2027)

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.MANUAL_PRESET, manualPresetId = "theme_2026")

        val selected2026 = ThemeValidator.resolveActiveTheme(settings, 2026, themes)
        assertEquals("theme_2026 gewählt", "theme_2026", selected2026.themeId)

        val selected2027 = ThemeValidator.resolveActiveTheme(settings, 2027, themes)
        assertEquals("Manuell gewähltes Theme 'theme_2026' bleibt auch beim Wechsel auf 2027 aktiv", "theme_2026", selected2027.themeId)

        val selected2028 = ThemeValidator.resolveActiveTheme(settings, 2028, themes)
        assertEquals("Manuell gewähltes Theme bleibt auch in 2028 aktiv", "theme_2026", selected2028.themeId)
    }

    // 7. Benutzerdefinierte Farben über mehrere Jahreswechsel hinweg
    @Test
    fun testThemeSelection_customColorsPersistAcrossYearSwitches() {
        val customLight = ColorSet("#001122", "#002244", "#FFFFFF", "#DDDDDD", "#00FF00", "#FFCC00", "#FF0000")
        val customDark = ColorSet("#000511", "#001122", "#EEEEEE", "#CCCCCC", "#00CC00", "#FFAA00", "#CC0000")

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = customLight,
            customDarkColors = customDark
        )

        val themes = listOf(ThemePreset("theme_2026", "Theme 2026", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors))

        val activeIn2026 = ThemeValidator.resolveActiveTheme(settings, 2026, themes)
        assertEquals("Benutzerdefiniertes Light-Farbschema muss aktiv sein", customLight, activeIn2026.lightColors)

        val activeIn2027 = ThemeValidator.resolveActiveTheme(settings, 2027, themes)
        assertEquals("Benutzerdefiniertes Light-Farbschema muss auch beim Jahreswechsel auf 2027 erhalten bleiben", customLight, activeIn2027.lightColors)
    }

    // 8. Wiederherstellung des Automatik-Modus
    @Test
    fun testThemeSelection_restoringAutomaticModeRestoresYearTheme() {
        val theme2026 = ThemePreset("theme_2026", "Theme 2026", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val theme2027 = ThemePreset("theme_2027", "Theme 2027", 2027, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themes = listOf(theme2026, theme2027)

        val manualSettings = UserThemeSettings(selectionMode = ThemeSelectionMode.MANUAL_PRESET, manualPresetId = "theme_2026")
        assertEquals("Manuelles Theme aktiv in 2027", "theme_2026", ThemeValidator.resolveActiveTheme(manualSettings, 2027, themes).themeId)

        // Rückkehr zu Automatik
        val autoSettings = manualSettings.copy(selectionMode = ThemeSelectionMode.AUTOMATIC)
        assertEquals("Rückkehr zu Automatik stellt automatisch das Theme von 2027 wieder her", "theme_2027", ThemeValidator.resolveActiveTheme(autoSettings, 2027, themes).themeId)
    }

    // 9. Fehlendes Jahresdesign
    @Test
    fun testThemeSelection_missingYearDesign_fallsBackToDefaultRockharz() {
        val themes = listOf(ThemePreset("theme_2026", "Theme 2026", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors))

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC)

        val activeIn2099 = ThemeValidator.resolveActiveTheme(settings, 2099, themes)
        assertNotNull("Sicheres Standarddesign muss geliefert werden", activeIn2099)
        assertEquals("Muss auf DEFAULT_ROCKHARZ zurückfallen", ThemePreset.DEFAULT_ROCKHARZ.themeId, activeIn2099.themeId)
    }

    // 10. Unabhängige Hell-/Dunkel-Paletten
    @Test
    fun testThemeValidation_independentLightAndDarkPalettes() {
        val validLight = ColorSet("#FFFFFF", "#F0F0F0", "#000000", "#333333", "#008800", "#CC6600", "#CC0000")
        val invalidDark = ColorSet("#000000", "#111111", "#FFFFFF", "INVALID_HEX", "#00FF00", "#FFAA00", "#FF0000")

        val theme = ThemePreset("theme_test", "Test Theme", 2026, validLight, invalidDark)

        val res = ThemeValidator.validateTheme(theme)
        assertTrue("Theme mit ungültiger Dark-Palette muss abgelehnt werden", res is ThemeValidationResult.Error)
        val err = res as ThemeValidationResult.Error
        assertTrue("Fehler muss ungültige Dark Palette erwähnen", err.errors.any { it.contains("Dark Palette") && it.contains("INVALID_HEX") })
    }
}

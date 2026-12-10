package com.rhz2026bandplaner

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.DarkThemeMode
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeSettingsManager
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.ui.ColorRoleField
import com.rhz2026bandplaner.ui.CustomColorEditorState
import com.rhz2026bandplaner.ui.ThemeSaveAction
import com.rhz2026bandplaner.ui.ThemeSaveConfirmationState
import com.rhz2026bandplaner.ui.getHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumentierungstests für Phase 06B:
 * 1. Manifest-Prüfung der Portrait-Ausrichtung für MainActivity (inkl. Detailansicht, Zoom & Theme-Editor).
 * 2. Produktive CustomColorEditorState-Prüfung aller 7 Farbrollen in Hell- und Dunkelmodus
 *    inkl. Speichern und erneutem Laden über echte Android SharedPreferences (isoliert).
 * 3. Produktiver Bestätigungsfluss für Kontrastwarnung („Weiter bearbeiten“ & „Trotzdem speichern“),
 *    Persistierung, Neustart-Reload und Rückkehr zum Standard-/Jahresdesign auf echten Android-Prefs.
 */
@RunWith(AndroidJUnit4::class)
class ThemeEditorAndOrientationAndroidTest {

    private lateinit var context: Context

    companion object {
        private const val ISOLATED_THEME_TEST_PREFS = "test_isolated_theme_editor_06b_prefs"
    }

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(ISOLATED_THEME_TEST_PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun mainActivityManifest_enforcesPortraitOrientation() {
        val component = ComponentName(context, MainActivity::class.java)
        val activityInfo = context.packageManager.getActivityInfo(component, 0)
        assertEquals(
            "MainActivity muss im Manifest fest auf Hochformat (portrait) konfiguriert sein",
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            activityInfo.screenOrientation,
        )
    }

    @Test
    fun customColorEditorState_allSevenRolesLightAndDark_persistAcrossSaveAndReopen() {
        val prefs = context.getSharedPreferences(ISOLATED_THEME_TEST_PREFS, Context.MODE_PRIVATE)

        val initialLight = ColorSet(
            background = "#EAF4F8",
            surface = "#F7F0FA",
            primaryText = "#14262E",
            secondaryText = "#3E5863",
            accent = "#005F73",
            warning = "#9A4D00",
            error = "#B71C1C",
        )
        val initialDark = ColorSet(
            background = "#091820",
            surface = "#142B36",
            primaryText = "#F2E9D5",
            secondaryText = "#A4BAC4",
            accent = "#FFC672",
            warning = "#FFB74D",
            error = "#FF5252",
        )

        val state = CustomColorEditorState(
            initialLightColors = initialLight,
            initialDarkColors = initialDark,
            initialDarkPalette = false,
            initialSelectedField = ColorRoleField.ACCENT,
        )

        // Simuliert eine dauerhafte Regenbogen-Callback-Bindung über Rollen- & Moduswechsel hinweg
        val rainbowHueCallback: (Float) -> Unit = { hue -> state.updateHue(hue) }

        // 1. Nicht-Akzent-Rollen per Farbton ändern -> Akzentfarbe darf nicht betroffen sein
        val accentLightBefore = state.draftCustomLight.accent
        for (field in ColorRoleField.entries.filter { it != ColorRoleField.ACCENT }) {
            state.selectField(field)
            val beforeHex = state.currentHex
            rainbowHueCallback((field.ordinal * 45f + 25f) % 360f)
            assertNotEquals("Farbtonänderung auf $field (Hell) muss HEX ändern", beforeHex, state.currentHex)
            assertEquals("Akzentfarbe (Hell) darf bei Bearbeitung von $field nicht verändert werden", accentLightBefore, state.draftCustomLight.accent)
        }

        // 2. Gleiches im Dunkelmodus prüfen
        state.selectPaletteMode(true)
        val accentDarkBefore = state.draftCustomDark.accent
        for (field in ColorRoleField.entries.filter { it != ColorRoleField.ACCENT }) {
            state.selectField(field)
            val beforeHex = state.currentHex
            rainbowHueCallback((field.ordinal * 45f + 140f) % 360f)
            assertNotEquals("Farbtonänderung auf $field (Dunkel) muss HEX ändern", beforeHex, state.currentHex)
            assertEquals("Akzentfarbe (Dunkel) darf bei Bearbeitung von $field nicht verändert werden", accentDarkBefore, state.draftCustomDark.accent)
        }

        // 3. Danach valide WCAG-Farben in allen 7 Hell- und 7 Dunkelrollen setzen, speichern und neu öffnen
        val savedLightMap = mapOf(
            ColorRoleField.BACKGROUND to "#F0F6F2",
            ColorRoleField.SURFACE to "#FFFFFF",
            ColorRoleField.PRIMARY_TEXT to "#112219",
            ColorRoleField.SECONDARY_TEXT to "#365445",
            ColorRoleField.ACCENT to "#145D3A",
            ColorRoleField.WARNING to "#964B00",
            ColorRoleField.ERROR to "#B31919",
        )
        state.selectPaletteMode(false)
        savedLightMap.forEach { (field, hex) ->
            state.selectField(field)
            state.updateHexInput(hex)
        }

        val savedDarkMap = mapOf(
            ColorRoleField.BACKGROUND to "#0B1612",
            ColorRoleField.SURFACE to "#162621",
            ColorRoleField.PRIMARY_TEXT to "#EDF5F1",
            ColorRoleField.SECONDARY_TEXT to "#A4BDB2",
            ColorRoleField.ACCENT to "#5CD99A",
            ColorRoleField.WARNING to "#FFC05C",
            ColorRoleField.ERROR to "#FF6B6B",
        )
        state.selectPaletteMode(true)
        savedDarkMap.forEach { (field, hex) ->
            state.selectField(field)
            state.updateHexInput(hex)
        }

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = state.draftCustomLight,
            customDarkColors = state.draftCustomDark,
            darkThemeMode = DarkThemeMode.DARK,
        )
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)
        assertTrue(ThemeSettingsManager.validateForSave(settings, themes).isValid)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, settings, themes))

        val loaded = ThemeSettingsManager.loadSettings(prefs)
        val reloaded = loaded.settings
        val reopened = CustomColorEditorState(
            initialLightColors = reloaded.customLightColors!!,
            initialDarkColors = reloaded.customDarkColors!!,
            initialDarkPalette = false,
            initialSelectedField = ColorRoleField.ACCENT,
        )

        savedLightMap.forEach { (field, hex) ->
            assertEquals("Hell $field", hex, reopened.draftCustomLight.getHex(field))
        }
        savedDarkMap.forEach { (field, hex) ->
            assertEquals("Dunkel $field", hex, reopened.draftCustomDark.getHex(field))
        }
    }

    @Test
    fun confirmedLowContrastCustomTheme_persistsAndReloadsWithoutFallbackOnAndroidPrefs() {
        val prefs = context.getSharedPreferences(ISOLATED_THEME_TEST_PREFS, Context.MODE_PRIVATE)
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)

        val lowContrastLight = ThemePreset.DEFAULT_ROCKHARZ.lightColors.copy(
            background = "#FFFFFF",
            primaryText = "#E0E0E0",
            accent = "#35B71C",
        )
        val lowContrastDark = ThemePreset.DEFAULT_ROCKHARZ.darkColors.copy(
            background = "#121212",
            primaryText = "#242424",
            accent = "#202820",
        )
        val lowContrastSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = lowContrastLight,
            customDarkColors = lowContrastDark,
            darkThemeMode = DarkThemeMode.DARK,
        )

        val validation = ThemeSettingsManager.validateForSave(lowContrastSettings, themes)
        assertTrue(validation.canSave)
        assertTrue(validation.requiresContrastConfirmation)

        // Ohne Bestätigung abgelehnt, mit Bestätigung dauerhaft gespeichert
        assertEquals(false, ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, themes, allowContrastWarnings = false))
        assertTrue(ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, themes, allowContrastWarnings = true))

        // Nach Neustart unverändert geladen und aufgelöst (kein Fallback auf DEFAULT_ROCKHARZ)
        val loaded = ThemeSettingsManager.loadSettings(prefs)
        assertEquals(false, loaded.hadCorruptedSettings)
        assertEquals(lowContrastSettings, loaded.settings)

        val resolved = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loaded.settings,
            viewedYear = 2027,
            availableThemes = themes,
            hadCorruptedSettings = loaded.hadCorruptedSettings,
        )
        assertEquals("theme_custom_user", resolved.themeId)
        assertEquals(lowContrastLight, resolved.lightColors)
        assertEquals(lowContrastDark, resolved.darkColors)

        // Rückkehr zum Standard-/Jahresdesign jederzeit möglich
        val restoredAutomatic = UserThemeSettings(
            selectionMode = ThemeSelectionMode.AUTOMATIC,
            darkThemeMode = DarkThemeMode.DARK,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, restoredAutomatic, themes))
        val reloadedAutomatic = ThemeSettingsManager.loadSettings(prefs)
        assertEquals(false, reloadedAutomatic.hadCorruptedSettings)
        assertEquals(ThemeSelectionMode.AUTOMATIC, reloadedAutomatic.settings.selectionMode)
    }

    @Test
    fun contrastWarningConfirmationFlow_continueEditingAndSaveAnywayOnAndroidPrefs() {
        val prefs = context.getSharedPreferences(ISOLATED_THEME_TEST_PREFS, Context.MODE_PRIVATE)
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)
        val confirmationState = ThemeSaveConfirmationState()

        val lowContrastLight = ThemePreset.DEFAULT_ROCKHARZ.lightColors.copy(
            background = "#FFFFFF",
            primaryText = "#E0E0E0",
            accent = "#35B71C",
        )
        val lowContrastDark = ThemePreset.DEFAULT_ROCKHARZ.darkColors.copy(
            background = "#121212",
            primaryText = "#242424",
            accent = "#202820",
        )
        val lowContrastSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = lowContrastLight,
            customDarkColors = lowContrastDark,
            darkThemeMode = DarkThemeMode.DARK,
        )

        val validation = ThemeSettingsManager.validateForSave(lowContrastSettings, themes)
        assertTrue(validation.canSave)
        assertTrue(validation.requiresContrastConfirmation)

        var savedCount = 0
        var lastAllowWarnings: Boolean? = null

        // 1. Speichern antippen -> Sicherheitsabfrage öffnet, noch kein Speichervorgang
        val action = confirmationState.onSaveClicked(validation) { allowWarnings ->
            savedCount++
            lastAllowWarnings = allowWarnings
        }
        assertEquals(ThemeSaveAction.REQUIRE_CONTRAST_CONFIRMATION, action)
        assertTrue(confirmationState.showContrastWarningDialog)
        assertEquals(0, savedCount)
        assertFalse(prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))

        // 2. „Weiter bearbeiten“ schließt den Dialog ohne zu speichern
        confirmationState.onContinueEditing()
        assertFalse(confirmationState.showContrastWarningDialog)
        assertEquals(0, savedCount)
        assertFalse(prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))

        // 3. Erneut „Speichern“ -> „Trotzdem speichern“ speichert dauerhaft
        confirmationState.onSaveClicked(validation) { _ -> savedCount++ }
        assertTrue(confirmationState.showContrastWarningDialog)
        val confirmed = confirmationState.onConfirmSaveAnyway(validation) { allowWarnings ->
            savedCount++
            lastAllowWarnings = allowWarnings
            assertTrue(ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, themes, allowContrastWarnings = allowWarnings))
        }
        assertTrue(confirmed)
        assertFalse(confirmationState.showContrastWarningDialog)
        assertEquals(1, savedCount)
        assertEquals(true, lastAllowWarnings)

        // 4. Neustart-Reload über echte Android SharedPreferences -> Design bleibt erhalten
        val reloaded = ThemeSettingsManager.loadSettings(prefs)
        assertFalse(reloaded.hadCorruptedSettings)
        assertEquals(lowContrastLight, reloaded.settings.customLightColors)
        assertEquals(lowContrastDark, reloaded.settings.customDarkColors)

        // 5. Ungültiger HEX-Code bleibt auch bei erzwungener Bestätigung gesperrt
        val invalidHex = lowContrastSettings.copy(customLightColors = lowContrastLight.copy(accent = "#ZZ12"))
        val invalidValidation = ThemeSettingsManager.validateForSave(invalidHex, themes)
        assertFalse(invalidValidation.canSave)
        assertFalse(confirmationState.onConfirmSaveAnyway(invalidValidation) { savedCount++ })
        assertEquals(1, savedCount)
    }
}

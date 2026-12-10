package com.rhz2026bandplaner

import android.content.SharedPreferences
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.DarkThemeMode
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeSettingsManager
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.ui.ColorRoleField
import com.rhz2026bandplaner.ui.CustomColorEditorState
import com.rhz2026bandplaner.ui.ThemeEditorControlsMath
import com.rhz2026bandplaner.ui.ThemeSaveAction
import com.rhz2026bandplaner.ui.ThemeSaveConfirmationState
import com.rhz2026bandplaner.ui.getHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gezielte Unit- und Regressionstests für den Theme-Editor (Phase 06B):
 * - Produktive Zustandsverwaltung (CustomColorEditorState) für alle 7 Farbrollen in Hell & Dunkel
 * - Kein Überschreiben der Akzentfarbe oder anderer Rollen bei Farbton-/Regenbogenänderungen
 * - Synchronisation von Farbton, Sättigung, Helligkeit, HEX-Eingabe, Swatches und Vorlagen
 * - Speichern und erneutes Laden aller 14 Farbwerte (7 Hell + 7 Dunkel)
 * - Scroll-Pfeile und Regenbogen-Offset-Berechnung
 */
class Phase06BThemeEditorControlsTest {

    private val saturatedLightColors = ColorSet(
        background = "#EAF4F8",
        surface = "#F7F0FA",
        primaryText = "#14262E",
        secondaryText = "#3E5863",
        accent = "#005F73",
        warning = "#9A4D00",
        error = "#B71C1C",
    )

    private val saturatedDarkColors = ColorSet(
        background = "#091820",
        surface = "#142B36",
        primaryText = "#F2E9D5",
        secondaryText = "#A4BAC4",
        accent = "#FFC672",
        warning = "#FFB74D",
        error = "#FF5252",
    )

    @Test
    fun scrollArrowVisibility_hidesBothWhenNoOverflow_andAutoHidesAtBoundaries() {
        assertEquals(false to false, ThemeEditorControlsMath.computeScrollArrowVisibility(scrollValue = 0, maxValue = 0))

        val atStart = ThemeEditorControlsMath.computeScrollArrowVisibility(scrollValue = 0, maxValue = 500)
        assertFalse("Linker Pfeil muss am Anfang ausgeblendet sein", atStart.first)
        assertTrue("Rechter Pfeil muss am Anfang sichtbar sein", atStart.second)

        val inMiddle = ThemeEditorControlsMath.computeScrollArrowVisibility(scrollValue = 250, maxValue = 500)
        assertTrue("Linker Pfeil muss in der Mitte sichtbar sein", inMiddle.first)
        assertTrue("Rechter Pfeil muss in der Mitte sichtbar sein", inMiddle.second)

        val atEnd = ThemeEditorControlsMath.computeScrollArrowVisibility(scrollValue = 500, maxValue = 500)
        assertTrue("Linker Pfeil muss am Ende sichtbar sein", atEnd.first)
        assertFalse("Rechter Pfeil muss am Ende ausgeblendet sein", atEnd.second)
    }

    @Test
    fun scrollArrowStep_clampsCleanlyToValidRange() {
        assertEquals(260, ThemeEditorControlsMath.computeNextScrollOffset(0, 600, 260))
        assertEquals(600, ThemeEditorControlsMath.computeNextScrollOffset(500, 600, 260))
        assertEquals(0, ThemeEditorControlsMath.computeNextScrollOffset(100, 600, -260))
        assertEquals(0, ThemeEditorControlsMath.computeNextScrollOffset(50, 0, 260))
    }

    @Test
    fun interactiveRainbowHueBar_mapsTapAndDragOffsetsAccuratelyAndClampsOutOfBounds() {
        val width = 360f
        assertEquals(0f, ThemeEditorControlsMath.calculateHueFromOffset(0f, width), 0.01f)
        assertEquals(120f, ThemeEditorControlsMath.calculateHueFromOffset(120f, width), 0.01f)
        assertEquals(180f, ThemeEditorControlsMath.calculateHueFromOffset(180f, width), 0.01f)
        assertEquals(240f, ThemeEditorControlsMath.calculateHueFromOffset(240f, width), 0.01f)
        assertEquals(360f, ThemeEditorControlsMath.calculateHueFromOffset(360f, width), 0.01f)

        assertEquals(0f, ThemeEditorControlsMath.calculateHueFromOffset(-45f, width), 0.01f)
        assertEquals(360f, ThemeEditorControlsMath.calculateHueFromOffset(500f, width), 0.01f)
        assertEquals(0f, ThemeEditorControlsMath.calculateHueFromOffset(100f, 0f), 0.01f)

        assertEquals(0f, ThemeEditorControlsMath.calculateHueFraction(-10f), 0.001f)
        assertEquals(0.5f, ThemeEditorControlsMath.calculateHueFraction(180f), 0.001f)
        assertEquals(1f, ThemeEditorControlsMath.calculateHueFraction(360f), 0.001f)
    }

    @Test
    fun hsvAndHexSynchronization_roundTripsAcrossPrimaryAndCustomColors() {
        assertEquals("#FF0000", ThemeEditorControlsMath.hsvToHex(0f, 1f, 1f))
        assertEquals("#00FF00", ThemeEditorControlsMath.hsvToHex(120f, 1f, 1f))
        assertEquals("#0000FF", ThemeEditorControlsMath.hsvToHex(240f, 1f, 1f))
        assertEquals("#00FFFF", ThemeEditorControlsMath.hsvToHex(180f, 1f, 1f))
        assertEquals("#FF00FF", ThemeEditorControlsMath.hsvToHex(300f, 1f, 1f))
        assertEquals("#FFFF00", ThemeEditorControlsMath.hsvToHex(60f, 1f, 1f))

        val samples = listOf("#1B5E20", "#FFC672", "#8E0000", "#005F73", "#6A1B9A", "#145388", "#FFFFFF", "#07161C")
        samples.forEach { hex ->
            val hsv = ThemeEditorControlsMath.hexToHsv(hex)
            val roundTripped = ThemeEditorControlsMath.hsvToHex(hsv[0], hsv[1], hsv[2])
            assertEquals("HSV/HEX-Synchronisation muss für $hex stabil bleiben", hex, roundTripped)
        }
    }

    @Test
    fun customColorEditorState_hueChangeUpdatesOnlySelectedRoleInActivePalette_allSevenRolesLightAndDark() {
        // Testet explizit alle 7 Farbrollen getrennt im Hell- und Dunkelmodus
        for (isDark in listOf(false, true)) {
            val state = CustomColorEditorState(
                initialLightColors = saturatedLightColors,
                initialDarkColors = saturatedDarkColors,
                initialDarkPalette = isDark,
                initialSelectedField = ColorRoleField.ACCENT,
            )
            // Simuliert einen dauerhaft einmalig gebundenen pointerInput-Callback
            val persistentRainbowCallback: (Float) -> Unit = { newHue -> state.updateHue(newHue) }

            val targetHues = mapOf(
                ColorRoleField.BACKGROUND to 15f,
                ColorRoleField.SURFACE to 65f,
                ColorRoleField.PRIMARY_TEXT to 115f,
                ColorRoleField.SECONDARY_TEXT to 165f,
                ColorRoleField.ACCENT to 215f,
                ColorRoleField.WARNING to 265f,
                ColorRoleField.ERROR to 315f,
            )

            for (field in ColorRoleField.entries) {
                val otherPaletteBefore = if (isDark) state.draftCustomLight else state.draftCustomDark
                val activePaletteBefore = state.activePalette

                state.selectField(field)
                assertEquals(
                    "Beim Rollenwechsel muss der bisherige HEX-Wert für $field geladen werden",
                    activePaletteBefore.getHex(field),
                    state.hexInputText,
                )
                assertEquals(activePaletteBefore.getHex(field), state.currentHex)

                val newHue = targetHues.getValue(field)
                val expectedHex = ThemeEditorControlsMath.hsvToHex(newHue, state.saturation, state.brightness)

                // Farbton über den persistenten Regenbogen-Callback ändern
                persistentRainbowCallback(newHue)

                assertEquals("Hue-Zustand für $field (dark=$isDark) muss übereinstimmen", newHue, state.hue, 0.01f)
                assertEquals("HEX-Feld muss sich für $field (dark=$isDark) aktualisieren", expectedHex, state.hexInputText)
                assertEquals("Aktuelle Rollenfarbe muss für $field (dark=$isDark) aktualisiert sein", expectedHex, state.currentHex)
                assertEquals(expectedHex, state.activePalette.getHex(field))
                assertNotEquals(
                    "Farbtonwechsel auf $field (dark=$isDark) muss bei gesättigter Ausgangsfarbe einen neuen HEX-Wert erzeugen",
                    activePaletteBefore.getHex(field),
                    expectedHex,
                )

                // Keine andere der 6 Farbrollen in der aktiven Palette darf sich geändert haben
                for (otherField in ColorRoleField.entries) {
                    if (otherField != field) {
                        assertEquals(
                            "Änderung an $field darf $otherField (dark=$isDark) nicht verändern",
                            activePaletteBefore.getHex(otherField),
                            state.activePalette.getHex(otherField),
                        )
                    }
                }

                // Die gegenüberliegende Palette (Hell vs. Dunkel) darf vollständig unberührt bleiben
                val otherPaletteAfter = if (isDark) state.draftCustomLight else state.draftCustomDark
                assertEquals(
                    "Änderung im Modus dark=$isDark an $field darf Gegenpalette nicht verändern",
                    otherPaletteBefore,
                    otherPaletteAfter,
                )
            }
        }
    }

    @Test
    fun customColorEditorState_switchingRolesAndModesLoadsCurrentValuesAndKeepsAllControlsSynced() {
        val state = CustomColorEditorState(
            initialLightColors = saturatedLightColors,
            initialDarkColors = saturatedDarkColors,
            initialDarkPalette = false,
            initialSelectedField = ColorRoleField.ACCENT,
        )

        // 1. Auf Warnfarbe (Hell) wechseln und via Regenbogen + Sättigung + Helligkeit ändern
        state.selectField(ColorRoleField.WARNING)
        state.updateHue(30f)
        state.updateSaturation(0.95f)
        state.updateBrightness(0.60f)
        val editedLightWarning = state.currentHex
        assertEquals(editedLightWarning, state.hexInputText)
        assertEquals(saturatedLightColors.accent, state.draftCustomLight.accent)

        // 2. Auf Fehlerfarbe (Hell) wechseln und via HEX-Eingabe ändern
        state.selectField(ColorRoleField.ERROR)
        state.updateHexInput("#aa1122")
        assertEquals("#AA1122", state.hexInputText)
        assertEquals("#AA1122", state.draftCustomLight.error)
        val expectedErrorHsv = ThemeEditorControlsMath.hexToHsv("#AA1122")
        assertEquals(expectedErrorHsv[0], state.hue, 0.5f)
        assertEquals(expectedErrorHsv[1], state.saturation, 0.02f)
        assertEquals(expectedErrorHsv[2], state.brightness, 0.02f)

        // 3. Zurück zur Warnfarbe (Hell) -> gespeicherter Zwischenstand muss exakt geladen werden
        state.selectField(ColorRoleField.WARNING)
        assertEquals(editedLightWarning, state.hexInputText)
        assertEquals(editedLightWarning, state.currentHex)

        // 4. In den Dunkelmodus wechseln -> Warnfarbe (Dunkel) wird geladen, Hell bleibt erhalten
        state.selectPaletteMode(true)
        assertEquals(saturatedDarkColors.warning, state.hexInputText)
        state.selectQuickSwatch("#FFB74D")
        assertEquals("#FFB74D", state.draftCustomDark.warning)
        assertEquals(editedLightWarning, state.draftCustomLight.warning)

        // 5. Zurück in den Hellmodus -> bearbeitete Hell-Warnfarbe ist weiterhin da
        state.selectPaletteMode(false)
        assertEquals(editedLightWarning, state.hexInputText)
    }

    @Test
    fun customColorEditorState_saveAndReopenPreservesAllSevenRolesInLightAndDark() {
        val prefs = InMemoryTestSharedPreferences()
        val initialState = CustomColorEditorState(
            initialLightColors = ThemePreset.DEFAULT_ROCKHARZ.lightColors,
            initialDarkColors = ThemePreset.DEFAULT_ROCKHARZ.darkColors,
            initialDarkPalette = false,
            initialSelectedField = ColorRoleField.ACCENT,
        )

        // Alle 7 Hell-Rollen gezielt (WCAG-konform) bearbeiten
        val targetLight = mapOf(
            ColorRoleField.BACKGROUND to "#F2F7F4",
            ColorRoleField.SURFACE to "#FFFFFF",
            ColorRoleField.PRIMARY_TEXT to "#102218",
            ColorRoleField.SECONDARY_TEXT to "#345242",
            ColorRoleField.ACCENT to "#125E3A",
            ColorRoleField.WARNING to "#964B00",
            ColorRoleField.ERROR to "#AD1414",
        )
        targetLight.forEach { (field, hex) ->
            initialState.selectField(field)
            initialState.updateHexInput(hex)
        }

        // Alle 7 Dunkel-Rollen gezielt (WCAG-konform) bearbeiten
        initialState.selectPaletteMode(true)
        val targetDark = mapOf(
            ColorRoleField.BACKGROUND to "#0C1512",
            ColorRoleField.SURFACE to "#162420",
            ColorRoleField.PRIMARY_TEXT to "#EDF5F1",
            ColorRoleField.SECONDARY_TEXT to "#A4BDB2",
            ColorRoleField.ACCENT to "#5ED99A",
            ColorRoleField.WARNING to "#FFC05C",
            ColorRoleField.ERROR to "#FF6B6B",
        )
        targetDark.forEach { (field, hex) ->
            initialState.selectField(field)
            initialState.updateHexInput(hex)
        }

        val settingsToSave = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = initialState.draftCustomLight,
            customDarkColors = initialState.draftCustomDark,
            darkThemeMode = DarkThemeMode.DARK,
        )
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)
        val validation = ThemeSettingsManager.validateForSave(settingsToSave, themes)
        assertTrue("Alle 14 angepassten Farben müssen WCAG-konform sein: ${validation.errors} ${validation.warnings}", validation.isValid)
        assertTrue("Speichern muss erfolgreich sein", ThemeSettingsManager.saveSettings(prefs, settingsToSave, themes))

        // Editor neu öffnen: Einstellungen aus SharedPreferences laden und neuen Editor-Zustand erstellen
        val loaded = ThemeSettingsManager.loadSettings(prefs)
        assertFalse("Gespeicherte Einstellungen dürfen nicht als beschädigt erkannt werden", loaded.hadCorruptedSettings)
        val reloadedSettings = loaded.settings
        assertEquals(ThemeSelectionMode.CUSTOM_COLORS, reloadedSettings.selectionMode)

        val reopenedState = CustomColorEditorState(
            initialLightColors = reloadedSettings.customLightColors!!,
            initialDarkColors = reloadedSettings.customDarkColors!!,
            initialDarkPalette = false,
            initialSelectedField = ColorRoleField.ACCENT,
        )

        // Alle 7 Hell-Rollen prüfen
        targetLight.forEach { (field, expectedHex) ->
            reopenedState.selectField(field)
            assertEquals("Hell-Rolle $field muss nach Speichern & Neuöffnen erhalten sein", expectedHex, reopenedState.hexInputText)
            assertEquals(expectedHex, reopenedState.currentHex)
        }

        // Alle 7 Dunkel-Rollen prüfen
        reopenedState.selectPaletteMode(true)
        targetDark.forEach { (field, expectedHex) ->
            reopenedState.selectField(field)
            assertEquals("Dunkel-Rolle $field muss nach Speichern & Neuöffnen erhalten sein", expectedHex, reopenedState.hexInputText)
            assertEquals(expectedHex, reopenedState.currentHex)
        }
    }

    @Test
    fun contrastWarningDialog_continueEditingDoesNotSave_andSaveAnywayPersistsAcrossRestart() {
        val prefs = InMemoryTestSharedPreferences()
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)
        val confirmationState = ThemeSaveConfirmationState()

        val lowContrastLight = saturatedLightColors.copy(background = "#FFFFFF", primaryText = "#EAEAEA", accent = "#35B71C")
        val lowContrastDark = saturatedDarkColors.copy(background = "#101010", primaryText = "#242424", accent = "#1E2228")
        val lowContrastSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = lowContrastLight,
            customDarkColors = lowContrastDark,
            darkThemeMode = DarkThemeMode.DARK,
        )

        val validation = ThemeSettingsManager.validateForSave(lowContrastSettings, themes)
        assertTrue("Niedrigkontrast mit gültigen HEX-Codes muss speicherbar bleiben", validation.canSave)
        assertTrue("Kontrastwarnung muss Bestätigungsdialog anfordern", validation.requiresContrastConfirmation)
        assertTrue(validation.warnings.isNotEmpty())

        // 1. Klick auf „Speichern“ öffnet den Bestätigungsdialog und speichert noch nicht
        var committedCalls = 0
        var lastAllowWarnings: Boolean? = null
        val action = confirmationState.onSaveClicked(validation) { allow ->
            committedCalls++
            lastAllowWarnings = allow
        }
        assertEquals(ThemeSaveAction.REQUIRE_CONTRAST_CONFIRMATION, action)
        assertTrue("Sicherheitsabfrage muss angezeigt werden", confirmationState.showContrastWarningDialog)
        assertEquals("Vor Bestätigung darf nicht gespeichert werden", 0, committedCalls)
        assertFalse(prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))

        // 2. Auswahl „Weiter bearbeiten“ schließt nur den Dialog, speichert nicht
        confirmationState.onContinueEditing()
        assertFalse("Dialog muss nach 'Weiter bearbeiten' geschlossen sein", confirmationState.showContrastWarningDialog)
        assertEquals(0, committedCalls)
        assertFalse(prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))

        // 3. Erneuter Klick auf „Speichern“ und Auswahl „Trotzdem speichern“ speichert dauerhaft
        confirmationState.onSaveClicked(validation) { _ -> committedCalls++ }
        assertTrue(confirmationState.showContrastWarningDialog)

        val confirmed = confirmationState.onConfirmSaveAnyway(validation) { allow ->
            committedCalls++
            lastAllowWarnings = allow
            assertTrue(ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, themes, allowContrastWarnings = allow))
        }
        assertTrue(confirmed)
        assertFalse("Dialog muss nach 'Trotzdem speichern' geschlossen sein", confirmationState.showContrastWarningDialog)
        assertEquals(1, committedCalls)
        assertEquals(true, lastAllowWarnings)

        // 4. App-Neustart simulieren -> bestätigtes Niedrigkontrast-Design wird unverändert geladen & gerendert (kein Fallback!)
        val loadedAfterRestart = ThemeSettingsManager.loadSettings(prefs)
        assertFalse("Bestätigtes Niedrigkontrast-Design darf nach Neustart nicht als beschädigt gelten", loadedAfterRestart.hadCorruptedSettings)
        assertEquals(lowContrastSettings, loadedAfterRestart.settings)

        val resolvedAfterRestart = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loadedAfterRestart.settings,
            viewedYear = 2027,
            availableThemes = themes,
            hadCorruptedSettings = loadedAfterRestart.hadCorruptedSettings,
        )
        assertEquals("theme_custom_user", resolvedAfterRestart.themeId)
        assertEquals(lowContrastLight, resolvedAfterRestart.lightColors)
        assertEquals(lowContrastDark, resolvedAfterRestart.darkColors)

        // 5. Hell-/Dunkel-Umschaltung auf dem bestätigten Niedrigkontrast-Design bleibt ebenfalls speicherbar
        val toggled = ThemeSettingsManager.toggleDarkMode(loadedAfterRestart.settings, currentlyDark = true)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, toggled, themes, allowContrastWarnings = true))
        val reloadedToggled = ThemeSettingsManager.loadSettings(prefs)
        assertFalse(reloadedToggled.hadCorruptedSettings)
        assertEquals(DarkThemeMode.LIGHT, reloadedToggled.settings.darkThemeMode)
        assertEquals(lowContrastLight, reloadedToggled.settings.customLightColors)
    }

    @Test
    fun contrastWarningDialog_invalidHexRemainsBlockedEvenOnConfirmAttempt() {
        val prefs = InMemoryTestSharedPreferences()
        val themes = listOf(ThemePreset.DEFAULT_ROCKHARZ)
        val confirmationState = ThemeSaveConfirmationState()

        val invalidHexSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = saturatedLightColors.copy(accent = "#12ZZ"),
            customDarkColors = saturatedDarkColors,
            darkThemeMode = DarkThemeMode.DARK,
        )
        val validation = ThemeSettingsManager.validateForSave(invalidHexSettings, themes)
        assertFalse("Ungültiger HEX-Code darf nicht speicherbar sein", validation.canSave)
        assertFalse(validation.requiresContrastConfirmation)
        assertTrue(validation.errors.isNotEmpty())

        var commitInvoked = false
        val action = confirmationState.onSaveClicked(validation) { commitInvoked = true }
        assertEquals(ThemeSaveAction.BLOCKED_INVALID_INPUT, action)
        assertFalse(confirmationState.showContrastWarningDialog)
        assertFalse(commitInvoked)

        val forcedConfirm = confirmationState.onConfirmSaveAnyway(validation) { commitInvoked = true }
        assertFalse("Ungültiger HEX-Code darf auch über Bestätigungsaktion nicht gespeichert werden", forcedConfirm)
        assertFalse(commitInvoked)
        assertFalse(ThemeSettingsManager.saveSettings(prefs, invalidHexSettings, themes, allowContrastWarnings = true))
        assertFalse(prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))
    }

    @Test
    fun sufficientContrastSavesDirectly_andReturnToAutomaticOrStandardThemeAlwaysWorks() {
        val prefs = InMemoryTestSharedPreferences()
        val themes = com.rhz2026bandplaner.data.FestivalThemeCatalog.archivePackagePresets()
        val confirmationState = ThemeSaveConfirmationState()

        // 1. Gültige Farben mit ausreichendem Kontrast speichern direkt ohne Bestätigungsdialog
        val goodCustomSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = ThemePreset.DEFAULT_ROCKHARZ.lightColors,
            customDarkColors = ThemePreset.DEFAULT_ROCKHARZ.darkColors,
            darkThemeMode = DarkThemeMode.DARK,
        )
        val goodValidation = ThemeSettingsManager.validateForSave(goodCustomSettings, themes)
        assertTrue(goodValidation.isValid)
        assertFalse(goodValidation.requiresContrastConfirmation)

        var savedDirectly = false
        val action = confirmationState.onSaveClicked(goodValidation) { allowWarnings ->
            assertFalse("Bei ausreichendem Kontrast darf allowContrastWarnings nicht erforderlich sein", allowWarnings)
            savedDirectly = ThemeSettingsManager.saveSettings(prefs, goodCustomSettings, themes, allowContrastWarnings = allowWarnings)
        }
        assertEquals(ThemeSaveAction.SAVE_IMMEDIATELY, action)
        assertFalse(confirmationState.showContrastWarningDialog)
        assertTrue(savedDirectly)

        // 2. Nach einem bestätigten kontrastarmen Design ist Rückkehr zum automatischen Jahresdesign / Standarddesign jederzeit möglich
        val lowContrastSettings = goodCustomSettings.copy(
            customLightColors = saturatedLightColors.copy(background = "#FFFFFF", primaryText = "#E0E0E0"),
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, themes, allowContrastWarnings = true))

        val restoredAutomatic = UserThemeSettings(
            selectionMode = ThemeSelectionMode.AUTOMATIC,
            darkThemeMode = DarkThemeMode.DARK,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, restoredAutomatic, themes))
        val loadedAuto = ThemeSettingsManager.loadSettings(prefs)
        assertFalse(loadedAuto.hadCorruptedSettings)
        assertEquals(ThemeSelectionMode.AUTOMATIC, loadedAuto.settings.selectionMode)

        val resolvedYear2027 = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loadedAuto.settings,
            viewedYear = 2027,
            availableThemes = themes,
            yearThemePresetId = "theme_rockharz_2027",
        )
        assertEquals("theme_rockharz_2027", resolvedYear2027.themeId)

        // Rückkehr zum Standarddesign für ein Jahr ohne explizites Jahresdesign
        val resolvedFallbackStandard = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loadedAuto.settings,
            viewedYear = 2030,
            availableThemes = themes,
            yearThemePresetId = null,
        )
        assertEquals(ThemePreset.DEFAULT_ROCKHARZ.themeId, resolvedFallbackStandard.themeId)

        // 3. Bestehende automatische Jahresdesigns und Presets erfüllen weiterhin strikt WCAG AA ohne Warnungen
        themes.forEach { preset ->
            val result = com.rhz2026bandplaner.data.ThemeValidator.validateTheme(preset)
            assertTrue("Preset ${preset.themeId} muss formal gültig sein", result is com.rhz2026bandplaner.data.ThemeValidationResult.Success)
            val success = result as com.rhz2026bandplaner.data.ThemeValidationResult.Success
            assertTrue(
                "Automatische Jahresdesigns/Presets dürfen keine Kontrastwarnungen haben (${preset.themeId}): ${success.warnings}",
                success.warnings.isEmpty(),
            )
        }
    }

    private class InMemoryTestSharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? = (data[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = LinkedHashSet<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply { if (key != null) pending[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) removals.add(key) }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
                return true
            }
            override fun apply() {
                commit()
            }
        }
    }
}

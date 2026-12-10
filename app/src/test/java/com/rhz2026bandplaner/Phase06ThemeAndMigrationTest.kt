package com.rhz2026bandplaner

import android.content.SharedPreferences
import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.DarkThemeMode
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteTimelineItem
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.data.FestivalThemeCatalog
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.RepositoryResult
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeSettingsManager
import com.rhz2026bandplaner.data.ThemeValidationResult
import com.rhz2026bandplaner.data.ThemeValidator
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.logic.AlarmDelegate
import com.rhz2026bandplaner.logic.AlarmScheduler
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import com.rhz2026bandplaner.logic.buildFavoriteTimeline
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime

class Phase06ThemeAndMigrationTest {

    private class InMemoryPrefs(
        val data: MutableMap<String, Any?> = mutableMapOf(),
        var failCommit: Boolean = false,
        var throwOnCommit: Boolean = false,
    ) : SharedPreferences {
        override fun getAll(): Map<String, Any?> = HashMap(data)
        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            (data[key] as? Set<String>)?.toSet() ?: defValues
        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor(this)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        class Editor(private val prefs: InMemoryPrefs) : SharedPreferences.Editor {
            private val updates = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor { updates[key] = value; return this }
            override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor { updates[key] = values?.toSet(); return this }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor { updates[key] = value; return this }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor { updates[key] = value; return this }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor { updates[key] = value; return this }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor { updates[key] = value; return this }
            override fun remove(key: String): SharedPreferences.Editor { removals.add(key); return this }
            override fun clear(): SharedPreferences.Editor { clearAll = true; return this }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                if (prefs.throwOnCommit) throw RuntimeException("Simulated storage IO error")
                if (prefs.failCommit) return false
                if (clearAll) prefs.data.clear()
                removals.forEach { prefs.data.remove(it) }
                prefs.data.putAll(updates)
                return true
            }
        }
    }

    private fun resolveAssetsDir(variant: String): File {
        val f1 = File("src/$variant/assets")
        val f2 = File("app/src/$variant/assets")
        return if (f1.exists()) f1 else f2
    }

    @Before
    fun setUp() {
        FestivalRepositoryManager.unlockStorageForTesting()
    }

    @After
    fun tearDown() {
        FestivalRepositoryManager.unlockStorageForTesting()
    }

    // 1. Automatische Jahresdesign-Auswahl über validierte JSON-Pakete (2025, 2026, 2027)
    @Test
    fun testAutomaticYearDesignSelection_updatesImmediatelyOnYearSwitch() {
        val mainRepo = AssetFestivalRepository(
            assetStreamProvider = { path ->
                File(resolveAssetsDir("main"), path).takeIf { it.exists() }?.inputStream()
            },
        )
        val mainRes = mainRepo.loadBundledPackage()
        assertTrue("Produktives Paket muss valide geladen werden", mainRes is RepositoryResult.Success)
        val mainSuccess = mainRes as RepositoryResult.Success

        val autoSettings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC, darkThemeMode = DarkThemeMode.DARK)

        val year2026Data = mainSuccess.yearDataList.first { it.first.year == 2026 }.first
        val year2027Data = mainSuccess.yearDataList.first { it.first.year == 2027 }.first
        assertEquals("theme_rockharz_2026", year2026Data.themePresetId)
        assertEquals("theme_rockharz_2027", year2027Data.themePresetId)

        val active2026 = ThemeSettingsManager.resolveThemeForDisplay(
            settings = autoSettings,
            viewedYear = 2026,
            availableThemes = mainSuccess.themes,
            yearThemePresetId = year2026Data.themePresetId,
        )
        val active2027 = ThemeSettingsManager.resolveThemeForDisplay(
            settings = autoSettings,
            viewedYear = 2027,
            availableThemes = mainSuccess.themes,
            yearThemePresetId = year2027Data.themePresetId,
        )
        assertEquals("theme_rockharz_2026", active2026.themeId)
        assertEquals("theme_rockharz_2027", active2027.themeId)

        // Archivpaket enthält zusätzlich 2025 mit eigenem Jahresdesign (vollständig validiert)
        val archiveDir = resolveAssetsDir("archiveTest")
        val archiveFiles = mutableMapOf<String, ByteArray>()
        archiveDir.walkTopDown().filter { it.isFile }.forEach { f ->
            val rel = f.relativeTo(archiveDir).path.replace('\\', '/')
            archiveFiles[rel] = f.readBytes()
        }
        val archiveChecksums = archiveFiles.mapValues { FestivalDataPackageValidator.computeSha256(it.value) }
        val archivePkgRes = FestivalDataPackageValidator.validatePackageFiles(
            fileMap = archiveFiles,
            expectedManifestSha256 = archiveChecksums["manifest.json"]!!,
            expectedPackageChecksums = archiveChecksums,
        )
        assertTrue("Archivpaket muss vollständig valide sein", archivePkgRes is PackageValidationResult.Success)
        val archiveSuccess = archivePkgRes as PackageValidationResult.Success
        val year2025Data = archiveSuccess.yearDataList.first { it.first.year == 2025 }.first
        assertEquals("theme_rockharz_2025", year2025Data.themePresetId)

        val active2025 = ThemeSettingsManager.resolveThemeForDisplay(
            settings = autoSettings,
            viewedYear = 2025,
            availableThemes = archiveSuccess.themes,
            yearThemePresetId = year2025Data.themePresetId,
        )
        assertEquals("theme_rockharz_2025", active2025.themeId)
    }

    // 2. Globale manuelle Überschreibung (Jahreswechsel darf manuelle Auswahl nicht überschreiben)
    @Test
    fun testGlobalManualOverride_persistsAcrossYearSwitches() {
        val archiveThemes = FestivalThemeCatalog.archivePackagePresets()
        val inferno = FestivalThemeCatalog.INFERNO
        val manualSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = inferno.themeId,
            manualPresetSnapshot = inferno,
            darkThemeMode = DarkThemeMode.LIGHT,
        )

        val resolved2025 = ThemeSettingsManager.resolveThemeForDisplay(manualSettings, 2025, archiveThemes, "theme_rockharz_2025")
        val resolved2026 = ThemeSettingsManager.resolveThemeForDisplay(manualSettings, 2026, archiveThemes, "theme_rockharz_2026")
        val resolved2027 = ThemeSettingsManager.resolveThemeForDisplay(manualSettings, 2027, archiveThemes, "theme_rockharz_2027")

        assertEquals(inferno.themeId, resolved2025.themeId)
        assertEquals(inferno.themeId, resolved2026.themeId)
        assertEquals(inferno.themeId, resolved2027.themeId)
    }

    // 3. Unterschiedliche Hell-/Dunkelpaletten aller Presets + 0 WCAG-Warnungen
    @Test
    fun testAllPresets_haveDistinctLightAndDarkPalettes_andPassWcagWithoutWarnings() {
        val allPresets = FestivalThemeCatalog.archivePackagePresets()
        assertEquals("Es müssen exakt 7 Presets (2025, 2026, 2027 + 4 Alternativen) vorhanden sein", 7, allPresets.size)

        val expectedIds = setOf(
            "theme_rockharz_2025",
            "theme_rockharz_2026",
            "theme_rockharz_2027",
            "theme_rockharz_default",
            "theme_inferno",
            "theme_steel",
            "theme_purple_metal",
        )
        assertEquals(expectedIds, allPresets.map { it.themeId }.toSet())

        val lightBackgrounds = mutableSetOf<String>()
        val lightAccents = mutableSetOf<String>()
        val darkBackgrounds = mutableSetOf<String>()
        val darkAccents = mutableSetOf<String>()

        for (preset in allPresets) {
            val validation = ThemeValidator.validateTheme(preset)
            assertTrue("Preset ${preset.themeId} muss valide sein", validation is ThemeValidationResult.Success)
            val success = validation as ThemeValidationResult.Success
            assertTrue(
                "Preset ${preset.themeId} darf keine WCAG-Warnungen (< 4.5:1) haben: ${success.warnings}",
                success.warnings.isEmpty(),
            )
            assertNotEquals("Light und Dark von ${preset.themeId} müssen sich unterscheiden", preset.lightColors, preset.darkColors)

            lightBackgrounds.add(preset.lightColors.background.uppercase())
            lightAccents.add(preset.lightColors.accent.uppercase())
            darkBackgrounds.add(preset.darkColors.background.uppercase())
            darkAccents.add(preset.darkColors.accent.uppercase())
        }

        assertEquals("Jedes Preset benötigt eine individuelle Hellmodus-Hintergrundfarbe", allPresets.size, lightBackgrounds.size)
        assertEquals("Jedes Preset benötigt eine individuelle Hellmodus-Akzentfarbe", allPresets.size, lightAccents.size)
        assertEquals("Jedes Preset benötigt eine individuelle Dunkelmodus-Hintergrundfarbe", allPresets.size, darkBackgrounds.size)
        assertEquals("Jedes Preset benötigt eine individuelle Dunkelmodus-Akzentfarbe", allPresets.size, darkAccents.size)
    }

    // 4. Eigene Farben & Kontrastprüfung (ungültige HEX blockieren immer; Kontrastwarnung erfordert ausdrückliche Bestätigung)
    @Test
    fun testCustomColors_contrastValidationBlocksUnreadableOrInvalidCombinations() {
        val prefs = InMemoryPrefs()
        val validLight = FestivalThemeCatalog.STEEL.lightColors
        val validDark = FestivalThemeCatalog.STEEL.darkColors

        // Ungültige HEX-Farbe -> immer abgelehnt (auch bei allowContrastWarnings = true)
        val invalidHexSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = validLight.copy(accent = "#12345"),
            customDarkColors = validDark,
            darkThemeMode = DarkThemeMode.DARK,
        )
        val hexValidation = ThemeSettingsManager.validateForSave(invalidHexSettings)
        assertFalse("Ungültiger HEX-Code darf nicht speicherbar sein", hexValidation.isValid)
        assertFalse("Ungültiger HEX-Code darf auch nicht übersteuert werden", hexValidation.canSave)
        assertTrue(hexValidation.errors.isNotEmpty())
        assertFalse(ThemeSettingsManager.saveSettings(prefs, invalidHexSettings, allowContrastWarnings = false))
        assertFalse(ThemeSettingsManager.saveSettings(prefs, invalidHexSettings, allowContrastWarnings = true))
        assertFalse("Ungültige Einstellungen dürfen nicht in Prefs geschrieben werden", prefs.contains(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON))

        // Geringer Kontrast (weiß auf hellgrau) -> Warnung & Bestätigung nötig; nach Bestätigung speicherbar
        val lowContrastSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = validLight.copy(background = "#FFFFFF", primaryText = "#EEEEEE"),
            customDarkColors = validDark,
            darkThemeMode = DarkThemeMode.LIGHT,
        )
        val contrastValidation = ThemeSettingsManager.validateForSave(lowContrastSettings)
        assertFalse("Kontrastwarnung darf nicht als voll kontrastgeprüft gelten", contrastValidation.isValid)
        assertTrue("Kontrastwarnung muss Bestätigungsdialog auslösen", contrastValidation.requiresContrastConfirmation)
        assertTrue(contrastValidation.canSave)
        assertTrue(contrastValidation.warnings.isNotEmpty())
        assertFalse("Ohne Bestätigung darf Niedrigkontrast nicht gespeichert werden", ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, allowContrastWarnings = false))
        assertTrue("Nach ausdrücklicher Bestätigung muss Niedrigkontrast speicherbar sein", ThemeSettingsManager.saveSettings(prefs, lowContrastSettings, allowContrastWarnings = true))

        // Geringer Kontrast im Dunkelmodus bei gültigem Hellmodus -> ebenfalls nur nach Bestätigung speicherbar
        val lowContrastDarkSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = validLight,
            customDarkColors = validDark.copy(surface = "#111111", accent = "#222222"),
            darkThemeMode = DarkThemeMode.LIGHT,
        )
        assertTrue(ThemeSettingsManager.validateForSave(lowContrastDarkSettings).requiresContrastConfirmation)
        assertFalse(ThemeSettingsManager.saveSettings(prefs, lowContrastDarkSettings, allowContrastWarnings = false))
        assertTrue(ThemeSettingsManager.saveSettings(prefs, lowContrastDarkSettings, allowContrastWarnings = true))

        // Vollständig gültige eigene Hell- & Dunkelpalette -> ohne Rückfrage direkt akzeptiert
        val validCustomSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = validLight,
            customDarkColors = validDark,
            darkThemeMode = DarkThemeMode.DARK,
        )
        assertTrue(ThemeSettingsManager.validateForSave(validCustomSettings).isValid)
        assertFalse(ThemeSettingsManager.validateForSave(validCustomSettings).requiresContrastConfirmation)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, validCustomSettings))
    }

    // 5. Speicherung, Neustart und verlustfreie Übernahme von legacy is_dark_mode
    @Test
    fun testPersistenceAndRestart_andLegacyDarkModeMigration() {
        // Legacy-Migration: nur is_dark_mode = false vorhanden
        val legacyPrefsLight = InMemoryPrefs(mutableMapOf(ThemeSettingsManager.KEY_LEGACY_DARK_MODE to false))
        val migratedLight = ThemeSettingsManager.loadSettings(legacyPrefsLight)
        assertFalse(migratedLight.hadCorruptedSettings)
        assertEquals(ThemeSelectionMode.AUTOMATIC, migratedLight.settings.selectionMode)
        assertEquals(DarkThemeMode.LIGHT, migratedLight.settings.darkThemeMode)
        assertFalse(ThemeSettingsManager.isEffectiveDarkMode(migratedLight.settings, systemIsDark = true))

        // Legacy-Migration: nur is_dark_mode = true vorhanden
        val legacyPrefsDark = InMemoryPrefs(mutableMapOf(ThemeSettingsManager.KEY_LEGACY_DARK_MODE to true))
        val migratedDark = ThemeSettingsManager.loadSettings(legacyPrefsDark)
        assertEquals(DarkThemeMode.DARK, migratedDark.settings.darkThemeMode)
        assertTrue(ThemeSettingsManager.isEffectiveDarkMode(migratedDark.settings, systemIsDark = false))

        // Speichern & Neustart mit Custom Colors + Light Mode
        val prefs = InMemoryPrefs()
        val customSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = FestivalThemeCatalog.PURPLE_METAL.lightColors,
            customDarkColors = FestivalThemeCatalog.INFERNO.darkColors,
            darkThemeMode = DarkThemeMode.LIGHT,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, customSettings))

        // Neustart simulieren
        val reloaded = ThemeSettingsManager.loadSettings(prefs)
        assertFalse(reloaded.hadCorruptedSettings)
        assertEquals(customSettings, reloaded.settings)
        assertEquals(false, prefs.getBoolean(ThemeSettingsManager.KEY_LEGACY_DARK_MODE, true))
    }

    // 6. Abbrechen ohne Speicherung (Entwurfsänderungen bleiben flüchtig)
    @Test
    fun testCancelWithoutSave_leavesPersistedSettingsUnchanged() {
        val prefs = InMemoryPrefs()
        val initial = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = FestivalThemeCatalog.STEEL.themeId,
            manualPresetSnapshot = FestivalThemeCatalog.STEEL,
            darkThemeMode = DarkThemeMode.DARK,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, initial, FestivalThemeCatalog.mainPackagePresets()))

        // Entwurf lokal ändern, ohne saveSettings aufzurufen (Abbrechen)
        val discardedDraft = initial.copy(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = FestivalThemeCatalog.INFERNO.themeId,
            manualPresetSnapshot = FestivalThemeCatalog.INFERNO,
        )
        assertNotEquals(initial, discardedDraft)

        val persistedAfterCancel = ThemeSettingsManager.loadSettings(prefs).settings
        assertEquals("Abgebrochene Entwurfsänderungen dürfen nicht gespeichert sein", initial, persistedAfterCancel)
    }

    // 7. Rückkehr zur Automatik (unter Erhalt des Hell-/Dunkelmodus)
    @Test
    fun testReturnToAutomatic_restoresYearSpecificDesignAndKeepsDarkMode() {
        val prefs = InMemoryPrefs()
        val themes = FestivalThemeCatalog.archivePackagePresets()

        val manual = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = FestivalThemeCatalog.PURPLE_METAL.themeId,
            manualPresetSnapshot = FestivalThemeCatalog.PURPLE_METAL,
            darkThemeMode = DarkThemeMode.LIGHT,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, manual, themes))

        val restored = UserThemeSettings(
            selectionMode = ThemeSelectionMode.AUTOMATIC,
            darkThemeMode = manual.darkThemeMode,
        )
        assertTrue(ThemeSettingsManager.saveSettings(prefs, restored, themes))

        val loaded = ThemeSettingsManager.loadSettings(prefs).settings
        assertEquals(ThemeSelectionMode.AUTOMATIC, loaded.selectionMode)
        assertEquals(DarkThemeMode.LIGHT, loaded.darkThemeMode)
        assertEquals(
            "theme_rockharz_2025",
            ThemeSettingsManager.resolveThemeForDisplay(loaded, 2025, themes, "theme_rockharz_2025").themeId,
        )
        assertEquals(
            "theme_rockharz_2027",
            ThemeSettingsManager.resolveThemeForDisplay(loaded, 2027, themes, "theme_rockharz_2027").themeId,
        )
    }

    // 8. Fehlerhafte gespeicherte Einstellungen -> sicherer Fallback auf DEFAULT_ROCKHARZ
    @Test
    fun testCorruptedStoredSettings_fallsBackSafelyToDefaultRockharz() {
        val themes = FestivalThemeCatalog.archivePackagePresets()

        // 8a. Kaputtes JSON
        val brokenJsonPrefs = InMemoryPrefs(mutableMapOf(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON to "{not-valid-json"))
        val loadedBroken = ThemeSettingsManager.loadSettings(brokenJsonPrefs)
        assertTrue("Kaputtes JSON muss als beschädigt gemeldet werden", loadedBroken.hadCorruptedSettings)
        val resolvedBroken = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loadedBroken.settings,
            viewedYear = 2027,
            availableThemes = themes,
            yearThemePresetId = "theme_rockharz_2027",
            hadCorruptedSettings = loadedBroken.hadCorruptedSettings,
        )
        assertEquals(ThemePreset.DEFAULT_ROCKHARZ.themeId, resolvedBroken.themeId)

        // 8b. Gespeicherte ungültige HEX-Farbcodes (manipulierte Prefs) -> sicherer Fallback auf DEFAULT_ROCKHARZ
        val invalidHexJson = """
            {
              "selectionMode": "CUSTOM_COLORS",
              "darkThemeMode": "DARK",
              "customLightColors": {
                "background": "#ZZZZZZ",
                "surface": "#FFFFFF",
                "primaryText": "#111111",
                "secondaryText": "#333333",
                "accent": "#1B5E20",
                "warning": "#9A4D00",
                "error": "#B71C1C"
              },
              "customDarkColors": {
                "background": "#121812",
                "surface": "#1E261E",
                "primaryText": "#E8F0E8",
                "secondaryText": "#A0B2A0",
                "accent": "#66BB6A",
                "warning": "#FFB74D",
                "error": "#FF5252"
              }
            }
        """.trimIndent()
        val invalidHexPrefs = InMemoryPrefs(mutableMapOf(ThemeSettingsManager.KEY_THEME_SETTINGS_JSON to invalidHexJson))
        val loadedInvalidHex = ThemeSettingsManager.loadSettings(invalidHexPrefs)
        assertTrue("Ungültige gespeicherte HEX-Codes müssen als beschädigt erkannt werden", loadedInvalidHex.hadCorruptedSettings)
        val resolvedInvalidHex = ThemeSettingsManager.resolveThemeForDisplay(
            settings = loadedInvalidHex.settings,
            viewedYear = 2026,
            availableThemes = themes,
            yearThemePresetId = "theme_rockharz_2026",
            hadCorruptedSettings = loadedInvalidHex.hadCorruptedSettings,
        )
        assertEquals(ThemePreset.DEFAULT_ROCKHARZ.themeId, resolvedInvalidHex.themeId)
    }

    // 9. Favoritenmigration für alle Jahre (inkl. bereits migrierter 2026er) & geprüfter Speicherfehler
    @Test
    fun testFavoritesMigration_allYears_alreadyMigrated2026_andCommitErrors() {
        // 9a. Bereits migrierte 2026er Favoriten erhalten trotzdem Interim-ID-Korrektur + unbekannte IDs bleiben erhalten
        val prefs2026 = InMemoryPrefs(
            mutableMapOf(
                FestivalRepositoryManager.KEY_FAVORITES_MIGRATED_2026 to true,
                FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026 to setOf(
                    "evt_rhz_2026_band_t_r_live_1",
                    "unknown_future_favorite_id",
                ),
            ),
        )
        val res2026 = FestivalRepositoryManager.migrateOrGetFavorites(prefs2026, emptyList())
        assertTrue(res2026.isSuccess)
        assertTrue(res2026.favoriteIds.contains("evt_rhz_2026_band_tyr_live_1"))
        assertTrue("Unbekannte Favoriten-IDs müssen erhalten bleiben", res2026.favoriteIds.contains("unknown_future_favorite_id"))
        assertEquals(res2026.favoriteIds, prefs2026.getStringSet(FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026, emptySet()))

        // 9b. Speicherfehler bei bereits migrierten 2026er Interim-IDs sperrt Speicher und meldet Fehler
        val failingPrefs2026 = InMemoryPrefs(
            data = mutableMapOf(
                FestivalRepositoryManager.KEY_FAVORITES_MIGRATED_2026 to true,
                FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026 to setOf("evt_rhz_2026_band_t_r_live_1"),
            ),
            failCommit = true,
        )
        val failRes2026 = FestivalRepositoryManager.migrateOrGetFavorites(failingPrefs2026, emptyList())
        assertFalse("Fehlgeschlagener Commit bei 2026-Interim-Migration muss isSuccess=false liefern", failRes2026.isSuccess)
        assertTrue("Speicher muss nach Commit-Fehler gesperrt sein", FestivalRepositoryManager.isLocked())
        FestivalRepositoryManager.unlockStorageForTesting()

        // 9c. Nicht-2026-Jahre (2025 & 2027) migrieren Interim-IDs mit geprüftem Commit und erhalten unbekannte Favoriten
        val prefs2025 = InMemoryPrefs(
            mutableMapOf(
                FestivalRepositoryManager.getFavoriteKeyForYear(2025) to setOf(
                    "evt_rhz_2025_band_t_r_live_1",
                    "custom_unknown_2025_id",
                ),
            ),
        )
        val res2025 = FestivalRepositoryManager.migrateOrGetYearFavorites(prefs2025, 2025)
        assertTrue(res2025.isSuccess)
        assertTrue(res2025.favoriteIds.contains("evt_rhz_2025_band_tyr_live_1"))
        assertTrue(res2025.favoriteIds.contains("custom_unknown_2025_id"))

        val prefs2027 = InMemoryPrefs(
            mutableMapOf(
                FestivalRepositoryManager.getFavoriteKeyForYear(2027) to setOf(
                    "evt_rhz_2027_band_handgemeng_live_1",
                    "evt_rhz_2027_band_skald_live_1",
                    "custom_unknown_2027_id",
                ),
            ),
        )
        val res2027 = FestivalRepositoryManager.migrateOrGetYearFavorites(prefs2027, 2027)
        assertTrue(res2027.isSuccess)
        assertTrue(res2027.favoriteIds.contains("evt_rhz_2027_band_h_ndgemeng_live_1"))
        assertTrue(res2027.favoriteIds.contains("evt_rhz_2027_band_sk_ld_live_1"))
        assertTrue(res2027.favoriteIds.contains("custom_unknown_2027_id"))

        // 9d. Speicherfehler bei 2025-Interim-Migration meldet Fehler und sperrt Speicher
        val failingPrefs2025 = InMemoryPrefs(
            data = mutableMapOf(
                FestivalRepositoryManager.getFavoriteKeyForYear(2025) to setOf("evt_rhz_2025_band_t_r_live_1"),
            ),
            throwOnCommit = true,
        )
        val failRes2025 = FestivalRepositoryManager.migrateOrGetYearFavorites(failingPrefs2025, 2025)
        assertFalse("Ausnahme bei 2025-Interim-Migration darf nicht verschluckt werden", failRes2025.isSuccess)
        assertTrue("Speicher muss nach Ausnahme gesperrt sein", FestivalRepositoryManager.isLocked())
        FestivalRepositoryManager.unlockStorageForTesting()

        // 9e. Theme-Speicherfehler sperrt Speicher ebenfalls
        val failingThemePrefs = InMemoryPrefs(failCommit = true)
        assertFalse(ThemeSettingsManager.saveSettings(failingThemePrefs, UserThemeSettings()))
        assertTrue(FestivalRepositoryManager.isLocked())
    }

    // 10. Keine Alarmänderungen bei Theme-Wechsel
    @Test
    fun testThemeSwitch_doesNotTouchAlarmsOrFavoritesOrReminderMinutes() {
        var scheduledCount = 0
        var cancelledCount = 0
        val delegate = object : AlarmDelegate {
            override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
                scheduledCount++
            }
            override fun cancel(band: FestivalBand) {
                cancelledCount++
            }
        }
        val scheduler = AlarmScheduler(delegate, Clock.fixed(Instant.parse("2027-07-01T10:00:00Z"), FESTIVAL_ZONE))
        val futureBand = FestivalBand(
            id = "evt_rhz_2027_band_arch_enemy_live_1",
            name = "Arch Enemy",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2027, 7, 7, 20, 0),
            endTime = LocalDateTime.of(2027, 7, 7, 21, 0),
            isFavorite = true,
            bandId = "band_arch_enemy",
        )
        scheduler.reconcile(listOf(futureBand), setOf(futureBand.id), reminderMinutes = 15)
        assertEquals(1, scheduledCount)
        assertEquals(0, cancelledCount)

        val prefs = InMemoryPrefs(
            mutableMapOf(
                "reminder_minutes" to 15,
                FestivalRepositoryManager.getFavoriteKeyForYear(2027) to setOf(futureBand.id),
                FestivalRepositoryManager.KEY_SELECTED_YEAR to 2027,
            ),
        )
        val themes = FestivalThemeCatalog.mainPackagePresets()

        // Mehrere Theme-Wechsel und Hell-/Dunkel-Umschaltungen durchführen
        val s1 = UserThemeSettings(ThemeSelectionMode.MANUAL_PRESET, FestivalThemeCatalog.INFERNO.themeId, FestivalThemeCatalog.INFERNO, darkThemeMode = DarkThemeMode.LIGHT)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, s1, themes))
        val s2 = ThemeSettingsManager.toggleDarkMode(s1, currentlyDark = false)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, s2, themes))
        val s3 = UserThemeSettings(ThemeSelectionMode.AUTOMATIC, darkThemeMode = s2.darkThemeMode)
        assertTrue(ThemeSettingsManager.saveSettings(prefs, s3, themes))

        // Keine weiteren Alarm-Aufrufe, alle Nutzereinstellungen unverändert
        assertEquals("Theme-Wechsel darf keine Alarme neu planen", 1, scheduledCount)
        assertEquals("Theme-Wechsel darf keine Alarme stornieren", 0, cancelledCount)
        assertEquals(15, prefs.getInt("reminder_minutes", -1))
        assertEquals(2027, prefs.getInt(FestivalRepositoryManager.KEY_SELECTED_YEAR, -1))
        assertEquals(setOf(futureBand.id), prefs.getStringSet(FestivalRepositoryManager.getFavoriteKeyForYear(2027), emptySet()))
    }

    // 11. Vorarbeiten: Spotify strikt nach bandId, injizierte Clock, 06:00-Tagesgrenze, identische geteilte Assets
    @Test
    fun testPreWorkFixes_spotifyBandId_clock_dayBoundary0600_andSharedAssetsIdentical() {
        // Spotify: Kein Namens-Fallback auf falschen Künstler, wenn fremde bandId übergeben wird
        val spoofed = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_other_artist",
            bandName = "Arch Enemy",
            spotifyId = "0DCw6lHkzh9t7f8Hb4Z0Sx",
        )
        assertFalse("Fremde bandId darf nicht über Namens-Fallback verifiziert werden", spoofed.isVerified)
        assertTrue(spoofed.url.startsWith("https://open.spotify.com/search/"))

        val verifiedArch = SpotifyHelper.resolveSpotifyLink(
            bandId = "band_arch_enemy",
            bandName = "Arch Enemy (Signing)",
            spotifyId = "0DCw6lHkzh9t7f8Hb4Z0Sx",
        )
        assertTrue(verifiedArch.isVerified)
        assertEquals("https://open.spotify.com/artist/0DCw6lHkzh9t7f8Hb4Z0Sx", verifiedArch.url)

        // Injizierte Clock bei isYearArchived
        val year2026 = FestivalYearData(
            festivalId = "rhz-2026",
            year = 2026,
            name = "ROCKHARZ 2026",
            startDate = "2026-07-01",
            endDate = "2026-07-04",
            programStatus = ProgramStatus.FULL_RUNNING_ORDER,
        )
        val beforeEndClock = Clock.fixed(Instant.parse("2026-07-03T12:00:00Z"), FESTIVAL_ZONE)
        val afterEndClock = Clock.fixed(Instant.parse("2026-07-06T12:00:00Z"), FESTIVAL_ZONE)
        assertFalse(FestivalRepositoryManager.isYearArchived(year2026, beforeEndClock))
        assertTrue(FestivalRepositoryManager.isYearArchived(year2026, afterEndClock))

        // Einheitliche 06:00-Uhr-Tagesgrenze in buildFavoriteTimeline
        val lateNightBand = FestivalBand(
            id = "evt_late_0530",
            name = "Late Night",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 2, 5, 15),
            endTime = LocalDateTime.of(2026, 7, 2, 5, 55),
            type = EventType.BAND,
        )
        val eveningBand = FestivalBand(
            id = "evt_evening_2300",
            name = "Evening Headliner",
            stage = "Rock Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 23, 0),
            endTime = LocalDateTime.of(2026, 7, 1, 23, 45),
            type = EventType.BAND,
        )
        val timeline = buildFavoriteTimeline(listOf(lateNightBand, eveningBand))
        val bandItems = timeline.filterIsInstance<FavoriteTimelineItem.BandItem>()
        assertEquals(2, bandItems.size)
        assertEquals("evt_evening_2300", bandItems[0].band.id)
        assertEquals("05:15 Uhr muss vor der 06:00-Grenze nach 23:00 Uhr desselben Festivaltages einsortiert werden", "evt_late_0530", bandItems[1].band.id)

        // Geteilte Jahresdateien in main und archiveTest müssen byte-identisch sein
        val mainDir = resolveAssetsDir("main")
        val archiveDir = resolveAssetsDir("archiveTest")
        for (relPath in listOf("json/festival_2026.json", "json/festival_2027.json")) {
            val mainSha = FestivalDataPackageValidator.computeSha256(File(mainDir, relPath).readBytes())
            val archiveSha = FestivalDataPackageValidator.computeSha256(File(archiveDir, relPath).readBytes())
            assertEquals("Geteilte Jahresdatei $relPath muss in main und archiveTest identisch sein", mainSha, archiveSha)
        }
    }
}

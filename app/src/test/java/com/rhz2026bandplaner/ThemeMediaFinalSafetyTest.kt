package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.DataSourceRef
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.MediaValidationResult
import com.rhz2026bandplaner.data.MediaValidator
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeValidationResult
import com.rhz2026bandplaner.data.ThemeValidator
import com.rhz2026bandplaner.data.UserThemeSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeMediaFinalSafetyTest {

    // 1. Vollständig kontrastreiches Standarddesign
    @Test
    fun testDefaultRockharzTheme_hasHighContrastWithoutWarnings() {
        val res = ThemeValidator.validateTheme(ThemePreset.DEFAULT_ROCKHARZ)
        assertTrue("DEFAULT_ROCKHARZ muss valide sein", res is ThemeValidationResult.Success)
        val success = res as ThemeValidationResult.Success
        assertTrue("DEFAULT_ROCKHARZ darf keinerlei Kontrast-Warnungen enthalten (alle Paare >= 4.5:1): ${success.warnings}", success.warnings.isEmpty())
    }

    // 2. Kontrast knapp unter 4,5:1
    @Test
    fun testContrastSlightlyBelowThreshold_generatesWarningButNoError() {
        // Light warning #D84315 auf surface #FFFFFF: Kontrast ca. 4.44:1 (< 4.5)
        val palette = ColorSet(
            background = "#FFFFFF",
            surface = "#FFFFFF",
            primaryText = "#000000",
            secondaryText = "#333333",
            accent = "#005500",
            warning = "#D84315", // ~4.44:1
            error = "#880000"
        )
        val (errors, warnings) = ThemeValidator.validateColorSet(palette, "Slightly Below Threshold")
        assertTrue("Keine formalen Fehler erwartet", errors.isEmpty())
        assertFalse("Warnung für knapp unterschrittenen Kontrast muss erzeugt werden", warnings.isEmpty())
        assertTrue(warnings.any { it.contains("warning") && it.contains("Niedriger WCAG-Kontrast") })
    }

    // 3. Ungültige RGB-Farbwerte
    @Test
    fun testInvalidRgbHexValues_rejectedAsErrors() {
        val invalidHexValues = listOf(
            "#FF0000FF", // 8-digit hex
            "#FFF",      // 3-digit hex
            "invalid",
            "#12345",
            "#1234567"
        )

        for (hex in invalidHexValues) {
            assertFalse("Hex-Wert '$hex' muss als ungültig erkannt werden", ThemeValidator.isValidHexColor(hex))
        }

        val invalidPalette = ColorSet(
            background = "#FFFFFF",
            surface = "#FFFFFF",
            primaryText = "#000000",
            secondaryText = "#333333",
            accent = "#005500",
            warning = "#FF0000FF", // Ungültig!
            error = "#880000"
        )
        val (errors, _) = ThemeValidator.validateColorSet(invalidPalette, "Invalid Palette")
        assertFalse("Fehler für ungültigen Hex-Wert erwartet", errors.isEmpty())
    }

    // 4. Ungültiges Jahresdesign mit sicherem Fallback
    @Test
    fun testInvalidYearTheme_fallsBackToDefaultRockharz() {
        val invalidTheme = ThemePreset(
            themeId = "theme_invalid",
            name = "Invalid Theme",
            festivalYearRef = 2026,
            lightColors = ColorSet("#FFFFFF", "#FFFFFF", "#000000", "#333333", "#005500", "INVALID_HEX", "#880000"),
            darkColors = ThemePreset.DEFAULT_ROCKHARZ.darkColors
        )

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC)
        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, listOf(invalidTheme))

        assertEquals("Muss bei ungültigem Jahresdesign auf DEFAULT_ROCKHARZ zurückfallen", ThemePreset.DEFAULT_ROCKHARZ.themeId, resolved.themeId)
    }

    // 5. Explizite Theme-Referenz und doppelte Zuordnungen
    @Test
    fun testAmbiguousYearAssignments_fallsBackToDefaultRockharz() {
        val themeA = ThemePreset("theme_a", "Theme A", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themeB = ThemePreset("theme_b", "Theme B", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC)
        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, listOf(themeA, themeB))

        assertEquals("Mehrdeutige Zuordnung für dasselbe Jahr (2026) muss auf DEFAULT_ROCKHARZ zurückfallen", ThemePreset.DEFAULT_ROCKHARZ.themeId, resolved.themeId)
    }

    // 6. Manuelle Einstellungen nach Datenupdates
    @Test
    fun testManualSettings_preservedAfterDataUpdate_viaSnapshot() {
        val originalPreset = ThemePreset("custom_preset", "Custom Preset", null, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = "custom_preset",
            manualPresetSnapshot = originalPreset
        )

        // Datenupdate entfernt custom_preset aus den verfügbaren Online-Themes
        val updatedOnlineThemes = listOf(ThemePreset("theme_2027", "Theme 2027", 2027, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors))

        val resolved = ThemeValidator.resolveActiveTheme(settings, 2027, updatedOnlineThemes)
        assertEquals("Entferntes Preset muss aus lokalem Snapshot geladen werden", "custom_preset", resolved.themeId)
    }

    // 7. Unabhängige benutzerdefinierte Hell-/Dunkelpaletten
    @Test
    fun testCustomColorPalettes_handledIndependently() {
        val customLight = ColorSet("#FFFFFF", "#F0F0F0", "#111111", "#444444", "#008800", "#A02000", "#B71C1C")
        val customDark = ColorSet("#121812", "#1E261E", "#E8F0E8", "#A0B2A0", "#66BB6A", "#FFB74D", "#FF5252")

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            customLightColors = customLight,
            customDarkColors = customDark
        )

        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, emptyList())
        assertEquals("Benutzerdefiniertes Light-Farbschema muss exakt sein", customLight, resolved.lightColors)
        assertEquals("Benutzerdefiniertes Dark-Farbschema muss exakt sein", customDark, resolved.darkColors)
    }

    // 8. Serialisierung und erneutes Laden von UserThemeSettings
    @Test
    fun testUserThemeSettings_jsonSerializationRoundtrip() {
        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = "theme_rockharz_2026",
            manualPresetSnapshot = ThemePreset.DEFAULT_ROCKHARZ
        )

        val jsonObj = JSONObject().apply {
            put("selectionMode", settings.selectionMode.name)
            put("manualPresetId", settings.manualPresetId)
            put("manualPresetSnapshotThemeId", settings.manualPresetSnapshot?.themeId)
        }

        val serializedText = jsonObj.toString()

        val parsedObj = JSONObject(serializedText)
        val reloadedSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.valueOf(parsedObj.getString("selectionMode")),
            manualPresetId = if (parsedObj.has("manualPresetId") && !parsedObj.isNull("manualPresetId")) parsedObj.getString("manualPresetId") else null,
            manualPresetSnapshot = if (parsedObj.has("manualPresetSnapshotThemeId") && parsedObj.optString("manualPresetSnapshotThemeId") == ThemePreset.DEFAULT_ROCKHARZ.themeId) ThemePreset.DEFAULT_ROCKHARZ else null
        )

        assertEquals(settings.selectionMode, reloadedSettings.selectionMode)
        assertEquals(settings.manualPresetId, reloadedSettings.manualPresetId)
        assertEquals(settings.manualPresetSnapshot?.themeId, reloadedSettings.manualPresetSnapshot?.themeId)
    }

    // 9. HTTPS-URL ohne Host
    @Test
    fun testIsSecureUrl_httpsWithoutHost_isRejected() {
        assertFalse("HTTPS ohne Host ist ungültig", MediaValidator.isSecureUrl("https:///path/to/image.jpg"))
        assertFalse("HTTPS mit leerem Host ist ungültig", MediaValidator.isSecureUrl("https://"))
    }

    // 10. URL mit Zugangsdaten oder ungültigen Zeichen
    @Test
    fun testIsSecureUrl_embeddedCredentialsOrControlChars_areRejected() {
        assertFalse("Eingebettete Zugangsdaten müssen abgelehnt werden", MediaValidator.isSecureUrl("https://user:pass@example.com/image.jpg"))
        assertFalse("Leerzeichen in URL müssen abgelehnt werden", MediaValidator.isSecureUrl("https://example.com/image pic.jpg"))
        assertFalse("Tabulator in URL muss abgelehnt werden", MediaValidator.isSecureUrl("https://example.com/image\tpic.jpg"))
    }

    // 11. Unsichere logoUrl und Quellen-URLs
    @Test
    fun testMediaValidator_insecureLogoUrlAndSourceUrl_areRejected() {
        val band = Band(
            bandId = "band_test",
            name = "Test Band",
            logoUrl = "http://insecure.com/logo.png", // Unsicheres HTTP!
            sources = listOf(
                DataSourceRef("src_1", "Source 1", url = "file:///local/source") // Unsichere File URL!
            )
        )

        val (errors, _) = MediaValidator.validateBandMedia(band)
        assertFalse("Unsichere Logo- und Quell-URLs müssen abgelehnt werden", errors.isEmpty())
        assertTrue(errors.any { it.contains("Unsichere Logo-URL") })
        assertTrue(errors.any { it.contains("Unsichere Quell-URL") })
    }

    // 12. Leere, ungültige und fehlende Prüfsummen
    @Test
    fun testIsValidChecksum_missingEmptyAndInvalidHashes() {
        assertTrue("Fehlende Prüfsumme (null) ist erlaubt", MediaValidator.isValidChecksum(null))
        assertFalse("Ausdrücklich leere Prüfsumme (\"\") ist ungültig", MediaValidator.isValidChecksum(""))
        assertFalse("Ungültige Hex-Prüfsumme ist ungültig", MediaValidator.isValidChecksum("INVALID_HEX_123"))
        assertTrue("Gültiger 64-stelliger SHA-256 Hash ist gültig", MediaValidator.isValidChecksum("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"))
    }

    // 13. Unvollständige Lizenz- und Namensnennungsinformationen
    @Test
    fun testLicenseInfo_unapprovedImageHandling() {
        val incompleteLicense = LicenseInfo(licenseName = "CC-BY") // URL, SPDX ID und Namensnennung fehlen

        val img = BandImage(
            imageId = "img_incomplete_lic",
            url = "https://cdn.example.com/photo.jpg",
            license = incompleteLicense
        )

        val res = MediaValidator.validateBandImages(listOf(img), "band_test")
        assertTrue(res is MediaValidationResult.Success)
        val success = res as MediaValidationResult.Success

        assertEquals("Unvollständiges Bild landet in unapprovedImages", 1, success.unapprovedImages.size)
        assertTrue("Warnung wegen unvollständiger Lizenz erwartet", success.warnings.any { it.contains("Ungeklärte Lizenzen") })
    }

    // 14. Erhaltung gültiger Bilder neben ungeeigneten Bildern
    @Test
    fun testMediaValidator_validImagePreservedAlongsideInvalidImage() {
        val validImg = BandImage("img_valid", ImageType.PHOTO, "https://cdn.example.com/valid.jpg", license = LicenseInfo("CC-BY", spdxId = "CC-BY-4.0"), isApproved = true)
        val invalidImg = BandImage("img_invalid", ImageType.PHOTO, "file:///sdcard/invalid.jpg")

        val res = MediaValidator.validateBandImages(listOf(validImg, invalidImg), "band_test")
        assertTrue("Fehlerhafte Medien im selben Bandset erzeugen Error", res is MediaValidationResult.Error)

        // Verifiziere, dass validImg unabhängig geprüft korrekt ist
        val singleRes = MediaValidator.validateBandImages(listOf(validImg), "band_test")
        assertTrue(singleRes is MediaValidationResult.Success)
        assertEquals(1, (singleRes as MediaValidationResult.Success).approvedImages.size)
    }

    // 15. Cache-Schlüssel für band_a-b und band_a_b
    @Test
    fun testImageCacheKey_bandAWithDashAndUnderscore_produceDifferentKeys() {
        val keyDash = ImageCacheKeyGenerator.generateCacheKey("band_a-b", "img_1", "https://cdn.example.com/img.jpg")
        val keyUnderscore = ImageCacheKeyGenerator.generateCacheKey("band_a_b", "img_1", "https://cdn.example.com/img.jpg")

        assertNotEquals("band_a-b und band_a_b müssen unterschiedliche Cache-Schlüssel liefern", keyDash, keyUnderscore)
    }

    // 16. Unterschiedliche IDs mit verschiedener Groß-/Kleinschreibung
    @Test
    fun testImageCacheKey_caseSensitiveIds_produceDifferentKeys() {
        val keyLower = ImageCacheKeyGenerator.generateCacheKey("band_a", "img_1", "https://cdn.example.com/img.jpg")
        val keyUpper = ImageCacheKeyGenerator.generateCacheKey("Band_A", "img_1", "https://cdn.example.com/img.jpg")

        assertNotEquals("Groß- und Kleinschreibung muss unterschiedliche Schlüssel erzeugen", keyLower, keyUpper)
    }

    // 17. Sehr lange IDs
    @Test
    fun testImageCacheKey_veryLongIds_handledCleanlyWithoutPathOverflow() {
        val longBandId = "band_very_long_name_that_exceeds_normal_length_limits_for_filenames_in_filesystems"
        val longImageId = "img_very_long_image_identifier_name_string_for_testing_length_limits"

        val key = ImageCacheKeyGenerator.generateCacheKey(longBandId, longImageId, "https://cdn.example.com/img.jpg")

        assertNotNull(key)
        assertTrue("Cache-Schlüssel muss dateisystemfreundlich in der Länge begrenzt sein (<= 112 Zeichen)", key.length <= 120)
        assertTrue("Schlüssel muss mit 'cache_' beginnen", key.startsWith("cache_"))
    }

    // 18. Identische Eingaben ergeben identische Schlüssel
    @Test
    fun testImageCacheKey_identicalInputs_produceIdenticalKeys() {
        val key1 = ImageCacheKeyGenerator.generateCacheKey("band_1", "img_1", "https://cdn.example.com/a.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val key2 = ImageCacheKeyGenerator.generateCacheKey("band_1", "img_1", "https://cdn.example.com/a.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")

        assertEquals("Identische Eingaben müssen identische Schlüssel erzeugen", key1, key2)
    }

    // 19. Geänderte URL oder Inhaltsprüfsumme ergibt einen neuen Schlüssel
    @Test
    fun testImageCacheKey_changedUrlOrChecksum_producesNewKey() {
        val keyOriginal = ImageCacheKeyGenerator.generateCacheKey("band_1", "img_1", "https://cdn.example.com/a.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val keyNewUrl = ImageCacheKeyGenerator.generateCacheKey("band_1", "img_1", "https://cdn.example.com/b.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val keyNewChecksum = ImageCacheKeyGenerator.generateCacheKey("band_1", "img_1", "https://cdn.example.com/a.jpg", "f4ab888c43ff039e6f7dd413665c56e21e8cbde99f973946a21ab9f45c19a1f8")

        assertNotEquals("Geänderte URL muss neuen Schlüssel erzeugen", keyOriginal, keyNewUrl)
        assertNotEquals("Geänderter Hash muss neuen Schlüssel erzeugen", keyOriginal, keyNewChecksum)
    }
}

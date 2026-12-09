package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.DarkThemeMode
import com.rhz2026bandplaner.data.DataSourceRef
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.MediaValidationResult
import com.rhz2026bandplaner.data.MediaValidator
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.ThemeValidator
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.data.UserThemeSettingsSerializer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FestivalImportFinalSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createValidBasePackage(): MutableMap<String, ByteArray> {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val registryJson = registry.toJsonString()

        val bandsArray = JSONArray()
        for (b in registry.getAllBands()) {
            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("name", b.canonicalName)
            if (b.countryCode != null) bObj.put("countryCode", b.countryCode)
            if (b.musicBrainzId != null) bObj.put("musicBrainzId", b.musicBrainzId)
            if (b.spotifyId != null) bObj.put("spotifyId", b.spotifyId)
            if (b.wikidataId != null) bObj.put("wikidataId", b.wikidataId)
            bObj.put("alternativeNames", JSONArray(b.knownAliases))
            bObj.put("subgenres", JSONArray())
            bObj.put("images", JSONArray())
            bObj.put("sources", JSONArray())
            bandsArray.put(bObj)
        }
        val bandsJson = bandsArray.toString(2)

        val eventsArray = JSONArray()
        for (e in registry.getAllEvents()) {
            val eObj = JSONObject()
            eObj.put("eventId", e.eventId)
            eObj.put("bandId", e.bandId)
            eObj.put("festivalId", e.festivalId)
            eObj.put("type", e.type.name)
            eObj.put("status", "SCHEDULED")
            eObj.put("dayDate", "2026-07-02")
            eObj.put("startTime", "2026-07-02T14:00:00")
            eObj.put("endTime", "2026-07-02T15:00:00")
            eObj.put("stage", "Infield Stage")
            eObj.put("sources", JSONArray())
            eventsArray.put(eObj)
        }

        val yearObj = JSONObject()
        yearObj.put("festivalId", "rhz-2026")
        yearObj.put("year", 2026)
        yearObj.put("name", "ROCKHARZ 2026")
        yearObj.put("startDate", "2026-07-01")
        yearObj.put("endDate", "2026-07-04")
        yearObj.put("timeZone", "Europe/Berlin")
        yearObj.put("programStatus", "FULL_RUNNING_ORDER")
        yearObj.put("bandIds", JSONArray(registry.getAllBands().map { it.bandId }))
        yearObj.put("eventIds", JSONArray(registry.getAllEvents().map { it.eventId }))
        yearObj.put("themePresetId", "theme_rockharz_2026")
        yearObj.put("dataVersion", 1)
        yearObj.put("publishedAt", "2026-07-05T00:00:00Z")
        yearObj.put("sources", JSONArray())
        yearObj.put("events", eventsArray)

        val festival2026Json = yearObj.toString(2)
        val festival2026Bytes = festival2026Json.toByteArray(Charsets.UTF_8)
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)

        val manifestObj = JSONObject()
        manifestObj.put("schemaVersion", 1)
        manifestObj.put("latestYear", 2026)

        val yearsArr = JSONArray()
        val yEntry = JSONObject()
        yEntry.put("festivalId", "rhz-2026")
        yEntry.put("year", 2026)
        yEntry.put("dataVersion", 1)
        yEntry.put("dataUrl", "json/festival_2026.json")
        yEntry.put("checksumSha256", festival2026Sha)
        yearsArr.put(yEntry)

        manifestObj.put("years", yearsArr)
        val manifestJson = manifestObj.toString(2)

        val themesArr = JSONArray()
        val themeObj = JSONObject()
        themeObj.put("themeId", "theme_rockharz_2026")
        themeObj.put("name", "ROCKHARZ 2026 Theme")
        themeObj.put("festivalYearRef", 2026)
        val colorsObj = JSONObject().apply {
            put("background", "#000000")
            put("surface", "#111111")
            put("primaryText", "#FFFFFF")
            put("secondaryText", "#CCCCCC")
            put("accent", "#FF0000")
            put("warning", "#FFAA00")
            put("error", "#FF0055")
        }
        themeObj.put("lightColors", colorsObj)
        themeObj.put("darkColors", colorsObj)
        themesArr.put(themeObj)
        val themesJson = themesArr.toString(2)

        val changelogArr = JSONArray()
        val chgObj = JSONObject()
        chgObj.put("changeId", "chg_001")
        chgObj.put("festivalId", "rhz-2026")
        chgObj.put("dataVersion", 1)
        chgObj.put("timestamp", "2026-07-01T12:00:00Z")
        chgObj.put("type", "NEW_BAND")
        chgObj.put("bandId", registry.getAllBands().first().bandId)
        changelogArr.put(chgObj)
        val changelogJson = changelogArr.toString(2)

        return mutableMapOf(
            "manifest.json" to manifestJson.toByteArray(Charsets.UTF_8),
            "bands.json" to bandsJson.toByteArray(Charsets.UTF_8),
            "themes.json" to themesJson.toByteArray(Charsets.UTF_8),
            "id_registry.json" to registryJson.toByteArray(Charsets.UTF_8),
            "changelog.json" to changelogJson.toByteArray(Charsets.UTF_8),
            "json/festival_2026.json" to festival2026Bytes
        )
    }

    private fun getChecksumMap(pkg: Map<String, ByteArray>): Map<String, String> {
        val checksums = mutableMapOf<String, String>()
        pkg["bands.json"]?.let { checksums["bands.json"] = FestivalDataPackageValidator.computeSha256(it) }
        pkg["themes.json"]?.let { checksums["themes.json"] = FestivalDataPackageValidator.computeSha256(it) }
        pkg["id_registry.json"]?.let { checksums["id_registry.json"] = FestivalDataPackageValidator.computeSha256(it) }
        if (pkg.containsKey("changelog.json")) {
            pkg["changelog.json"]?.let { checksums["changelog.json"] = FestivalDataPackageValidator.computeSha256(it) }
        }
        return checksums
    }

    private fun getManifestSha(pkg: Map<String, ByteArray>): String {
        return FestivalDataPackageValidator.computeSha256(pkg["manifest.json"]!!)
    }

    // 1. Leere und whitespace-only Festivaljahresdateien
    @Test
    fun testEmptyOrWhitespaceFestivalYearFile_isRejected() {
        val pkg = createValidBasePackage()
        pkg["json/festival_2026.json"] = "   \n\t  ".toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Leere/Whitespace-only Datei muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("ist leer oder enthält nur Leerzeichen") || it.contains("UTF-8") })
    }

    // 2. Fehlende und zusätzliche Festivaljahre
    @Test
    fun testUndeclaredPackageFile_isRejected() {
        val pkg = createValidBasePackage()
        pkg["extra_unapproved_file.json"] = "{}".toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Nicht deklarierte Datei muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Nicht deklarierte Datei") })
    }

    // 3. Widersprüchliche Prüfsummen
    @Test
    fun testMismatchedPackageChecksum_isRejected() {
        val pkg = createValidBasePackage()
        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg).toMutableMap()
        checksums["bands.json"] = "0000000000000000000000000000000000000000000000000000000000000000"

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Widersprüchliche Paketprüfsumme muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Abweichende SHA-256-Prüfsumme") })
    }

    @Test
    fun testContradictoryChecksumsBetweenManifestAndExpected_isRejected() {
        val pkg = createValidBasePackage()
        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg).toMutableMap()
        checksums["json/festival_2026.json"] = "1111111111111111111111111111111111111111111111111111111111111111"

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Widersprüchliche Prüfsummenangaben zur selben Datei müssen abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Widersprüchliche Prüfsummenangaben") })
    }

    // 4. Registry-Merge mit leeren Identitätsschlüsseln
    @Test
    fun testRegistryMerge_withEmptyStringKeys_mergesLosslessly() {
        val targetFile = File(tempFolder.root, "reg_empty_keys_merge.json")
        val diskReg = CentralIdRegistry()
        diskReg.getOrRegisterBand("Test Band", internalSourceKey = "src_100", musicBrainzId = "MB-100")
        diskReg.saveToFile(targetFile)

        // Local reg has empty strings for internalSourceKey and musicBrainzId
        val localReg = CentralIdRegistry()
        localReg.getOrRegisterBand("Test Band", internalSourceKey = "", musicBrainzId = "  ", spotifyId = "SP-100")

        localReg.saveToFile(targetFile)

        val reloaded = CentralIdRegistry.loadFromFile(targetFile)
        val mergedBand = reloaded.getAllBands().first { it.canonicalName == "Test Band" }

        assertEquals("src_100", mergedBand.internalSourceKey)
        assertEquals("mb-100", mergedBand.musicBrainzId)
        assertEquals("SP-100", mergedBand.spotifyId)
    }

    // 5. Widersprüchliche Identitäten ohne teilweise Veränderung
    @Test
    fun testRegistryMerge_contradictoryIdentities_rejectsWithoutPartialModification() {
        val targetFile = File(tempFolder.root, "reg_contradictory.json")
        val diskReg = CentralIdRegistry()
        diskReg.getOrRegisterBand("Test Band", internalSourceKey = "src_1", spotifyId = "SP-ORIGINAL")
        diskReg.saveToFile(targetFile)

        val localReg = CentralIdRegistry()
        localReg.getOrRegisterBand("Test Band", internalSourceKey = "src_1", spotifyId = "SP-CONTRADICTORY")

        try {
            localReg.saveToFile(targetFile)
            fail("Widersprüchliche Spotify-ID muss mit IllegalStateException abgelehnt werden")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("Widersprüchliche Registry-Identität") == true)
        }

        // Verifiziere, dass die Datei auf dem Datenträger unverändert geblieben ist
        val reloadedDisk = CentralIdRegistry.loadFromFile(targetFile)
        val diskBand = reloadedDisk.getAllBands().first { it.canonicalName == "Test Band" }
        assertEquals("SP-ORIGINAL", diskBand.spotifyId)
    }

    // 6. Konsistente Identitätsnormalisierung
    @Test
    fun testIdentityNormalization_preservesSpotifyCaseAndTrimsWhitespace() {
        val reg = CentralIdRegistry()
        val band = reg.getOrRegisterBand("  Normal Band  ", countryCode = " de ", spotifyId = "CaseSensitiveSpotifyId123")

        assertEquals("Normal Band", band.canonicalName)
        assertEquals("DE", band.countryCode)
        assertEquals("CaseSensitiveSpotifyId123", band.spotifyId) // Casing erhalten!
    }

    // 7. Manuelles Preset mit zwischenzeitlich geänderten Online-Farben
    @Test
    fun testManualPreset_prioritizesLocalSnapshotOverUpdatedOnlinePresets() {
        val snapshotPreset = ThemePreset("theme_2026", "Snapshot Theme", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = "theme_2026",
            manualPresetSnapshot = snapshotPreset
        )

        val updatedOnlineTheme = ThemePreset("theme_2026", "Online Updated Theme", 2026, ColorSet("#000", "#111", "#FFF", "#CCC", "#0F0", "#FA0", "#F00"), ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, listOf(updatedOnlineTheme))
        assertEquals("Snapshot muss gegenüber abweichendem Online-Preset priorisiert werden", "Snapshot Theme", resolved.name)
    }

    // 8. Vollständiger Theme-Serialisierungs-Roundtrip
    @Test
    fun testUserThemeSettingsSerializer_fullRoundtripWithCustomColorsAndSnapshot() {
        val customLight = ColorSet("#FFFFFF", "#F4F4F4", "#1A241A", "#4A5D4A", "#1B5E20", "#A02000", "#B71C1C")
        val customDark = ColorSet("#121812", "#1E261E", "#E8F0E8", "#A0B2A0", "#66BB6A", "#FFB74D", "#FF5252")

        val originalSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            manualPresetId = "theme_rockharz_2026",
            manualPresetSnapshot = ThemePreset.DEFAULT_ROCKHARZ,
            customLightColors = customLight,
            customDarkColors = customDark
        )

        val jsonText = UserThemeSettingsSerializer.toJson(originalSettings)
        val reloadedSettings = UserThemeSettingsSerializer.fromJson(jsonText)

        assertEquals(originalSettings.selectionMode, reloadedSettings.selectionMode)
        assertEquals(originalSettings.manualPresetId, reloadedSettings.manualPresetId)
        assertEquals(originalSettings.manualPresetSnapshot?.themeId, reloadedSettings.manualPresetSnapshot?.themeId)
        assertEquals(originalSettings.customLightColors, reloadedSettings.customLightColors)
        assertEquals(originalSettings.customDarkColors, reloadedSettings.customDarkColors)
    }

    // 9. Explizite Theme-Referenz
    @Test
    fun testResolveActiveTheme_withExplicitYearThemePresetId() {
        val themeA = ThemePreset("theme_a", "Theme A", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themeB = ThemePreset("theme_b", "Theme B", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.AUTOMATIC)
        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, listOf(themeA, themeB), yearThemePresetId = "theme_b")

        assertEquals("Explizite yearThemePresetId 'theme_b' muss aufgelöst werden", "theme_b", resolved.themeId)
    }

    // 10. Kontrast knapp unter 4,5:1
    @Test
    fun testContrastRatio_unroundedComparison() {
        // #158A00 auf #FFFFFF ergibt ca. 4.4994:1 (< 4.5)
        val ratio = ThemeValidator.calculateContrastRatio("#158A00", "#FFFFFF")
        assertTrue("Ungerundeter Kontrast für #158A00 auf #FFFFFF muss strikt unter 4.5 liegen ($ratio)", ratio < 4.5)

        val (errors, warnings) = ThemeValidator.validateColorSet(
            ColorSet("#FFFFFF", "#FFFFFF", "#158A00", "#333333", "#005500", "#A02000", "#B71C1C"),
            "Knapp Unter 4.5"
        )
        assertTrue("Keine formalen Fehler für #158A00", errors.isEmpty())
        assertFalse("Warnung für knapp unterschrittenen Kontrast erfordert", warnings.isEmpty())
    }

    // 11. Unsichere verschachtelte Quellen-URLs
    @Test
    fun testInsecureNestedSourceUrls_areRejectedByMediaValidator() {
        val refInsecure = DataSourceRef("src_1", "Source 1", url = "http://insecure.com/source")
        val (errors, _) = MediaValidator.validateDataSourceRef(refInsecure, "Test Context")

        assertFalse("Unsichere Quell-URL muss Fehler liefern", errors.isEmpty())
        assertTrue(errors.any { it.contains("Unsichere Quell-URL") })
    }

    // 12. Vollständiger 64-stelliger Cache-Hash und eindeutige Eingabecodierung
    @Test
    fun testImageCacheKeyGenerator_producesFull64CharHash_andPreventsAmbiguity() {
        val keyDash = ImageCacheKeyGenerator.generateCacheKey("band_a-b", "img_1", "https://cdn.example.com/a.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        val keyUnderscore = ImageCacheKeyGenerator.generateCacheKey("band_a_b", "img_1", "https://cdn.example.com/a.jpg", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")

        assertNotEquals("Eingabecodierung muss Verwechslungen zwischen band_a-b und band_a_b ausschließen", keyDash, keyUnderscore)

        val hashPart = keyDash.substringAfterLast("_")
        assertEquals("Cache-Schlüssel muss vollständigen 64-stelligen SHA-256 Hash nutzen", 64, hashPart.length)
        assertTrue("Hash muss gültiges Hex-Format aufweisen", hashPart.matches(Regex("^[a-fA-F0-9]{64}$")))
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.DarkThemeMode
import com.rhz2026bandplaner.data.DataSourceRef
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.ImageCacheKeyGenerator
import com.rhz2026bandplaner.data.ImageType
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.LicenseInfo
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.FileSystemException
import java.nio.file.Files

class ImportReleaseGateTest {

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
            put("background", "#F4F6F4")
            put("surface", "#FFFFFF")
            put("primaryText", "#1A241A")
            put("secondaryText", "#4A5D4A")
            put("accent", "#1B5E20")
            put("warning", "#A02000")
            put("error", "#B71C1C")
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

    // 1 & 2. Symbolischer Dateilink & Verzeichnislink
    @Test
    fun testSymbolicLinkHandling_rejectedOrReportedIfUnpermitted() {
        val packageDir = tempFolder.newFolder("pkg_symlink_test")
        val targetFile = File(packageDir, "manifest.json")
        targetFile.writeText("{}", Charsets.UTF_8)

        val linkFile = File(packageDir, "bands.json")
        var symlinkCreated = false

        try {
            Files.createSymbolicLink(linkFile.toPath(), targetFile.toPath())
            symlinkCreated = true
        } catch (_: UnsupportedOperationException) {
            println("[Blocker Gemeldet] OS unterstützt keine symbolischen Links ohne Admin/DevMode-Rechte.")
        } catch (_: FileSystemException) {
            println("[Blocker Gemeldet] Symlink-Erstellung im OS nicht berechtigt (Windows Developer Mode / Admin erforderlich).")
        } catch (_: SecurityException) {
            println("[Blocker Gemeldet] SecurityManager verbot Symlink-Erstellung.")
        }

        if (symlinkCreated) {
            val res = FestivalDataPackageValidator.validatePackageDirectory(packageDir, "0".repeat(64), emptyMap())
            assertTrue("Symbolischer Link muss als Fehler abgelehnt werden", res is PackageValidationResult.Error)
            val err = res as PackageValidationResult.Error
            assertTrue(err.errors.any { it.contains("Symbolischer") })
        }
    }

    // 3. Verzeichnislink außerhalb des Paketwurzelverzeichnisses
    @Test
    fun testDirectoryTraversal_fileOutsidePackageDirectory_isRejected() {
        val rootDir = tempFolder.newFolder("pkg_root")
        val outsideDir = tempFolder.newFolder("outside_root")
        val outsideFile = File(outsideDir, "secret.json")
        outsideFile.writeText("{}", Charsets.UTF_8)

        val linkInside = File(rootDir, "outside_link.json")
        var linkCreated = false
        try {
            Files.createSymbolicLink(linkInside.toPath(), outsideFile.toPath())
            linkCreated = true
        } catch (_: Exception) {
            println("[Blocker Gemeldet] Symlink auf externes Verzeichnis konnte vom OS nicht erstellt werden.")
        }

        if (linkCreated) {
            val res = FestivalDataPackageValidator.validatePackageDirectory(rootDir, "0".repeat(64), emptyMap())
            assertTrue("Datei außerhalb des Paketverzeichnisses muss abgelehnt werden", res is PackageValidationResult.Error)
        }
    }

    // 4. Exceeded limits immediately abort directory traversal
    @Test
    fun testExceededFileCountLimit_abortsTraversal() {
        val pkg = createValidBasePackage()
        for (i in 1..105) {
            pkg["extra_file_$i.json"] = "{}".toByteArray(Charsets.UTF_8)
        }

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Dateianzahl > 100 muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Dateianzahl im Paket") })
    }

    // 5. Leere und whitespace-only Festivaljahresdateien mit korrekter Prüfsumme
    @Test
    fun testWhitespaceFestivalYearFile_withMatchingChecksum_isRejectedForBlankContent() {
        val pkg = createValidBasePackage()
        val blankContent = "   \n\r\t  "
        val blankBytes = blankContent.toByteArray(Charsets.UTF_8)
        val blankSha = FestivalDataPackageValidator.computeSha256(blankBytes)

        pkg["json/festival_2026.json"] = blankBytes

        // Passe Manifest mit der EXAKTEN Prüfsumme des leeren Inhalts an!
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", blankSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Datei mit nur Leerzeichen muss abgelehnt werden, obwohl Prüfsumme exakt stimmt", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue("Muss leere/whitespace Datei melden und nicht bloß Prüfsummenfehler: ${err.errors}",
            err.errors.any { it.contains("ist leer oder enthält nur Leerzeichen") || it.contains("UTF-8") })
    }

    // 6. Zwei widersprüchliche Prüfsummenangaben zur selben Datei
    @Test
    fun testContradictoryChecksumsForSameFile_isRejected() {
        val pkg = createValidBasePackage()
        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg).toMutableMap()

        // Deklariere in expectedPackageChecksums einen ANDEREN Hash für json/festival_2026.json als im Manifest
        val realFestivalSha = FestivalDataPackageValidator.computeSha256(pkg["json/festival_2026.json"]!!)
        checksums["json/festival_2026.json"] = "1111111111111111111111111111111111111111111111111111111111111111"

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Widersprüchliche Prüfsummenangaben zur selben Datei müssen abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Widersprüchliche Prüfsummenangaben") })
    }

    // 7. Fehlende oder zusätzliche deklarierte Dateien
    @Test
    fun testExtraUndeclaredFileInPackage_isRejected() {
        val pkg = createValidBasePackage()
        pkg["unexpected_extra.json"] = "{}".toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Nicht deklarierte Datei muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Nicht deklarierte Datei") })
    }

    // 8. Gültiges Paket mit einem ungültigen und einem geeigneten Bandbild: Paket bleibt gültig
    @Test
    fun testValidPackage_withOneInvalidAndOneValidImage_packageSucceedsAndIsolatesInvalidImage() {
        val pkg = createValidBasePackage()

        val validLicense = LicenseInfo("CC-BY-4.0", spdxId = "CC-BY-4.0", url = "https://creativecommons.org/licenses/by/4.0/", attributionText = "Author")
        val validImg = BandImage("img_1", ImageType.PHOTO, "https://cdn.example.com/valid.jpg", license = validLicense, isApproved = true)
        val invalidImg = BandImage("img_2", ImageType.PHOTO, "file:///sdcard/invalid.jpg") // Unsichere File-URL!

        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val firstBandId = registry.getAllBands().first().bandId

        val bandsText = pkg["bands.json"]!!.toString(Charsets.UTF_8)
        val bandsArr = JSONArray(bandsText)
        val b0 = bandsArr.getJSONObject(0)

        val imgsArr = JSONArray().apply {
            put(JSONObject().apply {
                put("imageId", validImg.imageId)
                put("imageType", validImg.imageType.name)
                put("url", validImg.url)
                put("license", JSONObject().apply {
                    put("licenseName", validLicense.licenseName)
                    put("spdxId", validLicense.spdxId)
                    put("url", validLicense.url)
                    put("attributionText", validLicense.attributionText)
                })
            })
            put(JSONObject().apply {
                put("imageId", invalidImg.imageId)
                put("imageType", invalidImg.imageType.name)
                put("url", invalidImg.url)
            })
        }
        b0.put("images", imgsArr)
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Paket mit isoliertem ungültigen Bild bleibt ansonsten ERFOLGREICH valide", res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success

        assertEquals("Valides Bild ohne Freigabe befindet sich in unapprovedImagesMap", 1, success.unapprovedImagesMap[firstBandId]?.size ?: 0)
        assertEquals("Ungültiges Bild wurde isoliert in invalidImagesMap erfasst", 1, success.invalidImagesMap[firstBandId]?.size ?: 0)
        assertTrue("Sollte Warnung bezüglich isoliertem Bild enthalten", success.warnings.any { it.contains("Isoliertes ungültiges Bild") || it.contains("Bild") })
    }

    // 9. Vollständige Lizenzmetadaten ohne tatsächliche Freigabe
    @Test
    fun testLicenseInfo_unapprovedWithoutCompleteDetails() {
        val incompleteLic = LicenseInfo(licenseName = "Unknown Licence") // Keine URL, SPDX ID oder Namensnennung!
        assertFalse("Unvollständige Lizenz ohne URL/SPDX/Attribution darf nicht als freigegeben gelten", MediaValidator.isLicenseInfoComplete(incompleteLic))
    }

    // 10. Unsichere verschachtelte Quellen-URLs innerhalb eines tatsächlichen Pakets
    @Test
    fun testInsecureNestedSourceUrl_inPackage_isolatedWithWarning() {
        val pkg = createValidBasePackage()
        val yearText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(yearText)

        val insecureSources = JSONArray().apply {
            put(JSONObject().apply {
                put("sourceId", "src_insecure")
                put("sourceName", "Insecure Web Source")
                put("url", "http://insecure.com/feed") // Plain HTTP!
            })
        }
        yearObj.put("sources", insecureSources)

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Paket mit unsicherer Quellen-URL erzeugt Warnung, bleibt aber sonst als Paket valide", res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success
        assertTrue("Warnung wegen unsicherer Quell-URL erwartet", success.warnings.any { it.contains("Unsichere Quell-URL") })
    }

    // 11. Doppelte Theme-IDs
    @Test
    fun testDuplicateThemeIds_fallsBackToDefaultRockharz() {
        val themeA = ThemePreset("theme_dupe", "Theme A", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)
        val themeB = ThemePreset("theme_dupe", "Theme B", 2026, ThemePreset.DEFAULT_ROCKHARZ.lightColors, ThemePreset.DEFAULT_ROCKHARZ.darkColors)

        val settings = UserThemeSettings(selectionMode = ThemeSelectionMode.MANUAL_PRESET, manualPresetId = "theme_dupe")
        val resolved = ThemeValidator.resolveActiveTheme(settings, 2026, listOf(themeA, themeB))

        assertEquals("Doppelte/mehrdeutige Theme-IDs dürfen nicht willkürlich durch find() aufgelöst werden; Fallback auf DEFAULT_ROCKHARZ", ThemePreset.DEFAULT_ROCKHARZ.themeId, resolved.themeId)
    }

    // 12. Vollständiger Theme-Roundtrip
    @Test
    fun testThemeSettingsSerialization_fullRoundtripWithNonDefaultDarkMode() {
        val customLight = ColorSet("#FFFFFF", "#F0F0F0", "#111111", "#444444", "#008800", "#A02000", "#B71C1C")
        val customDark = ColorSet("#121812", "#1E261E", "#E8F0E8", "#A0B2A0", "#66BB6A", "#FFB74D", "#FF5252")

        val settings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.CUSTOM_COLORS,
            manualPresetId = "theme_custom",
            manualPresetSnapshot = ThemePreset.DEFAULT_ROCKHARZ,
            customLightColors = customLight,
            customDarkColors = customDark,
            darkThemeMode = DarkThemeMode.DARK // Nicht-Standard DarkThemeMode!
        )

        val json = UserThemeSettingsSerializer.toJson(settings)
        val reloaded = UserThemeSettingsSerializer.fromJson(json)

        assertEquals(settings.selectionMode, reloaded.selectionMode)
        assertEquals(settings.manualPresetId, reloaded.manualPresetId)
        assertEquals(settings.manualPresetSnapshot?.themeId, reloaded.manualPresetSnapshot?.themeId)
        assertEquals(settings.customLightColors, reloaded.customLightColors)
        assertEquals(settings.customDarkColors, reloaded.customDarkColors)
        assertEquals(DarkThemeMode.DARK, reloaded.darkThemeMode)
    }

    // 13. Registry-Normalisierung beim Laden und erneuten Registrieren
    @Test
    fun testRegistryNormalization_deserializationAndRegistration_trimsAndPreservesSpotifyCase() {
        val json = """
            {
              "version": 1,
              "bands": [
                {
                  "bandId": "band_1",
                  "canonicalName": "Heavy Band",
                  "countryCode": "FI",
                  "spotifyId": "CaseSensitiveSpotify123",
                  "knownAliases": ["Heavy"],
                  "requiresManualReview": false
                }
              ],
              "events": []
            }
        """.trimIndent()

        val reg = CentralIdRegistry.fromJsonString(json)
        val band = reg.getAllBands().first()

        assertEquals("Heavy Band", band.canonicalName)
        assertEquals("FI", band.countryCode)
        assertEquals("CaseSensitiveSpotify123", band.spotifyId)

        val registered = reg.getOrRegisterBand("  New Band  ", countryCode = "  de  ", spotifyId = "  CaseSensitiveSpotify456  ")
        assertEquals("New Band", registered.canonicalName)
        assertEquals("DE", registered.countryCode)
        assertEquals("CaseSensitiveSpotify456", registered.spotifyId)
    }
}

package com.rhz2026bandplaner

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.ColorSet
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.JsonSchemaValidator
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.SchemaType
import com.rhz2026bandplaner.data.ThemePreset
import com.rhz2026bandplaner.data.ThemeSelectionMode
import com.rhz2026bandplaner.data.UserThemeSettings
import com.rhz2026bandplaner.data.UserThemeSettingsSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class DataPackageSecurityAndroidTest {

    // 1. Laden aller sechs produktiven JSON-Schemas auf Android-Laufzeit
    @Test
    fun testAllSixJsonSchemas_loadAndValidateValidJson() {
        val manifestJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2026,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "json/festival_2026.json",
                  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
                }
              ]
            }
        """.trimIndent()

        val bandsJson = """
            [
              {
                "bandId": "band_heavysaurus",
                "name": "Heavysaurus",
                "countryCode": "FI",
                "images": [],
                "sources": []
              }
            ]
        """.trimIndent()

        val festivalYearJson = """
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "name": "ROCKHARZ 2026",
              "startDate": "2026-07-01",
              "endDate": "2026-07-04",
              "timeZone": "Europe/Berlin",
              "programStatus": "FULL_RUNNING_ORDER",
              "bandIds": ["band_heavysaurus"],
              "eventIds": ["evt_1"],
              "themePresetId": "theme_rockharz_2026",
              "dataVersion": 1,
              "publishedAt": "2026-07-05T00:00:00Z",
              "sources": [],
              "events": [
                {
                  "eventId": "evt_1",
                  "bandId": "band_heavysaurus",
                  "festivalId": "rhz-2026",
                  "type": "BAND",
                  "status": "SCHEDULED",
                  "dayDate": "2026-07-01",
                  "startTime": "2026-07-01T15:00:00",
                  "endTime": "2026-07-01T16:00:00",
                  "stage": "Dark Stage",
                  "sources": []
                }
              ]
            }
        """.trimIndent()

        val themesJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "festivalYearRef": 2026,
                "lightColors": {
                  "background": "#FFFFFF",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val changelogJson = """
            [
              {
                "changeId": "chg_001",
                "festivalId": "rhz-2026",
                "dataVersion": 1,
                "timestamp": "2026-07-01T12:00:00Z",
                "type": "NEW_BAND",
                "bandId": "band_heavysaurus"
              }
            ]
        """.trimIndent()

        val registryJson = """
            {
              "version": 1,
              "bands": [
                {
                  "bandId": "band_heavysaurus",
                  "canonicalName": "Heavysaurus",
                  "countryCode": "FI",
                  "internalSourceKey": "src_rhz_2026_band_heavysaurus",
                  "knownAliases": ["Heavysaurus"],
                  "requiresManualReview": false
                }
              ],
              "events": [
                {
                  "eventId": "evt_1",
                  "festivalId": "rhz-2026",
                  "bandId": "band_heavysaurus",
                  "type": "BAND",
                  "slotIndex": 1
                }
              ]
            }
        """.trimIndent()

        val schemas = mapOf(
            SchemaType.MANIFEST to manifestJson,
            SchemaType.BANDS to bandsJson,
            SchemaType.FESTIVAL_YEAR to festivalYearJson,
            SchemaType.THEMES to themesJson,
            SchemaType.CHANGELOG to changelogJson,
            SchemaType.ID_REGISTRY to registryJson
        )

        for ((type, json) in schemas) {
            val result = JsonSchemaValidator.validate(json, type)
            assertTrue("Schema $type validation on Android runtime must succeed: ${result.errors}", result.isValid)
        }
    }

    // 2. Gültiger und manipulierter Paketimport
    @Test
    fun testValidAndManipulatedPackageImport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(context.cacheDir, "test_pkg_import")
        testDir.mkdirs()

        try {
            val (manifestSha, checksums) = createTestPackageInDirectory(testDir)

            // Gültiger Import Kontrollfall
            val res1 = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Vollständiges Basispaket muss valide importieren: $res1", res1 is PackageValidationResult.Success)

            // Manipulierter Paketimport (Checksummen-Mismatch)
            val badChecksums = checksums.toMutableMap()
            badChecksums["bands.json"] = "0000000000000000000000000000000000000000000000000000000000000000"

            val res2 = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, badChecksums)
            assertTrue("Manipuliertes Paket muss abgelehnt werden", res2 is PackageValidationResult.Error)
        } finally {
            testDir.deleteRecursively()
        }
    }

    // 3. Atomare Registry-Speicherung und erneutes Laden im App-internen Testverzeichnis
    @Test
    fun testRegistryAtomicSaveAndLoad_onAndroidStorage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val registryFile = File(context.filesDir, "test_id_registry.json")
        if (registryFile.exists()) registryFile.delete()

        try {
            val registry = CentralIdRegistry(version = 1)
            val registeredBand = registry.getOrRegisterBand("Test Band", countryCode = "DE", spotifyId = "Spotify123")
            registry.getOrRegisterEvent("rhz-2026", registeredBand.bandId, EventType.BAND, 1)

            registry.saveToFile(registryFile)
            assertTrue("Registry-Datei muss atomar geschrieben worden sein", registryFile.exists())

            val loadedRegistry = CentralIdRegistry.loadFromFile(registryFile)
            assertEquals(1, loadedRegistry.getAllBands().size)
            assertEquals("Test Band", loadedRegistry.getAllBands().first().canonicalName)
            assertEquals("Spotify123", loadedRegistry.getAllBands().first().spotifyId)
            assertEquals(registeredBand.bandId, loadedRegistry.getAllBands().first().bandId)
            assertEquals(1, loadedRegistry.getAllEvents().size)
        } finally {
            if (registryFile.exists()) registryFile.delete()
        }
    }

    // 4a. Symbolische Dateilinks (separate Prüfung)
    @Test
    fun testSymlinkRejection_fileLink() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(context.cacheDir, "test_pkg_file_symlink")
        testDir.mkdirs()

        try {
            val (manifestSha, checksums) = createTestPackageInDirectory(testDir)

            // Nachweis des gültigen Paketimports VOR der Mutation
            val validRes = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Paket muss vor Symlink-Mutation valide sein", validRes is PackageValidationResult.Success)

            val manifestFile = File(testDir, "manifest.json")
            val symlinkFile = File(testDir, "evil_symlink.json")
            try {
                Files.createSymbolicLink(symlinkFile.toPath(), manifestFile.toPath())
            } catch (e: Exception) {
                assumeTrue("OS verweigert Erstellung symbolischer Dateilinks: ${e.message}", false)
            }

            val res = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Paket mit symbolischem Dateilink muss abgelehnt werden", res is PackageValidationResult.Error)
            val err = res as PackageValidationResult.Error
            assertTrue("Fehler muss Symlink erwähnen", err.errors.any { it.contains("Symbolischer Dateilink") })
        } finally {
            testDir.deleteRecursively()
        }
    }

    // 4b. Symbolische Verzeichnislinks (separate Prüfung)
    @Test
    fun testSymlinkRejection_directoryLink() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(context.cacheDir, "test_pkg_dir_symlink")
        testDir.mkdirs()

        try {
            val (manifestSha, checksums) = createTestPackageInDirectory(testDir)

            // Nachweis des gültigen Paketimports VOR der Mutation
            val validRes = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Paket muss vor Symlink-Mutation valide sein", validRes is PackageValidationResult.Success)

            val dataDir = File(testDir, "json")
            val symlinkDir = File(testDir, "evil_dir_link")
            try {
                Files.createSymbolicLink(symlinkDir.toPath(), dataDir.toPath())
            } catch (e: Exception) {
                assumeTrue("OS verweigert Erstellung symbolischer Verzeichnislinks: ${e.message}", false)
            }

            val res = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Paket mit symbolischem Verzeichnislink muss abgelehnt werden", res is PackageValidationResult.Error)
            val err = res as PackageValidationResult.Error
            assertTrue("Fehler muss Verzeichnis-Symlink erwähnen", err.errors.any { it.contains("Symbolischer Verzeichnislink") })
        } finally {
            testDir.deleteRecursively()
        }
    }

    // 5. Theme-Serialisierung (Vollständiger Objektvergleich)
    @Test
    fun testThemeSerialization_roundtrip() {
        val customColors = ColorSet("#111111", "#222222", "#FFFFFF", "#AAAAAA", "#FF0000", "#FFFF00", "#FF00FF")
        val preset = ThemePreset("theme_custom", "Custom Theme", 2026, customColors, customColors)
        val originalSettings = UserThemeSettings(
            selectionMode = ThemeSelectionMode.MANUAL_PRESET,
            manualPresetId = "theme_custom",
            manualPresetSnapshot = preset
        )

        val jsonText = UserThemeSettingsSerializer.toJson(originalSettings)
        val reloadedSettings = UserThemeSettingsSerializer.fromJson(jsonText)

        assertNotNull(reloadedSettings)
        assertEquals("Sämtliche Theme-Eigenschaften müssen per Objektvergleich identisch sein", originalSettings, reloadedSettings)
    }

    // 6. Medienisolierung ohne automatische Nutzungsfreigabe
    @Test
    fun testMediaIsolation_unapprovedImagesAreQuarantined() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val testDir = File(context.cacheDir, "test_pkg_media")
        testDir.mkdirs()

        try {
            val (manifestSha, checksums) = createTestPackageInDirectory(testDir)

            val res = FestivalDataPackageValidator.validatePackageDirectory(testDir, manifestSha, checksums)
            assertTrue("Base package import succeed: $res", res is PackageValidationResult.Success)

            val success = res as PackageValidationResult.Success
            val unapprovedImages = success.unapprovedImagesMap["band_test"]

            assertNotNull("Ungeprüftes Bild muss in unapprovedImagesMap isoliert sein", unapprovedImages)
            assertEquals(1, unapprovedImages!!.size)
            assertEquals("img_1", unapprovedImages.first().imageId)
            assertFalse("Ungeprüftes Bild darf nicht automatisch freigegeben (isApproved=true) sein", unapprovedImages.first().isApproved)

            val band = success.bands.find { it.bandId == "band_test" }
            assertNotNull(band)
            assertTrue("Nutzbare Künstlerdaten (band.images) dürfen keine ungeprüften Bilder enthalten", band!!.images.isEmpty())
        } finally {
            testDir.deleteRecursively()
        }
    }

    private fun createTestPackageInDirectory(testDir: File): Pair<String, Map<String, String>> {
        val registryJson = """{
          "version": 1,
          "bands": [
            {
              "bandId": "band_test",
              "canonicalName": "Test Band",
              "internalSourceKey": "src_rhz_2026_band_test",
              "knownAliases": ["Test Band"],
              "requiresManualReview": false
            }
          ],
          "events": [
            {
              "eventId": "evt_test",
              "festivalId": "rhz-2026",
              "bandId": "band_test",
              "type": "BAND",
              "slotIndex": 1
            }
          ]
        }""".trimIndent()

        val bandsJson = """[
          {
            "bandId": "band_test",
            "name": "Test Band",
            "images": [
                {
                    "imageId": "img_1",
                    "imageType": "PHOTO",
                    "url": "https://cdn.example.com/test.jpg",
                    "license": {"licenseName": "CC-BY-4.0", "url": "https://creativecommons.org/licenses/by/4.0/"}
                }
            ],
            "sources": []
          }
        ]""".trimIndent()

        val themesJson = """[
          {
            "themeId": "theme_test",
            "name": "Test Theme",
            "festivalYearRef": 2026,
            "lightColors": {
              "background": "#FFFFFF",
              "surface": "#F5F5F5",
              "primaryText": "#000000",
              "secondaryText": "#666666",
              "accent": "#FF5722",
              "warning": "#FFC107",
              "error": "#F44336"
            },
            "darkColors": {
              "background": "#121212",
              "surface": "#1E1E1E",
              "primaryText": "#FFFFFF",
              "secondaryText": "#AAAAAA",
              "accent": "#FF7043",
              "warning": "#FFD54F",
              "error": "#E57373"
            }
          }
        ]""".trimIndent()

        val changelogJson = "[]"

        val dataDir = File(testDir, "json").apply { mkdirs() }
        val festivalJsonBytes = """{
            "festivalId": "rhz-2026",
            "year": 2026,
            "name": "ROCKHARZ 2026",
            "startDate": "2026-07-01",
            "endDate": "2026-07-04",
            "timeZone": "Europe/Berlin",
            "programStatus": "FULL_RUNNING_ORDER",
            "bandIds": ["band_test"],
            "eventIds": ["evt_test"],
            "themePresetId": "theme_test",
            "dataVersion": 1,
            "publishedAt": "2026-07-05T00:00:00Z",
            "sources": [],
            "events": [
                {
                    "eventId": "evt_test",
                    "bandId": "band_test",
                    "festivalId": "rhz-2026",
                    "type": "BAND",
                    "status": "SCHEDULED",
                    "dayDate": "2026-07-01",
                    "startTime": "2026-07-01T12:00:00",
                    "endTime": "2026-07-01T13:00:00",
                    "stage": "Dark Stage",
                    "sources": []
                }
            ]
        }""".trimIndent().toByteArray(Charsets.UTF_8)
        File(dataDir, "festival_2026.json").writeBytes(festivalJsonBytes)

        val festivalSha = FestivalDataPackageValidator.computeSha256(festivalJsonBytes)

        val manifestJson = """{
          "schemaVersion": 1,
          "latestYear": 2026,
          "years": [
            {
              "festivalId": "rhz-2026",
              "year": 2026,
              "dataVersion": 1,
              "dataUrl": "json/festival_2026.json",
              "checksumSha256": "$festivalSha"
            }
          ]
        }""".trimIndent()

        val manifestFile = File(testDir, "manifest.json").apply { writeText(manifestJson) }
        val bandsFile = File(testDir, "bands.json").apply { writeText(bandsJson) }
        val themesFile = File(testDir, "themes.json").apply { writeText(themesJson) }
        val registryFile = File(testDir, "id_registry.json").apply { writeText(registryJson) }
        val changelogFile = File(testDir, "changelog.json").apply { writeText(changelogJson) }

        val manifestSha = FestivalDataPackageValidator.computeSha256(manifestFile.readBytes())

        val checksums = mapOf(
            "bands.json" to FestivalDataPackageValidator.computeSha256(bandsFile.readBytes()),
            "themes.json" to FestivalDataPackageValidator.computeSha256(themesFile.readBytes()),
            "id_registry.json" to FestivalDataPackageValidator.computeSha256(registryFile.readBytes()),
            "changelog.json" to FestivalDataPackageValidator.computeSha256(changelogFile.readBytes()),
            "json/festival_2026.json" to festivalSha
        )

        return Pair(manifestSha, checksums)
    }
}

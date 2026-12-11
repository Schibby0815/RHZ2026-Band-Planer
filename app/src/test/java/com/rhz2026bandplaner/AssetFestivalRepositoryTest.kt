package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.BundledPackageChecksums
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.RepositoryResult
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

class AssetFestivalRepositoryTest {

    private fun resolveAssetsDir(): File {
        val f1 = File("src/main/assets")
        val f2 = File("app/src/main/assets")
        return when {
            f1.exists() && File(f1, "manifest.json").exists() -> f1
            f2.exists() && File(f2, "manifest.json").exists() -> f2
            File("src/main").exists() -> f1
            else -> f2
        }
    }

    private fun createAssetStreamProvider(
        customFilesMap: Map<String, ByteArray>? = null,
        missingFiles: Set<String> = emptySet(),
    ): (String) -> InputStream? {
        val assetsFolder = resolveAssetsDir()
        return { path ->
            if (path in missingFiles) {
                null
            } else if (customFilesMap != null && customFilesMap.containsKey(path)) {
                ByteArrayInputStream(customFilesMap[path]!!)
            } else {
                val file = File(assetsFolder, path)
                if (file.exists() && file.isFile) {
                    file.inputStream()
                } else {
                    null
                }
            }
        }
    }

    private fun readBundledFilesMapFromDisk(): MutableMap<String, ByteArray> {
        val assetsFolder = resolveAssetsDir()
        val fileMap = mutableMapOf<String, ByteArray>()
        val files = listOf("manifest.json", "bands.json", "themes.json", "id_registry.json", "changelog.json", "json/festival_2026.json")
        for (f in files) {
            val file = File(assetsFolder, f)
            assertTrue("Datei '$f' muss in den physischen Assets existieren", file.exists())
            fileMap[f] = file.readBytes()
        }
        return fileMap
    }

    @Test
    fun testBundledAssets_packageIsValidAndMatchesOriginal2026Data() {
        val repository = AssetFestivalRepository(createAssetStreamProvider())
        val result = repository.loadBundledPackage()

        if (result is RepositoryResult.Error) {
            println("=== LOAD BUNDLED PACKAGE ERRORS ===")
            result.errors.forEach { println("ERROR: $it") }
        }

        assertTrue("Das gebündelte JSON-Paket aus den echten Assets muss zu 100 % valide geladen werden: $result", result is RepositoryResult.Success)
        val success = result as RepositoryResult.Success

        val bands = success.bands
        val (yearData, events) = success.yearDataList.first { it.first.year == 2026 }
        val bands2026 = success.bands.filter { b -> events.any { e -> e.bandId == b.bandId } }

        assertEquals("Exakt 58 Künstlerstammdaten in 2026 erwartet", 58, bands2026.size)
        assertEquals("Exakt 108 Künstlerstammdaten im Gesamtkatalog erwartet", 108, bands.size)
        assertEquals("Exakt 96 Events in festival_2026.json erwartet", 96, events.size)

        val concerts = events.filter { it.type == EventType.BAND }
        val signings = events.filter { it.type == EventType.SIGNING }

        assertEquals("Exakt 56 Konzerte erwartet", 56, concerts.size)
        assertEquals("Exakt 40 Autogrammstunden erwartet", 40, signings.size)
        assertEquals("Festival-ID muss 'rhz-2026' lauten", "rhz-2026", yearData.festivalId)
        assertEquals("Festival-Jahr muss 2026 sein", 2026, yearData.year)

        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val loadedEventIds = events.map { it.eventId }.toSet()

        for (origBand in rockharz2026Bands) {
            val expectedEventId = seedMap[origBand.id]
            assertNotNull("Jedes Original-Event muss ein Mapping besitzen (${origBand.id})", expectedEventId)
            assertTrue("Event-ID '$expectedEventId' muss im geladenen Repository enthalten sein", loadedEventIds.contains(expectedEventId))
        }
    }

    @Test
    fun testBundledAssets_hasNoDebugEvents() {
        val repository = AssetFestivalRepository(createAssetStreamProvider())
        val result = repository.loadBundledPackage()

        assertTrue(result is RepositoryResult.Success)
        val success = result as RepositoryResult.Success

        val (_, events) = success.yearDataList.first()

        for (evt in events) {
            assertFalse("Event '${evt.eventId}' darf kein Debug-Event sein", evt.eventId.contains("debug", ignoreCase = true))
            assertFalse("BandID '${evt.bandId}' darf kein Debug-Künstler sein", evt.bandId.contains("debug", ignoreCase = true))
        }

        for (b in success.bands) {
            assertFalse("BandID '${b.bandId}' darf kein Debug-Künstler sein", b.bandId.contains("debug", ignoreCase = true))
            assertFalse("Name '${b.name}' darf kein Debug-Name sein", b.name.contains("debug", ignoreCase = true))
        }
    }

    @Test
    fun testRepository_manipulatedBandsJson_rejectedByChecksum() {
        val fileMap = readBundledFilesMapFromDisk()
        val originalText = String(fileMap["bands.json"]!!, Charsets.UTF_8)
        val manipulatedText = originalText.replace("Heavysaurus", "Heavysaurux")
        fileMap["bands.json"] = manipulatedText.toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Formal gültige, aber manipulierte bands.json muss wegen Prüfsummenabweichung abgelehnt werden", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss Prüfsummenabweichung für bands.json melden", error.errors.any { it.contains("bands.json") && it.contains("SHA-256") })
    }

    @Test
    fun testRepository_manipulatedManifest_rejectedByChecksum() {
        val fileMap = readBundledFilesMapFromDisk()
        val originalText = String(fileMap["manifest.json"]!!, Charsets.UTF_8)
        val manipulatedText = originalText.replace("\"latestYear\": 2027", "\"latestYear\": 2028")
        fileMap["manifest.json"] = manipulatedText.toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Manipuliertes Manifest muss wegen Prüfsummenabweichung vor dem Parsing abgelehnt werden", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss Manifest-Prüfsummenfehler melden", error.errors.any { it.contains("manifest.json") && it.contains("SHA-256") })
    }

    @Test
    fun testRepository_manipulatedThemesJson_rejectedByChecksum() {
        val fileMap = readBundledFilesMapFromDisk()
        val originalText = String(fileMap["themes.json"]!!, Charsets.UTF_8)
        val manipulatedText = originalText.replace("#F4F6F4", "#F4F6F5")
        fileMap["themes.json"] = manipulatedText.toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Manipulierte themes.json muss wegen Prüfsummenabweichung abgelehnt werden", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehler muss Prüfsummenabweichung für themes.json melden", error.errors.any { it.contains("themes.json") && it.contains("SHA-256") })
    }

    @Test
    fun testRepository_manipulatedIdRegistry_rejectedByChecksum() {
        val fileMap = readBundledFilesMapFromDisk()
        val originalText = String(fileMap["id_registry.json"]!!, Charsets.UTF_8)
        val manipulatedText = originalText.replace("band_heavysaurus", "band_heavysaurux")
        fileMap["id_registry.json"] = manipulatedText.toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Manipulierte id_registry.json muss wegen Prüfsummenabweichung abgelehnt werden", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehler muss Prüfsummenabweichung für id_registry.json melden", error.errors.any { it.contains("id_registry.json") && it.contains("SHA-256") })
    }

    @Test
    fun testRepository_missingChecksumRecord_rejected() {
        val incompleteChecksums = BundledPackageChecksums.EXPECTED_CHECKSUMS.filterKeys { it != "bands.json" }
        val repository = AssetFestivalRepository(
            assetStreamProvider = createAssetStreamProvider(),
            expectedManifestSha256 = BundledPackageChecksums.EXPECTED_MANIFEST_SHA256,
            expectedPackageChecksums = incompleteChecksums
        )
        val result = repository.loadBundledPackage()

        assertTrue("Fehlender Prüfsummeneintrag muss zur Ablehnung führen", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehler muss fehlende Prüfsumme für bands.json melden", error.errors.any { it.contains("bands.json") })
    }

    @Test
    fun testRepository_invalidFilePath_rejected() {
        val fileMap = readBundledFilesMapFromDisk()
        val originalManifest = String(fileMap["manifest.json"]!!, Charsets.UTF_8)
        val manipulatedManifest = originalManifest.replace("json/festival_2026.json", "../secret.json")
        val manipulatedBytes = manipulatedManifest.toByteArray(Charsets.UTF_8)

        val openedPaths = mutableListOf<String>()

        val customStreamProvider: (String) -> InputStream? = { path ->
            openedPaths.add(path)
            if (path == "manifest.json") {
                ByteArrayInputStream(manipulatedBytes)
            } else if (fileMap.containsKey(path)) {
                ByteArrayInputStream(fileMap[path]!!)
            } else {
                null
            }
        }

        val manifestSha = FestivalDataPackageValidator.computeSha256(manipulatedBytes)
        val repository = AssetFestivalRepository(
            assetStreamProvider = customStreamProvider,
            expectedManifestSha256 = manifestSha,
            expectedPackageChecksums = BundledPackageChecksums.EXPECTED_CHECKSUMS
        )

        val result = repository.loadBundledPackage()

        assertTrue("Manifest mit unzulässigem Pfad ('../secret.json') muss strikt als Error beendet werden", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss unzulässigen Dateipfad melden", error.errors.any { it.contains("Unzulässiger Dateipfad") || it.contains("../secret.json") })
        assertFalse("Der unzulässige Pfad ('../secret.json') darf NIEMALS durch den StreamProvider geöffnet werden", openedPaths.contains("../secret.json"))
        assertFalse("Kein Pfad mit Path-Traversal ('..') darf geöffnet worden sein", openedPaths.any { it.contains("..") })
    }

    @Test
    fun testRepository_exceededFileSizeLimit_rejected() {
        val fileMap = readBundledFilesMapFromDisk()
        // Erzeuge übergroße Datei (> 10 MB)
        val hugeBytes = ByteArray(11 * 1024 * 1024) { 'A'.code.toByte() }
        fileMap["bands.json"] = hugeBytes

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Überschrittene Dateigrößengrenze muss zur Ablehnung führen", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehler muss Größeneinzellimit melden", error.errors.any { it.contains("10 MB") || it.contains("bands.json") })
    }

    @Test
    fun testRepository_invalidUtf8_rejected() {
        val fileMap = readBundledFilesMapFromDisk()
        // Füge ungültige UTF-8-Bytesequenz ein
        val invalidUtf8Bytes = byteArrayOf(0xC0.toByte(), 0xAF.toByte(), 0xFF.toByte())
        fileMap["bands.json"] = invalidUtf8Bytes

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Ungültiges UTF-8 muss zur Ablehnung führen", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehler muss UTF-8-Sequenzfehler melden", error.errors.any { it.contains("UTF-8") || it.contains("bands.json") })
    }

    @Test
    fun testRepository_missingManifestFile_returnsError() {
        val repository = AssetFestivalRepository(createAssetStreamProvider(missingFiles = setOf("manifest.json")))
        val result = repository.loadBundledPackage()

        assertTrue("Fehlendes Manifest muss expliziten Fehler liefern", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss 'manifest.json' erwähnen", error.errors.any { it.contains("manifest.json") })
    }

    @Test
    fun testRepository_missingAssetFile_returnsError() {
        val repository = AssetFestivalRepository(createAssetStreamProvider(missingFiles = setOf("json/festival_2026.json")))
        val result = repository.loadBundledPackage()

        assertTrue("Fehlende Festivaljahresdatei muss expliziten Fehler liefern", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss 'json/festival_2026.json' erwähnen", error.errors.any { it.contains("festival_2026.json") })
    }

    @Test
    fun testRepository_corruptedAssetFile_returnsError() {
        val fileMap = readBundledFilesMapFromDisk()
        fileMap["bands.json"] = "{{DEFECT_JSON_DATA".toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()

        assertTrue("Beschädigte Datei 'bands.json' muss Fehler liefern", result is RepositoryResult.Error)
        val error = result as RepositoryResult.Error
        assertTrue("Fehlermeldung muss Parsing- oder Prüfsummenfehler enthalten", error.errors.isNotEmpty())
    }

    @Test
    fun testRepository_testsDoNotRepairCorruptedAssets() {
        // Manipuliere temporär im Speicher
        val fileMap = readBundledFilesMapFromDisk()
        fileMap["bands.json"] = "DEFECT".toByteArray(Charsets.UTF_8)

        val repository = AssetFestivalRepository(createAssetStreamProvider(customFilesMap = fileMap))
        val result = repository.loadBundledPackage()
        assertTrue(result is RepositoryResult.Error)

        // Stelle sicher, dass die echten Assets auf der Festplatte unverändert valide bleiben
        val cleanRepository = AssetFestivalRepository(createAssetStreamProvider())
        val cleanResult = cleanRepository.loadBundledPackage()
        assertTrue("Physische Assets auf der Festplatte wurden durch den Test nicht beschädigt", cleanResult is RepositoryResult.Success)
    }

    @Test
    fun testRepository_parityComparisonWithOriginalData_100PercentSuccess() {
        val repository = AssetFestivalRepository(createAssetStreamProvider())
        val result = repository.loadBundledPackage()

        assertTrue(result is RepositoryResult.Success)
        val success = result as RepositoryResult.Success
        val (_, events) = success.yearDataList.first { it.first.year == 2026 }
        val bands2026 = success.bands.filter { b -> events.any { e -> e.bandId == b.bandId } }

        val parityReport = Original2026DataParityTest.performParityComparison(
            bands = bands2026,
            events = events,
            reportFileName = "repository_parity_report.txt",
            allowPhase09BEnrichments = true,
        )

        assertTrue("Paritätsbericht aus dem Repository muss 100% erfolgreich sein. Abweichungen: ${parityReport.mismatches}", parityReport.isParity100Percent)
        assertEquals("Exakt 56 Konzerte", 56, parityReport.concertCount)
        assertEquals("Exakt 40 Autogrammstunden", 40, parityReport.signingCount)
        assertEquals("Exakt 96 Events", 96, parityReport.totalEventsCount)
        assertEquals("Exakt 58 Künstler", 58, parityReport.totalBandsCount)
    }

    @Test
    fun testRepository_midnightPerformances_0600CutoffRule() {
        val repository = AssetFestivalRepository(createAssetStreamProvider())
        val result = repository.loadBundledPackage()

        assertTrue(result is RepositoryResult.Success)
        val success = result as RepositoryResult.Success
        val (_, events) = success.yearDataList.first { it.first.year == 2026 }

        val steveSeagullsEvt = events.find { it.eventId == "evt_rhz_2026_band_steve_n_seagulls_live_1" }
        assertNotNull("Steve 'N' Seagulls Event muss geladen sein", steveSeagullsEvt)
        assertEquals("Festival-Tag für Steve 'N' Seagulls muss gemäß 06:00-Uhr-Regel 2026-07-01 sein", "2026-07-01", steveSeagullsEvt!!.dayDate)
    }
}

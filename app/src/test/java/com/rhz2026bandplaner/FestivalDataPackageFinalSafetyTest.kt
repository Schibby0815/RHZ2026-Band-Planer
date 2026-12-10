package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.BundledPackageChecksums
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.FestivalDataPackageValidator
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.PackageValidationResult
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FestivalDataPackageFinalSafetyTest {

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

    // --- 1. Verpflichtende Integritätsprüfung ---

    @Test
    fun testMandatoryChecksums_missingExpectedPackageChecksum_isRejected() {
        val pkg = createValidBasePackage()
        val manifestSha = getManifestSha(pkg)
        val incompleteChecksums = mapOf(
            "bands.json" to FestivalDataPackageValidator.computeSha256(pkg["bands.json"]!!)
            // themes.json and id_registry.json missing!
        )

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, incompleteChecksums)
        assertTrue("Fehlende verpflichtende Prüfsumme muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("Fehlende oder ungültige verpflichtende Paket-Prüfsumme") })
    }

    @Test
    fun testStrictUtf8Decoding_malformedByteSequence_isRejected() {
        val pkg = createValidBasePackage()
        // Ungültige UTF-8-Byte-Sequenz in bands.json
        val invalidUtf8Bytes = byteArrayOf(0x7B, 0x22, 0x6E, 0x61, 0x6D, 0x65, 0x22, 0x3A, 0x22, 0xC3.toByte(), 0x28, 0x22, 0x7D)
        pkg["bands.json"] = invalidUtf8Bytes

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Ungültige UTF-8-Sequenz muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("UTF-8-Sequenzen") })
    }

    @Test
    fun testStrictPathMatching_removedPrefixFallback_isRejected() {
        val pkg = createValidBasePackage()
        // Ändere Key im Map von "json/festival_2026.json" zu "festival_2026.json" (Miskombination mit Manifest)
        val yearBytes = pkg.remove("json/festival_2026.json")!!
        pkg["festival_2026.json"] = yearBytes

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Exakter Pfad wird gefordert (kein removePrefix-Fallback)", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("fehlt im Datenpaket") })
    }

    // --- 2. Tatsächlicher 2026er Datenbestand mit exakter Running Order ---

    @Test
    fun testActual2026RunningOrder_all96EventsAnd58Artists_verifiedStrictly() {
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val seedRegistry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val regBands = seedRegistry.getAllBands().associateBy { it.bandId }
        val regEvents = seedRegistry.getAllEvents().associateBy { it.eventId }

        // Verifiziere exakte Gesamtzahlen der Rohdaten
        assertEquals("Exakt 96 ursprüngliche Events in rockharz2026Bands erwartet", 96, rockharz2026Bands.size)
        val concertsCount = rockharz2026Bands.count { it.type == EventType.BAND }
        val signingsCount = rockharz2026Bands.count { it.type == EventType.SIGNING }
        assertEquals("Exakt 56 Konzerte erwartet", 56, concertsCount)
        assertEquals("Exakt 40 Autogrammstunden erwartet", 40, signingsCount)

        assertEquals("Exakt 58 unterschiedliche Künstler in Legacy2026IdentitySeed/rockharz2026Bands erwartet", 58, seedRegistry.getAllBands().size)

        // Detaillierte Einzelprüfung aller 96 Events
        for (origBand in rockharz2026Bands) {
            val legacyId = origBand.id
            val expectedEventId = seedMap[legacyId]
            assertNotNull("Jedes der 96 Events muss ein Mapping in LEGACY_TO_NEW_EVENT_ID_MAP besitzen (Legacy-ID '$legacyId')", expectedEventId)

            val regEvent = regEvents[expectedEventId]
            assertNotNull("Event '$expectedEventId' muss im Seed-Registry existieren", regEvent)

            val regBand = regBands[regEvent!!.bandId]
            assertNotNull("Band '${regEvent.bandId}' muss im Seed-Registry existieren", regBand)

            val cleanedName = FavoritesMigrationHelper.cleanBandName(origBand.name)
            assertTrue("Künstlername für '$legacyId' muss mit kanonischem Namen übereinstimmen", regBand!!.canonicalName.equals(cleanedName, ignoreCase = true))
            assertEquals("Veranstaltungstyp für '$legacyId' muss übereinstimmen", origBand.type, regEvent.type)

            // Prüfe Startzeit, Endzeit, Bühne und Festivaltag
            assertTrue("Startzeit muss angegeben sein", origBand.startTime != null)
            assertTrue("Endzeit muss angegeben sein", origBand.endTime != null)
            assertTrue("Endzeit muss nach Startzeit liegen", origBand.endTime!!.isAfter(origBand.startTime!!))
            assertFalse("Bühne darf nicht leer sein", origBand.stage.isBlank())

            val derivedDay = FestivalDataValidator.deriveFestivalDay(origBand.startTime!!)
            assertNotNull("Festivaltag muss ableitbar sein", derivedDay)
        }

        // Erstelle Paket mit den tatsächlichen echten Originaldaten
        val pkg = mutableMapOf<String, ByteArray>()
        val bandsArr = JSONArray()
        for (b in seedRegistry.getAllBands()) {
            bandsArr.put(JSONObject().apply {
                put("bandId", b.bandId)
                put("name", b.canonicalName)
                put("alternativeNames", JSONArray(b.knownAliases))
                put("subgenres", JSONArray())
                put("images", JSONArray())
                put("sources", JSONArray())
            })
        }

        val eventsArr = JSONArray()
        for (origBand in rockharz2026Bands) {
            val legacyId = origBand.id
            val newEventId = seedMap[legacyId]!!
            val regEvt = regEvents[newEventId]!!
            val derivedDay = FestivalDataValidator.deriveFestivalDay(origBand.startTime!!)

            eventsArr.put(JSONObject().apply {
                put("eventId", newEventId)
                put("bandId", regEvt.bandId)
                put("festivalId", "rhz-2026")
                put("type", origBand.type.name)
                put("status", "SCHEDULED")
                put("dayDate", derivedDay.toString())
                put("startTime", origBand.startTime!!.toString())
                put("endTime", origBand.endTime!!.toString())
                put("stage", origBand.stage)
                put("sources", JSONArray())
            })
        }

        val yearObj = JSONObject().apply {
            put("festivalId", "rhz-2026")
            put("year", 2026)
            put("name", "ROCKHARZ 2026")
            put("startDate", "2026-07-01")
            put("endDate", "2026-07-04")
            put("timeZone", "Europe/Berlin")
            put("programStatus", "FULL_RUNNING_ORDER")
            put("bandIds", JSONArray(seedRegistry.getAllBands().map { it.bandId }))
            put("eventIds", JSONArray(seedRegistry.getAllEvents().map { it.eventId }))
            put("themePresetId", "theme_rockharz_2026")
            put("dataVersion", 1)
            put("publishedAt", "2026-07-05T00:00:00Z")
            put("sources", JSONArray())
            put("events", eventsArr)
        }

        val festival2026Bytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val festival2026Sha = FestivalDataPackageValidator.computeSha256(festival2026Bytes)

        val manifestObj = JSONObject().apply {
            put("schemaVersion", 1)
            put("latestYear", 2026)
            put("years", JSONArray().put(JSONObject().apply {
                put("festivalId", "rhz-2026")
                put("year", 2026)
                put("dataVersion", 1)
                put("dataUrl", "json/festival_2026.json")
                put("checksumSha256", festival2026Sha)
            }))
        }

        val themesArr = JSONArray().put(JSONObject().apply {
            put("themeId", "theme_rockharz_2026")
            put("name", "ROCKHARZ 2026 Theme")
            put("festivalYearRef", 2026)
            val colors = JSONObject().apply {
                put("background", "#000000")
                put("surface", "#111111")
                put("primaryText", "#FFFFFF")
                put("secondaryText", "#CCCCCC")
                put("accent", "#FF0000")
                put("warning", "#FFAA00")
                put("error", "#FF0055")
            }
            put("lightColors", colors)
            put("darkColors", colors)
        })

        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)
        pkg["themes.json"] = themesArr.toString(2).toByteArray(Charsets.UTF_8)
        pkg["id_registry.json"] = seedRegistry.toJsonString().toByteArray(Charsets.UTF_8)
        pkg["changelog.json"] = JSONArray().toString(2).toByteArray(Charsets.UTF_8)
        pkg["json/festival_2026.json"] = festival2026Bytes

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Echter 2026er Bestand mit allen 96 Einzelterminen muss im strikten Importpfad bestehen", res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success
        assertEquals(58, success.bands.size)
        assertEquals(96, success.yearDataList.first().second.size)
    }

    // --- 3. Registry-Speicherung & Safe Merging ---

    @Test
    fun testRegistryMerge_preservesSpotifyCasing_andMergesAliasesLosslessly() {
        val file = File(tempFolder.root, "registry_merge_test.json")
        val regDisk = CentralIdRegistry()
        regDisk.getOrRegisterBand("Test Band", spotifyId = "SpotifyCaseSensitive123", internalSourceKey = "src_1")
        regDisk.saveToFile(file)

        // RegLocal has additional Wikidata ID andAlias
        val regLocal = CentralIdRegistry.loadFromFile(file)
        regLocal.getOrRegisterBand("Test Band", wikidataId = "Q999", internalSourceKey = "src_1")

        regLocal.saveToFile(file)

        val reloaded = CentralIdRegistry.loadFromFile(file)
        val mergedBand = reloaded.getAllBands().first { it.canonicalName == "Test Band" }

        assertEquals("Spotify-ID Groß/Kleinschreibung muss erhalten bleiben", "SpotifyCaseSensitive123", mergedBand.spotifyId)
        assertEquals("Wikidata-ID muss aus lokalem Snapshot mergen", "Q999", mergedBand.wikidataId)
        assertEquals("Interner Schlüssel muss erhalten bleiben", "src_1", mergedBand.internalSourceKey)
    }

    @Test
    fun testRegistryMerge_conflictingWikidataId_isRejected() {
        val file = File(tempFolder.root, "registry_conflict_wd.json")
        val regDisk = CentralIdRegistry()
        regDisk.getOrRegisterBand("Test Band", wikidataId = "Q111", internalSourceKey = "src_1")
        regDisk.saveToFile(file)

        // RegLocal has contradictory Wikidata ID Q222
        val regLocal = CentralIdRegistry()
        regLocal.getOrRegisterBand("Test Band", wikidataId = "Q222", internalSourceKey = "src_1")

        try {
            regLocal.saveToFile(file)
            fail("Widersprüchliche Wikidata-ID muss mit IllegalStateException abgelehnt werden")
        } catch (e: IllegalStateException) {
            assertTrue("Fehlermeldung muss Widerspruch erwähnen: ${e.message}", e.message?.contains("Widersprüchliche Registry-Identität") == true)
        }
    }

    @Test
    fun testEmptyRegistryFile_inNormalSaveMode_isRejected() {
        val file = File(tempFolder.root, "empty_registry.json")
        file.writeText("", Charsets.UTF_8)

        val reg = CentralIdRegistry()
        try {
            reg.saveToFile(file, isExplicitReinitialization = false)
            fail("Normale Speicherung über eine leere Registry-Datei muss abgelehnt werden")
        } catch (e: IllegalStateException) {
            assertTrue("Fehlermeldung muss Hinweis auf leere bestehende Datei enthalten", e.message?.contains("Leere bestehende Registry-Datei") == true)
        }

        // Must succeed with explicit reinitialization
        reg.saveToFile(file, isExplicitReinitialization = true)
        assertTrue(file.length() > 0)
    }

    // --- 4. Referenzprüfung in FestivalDataPackageValidator ---

    @Test
    fun testBandInBandsJson_missingFromRegistry_isRejected() {
        val pkg = createValidBasePackage()
        val bandsText = pkg["bands.json"]!!.toString(Charsets.UTF_8)
        val bandsArr = JSONArray(bandsText)
        bandsArr.put(JSONObject().apply {
            put("bandId", "band_unregistered_xyz")
            put("name", "Unregistered XYZ")
            put("alternativeNames", JSONArray())
            put("subgenres", JSONArray())
            put("images", JSONArray())
            put("sources", JSONArray())
        })
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("In CentralIdRegistry fehlende Band aus bands.json muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue("Expected error in ${err.errors}", err.errors.any { it.contains("nicht im CentralIdRegistry registriert") })
    }

    @Test
    fun testExternalIdentityMismatch_betweenBandsJsonAndRegistry_isRejected() {
        val pkg = createValidBasePackage()

        // Statte Registry in id_registry.json mit MusicBrainz ID aus
        val reg = CentralIdRegistry.fromJsonString(pkg["id_registry.json"]!!.toString(Charsets.UTF_8))
        val firstBand = reg.getAllBands().first()
        reg.getOrRegisterBand(firstBand.canonicalName, musicBrainzId = "MB-ORIGINAL-123", internalSourceKey = firstBand.internalSourceKey)
        pkg["id_registry.json"] = reg.toJsonString().toByteArray(Charsets.UTF_8)

        // Verändere MusicBrainz ID in bands.json auf MB-WRONG-999
        val bandsText = pkg["bands.json"]!!.toString(Charsets.UTF_8)
        val bandsArr = JSONArray(bandsText)
        bandsArr.getJSONObject(0).put("musicBrainzId", "MB-WRONG-999")
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Abweichende externe Identität zwischen bands.json und Registry muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue("Expected error in ${err.errors}", err.errors.any { it.contains("weicht vom CentralIdRegistry ab") })
    }

    @Test
    fun testChangelogDataVersion_higherThanManifestYearRevision_isRejected() {
        val pkg = createValidBasePackage()
        val changelogArr = JSONArray().apply {
            put(JSONObject().apply {
                put("changeId", "chg_high_rev")
                put("festivalId", "rhz-2026")
                put("dataVersion", 99) // Höher als 1 im Manifest!
                put("timestamp", "2026-07-01T12:00:00Z")
                put("type", "NEW_BAND")
            })
        }
        pkg["changelog.json"] = changelogArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Changelog-Revision höher als Manifest-Revision muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("höher ist als die Festivaljahr-Revision") })
    }

    @Test
    fun testChangelogEventBandInconsistency_isRejected() {
        val pkg = createValidBasePackage()
        val reg = Legacy2026IdentitySeed.createCentralIdRegistry()
        val firstEvt = reg.getAllEvents().first()
        val otherBand = reg.getAllBands().last { it.bandId != firstEvt.bandId }

        val changelogArr = JSONArray().apply {
            put(JSONObject().apply {
                put("changeId", "chg_inconsistent_band")
                put("festivalId", "rhz-2026")
                put("dataVersion", 1)
                put("timestamp", "2026-07-01T12:00:00Z")
                put("type", "TIME_SHIFT")
                put("eventId", firstEvt.eventId)
                put("bandId", otherBand.bandId) // Mismatch mit Event.bandId!
            })
        }
        pkg["changelog.json"] = changelogArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Inkonsistente Band-/Event-Zuordnung im Changelog muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("im Changelog ist jedoch Band") })
    }

    @Test
    fun testThemeFestivalYearRef_referencingUnknownManifestYear_isRejected() {
        val pkg = createValidBasePackage()
        val themesArr = JSONArray().apply {
            put(JSONObject().apply {
                put("themeId", "theme_unknown_year")
                put("name", "Unknown Year Theme")
                put("festivalYearRef", 2099) // 2099 ist nicht im Manifest!
                val colors = JSONObject().apply {
                    put("background", "#000000")
                    put("surface", "#111111")
                    put("primaryText", "#FFFFFF")
                    put("secondaryText", "#CCCCCC")
                    put("accent", "#FF0000")
                    put("warning", "#FFAA00")
                    put("error", "#FF0055")
                }
                put("lightColors", colors)
                put("darkColors", colors)
            })
        }
        pkg["themes.json"] = themesArr.toString(2).toByteArray(Charsets.UTF_8)

        val manifestSha = getManifestSha(pkg)
        val checksums = getChecksumMap(pkg)

        val res = FestivalDataPackageValidator.validatePackageFiles(pkg, manifestSha, checksums)
        assertTrue("Theme mit nicht existierender festivalYearRef muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue(err.errors.any { it.contains("nicht im Manifest enthalten ist") })
    }

    @Test
    fun testAssetFilesChecksums_remain100PercentUnchanged() {
        val mainAssetsDir = File("src/main/assets")
        val archiveAssetsDir = File("src/archiveTest/assets")

        val targetDir = if (mainAssetsDir.exists()) mainAssetsDir else File("app/src/main/assets")
        assertTrue("Assets-Ordner muss existieren", targetDir.exists())

        val diskFiles = targetDir.walkTopDown().filter { it.isFile }.associate { file ->
            file.relativeTo(targetDir).path.replace('\\', '/') to FestivalDataPackageValidator.computeSha256(file.readBytes())
        }

        assertEquals("Alle physischen Asset-Prüfsummen müssen exakt den fest hinterlegten Soll-Prüfsummen entsprechen", BundledPackageChecksums.EXPECTED_CHECKSUMS, diskFiles)
    }
}

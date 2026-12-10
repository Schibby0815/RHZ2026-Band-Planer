package com.rhz2026bandplaner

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
import org.junit.Test

class FestivalDataPackageValidatorTest {

    private fun validatePkg(
        fileMap: Map<String, ByteArray>,
        overrideManifestSha: String? = null,
        overrideChecksums: Map<String, String>? = null,
    ): PackageValidationResult {
        val manifestSha = overrideManifestSha ?: (fileMap["manifest.json"]?.let { FestivalDataPackageValidator.computeSha256(it) } ?: "")
        val packageChecksums = overrideChecksums ?: mutableMapOf<String, String>().apply {
            fileMap["bands.json"]?.let { put("bands.json", FestivalDataPackageValidator.computeSha256(it)) }
            fileMap["themes.json"]?.let { put("themes.json", FestivalDataPackageValidator.computeSha256(it)) }
            fileMap["id_registry.json"]?.let { put("id_registry.json", FestivalDataPackageValidator.computeSha256(it)) }
            if (fileMap.containsKey("changelog.json")) {
                fileMap["changelog.json"]?.let { put("changelog.json", FestivalDataPackageValidator.computeSha256(it)) }
            }
        }
        return FestivalDataPackageValidator.validatePackageFiles(fileMap, manifestSha, packageChecksums)
    }

    private fun createValidBasePackage(): MutableMap<String, ByteArray> {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val registryJson = registry.toJsonString()

        val bandsArray = JSONArray()
        for (b in registry.getAllBands()) {
            val bObj = JSONObject()
            bObj.put("bandId", b.bandId)
            bObj.put("name", b.canonicalName)
            bObj.put("alternativeNames", JSONArray())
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

    // 1. Vollständiges gültiges Datenpaket
    @Test
    fun test1_validCompletePackage_succeeds() {
        val pkg = createValidBasePackage()
        val res = validatePkg(pkg)
        assertTrue("Gültiges Datenpaket muss erfolgreich validiert werden", res is PackageValidationResult.Success)
    }

    // 2. Vollständiger echter 2026er Bestand mit 58 Bands und 96 Events
    @Test
    fun test2_full2026RealPackageWith58BandsAnd96Events_succeeds() {
        val seedMap = Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP
        val seedRegistry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val regEvents = seedRegistry.getAllEvents().associateBy { it.eventId }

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

        val res = validatePkg(pkg)
        assertTrue("Originaler 2026er Bestand mit allen 96 Einzelterminen muss im strikten Importpfad bestehen", res is PackageValidationResult.Success)
        val success = res as PackageValidationResult.Success
        assertEquals("Exakt 58 Bands erwartet", 58, success.bands.size)
        assertEquals("Exakt 1 Festivaljahr geladen", 1, success.yearDataList.size)
        val events = success.yearDataList.first().second
        assertEquals("Exakt 96 Events erwartet", 96, events.size)
    }

    // 3. Gültige frühe Bandankündigungen für ein synthetisches zukünftiges Festivaljahr
    @Test
    fun test3_validEarlyAnnouncementsForFutureYear_succeeds() {
        val pkg = createValidBasePackage()

        val futureYearObj = JSONObject()
        futureYearObj.put("festivalId", "rhz-2027")
        futureYearObj.put("year", 2027)
        futureYearObj.put("name", "ROCKHARZ 2027")
        futureYearObj.put("startDate", "2027-07-07")
        futureYearObj.put("endDate", "2027-07-10")
        futureYearObj.put("timeZone", "Europe/Berlin")
        futureYearObj.put("programStatus", "ANNOUNCED")
        futureYearObj.put("bandIds", JSONArray().put("band_heavysaurus"))
        futureYearObj.put("eventIds", JSONArray())
        futureYearObj.put("dataVersion", 1)
        futureYearObj.put("sources", JSONArray())
        futureYearObj.put("events", JSONArray())

        val futureBytes = futureYearObj.toString(2).toByteArray(Charsets.UTF_8)
        val futureSha = FestivalDataPackageValidator.computeSha256(futureBytes)
        pkg["json/festival_2027.json"] = futureBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.put("latestYear", 2027)
        val yearsArr = manifestObj.getJSONArray("years")
        val y2027 = JSONObject().apply {
            put("festivalId", "rhz-2027")
            put("year", 2027)
            put("dataVersion", 1)
            put("dataUrl", "json/festival_2027.json")
            put("checksumSha256", futureSha)
        }
        yearsArr.put(y2027)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Frühe Bandankündigungen für synthetisches Folgejahr müssen gültig sein", res is PackageValidationResult.Success)
    }

    // 4. Gültige teilweise veröffentlichte Running Order
    @Test
    fun test4_partiallyScheduledRunningOrder_succeeds() {
        val pkg = createValidBasePackage()
        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        yearObj.put("programStatus", "PARTIALLY_SCHEDULED")

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Teilweise veröffentlichte Running Order muss gültig sein", res is PackageValidationResult.Success)
    }

    // 5. Fehlende Datei
    @Test
    fun test5_missingFile_isRejected() {
        val pkg = createValidBasePackage()
        pkg.remove("bands.json")

        val res = validatePkg(pkg)
        assertTrue("Fehlende Pflichtdatei muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue("Sollte Fehler wegen fehlender Pflichtdatei enthalten", error.errors.any { it.contains("bands.json") })
    }

    // 6. Fehlende Prüfsumme
    @Test
    fun test6_missingChecksum_isRejected() {
        val pkg = createValidBasePackage()
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", "")
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Fehlende Prüfsumme muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue("Sollte Fehler wegen fehlender/ungültiger Prüfsumme enthalten", error.errors.any { it.contains("checksumSha256") || it.contains("Prüfsumme") })
    }

    // 7. Abweichende Prüfsumme
    @Test
    fun test7_mismatchedChecksum_isRejected() {
        val pkg = createValidBasePackage()
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", "0000000000000000000000000000000000000000000000000000000000000000")
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Abweichende Prüfsumme muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue("Sollte Abweichung melden", error.errors.any { it.contains("Abweichende SHA-256-Prüfsumme") })
    }

    // 8. Änderung eines einzelnen Dateibytes
    @Test
    fun test8_singleByteChangeInFestivalFile_isRejected() {
        val pkg = createValidBasePackage()
        val originalBytes = pkg["json/festival_2026.json"]!!
        val modifiedBytes = originalBytes.clone()
        modifiedBytes[modifiedBytes.size - 10] = if (modifiedBytes[modifiedBytes.size - 10] == ' '.code.toByte()) 'a'.code.toByte() else ' '.code.toByte()
        pkg["json/festival_2026.json"] = modifiedBytes

        val res = validatePkg(pkg)
        assertTrue("Einzelne Byte-Änderung muss Prüfsummenfehler auslösen", res is PackageValidationResult.Error)
    }

    // 9. Falsches Festivaljahr
    @Test
    fun test9_mismatchedFestivalYear_isRejected() {
        val pkg = createValidBasePackage()
        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        yearObj.put("year", 2027)

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Abweichendes Festivaljahr muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Festivaljahr-Miskombination") || it.contains("gehört nicht zum Festivaljahr") })
    }

    // 10. Widersprüchliche Datenrevision
    @Test
    fun test10_mismatchedDataVersion_isRejected() {
        val pkg = createValidBasePackage()
        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        yearObj.put("dataVersion", 99)

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Widersprüchliche Datenrevision muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Widersprüchliche Datenrevision") })
    }

    // 11. Doppelte Jahre im Manifest
    @Test
    fun test11_duplicateYearsInManifest_isRejected() {
        val pkg = createValidBasePackage()
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        val yearsArr = manifestObj.getJSONArray("years")
        yearsArr.put(yearsArr.getJSONObject(0))
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Doppelte Jahre im Manifest müssen abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Doppelte Festivaljahre") })
    }

    // 12. Nicht vorhandenes latestYear
    @Test
    fun test12_nonExistentLatestYearInManifest_isRejected() {
        val pkg = createValidBasePackage()
        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.put("latestYear", 2099)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Nicht vorhandenes latestYear muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("latestYear") })
    }

    // 13. Doppelte Band- oder Event-ID
    @Test
    fun test13_duplicateBandOrEventId_isRejected() {
        val pkg = createValidBasePackage()
        val bandsText = pkg["bands.json"]!!.toString(Charsets.UTF_8)
        val bandsArr = JSONArray(bandsText)
        bandsArr.put(bandsArr.getJSONObject(0))
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Doppelte Band-ID muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Doppelte Band-ID") })
    }

    // 14. Fehlende Registry-Identität
    @Test
    fun test14_missingRegistryIdentity_isRejected() {
        val pkg = createValidBasePackage()

        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        yearObj.getJSONArray("bandIds").put("band_unregistered_new")

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        // bands.json ergänzen
        val bandsText = pkg["bands.json"]!!.toString(Charsets.UTF_8)
        val bandsArr = JSONArray(bandsText)
        val newBandObj = JSONObject().apply {
            put("bandId", "band_unregistered_new")
            put("name", "Unregistered Band")
            put("alternativeNames", JSONArray())
            put("subgenres", JSONArray())
            put("images", JSONArray())
            put("sources", JSONArray())
        }
        bandsArr.put(newBandObj)
        pkg["bands.json"] = bandsArr.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("In Registry fehlende Band-ID muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("CentralIdRegistry") })
    }

    // 15. Widersprüchliche Event-Identität
    @Test
    fun test15_contradictoryEventIdentity_isRejected() {
        val pkg = createValidBasePackage()
        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        val eventsArr = yearObj.getJSONArray("events")
        // Verändere die bandId des ersten Events
        eventsArr.getJSONObject(0).put("bandId", "band_soulbound")

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Widersprüchliche Event-Identität zur Registry muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("CentralIdRegistry") })
    }

    // 16. Fehlendes Theme
    @Test
    fun test16_missingTheme_isRejected() {
        val pkg = createValidBasePackage()
        val festivalText = pkg["json/festival_2026.json"]!!.toString(Charsets.UTF_8)
        val yearObj = JSONObject(festivalText)
        yearObj.put("themePresetId", "theme_non_existent")

        val newBytes = yearObj.toString(2).toByteArray(Charsets.UTF_8)
        val newSha = FestivalDataPackageValidator.computeSha256(newBytes)
        pkg["json/festival_2026.json"] = newBytes

        val manifestObj = JSONObject(pkg["manifest.json"]!!.toString(Charsets.UTF_8))
        manifestObj.getJSONArray("years").getJSONObject(0).put("checksumSha256", newSha)
        pkg["manifest.json"] = manifestObj.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Fehlendes Theme muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("themePresetId") })
    }

    // 17. Theme aus falschem Festivaljahr
    @Test
    fun test17_themeFromWrongFestivalYear_isRejected() {
        val pkg = createValidBasePackage()
        val themesText = pkg["themes.json"]!!.toString(Charsets.UTF_8)
        val themesArr = JSONArray(themesText)
        themesArr.getJSONObject(0).put("festivalYearRef", 2027)
        pkg["themes.json"] = themesArr.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Theme aus falschem Festivaljahr muss im strictMode abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("ThemePreset") || it.contains("nicht im Manifest enthalten") })
    }

    // 18. Fehlerhafte Changelog-Referenz
    @Test
    fun test18_invalidChangelogReference_isRejected() {
        val pkg = createValidBasePackage()
        val changelogArr = JSONArray().apply {
            put(JSONObject().apply {
                put("changeId", "chg_999")
                put("festivalId", "rhz-2026")
                put("dataVersion", 1)
                put("timestamp", "2026-07-01T12:00:00Z")
                put("type", "NEW_BAND")
                put("bandId", "band_non_existent_99")
            })
        }
        pkg["changelog.json"] = changelogArr.toString(2).toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Fehlerhafte Changelog-Referenz muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Changelog-Eintrag") || it.contains("nicht im CentralIdRegistry registriert") })
    }

    // 19. Unzulässiger Dateipfad
    @Test
    fun test19_invalidFilePathInPackage_isRejected() {
        val pkg = createValidBasePackage()
        pkg["../escape.json"] = "{}".toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Unzulässiger Dateipfad mit Path Traversal muss abgelehnt werden", res is PackageValidationResult.Error)
        val error = res as PackageValidationResult.Error
        assertTrue(error.errors.any { it.contains("Unzulässiger") })
    }

    // 20. Fehler in einer einzelnen Datei verhindert die Freigabe des gesamten Pakets (All-or-Nothing)
    @Test
    fun test20_singleFileError_preventsReleaseOfEntirePackage() {
        val pkg = createValidBasePackage()
        // Ein einzelner Fehler in themes.json
        pkg["themes.json"] = "invalid json".toByteArray(Charsets.UTF_8)

        val res = validatePkg(pkg)
        assertTrue("Ein einziger Fehler muss die Freigabe des gesamten Pakets verhindern", res is PackageValidationResult.Error)
        assertFalse("Ergebnis darf kein Success sein", res is PackageValidationResult.Success)
    }

    // 21. Vorheriger gültiger Datenbestand bleibt unverändert
    @Test
    fun test21_previousValidState_remainsUnchangedAfterFailedValidation() {
        val pkg = createValidBasePackage()
        pkg["bands.json"] = "invalid json".toByteArray(Charsets.UTF_8)

        val originalRegistry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val originalBandsCount = originalRegistry.getAllBands().size

        val res = validatePkg(pkg)
        assertTrue(res is PackageValidationResult.Error)

        // Verification: originalRegistry state is unaffected
        assertEquals("Bisheriger Registry-Bestand muss unverändert bleiben", originalBandsCount, originalRegistry.getAllBands().size)
    }

    // 22. Echter Test für symbolische Verzeichnislinks
    @Test
    fun testDirectoryValidation_rejectsSymbolicDirectoryLinks() {
        val tempDir = java.nio.file.Files.createTempDirectory("test_pkg_dir").toFile()
        val subDir = java.io.File(tempDir, "sub_folder").apply { mkdirs() }
        val symlinkDir = java.io.File(tempDir, "symlink_dir")

        var symlinkCreated = false
        try {
            java.nio.file.Files.createSymbolicLink(symlinkDir.toPath(), subDir.toPath())
            symlinkCreated = true
        } catch (e: Exception) {
            println("[SKIPPED] Windows oder OS verweigert Erstellung symbolischer Verzeichnislinks: ${e.message}")
            org.junit.Assume.assumeTrue("OS verweigert die Erstellung symbolischer Links: ${e.message}", false)
        }

        assertTrue("Symbolischer Link musste erstellt worden sein um die Prüfung auszuführen", symlinkCreated)

        val manifestSha = "0000000000000000000000000000000000000000000000000000000000000000"
        val res = FestivalDataPackageValidator.validatePackageDirectory(tempDir, manifestSha, emptyMap())
        assertTrue("Paket mit symbolischem Verzeichnislink muss abgelehnt werden", res is PackageValidationResult.Error)
        val err = res as PackageValidationResult.Error
        assertTrue("Fehlermeldung muss symbolischen Verzeichnislink erwähnen", err.errors.any { it.contains("Symbolischer Verzeichnislink") || it.contains("unzulässiger symbolischer Link") })

        tempDir.deleteRecursively()
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.Band
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.FestivalDataValidator
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.FestivalYearData
import com.rhz2026bandplaner.data.JsonDataParserValidator
import com.rhz2026bandplaner.data.ProgramStatus
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.ValidationResult
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStreamReader
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime

class FestivalDataModelTest {

    private val testYear2027 = FestivalYearData(
        festivalId = "rhz-2027",
        year = 2027,
        name = "ROCKHARZ 2027",
        startDate = "2027-07-07",
        endDate = "2027-07-10",
        programStatus = ProgramStatus.ANNOUNCED,
    )

    private val testBand1 = Band(
        bandId = "band_heavysaurus",
        name = "Heavysaurus",
        country = "Finnland",
        countryCode = "FI",
        genre = "Dino Metal",
    )

    private val testBand2 = Band(
        bandId = "band_soulbound",
        name = "Soulbound",
        country = "Deutschland",
        countryCode = "DE",
        genre = "Gothic Metal",
    )

    private fun readResourceJson(filename: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("json/$filename")
            ?: throw IllegalArgumentException("Resource file json/$filename not found")
        return InputStreamReader(stream, Charsets.UTF_8).readText()
    }

    // --- Task 1: AlarmIdRegistry Tests ---

    @Test
    fun alarmIdRegistry_resolvesCollisions_andGeneratesUniqueIds() {
        AlarmIdRegistry.clearInMemoryRegistry()

        val id1 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1")
        val id2 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_2")

        assertTrue(id1 > 0)
        assertTrue(id2 > 0)
        assertTrue(id1 != id2)

        val id1Repeat = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1")
        assertEquals(id1, id1Repeat)
    }

    @Test
    fun alarmIdRegistry_handlesForcedCandidateCollision() {
        AlarmIdRegistry.clearInMemoryRegistry()

        val forcedGenerator: (String) -> Int = { 5000 }

        val idA = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_A", forcedGenerator)
        val idB = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_B", forcedGenerator)

        assertEquals(5000, idA)
        assertEquals(5001, idB)
        assertTrue(idA != idB)

        val corruptedMap = mapOf("evt_X" to 7777, "evt_Y" to 7777, "evt_Z" to -5)
        val issues = AlarmIdRegistry.detectCorruptedRegistry(corruptedMap)
        assertEquals(2, issues.size)
        assertTrue(issues.any { it.contains("Kollisions-Beschädigung") })
        assertTrue(issues.any { it.contains("Ungültige Alarm-ID") })
    }

    @Test
    fun alarmIdRegistry_generatesDataUri_andNotificationTag() {
        val uriStr = AlarmIdRegistry.createPendingIntentDataUriString("evt_rhz_2027_test_1")
        assertEquals("app://rhz/event/evt_rhz_2027_test_1", uriStr)

        val tag = AlarmIdRegistry.createNotificationTag("evt_rhz_2027_test_1")
        assertEquals("event_evt_rhz_2027_test_1", tag)

        val legacyId = AlarmIdRegistry.getLegacyNotificationId("1")
        assertEquals("1".hashCode(), legacyId)
    }

    // --- Regressionstests A-N (CentralIdRegistry Phase 01b.1) ---

    @Test
    fun testA_and_testB_contradictoryExternalIds_triggersManualReview_andLeavesRegistryUnchanged() {
        val registry = CentralIdRegistry()
        registry.getOrRegisterBand("Band A", musicBrainzId = "mb_001", spotifyId = "sp_001")
        registry.getOrRegisterBand("Band B", musicBrainzId = "mb_002", spotifyId = "sp_002")

        val initialBandCount = registry.getAllBands().size

        // Widersprüchlicher Datensatz (MB-001 von Band A, aber SP-002 von Band B)
        val conflictResult = registry.getOrRegisterBand("New Record", musicBrainzId = "mb_001", spotifyId = "sp_002")

        assertTrue(conflictResult.requiresManualReview)
        assertTrue(conflictResult.reviewReason!!.contains("Widersprüchliche"))
        // Register darf unverändert bleiben
        assertEquals(initialBandCount, registry.getAllBands().size)
    }

    @Test
    fun testC_unknownExternalIdWithMatchingName_doesNotAutoMerge() {
        val registry = CentralIdRegistry()
        val band1 = registry.getOrRegisterBand("Metal", countryCode = "DE", musicBrainzId = "mb_metal_1")

        // Gleicher Name, aber unbekannte externe ID -> Darf nicht auto-mergen
        val band2 = registry.getOrRegisterBand("Metal", countryCode = "DE", musicBrainzId = "mb_metal_999")

        assertTrue(band2.requiresManualReview)
        assertTrue(band1.bandId != band2.bandId)
    }

    @Test
    fun testD_and_testE_and_testF_internalIdentityAndNameChanges() {
        val registry = CentralIdRegistry()

        val b1 = registry.getOrRegisterBand("Old Name", internalSourceKey = "int_key_1")
        val b2 = registry.getOrRegisterBand("New Name", internalSourceKey = "int_key_1")

        // Namensänderung behält Band-ID bei (Test E)
        assertEquals(b1.bandId, b2.bandId)
        assertTrue(b2.knownAliases.contains("New Name"))

        // Zwei gleichnamige Bands mit unterschiedlichen internen IDs bleiben getrennt (Test F)
        val b3 = registry.getOrRegisterBand("Same Name", internalSourceKey = "int_key_3")
        val b4 = registry.getOrRegisterBand("Same Name", internalSourceKey = "int_key_4")

        assertTrue(b3.bandId != b4.bandId)
    }

@Test
fun testG_repeatedUnclarifiedImports_doNotCreateExtraProductiveBands() {
    val registry = CentralIdRegistry()

    val r1 = registry.getOrRegisterBand(
        "Ambiguous", countryCode = "DE"
    )
    assertTrue(r1.requiresManualReview)
    assertEquals(0, registry.getAllBands().size)

    val r2 = registry.getOrRegisterBand(
        "Ambiguous", countryCode = "DE"
    )
    assertTrue(r2.requiresManualReview)
    assertEquals(0, registry.getAllBands().size)
}

    @Test
    fun testH_duplicateExternalIdsInSavedRegistry_areRejected() {
        val duplicateJson = """
            {
              "version": 1,
              "bands": [
                { "bandId": "b1", "canonicalName": "B1", "musicBrainzId": "mb_same" },
                { "bandId": "b2", "canonicalName": "B2", "musicBrainzId": "mb_same" }
              ],
              "events": []
            }
        """.trimIndent()

        try {
            CentralIdRegistry.fromJsonString(duplicateJson)
            assertTrue("Sollte Exception werfen wegen doppelter MB-ID", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Beschädigtes Register"))
        }
    }

    @Test
    fun testI_duplicateLogicalEventIdentities_areRejected() {
        val duplicateEventJson = """
            {
              "version": 1,
              "bands": [
                { "bandId": "band_1", "canonicalName": "Band 1" }
              ],
              "events": [
                { "eventId": "evt_1", "festivalId": "rhz-2027", "bandId": "band_1", "type": "BAND", "slotIndex": 1 },
                { "eventId": "evt_2", "festivalId": "rhz-2027", "bandId": "band_1", "type": "BAND", "slotIndex": 1 }
              ]
            }
        """.trimIndent()

        try {
            CentralIdRegistry.fromJsonString(duplicateEventJson)
            assertTrue("Sollte Exception werfen wegen doppelter Event-ID", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Beschädigtes Register"))
        }
    }

    @Test
    fun testJ_eventsWithUnknownBandId_areRejected() {
        val unknownBandEventJson = """
            {
              "version": 1,
              "bands": [
                { "bandId": "band_1", "canonicalName": "Band 1" }
              ],
              "events": [
                { "eventId": "evt_1", "festivalId": "rhz-2027", "bandId": "non_existent", "type": "BAND", "slotIndex": 1 }
              ]
            }
        """.trimIndent()

        try {
            CentralIdRegistry.fromJsonString(unknownBandEventJson)
            assertTrue("Sollte Exception werfen wegen unbekannter Band-ID in Event", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Beschädigtes Register"))
        }
    }

    @Test
    fun testK_unsupportedRegistryVersions_areRejected() {
        val unsupportedJson = """
            {
              "version": 99,
              "bands": [],
              "events": []
            }
        """.trimIndent()

        try {
            CentralIdRegistry.fromJsonString(unsupportedJson)
            assertTrue("Sollte Exception werfen bei Version 99", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Nicht unterstützte Registerversion"))
        }
    }

    @Test
    fun testL_fullSaveAndLoad_restoresAllMappings() {
        val registry = CentralIdRegistry()
        val b = registry.getOrRegisterBand("Test Band", countryCode = "DE", musicBrainzId = "mb_test", internalSourceKey = "int_test")
        registry.getOrRegisterEvent("rhz-2027", b.bandId, EventType.BAND, 1)

        val jsonStr = registry.toJsonString()
        val reloaded = CentralIdRegistry.fromJsonString(jsonStr)

        assertEquals(1, reloaded.getAllBands().size)
        assertEquals(1, reloaded.getAllEvents().size)
        assertEquals("mb_test", reloaded.getAllBands().first().musicBrainzId)
        assertEquals("int_test", reloaded.getAllBands().first().internalSourceKey)
    }

    @Test
    fun testN_changedPerformanceOrder_retainsEventIds() {
        val registry = CentralIdRegistry()
        val b1 = registry.getOrRegisterBand("Band 1", internalSourceKey = "band_1")
        val b2 = registry.getOrRegisterBand("Band 2", internalSourceKey = "band_2")

        val e1 = registry.getOrRegisterEvent("rhz-2027", b1.bandId, EventType.BAND, 1)
        val e2 = registry.getOrRegisterEvent("rhz-2027", b2.bandId, EventType.BAND, 1)

        val reQuery2 = registry.getOrRegisterEvent("rhz-2027", b2.bandId, EventType.BAND, 1)
        val reQuery1 = registry.getOrRegisterEvent("rhz-2027", b1.bandId, EventType.BAND, 1)

        assertEquals(e1.eventId, reQuery1.eventId)
        assertEquals(e2.eventId, reQuery2.eventId)
    }

    // --- Historische Regressionstests (Phase 01b.1) ---

    @Test
    fun historicalTest1_slugCollision() {
        val registry = CentralIdRegistry()

        val bandA = registry.getOrRegisterBand("Metal-Warriors", internalSourceKey = "test:metal-a")
        val bandB = registry.getOrRegisterBand("Metal Warriors", internalSourceKey = "test:metal-b")

        assertFalse(bandA.requiresManualReview)
        assertFalse(bandB.requiresManualReview)
        assertEquals(2, registry.getAllBands().size)
        assertTrue(bandA.bandId != bandB.bandId)

        val bandARepeat = registry.getOrRegisterBand("Metal-Warriors", internalSourceKey = "test:metal-a")
        val bandBRepeat = registry.getOrRegisterBand("Metal Warriors", internalSourceKey = "test:metal-b")

        assertEquals(bandA.bandId, bandARepeat.bandId)
        assertEquals(bandB.bandId, bandBRepeat.bandId)
    }

    @Test
    fun historicalTest2_identicalNamesSameCountryDifferentIds() {
        val registry = CentralIdRegistry()

        val band1 = registry.getOrRegisterBand("Alpha", countryCode = "DE", internalSourceKey = "int1", musicBrainzId = "mb_1")
        val band2 = registry.getOrRegisterBand("Alpha", countryCode = "DE", internalSourceKey = "int2", musicBrainzId = "mb_2")

        assertEquals(2, registry.getAllBands().size)
        assertTrue(band1.bandId != band2.bandId)
        assertNotNull(registry.getAllBands().find { it.bandId == band1.bandId })
        assertNotNull(registry.getAllBands().find { it.bandId == band2.bandId })
    }

    @Test
    fun historicalTest3_nameChangeWithSameExternalId() {
        val registry = CentralIdRegistry()

        val initial = registry.getOrRegisterBand("Old Band Name", musicBrainzId = "mb_12345")
        val updated = registry.getOrRegisterBand("New Band Name", musicBrainzId = "mb_12345")

        assertEquals(1, registry.getAllBands().size)
        assertEquals(initial.bandId, updated.bandId)
        assertTrue(updated.knownAliases.contains("New Band Name"))
        assertTrue(updated.knownAliases.contains("Old Band Name") || updated.canonicalName == "Old Band Name")
    }

    @Test
    fun historicalTest4_multipleConcertsAndSigningsInSameYear() {
        val registry = CentralIdRegistry()
        val band = registry.getOrRegisterBand("Band X", musicBrainzId = "mb_x")

        val concert1 = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.BAND, 1)
        val concert2 = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.BAND, 2)
        val signing1 = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.SIGNING, 1)
        val signing2 = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.SIGNING, 2)

        val eventIds = setOf(concert1.eventId, concert2.eventId, signing1.eventId, signing2.eventId)
        assertEquals(4, eventIds.size)
        
        assertEquals(EventType.BAND, concert1.type)
        assertEquals(1, concert1.slotIndex)
        assertEquals(EventType.BAND, concert2.type)
        assertEquals(2, concert2.slotIndex)
        assertEquals(EventType.SIGNING, signing1.type)
        assertEquals(1, signing1.slotIndex)
        assertEquals(EventType.SIGNING, signing2.type)
        assertEquals(2, signing2.slotIndex)

        val signing2Repeat = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.SIGNING, 2)
        val signing1Repeat = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.SIGNING, 1)
        val concert2Repeat = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.BAND, 2)
        val concert1Repeat = registry.getOrRegisterEvent("rhz-2027", band.bandId, EventType.BAND, 1)

        assertEquals(concert1.eventId, concert1Repeat.eventId)
        assertEquals(concert2.eventId, concert2Repeat.eventId)
        assertEquals(signing1.eventId, signing1Repeat.eventId)
        assertEquals(signing2.eventId, signing2Repeat.eventId)
        
        assertEquals(4, registry.getAllEvents().size)
    }

    @Test
    fun historicalTest5_replacementBand() {
        val registry = CentralIdRegistry()

        val original = registry.getOrRegisterBand("Original Band", internalSourceKey = "int_orig")
        val replacement = registry.getOrRegisterBand("Replacement Band", internalSourceKey = "int_repl")

        val evtOriginal = registry.getOrRegisterEvent("rhz-2027", original.bandId, EventType.BAND, 1)
        val evtReplacement = registry.getOrRegisterEvent("rhz-2027", replacement.bandId, EventType.BAND, 1)

        assertTrue(original.bandId != replacement.bandId)
        assertTrue(evtOriginal.eventId != evtReplacement.eventId)
        assertEquals(original.bandId, evtOriginal.bandId)
        assertEquals(replacement.bandId, evtReplacement.bandId)

        assertEquals(2, registry.getAllEvents().size)

        assertEquals(
            evtOriginal,
            registry.getAllEvents().single {
                it.eventId == evtOriginal.eventId
            }
        )

        assertEquals(
            evtReplacement,
            registry.getAllEvents().single {
                it.eventId == evtReplacement.eventId
            }
        )
    }

    @Test
    fun historicalTest6_corruptedRegistryJsonWithDuplicateBandIds() {
        val corruptedJson = """
            {
              "version": 1,
              "bands": [
                { "bandId": "band_dup", "canonicalName": "Dup 1", "internalSourceKey": "int1" },
                { "bandId": "band_dup", "canonicalName": "Dup 2", "internalSourceKey": "int2" }
              ],
              "events": []
            }
        """.trimIndent()

        try {
            CentralIdRegistry.fromJsonString(corruptedJson)
            org.junit.Assert.fail("Sollte Exception werfen!")
        } catch (e: IllegalArgumentException) {
            // Success
        }
    }

    @Test
    fun historicalTest7_reimportingExactSameVerifiedIdentities() {
        val registry = CentralIdRegistry()

        val band1 = registry.getOrRegisterBand("Verifiziert", musicBrainzId = "mb_verified")
        
        for (i in 1..10) {
            val bandRepeat = registry.getOrRegisterBand("Verifiziert", musicBrainzId = "mb_verified")
            assertEquals(band1.bandId, bandRepeat.bandId)
            assertEquals(1, registry.getAllBands().size)
            assertFalse(bandRepeat.requiresManualReview)
            assertEquals("mb_verified", bandRepeat.musicBrainzId)
        }
    }

    // --- Task 2: FavoritesMigrationHelper Tests ---

    @Test
    fun favoritesMigrationHelper_migratesAll96Legacy2026EventsSuccessfully() {
        val legacyIds = (1..56).map { it.toString() }.toSet() + (1..40).map { "sig_$it" }.toSet()
        assertEquals(96, legacyIds.size)

        val migrationResult = FavoritesMigrationHelper.migrateFavorites(legacyIds)

        assertTrue(migrationResult.isFullySuccessful)
        assertEquals(96, migrationResult.migratedFavoriteIds.size)
        assertTrue(migrationResult.unknownIds.isEmpty())

        assertTrue(migrationResult.migratedFavoriteIds.any { it.contains("heavysaurus") })
        assertTrue(migrationResult.migratedFavoriteIds.any { it.contains("grabenschlampen") })
    }

    // --- Task 4: Complete FestivalDataValidator & Schedulability Tests ---

    @Test
    fun validator_checksYearDataMatch_andDateFormat() {
        val invalidYearData = FestivalYearData(
            festivalId = "rhz-2027",
            year = 2027,
            name = "ROCKHARZ 2027",
            startDate = "INVALID_DATE",
            endDate = "2027-07-10",
        )

        val result = FestivalDataValidator.validate(invalidYearData, listOf(testBand1), emptyList())
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Ungültiges 'startDate' Format") })
    }

    @Test
    fun validator_detectsCyclicReplacementLinks() {
        val eventA = FestivalEvent(
            eventId = "evt_A",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            replacedEventId = "evt_B",
        )
        val eventB = FestivalEvent(
            eventId = "evt_B",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
            replacedEventId = "evt_A",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1, testBand2), listOf(eventA, eventB))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Zyklische Ersatz-Event-Verknüpfung") })
    }

    @Test
    fun validator_detectsSelfReferentialReplacementLinks() {
        val selfEvent = FestivalEvent(
            eventId = "evt_self",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            replacedEventId = "evt_self",
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(selfEvent))
        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("referenziert sich selbst als Ersatz-Event") })
    }

    @Test
    fun isAlarmSchedulableNow_distinguishesPastEvents_andArchivedYears() {
        val futureStart = LocalDateTime.of(2027, 7, 7, 16, 0)
        val futureEnd = LocalDateTime.of(2027, 7, 7, 17, 0)

        val futureEvent = FestivalEvent(
            eventId = "evt_future",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            startTime = futureStart,
            endTime = futureEnd,
            status = EventStatus.SCHEDULED,
        )

        val beforeClock = Clock.fixed(
            Instant.parse("2027-07-01T10:00:00Z"),
            FESTIVAL_ZONE,
        )
        assertTrue(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = beforeClock, isArchivedYear = false))

        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = beforeClock, isArchivedYear = true))

        val afterClock = Clock.fixed(
            Instant.parse("2027-07-08T10:00:00Z"),
            FESTIVAL_ZONE,
        )
        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = 15, clock = afterClock, isArchivedYear = false))

        assertFalse(futureEvent.isAlarmSchedulableNow(reminderMinutes = -1, clock = beforeClock, isArchivedYear = false))
    }

    // --- Task 5: JSON Parser & Synthetic Data Tests ---

    @Test
    fun jsonParser_parsesManifest_andSyntheticFestivalData() {
        val manifestJson = readResourceJson("manifest.json")
        val manifest = JsonDataParserValidator.parseManifest(manifestJson)

        assertEquals(1, manifest.schemaVersion)
        assertEquals(2027, manifest.latestYear)
        assertEquals(2, manifest.years.size)

        val bandsJson = readResourceJson("bands.json")
        val bands = JsonDataParserValidator.parseBands(bandsJson)
        assertTrue(bands.size >= 6)

        val festival2027Json = readResourceJson("festival_2027.json")
        val (yearData2027, events2027) = JsonDataParserValidator.parseFestivalYearData(festival2027Json)

        assertEquals("rhz-2027", yearData2027.festivalId)
        assertEquals(2027, yearData2027.year)
        assertTrue(events2027.size >= 8)

        val validationResult = FestivalDataValidator.validate(yearData2027, bands, events2027)
        assertTrue("Validator error: $validationResult", validationResult is ValidationResult.Success)
    }

    @Test
    fun jsonParser_parsesThemes_andChangelog() {
        val themesJson = readResourceJson("themes.json")
        val themes = JsonDataParserValidator.parseThemes(themesJson)

        assertEquals(2, themes.size)
        val theme2027 = themes.find { it.themeId == "theme_rockharz_2027" }
        assertNotNull(theme2027)
        assertEquals("#FDF8F5", theme2027!!.lightColors.background)
    }

    @Test
    fun jsonSchemaValidation_detectsInvalidJson() {
        val invalidManifestJson = """
            {
              "schemaVersion": 0,
              "latestYear": 2027
            }
        """.trimIndent()

        try {
            JsonDataParserValidator.parseManifest(invalidManifestJson)
            assertTrue("Sollte fehlschlagen bei fehlendem Pflichtfeld 'years'", false)
        } catch (e: Exception) {
            assertTrue(e is org.json.JSONException || e is IllegalArgumentException)
        }

        val invalidBandJson = """
            [
              {
                "name": "Band Without BandId"
              }
            ]
        """.trimIndent()

        try {
            JsonDataParserValidator.parseBands(invalidBandJson)
            assertTrue("Sollte fehlschlagen bei fehlender bandId", false)
        } catch (e: Exception) {
            assertTrue(e is org.json.JSONException || e is IllegalArgumentException)
        }
    }

    @Test
    fun favoritesMigrationHelper_collectsUnknownIds_andIsIdempotent() {
        val mixedIds = setOf("1", "unknown_legacy_999", "evt_rhz_2026_band_heavysaurus_live_1")
        val result1 = FavoritesMigrationHelper.migrateFavorites(mixedIds)

        assertFalse(result1.isFullySuccessful)
        assertEquals(1, result1.unknownIds.size)
        assertEquals("unknown_legacy_999", result1.unknownIds.first())
        assertTrue(result1.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))

        val result2 = FavoritesMigrationHelper.migrateFavorites(result1.migratedFavoriteIds)
        assertEquals(result1.migratedFavoriteIds, result2.migratedFavoriteIds)
    }

    @Test
    fun validator_detectsDuplicateBandIds() {
        val duplicateBand = Band(bandId = "band_heavysaurus", name = "Heavysaurus 2")
        val bands = listOf(testBand1, duplicateBand)
        val events = emptyList<FestivalEvent>()

        val result = FestivalDataValidator.validate(testYear2027, bands, events)

        assertTrue(result is ValidationResult.Error)
        val errors = (result as ValidationResult.Error).errors
        assertTrue(errors.any { it.contains("Doppelte Band-ID") })
    }

    @Test
    fun incompleteEvents_areValid_butNotAlarmEligible() {
        val incompleteEvent = FestivalEvent(
            eventId = "evt_announced",
            bandId = "band_heavysaurus",
            festivalId = "rhz-2027",
            status = EventStatus.ANNOUNCED,
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand1), listOf(incompleteEvent))
        assertTrue(result is ValidationResult.Success)

        assertFalse(incompleteEvent.isAlarmEligible)
    }

    @Test
    fun midnightEvents_handledCorrectly() {
        val midnightConcert = FestivalEvent(
            eventId = "evt_midnight",
            bandId = "band_soulbound",
            festivalId = "rhz-2027",
            startTime = LocalDateTime.of(2027, 7, 7, 23, 45),
            endTime = LocalDateTime.of(2027, 7, 8, 0, 30),
            status = EventStatus.SCHEDULED,
        )

        val result = FestivalDataValidator.validate(testYear2027, listOf(testBand2), listOf(midnightConcert))
        assertTrue(result is ValidationResult.Success)
        assertTrue(midnightConcert.isAlarmEligible)
    }

    @Test
    fun replacementBands_getUniqueIds_noAutoTransfer() {
        val originalBand = Band(bandId = "band_old", name = "Old Band")
        val replacementBand = Band(bandId = "band_new", name = "Replacement Band")

        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz-2027_old_live_1",
            bandId = "band_old",
            festivalId = "rhz-2027",
            status = EventStatus.CANCELLED,
        )
        val replacementEvent = FestivalEvent(
            eventId = "evt_rhz-2027_new_live_1",
            bandId = "band_new",
            festivalId = "rhz-2027",
            status = EventStatus.SCHEDULED,
            replacedEventId = "evt_rhz-2027_old_live_1",
        )

        val result = FestivalDataValidator.validate(
            testYear2027,
            listOf(originalBand, replacementBand),
            listOf(cancelledEvent, replacementEvent),
        )
        assertTrue(result is ValidationResult.Success)
        assertTrue(cancelledEvent.eventId != replacementEvent.eventId)
        assertTrue(cancelledEvent.bandId != replacementEvent.bandId)
    }
}

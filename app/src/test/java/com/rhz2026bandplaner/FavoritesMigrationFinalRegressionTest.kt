package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.FestivalEvent
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

class FavoritesMigrationFinalRegressionTest {

    private fun loadCanonicalJsonArray(): JSONArray {
        val mappingJsonText = File("src/test/resources/json/migration_mapping_2026.json").readText()
        return JSONArray(mappingJsonText)
    }

    @Test
    fun test1_all96JsonEntriesPossessUniqueLegacyAndEventIds() {
        val array = loadCanonicalJsonArray()
        assertEquals(96, array.length())

        val legacyIdsSeen = mutableSetOf<String>()
        val newEventIdsSeen = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val legacyId = obj.getString("legacyEventId")
            val newEventId = obj.getString("newEventId")

            assertTrue("Legacy-ID '$legacyId' an Index $i muss eindeutig sein", legacyIdsSeen.add(legacyId))
            assertTrue("Neue Event-ID '$newEventId' an Index $i muss eindeutig sein", newEventIdsSeen.add(newEventId))
        }

        assertEquals(96, legacyIdsSeen.size)
        assertEquals(96, newEventIdsSeen.size)
    }

    @Test
    fun test2_completeMatchOfLegacyIdSets_betweenJsonOriginalDataAndHelper() {
        val jsonArray = loadCanonicalJsonArray()
        val jsonLegacyIds = (0 until jsonArray.length()).map { jsonArray.getJSONObject(it).getString("legacyEventId") }.toSet()
        val originalLegacyIds = rockharz2026Bands.map { it.id }.toSet()
        val mapLegacyIds = FavoritesMigrationHelper.legacyToNewEventIdMap.keys

        assertEquals("Menge der Alt-IDs im JSON muss exakt mit rockharz2026Bands übereinstimmen", originalLegacyIds, jsonLegacyIds)
        assertEquals("Menge der Alt-IDs im Helper-Mapping muss exakt mit rockharz2026Bands übereinstimmen", originalLegacyIds, mapLegacyIds)
    }

    @Test
    fun test3_all58BandIdentitiesAnd96EventIdentitiesExistInCentralIdRegistry() {
        val registry = FavoritesMigrationHelper.centralRegistry

        val registeredBands = registry.getAllBands()
        val registeredEvents = registry.getAllEvents()

        assertEquals("CentralIdRegistry muss genau 58 Künstleridentitäten enthalten", 58, registeredBands.size)
        assertEquals("CentralIdRegistry muss genau 96 Event-Identitäten enthalten", 96, registeredEvents.size)

        for (event in registeredEvents) {
            assertTrue("Event '${event.eventId}' verweist auf gültige Band '${event.bandId}'", registeredBands.any { it.bandId == event.bandId })
        }
    }

    @Test
    fun test4_invalidBandOrEventReferences_areRejectedWhenValidatingRawMapping() {
        val invalidObj = JSONObject().apply {
            put("legacyEventId", "999")
            put("newEventId", "evt_invalid")
            put("bandId", "band_invalid")
            put("cleanedArtistName", "Invalid Band")
            put("festivalId", "wrong-festival-2026")
            put("eventType", "BAND")
        }
        val invalidArray = JSONArray().put(invalidObj)

        val issues = FavoritesMigrationHelper.validateMappingJson(invalidArray)
        assertTrue("Falsche Festival-ID muss durch die produktive Validierungsfunktion abgelehnt werden", issues.any { it.contains("wrong-festival-2026") })
    }

    @Test
    fun test5_injectedDuplicateLegacyIds_areRejectedBeforeMapConversion() {
        val duplicateArray = JSONArray().apply {
            put(JSONObject().apply {
                put("legacyEventId", "1")
                put("newEventId", "evt_rhz_2026_band_heavysaurus_live_1")
                put("bandId", "band_heavysaurus")
                put("cleanedArtistName", "Heavysaurus")
                put("festivalId", "rhz-2026")
                put("eventType", "BAND")
            })
            put(JSONObject().apply {
                put("legacyEventId", "1") // Doppelte legacyEventId vor Map-Konvertierung
                put("newEventId", "evt_rhz_2026_band_soulbound_live_1")
                put("bandId", "band_soulbound")
                put("cleanedArtistName", "Soulbound")
                put("festivalId", "rhz-2026")
                put("eventType", "BAND")
            })
        }

        val issues = FavoritesMigrationHelper.validateMappingJson(duplicateArray)
        assertTrue("Doppelte legacyEventId muss vor der Map-Konvertierung erkannt werden", issues.any { it.contains("Doppelte legacyEventId '1'") })
    }

    @Test
    fun test6_injectedDuplicateTargetEventIds_areRejected() {
        val duplicateTargetArray = JSONArray().apply {
            put(JSONObject().apply {
                put("legacyEventId", "1")
                put("newEventId", "evt_rhz_2026_same")
                put("bandId", "band_1")
                put("cleanedArtistName", "Artist 1")
                put("festivalId", "rhz-2026")
                put("eventType", "BAND")
            })
            put(JSONObject().apply {
                put("legacyEventId", "2")
                put("newEventId", "evt_rhz_2026_same")
                put("bandId", "band_2")
                put("cleanedArtistName", "Artist 2")
                put("festivalId", "rhz-2026")
                put("eventType", "BAND")
            })
        }

        val issues = FavoritesMigrationHelper.validateMappingJson(duplicateTargetArray)
        assertTrue("Doppelte newEventId muss durch die produktive Validierungsfunktion abgelehnt werden", issues.any { it.contains("Doppelte newEventId 'evt_rhz_2026_same'") })
    }

    @Test
    fun test7_twoPerformancesOfSameBand_retainFixedIdentities_regardlessOfProcessingOrder() {
        val testRegistryOrderA = CentralIdRegistry()
        val testRegistryOrderB = CentralIdRegistry()

        val concertBand = rockharz2026Bands.first { it.id == "1" }
        val signingBand = rockharz2026Bands.first { it.id == "sig_2" }

        val bandA = testRegistryOrderA.getOrRegisterBand(
            name = FavoritesMigrationHelper.cleanBandName(concertBand.name),
            internalSourceKey = "src_rhz_2026_band_heavysaurus"
        )
        val eventA1 = testRegistryOrderA.getOrRegisterEvent("rhz-2026", bandA.bandId, EventType.BAND, 1)

        val bandA2 = testRegistryOrderA.getOrRegisterBand(
            name = FavoritesMigrationHelper.cleanBandName(signingBand.name),
            internalSourceKey = "src_rhz_2026_band_heavysaurus"
        )
        val eventA2 = testRegistryOrderA.getOrRegisterEvent("rhz-2026", bandA2.bandId, EventType.SIGNING, 1)

        val bandB = testRegistryOrderB.getOrRegisterBand(
            name = FavoritesMigrationHelper.cleanBandName(signingBand.name),
            internalSourceKey = "src_rhz_2026_band_heavysaurus"
        )
        val eventB2 = testRegistryOrderB.getOrRegisterEvent("rhz-2026", bandB.bandId, EventType.SIGNING, 1)

        val bandB2 = testRegistryOrderB.getOrRegisterBand(
            name = FavoritesMigrationHelper.cleanBandName(concertBand.name),
            internalSourceKey = "src_rhz_2026_band_heavysaurus"
        )
        val eventB1 = testRegistryOrderB.getOrRegisterEvent("rhz-2026", bandB2.bandId, EventType.BAND, 1)

        assertEquals("Künstler-ID muss bei beiden Verarbeitungsreihenfolgen identisch sein", bandA.bandId, bandB.bandId)
        assertEquals("Konzert-Event-ID muss bei beiden Verarbeitungsreihenfolgen identisch sein", eventA1.eventId, eventB1.eventId)
        assertEquals("Autogramm-Event-ID muss bei beiden Verarbeitungsreihenfolgen identisch sein", eventA2.eventId, eventB2.eventId)
    }

    @Test
    fun test8_mixed2026And2027ValidationLists_doNotAllowTransferTo2027() {
        val mixedValidSet = setOf(
            "evt_rhz_2026_band_heavysaurus_live_1",
            "evt_rhz_2027_band_blind_guardian_live_1"
        )

        val res = FavoritesMigrationHelper.migrateFavorites(
            legacyFavoriteIds = setOf("1", "evt_rhz_2027_band_blind_guardian_live_1"),
            validNewEventIds = mixedValidSet
        )

        assertTrue("2026er Event 1 muss migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))
        assertFalse("2027er Event-ID darf NICHT übernommen werden", res.migratedFavoriteIds.contains("evt_rhz_2027_band_blind_guardian_live_1"))
        assertTrue("2027er Event-ID muss in unknownIds landen", res.unknownIds.contains("evt_rhz_2027_band_blind_guardian_live_1"))
    }

    @Test
    fun test9_cancelledEventAndReplacementEvent_remainSeparate() {
        val cancelledEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_cancelled_artist_live_1",
            bandId = "band_cancelled_artist",
            festivalId = "rhz-2026",
            type = EventType.BAND,
            dayDate = "2026-07-02",
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            stage = "Dark Stage",
            status = EventStatus.CANCELLED,
            replacedEventId = "evt_rhz_2026_band_replacement_artist_live_1",
            sources = emptyList()
        )

        val replacementEvent = FestivalEvent(
            eventId = "evt_rhz_2026_band_replacement_artist_live_1",
            bandId = "band_replacement_artist",
            festivalId = "rhz-2026",
            type = EventType.BAND,
            dayDate = "2026-07-02",
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            stage = "Dark Stage",
            status = EventStatus.SCHEDULED,
            replacedEventId = null,
            sources = emptyList()
        )

        val validEvents = setOf(cancelledEvent.eventId, replacementEvent.eventId)

        val res = FavoritesMigrationHelper.migrateFavorites(setOf(cancelledEvent.eventId), validNewEventIds = validEvents)

        assertTrue(res.migratedFavoriteIds.contains(cancelledEvent.eventId))
        assertFalse("Favorit abgesagter Band darf nicht auf das Ersatz-Event übergehen", res.migratedFavoriteIds.contains(replacementEvent.eventId))
    }

    @Test
    fun test10_debugTestEvents_excludedFromProductiveMapping() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        val testEventId = "debug_test_event_id"
        assertFalse("Debug-Test-Events dürfen nicht im produktiven Migrationsmapping enthalten sein", map.containsKey(testEventId))
        assertFalse("Debug-Test-Events dürfen nicht als Ziel-ID vorkommen", map.values.any { it.contains("debug") })
    }

    @Test
    fun test11_knownOldEvent_missingFromTargetDataset_reportedAsUnclarified() {
        val datasetWithout1 = rockharz2026Bands.filter { it.id != "1" }
            .map { FavoritesMigrationHelper.legacyToNewEventIdMap[it.id]!! }
            .toSet()

        val res = FavoritesMigrationHelper.migrateFavorites(setOf("1"), validNewEventIds = datasetWithout1)

        assertTrue(res.unknownIds.contains("1"))
        assertFalse(res.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))
    }

    @Test
    fun test12_fullMatchOfAllEventMetadata_includingCentralIdRegistryReferences() {
        val array = loadCanonicalJsonArray()
        val reg = FavoritesMigrationHelper.centralRegistry

        val regBands = reg.getAllBands()
        val regEvents = reg.getAllEvents()

        assertEquals("JSON-Mapping muss 96 Einträge besitzen", 96, array.length())

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val legacyId = obj.getString("legacyEventId")
            val newEventId = obj.getString("newEventId")
            val bandId = obj.getString("bandId")
            val originalName = obj.getString("originalDisplayName")
            val cleanedName = obj.getString("cleanedArtistName")
            val festivalId = obj.getString("festivalId")
            val year = obj.getInt("festivalYear")
            val eventTypeStr = obj.getString("eventType")
            val stage = obj.getString("stage")

            val band = rockharz2026Bands.first { it.id == legacyId }

            assertEquals(band.name, originalName)
            assertEquals(FavoritesMigrationHelper.cleanBandName(band.name), cleanedName)
            assertEquals("rhz-2026", festivalId)
            assertEquals(2026, year)
            assertEquals(band.type.name, eventTypeStr)
            assertEquals(band.stage, stage)

            val jsonStartTime = LocalDateTime.parse(obj.getString("startTimeIso"))
            val jsonEndTime = LocalDateTime.parse(obj.getString("endTimeIso"))
            assertEquals("Startzeit für Event '$legacyId' muss übereinstimmen", band.startTime, jsonStartTime)
            assertEquals("Endzeit für Event '$legacyId' muss übereinstimmen", band.endTime, jsonEndTime)

            val regEvent = regEvents.firstOrNull { it.eventId == newEventId }
            assertNotNull("Neue Event-ID '$newEventId' muss in CentralIdRegistry existieren", regEvent)
            assertEquals("Event in CentralIdRegistry muss verknüpfte bandId besitzen", bandId, regEvent!!.bandId)

            val regBand = regBands.firstOrNull { it.bandId == bandId }
            assertNotNull("Band-ID '$bandId' muss in CentralIdRegistry existieren", regBand)
            assertTrue("Künstlername in CentralIdRegistry muss übereinstimmen", regBand!!.canonicalName.equals(cleanedName, ignoreCase = true))
        }
    }

    @Test
    fun test13_historicalAltId21And24_notAutoMigratedWhenOriginUnknown() {
        val input = setOf("1", "21", "24", "sig_1")

        val res = FavoritesMigrationHelper.migrateLegacyUserFavorites(input)

        assertFalse("Ergebnis darf bei Konflikten nicht als vollkommen erfolgreich markiert sein", res.isFullySuccessful)
        assertEquals("Genau 2 Konflikt-IDs müssen zurückgegeben werden", 2, res.conflictingIds.size)
        assertTrue("Alt-ID 21 muss als Konflikt-ID enthalten sein", res.conflictingIds.contains("21"))
        assertTrue("Alt-ID 24 muss als Konflikt-ID enthalten sein", res.conflictingIds.contains("24"))

        assertFalse("Alt-ID 21 darf nicht automatisch migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_dominum_live_1"))
        assertFalse("Alt-ID 21 darf nicht automatisch als Hämatom migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_haematom_live_1"))
        assertFalse("Alt-ID 24 darf nicht automatisch migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_haematom_live_1"))
        assertFalse("Alt-ID 24 darf nicht automatisch als Dominum migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_dominum_live_1"))

        val candidates21 = res.conflictCandidates["21"]
        assertNotNull("Kandidaten für Alt-ID 21 müssen bereitgestellt werden", candidates21)
        assertEquals(2, candidates21!!.size)
        assertTrue(candidates21.contains("evt_rhz_2026_band_dominum_live_1"))
        assertTrue(candidates21.contains("evt_rhz_2026_band_haematom_live_1"))

        val candidates24 = res.conflictCandidates["24"]
        assertNotNull("Kandidaten für Alt-ID 24 müssen bereitgestellt werden", candidates24)
        assertEquals(2, candidates24!!.size)
        assertTrue(candidates24.contains("evt_rhz_2026_band_haematom_live_1"))
        assertTrue(candidates24.contains("evt_rhz_2026_band_dominum_live_1"))

        assertTrue("Andere eindeutige Alt-ID '1' muss migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))
        assertTrue("Andere eindeutige Alt-ID 'sig_1' muss migriert werden", res.migratedFavoriteIds.contains("evt_rhz_2026_band_grabenschlampen_sig_1"))
        assertEquals("Genau 2 eindeutige Favoriten müssen migriert worden sein", 2, res.migratedFavoriteIds.size)
    }

    @Test
    fun test14_repeatedMigrationWithOriginalInputAndCombinedUnclarifiedIds_isIdempotent() {
        val originalInput = setOf("1", "21", "24", "sig_1")

        // 1. Aufruf mit ursprünglicher Eingabe
        val res1 = FavoritesMigrationHelper.migrateLegacyUserFavorites(originalInput)
        assertEquals(2, res1.migratedFavoriteIds.size)
        assertEquals(2, res1.conflictingIds.size)

        // 2. Aufruf mit exakt demselben ursprünglichen Eingabebestand
        val res2 = FavoritesMigrationHelper.migrateLegacyUserFavorites(originalInput)
        assertEquals("Wiederholte Migration mit ursprünglicher Eingabe muss identische migrierte IDs liefern", res1.migratedFavoriteIds, res2.migratedFavoriteIds)
        assertEquals("Wiederholte Migration muss identische Konflikte liefern", res1.conflictingIds, res2.conflictingIds)
        assertEquals("Wiederholte Migration muss identische Kandidaten liefern", res1.conflictCandidates, res2.conflictCandidates)

        // 3. Aufruf mit migrierten IDs UND weiterhin ungeklärten Alt-IDs
        val combinedInput = res1.migratedFavoriteIds + res1.conflictingIds.toSet()
        val res3 = FavoritesMigrationHelper.migrateLegacyUserFavorites(combinedInput)

        assertEquals("Kombinierte Wiederholung muss migrierte IDs vollständig erhalten", res1.migratedFavoriteIds, res3.migratedFavoriteIds)
        assertEquals("Kombinierte Wiederholung muss ungeklärte Konflikte weiterhin melden", res1.conflictingIds, res3.conflictingIds)
        assertEquals("Kombinierte Wiederholung muss Konfliktkandidaten vollständig erhalten", res1.conflictCandidates, res3.conflictCandidates)
        assertTrue("Kombinierte Wiederholung darf keine neuen unbekannten IDs erzeugen", res3.unknownIds.isEmpty())
    }

    @Test
    fun test15_mappingWith95Entries_isRejected() {
        val fullArray = loadCanonicalJsonArray()
        val incompleteArray = JSONArray()
        for (i in 0 until fullArray.length() - 1) { // Nur 95 Einträge
            incompleteArray.put(fullArray.getJSONObject(i))
        }
        assertEquals(95, incompleteArray.length())

        val issues = FavoritesMigrationHelper.validateMappingJson(incompleteArray)
        assertTrue("Mapping mit 95 Einträgen muss wegen fehlender Alt-IDs abgelehnt werden", issues.any { it.contains("Fehlende Alt-IDs") })
    }

    @Test
    fun test16_mappingWithExtraEntry_isRejected() {
        val fullArray = loadCanonicalJsonArray()
        val extraObj = JSONObject().apply {
            put("legacyEventId", "extra_999")
            put("newEventId", "evt_rhz_2026_band_extra_live_1")
            put("bandId", "band_extra")
            put("cleanedArtistName", "Extra Band")
            put("festivalId", "rhz-2026")
            put("festivalYear", 2026)
            put("eventType", "BAND")
        }
        fullArray.put(extraObj)
        assertEquals(97, fullArray.length())

        val issues = FavoritesMigrationHelper.validateMappingJson(fullArray)
        assertTrue("Mapping mit zusätzlichem Eintrag muss abgelehnt werden", issues.any { it.contains("Zusätzliche Alt-IDs") })
    }

    @Test
    fun test17_swappedValidTargetIds_areRejected() {
        val fullArray = loadCanonicalJsonArray()
        val obj1 = fullArray.getJSONObject(0) // Alt-ID "1" (Heavysaurus)
        val obj2 = fullArray.getJSONObject(1) // Alt-ID "2" (Soulbound)

        val target1 = obj1.getString("newEventId")
        val target2 = obj2.getString("newEventId")

        // Vertausche die Ziel-IDs der beiden gültigen Events
        obj1.put("newEventId", target2)
        obj2.put("newEventId", target1)

        val issues = FavoritesMigrationHelper.validateMappingJson(fullArray)
        assertTrue("Vertauschte Ziel-IDs müssen als Abweichung erkannt werden", issues.any { it.contains("Abweichende oder vertauschte Ziel-Event-ID") })
    }

    @Test
    fun test18_seedCollections_areImmutableAgainstExternalMutation() {
        try {
            (Legacy2026IdentitySeed.BANDS as MutableList<RegisteredBandIdentity>).add(
                RegisteredBandIdentity("band_fake", "Fake")
            )
            fail("Nachträgliche Mutation von BANDS muss UnsupportedOperationException auslösen")
        } catch (_: UnsupportedOperationException) {
            // Erwartetes Verhalten!
        }

        try {
            (Legacy2026IdentitySeed.LEGACY_TO_NEW_EVENT_ID_MAP as MutableMap<String, String>)["fake_id"] = "evt_fake"
            fail("Nachträgliche Mutation von LEGACY_TO_NEW_EVENT_ID_MAP muss UnsupportedOperationException auslösen")
        } catch (_: UnsupportedOperationException) {
            // Erwartetes Verhalten!
        }
    }

    @Test
    fun test19_validateActiveMapping_returnsNoIssuesForSeed() {
        val activeIssues = FavoritesMigrationHelper.validateActiveMapping()
        assertTrue("Das aktive produktive Mapping muss vollkommen fehlerfrei sein: ${activeIssues.joinToString("; ")}", activeIssues.isEmpty())
    }
}

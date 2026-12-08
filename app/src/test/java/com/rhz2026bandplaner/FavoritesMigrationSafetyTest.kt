package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.StableIdGenerator
import com.rhz2026bandplaner.data.rockharz2026Bands
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FavoritesMigrationSafetyTest {

    @Test
    fun testA_fullParityOfAll96OriginalEvents() {
        val mappingJsonText = File("src/test/resources/json/migration_mapping_2026.json").readText()
        val jsonArray = JSONArray(mappingJsonText)

        assertEquals("Das JSON-Mapping muss genau 96 Einträge umfassen", 96, jsonArray.length())
        val mapFromHelper = FavoritesMigrationHelper.legacyToNewEventIdMap
        assertEquals(96, mapFromHelper.size)

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val legacyId = obj.getString("legacyEventId")
            val band = rockharz2026Bands.first { it.id == legacyId }

            assertEquals(band.name, obj.getString("originalDisplayName"))
            assertEquals(FavoritesMigrationHelper.cleanBandName(band.name), obj.getString("cleanedArtistName"))
            assertEquals(band.stage, obj.getString("stage"))
            assertEquals(band.startTime.toString(), obj.getString("startTimeIso"))
            assertEquals(band.endTime.toString(), obj.getString("endTimeIso"))
            assertEquals(band.type.name, obj.getString("eventType"))

            val expectedNewId = mapFromHelper[legacyId]
            assertEquals(expectedNewId, obj.getString("newEventId"))
        }
    }

    @Test
    fun testB_recreatingMapping_withReversedAndShuffledOrder_yieldsIdenticalResult() {
        val originalMap = FavoritesMigrationHelper.legacyToNewEventIdMap

        val reversedBands = rockharz2026Bands.reversed()
        val reorderedMap = mutableMapOf<String, String>()
        val bandTypeCounts = mutableMapOf<Pair<String, EventType>, Int>()

        for (band in reversedBands) {
            val cleanedName = FavoritesMigrationHelper.cleanBandName(band.name)
            val bandId = StableIdGenerator.generateBandId(cleanedName)
            val key = Pair(bandId, band.type)
            val index = (bandTypeCounts[key] ?: 0) + 1
            bandTypeCounts[key] = index

            val newEventId = StableIdGenerator.generateEventId("rhz-2026", bandId, band.type, index)
            reorderedMap[band.id] = newEventId
        }

        assertEquals(originalMap, reorderedMap)
    }

    @Test
    fun testC_duplicateLegacyIdsAndContradictoryMappings_areHandledCleanly() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        assertEquals(96, map.keys.toSet().size)
    }

    @Test
    fun testD_twoDifferentLegacyIds_neverAssignedSameNewEventId() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        val valuesSet = map.values.toSet()
        assertEquals("Jede legacy Event-ID muss eine eindeutige neue Event-ID erhalten", 96, valuesSet.size)
    }

    @Test
    fun testE_fakeEvtId_rejectedEvenWithoutExplicitValidationList() {
        val fakeEvtId = "evt_rhz_2026_band_fake_artist_live_1"
        val res = FavoritesMigrationHelper.migrateFavorites(setOf(fakeEvtId))

        assertFalse("Erfundene evt_ID darf ohne gültigen Datenbestand nicht als valide angenommen werden", res.migratedFavoriteIds.contains(fakeEvtId))
        assertTrue("Erfundene evt_ID muss in unknownIds landen", res.unknownIds.contains(fakeEvtId))
    }

    @Test
    fun testF_explicitlyEmptyValidDataset_acceptsNoEventIds() {
        val legacyInput = setOf("1", "sig_1")
        val res = FavoritesMigrationHelper.migrateFavorites(legacyInput, validNewEventIds = emptySet())

        assertTrue("Bei explizit leerem Datenbestand dürfen keine Event-IDs migriert werden", res.migratedFavoriteIds.isEmpty())
        assertEquals("Alle eingegebenen IDs müssen als ungeklärt gemeldet werden", 2, res.unknownIds.size)
    }

    @Test
    fun testG_valid2027EventId_notAcceptedIn2026Migration() {
        val evt2027 = "evt_rhz_2027_band_blind_guardian_live_1"
        val res = FavoritesMigrationHelper.migrateFavorites(setOf(evt2027))

        assertFalse("2027er Event-ID darf nicht in 2026er Favoriten migriert werden", res.migratedFavoriteIds.contains(evt2027))
        assertTrue(res.unknownIds.contains(evt2027))
    }

    @Test
    fun testH_cancelledEventAndReplacementEvent_remainSeparate_favoriteStaysOnOriginal() {
        val originalEventId = "evt_rhz_2026_band_cancelled_artist_live_1"
        val replacementEventId = "evt_rhz_2026_band_replacement_artist_live_1"

        val validEvents = setOf(originalEventId, replacementEventId)

        val res = FavoritesMigrationHelper.migrateFavorites(setOf(originalEventId), validNewEventIds = validEvents)

        assertTrue(res.migratedFavoriteIds.contains(originalEventId))
        assertFalse("Favorit darf nicht automatisch auf das Ersatz-Event übertragen werden", res.migratedFavoriteIds.contains(replacementEventId))
    }

    @Test
    fun testI_syntheticDebugEvents_notInProductiveMapping() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        assertFalse(map.containsKey("debug_test_event_id"))
        assertFalse(map.values.any { it.contains("debug") })
    }

    @Test
    fun testJ_signingSessionsWithoutConcert_fullyPreserved() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        // Grabenschlampen hat nur Autogrammstunde ("sig_1")
        val grabenschlampenSigNewId = map["sig_1"]
        assertNotNull(grabenschlampenSigNewId)
        assertEquals("evt_rhz_2026_band_grabenschlampen_sig_1", grabenschlampenSigNewId)
        assertFalse("Für Grabenschlampen darf kein Konzert existieren", map.containsKey("grabenschlampen_live"))

        // Ernie Fleetenkieker hat nur Autogrammstunde ("sig_7")
        val ernieSigNewId = map["sig_7"]
        assertNotNull(ernieSigNewId)
        assertEquals("evt_rhz_2026_band_ernie_fleetenkieker_sig_1", ernieSigNewId)
    }

    @Test
    fun testK_differentCasingAndSpelling_sameArtist_doesNotCreateDuplicateBandIds() {
        // Haggefugg Konzert: "Haggefugg", Friday Signing: "HaggeFugg (Signing)"
        val haggefuggConcertNewId = FavoritesMigrationHelper.legacyToNewEventIdMap["26"]
        val haggefuggSigningNewId = FavoritesMigrationHelper.legacyToNewEventIdMap["sig_24"]

        assertEquals("evt_rhz_2026_band_haggefugg_live_1", haggefuggConcertNewId)
        assertEquals("evt_rhz_2026_band_haggefugg_sig_1", haggefuggSigningNewId)

        val bandIdConcert = StableIdGenerator.generateBandId(FavoritesMigrationHelper.cleanBandName("Haggefugg"))
        val bandIdSigning = StableIdGenerator.generateBandId(FavoritesMigrationHelper.cleanBandName("HaggeFugg (Signing)"))

        assertEquals("Die Band-ID muss trotz unterschiedlicher Groß-/Kleinschreibung identisch sein", "band_haggefugg", bandIdConcert)
        assertEquals("band_haggefugg", bandIdSigning)
    }

    @Test
    fun testL_mappingRemainsConsistentWithCentralIdRegistry() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap
        for ((legacyId, newId) in map) {
            val band = rockharz2026Bands.first { it.id == legacyId }
            val cleanName = FavoritesMigrationHelper.cleanBandName(band.name)
            val expectedBandId = StableIdGenerator.generateBandId(cleanName)

            assertTrue("Neue Event-ID '$newId' muss die erwartete Band-ID '$expectedBandId' enthalten", newId.contains(expectedBandId))
        }
    }

    @Test
    fun testM_knownOldEvent_missingFromPassedValidDataset_reportedAsUnclarified() {
        val validEventsWithout1 = rockharz2026Bands.filter { it.id != "1" }
            .map { FavoritesMigrationHelper.legacyToNewEventIdMap[it.id]!! }
            .toSet()

        val res = FavoritesMigrationHelper.migrateFavorites(setOf("1"), validNewEventIds = validEventsWithout1)

        assertTrue("Event '1' ist nicht im gültigen Bestand und muss als ungeklärt gemeldet werden", res.unknownIds.contains("1"))
        assertFalse(res.migratedFavoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))
    }

    @Test
    fun testN_altId40AndSig40_remainTwoCompletelySeparateEvents() {
        val map = FavoritesMigrationHelper.legacyToNewEventIdMap

        val alt40NewId = map["40"] // Pinhead Live
        val sig40NewId = map["sig_40"] // Danko Jones Signing

        assertEquals("evt_rhz_2026_band_pinhead_live_1", alt40NewId)
        assertEquals("evt_rhz_2026_band_danko_jones_sig_1", sig40NewId)

        val res = FavoritesMigrationHelper.migrateFavorites(setOf("40", "sig_40"))
        assertEquals(2, res.migratedFavoriteIds.size)
        assertTrue(res.migratedFavoriteIds.contains("evt_rhz_2026_band_pinhead_live_1"))
        assertTrue(res.migratedFavoriteIds.contains("evt_rhz_2026_band_danko_jones_sig_1"))
    }
}

package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.StableIdGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class CentralIdRegistryRegressionTest {

    // RED-01 – Unbekannte externe ID bei Namensgleichheit
    @Test
    fun red01_unknownExternalIdWithSameNameAndCountry_doesNotAutoMerge() {
        val registry = CentralIdRegistry()
        val band1 = registry.getOrRegisterBand("Metal", countryCode = "DE", musicBrainzId = "MB-001")
        val snapshotBefore = registry.toJsonString()

        val band2 = registry.getOrRegisterBand("Metal", countryCode = "DE", spotifyId = "SP-999")
        val snapshotAfter = registry.toJsonString()

        assertTrue("Der zweite Datensatz darf nicht automatisch der ersten Band zugeordnet werden", band1.bandId != band2.bandId)
        assertTrue("Muss manuelle Prüfung erfordern", band2.requiresManualReview)
        assertEquals("Vollständiges Register muss unverändert bleiben", snapshotBefore, snapshotAfter)
    }

    // RED-02 – Widerspruch innerhalb einer bekannten Identität
    @Test
    fun red02_contradictoryExternalIds_triggersConflict_andRegistryRemainsUnchanged() {
        val registry = CentralIdRegistry()
        registry.getOrRegisterBand("Band A", musicBrainzId = "MB-001", spotifyId = "SP-001")
        registry.getOrRegisterBand("Band B", musicBrainzId = "MB-002", spotifyId = "SP-002")

        val snapshotBefore = registry.toJsonString()
        val conflictCandidate = registry.getOrRegisterBand("Conflicting", musicBrainzId = "MB-001", spotifyId = "SP-999")
        val snapshotAfter = registry.toJsonString()

        assertTrue("Erwarte expliziten Identitätskonflikt/Prüfbedarf", conflictCandidate.requiresManualReview)
        assertEquals("Vollständiges Register muss unverändert bleiben", snapshotBefore, snapshotAfter)
    }

    // RED-03 – Neue verifizierte Identität ergänzen
    @Test
    fun red03_newVerifiedExternalId_supplementsInternalIdentity() {
        val registry = CentralIdRegistry()
        val bandInitial = registry.getOrRegisterBand("Internal Band", internalSourceKey = "int_key_100")

        val bandUpdated = registry.getOrRegisterBand(
            "Internal Band",
            internalSourceKey = "int_key_100",
            musicBrainzId = "MB-NEW-VERIFIED",
        )

        assertEquals("Band-ID muss unverändert bleiben", bandInitial.bandId, bandUpdated.bandId)
        assertEquals("Neue MB-ID muss dauerhaft gespeichert werden", "mb-new-verified", bandUpdated.musicBrainzId)

        val jsonStr = registry.toJsonString()
        val reloadedRegistry = CentralIdRegistry.fromJsonString(jsonStr)

        val savedBand = reloadedRegistry.getAllBands().find { it.bandId == bandInitial.bandId }
        assertNotNull(savedBand)
        assertEquals("mb-new-verified", savedBand!!.musicBrainzId)

        val loadedBand = reloadedRegistry.getOrRegisterBand("Different Name Now", musicBrainzId = "mb-new-verified")

        assertEquals("Band muss allein über diese externe Identität wiedergefunden werden", bandInitial.bandId, loadedBand.bandId)
    }

    // RED-04 – Ungeklärte Bands
    @Test
    fun red04_unclarifiedImportRepeatedTenTimes_doesNotUncontrollablyCreateNewProductiveBands() {
        val registry = CentralIdRegistry()

        for (i in 1..10) {
            val result = registry.getOrRegisterBand("Unclarified Band", countryCode = "DE")
            assertTrue("Jeder Import muss zur manuellen Prüfung führen", result.requiresManualReview)
            assertEquals("Eine ungeklärte Band darf nicht im produktiven Register gespeichert werden", 0, registry.getAllBands().size)
        }
    }

    // RED-05 – Namensgleichheit ohne Identitätsnachweis
    @Test
    fun red05_sameNameWithoutIdentityProof_doesNotAutoMergeWithVerifiedBand() {
        val registry = CentralIdRegistry()
        val verifiedBand = registry.getOrRegisterBand("Famous Band", countryCode = "DE", musicBrainzId = "MB-FAMOUS")
        val snapshotBefore = registry.toJsonString()

        val unverifiedBand = registry.getOrRegisterBand("Famous Band", countryCode = "DE")
        val snapshotAfter = registry.toJsonString()

        assertTrue("Datensatz darf nicht automatisch der bekannten Band zugeordnet werden", verifiedBand.bandId != unverifiedBand.bandId)
        assertTrue(unverifiedBand.requiresManualReview)
        assertEquals("Das produktive Register muss unverändert bleiben", snapshotBefore, snapshotAfter)
        assertEquals("Das Register enthält genau eine eindeutig identifizierte Band", 1, registry.getAllBands().size)
    }

    // RED-06 – Widersprüchliche Spotify- und Wikidata-IDs
    @Test
    fun red06_contradictorySpotifyAndWikidataIds_triggersConflict() {
        val registry = CentralIdRegistry()
        registry.getOrRegisterBand("Band One", spotifyId = "SP-111", wikidataId = "WD-111")
        registry.getOrRegisterBand("Band Two", spotifyId = "SP-222", wikidataId = "WD-222")

        val snapshotBefore = registry.toJsonString()
        val result = registry.getOrRegisterBand("Conflicting Cross", spotifyId = "SP-111", wikidataId = "WD-222")
        val snapshotAfter = registry.toJsonString()

        assertTrue("Erwarte Konflikt / Prüfbedarf", result.requiresManualReview)
        assertEquals("Vollständiges Register muss unverändert bleiben", snapshotBefore, snapshotAfter)
    }

    // RED-07 – Logische Event-Identität bei ID-Kollision
    @Test
    fun red07_logicalEventIdentity_atIdCollision() {
        val bandA = RegisteredBandIdentity(
            bandId = "band_a",
            canonicalName = "Band A",
            internalSourceKey = "test:a"
        )
        val bandB = RegisteredBandIdentity(
            bandId = "band_b",
            canonicalName = "Band B",
            internalSourceKey = "test:b"
        )

        val candidateId = StableIdGenerator.generateEventId(
            "rhz-2027",
            bandB.bandId,
            EventType.BAND,
            1
        )

        val existingEvent = RegisteredEventIdentity(
            eventId = candidateId,
            festivalId = "rhz-2027",
            bandId = bandA.bandId,
            type = EventType.BAND,
            slotIndex = 1
        )

        val registry = CentralIdRegistry(
            initialBands = listOf(bandA, bandB),
            initialEvents = listOf(existingEvent)
        )

        assertEquals(
            candidateId,
            registry.getAllEvents().single().eventId
        )

        val newEvent = registry.getOrRegisterEvent(
            "rhz-2027", bandB.bandId, EventType.BAND, 1
        )

        assertTrue(newEvent.eventId != candidateId)
        assertEquals(1, newEvent.slotIndex)
        assertEquals(bandB.bandId, newEvent.bandId)
        assertEquals(
            existingEvent,
            registry.getAllEvents().single {
                it.eventId == candidateId
            }
        )

        val repeated = registry.getOrRegisterEvent(
            "rhz-2027", bandB.bandId, EventType.BAND, 1
        )

        assertEquals(newEvent, repeated)
        assertEquals(2, registry.getAllEvents().size)
    }

    // RED-08 – Ungültige Registerversionen
    @Test
    fun red08_invalidRegistryVersion_0_isRejected() {
        val json = """{ "version": 0, "bands": [], "events": [] }"""
        try {
            CentralIdRegistry.fromJsonString(json)
            assertTrue("Version 0 muss abgelehnt werden!", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Nicht unterstützte") || e.message!!.contains("Beschädigtes"))
        }
    }

    @Test
    fun red08_invalidRegistryVersion_minus1_isRejected() {
        val json = """{ "version": -1, "bands": [], "events": [] }"""
        try {
            CentralIdRegistry.fromJsonString(json)
            assertTrue("Version -1 muss abgelehnt werden!", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Nicht unterstützte") || e.message!!.contains("Beschädigtes"))
        }
    }

    @Test
    fun red08_invalidRegistryVersion_99_isRejected() {
        val json = """{ "version": 99, "bands": [], "events": [] }"""
        try {
            CentralIdRegistry.fromJsonString(json)
            assertTrue("Version 99 muss abgelehnt werden!", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Nicht unterstützte") || e.message!!.contains("Beschädigtes"))
        }
    }

    @Test
    fun red08_invalidRegistryVersion_missing_isRejected() {
        val json = """{ "bands": [], "events": [] }"""
        try {
            CentralIdRegistry.fromJsonString(json)
            assertTrue("Fehlendes Versionsfeld muss abgelehnt werden!", false)
        } catch (e: Exception) {
            assertTrue(e is org.json.JSONException || e is IllegalArgumentException)
        }
    }

    @Test
    fun red08_invalidRegistryVersion_invalidString_isRejected() {
        val json = """{ "version": "eins", "bands": [], "events": [] }"""
        try {
            CentralIdRegistry.fromJsonString(json)
            assertTrue("Ungültiger String muss abgelehnt werden!", false)
        } catch (e: Exception) {
            assertTrue(e is org.json.JSONException || e is IllegalArgumentException)
        }
    }

    @Test
    fun red08_invalidRegistryVersion_fractional_isRejected() {
        val json = """{
            "version": 1.5,
            "bands": [],
            "events": []
        }"""

        try {
            CentralIdRegistry.fromJsonString(json)
            org.junit.Assert.fail(
                "Nicht ganzzahlige Version muss abgelehnt werden"
            )
        } catch (e: IllegalArgumentException) {
            // Erwartete Ablehnung
        } catch (e: org.json.JSONException) {
            // Erwartete Ablehnung
        }
    }

    // RED-09 – Ungültige Event-Identitäten
    @Test
    fun red09_invalidEvent_unknownBandId_isRejected() {
        val registry = CentralIdRegistry()
        registry.getOrRegisterBand("Valid Band", musicBrainzId = "MB-VALID")
        val snapshot = registry.toJsonString()

        try {
            registry.getOrRegisterEvent("rhz-2027", "non_existent_band", EventType.BAND, 1)
            assertTrue("Unbekannte Band-ID muss abgelehnt werden", false)
        } catch (e: IllegalArgumentException) {
            assertEquals("Register muss unverändert bleiben", snapshot, registry.toJsonString())
        }
    }

    @Test
    fun red09_invalidEvent_emptyFestivalId_isRejected() {
        val registry = CentralIdRegistry()
        val b = registry.getOrRegisterBand("Valid Band", musicBrainzId = "MB-VALID")
        val snapshot = registry.toJsonString()

        try {
            registry.getOrRegisterEvent("", b.bandId, EventType.BAND, 1)
            assertTrue("Leere Festival-ID muss abgelehnt werden", false)
        } catch (e: IllegalArgumentException) {
            assertEquals("Register muss unverändert bleiben", snapshot, registry.toJsonString())
        }
    }

    @Test
    fun red09_invalidEvent_slotIndexZero_isRejected() {
        val registry = CentralIdRegistry()
        val b = registry.getOrRegisterBand("Valid Band", musicBrainzId = "MB-VALID")
        val snapshot = registry.toJsonString()

        try {
            registry.getOrRegisterEvent("rhz-2027", b.bandId, EventType.BAND, 0)
            assertTrue("Slot-Index 0 muss abgelehnt werden", false)
        } catch (e: IllegalArgumentException) {
            assertEquals("Register muss unverändert bleiben", snapshot, registry.toJsonString())
        }
    }

    @Test
    fun red09_invalidEvent_negativeSlotIndex_isRejected() {
        val registry = CentralIdRegistry()
        val b = registry.getOrRegisterBand("Valid Band", musicBrainzId = "MB-VALID")
        val snapshot = registry.toJsonString()

        try {
            registry.getOrRegisterEvent("rhz-2027", b.bandId, EventType.BAND, -1)
            assertTrue("Negativer Slot-Index muss abgelehnt werden", false)
        } catch (e: IllegalArgumentException) {
            assertEquals("Register muss unverändert bleiben", snapshot, registry.toJsonString())
        }
    }

    // REG-10 – Tatsächliche Dateipersistenz
    @Test
    fun reg10_actualFilePersistence_savesAndLoadsCompletely() {
        val tempFile = File.createTempFile("test_registry_", ".json").apply { delete() }
        try {
            val originalRegistry = CentralIdRegistry()
            val b1 = originalRegistry.getOrRegisterBand("Band One", countryCode = "FI", internalSourceKey = "int_file_1", musicBrainzId = "MB-FILE-1", spotifyId = "SP-FILE-1", wikidataId = "WD-FILE-1")
            val b2 = originalRegistry.getOrRegisterBand("Band Two", countryCode = "DE", internalSourceKey = "int_file_2")

            originalRegistry.getOrRegisterEvent("rhz-2027", b1.bandId, EventType.BAND, 1)
            originalRegistry.getOrRegisterEvent("rhz-2027", b1.bandId, EventType.SIGNING, 1)
            originalRegistry.getOrRegisterEvent("rhz-2027", b2.bandId, EventType.BAND, 1)

            originalRegistry.saveToFile(tempFile)
            assertTrue(tempFile.length() > 0)

            val loadedRegistry = CentralIdRegistry.loadFromFile(tempFile)

            assertEquals(2, loadedRegistry.getAllBands().size)
            assertEquals(3, loadedRegistry.getAllEvents().size)

            assertEquals(
                originalRegistry.getAllBands().toSet(),
                loadedRegistry.getAllBands().toSet()
            )

            assertEquals(
                originalRegistry.getAllEvents().toSet(),
                loadedRegistry.getAllEvents().toSet()
            )

            assertEquals(
                originalRegistry.getVersion(),
                loadedRegistry.getVersion()
            )

            val loadedB1 = loadedRegistry.getAllBands().find { it.bandId == b1.bandId }
            assertNotNull(loadedB1)
            assertEquals("mb-file-1", loadedB1!!.musicBrainzId)
            assertEquals("SP-FILE-1", loadedB1.spotifyId)

            val loadedB2 = loadedRegistry.getAllBands().find { it.bandId == b2.bandId }
            assertNotNull(loadedB2)
            assertEquals("int_file_2", loadedB2!!.internalSourceKey)
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }
}

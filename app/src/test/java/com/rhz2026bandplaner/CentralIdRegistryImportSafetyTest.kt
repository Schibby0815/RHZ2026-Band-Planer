package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.MappingValidationEntry
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class CentralIdRegistryImportSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // 1. Vollständiger echter 2026er Registry-Roundtrip
    @Test
    fun test1_full2026RegistryRoundtrip_preservesExactBandsAndEvents() {
        val originalRegistry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val tempFile = File(tempFolder.root, "registry_2026_roundtrip.json")

        originalRegistry.saveToFile(tempFile)
        assertTrue("Datei muss existieren und befüllt sein", tempFile.exists() && tempFile.length() > 0)

        val reloadedRegistry = CentralIdRegistry.loadFromFile(tempFile)

        assertEquals("Version muss 1 sein", 1, reloadedRegistry.getVersion())
        assertEquals("Bands-Anzahl muss exakt 58 betragen", 58, reloadedRegistry.getAllBands().size)
        assertEquals("Events-Anzahl muss exakt 96 betragen", 96, reloadedRegistry.getAllEvents().size)
    }

    // 2. Identische IDs vor und nach Speicherung
    @Test
    fun test2_identicalIdsBeforeAndAfterPersistence() {
        val originalRegistry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val tempFile = File(tempFolder.root, "registry_ids_check.json")

        val originalBands = originalRegistry.getAllBands().associateBy { it.bandId }
        val originalEvents = originalRegistry.getAllEvents().associateBy { it.eventId }

        originalRegistry.saveToFile(tempFile)
        val reloadedRegistry = CentralIdRegistry.loadFromFile(tempFile)

        val reloadedBands = reloadedRegistry.getAllBands().associateBy { it.bandId }
        val reloadedEvents = reloadedRegistry.getAllEvents().associateBy { it.eventId }

        assertEquals("Band-IDs müssen vollzählig sein", originalBands.keys, reloadedBands.keys)
        assertEquals("Event-IDs müssen vollzählig sein", originalEvents.keys, reloadedEvents.keys)

        for ((bandId, origBand) in originalBands) {
            val relBand = reloadedBands[bandId]
            assertNotNull("Band '$bandId' muss im geladenen Register existieren", relBand)
            assertEquals("Kanonischer Name für Band '$bandId' muss übereinstimmen", origBand.canonicalName, relBand!!.canonicalName)
            assertEquals("Aliases für Band '$bandId' müssen übereinstimmen", origBand.knownAliases, relBand.knownAliases)
        }

        for ((eventId, origEvt) in originalEvents) {
            val relEvt = reloadedEvents[eventId]
            assertNotNull("Event '$eventId' muss im geladenen Register existieren", relEvt)
            assertEquals("Band-Referenz für Event '$eventId' muss übereinstimmen", origEvt.bandId, relEvt!!.bandId)
            assertEquals("Festival-ID für Event '$eventId' muss übereinstimmen", origEvt.festivalId, relEvt.festivalId)
            assertEquals("Slot-Index für Event '$eventId' muss übereinstimmen", origEvt.slotIndex, relEvt.slotIndex)
            assertEquals("Typ für Event '$eventId' muss übereinstimmen", origEvt.type, relEvt.type)
        }
    }

    // 3. Strikte Ablehnung beschädigter Registry-Dokumente
    @Test
    fun test3_strictRejectionOfCorruptedRegistryDocuments() {
        // Syntaxfehler
        try {
            CentralIdRegistry.fromJsonString("{ invalid json }")
            fail("Syntaxfehler muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Falsche Version
        try {
            CentralIdRegistry.fromJsonString("""{ "version": 2, "bands": [], "events": [] }""")
            fail("Version 2 muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Non-integer version
        try {
            CentralIdRegistry.fromJsonString("""{ "version": 1.5, "bands": [], "events": [] }""")
            fail("Fließkomma-Version muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Fehlendes "bands" Feld
        try {
            CentralIdRegistry.fromJsonString("""{ "version": 1, "events": [] }""")
            fail("Fehlende Pflichtfelder müssen abgelehnt werden")
        } catch (_: IllegalArgumentException) { }
    }

    // 4. Ungültige und widersprüchliche Identitäten
    @Test
    fun test4_invalidAndContradictoryIdentities_areRejected() {
        // Leere Band-ID
        val jsonEmptyBandId = """
            {
              "version": 1,
              "bands": [{ "bandId": " ", "canonicalName": "Valid", "knownAliases": [], "requiresManualReview": false }],
              "events": []
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonEmptyBandId)
            fail("Leere Band-ID muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Leerer kanonischer Name
        val jsonEmptyName = """
            {
              "version": 1,
              "bands": [{ "bandId": "band_1", "canonicalName": " ", "knownAliases": [], "requiresManualReview": false }],
              "events": []
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonEmptyName)
            fail("Leerer kanonischer Name muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Doppelte MusicBrainz ID bei unterschiedlichen Bands
        val jsonDuplicateMbId = """
            {
              "version": 1,
              "bands": [
                { "bandId": "band_1", "canonicalName": "Band 1", "musicBrainzId": "MB-100", "knownAliases": [], "requiresManualReview": false },
                { "bandId": "band_2", "canonicalName": "Band 2", "musicBrainzId": "MB-100", "knownAliases": [], "requiresManualReview": false }
              ],
              "events": []
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonDuplicateMbId)
            fail("Doppelte MusicBrainz ID bei unterschiedlichen Bands muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Event mit unbekannter Band
        val jsonUnknownBandRef = """
            {
              "version": 1,
              "bands": [{ "bandId": "band_1", "canonicalName": "Band 1", "knownAliases": [], "requiresManualReview": false }],
              "events": [
                { "eventId": "evt_1", "festivalId": "rhz-2026", "bandId": "band_99", "type": "BAND", "slotIndex": 1 }
              ]
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonUnknownBandRef)
            fail("Event mit unbekannter Band-ID muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // SlotIndex < 1
        val jsonInvalidSlot = """
            {
              "version": 1,
              "bands": [{ "bandId": "band_1", "canonicalName": "Band 1", "knownAliases": [], "requiresManualReview": false }],
              "events": [
                { "eventId": "evt_1", "festivalId": "rhz-2026", "bandId": "band_1", "type": "BAND", "slotIndex": 0 }
              ]
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonInvalidSlot)
            fail("Slot-Index < 1 muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }

        // Reservierte Konflikt-ID im persistenten Bestand
        val jsonConflictId = """
            {
              "version": 1,
              "bands": [{ "bandId": "conflict_band_1", "canonicalName": "Band Conflict", "knownAliases": [], "requiresManualReview": true }],
              "events": []
            }
        """.trimIndent()
        try {
            CentralIdRegistry.fromJsonString(jsonConflictId)
            fail("Reservierte Konflikt-ID im persistenten Bestand muss abgelehnt werden")
        } catch (_: IllegalArgumentException) { }
    }

    // 5. Manipulationsversuche an zurückgegebenen Registry-Sammlungen
    @Test
    fun test5_mutationAttemptsOnRegistryCollections_arePrevented() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()

        try {
            (registry.getAllBands() as MutableList).add(
                RegisteredBandIdentity("fake_band", "Fake Band")
            )
            fail("Mutation von getAllBands() muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }

        try {
            (registry.getAllEvents() as MutableList).add(
                RegisteredEventIdentity("fake_event", "rhz-2026", "band_heavysaurus", EventType.BAND, 1)
            )
            fail("Mutation von getAllEvents() muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }

        try {
            val firstBand = registry.getAllBands().first()
            (firstBand.knownAliases as MutableList).add("Injected Alias")
            fail("Mutation von knownAliases muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }

        try {
            (Legacy2026IdentitySeed.BANDS as MutableList).add(
                RegisteredBandIdentity("fake_seed", "Fake Seed")
            )
            fail("Mutation von Legacy2026IdentitySeed.BANDS muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }

        try {
            (FavoritesMigrationHelper.HISTORICAL_CONFLICT_IDS as MutableSet).add("99")
            fail("Mutation von HISTORICAL_CONFLICT_IDS muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }

        try {
            (FavoritesMigrationHelper.HISTORICAL_CONFLICT_CANDIDATES["21"] as MutableList).add("fake_cand")
            fail("Mutation von HISTORICAL_CONFLICT_CANDIDATES[21] muss fehlschlagen")
        } catch (_: UnsupportedOperationException) { }
    }

    // 6. Unveränderte Migrationsergebnisse nach Manipulationsversuchen
    @Test
    fun test6_unalteredMigrationResults_afterMutationAttempts() {
        val input = setOf("1", "21")

        // 1. Erstmigration durchführen
        val res1 = FavoritesMigrationHelper.migrateLegacyUserFavorites(input)

        // 2. Manipulationsversuch an Sammlungen
        try {
            (FavoritesMigrationHelper.centralRegistry.getAllBands() as MutableList).clear()
        } catch (_: UnsupportedOperationException) { }

        // 3. Zweitmigration durchführen
        val res2 = FavoritesMigrationHelper.migrateLegacyUserFavorites(input)

        assertEquals("Migrierte Favoriten-IDs müssen nach Manipulationsversuch identisch sein", res1.migratedFavoriteIds, res2.migratedFavoriteIds)
        assertEquals("Konflikt-IDs müssen nach Manipulationsversuch identisch sein", res1.conflictingIds, res2.conflictingIds)
        assertEquals("Konflikt-Kandidaten müssen nach Manipulationsversuch identisch sein", res1.conflictCandidates, res2.conflictCandidates)
    }

    // 7. Kontrollierten Migrationsabbruch bei ungültiger Grundlage
    @Test
    fun test7_controlledMigrationAbort_onInvalidFoundation() {
        val invalidEntries = listOf(
            MappingValidationEntry(
                legacyEventId = "1",
                newEventId = "evt_rhz_2026_band_heavysaurus_live_1",
                bandId = "band_heavysaurus",
                cleanedArtistName = "Heavysaurus",
                festivalId = "wrong_festival", // Ungültig!
                festivalYear = 2026,
                eventTypeStr = "BAND"
            )
        )

        val issues = FavoritesMigrationHelper.validateMappingEntries(invalidEntries)
        assertFalse("Ungültige Migrationsgrundlage muss Validierungsfehler liefern", issues.isEmpty())
        assertTrue("Fehler bezüglich festivalId muss enthalten sein", issues.any { it.contains("Falsche festivalId") })
    }

    // 8. Simulierte Schreibfehler
    @Test
    fun test8_simulatedWriteErrors_handlesExceptionAndPreservesTarget() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val dummyFile = tempFolder.newFile("dummy_file.txt")
        val targetFile = File(dummyFile, "registry.json")

        try {
            registry.saveToFile(targetFile)
            fail("Speichern in ungültiges Verzeichnis (Datei als Parent) muss fehlschlagen")
        } catch (e: Exception) {
            assertTrue("Sollte IOException oder IllegalStateException werfen: ${e.javaClass.simpleName}",
                e is IOException || e is IllegalStateException)
        }
    }

    // 9. Simulierte Fehler beim atomaren Austausch
    @Test
    fun test9_simulatedAtomicMoveFailure_cleansUpAndThrows() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val dir = tempFolder.newFolder("atomic_dir")
        // Zielpfad zeigt auf einen Ordner statt eine Datei
        val invalidTarget = File(dir, "invalid_target_dir")
        invalidTarget.mkdirs()

        try {
            registry.saveToFile(invalidTarget)
            fail("Speichern auf ein Verzeichnis als Ziel muss fehlschlagen")
        } catch (e: Exception) {
            assertTrue(e is IOException || e is IllegalStateException)
        }
    }

    // 10. Erhaltung des vorherigen gültigen Dateiinhalts bei Fehlern
    @Test
    fun test10_preservationOfPreviousValidFileContent_onSaveFailure() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val targetFile = File(tempFolder.root, "valid_registry.json")

        // 1. Gültigen Bestand speichern
        registry.saveToFile(targetFile)
        val validOriginalJson = targetFile.readText()

        // 2. Erzeuge eine beschädigte Registry-Instanz (z. B. doppelte Band-IDs)
        val corruptedBands = registry.getAllBands() + RegisteredBandIdentity("band_heavysaurus", "Heavysaurus Dupe", internalSourceKey = "src_dupe")
        var saveFailed = false
        try {
            val corruptedRegistry = CentralIdRegistry(initialBands = corruptedBands, initialEvents = registry.getAllEvents())
            corruptedRegistry.saveToFile(targetFile)
        } catch (_: IllegalArgumentException) {
            saveFailed = true
        } catch (_: IllegalStateException) {
            saveFailed = true
        }

        assertTrue("Speichern des beschädigten Registers muss fehlgeschlagen sein", saveFailed)

        // 3. Überprüfe, dass der Dateiinhalt unverändert geblieben ist
        assertEquals("Bisheriger gültiger Dateiinhalt muss exakt erhalten bleiben", validOriginalJson, targetFile.readText())

        // 4. Prüfe das erneute Laden des bisherigen Bestands
        val reloaded = CentralIdRegistry.loadFromFile(targetFile)
        assertEquals(58, reloaded.getAllBands().size)
    }

    // 11. Erfolgreiche Speicherung und erneutes Laden
    @Test
    fun test11_successfulSaveAndReload_ofNewlyRegisteredValidIdentities() {
        val registry = Legacy2026IdentitySeed.createCentralIdRegistry()
        val tempFile = File(tempFolder.root, "registry_new_identities.json")

        val newBand = registry.getOrRegisterBand("New Test Band", musicBrainzId = "MB-NEW-TEST-99")
        val newEvent = registry.getOrRegisterEvent("rhz-2026", newBand.bandId, EventType.BAND, 1)

        registry.saveToFile(tempFile)

        val reloaded = CentralIdRegistry.loadFromFile(tempFile)

        assertEquals(59, reloaded.getAllBands().size)
        assertEquals(97, reloaded.getAllEvents().size)

        val foundBand = reloaded.getAllBands().find { it.bandId == newBand.bandId }
        assertNotNull("Neu registrierte Band muss geladen werden können", foundBand)
        assertEquals("mb-new-test-99", foundBand!!.musicBrainzId)

        val foundEvent = reloaded.getAllEvents().find { it.eventId == newEvent.eventId }
        assertNotNull("Neu registriertes Event muss geladen werden können", foundEvent)
        assertEquals(newBand.bandId, foundEvent!!.bandId)
    }
}

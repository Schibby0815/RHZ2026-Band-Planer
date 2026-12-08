package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.AlarmIdStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class TestInMemoryAlarmIdStorage(
    initialData: Map<String, Int> = emptyMap(),
    var shouldFailSave: Boolean = false,
) : AlarmIdStorage {
    private val map = ConcurrentHashMap<String, Int>(initialData)

    override fun loadAll(): Map<String, Int> {
        return HashMap(map)
    }

    override fun save(eventId: String, alarmId: Int): Boolean {
        if (shouldFailSave) {
            return false
        }
        map[eventId] = alarmId
        return true
    }
}

class AlarmIdRegistryPersistenceTest {

    @Test
    fun testA_persistentStorageAndRestoration_restoresOriginalIdsForNewRegistryInstance() {
        val storage = TestInMemoryAlarmIdStorage()
        val forcedGenerator: (String) -> Int = { 5000 }

        // Erste Registerinstanz
        val registry1 = AlarmIdRegistry(storage)
        val id1 = registry1.getOrCreateAlarmId(null, "evt_1", forcedGenerator)
        val id2 = registry1.getOrCreateAlarmId(null, "evt_2", forcedGenerator)

        assertEquals(5000, id1)
        assertEquals(5001, id2)

        // Zweite, vollständig neue Registerinstanz ohne eigenen Arbeitsspeicher mit demselben Storage
        val registry2 = AlarmIdRegistry(storage)
        val restoredId1 = registry2.getOrCreateAlarmId(null, "evt_1", forcedGenerator)
        val restoredId2 = registry2.getOrCreateAlarmId(null, "evt_2", forcedGenerator)

        assertEquals(5000, restoredId1)
        assertEquals(5001, restoredId2)
    }

    @Test
    fun testB_changedLoadOrder_preservesOriginalIds() {
        val storage = TestInMemoryAlarmIdStorage()
        val forcedGenerator: (String) -> Int = { 5000 }

        val registry1 = AlarmIdRegistry(storage)
        val id1 = registry1.getOrCreateAlarmId(null, "evt_1", forcedGenerator)
        val id2 = registry1.getOrCreateAlarmId(null, "evt_2", forcedGenerator)

        assertEquals(5000, id1)
        assertEquals(5001, id2)

        // Abfrage in umgekehrter Reihenfolge bei neuer Instanz
        val registry2 = AlarmIdRegistry(storage)
        val restoredId2 = registry2.getOrCreateAlarmId(null, "evt_2", forcedGenerator)
        val restoredId1 = registry2.getOrCreateAlarmId(null, "evt_1", forcedGenerator)

        assertEquals(5001, restoredId2)
        assertEquals(5000, restoredId1)
    }

    @Test
    fun testC_corruptedStorage_duplicateAlarmId_rejectsCorruptedStateBeforeUse() {
        // Beschädigter Speicher: Zwei Events besitzen dieselbe gespeicherte Alarm-ID 5000
        val corruptedStorage = TestInMemoryAlarmIdStorage(
            mapOf("evt_1" to 5000, "evt_2" to 5000)
        )

        val registry = AlarmIdRegistry(corruptedStorage)

        // Der beschädigte Zustand muss vor Verwendung abgelehnt werden (Exception erwartet)
        val result1 = runCatching { registry.getOrCreateAlarmId(null, "evt_1") }
        val result2 = runCatching { registry.getOrCreateAlarmId(null, "evt_2") }

        assertTrue(
            "Beschädigter Speicher mit doppelter ID muss vor Verwendung abgelehnt werden (Exception erwartet)",
            result1.isFailure || result2.isFailure
        )
    }

    @Test
    fun testD1_invalidStoredId_zero_rejectsCorruptedStateBeforeUse() {
        val corruptedStorage = TestInMemoryAlarmIdStorage(
            mapOf("evt_zero" to 0)
        )

        val registry = AlarmIdRegistry(corruptedStorage)
        val result = runCatching { registry.getOrCreateAlarmId(null, "evt_zero") }

        assertTrue(
            "Ungültige gespeicherte ID 0 muss vor Verwendung abgelehnt werden (Exception erwartet)",
            result.isFailure
        )
    }

    @Test
    fun testD2_invalidStoredId_negative_rejectsCorruptedStateBeforeUse() {
        val corruptedStorage = TestInMemoryAlarmIdStorage(
            mapOf("evt_neg" to -10)
        )

        val registry = AlarmIdRegistry(corruptedStorage)
        val result = runCatching { registry.getOrCreateAlarmId(null, "evt_neg") }

        assertTrue(
            "Ungültige gespeicherte negative ID muss vor Verwendung abgelehnt werden (Exception erwartet)",
            result.isFailure
        )
    }

    @Test
    fun testE_writeFailure_doesNotReturnNewIdAsSuccessfullySaved() {
        val failingStorage = TestInMemoryAlarmIdStorage(shouldFailSave = true)
        val registry = AlarmIdRegistry(failingStorage)

        // Ein simulierter fehlgeschlagener Schreibvorgang darf nicht dazu führen,
        // dass eine neue Alarm-ID als erfolgreich gespeichert zurückgegeben wird.
        val result = runCatching { registry.getOrCreateAlarmId(null, "evt_write_fail") }

        assertTrue(
            "Fehlgeschlagener Schreibvorgang darf nicht als erfolgreich behandelt werden (Exception erwartet)",
            result.isFailure
        )
    }

    @Test
    fun testF_corruptedStorage_noSilentReassignmentOfExistingIds() {
        val corruptedStorage = TestInMemoryAlarmIdStorage(
            mapOf("evt_corrupted" to 0)
        )

        val registry = AlarmIdRegistry(corruptedStorage)

        // Bei beschädigten Daten dürfen bestehende IDs nicht eigenmächtig durch Neuzuweisung ersetzt werden
        runCatching { registry.getOrCreateAlarmId(null, "evt_corrupted") }

        assertEquals(
            "Speicher darf bei beschädigten Daten nicht eigenmächtig überschrieben werden",
            0,
            corruptedStorage.loadAll()["evt_corrupted"]
        )
    }

    @Test
    fun testG_concurrentRegistrations_yieldUniqueAssignmentsAndNoLostEntries() {
        val storage = TestInMemoryAlarmIdStorage()
        val threadCount = 20
        val latch = CountDownLatch(threadCount)
        val executor = Executors.newFixedThreadPool(10)
        val forcedGenerator: (String) -> Int = { 2000 }

        val registry = AlarmIdRegistry(storage)

        for (i in 1..threadCount) {
            val eventId = "concurrent_evt_$i"
            executor.submit {
                try {
                    registry.getOrCreateAlarmId(null, eventId, forcedGenerator)
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await()
        executor.shutdown()

        val storedData = storage.loadAll()
        assertEquals("Alle Threads müssen im Speicher eingetragen sein", threadCount, storedData.size)

        val uniqueIds = storedData.values.toSet()
        assertEquals("Alle vergebenen IDs müssen eindeutig sein", threadCount, uniqueIds.size)
    }

    @Test
    fun testH_storageConsistency_previouslySavedMappingsPreservedAfterFailedWrite() {
        val storage = TestInMemoryAlarmIdStorage()
        val registry = AlarmIdRegistry(storage)

        // Erster erfolgreicher Schreibvorgang
        val id1 = registry.getOrCreateAlarmId(null, "evt_success")
        assertEquals(id1, storage.loadAll()["evt_success"])

        // Schreibfehler für zweites Event aktivieren
        storage.shouldFailSave = true

        runCatching { registry.getOrCreateAlarmId(null, "evt_fail") }

        // Erster Eintrag muss im Speicher erhalten bleiben
        val restoredRegistry = AlarmIdRegistry(storage)
        assertEquals(
            "Bereits erfolgreich gespeicherte Zuordnung muss erhalten bleiben",
            id1,
            restoredRegistry.getOrCreateAlarmId(null, "evt_success")
        )
        assertFalse(
            "Fehlgeschlagener Schreibvorgang darf nicht im Speicher stehen",
            storage.loadAll().containsKey("evt_fail")
        )
    }
}

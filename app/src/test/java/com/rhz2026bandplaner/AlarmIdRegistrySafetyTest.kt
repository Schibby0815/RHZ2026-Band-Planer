package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class AlarmIdRegistrySafetyTest {

    @Test
    fun test1_corruptedStorage_duplicateStoredId_rejectsExistingAndNewRegistrations_andPreservesStorage() {
        val corruptedMap = mapOf("evt_1" to 5000, "evt_2" to 5000)
        val storage = TestInMemoryAlarmIdStorage(corruptedMap)
        val registry = AlarmIdRegistry(storage)

        val res1 = runCatching { registry.getOrCreateAlarmId(null, "evt_1") }
        val res2 = runCatching { registry.getOrCreateAlarmId(null, "evt_2") }
        val res3 = runCatching { registry.getOrCreateAlarmId(null, "evt_3") }

        assertTrue("evt_1 muss bei beschädigtem Speicher abgelehnt werden", res1.isFailure)
        assertTrue("evt_2 muss bei beschädigtem Speicher abgelehnt werden", res2.isFailure)
        assertTrue("Neues event evt_3 muss bei beschädigtem Speicher abgelehnt werden", res3.isFailure)

        assertEquals("Der beschädigte Speicher muss unverändert bleiben", corruptedMap, storage.loadAll())
    }

    @Test
    fun test2_corruptedStorage_cannotBeBypassedEvenIfEventIdInMemory() {
        val storage = TestInMemoryAlarmIdStorage()
        val registry = AlarmIdRegistry(storage)

        // Zunächst erfolgreiche Registrierung im sauberen Speicher
        val id1 = registry.getOrCreateAlarmId(null, "evt_cached")
        assertEquals(id1, storage.loadAll()["evt_cached"])

        // Speicher wird nachträglich beschädigt (z. B. durch externen Prozess)
        val corruptedStorage = TestInMemoryAlarmIdStorage(
            mapOf("evt_cached" to id1, "evt_other" to id1)
        )
        val registryWithCorruptedStorage = AlarmIdRegistry(corruptedStorage)

        // Auch wenn evt_cached vorher im Speicher war, darf beschädigter Speicher nicht umgangen werden
        val res = runCatching { registryWithCorruptedStorage.getOrCreateAlarmId(null, "evt_cached") }
        assertTrue("Beschädigter Speicher darf nicht umgangen werden, selbst wenn ID im Cache war", res.isFailure)
    }

    @Test
    fun test3_writeFailure_sameInstanceDoesNotReturnFailedIdFromCacheOnSubsequentQueries() {
        val storage = TestInMemoryAlarmIdStorage(shouldFailSave = true)
        val registry = AlarmIdRegistry(storage)

        val res1 = runCatching { registry.getOrCreateAlarmId(null, "evt_fail") }
        assertTrue("Schreibfehler muss abgelehnt werden", res1.isFailure)

        // Erneute Abfrage bei derselben Instanz darf die fehlgeschlagene ID nicht aus dem Cache liefern
        val res2 = runCatching { registry.getOrCreateAlarmId(null, "evt_fail") }
        assertTrue("Fehlgeschlagene ID darf nach Schreibfehler nicht aus Cache geliefert werden", res2.isFailure)
    }

    @Test
    fun test4_writeFailure_repeatableRegistrationOnSubsequentSuccessfulSave() {
        val storage = TestInMemoryAlarmIdStorage(shouldFailSave = true)
        val registry = AlarmIdRegistry(storage)

        val res1 = runCatching { registry.getOrCreateAlarmId(null, "evt_retry") }
        assertTrue("Erster Versuch muss fehlschlagen", res1.isFailure)

        // Schreibfehler beheben
        storage.shouldFailSave = false

        // Erneute Registrierung muss nun erfolgreich funktionieren
        val res2 = runCatching { registry.getOrCreateAlarmId(null, "evt_retry") }
        assertTrue("Nach Aufhebung des Schreibfehlers muss Registrierung klappen", res2.isSuccess)
        assertEquals(res2.getOrThrow(), storage.loadAll()["evt_retry"])
    }

    @Test
    fun test5_parallelRegistrations_twoInstancesSameStorage_yieldUniqueMappings() {
        val storage = TestInMemoryAlarmIdStorage()
        val registry1 = AlarmIdRegistry(storage)
        val registry2 = AlarmIdRegistry(storage)

        val threadCount = 20
        val latch = CountDownLatch(threadCount)
        val executor = Executors.newFixedThreadPool(10)
        val forcedGenerator: (String) -> Int = { 7000 }
        val results = java.util.concurrent.ConcurrentHashMap<String, Int>()

        for (i in 1..threadCount) {
            val eventId = "parallel_evt_$i"
            val targetRegistry = if (i % 2 == 0) registry1 else registry2
            executor.submit {
                try {
                    val id = targetRegistry.getOrCreateAlarmId(null, eventId, forcedGenerator)
                    results[eventId] = id
                } finally {
                    latch.countDown()
                }
            }
        }

        val completed = latch.await(10, TimeUnit.SECONDS)
        executor.shutdown()
        executor.awaitTermination(5, TimeUnit.SECONDS)

        assertTrue("Alle Threads müssen innerhalb des Zeitlimits fertig werden", completed)
        assertEquals(threadCount, results.size)
        assertEquals("Alle vergebenen IDs müssen eindeutig sein", threadCount, results.values.toSet().size)
        assertEquals("Storage muss genau alle registrierten Events enthalten", results, storage.loadAll())
    }

    @Test
    fun test6_storageIsolation_differentStoragesDoNotAffectEachOther() {
        val storageA = TestInMemoryAlarmIdStorage()
        val storageB = TestInMemoryAlarmIdStorage()

        val registryA = AlarmIdRegistry(storageA)
        val registryB = AlarmIdRegistry(storageB)

        val forcedGen: (String) -> Int = { 3000 }

        val idA1 = registryA.getOrCreateAlarmId(null, "evt_same_name", forcedGen)
        val idB1 = registryB.getOrCreateAlarmId(null, "evt_same_name", forcedGen)

        assertEquals("In unterschiedlichen Speichern erhalten gleichnamige Events unabhängig dieselbe präferierte ID", 3000, idA1)
        assertEquals("In unterschiedlichen Speichern erhalten gleichnamige Events unabhängig dieselbe präferierte ID", 3000, idB1)

        val idA2 = registryA.getOrCreateAlarmId(null, "evt_other_a", forcedGen)
        assertEquals(3001, idA2)

        // Storage B ist unbeeinflusst von Registrierungen in Storage A
        assertFalse("Storage B kennt evt_other_a nicht", storageB.loadAll().containsKey("evt_other_a"))
        val idB2 = registryB.getOrCreateAlarmId(null, "evt_other_b", forcedGen)
        assertEquals("Storage B vergibt 3001 für sein eigenes zweites Event", 3001, idB2)
    }

    @Test
    fun test7_pureInMemoryId_notBlindlyAdoptedWhenSwitchingToPersistentStorage() {
        // Register ohne Speicher (null)
        val inMemoryOnlyRegistry = AlarmIdRegistry(null)
        val idInMemory = inMemoryOnlyRegistry.getOrCreateAlarmId(null, "evt_in_mem")

        // Neues Register mit neuem persistenten Speicher
        val storage = TestInMemoryAlarmIdStorage()
        val persistentRegistry = AlarmIdRegistry(storage)

        // Die rein im Arbeitsspeicher vergebene ID darf nicht ungeprüft übernommen werden
        val idPersistent = persistentRegistry.getOrCreateAlarmId(null, "evt_in_mem")
        assertEquals("Persistenter Speicher speichert die neu vergebene ID", idPersistent, storage.loadAll()["evt_in_mem"])
    }

    @Test
    fun test8_invalidStoredDataType_validatedAndNotSilentlyIgnored() {
        // Simuliert ungültige Datentypen in einem Roh-Map-Speicher
        val rawMapWithInvalidType: Map<String, Any> = mapOf("evt_valid" to 100, "evt_invalid" to "not_an_int")
        val issues = AlarmIdRegistry.validateRawStorageMap(rawMapWithInvalidType)

        assertTrue("Ungültiger Datentyp muss von der Validierungsfunktion erkannt werden", issues.any { it.contains("evt_invalid") })
    }

    @Test
    fun test9_negativeCandidateValues_includingIntMinValue_doNotCauseInfiniteLoop() {
        val storage = TestInMemoryAlarmIdStorage()
        val registry = AlarmIdRegistry(storage)

        val forcedGeneratorMin: (String) -> Int = { Int.MIN_VALUE }
        val forcedGeneratorNeg: (String) -> Int = { -500 }

        val id1 = registry.getOrCreateAlarmId(null, "evt_min", forcedGeneratorMin)
        val id2 = registry.getOrCreateAlarmId(null, "evt_neg", forcedGeneratorNeg)

        assertTrue("Die vergebene ID muss positiv sein", id1 > 0)
        assertTrue("Die vergebene ID muss positiv sein", id2 > 0)
    }

    @Test
    fun test10_emptyAndBlankEventIds_areRejectedWithoutModifyingStorage() {
        val storage = TestInMemoryAlarmIdStorage()
        val registry = AlarmIdRegistry(storage)

        val resEmpty = runCatching { registry.getOrCreateAlarmId(null, "") }
        val resBlank = runCatching { registry.getOrCreateAlarmId(null, "   ") }

        assertTrue("Leere Event-ID muss abgelehnt werden", resEmpty.isFailure)
        assertTrue("Event-ID nur aus Leerzeichen muss abgelehnt werden", resBlank.isFailure)
        assertTrue("Storage muss unberührt bleiben", storage.loadAll().isEmpty())
    }
}

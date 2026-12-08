package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.SharedPrefsAlarmIdStorage
import com.rhz2026bandplaner.data.SharedPreferencesBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class ThrowingSharedPreferencesBackend(
    initialMap: Map<String, Any?> = emptyMap(),
    override val id: String = "throwing_backend"
) : SharedPreferencesBackend {
    val rawMap = ConcurrentHashMap<String, Any?>(initialMap)

    override fun getAll(): Map<String, Any?> {
        return HashMap(rawMap)
    }

    override fun putIntAndCommit(key: String, value: Int): Boolean {
        rawMap[key] = value
        throw RuntimeException("Simulierter kritischer E/A-Fehler bei commit()")
    }
}

class AlarmIdRegistryFinalRegressionTest {

    @Test
    fun test1_exceptionDuringWrite_locksStorage_andRethrowsException() {
        val backend = ThrowingSharedPreferencesBackend(id = "final_test_throwing")
        val storage = SharedPrefsAlarmIdStorage(backend)
        val registry = AlarmIdRegistry(storage)

        val res = runCatching { registry.getOrCreateAlarmId(null, "evt_exception") }

        assertTrue("Exception bei commit() muss geworfen und nachverfolgbar bleiben", res.isFailure)
        assertTrue("Ursprüngliche Exception muss nachvollziehbar sein", res.exceptionOrNull() is RuntimeException)
        assertEquals("Simulierter kritischer E/A-Fehler bei commit()", res.exceptionOrNull()?.message)

        // Nachfolgender Zugriff auf denselben Speicher muss wegen Prozess-Lock verweigert werden
        val resNext = runCatching { storage.loadAll() }
        assertTrue("Speicher muss nach Exception gesperrt sein", resNext.isFailure)
        assertTrue(resNext.exceptionOrNull()?.message?.contains("gesperrt") == true)
    }

    @Test
    fun test2_sameStorage_remainsLockedForNewAdapterInstance() {
        val backend = ThrowingSharedPreferencesBackend(id = "final_test_locked_instance")
        val storage1 = SharedPrefsAlarmIdStorage(backend)
        val registry1 = AlarmIdRegistry(storage1)

        runCatching { registry1.getOrCreateAlarmId(null, "evt_exception") }

        // Neue Adapterinstanz für dieselbe Speicher-ID
        val storage2 = SharedPrefsAlarmIdStorage(TestSharedPreferencesBackend(id = "final_test_locked_instance"))
        val res = runCatching { storage2.loadAll() }

        assertTrue("Neue Adapterinstanz muss gesperrten Speicher ablehnen", res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("gesperrt") == true)
    }

    @Test
    fun test3_independentStorage_remainsUsableDespiteLockOnFailedStorage() {
        val failedBackend = ThrowingSharedPreferencesBackend(id = "final_test_failed")
        val failedStorage = SharedPrefsAlarmIdStorage(failedBackend)
        val failedRegistry = AlarmIdRegistry(failedStorage)

        runCatching { failedRegistry.getOrCreateAlarmId(null, "evt_fail") }

        // Unabhängiger sauberer Speicher
        val cleanBackend = TestSharedPreferencesBackend(id = "final_test_clean_independent")
        val cleanStorage = SharedPrefsAlarmIdStorage(cleanBackend)
        val cleanRegistry = AlarmIdRegistry(cleanStorage)

        val id = cleanRegistry.getOrCreateAlarmId(null, "evt_clean_event")
        assertTrue("Unabhängiger Speicher bleibt nutzbar", id > 0)
        assertEquals(id, cleanStorage.loadAll()["evt_clean_event"])
    }

    @Test
    fun test4_existingValidAssignment_cannotBeOverwrittenWithDifferentId_andIsIdempotent() {
        val backend = TestSharedPreferencesBackend(mapOf("evt_existing" to 1000), id = "final_test_existing")
        val storage = SharedPrefsAlarmIdStorage(backend)

        // 1. Exakt identische Zuordnung ist idempotent und erfolgreich
        val idempotentRes = storage.save("evt_existing", 1000)
        assertTrue("Identische Zuordnung muss idempotent als erfolgreich gewertet werden", idempotentRes)

        // 2. Überschreiben mit anderer Alarm-ID wird verweigert
        val overwriteRes = runCatching { storage.save("evt_existing", 2000) }
        assertTrue("Überschreiben mit anderer Alarm-ID muss verweigert werden", overwriteRes.isFailure)
        assertTrue(overwriteRes.exceptionOrNull()?.message?.contains("bereits mit einer anderen Alarm-ID") == true)
    }

    @Test
    fun test5_duplicateAndInvalidNumericIds_areRejectedOnDirectSave() {
        val backend = TestSharedPreferencesBackend(mapOf("evt_1" to 1000), id = "final_test_validation")
        val storage = SharedPrefsAlarmIdStorage(backend)

        // Doppelte numerische Alarm-ID ablehnen
        val dupRes = runCatching { storage.save("evt_2", 1000) }
        assertTrue("Doppelte numerische ID muss abgelehnt werden", dupRes.isFailure)

        // Ungültige numerische IDs <= 0 ablehnen
        val zeroRes = runCatching { storage.save("evt_3", 0) }
        val negRes = runCatching { storage.save("evt_3", -10) }
        assertTrue("ID 0 muss abgelehnt werden", zeroRes.isFailure)
        assertTrue("Negative ID muss abgelehnt werden", negRes.isFailure)

        // Leere Event-ID ablehnen
        val emptyRes = runCatching { storage.save("", 2000) }
        assertTrue("Leere Event-ID muss abgelehnt werden", emptyRes.isFailure)
    }

    @Test
    fun test6_rejectedWriteAttempts_doNotCorruptStorage() {
        val initialMap = mapOf("evt_clean" to 500)
        val backend = TestSharedPreferencesBackend(initialMap, id = "final_test_corrupt_protection")
        val storage = SharedPrefsAlarmIdStorage(backend)

        // Abgelehnte Schreibversuche ausführen
        runCatching { storage.save("evt_clean", 999) }
        runCatching { storage.save("evt_other", 500) }
        runCatching { storage.save("evt_invalid", -1) }

        // Speicher muss unangetastet bleiben
        assertEquals("Abgelehnte Schreibversuche dürfen den Speicher nicht verändern", mapOf("evt_clean" to 500), storage.loadAll())
    }
}

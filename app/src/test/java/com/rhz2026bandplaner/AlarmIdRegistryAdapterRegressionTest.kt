package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.AlarmIdRegistry
import com.rhz2026bandplaner.data.SharedPrefsAlarmIdStorage
import com.rhz2026bandplaner.data.SharedPreferencesBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class TestSharedPreferencesBackend(
    initialMap: Map<String, Any?> = emptyMap(),
    var shouldFailCommit: Boolean = false,
    override val id: String = "test_shared_prefs_backend"
) : SharedPreferencesBackend {
    val rawMap = ConcurrentHashMap<String, Any?>(initialMap)

    override fun getAll(): Map<String, Any?> {
        return HashMap(rawMap)
    }

    override fun putIntAndCommit(key: String, value: Int): Boolean {
        // Simuliert Android SharedPreferences: verändert den Arbeitsspeicher zuerst
        rawMap[key] = value
        if (shouldFailCommit) {
            return false
        }
        return true
    }
}

class AlarmIdRegistryAdapterRegressionTest {

    @Test
    fun testA_adapterRawDataProcessing_rejectsStoredStringInsteadOfInteger() {
        val backend = TestSharedPreferencesBackend(mapOf("evt_valid" to 100, "evt_invalid" to "500_string"), id = "adapter_test_a")
        val storage = SharedPrefsAlarmIdStorage(backend)
        val registry = AlarmIdRegistry(storage)

        val res = runCatching { registry.getOrCreateAlarmId(null, "evt_valid") }
        assertTrue("Android-Adapter muss gespeicherten String ablehnen", res.isFailure)
        assertTrue("Exception muss von beschädigtem Speicher berichten", res.exceptionOrNull()?.message?.contains("Beschädigter Speicher") == true)
    }

    @Test
    fun testB_simulatedWriteFailure_mutatesMemory_reportsCommitError_noIdReleased() {
        val backend = TestSharedPreferencesBackend(shouldFailCommit = true, id = "adapter_test_b")
        val storage = SharedPrefsAlarmIdStorage(backend)
        val registry = AlarmIdRegistry(storage)

        val res = runCatching { registry.getOrCreateAlarmId(null, "evt_fail") }
        assertTrue("Keine Alarm-ID darf freigegeben werden wenn commit() fehlschlägt", res.isFailure)
    }

    @Test
    fun testC_unclearWriteFailure_locksStorage_newAdapterInstanceFails() {
        val backend = TestSharedPreferencesBackend(shouldFailCommit = true, id = "adapter_test_c")
        val storage1 = SharedPrefsAlarmIdStorage(backend)
        val registry1 = AlarmIdRegistry(storage1)

        runCatching { registry1.getOrCreateAlarmId(null, "evt_fail") }

        val storage2 = SharedPrefsAlarmIdStorage(TestSharedPreferencesBackend(id = "adapter_test_c"))
        val registry2 = AlarmIdRegistry(storage2)

        val res = runCatching { registry2.getOrCreateAlarmId(null, "evt_any") }
        assertTrue("Neue Adapterinstanz muss gesperrten Speicher ablehnen", res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("gesperrt") == true)
    }

    @Test
    fun testD_independentStorage_remainsUsableDespiteLockOnFailedStorage() {
        val failedBackend = TestSharedPreferencesBackend(shouldFailCommit = true, id = "adapter_test_failed")
        val failedStorage = SharedPrefsAlarmIdStorage(failedBackend)
        val failedRegistry = AlarmIdRegistry(failedStorage)

        runCatching { failedRegistry.getOrCreateAlarmId(null, "evt_fail") }

        val cleanBackend = TestSharedPreferencesBackend(id = "adapter_test_clean")
        val cleanStorage = SharedPrefsAlarmIdStorage(cleanBackend)
        val cleanRegistry = AlarmIdRegistry(cleanStorage)

        val id = cleanRegistry.getOrCreateAlarmId(null, "evt_success")
        assertTrue("Unabhängiger Speicher muss weiterhin nutzbar sein", id > 0)
        assertEquals(id, cleanStorage.loadAll()["evt_success"])
    }

    @Test
    fun testE_sameRegistryInstance_volatileThenPersistent_forcedSameCandidate_fullIsolation() {
        val registry = AlarmIdRegistry(null)
        val forcedGen: (String) -> Int = { 5000 }

        val idVolatile = registry.getOrCreateAlarmId(null, "evt_volatile", forcedGen)
        assertEquals(5000, idVolatile)

        val persistentStorage = TestInMemoryAlarmIdStorage()
        val idPersistent = registry.getOrCreateAlarmId(null, "evt_persistent", forcedGen, overrideStorage = persistentStorage)

        assertEquals("Persistenter Speicher vergibt 5000 da er vom flüchtigen Speicher isoliert ist", 5000, idPersistent)
        assertEquals(5000, persistentStorage.loadAll()["evt_persistent"])
    }

    @Test
    fun testF_sameRegistryInstance_twoDifferentPersistentStoragesSequential_fullIsolation() {
        val registry = AlarmIdRegistry()
        val forcedGen: (String) -> Int = { 6000 }

        val storageA = TestInMemoryAlarmIdStorage()
        val storageB = TestInMemoryAlarmIdStorage()

        val idA = registry.getOrCreateAlarmId(null, "evt_a", forcedGen, overrideStorage = storageA)
        val idB = registry.getOrCreateAlarmId(null, "evt_b", forcedGen, overrideStorage = storageB)

        assertEquals(6000, idA)
        assertEquals("Storage B ist von Storage A isoliert und vergibt ebenfalls 6000", 6000, idB)

        assertEquals(6000, storageA.loadAll()["evt_a"])
        assertEquals(6000, storageB.loadAll()["evt_b"])
        assertFalse(storageA.loadAll().containsKey("evt_b"))
        assertFalse(storageB.loadAll().containsKey("evt_a"))
    }

    @Test
    fun testG_subsequentCorruption_ofSameStorage_afterSuccessfulRegistration_failsNextAccess() {
        val backend = TestSharedPreferencesBackend(mapOf("evt_initial" to 1000), id = "adapter_test_g")
        val storage = SharedPrefsAlarmIdStorage(backend)
        val registry = AlarmIdRegistry(storage)

        val id1 = registry.getOrCreateAlarmId(null, "evt_initial")
        assertEquals(1000, id1)

        backend.rawMap["evt_corrupted"] = "invalid_string_value"

        val resNew = runCatching { registry.getOrCreateAlarmId(null, "evt_new") }
        val resExisting = runCatching { registry.getOrCreateAlarmId(null, "evt_initial") }

        assertTrue("Erneuter Zugriff auf nachträglich beschädigten Speicher muss fehlschlagen", resNew.isFailure)
        assertTrue("Erneuter Zugriff auf existierendes Event bei beschädigtem Speicher muss fehlschlagen", resExisting.isFailure)
    }
}

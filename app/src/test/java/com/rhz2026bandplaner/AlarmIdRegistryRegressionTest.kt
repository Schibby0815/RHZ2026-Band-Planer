package com.rhz2026bandplaner

import android.net.Uri
import com.rhz2026bandplaner.data.AlarmIdRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class AlarmIdRegistryRegressionTest {

    @Test
    fun testA_forcedNumericCollision_allocatesUniqueIds() {
        AlarmIdRegistry.clearInMemoryRegistry()

        val forcedGenerator: (String) -> Int = { 5000 }

        val id1 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1", forcedGenerator)
        val id2 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_2", forcedGenerator)
        val id3 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_3", forcedGenerator)

        assertEquals(5000, id1)
        assertEquals(5001, id2)
        assertEquals(5002, id3)

        // Abfrage liefert gleiche Werte
        assertEquals(5000, AlarmIdRegistry.getOrCreateAlarmId(null, "evt_1", forcedGenerator))
        assertEquals(5001, AlarmIdRegistry.getOrCreateAlarmId(null, "evt_2", forcedGenerator))
    }

    @Test
    fun testB1_corruptedRegistry_detectsDuplicateId() {
        val corruptedMap = mapOf("evt_A" to 100, "evt_B" to 100)
        val issues = AlarmIdRegistry.detectCorruptedRegistry(corruptedMap)
        assertEquals(1, issues.size)
        assertTrue(issues[0].contains("Kollisions-Beschädigung: ID '100' ist mehrfach vergeben an [evt_A, evt_B]"))
    }

    @Test
    fun testB2_corruptedRegistry_detectsZeroId() {
        val corruptedMap = mapOf("evt_A" to 0)
        val issues = AlarmIdRegistry.detectCorruptedRegistry(corruptedMap)
        assertEquals(1, issues.size)
        assertTrue(issues[0].contains("Ungültige Alarm-ID '0' für Event 'evt_A'"))
    }

    @Test
    fun testB3_corruptedRegistry_detectsNegativeId() {
        val corruptedMap = mapOf("evt_A" to -5)
        val issues = AlarmIdRegistry.detectCorruptedRegistry(corruptedMap)
        assertEquals(1, issues.size)
        assertTrue(issues[0].contains("Ungültige Alarm-ID '-5' für Event 'evt_A'"))
    }

    @Test
    fun testC_collisionResolution_handlesIntMaxBoundary() {
        AlarmIdRegistry.clearInMemoryRegistry()

        // ID kurz vor dem Überlauf vergeben (Int.MAX_VALUE - 2)
        val boundaryValue = Int.MAX_VALUE - 2

        val forcedGenerator: (String) -> Int = { boundaryValue }

        val id1 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_near_max1", forcedGenerator)
        val id2 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_near_max2", forcedGenerator)
        val id3 = AlarmIdRegistry.getOrCreateAlarmId(null, "evt_near_max3", forcedGenerator)

        assertEquals(boundaryValue, id1)
        assertTrue("Die zweite ID muss positiv sein und den Überlauf auf 1 handhaben", id2 > 0)
        assertTrue("Die dritte ID muss positiv sein", id3 > 0)

        // Da die Implementierung (assignedId % (Int.MAX_VALUE - 2)) + 1 ist:
        // boundaryValue % boundaryValue == 0 -> + 1 = 1
        assertEquals(1, id2)
        assertEquals(2, id3)
    }

    @Test
    fun testD_concurrentAccesses_yieldUniqueIds() {
        AlarmIdRegistry.clearInMemoryRegistry()

        val threadCount = 20
        val latch = CountDownLatch(threadCount)
        val executor = Executors.newFixedThreadPool(10)
        val forcedGenerator: (String) -> Int = { 1000 }

        val results = java.util.concurrent.ConcurrentHashMap<String, Int>()

        for (i in 1..threadCount) {
            val eventId = "concurrent_event_$i"
            executor.submit {
                try {
                    val id = AlarmIdRegistry.getOrCreateAlarmId(null, eventId, forcedGenerator)
                    results[eventId] = id
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await()
        executor.shutdown()

        assertEquals(threadCount, results.size)

        // Alle generierten IDs müssen unterschiedlich sein
        val uniqueIds = results.values.toSet()
        assertEquals(threadCount, uniqueIds.size)

        // Wiederholter Zugriff muss stabil bleiben
        for ((eventId, expectedId) in results) {
            val queriedId = AlarmIdRegistry.getOrCreateAlarmId(null, eventId, forcedGenerator)
            assertEquals(expectedId, queriedId)
        }
    }

    @Test
    fun testE_uniquePendingIntentAndNotificationIdentities() {
        val uriStr1 = AlarmIdRegistry.createPendingIntentDataUriString("evt_x")
        val uriStr2 = AlarmIdRegistry.createPendingIntentDataUriString("evt_y")

        assertNotEquals(uriStr1, uriStr2)
        assertEquals("app://rhz/event/evt_x", uriStr1)
        assertEquals("app://rhz/event/evt_y", uriStr2)

        val tag1 = AlarmIdRegistry.createNotificationTag("evt_x")
        val tag2 = AlarmIdRegistry.createNotificationTag("evt_y")

        assertNotEquals(tag1, tag2)
        assertEquals("event_evt_x", tag1)
        assertEquals("event_evt_y", tag2)
    }

    // --- Persistenzfälle (NOCH NICHT TESTBAR) ---
    //
    // Folgende Fälle können in der aktuellen Architektur nicht als JVM-Unit-Test
    // getestet werden, da die Speicherung direkt an android.content.SharedPreferences
    // gebunden ist, welche auf der JVM (ohne Robolectric) nicht injiziert und simuliert
    // werden können:
    //
    // - Echte Speicherung und Wiederherstellung nach Verlust des In-Memory-Registers.
    // - Laden in einer anderen Reihenfolge.
    // - Beschädigte persistierte Zuordnungen werden vor ihrer Verwendung abgelehnt.
    // - Fehlgeschlagener Schreibvorgang darf keine neue Alarm-ID als erfolgreich gespeichert zurückgeben.
    // - Bestehende Zuordnungen dürfen bei Beschädigungen nicht stillschweigend neu vergeben werden.
    // - Gezieltes Stornieren eines Alarms darf keinen anderen Alarm betreffen.
    //
    // LÖSUNGSVORSCHLAG:
    //
    // Einführung eines injizierbaren Storage-Interfaces, z. B.:
    //
    // interface AlarmIdStorage {
    //     fun loadAll(): Map<String, Int>
    //     fun save(eventId: String, alarmId: Int): Boolean
    // }
    //
    // getOrCreateAlarmId() würde dann dieses Interface nutzen statt direkt auf
    // context.getSharedPreferences zuzugreifen. Für Unit-Tests könnte ein
    // InMemoryAlarmIdStorage übergeben werden.
}

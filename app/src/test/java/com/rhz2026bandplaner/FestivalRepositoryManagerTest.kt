package com.rhz2026bandplaner

import android.content.SharedPreferences
import com.rhz2026bandplaner.data.AssetFestivalRepository
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import com.rhz2026bandplaner.data.RepositoryResult
import com.rhz2026bandplaner.logic.AlarmScheduler
import com.rhz2026bandplaner.logic.FESTIVAL_ZONE
import com.rhz2026bandplaner.logic.reconcileAlarms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class FestivalRepositoryManagerTest {

    private class MockSharedPreferences(
        val data: MutableMap<String, Any?> = mutableMapOf(),
        var failCommit: Boolean = false,
    ) : SharedPreferences {

        override fun getAll(): Map<String, Any?> = HashMap(data)
        override fun getString(key: String, defValue: String?): String? = data[key] as? String ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
            (data[key] as? Set<String>) ?: defValues

        override fun getInt(key: String, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = Editor(this)

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        class Editor(private val prefs: MockSharedPreferences) : SharedPreferences.Editor {
            private val tempMap = mutableMapOf<String, Any?>()
            private val removeKeys = mutableSetOf<String>()

            override fun putString(key: String, value: String?): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putStringSet(key: String, values: Set<String>?): SharedPreferences.Editor { tempMap[key] = values?.toSet(); return this }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor { tempMap[key] = value; return this }
            override fun remove(key: String): SharedPreferences.Editor { removeKeys.add(key); return this }
            override fun clear(): SharedPreferences.Editor { prefs.data.clear(); return this }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                if (prefs.failCommit) return false
                for (k in removeKeys) prefs.data.remove(k)
                prefs.data.putAll(tempMap)
                return true
            }
        }
    }

    private fun resolveAssetsDir(): File {
        val f1 = File("src/main/assets")
        val f2 = File("app/src/main/assets")
        return if (f1.exists()) f1 else f2
    }

    // 1. Tatsächliche produktive Datenquelle: Alle 96 Events und 58 Künstler
    @Test
    fun testProductiveDataSource_all96EventsAnd58Artists() {
        val repository = AssetFestivalRepository(
            assetStreamProvider = { path ->
                val f = File(resolveAssetsDir(), path)
                if (f.exists()) f.inputStream() else null
            }
        )
        val res = repository.loadBundledPackage()
        assertTrue("Produktives Repository muss valide geladen werden", res is RepositoryResult.Success)
        val success = res as RepositoryResult.Success

        val events2026 = success.yearDataList.first { it.first.year == 2026 }.second
        val bands2026 = success.bands.filter { b -> events2026.any { e -> e.bandId == b.bandId } }
        assertEquals("Exakt 58 Künstler in 2026", 58, bands2026.size)
        assertEquals("Exakt 108 Künstler im Gesamtkatalog", 108, success.bands.size)
        assertEquals("Exakt 96 Events in festival_2026.json", 96, events2026.size)

        val concerts = events2026.filter { it.type == EventType.BAND }
        val signings = events2026.filter { it.type == EventType.SIGNING }
        assertEquals("Exakt 56 Konzerte", 56, concerts.size)
        assertEquals("Exakt 40 Autogrammstunden", 40, signings.size)
    }

    // 2. Favoriten-Migration: Erstausführung, Neustart/Idempotenz, Konflikte 21/24, unbekannte IDs und Speicherfehler
    @Test
    fun testFavoritesMigration_fullLifecycle_andSafety() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences(
            data = mutableMapOf(
                FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS to setOf("1", "sig_1", "21", "24", "unknown_legacy_999")
            )
        )

        val sampleBands = listOf(
            FestivalBand("evt_rhz_2026_band_heavysaurus_live_1", "Heavysaurus", "Dark Stage", LocalDateTime.of(2026, 7, 1, 15, 30), LocalDateTime.of(2026, 7, 1, 16, 15)),
            FestivalBand("evt_rhz_2026_band_grabenschlampen_sig_1", "Grabenschlampen (Signing)", "Signing Area", LocalDateTime.of(2026, 7, 1, 15, 30), LocalDateTime.of(2026, 7, 1, 16, 0), type = EventType.SIGNING)
        )

        // 2a. Erstmalige Migration
        val info1 = FestivalRepositoryManager.migrateOrGetFavorites(mockPrefs, sampleBands)
        assertTrue("Migration muss erfolgreich sein", info1.isSuccess)
        assertTrue("Migrierte Event-ID für 1 (Heavysaurus) muss enthalten sein", info1.favoriteIds.contains("evt_rhz_2026_band_heavysaurus_live_1"))
        assertTrue("Migrierte Event-ID für sig_1 (Grabenschlampen) muss enthalten sein", info1.favoriteIds.contains("evt_rhz_2026_band_grabenschlampen_sig_1"))
        assertTrue("Mehrdeutige Konflikt-IDs 21 & 24 müssen in conflictIds isoliert sein", info1.conflictIds.containsAll(setOf("21", "24")))
        assertTrue("Unbekannte Alt-ID muss in unknownIds erfasst sein", info1.unknownIds.contains("unknown_legacy_999"))
        assertTrue("Migration-Flag muss auf true gesetzt sein", mockPrefs.getBoolean(FestivalRepositoryManager.KEY_FAVORITES_MIGRATED_2026, false))

        // 2b. Neustart / Wiederholte Ausführung: Darf geladene Favoriten nicht überschreiben
        mockPrefs.data[FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026] = setOf("evt_rhz_2026_band_heavysaurus_live_1", "custom_new_fav")
        val info2 = FestivalRepositoryManager.migrateOrGetFavorites(mockPrefs, sampleBands)
        assertEquals("Wiederholter Start liefert unberührte 2026er Favoriten zurück", setOf("evt_rhz_2026_band_heavysaurus_live_1", "custom_new_fav"), info2.favoriteIds)

        // 2c. Sicherung der ursprünglichen Favoriten
        val origBackup = mockPrefs.getStringSet(FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS, emptySet())
        assertEquals("Ursprüngliche Favoriten bleiben unberührt als Backup", setOf("1", "sig_1", "21", "24", "unknown_legacy_999"), origBackup)
    }

    @Test
    fun testFavoritesMigration_existingEmptyFavoritesSet_doesNotRestoreDeletedLegacyFavorites() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences(
            data = mutableMapOf(
                FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS to setOf("1", "sig_1"),
                FestivalRepositoryManager.KEY_FAVORITE_BANDS_2026 to emptySet<String>()
            )
        )

        val sampleBands = listOf(
            FestivalBand("evt_rhz_2026_band_heavysaurus_live_1", "Heavysaurus", "Dark Stage", LocalDateTime.of(2026, 7, 1, 15, 30), LocalDateTime.of(2026, 7, 1, 16, 15)),
            FestivalBand("evt_rhz_2026_band_grabenschlampen_sig_1", "Grabenschlampen (Signing)", "Signing Area", LocalDateTime.of(2026, 7, 1, 15, 30), LocalDateTime.of(2026, 7, 1, 16, 0), type = EventType.SIGNING)
        )

        val info = FestivalRepositoryManager.migrateOrGetFavorites(mockPrefs, sampleBands)
        assertTrue("Migration muss erfolgreich abgeschlossen sein", info.isSuccess)
        assertTrue("Bewusst leere Favoritenliste muss leer bleiben, gelöschte Alt-Favoriten dürfen nicht wiederhergestellt werden", info.favoriteIds.isEmpty())
    }

    @Test
    fun testFavoritesMigration_storageError_handlesGracefullyWithoutCrash() {
        FestivalRepositoryManager.unlockStorageForTesting()
        val mockPrefs = MockSharedPreferences(
            data = mutableMapOf(FestivalRepositoryManager.KEY_LEGACY_FAVORITE_BANDS to setOf("1")),
            failCommit = true
        )
        val info = FestivalRepositoryManager.migrateOrGetFavorites(mockPrefs, emptyList())
        assertNotNull("Sollte auch bei Commit-Fehler MigrationInfo zurückgeben ohne die App abzustürzen", info)
        assertFalse("Bei Commit-Fehler muss isSuccess false sein", info.isSuccess)
        assertTrue("Bei Commit-Fehler muss der Speicher prozessweit gesperrt sein", FestivalRepositoryManager.isLocked())
        FestivalRepositoryManager.unlockStorageForTesting()
    }

    @Test
    fun testReconcileAlarms_whenStorageIsLocked_doesNotPerformAlarmChanges() {
        FestivalRepositoryManager.lockStorage()
        try {
            val sampleBand = FestivalBand("evt_rhz_2026_band_heavysaurus_live_1", "Heavysaurus", "Dark Stage", LocalDateTime.of(2026, 7, 1, 15, 30), LocalDateTime.of(2026, 7, 1, 16, 15))
            // Ein unvollständiger Dummy-Context würde getSharedPreferences() fehlschlagen lassen.
            // reconcileAlarms bricht bei gesperrtem Speicher vor jedem Context-Zugriff ab.
            val dummyContext = object : android.content.ContextWrapper(null) {}
            reconcileAlarms(
                context = dummyContext,
                allBands = listOf(sampleBand)
            )
            // Keinerlei Exception geworfen -> reconcileAlarms hat frühzeitig abgebrochen
            assertTrue("reconcileAlarms bricht bei gesperrtem Speicher sofort ab", FestivalRepositoryManager.isLocked())
        } finally {
            FestivalRepositoryManager.unlockStorageForTesting()
        }
    }

    // 3. Keine Alarme für vergangene Veranstaltungen (2026 ist in der Vergangenheit)
    @Test
    fun testNoAlarmsForPast2026Events() {
        val scheduledEvents = mutableListOf<String>()
        val canceledEvents = mutableListOf<String>()

        val testDelegate = object : com.rhz2026bandplaner.logic.AlarmDelegate {
            override fun schedule(band: FestivalBand, triggerTimeEpochMilli: Long, minutesBefore: Int, isExact: Boolean) {
                scheduledEvents.add(band.id)
            }
            override fun cancel(band: FestivalBand) {
                canceledEvents.add(band.id)
            }
        }

        // Aktueller Zeitpunkt: Dezember 2026 (nach dem Festival)
        val fixedClock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("Europe/Berlin"))
        val scheduler = AlarmScheduler(testDelegate, fixedClock)

        val pastBand = FestivalBand(
            id = "evt_rhz_2026_band_heavysaurus_live_1",
            name = "Heavysaurus",
            stage = "Dark Stage",
            startTime = LocalDateTime.of(2026, 7, 1, 15, 30),
            endTime = LocalDateTime.of(2026, 7, 1, 16, 15)
        )

        scheduler.reconcile(
            allBands = listOf(pastBand),
            favoriteBandIds = setOf("evt_rhz_2026_band_heavysaurus_live_1"),
            reminderMinutes = 5,
            isNotificationPermitted = true,
            isExactAlarmPermitted = true
        )

        assertTrue("Vergangene Veranstaltungen dürfen KEINE neuen Alarme erzeugen", scheduledEvents.isEmpty())
        assertTrue("Für vergangene Veranstaltungen muss cancel() aufgerufen werden", canceledEvents.contains("evt_rhz_2026_band_heavysaurus_live_1"))
    }
}

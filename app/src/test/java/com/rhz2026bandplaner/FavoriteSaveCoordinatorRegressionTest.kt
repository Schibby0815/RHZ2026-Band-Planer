package com.rhz2026bandplaner

import android.content.SharedPreferences
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteSaveCoordinator
import com.rhz2026bandplaner.data.FavoriteSaveRequest
import com.rhz2026bandplaner.data.FavoriteSaveResult
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.FestivalRepositoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.util.Collections

/**
 * Gezielte Regressionstests der tatsächlichen Produktionslogik für serialisierte,
 * race-condition-freie Favoritenspeicherung (`FavoriteSaveCoordinator` + `FestivalRepositoryManager.saveFavorites`).
 */
class FavoriteSaveCoordinatorRegressionTest {

    private class ThreadSafePrefs(
        initial: Map<String, Any?> = emptyMap(),
        @Volatile var failCommit: Boolean = false,
    ) : SharedPreferences {
        private val map = Collections.synchronizedMap(HashMap<String, Any?>(initial))

        override fun getAll(): MutableMap<String, *> = synchronized(map) { HashMap(map) }
        override fun getString(key: String?, defValue: String?): String? = synchronized(map) { map[key] as? String ?: defValue }
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            synchronized(map) { (map[key] as? Set<String>)?.toMutableSet() ?: defValues }
        override fun getInt(key: String?, defValue: Int): Int = synchronized(map) { map[key] as? Int ?: defValue }
        override fun getLong(key: String?, defValue: Long): Long = synchronized(map) { map[key] as? Long ?: defValue }
        override fun getFloat(key: String?, defValue: Float): Float = synchronized(map) { map[key] as? Float ?: defValue }
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(map) { map[key] as? Boolean ?: defValue }
        override fun contains(key: String?): Boolean = synchronized(map) { map.containsKey(key) }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val staged = HashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) staged[key] = value }
            override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) removals.add(key) }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

            override fun commit(): Boolean {
                if (failCommit) return false
                synchronized(map) {
                    if (clearAll) map.clear()
                    removals.forEach { map.remove(it) }
                    staged.forEach { (k, v) -> map[k] = v }
                }
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }

    private fun sampleBand(id: String, name: String, isFav: Boolean = false): FestivalBand {
        return FestivalBand(
            id = id,
            bandId = "band_${name.lowercase()}",
            name = name,
            dayDate = "2026-07-02",
            startTime = LocalDateTime.of(2026, 7, 2, 18, 0),
            endTime = LocalDateTime.of(2026, 7, 2, 19, 0),
            stage = "Dark Stage",
            isFavorite = isFav,
            type = EventType.BAND,
        )
    }

    @Before
    fun setUp() {
        FestivalRepositoryManager.unlockStorageForTesting()
    }

    @After
    fun tearDown() {
        FestivalRepositoryManager.unlockStorageForTesting()
    }

    @Test
    fun rapidSequentialFavoriteToggles_arePersistedInStrictOrderAndReconciledAfterCommit() = runBlocking {
        val prefs = ThreadSafePrefs()
        val executionLog = Collections.synchronizedList(mutableListOf<String>())
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())

        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val idC = "evt_rhz_2026_band_c_live_1"
        val knownIds = setOf(idA, idB, idC)

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            saveAction = { p, year, favs, known ->
                val ok = FestivalRepositoryManager.saveFavorites(p, year, favs, known)
                executionLog.add("COMMIT:${favs.sorted().joinToString(",")}:$ok")
                ok
            },
            alarmReconciler = { bandsSnapshot, year, _ ->
                val favSnapshot = bandsSnapshot.filter { it.isFavorite }.map { it.id }.sorted().joinToString(",")
                executionLog.add("ALARM:$year:$favSnapshot")
            },
            onResult = { outcomes.add(it) },
        )

        val steps = listOf(
            setOf(idA),
            setOf(idA, idB),
            setOf(idA, idB, idC),
            setOf(idB, idC),
            setOf(idC),
        )

        steps.forEach { favSet ->
            val snapshot = listOf(
                sampleBand(idA, "BandA", idA in favSet),
                sampleBand(idB, "BandB", idB in favSet),
                sampleBand(idC, "BandC", idC in favSet),
            )
            coordinator.enqueueSave(
                year = 2026,
                visibleFavoriteIds = favSet,
                knownEventIds = knownIds,
                bandsSnapshot = snapshot,
                isArchived = false,
            )
        }

        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(5, outcomes.size)
        assertTrue(outcomes.all { it.committed && it.alarmReconciled && !it.skippedAsStale })
        assertEquals(setOf(idC), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))
        assertEquals(
            listOf(
                "COMMIT:$idA:true",
                "ALARM:2026:$idA",
                "COMMIT:$idA,$idB:true",
                "ALARM:2026:$idA,$idB",
                "COMMIT:$idA,$idB,$idC:true",
                "ALARM:2026:$idA,$idB,$idC",
                "COMMIT:$idB,$idC:true",
                "ALARM:2026:$idB,$idC",
                "COMMIT:$idC:true",
                "ALARM:2026:$idC",
            ),
            executionLog,
        )
    }

    @Test
    fun staleSaveOperation_neverOverwritesNewerChangesOrReconcilesAlarms() = runBlocking {
        val prefs = ThreadSafePrefs()
        val alarmCalls = Collections.synchronizedList(mutableListOf<Set<String>>())

        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val knownIds = setOf(idA, idB)

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { bandsSnapshot, _, _ ->
                alarmCalls.add(bandsSnapshot.filter { it.isFavorite }.map { it.id }.toSet())
            },
        )

        val seq1 = coordinator.nextSequenceNumber(2026)
        val seq2 = coordinator.nextSequenceNumber(2026)

        val newerRequest = FavoriteSaveRequest(
            sequenceNumber = seq2,
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = knownIds,
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
        )
        val staleRequest = FavoriteSaveRequest(
            sequenceNumber = seq1,
            year = 2026,
            visibleFavoriteIds = setOf(idA),
            knownEventIds = knownIds,
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", false)),
            isArchived = false,
        )

        val newerOutcome = coordinator.executeSaveLocked(newerRequest)
        val staleOutcome = coordinator.executeSaveLocked(staleRequest)
        coordinator.close()

        assertTrue("Neuere Speicherung muss erfolgreich committet werden", newerOutcome.committed)
        assertTrue("Neuere Speicherung muss Alarme abgleichen", newerOutcome.alarmReconciled)

        assertTrue("Veraltete Speicherung muss als veraltet übersprungen werden", staleOutcome.skippedAsStale)
        assertFalse("Veraltete Speicherung darf nicht committen", staleOutcome.committed)
        assertFalse("Veraltete Speicherung darf keine Alarme neu planen", staleOutcome.alarmReconciled)

        assertEquals(
            "Neuere Favoriten dürfen durch veralteten Schreibvorgang nicht überschrieben werden",
            setOf(idA, idB),
            FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026),
        )
        assertEquals(listOf(setOf(idA, idB)), alarmCalls)
    }

    @Test
    fun yearSwitchIsolation_persistsEachSaveToItsExactTargetFestivalYear() = runBlocking {
        val prefs = ThreadSafePrefs()
        val reconciledYears = Collections.synchronizedList(mutableListOf<Int>())

        val id2026 = "evt_rhz_2026_band_arch_enemy_live_1"
        val id2027 = "evt_rhz_2027_band_accept_live_1"

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, year, _ -> reconciledYears.add(year) },
        )

        // Favorit in 2026 setzen und unmittelbar danach in 2027 einen weiteren Favoriten setzen
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(id2026),
            knownEventIds = setOf(id2026),
            bandsSnapshot = listOf(sampleBand(id2026, "Arch Enemy", true)),
            isArchived = true,
        )
        coordinator.enqueueSave(
            year = 2027,
            visibleFavoriteIds = setOf(id2027),
            knownEventIds = setOf(id2027),
            bandsSnapshot = listOf(sampleBand(id2027, "Accept", true)),
            isArchived = false,
        )

        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(setOf(id2026), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))
        assertEquals(setOf(id2027), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2027))
        assertEquals(listOf(2026, 2027), reconciledYears)
    }

    @Test
    fun unknownFavoritesArePermanentlyPreserved_whileConsciouslyRemovedKnownFavoritesStayRemoved() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val idC = "evt_rhz_2026_band_c_live_1"
        val unknownFutureId = "evt_rhz_2026_band_removed_from_lineup_live_1"
        val unmappedLegacyId = "legacy_unmapped_999"

        val prefs = ThreadSafePrefs(
            initial = mapOf(
                FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(
                    idA,
                    idB,
                    unknownFutureId,
                    unmappedLegacyId,
                ),
            ),
        )

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ -> },
        )

        // Nutzer entfernt idA bewusst und fügt idC hinzu; idB bleibt aktiv; unbekannte IDs sind nicht in knownEventIds
        val knownIds = setOf(idA, idB, idC)
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idB, idC),
            knownEventIds = knownIds,
            bandsSnapshot = listOf(
                sampleBand(idA, "A", false),
                sampleBand(idB, "B", true),
                sampleBand(idC, "C", true),
            ),
            isArchived = false,
        )
        coordinator.awaitIdle()

        val persistedAfterFirstSave = FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026)
        assertFalse("Bewusst entfernter Favorit idA darf nicht wiederhergestellt werden", idA in persistedAfterFirstSave)
        assertTrue("Beibehaltener Favorit idB muss erhalten bleiben", idB in persistedAfterFirstSave)
        assertTrue("Neu gewählter Favorit idC muss gespeichert sein", idC in persistedAfterFirstSave)
        assertTrue("Unbekannte Event-ID muss dauerhaft erhalten bleiben", unknownFutureId in persistedAfterFirstSave)
        assertTrue("Nicht zuordenbare Alt-ID muss dauerhaft erhalten bleiben", unmappedLegacyId in persistedAfterFirstSave)

        // Auch nach erneutem Entfernen von idB & idC bleiben unbekannte IDs erhalten, während idA/idB/idC weg bleiben
        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = emptySet(),
            knownEventIds = knownIds,
            bandsSnapshot = listOf(
                sampleBand(idA, "A", false),
                sampleBand(idB, "B", false),
                sampleBand(idC, "C", false),
            ),
            isArchived = false,
        )
        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(
            setOf(unknownFutureId, unmappedLegacyId),
            FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026),
        )
    }

    @Test
    fun failedCommit_locksStorageReportsFailureAndDoesNotReconcileAlarms() = runBlocking {
        val idA = "evt_rhz_2026_band_a_live_1"
        val idB = "evt_rhz_2026_band_b_live_1"
        val prefs = ThreadSafePrefs(
            initial = mapOf(FestivalRepositoryManager.getFavoriteKeyForYear(2026) to setOf(idA)),
            failCommit = true,
        )

        var alarmCalls = 0
        val outcomes = Collections.synchronizedList(mutableListOf<FavoriteSaveResult>())

        val coordinator = FavoriteSaveCoordinator(
            scope = this,
            prefs = prefs,
            ioDispatcher = Dispatchers.IO,
            alarmReconciler = { _, _, _ -> alarmCalls++ },
            onResult = { outcomes.add(it) },
        )

        coordinator.enqueueSave(
            year = 2026,
            visibleFavoriteIds = setOf(idA, idB),
            knownEventIds = setOf(idA, idB),
            bandsSnapshot = listOf(sampleBand(idA, "A", true), sampleBand(idB, "B", true)),
            isArchived = false,
        )
        coordinator.awaitIdle()
        coordinator.close()

        assertEquals(1, outcomes.size)
        val result = outcomes.single()
        assertFalse("Fehlgeschlagener Commit muss committed=false melden", result.committed)
        assertFalse("Fehlgeschlagener Commit darf nicht als veraltet markiert sein", result.skippedAsStale)
        assertFalse("Alarme dürfen bei fehlgeschlagener Speicherung nicht neu geplant werden", result.alarmReconciled)
        assertEquals(0, alarmCalls)
        assertTrue("Speichersperre muss nach Commit-Fehler aktiv sein", FestivalRepositoryManager.isLocked())
        assertEquals(
            "Rollback-Basis muss dem tatsächlich persistierten Stand entsprechen",
            setOf(idA),
            result.persistedFavoriteIds,
        )
        assertEquals(setOf(idA), FestivalRepositoryManager.getPersistedFavoritesForYear(prefs, 2026))
    }
}
